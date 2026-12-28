package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.privacy.OnlinePrivacyRequests;
import dev.isaacwell.kasl.privacy.PrivacyRequests;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 정보주체 요구를 운영 알림 메일로 알린다.
 *
 * <p>
 * 답할 기한은 받은 날부터 10일이고(개인정보 보호법 시행령 제41조 ④ 등) 홈페이지의 요구 화면은 관리자가 없는 동안에도 요구를 받는다. 점검 알림은 관리자 화면을 열어야 보이므로, 새로 받은 요구와 기한이
 * 닥친 요구는 메일로도 알린다.
 *
 * <ul>
 * <li><b>새 요구</b>: 홈페이지로 받고 본인 확인 전인 요구({@link PrivacyRequests#onlineNew()}). 새로 받은 것이 있으면 다음 실행에서 알리고, 남아 있는 동안
 * {@link #NEW_INTERVAL}마다 다시 알린다.
 * <li><b>기한</b>: 기한이 {@link PrivacyFeature#REQUEST_ALERT_DAYS_BEFORE}일 안이거나 지난 요구({@link PrivacyRequests#due()}). 남아 있는
 * 동안 {@link #DUE_INTERVAL}마다 알린다.
 * </ul>
 *
 * <p>
 * 메일에는 건수와 날짜만 넣는다. 요구한 사람과 내용, 보류가 걸렸는지는 넣지 않는다.
 */
public class PrivacyRequestAlerts {

    /** 본인 확인 전인 요구가 남아 있는 동안 다시 알리는 간격. */
    public static final Duration NEW_INTERVAL = Duration.ofDays(3);

    /** 기한이 닥친 요구가 남아 있는 동안 다시 알리는 간격. */
    public static final Duration DUE_INTERVAL = Duration.ofDays(1);

    /** 운영 알림 메일의 종류: 홈페이지로 받은 새 요구. */
    public static final String NEW_KIND = "privacy-request-new";

    /** 운영 알림 메일의 종류: 기한이 닥친 요구. */
    public static final String DUE_KIND = "privacy-request-due";

    private static final Duration SLACK = Duration.ofMinutes(10);

    private static final String NEW_MAIL = "kasl.mail.ops.privacy-request-new.";

    private static final String DUE_MAIL = "kasl.mail.ops.privacy-request-due.";

    private final PrivacyRequests requests;

    private final PrivacyRequestRepository repository;

    private final @Nullable RepeatedOpsAlerts opsAlerts;

    private final Clock clock;

    /**
     * @param requests
     *            정보주체 요구
     * @param repository
     *            요구 테이블(마지막으로 받은 시각)
     * @param opsAlerts
     *            되풀이해 알리는 운영 알림 메일. 없으면 메일로 알리지 않는다(점검 알림은 뜬다)
     * @param clock
     *            현재 시각의 출처
     */
    public PrivacyRequestAlerts(PrivacyRequests requests, PrivacyRequestRepository repository,
            @Nullable RepeatedOpsAlerts opsAlerts, Clock clock) {
        this.requests = requests;
        this.repository = repository;
        this.opsAlerts = opsAlerts;
        this.clock = clock;
    }

    /**
     * 알릴 요구가 있으면 운영 알림 메일을 보낸다. 매시 작업이 부른다.
     *
     * @return 이번에 보낸 알림의 수(0~2)
     */
    public int alert() {
        RepeatedOpsAlerts alerts = opsAlerts;
        if (alerts == null || !alerts.enabled()) {
            return 0;
        }
        int sent = 0;
        String at = KstTime.format(clock.instant(), Locale.KOREAN);
        OnlinePrivacyRequests online = requests.onlineNew();
        LocalDate onlineDue = online.earliestDue();
        Instant latest = repository.latestOnlineNew();
        if (online.count() > 0 && onlineDue != null && latest != null && alerts.sendIfDueOrNew(
                PrivacyAuditAction.REQUEST_NEW_ALERT, "privacy-request-new-alert", NEW_KIND, NEW_INTERVAL, SLACK,
                latest, MailTemplate.builder(NEW_MAIL + "subject")
                        .paragraph(NEW_MAIL + "body")
                        .fact("kasl.mail.ops.common.at", at)
                        .fact(NEW_MAIL + "count", String.valueOf(online.count()))
                        .fact(NEW_MAIL + "earliest", KstTime.formatDate(onlineDue, Locale.KOREAN))
                        .paragraph(NEW_MAIL + "action")
                        .build(),
                Map.of("count", online.count(), "earliest", onlineDue.toString()))) {
            sent++;
        }
        PrivacyRequests.Due due = requests.due();
        LocalDate earliest = due.earliest();
        int count = due.soon() + due.overdue();
        if (count > 0 && earliest != null && alerts.sendIfDue(PrivacyAuditAction.REQUEST_DUE_ALERT,
                "privacy-request-due-alert", DUE_KIND, DUE_INTERVAL, SLACK, MailTemplate.builder(DUE_MAIL + "subject")
                        .paragraph(DUE_MAIL + "body")
                        .fact("kasl.mail.ops.common.at", at)
                        .fact(DUE_MAIL + "soon", String.valueOf(due.soon()))
                        .fact(DUE_MAIL + "overdue", String.valueOf(due.overdue()))
                        .fact(DUE_MAIL + "earliest", KstTime.formatDate(earliest, Locale.KOREAN))
                        .paragraph(DUE_MAIL + "action")
                        .build(),
                Map.of("soon", due.soon(), "overdue", due.overdue(), "earliest", earliest.toString()))) {
            sent++;
        }
        return sent;
    }
}
