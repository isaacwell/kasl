package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.access.BlockedAccess;
import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.access.internal.KrIpRanges;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.review.AccessAnomalyKind;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewViews.AccessReviewRecord;
import dev.isaacwell.kasl.review.ReviewViews.AccessReviewSummary;
import dev.isaacwell.kasl.review.ReviewViews.AnomalyCount;
import dev.isaacwell.kasl.review.ReviewViews.AnomalyThresholds;
import dev.isaacwell.kasl.review.ReviewViews.IpLoginStat;
import dev.isaacwell.kasl.review.ReviewViews.ReviewActionCounts;
import dev.isaacwell.kasl.review.internal.ReviewRecordRepository.ReviewedPeriod;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedSet;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

/**
 * 접속기록 점검 (R-SAFE 제8조 ②).
 *
 * <p>
 * 점검 화면에 이상 징후(근무 시간 외 로그인, 반복 실패, 대량 조회, 새 IP, 해외 IP, 개인정보 내려받기, 패스키 이상)와 IP별 로그인 현황, IP 접근 제어로 막힌 접속, 내려받기 현황을 내놓고,
 * 점검한 결과를 {@code kasl_audit.access_review}에 남긴다. 점검은 몇 번이든 할 수 있다. 저장할 때 이상 징후 건수는 화면이 보낸 값을 믿지 않고 <b>서버가 다시 계산</b>한다.
 *
 * <p>
 * 서버 접속기록(SSH·sudo)은 앱이 읽지 않는다. 점검자가 운영 보고로 확인했는지만 표시한다.
 */
public class AccessReviews {

    /** 화면에 주는 목록 하나의 최대 건수. 건수는 전체를 센다. */
    public static final int LIST_LIMIT = 200;

    private final ReviewRecordRepository repository;

    private final AccessAnomalyQueries queries;

    private final IpAccess ipAccess;

    private final KrIpRanges krIpRanges;

    private final AuditLog auditLog;

    private final ReviewSettings settings;

    private final WorkHours workHours;

    private final Period recordRetention;

    private final Clock clock;

    /**
     * @param repository
     *            점검 기록 저장소
     * @param queries
     *            이상 징후 집계
     * @param ipAccess
     *            IP 접근 제어(막힌 접속 현황)
     * @param krIpRanges
     *            국내 IP 판정
     * @param auditLog
     *            감사 로그
     * @param settings
     *            점검 설정
     * @param workHours
     *            근무 시간 외 판정의 기관 근무 시간(화면의 기준 요약)
     * @param recordRetention
     *            접속기록 점검 기록의 보관 기간. 이보다 앞은 점검했는지 알 수 없다
     * @param clock
     *            현재 시각의 출처
     */
    public AccessReviews(ReviewRecordRepository repository, AccessAnomalyQueries queries, IpAccess ipAccess,
            KrIpRanges krIpRanges, AuditLog auditLog, ReviewSettings settings, WorkHours workHours,
            Period recordRetention, Clock clock) {
        this.repository = repository;
        this.queries = queries;
        this.ipAccess = ipAccess;
        this.krIpRanges = krIpRanges;
        this.auditLog = auditLog;
        this.settings = settings;
        this.workHours = workHours;
        this.recordRetention = recordRetention;
        this.clock = clock;
    }

    /**
     * 점검 화면의 자료. 기간을 주지 않으면 빈틈 없이 점검한 기간의 끝(점검한 적이 없으면 첫 관리자 계정을 만든 때)부터 이번 달 1일 0시(한국 시간)까지, 곧 아직 점검하지 않은 끝난 달들이다. 여러
     * 달을 걸렀으면 한 번에 들어온다. 그 범위가 비면(시작한 달이거나 지난달까지 점검했으면) 끝이 지금이다.
     *
     * <p>
     * 접속지(IP)가 들어 있으므로 조회한 사실을 감사 로그에 남긴다({@code review.access.view}, 별도 트랜잭션).
     *
     * @param from
     *            기간의 시작(포함). 없으면 기본값
     * @param to
     *            기간의 끝(제외). 없으면 지금
     * @throws InvalidInputException
     *             기간이 뒤집혔거나 끝이 지금보다 뒤일 때
     */
    public AccessReviewSummary summary(@Nullable Instant from, @Nullable Instant to) {
        Optional<AccessReviewRecord> last = repository.lastAccessReview();
        Range period = period(from, to);
        Instant now = clock.instant();
        Scan scan = scan(period.from(), period.to());
        Page<BlockedAccess> blocked = ipAccess.blockedAccesses(period.from(), period.to(),
                PageRequest.of(0, LIST_LIMIT));
        AccessReviewSummary summary = new AccessReviewSummary(period.from(), period.to(),
                last.map(AccessReviewRecord::reviewedAt)
                        .orElse(null),
                toCounts(scan.counts()),
                new AnomalyThresholds(workHours.status(period.from(), period.to()), settings.repeatedFailureCount(),
                        settings.bulkViewSubjects()),
                coverage().unreviewed()
                        .stream()
                        .map(YearMonth::toString)
                        .toList(),
                scan.foreignIpChecked(), queries.offHoursLogins(period.from(), period.to(), LIST_LIMIT),
                queries.offHoursPersonalData(period.from(), period.to(), LIST_LIMIT),
                queries.repeatedFailures(period.from(), period.to(), LIST_LIMIT),
                queries.bulkViews(period.from(), period.to(), LIST_LIMIT),
                queries.newIps(period.from(), period.to(), LIST_LIMIT), limit(scan.foreignIps()),
                queries.passkeyAnomalies(period.from(), period.to(), LIST_LIMIT), limit(scan.loginsByIp()),
                blocked.getTotalElements(), blocked.getContent(),
                queries.exports(period.from(), period.to(), LIST_LIMIT), queries.actions(period.from(), later(now,
                        period.to())),
                LIST_LIMIT);
        auditLog.recordInNewTransaction(AuditEntry.builder(ReviewAuditAction.ACCESS_VIEW)
                .target("access-review", null)
                .detail("from", period.from()
                        .toString())
                .detail("to", period.to()
                        .toString())
                .build());
        return summary;
    }

    /**
     * 점검을 저장한다. 이상 징후 건수와 조치 건수(점검 기간 시작부터 지금까지)를 서버가 다시 계산해 함께 남기고, 감사 로그에 기록한다.
     *
     * @throws InvalidInputException
     *             의견이 없거나 기간이 틀렸을 때
     */
    @Transactional
    public AccessReviewRecord save(AdminPrincipal admin, AccessReviewRequest request) {
        String opinion = request.opinion()
                .strip();
        if (opinion.isEmpty()) {
            throw InvalidInputException.of("opinion", "kasl.review.error.required");
        }
        if (opinion.length() > AccessReviewRequest.MAX_OPINION_LENGTH) {
            throw InvalidInputException.of("opinion", "kasl.review.error.too-long",
                    AccessReviewRequest.MAX_OPINION_LENGTH);
        }
        Range period = period(request.from(), request.to());
        Instant now = clock.instant();
        Scan scan = scan(period.from(), period.to());
        ReviewActionCounts actions = queries.actions(period.from(), later(now, period.to()));
        long id = repository.insertAccessReview(now, Reviewer.of(admin), period.from(), period.to(), opinion,
                request.serverAccessChecked(), scan.counts(), actions);
        Map<String, Object> anomalies = new LinkedHashMap<>();
        scan.counts()
                .forEach((kind, count) -> anomalies.put(kind.name(), count));
        auditLog.record(AuditEntry.builder(ReviewAuditAction.ACCESS_SAVE)
                .target("access-review", id)
                .detail("from", period.from()
                        .toString())
                .detail("to", period.to()
                        .toString())
                .detail("anomalies", anomalies)
                .detail("ip_blocks", actions.ipBlocks())
                .detail("role_changes", actions.roleChanges())
                .detail("suspensions", actions.suspensions())
                .detail("server_access_checked", request.serverAccessChecked())
                .build());
        return repository.findAccessReview(id)
                .orElseThrow(() -> new IllegalStateException("방금 넣은 점검 기록이 없습니다: " + id));
    }

    /**
     * 점검 기록(최근 것부터).
     */
    @Transactional(readOnly = true)
    public PageResponse<AccessReviewRecord> list(PageRequestParams page) {
        return PageResponse.of(repository.listAccessReviews(page.offset(), page.size()), page,
                repository.countAccessReviews());
    }

    /**
     * 점검 알림: 끝난 달의 접속기록을 다음 달에 점검한다. 이번 달(한국 시간)의 알림 시작일부터, 끝난 달 가운데 점검하지 않은 달이 있으면 그 달을 적어 알린다. 뒤의 달을 먼저 점검했어도 건너뛴 달을
     * 알린다. 기한은 이번 달 말일이다. 계정이 하나여도 알린다(도용 흔적 확인이 목적이다). 시작한 달에는 끝난 달이 없어 알리지 않는다.
     */
    public List<ReviewAlert> alerts() {
        LocalDate today = KstTime.today(clock);
        if (today.getDayOfMonth() < settings.accessAlertDay()) {
            return List.of();
        }
        YearMonth month = YearMonth.from(today);
        List<YearMonth> unreviewed = coverage().unreviewed();
        if (unreviewed.isEmpty()) {
            return List.of();
        }
        YearMonth first = unreviewed.getFirst();
        YearMonth last = unreviewed.getLast();
        String reason;
        if (unreviewed.size() == 1) {
            reason = "month-unreviewed";
        } else if (first.until(last, ChronoUnit.MONTHS) + 1 == unreviewed.size()) {
            reason = "months-unreviewed";
        } else {
            reason = "some-months-unreviewed";
        }
        // 글의 값: 점검할 첫 달의 해와 달, 마지막 달의 해와 달(한 달이면 앞의 둘만 쓴다). 사이에 점검한 달이 있으면 달의 수를 더한다
        List<Object> months = new ArrayList<>(List.of(String.valueOf(first.getYear()), first.getMonthValue(), String
                .valueOf(last.getYear()), last.getMonthValue()));
        if (reason.equals("some-months-unreviewed")) {
            months.add(unreviewed.size());
        }
        return List.of(new ReviewAlert(CoreReviewAlertType.ACCESS_REVIEW_DUE, reason, null, month.atEndOfMonth(),
                List.copyOf(months)));
    }

    /** 끝났는데 아직 점검하지 않은 기록이 있는 달의 수(이번 달은 세지 않는다). */
    public int unreviewedMonths() {
        return coverage().unreviewed()
                .size();
    }

    /**
     * 접속기록을 어디까지 점검했는지. 점검한 기간의 끝이 아니라 <b>빈틈 없이 이어진 기간의 끝</b>을 본다: 뒤의 달을 먼저 점검해도 건너뛴 달은 점검하지 않은 것으로 남는다.
     *
     * <p>
     * 세기 시작하는 때는 첫 관리자 계정을 만든 때다. 다만 접속기록이나 점검 기록의 보관 기간보다 앞은 세지 않는다. 접속기록이 이미 파기되었으면 점검할 것이 없고, 점검 기록이 파기되었으면 점검했는지 알
     * 수 없다. 점검은 기간이 끝난 뒤에 저장하므로 점검 기록의 보관 기간보다 뒤의 기간을 점검한 기록은 아직 파기되지 않았다.
     */
    private Coverage coverage() {
        Instant now = clock.instant();
        Instant monthStart = startOf(YearMonth.from(KstTime.toDate(now)));
        List<ReviewedPeriod> periods = repository.accessReviewPeriods();
        Instant first = repository.firstAccountCreatedAt()
                .orElse(null);
        if (!periods.isEmpty() && (first == null || periods.getFirst()
                .from()
                .isBefore(first))) {
            first = periods.getFirst()
                    .from();
        }
        if (first == null) {
            return new Coverage(null, List.of());
        }
        Instant cursor = later(first, later(before(now, ComplianceDefaults.AUDIT_LOG_RETENTION), before(now,
                recordRetention)));
        Instant until = null;
        SortedSet<YearMonth> unreviewed = new TreeSet<>();
        for (ReviewedPeriod period : periods) {
            if (period.from()
                    .isAfter(cursor)) {
                until = until == null ? cursor : until;
                addMonths(unreviewed, cursor, earlier(period.from(), monthStart));
            }
            cursor = later(cursor, period.to());
        }
        addMonths(unreviewed, cursor, monthStart);
        return new Coverage(until == null ? cursor : until, List.copyOf(unreviewed));
    }

    /** 점검하지 않은 기간(끝은 제외)에 든 달을 더한다. 기간이 비면 아무것도 더하지 않는다. */
    private static void addMonths(SortedSet<YearMonth> months, Instant from, Instant to) {
        if (!from.isBefore(to)) {
            return;
        }
        YearMonth last = YearMonth.from(KstTime.toDate(to.minusNanos(1)));
        for (YearMonth month = YearMonth.from(KstTime.toDate(from)); !month.isAfter(last); month = month.plusMonths(
                1)) {
            months.add(month);
        }
    }

    private static Instant before(Instant now, Period period) {
        return KstTime.toDateTime(now)
                .minus(period)
                .toInstant();
    }

    private static Instant startOf(YearMonth month) {
        return KstTime.startOfDay(month.atDay(1));
    }

    private Range period(@Nullable Instant from, @Nullable Instant to) {
        Instant now = clock.instant();
        Instant oldest = before(now, ComplianceDefaults.AUDIT_LOG_RETENTION);
        Instant reviewedUntil = coverage().until();
        Instant end = to;
        if (end == null) {
            Instant begin = from == null ? reviewedUntil : from;
            Instant monthStart = startOf(YearMonth.from(KstTime.toDate(now)));
            end = begin != null && begin.isBefore(monthStart) ? monthStart : now;
        }
        Instant tomorrow = KstTime.startOfDay(KstTime.toDate(now)
                .plusDays(1));
        if (end.isAfter(now) && !end.isAfter(tomorrow)) {
            // 화면에서 끝 날짜로 오늘을 고르면 오늘의 끝이 온다: 지금까지다
            end = now;
        }
        if (end.isAfter(now)) {
            throw InvalidInputException.of("to", "kasl.review.error.period-future");
        }
        Instant start = from;
        if (start == null) {
            // 끝을 이미 점검한 기간 안으로 고르면 다시 보는 것이라 그 끝의 한 달 전부터다. 보관 기간보다 오래된 기록은 없다
            start = reviewedUntil != null && reviewedUntil.isBefore(end)
                    ? later(reviewedUntil, oldest)
                    : KstTime.toDateTime(end)
                            .minus(ComplianceDefaults.ACCESS_REVIEW_INTERVAL)
                            .toInstant();
        }
        if (!start.isBefore(end)) {
            throw InvalidInputException.of("from", "kasl.review.error.period-order");
        }
        if (start.isBefore(oldest)) {
            throw InvalidInputException.of("from", "kasl.review.error.period-too-old");
        }
        return new Range(start, end);
    }

    private Scan scan(Instant from, Instant to) {
        List<IpLoginStat> stats = new ArrayList<>();
        List<IpLoginStat> foreign = new ArrayList<>();
        boolean checked = krIpRanges.available();
        for (IpLoginStat stat : queries.loginsByIp(from, to)) {
            Boolean domestic = checked ? domestic(stat.ip()) : null;
            IpLoginStat judged = new IpLoginStat(stat.ip(), domestic, stat.logins(), stat.failures(), stat.accounts(),
                    stat.lastSeenAt());
            stats.add(judged);
            if (Boolean.FALSE.equals(domestic)) {
                foreign.add(judged);
            }
        }
        Map<AccessAnomalyKind, Long> counts = new EnumMap<>(AccessAnomalyKind.class);
        counts.put(AccessAnomalyKind.OFF_HOURS_LOGIN, queries.countOffHoursLogins(from, to));
        counts.put(AccessAnomalyKind.OFF_HOURS_PERSONAL_DATA, queries.countOffHoursPersonalData(from, to));
        counts.put(AccessAnomalyKind.REPEATED_FAILURE, queries.countRepeatedFailures(from, to));
        counts.put(AccessAnomalyKind.BULK_VIEW, queries.countBulkViews(from, to));
        counts.put(AccessAnomalyKind.NEW_IP, queries.countNewIps(from, to));
        counts.put(AccessAnomalyKind.FOREIGN_IP, (long) foreign.size());
        counts.put(AccessAnomalyKind.PERSONAL_DATA_EXPORT, queries.countByAction("personal-data.export", from, to));
        counts.put(AccessAnomalyKind.PASSKEY_ANOMALY, queries.countByAction("auth.passkey.anomaly", from, to));
        return new Scan(counts, stats, foreign, checked);
    }

    /**
     * 국내 IP인지. 공인 주소가 아니면(루프백, 사설 대역, 운영자의 WireGuard 주소) 판정하지 않는다({@code null}).
     */
    private @Nullable Boolean domestic(String ip) {
        InetAddress address;
        try {
            // 감사 로그의 inet 값이라 숫자로 된 주소만 온다. 이름 풀이는 일어나지 않는다.
            address = InetAddress.getByName(ip);
        } catch (UnknownHostException e) {
            return null;
        }
        if (address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress()
                || address.isAnyLocalAddress() || isUniqueLocal(address)) {
            return null;
        }
        return krIpRanges.contains(address);
    }

    private static boolean isUniqueLocal(InetAddress address) {
        return address instanceof Inet6Address && (address.getAddress()[0] & 0xfe) == 0xfc;
    }

    private static List<AnomalyCount> toCounts(Map<AccessAnomalyKind, Long> counts) {
        List<AnomalyCount> result = new ArrayList<>();
        for (AccessAnomalyKind kind : AccessAnomalyKind.values()) {
            result.add(new AnomalyCount(kind, counts.getOrDefault(kind, 0L)));
        }
        return result;
    }

    private static <T> List<T> limit(List<T> items) {
        return items.size() <= LIST_LIMIT ? List.copyOf(items) : List.copyOf(items.subList(0, LIST_LIMIT));
    }

    private static Instant later(Instant left, Instant right) {
        return left.isAfter(right) ? left : right;
    }

    private static Instant earlier(Instant left, Instant right) {
        return left.isBefore(right) ? left : right;
    }

    private record Range(Instant from, Instant to) {
    }

    /**
     * 점검한 범위.
     *
     * @param until
     *            여기까지는 빈틈 없이 점검했거나 점검할 기록이 없다. 관리자 계정이 없으면 {@code null}
     * @param unreviewed
     *            끝난 달 가운데 점검하지 않은 기록이 있는 달(이른 것부터)
     */
    private record Coverage(@Nullable Instant until, List<YearMonth> unreviewed) {
    }

    private record Scan(Map<AccessAnomalyKind, Long> counts, List<IpLoginStat> loginsByIp,
            List<IpLoginStat> foreignIps, boolean foreignIpChecked) {
    }
}
