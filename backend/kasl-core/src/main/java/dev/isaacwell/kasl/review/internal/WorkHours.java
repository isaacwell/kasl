package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery.Rule;
import dev.isaacwell.kasl.audit.AuditLogQuery.WorkTime;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.auth.AdminAccount;
import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.TextInputs;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.review.WorkHoursSource;
import dev.isaacwell.kasl.review.WorkHoursViews.ExemptionCandidate;
import dev.isaacwell.kasl.review.WorkHoursViews.ExemptionView;
import dev.isaacwell.kasl.review.WorkHoursViews.WorkDayView;
import dev.isaacwell.kasl.review.WorkHoursViews.WorkHoursPage;
import dev.isaacwell.kasl.review.WorkHoursViews.WorkHoursStatus;
import dev.isaacwell.kasl.review.WorkHoursViews.WorkHoursVersion;
import dev.isaacwell.kasl.review.internal.WorkHoursRepository.Exemption;
import dev.isaacwell.kasl.review.internal.WorkHoursRepository.Version;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/**
 * 근무 시간 외 판정의 기관 근무 시간과 계정별 제외.
 *
 * <ul>
 * <li>기관 근무 시간은 요일마다 시작·끝(하루에 시간대 하나)과 쉬는 요일, 휴일을 근무 시간 외로 볼지다. 최고관리자가 화면에서 적용 시작일과 함께 새 기준을 더하고, 지난 기간은 그때의 기준으로 판정한다.
 * 처음 기준은 설정 파일({@code kasl.review.anomaly.*})의 값이고 앱이 처음 뜰 때 한 번 넣는다(그 뒤 설정 파일을 바꿔도 판정은 바뀌지 않는다).
 * <li>이미 적용된 기준(지금 기준과 지난 기준)은 지울 수 없다(휴일 표와 같은 규칙): 지난 기록의 판정이 바뀌면 이상 징후를 숨길 수 있다. 앞으로 적용될 기준만 지운다.
 * <li>기관 전체를 끄는 것(24시간 운영 기관 등)은 판정하지 않는 기준을 더하는 것이고 사유가 꼭 있다. 계정 하나를 빼는 것(교대 근무자 등)은 저장한 때부터 다시 판정하게 할 때까지다. 둘 다 이력이
 * 남고 지난 기간의 판정은 그때의 상태로 한다.
 * <li>근무 시간 외는 법이 정한 위반 기준이 아니라 접속기록 점검에서 확인할 기록을 고르는 기준이다(안전성 확보조치 기준 제8조 ②, 안내서의 "업무시간 외 접속" 예시). 판정을 꺼도 다른 이상 징후(반복
 * 실패, 대량 조회, 새 IP 등)는 그대로 본다.
 * </ul>
 *
 * 바꾼 일은 모두 감사 로그에 남는다. 바꾸는 API는 최고관리자와 재인증이 필요하다.
 */
public class WorkHours {

    /** 처음 값을 넣는 일의 감사 로그 행위자 이름({@code kasl.audit.system.work-hours-config}). */
    public static final String CONFIG_ACTOR = "work-hours-config";

    /** 처음 값(설정 파일)의 적용 시작. 그 앞의 기록도 이 기준으로 판정한다. */
    static final Instant CONFIG_FROM = Instant.EPOCH;

    /** 적용 시작일로 고를 수 있는 날: 오늘부터 이만큼(해) 뒤까지. 잘못 적은 연도를 막는다. */
    static final int EFFECTIVE_RANGE_YEARS = 1;

    /** 사유의 최대 길이. */
    static final int REASON_MAX = 500;

    private static final Pattern TIME = Pattern.compile("([01]\\d|2[0-4]):([0-5]\\d)");

    private static final int MINUTES_PER_HOUR = 60;

    private static final int MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR;

    private final ReviewSettings settings;

    private final WorkHoursRepository repository;

    private final AdminAccounts accounts;

    private final AuditLog auditLog;

    private final Clock clock;

    /**
     * @param settings
     *            처음 값(설정 파일의 근무 시간·주말·휴일)
     * @param repository
     *            기준 이력과 계정별 제외
     * @param accounts
     *            판정에서 뺄 계정
     * @param auditLog
     *            감사 로그
     * @param clock
     *            현재 시각의 출처
     */
    public WorkHours(ReviewSettings settings, WorkHoursRepository repository, AdminAccounts accounts,
            AuditLog auditLog, Clock clock) {
        this.settings = settings;
        this.repository = repository;
        this.accounts = accounts;
        this.auditLog = auditLog;
        this.clock = clock;
    }

    /**
     * 판정의 기준 이력(적용 시작 순). 아직 처음 값을 넣지 않았으면 설정 파일의 값 하나다.
     */
    @Transactional(readOnly = true)
    public List<Rule> rules() {
        List<Version> versions = repository.versions();
        if (versions.isEmpty()) {
            return List.of(initialRule());
        }
        return versions.stream()
                .map(version -> new Rule(version.effectiveFrom(), version.enabled(), version.holidaysOff(), version
                        .days()))
                .toList();
    }

    /**
     * 판정에서 뺀 계정과 그 기간.
     */
    @Transactional(readOnly = true)
    public List<AuditLogQuery.Exemption> exemptions() {
        return repository.exemptions()
                .stream()
                .map(exemption -> new AuditLogQuery.Exemption(exemption.adminId(), exemption.startedAt(), exemption
                        .endedAt()))
                .toList();
    }

    /**
     * 처음 값이 아직 없으면 설정 파일의 값으로 넣는다. 앱이 뜰 때와 기준을 더하기 전에 부른다. 여러 앱이 함께 불러도 한 번만 들어간다.
     *
     * @return 넣었는지
     */
    @Transactional
    public boolean ensureInitial() {
        if (!repository.versions()
                .isEmpty()) {
            return false;
        }
        Rule rule = initialRule();
        Optional<Long> id = repository.insert(rule.from(), rule.enabled(), rule.holidaysOff(), null, rule.days(),
                null);
        if (id.isEmpty()) {
            return false;
        }
        auditLog.record(entry(ReviewAuditAction.WORK_HOURS_CHANGE, id.get(), rule.from(), rule.enabled(), null, rule
                .holidaysOff(), rule.days()).actor(AuditActor.system(CONFIG_ACTOR))
                .channel(AuditChannel.SYSTEM)
                .detail("source", WorkHoursSource.CONFIG.name())
                .build());
        return true;
    }

    /**
     * 지금 적용 중인 기준.
     */
    @Transactional(readOnly = true)
    public WorkHoursVersion current() {
        Instant now = now();
        return view(currentOf(versionsOrInitial(), now), true, now);
    }

    /**
     * 지금 적용 중인 기관 근무 시간을 처리방침 사실의 값으로 적는다({@code PolicyImports.FACT_WORK_HOURS}): 판정하지 않으면 {@code off}, 아니면
     * {@code mon=09:00-18:00,tue=…}(쉬는 요일은 빠진다)와 {@code ;holidays-off}·{@code ;holidays-on}. 내부 관리계획 8호의 근무 시간에 미리 채우고,
     * 기준이 바뀌면 시행 중인 계획에 "갱신 필요"를 띄운다.
     */
    @Transactional(readOnly = true)
    public String policyFact() {
        Version current = currentOf(versionsOrInitial(), now());
        if (!current.enabled()) {
            return "off";
        }
        List<String> days = new ArrayList<>();
        for (DayOfWeek day : DayOfWeek.values()) {
            WorkTime time = current.days()
                    .get(day);
            if (time != null) {
                days.add(day.name()
                        .substring(0, 3)
                        .toLowerCase(Locale.ROOT) + "=" + formatTime(time.startMinute()) + "-"
                        + formatTime(time
                                .endMinute()));
            }
        }
        return String.join(",", days) + (current.holidaysOff() ? ";holidays-off" : ";holidays-on");
    }

    /**
     * 근무 시간 화면의 자료.
     */
    @Transactional(readOnly = true)
    public WorkHoursPage page() {
        Instant now = now();
        LocalDate today = KstTime.today(clock);
        List<Version> versions = versionsOrInitial();
        Version current = currentOf(versions, now);
        List<WorkHoursVersion> views = new ArrayList<>();
        for (Version version : versions.reversed()) {
            views.add(view(version, version.id() == current.id(), now));
        }
        List<Exemption> exemptions = repository.exemptions();
        Set<Long> exempted = new HashSet<>();
        List<ExemptionView> exemptionViews = new ArrayList<>();
        for (Exemption exemption : exemptions.reversed()) {
            if (exemption.endedAt() == null) {
                exempted.add(exemption.adminId());
            }
            exemptionViews.add(new ExemptionView(exemption.id(), exemption.adminId(), exemption.adminName(),
                    exemption.reason(), exemption.startedAt(), exemption.startedByName(), exemption.endedAt(),
                    exemption.endedByName()));
        }
        exemptionViews.sort(Comparator.comparing((ExemptionView view) -> view.endedAt() != null));
        List<ExemptionCandidate> candidates = accounts.list()
                .stream()
                .filter(account -> !exempted.contains(account.id()))
                .map(account -> new ExemptionCandidate(account.id(), account.displayName(), account.roleName()))
                .toList();
        return new WorkHoursPage(today, today.plusYears(EFFECTIVE_RANGE_YEARS), view(current, true, now), views,
                exemptionViews, candidates);
    }

    /**
     * 접속기록 점검 화면의 요약: 지금 기준과 점검 기간 안의 바뀜, 기간에 판정에서 뺀 계정 수.
     *
     * @param from
     *            점검 기간의 시작(포함)
     * @param to
     *            점검 기간의 끝(제외)
     */
    @Transactional(readOnly = true)
    public WorkHoursStatus status(Instant from, Instant to) {
        List<Version> versions = versionsOrInitial();
        Version current = currentOf(versions, now());
        boolean changed = false;
        boolean disabled = false;
        for (int i = 0; i < versions.size(); i++) {
            Version version = versions.get(i);
            Instant start = i == 0 ? Instant.MIN : version.effectiveFrom();
            Instant end = i + 1 < versions.size()
                    ? versions.get(i + 1)
                            .effectiveFrom()
                    : Instant.MAX;
            boolean overlaps = start.isBefore(to) && end.isAfter(from);
            if (overlaps && !version.enabled()) {
                disabled = true;
            }
            if (i > 0 && version.effectiveFrom()
                    .isAfter(from) && version.effectiveFrom()
                            .isBefore(to)) {
                changed = true;
            }
        }
        Set<Long> exempted = new HashSet<>();
        for (Exemption exemption : repository.exemptions()) {
            Instant ended = exemption.endedAt();
            if (exemption.startedAt()
                    .isBefore(to) && (ended == null || ended.isAfter(from))) {
                exempted.add(exemption.adminId());
            }
        }
        return new WorkHoursStatus(current.enabled(), current.reason(), current.holidaysOff(), days(current.days()),
                disabled, changed, exempted.size());
    }

    /**
     * 새 기준을 적용 시작일과 함께 더한다. 지금 기준은 그대로 두고 그 날부터 새 기준으로 판정한다.
     *
     * @throws InvalidInputException
     *             적용 시작일이 오늘 전이거나 너무 뒤일 때, 같은 날 시작하는 기준이 이미 있을 때, 끄는데 사유가 없을 때, 요일이 겹치거나 시각이 틀렸을 때
     */
    @Transactional
    public WorkHoursVersion change(AdminPrincipal admin, WorkHoursRequest request) {
        LocalDate today = KstTime.today(clock);
        LocalDate effectiveOn = request.effectiveOn();
        if (effectiveOn.isBefore(today)) {
            throw InvalidInputException.of("effectiveOn", "kasl.review.error.work-hours-past-date");
        }
        if (effectiveOn.isAfter(today.plusYears(EFFECTIVE_RANGE_YEARS))) {
            throw InvalidInputException.of("effectiveOn", "kasl.review.error.work-hours-range",
                    EFFECTIVE_RANGE_YEARS);
        }
        String reason = request.reason() == null
                ? null
                : request.reason()
                        .strip();
        if (request.enabled()) {
            reason = null;
        } else if (reason == null || reason.isEmpty()) {
            throw InvalidInputException.of("reason", "kasl.review.error.work-hours-reason");
        } else if (reason.length() > REASON_MAX || TextInputs.containsNul(reason)) {
            throw InvalidInputException.of("reason", "kasl.review.error.work-hours-reason-length", REASON_MAX);
        }
        Map<DayOfWeek, WorkTime> days = parseDays(request.days());
        ensureInitial();
        Instant now = now();
        Instant from = effectiveOn.equals(today) ? now : KstTime.startOfDay(effectiveOn);
        long id = repository.insert(from, request.enabled(), request.holidaysOff(), reason, days, Reviewer.of(admin))
                .orElseThrow(() -> InvalidInputException.of("effectiveOn", "kasl.review.error.work-hours-duplicate"));
        auditLog.record(entry(ReviewAuditAction.WORK_HOURS_CHANGE, id, from, request.enabled(), reason, request
                .holidaysOff(), days).detail("source", WorkHoursSource.ADMIN.name())
                .build());
        Version saved = repository.versions()
                .stream()
                .filter(version -> version.id() == id)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("방금 넣은 기준이 없습니다: " + id));
        return view(saved, !from.isAfter(now), now);
    }

    /**
     * 아직 적용되지 않은 기준을 지운다.
     *
     * @throws NotFoundException
     *             그런 기준이 없을 때
     * @throws ConflictException
     *             이미 적용된 기준(지금 기준, 지난 기준, 처음 값)일 때
     */
    @Transactional
    public void remove(long id) {
        Version version = repository.versions()
                .stream()
                .filter(candidate -> candidate.id() == id)
                .findFirst()
                .orElseThrow(NotFoundException::new);
        if (version.source() == WorkHoursSource.CONFIG || !version.effectiveFrom()
                .isAfter(now())) {
            throw new ConflictException("kasl.review.error.work-hours-past");
        }
        repository.delete(id);
        auditLog.record(entry(ReviewAuditAction.WORK_HOURS_CANCEL, id, version.effectiveFrom(), version.enabled(),
                version.reason(), version.holidaysOff(), version.days()).build());
    }

    /**
     * 관리자 계정 하나를 지금부터 판정에서 뺀다.
     *
     * @throws InvalidInputException
     *             계정이 없거나, 이미 뺀 계정이거나, 사유가 없을 때
     */
    @Transactional
    public ExemptionView exempt(AdminPrincipal admin, WorkHoursExemptionRequest request) {
        String reason = request.reason()
                .strip();
        if (reason.isEmpty()) {
            throw InvalidInputException.of("reason", "kasl.review.error.work-hours-reason");
        }
        if (reason.length() > REASON_MAX || TextInputs.containsNul(reason)) {
            throw InvalidInputException.of("reason", "kasl.review.error.work-hours-reason-length", REASON_MAX);
        }
        AdminAccount account;
        try {
            account = accounts.get(request.adminId());
        } catch (NotFoundException e) {
            throw InvalidInputException.of("adminId", "kasl.review.error.work-hours-account");
        }
        Instant now = now();
        Reviewer starter = Reviewer.of(admin);
        long id = repository.insertExemption(account.id(), account.displayName(), reason, now, starter)
                .orElseThrow(() -> InvalidInputException.of("adminId",
                        "kasl.review.error.work-hours-exempt-duplicate"));
        auditLog.record(AuditEntry.builder(ReviewAuditAction.WORK_HOURS_EXEMPT)
                .target("admin-user", account.id(), account.displayName())
                .detail("exemption", id)
                .detail("reason", reason)
                .build());
        return new ExemptionView(id, account.id(), account.displayName(), reason, now, starter.name(), null, null);
    }

    /**
     * 판정에서 뺀 계정을 지금부터 다시 판정하게 한다.
     *
     * @throws NotFoundException
     *             그런 제외가 없을 때
     * @throws ConflictException
     *             이미 끝난 제외일 때
     */
    @Transactional
    public ExemptionView endExemption(AdminPrincipal admin, long id) {
        Exemption exemption = repository.findExemption(id)
                .orElseThrow(NotFoundException::new);
        Instant now = now();
        Reviewer ender = Reviewer.of(admin);
        if (!repository.endExemption(id, now, ender)) {
            throw new ConflictException("kasl.review.error.work-hours-exempt-ended");
        }
        auditLog.record(AuditEntry.builder(ReviewAuditAction.WORK_HOURS_EXEMPT_END)
                .target("admin-user", exemption.adminId(), exemption.adminName())
                .detail("exemption", id)
                .detail("reason", exemption.reason())
                .build());
        return new ExemptionView(id, exemption.adminId(), exemption.adminName(), exemption.reason(), exemption
                .startedAt(), exemption.startedByName(), now, ender.name());
    }

    /**
     * 시각 글자({@code HH:mm}, {@code 24:00})를 0시부터의 분으로 읽는다.
     *
     * @return 분. 모양이 틀렸거나 24:00을 넘으면 비어 있다
     */
    static Optional<Integer> parseTime(String value) {
        Matcher matcher = TIME.matcher(value.strip());
        if (!matcher.matches()) {
            return Optional.empty();
        }
        int minute = Integer.parseInt(matcher.group(1)) * MINUTES_PER_HOUR + Integer.parseInt(matcher.group(2));
        return minute > MINUTES_PER_DAY ? Optional.empty() : Optional.of(minute);
    }

    /**
     * 0시부터의 분을 {@code HH:mm}로 쓴다(자정은 {@code 24:00}).
     */
    static String formatTime(int minute) {
        return "%02d:%02d".formatted(minute / MINUTES_PER_HOUR, minute % MINUTES_PER_HOUR);
    }

    private static Map<DayOfWeek, WorkTime> parseDays(List<WorkHoursRequest.WorkDay> requested) {
        Map<DayOfWeek, WorkTime> days = new EnumMap<>(DayOfWeek.class);
        for (WorkHoursRequest.WorkDay day : requested) {
            String field = "days." + day.day()
                    .name();
            if (days.containsKey(day.day())) {
                throw InvalidInputException.of(field, "kasl.review.error.work-hours-day-duplicate");
            }
            Optional<Integer> start = parseTime(day.start());
            Optional<Integer> end = parseTime(day.end());
            if (start.isEmpty() || end.isEmpty() || start.get() >= MINUTES_PER_DAY) {
                throw InvalidInputException.of(field, "kasl.review.error.work-hours-time");
            }
            if (start.get() >= end.get()) {
                throw InvalidInputException.of(field, "kasl.review.error.work-hours-order");
            }
            days.put(day.day(), new WorkTime(start.get(), end.get()));
        }
        return days;
    }

    private static List<WorkDayView> days(Map<DayOfWeek, WorkTime> days) {
        List<WorkDayView> views = new ArrayList<>();
        for (DayOfWeek day : DayOfWeek.values()) {
            WorkTime time = days.get(day);
            if (time != null) {
                views.add(new WorkDayView(day, formatTime(time.startMinute()), formatTime(time.endMinute())));
            }
        }
        return views;
    }

    /** 설정 파일의 처음 값: 매일 같은 근무 시간, 주말을 근무 시간 외로 보면 토·일요일은 쉬는 요일. */
    private Rule initialRule() {
        Map<DayOfWeek, WorkTime> days = new EnumMap<>(DayOfWeek.class);
        WorkTime time = new WorkTime(settings.workStartHour() * MINUTES_PER_HOUR, settings.workEndHour()
                * MINUTES_PER_HOUR);
        for (DayOfWeek day : DayOfWeek.values()) {
            boolean weekend = day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY;
            if (!weekend || !settings.weekendOffHours()) {
                days.put(day, time);
            }
        }
        return new Rule(CONFIG_FROM, true, settings.holidayOffHours(), days);
    }

    /** 저장된 기준. 아직 없으면 설정 파일의 처음 값 하나(id 0). */
    private List<Version> versionsOrInitial() {
        List<Version> versions = repository.versions();
        if (!versions.isEmpty()) {
            return versions;
        }
        Rule rule = initialRule();
        return List.of(new Version(0, rule.from(), rule.enabled(), rule.holidaysOff(), null, rule.days(),
                WorkHoursSource.CONFIG, rule.from(), null));
    }

    /** 그 시각에 적용 중인 기준. 처음 기준보다 앞이면 처음 기준이다. */
    private static Version currentOf(List<Version> versions, Instant at) {
        Version current = versions.get(0);
        for (Version version : versions) {
            if (!version.effectiveFrom()
                    .isAfter(at)) {
                current = version;
            }
        }
        return current;
    }

    private static WorkHoursVersion view(Version version, boolean current, Instant now) {
        boolean removable = version.source() == WorkHoursSource.ADMIN && version.effectiveFrom()
                .isAfter(now);
        return new WorkHoursVersion(version.id(), version.effectiveFrom(), version.enabled(), version.reason(),
                version.holidaysOff(), days(version.days()), version.source(), version.createdAt(), version
                        .createdByName(),
                current, removable);
    }

    private static AuditEntry.Builder entry(ReviewAuditAction action, long id, Instant from, boolean enabled,
            @Nullable String reason, boolean holidaysOff, Map<DayOfWeek, WorkTime> days) {
        // 요일마다 나눠 남긴다: 감사 로그가 요일의 이름으로 보인다
        Map<String, String> times = new LinkedHashMap<>();
        for (WorkDayView day : days(days)) {
            times.put(day.day()
                    .name(), day.start() + "-" + day.end());
        }
        return AuditEntry.builder(action)
                .target("work-hours", id)
                .detail("effectiveFrom", from.toString())
                .detail("enabled", enabled)
                .detail("reason", reason)
                .detail("holidaysOff", holidaysOff)
                .detail("days", times);
    }

    /** 지금. DB의 시각 정밀도(마이크로초)에 맞춘다. */
    private Instant now() {
        return clock.instant()
                .truncatedTo(ChronoUnit.MICROS);
    }
}
