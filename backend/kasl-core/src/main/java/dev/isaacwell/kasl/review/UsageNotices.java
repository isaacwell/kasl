package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.privacy.DataSubjects.KindCount;
import dev.isaacwell.kasl.review.ReviewViews.UsageNoticeChannelView;
import dev.isaacwell.kasl.review.ReviewViews.UsageNoticeForm;
import dev.isaacwell.kasl.review.ReviewViews.UsageNoticeRecord;
import dev.isaacwell.kasl.review.ReviewViews.UsageNoticeTargetAnswer;
import dev.isaacwell.kasl.review.internal.CoreReviewAlertType;
import dev.isaacwell.kasl.review.internal.ReviewAuditAction;
import dev.isaacwell.kasl.review.internal.ReviewRecordRepository;
import dev.isaacwell.kasl.review.internal.ReviewSettings;
import dev.isaacwell.kasl.review.internal.Reviewer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.transaction.annotation.Transactional;

/**
 * 개인정보 이용·제공 내역 통지 (개인정보 보호법 제20조의2, 시행령 제15조의3): 이 운영 주체가 정보주체에게 알릴 의무가 있는지의 해마다의 답, 알린 기록, 알림.
 *
 * <p>
 * 의무가 있는지는 KASL이 정하지 않는다. 기준(전년도 말 직전 3개월 하루 평균 100만 명의 개인정보, 또는 5만 명의 민감정보·고유식별정보)은 이 사이트가 아니라 운영 주체가 다루는 모든 개인정보로 세기
 * 때문이다. 최고관리자가 기본값 없이 고르고, 답은 {@code kasl_audit.usage_notice_target}에 어느 해의 답인지와 함께 남는다. 같은 해에 다시 고르면 마지막 답이 그 해의 답이다.
 *
 * <p>
 * 알림은 둘이다. 올해의 답이 없고 이 사이트가 개인정보를 보관하는 사람이 {@link ComplianceDefaults#USAGE_NOTICE_MIN_SUBJECTS}명 이상이면 답하라고 알린다(그보다 적으면
 * 이 사이트가 아는 사람만으로는 낮은 쪽 기준에도 닿지 않는다). 마지막 답이 "의무가 있음"이면 알린 기록이 없거나 마지막으로 알린 날부터
 * 1년({@link ComplianceDefaults#USAGE_NOTICE_INTERVAL})이 지났을 때 알린다. 내부 관리계획의 생략 기록은 보지 않는다: 생략한 사이트에 5만 명 이상이 있으면 생략 기록이
 * 틀린 것이다.
 */
@ModuleApi
public class UsageNotices {

    /** 화면에 보일 앞선 답의 수. */
    private static final int ANSWERS_SHOWN = 10;

    /** 알림이 이 사이트가 개인정보를 보관하는 사람의 수를 다시 세기까지의 시간. 알림은 대시보드를 열 때마다 계산해서 그때마다 세지 않는다. */
    static final Duration COUNT_VALIDITY = Duration.ofMinutes(10);

    private final ReviewRecordRepository repository;

    private final AuditLog auditLog;

    private final Supplier<List<UsageNoticeChannel>> channels;

    private final Supplier<List<KindCount>> counts;

    private final BooleanSupplier internalPlanOmitted;

    private final MessageSource messages;

    private final Clock clock;

    private final AtomicReference<@Nullable Counted> counted = new AtomicReference<>();

    /** 세어 둔 합계와 센 시각. */
    private record Counted(long total, Instant at) {
    }

    /**
     * @param repository
     *            점검 기록 저장소
     * @param auditLog
     *            감사 로그
     * @param channels
     *            사이트가 직접 보내는 경로. 선택 모듈의 빈이라 늦게 찾는다
     * @param counts
     *            정보주체 종류마다 지금 보관하는 수
     * @param internalPlanOmitted
     *            내부 관리계획의 생략(정보주체 1만 명 미만)을 기록했는지. 화면의 안내에만 쓴다
     * @param messages
     *            경로 이름의 문구
     * @param clock
     *            현재 시각의 출처
     */
    public UsageNotices(ReviewRecordRepository repository, AuditLog auditLog,
            Supplier<List<UsageNoticeChannel>> channels, Supplier<List<KindCount>> counts,
            BooleanSupplier internalPlanOmitted, MessageSource messages, Clock clock) {
        this.repository = repository;
        this.auditLog = auditLog;
        this.channels = channels;
        this.counts = counts;
        this.internalPlanOmitted = internalPlanOmitted;
        this.messages = messages;
        this.clock = clock;
    }

    /**
     * 화면의 자료: 올해, 앞선 답, 이 사이트가 개인정보를 보관하는 사람의 수, 보내는 경로.
     */
    @Transactional(readOnly = true)
    public UsageNoticeForm form() {
        Locale locale = LocaleContextHolder.getLocale();
        List<UsageNoticeChannelView> channelViews = channels.get()
                .stream()
                .map(channel -> new UsageNoticeChannelView(channel.key(),
                        Objects.requireNonNullElse(messages.getMessage(channel.labelKey(), null, channel.key(), locale),
                                channel.key()),
                        channel.path()))
                .toList();
        List<UsageNoticeTargetAnswer> answers = repository.usageNoticeTargets(ANSWERS_SHOWN);
        int year = year();
        UsageNoticeTarget current = answers.stream()
                .filter(answer -> answer.forYear() == year)
                .map(UsageNoticeTargetAnswer::target)
                .findFirst()
                .orElse(null);
        UsageNoticeTarget last = answers.isEmpty()
                ? null
                : answers.getFirst()
                        .target();
        List<KindCount> kinds = counts.get();
        return new UsageNoticeForm(year, current, last, answers, kinds, remember(kinds), channelViews,
                internalPlanOmitted.getAsBoolean());
    }

    /**
     * 가장 최근 답이 "의무가 있음"인지. 답한 적이 없으면 거짓이다. 해가 바뀌어 올해의 답이 아직 없으면 지난해의 답을 따른다. 회원 메일 경로가 보내기 전에, 회원의 "통지 받지 않기"가 보일지를 정할
     * 때 본다.
     */
    @Transactional(readOnly = true)
    public boolean target() {
        return repository.lastUsageNoticeTarget()
                .map(UsageNoticeTargetAnswer::target)
                .orElse(null) == UsageNoticeTarget.TARGET;
    }

    /**
     * 올해 알릴 의무가 있는지의 답을 적는다. 그때 센 합계를 함께 남긴다.
     *
     * @throws InvalidInputException
     *             답을 고르지 않았을 때
     * @throws ConflictException
     *             화면을 연 뒤 해가 바뀌어 다른 해의 질문에 답했을 때
     */
    @Transactional
    public UsageNoticeTargetAnswer saveTarget(AdminPrincipal admin, UsageNoticeTargetRequest request) {
        UsageNoticeTarget target = request.target();
        if (target == null) {
            throw InvalidInputException.of("target", "kasl.review.error.required");
        }
        int year = year();
        if (request.forYear() != year) {
            throw new ConflictException("kasl.review.error.usage-notice-year");
        }
        long total = remember(counts.get());
        long id = repository.insertUsageNoticeTarget(Reviewer.of(admin), year, target, total);
        auditLog.record(AuditEntry.builder(ReviewAuditAction.USAGE_NOTICE_TARGET_SAVE)
                .target("usage-notice-target", id)
                .detail("for_year", year)
                .detail("target", target.name())
                .detail("counted_total", total)
                .build());
        return repository.lastUsageNoticeTarget()
                .orElseThrow(() -> new IllegalStateException("방금 넣은 답이 없습니다: " + id));
    }

    /**
     * 관리자가 이 사이트 밖에서 한 이용·제공 내역 통지를 적는다. 의무가 있는지와 관계없이 적을 수 있다(답을 바꾸기 전에 한 통지도 남긴다).
     *
     * @throws InvalidInputException
     *             방법이나 내용 요약이 없거나, 통지일이 오늘보다 뒤이거나 받는 범위(10년, {@link ReviewSettings#DATE_INPUT_MAX_AGE})보다 앞일 때
     */
    @Transactional
    public UsageNoticeRecord save(AdminPrincipal admin, UsageNoticeRequest request) {
        UsageNoticeMethod method = request.method();
        if (method == null) {
            throw InvalidInputException.of("method", "kasl.review.error.required");
        }
        String summary = request.summary()
                .strip();
        if (summary.isEmpty()) {
            throw InvalidInputException.of("summary", "kasl.review.error.required");
        }
        LocalDate today = KstTime.today(clock);
        LocalDate noticedOn = request.noticedOn() == null ? today : request.noticedOn();
        if (noticedOn.isAfter(today)) {
            throw InvalidInputException.of("noticedOn", "kasl.review.error.date-future");
        }
        if (noticedOn.isBefore(today.minus(ReviewSettings.DATE_INPUT_MAX_AGE))) {
            throw InvalidInputException.of("noticedOn", "kasl.review.error.period-too-old");
        }
        return insert(admin, noticedOn, method, null, request.recipientCount(), summary, null);
    }

    /**
     * 통지 경로({@link UsageNoticeChannel})가 보낸 가장 최근 통지. 관리자가 직접 적은 기록은 세지 않는다. 보내기 화면은 이것을 관리자에게 보이고, 그 id를
     * {@link #recordSent}에 돌려준다.
     *
     * @param channel
     *            경로 이름
     */
    @Transactional(readOnly = true)
    public Optional<UsageNoticeRecord> lastSent(String channel) {
        return repository.lastUsageNoticeSentBy(channel);
    }

    /**
     * 통지 경로({@link UsageNoticeChannel})가 보낸 통지를 오늘 날짜로 적는다. 경로가 메일을 발송 대기에 넣는 트랜잭션 안에서, <b>메일을 넣기 전에</b> 부른다.
     *
     * <p>
     * 같은 통지가 두 번 나가지 않게 여기서 막는다: 관리자가 확인한 뒤에 같은 경로로 나간 통지가 있으면 예외를 던지고, 경로의 트랜잭션이 통째로 취소된다. 동시에 온 요청은 권고 잠금으로 줄을 세운다.
     * 잠금은 앞 요청의 트랜잭션이 끝날 때 풀리고, 앞 요청의 기록은 그다음 문장에서 보인다(READ COMMITTED는 문장마다 새 스냅숏을 쓴다).
     *
     * @param admin
     *            보낸 최고관리자
     * @param channel
     *            경로 이름
     * @param lastSeenId
     *            관리자가 확인할 때 이 경로의 가장 최근 통지({@link #lastSent})였던 기록의 id. 보낸 적이 없었으면 {@code null}
     * @param recipientCount
     *            보낸 정보주체 수
     * @param summary
     *            내용 요약(경로가 만든다: 대상과 뺀 사람의 수)
     * @param mailBatchId
     *            보낼 메일의 묶음({@code MailOutbox.openBatch}). 전송된 수와 실패한 수를 통지 기록에 보이고, 기록을 지울 때 함께 지운다. 메일로 보내지 않는 경로면
     *            {@code null}
     * @return 남긴 기록
     * @throws UsageNoticeAlreadySentException
     *             관리자가 확인한 뒤에 이 경로로 통지가 이미 나갔을 때(409 {@code usage-notice-already-sent})
     */
    @Transactional
    public UsageNoticeRecord recordSent(AdminPrincipal admin, String channel, @Nullable Long lastSeenId,
            int recipientCount, String summary, @Nullable Long mailBatchId) {
        repository.lockUsageNoticeSending();
        repository.lastUsageNoticeSentBy(channel)
                .filter(last -> !Objects.equals(last.id(), lastSeenId))
                .ifPresent(last -> {
                    throw new UsageNoticeAlreadySentException(last, LocaleContextHolder.getLocale());
                });
        return insert(admin, KstTime.today(clock), UsageNoticeMethod.EMAIL, channel, recipientCount, summary,
                mailBatchId);
    }

    private UsageNoticeRecord insert(AdminPrincipal admin, LocalDate noticedOn, UsageNoticeMethod method,
            @Nullable String channel, int recipientCount, String summary, @Nullable Long mailBatchId) {
        long id = repository.insertUsageNotice(Reviewer.of(admin), noticedOn, method, channel, recipientCount,
                summary, mailBatchId);
        auditLog.record(AuditEntry.builder(ReviewAuditAction.USAGE_NOTICE_SAVE)
                .target("usage-notice", id)
                .detail("noticed_on", noticedOn.toString())
                .detail("method", method.name())
                .detail("channel", channel)
                .detail("recipients", recipientCount)
                .build());
        return repository.findUsageNotice(id)
                .orElseThrow(() -> new IllegalStateException("방금 넣은 통지 기록이 없습니다: " + id));
    }

    /**
     * 이용·제공 내역 통지 기록(통지일이 최근인 것부터).
     */
    @Transactional(readOnly = true)
    public PageResponse<UsageNoticeRecord> list(PageRequestParams page) {
        return PageResponse.of(repository.listUsageNotices(page.offset(), page.size()), page,
                repository.countUsageNotices());
    }

    /**
     * 점검 알림: 올해의 답이 없고 보관하는 사람이 기준 이상이면 {@code target-unanswered}, 마지막 답이 "의무가 있음"인데 통지 기록이 없으면 {@code never-noticed},
     * 마지막 통지일부터 1년(법정 값)이 지나면 {@code interval-passed}.
     */
    public List<ReviewAlert> alerts() {
        List<ReviewAlert> alerts = new ArrayList<>();
        Optional<UsageNoticeTargetAnswer> last = repository.lastUsageNoticeTarget();
        int year = year();
        if (last.isEmpty() || last.get()
                .forYear() != year) {
            long total = recentTotal();
            if (total >= ComplianceDefaults.USAGE_NOTICE_MIN_SUBJECTS) {
                alerts.add(new ReviewAlert(CoreReviewAlertType.USAGE_NOTICE_DUE, "target-unanswered", null, null,
                        List.of(total, String.valueOf(year))));
            }
        }
        if (last.isEmpty() || last.get()
                .target() != UsageNoticeTarget.TARGET) {
            return alerts;
        }
        Optional<LocalDate> noticedOn = repository.lastUsageNoticedOn();
        if (noticedOn.isEmpty()) {
            alerts.add(new ReviewAlert(CoreReviewAlertType.USAGE_NOTICE_DUE, "never-noticed", null, null,
                    List.of(String.valueOf(year))));
            return alerts;
        }
        LocalDate dueOn = noticedOn.get()
                .plus(ComplianceDefaults.USAGE_NOTICE_INTERVAL);
        if (dueOn.isBefore(KstTime.today(clock))) {
            alerts.add(ReviewAlert.dated(CoreReviewAlertType.USAGE_NOTICE_DUE, "interval-passed", dueOn));
        }
        return alerts;
    }

    private int year() {
        return KstTime.today(clock)
                .getYear();
    }

    /** 세어 둔 지 {@link #COUNT_VALIDITY}가 지났으면 다시 센 합계. */
    private long recentTotal() {
        Counted known = counted.get();
        Instant now = clock.instant();
        if (known != null && !now.isBefore(known.at()) && now.isBefore(known.at()
                .plus(COUNT_VALIDITY))) {
            return known.total();
        }
        return remember(counts.get());
    }

    /** 종류의 수를 더한다. 같은 사람이 여러 종류에 있어도 맞춰 볼 값이 없어 여러 번 센다(실제보다 많을 수 있다). */
    private long remember(List<KindCount> kinds) {
        long total = kinds.stream()
                .mapToLong(KindCount::count)
                .sum();
        counted.set(new Counted(total, clock.instant()));
        return total;
    }
}
