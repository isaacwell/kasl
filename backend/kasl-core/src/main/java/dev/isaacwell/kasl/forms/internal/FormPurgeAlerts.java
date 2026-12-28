package dev.isaacwell.kasl.forms.internal;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 처리하지 않은 폼 제출이 파기되기 전에 미리 알린다.
 *
 * <p>
 * 폼 제출은 처리 상태와 상관없이 보유 기간이 지나면 지운다(개인정보 보호법 제21조: 보유 기간이 지나면 지체 없이 파기). 그래서 아무도 처리하지 않은 문의(접수, 처리 중)도 기한이 되면 답하지 못한 채
 * 사라진다. 파기를 미루지는 않고, 그 전에 처리하게 <b>알린다</b>: 파기 예정 시각이 {@link #ALERT_BEFORE} 안으로 다가온 처리하지 않은 제출이 있으면 점검 알림이 뜨고, 운영 알림을 받는
 * 사람을 설정한 사이트에는 남아 있는 동안 {@link #MAIL_INTERVAL}마다 운영 알림 메일을 보낸다(건수와 가장 이른 파기일만, 제출한 사람과 내용은 넣지 않는다).
 *
 * <p>
 * 보유 기간이 짧은 폼은 접수하자마자 알리지 않게 보유 기간의 절반이 지난 뒤부터 알린다. 법이 정한 값이 아니라 KASL이 고른 값이라 {@code ComplianceDefaults}가 아니라 여기에 둔다.
 */
public class FormPurgeAlerts {

    /** 파기 예정 시각의 며칠 전부터 알릴지. 보유 기간의 절반이 이보다 짧으면 그 절반을 쓴다. */
    public static final Duration ALERT_BEFORE = Duration.ofDays(7);

    /** 남아 있는 동안 운영 알림 메일을 다시 보내는 간격. */
    public static final Duration MAIL_INTERVAL = Duration.ofDays(3);

    /** 운영 알림 메일의 종류. 메일 종류는 {@code ops.form-purge-soon}이다. */
    public static final String ALERT_KIND = "form-purge-soon";

    /** 파기 작업은 하루에 한 번 돈다. 실행 시각이 조금 달라도 메일이 하루 밀리지 않게, 이만큼 일찍 "간격이 지났다"고 본다. */
    private static final Duration SLACK = Duration.ofHours(1);

    private static final String MAIL = "kasl.mail.ops.form-purge-soon.";

    private final FormSubmissionRepository repository;

    private final @Nullable RepeatedOpsAlerts opsAlerts;

    private final Clock clock;

    /**
     * @param repository
     *            제출 기록 저장소
     * @param opsAlerts
     *            되풀이해 알리는 운영 알림 메일. 없으면 메일로 알리지 않는다(점검 알림은 뜬다)
     * @param clock
     *            현재 시각의 출처
     */
    public FormPurgeAlerts(FormSubmissionRepository repository, @Nullable RepeatedOpsAlerts opsAlerts, Clock clock) {
        this.repository = repository;
        this.opsAlerts = opsAlerts;
        this.clock = clock;
    }

    /**
     * 파기가 다가온 처리하지 않은 제출(접수, 처리 중). 점검 알림과 운영 알림 메일이 쓴다.
     */
    public PurgeSoon purgeSoon() {
        FormSubmissionRepository.UnprocessedDue due = repository.unprocessedDue(clock.instant(), ALERT_BEFORE);
        Instant earliest = due.earliestPurgeAt();
        return new PurgeSoon(due.count(), earliest == null
                ? null
                : KstTime.toDateTime(earliest)
                        .toLocalDate());
    }

    /**
     * {@link #purgeSoon}을 폼마다 나눈 것. 점검 알림이 폼마다 하나씩 내서, 그 폼의 메뉴를 볼 수 있는 관리자(제출을 맡은 담당자)의 대시보드에도 뜬다. 폼 이름순.
     */
    public List<FormPurgeSoon> purgeSoonByForm() {
        return repository.unprocessedDueByForm(clock.instant(), ALERT_BEFORE)
                .stream()
                .map(due -> new FormPurgeSoon(due.formKey(), due.count(), KstTime.toDateTime(due.earliestPurgeAt())
                        .toLocalDate()))
                .toList();
    }

    /**
     * 파기가 다가온 처리하지 않은 제출이 있으면 운영 알림 메일로 알린다. 메일은 운영 알림을 받는 사람(운영자)에게만 가고 폼 담당자에게는 보내지 않는다: 담당자는 대시보드의 알림으로 본다. 처음 생겼을 때
     * 한 번, 그 뒤로는 남아 있는 동안 {@link #MAIL_INTERVAL}마다 한 번이다(감사 기록 {@code form.submission.purge-alert}의 발송 시각으로 판단한다). 야간
     * 파기 작업이 지우기 전에 부른다.
     *
     * @return 이번에 알렸으면 참
     */
    public boolean alert() {
        RepeatedOpsAlerts alerts = opsAlerts;
        if (alerts == null || !alerts.enabled()) {
            return false;
        }
        PurgeSoon soon = purgeSoon();
        LocalDate earliest = soon.earliestPurgeOn();
        if (soon.count() == 0 || earliest == null) {
            return false;
        }
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("count", soon.count());
        details.put("earliestPurgeOn", earliest.toString());
        return alerts.sendIfDue(FormAuditAction.PURGE_ALERT, "form-purge-alert", ALERT_KIND, MAIL_INTERVAL, SLACK,
                MailTemplate.builder(MAIL + "subject")
                        .paragraph(MAIL + "body")
                        .fact("kasl.mail.ops.common.at", KstTime.format(clock.instant(), Locale.KOREAN))
                        .fact(MAIL + "count", String.valueOf(soon.count()))
                        .fact(MAIL + "earliest", KstTime.formatDate(earliest, Locale.KOREAN))
                        .paragraph(MAIL + "action")
                        .build(),
                details);
    }

    /**
     * 한 폼의 파기가 다가온 처리하지 않은 제출.
     *
     * @param formKey
     *            폼의 이름
     * @param count
     *            제출 수
     * @param earliestPurgeOn
     *            가장 이른 파기 예정일(한국 시간)
     */
    public record FormPurgeSoon(String formKey, int count, LocalDate earliestPurgeOn) {
    }

    /**
     * 파기가 다가온 처리하지 않은 제출의 요약.
     *
     * @param count
     *            제출 수
     * @param earliestPurgeOn
     *            그 가운데 가장 이른 파기 예정일(한국 시간). 없으면 {@code null}
     */
    public record PurgeSoon(int count, @Nullable LocalDate earliestPurgeOn) {
    }
}
