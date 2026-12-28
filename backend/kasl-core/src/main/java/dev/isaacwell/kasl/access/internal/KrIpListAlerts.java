package dev.isaacwell.kasl.access.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.status.HostJobState;
import dev.isaacwell.kasl.status.OpsAlerts;
import dev.isaacwell.kasl.status.internal.HostJobStatus;
import dev.isaacwell.kasl.status.internal.HostJobStatusReader;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 국내 IP 목록의 문제를 운영 알림 메일로 알린다 ({@code docs/environment/roles/kr-ip.md}).
 *
 * <p>
 * 서버의 갱신 작업은 메일을 보내지 않고 결과를 파일({@code status/kr-ip-ranges.json})로만 남기므로, 앱이 그 파일을 읽어 보낸다. 호스트가 직접 보내는 메일은 디스크와 재시작 반복
 * 알림뿐이다.
 *
 * <ul>
 * <li><b>갱신 거부</b>({@code rejected}): 새 목록의 대역 수가 직전과 5% 넘게 달라 서버 작업이 목록을 바꾸지 않았다. 결과 하나에 한 번 알린다.
 * <li><b>60일 넘은 실패</b>({@code failed}): 서버 작업은 마지막 성공에서 60일이 지나야 결과를 실패로 적는다. 결과 하나에 한 번 알린다(주 1회 작업이므로 풀릴 때까지 주에 한 번).
 * <li><b>목록 없음</b>: 파일 경로는 설정했는데 앱이 쓸 목록이 없고 "관리자 접속은 국내 IP만"이 켜져 있다. 이때는 규칙이 적용되지 않아 국외 접속이 막히지 않으므로 하루에 한 번 알린다.
 * </ul>
 *
 * <p>
 * "이미 알렸는가"는 감사 로그의 발송 기록({@code access.kr-list.alert}, 대상 id가 알림의 고유값)으로 판단한다. 앱이 다시 떠도, 앱이 여러 개여도 같은 알림이 두 번 나가지 않는다.
 */
public class KrIpListAlerts {

    /** 국내 IP 목록 갱신 작업의 이름({@code status/kr-ip-ranges.json}). */
    public static final String JOB = "kr-ip-ranges";

    private static final String TARGET = "kr-ip-list";

    private final KrIpRanges krIpRanges;

    private final IpAccess ipAccess;

    private final HostJobStatusReader statusReader;

    private final OpsAlerts opsAlerts;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param krIpRanges
     *            국내 IP 목록
     * @param ipAccess
     *            IP 접근 제어("국내만" 설정)
     * @param statusReader
     *            서버 작업 결과
     * @param opsAlerts
     *            운영 알림 메일
     * @param auditLog
     *            발송 기록
     * @param transactionManager
     *            메일을 발송 대기에 넣는 것과 발송 기록을 묶는다
     * @param clock
     *            현재 시각의 출처
     */
    public KrIpListAlerts(KrIpRanges krIpRanges, IpAccess ipAccess, HostJobStatusReader statusReader,
            OpsAlerts opsAlerts, AuditLog auditLog, PlatformTransactionManager transactionManager, Clock clock) {
        this.krIpRanges = krIpRanges;
        this.ipAccess = ipAccess;
        this.statusReader = statusReader;
        this.opsAlerts = opsAlerts;
        this.auditLog = auditLog;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * 지금 상태를 보고 아직 알리지 않은 문제를 알린다.
     *
     * @return 이번에 알린 문제의 수
     */
    public int check() {
        int sent = 0;
        Optional<HostJobStatus> status = statusReader.read(JOB);
        if (status.isPresent()) {
            HostJobStatus job = status.get();
            if (job.state() == HostJobState.REJECTED && alertOnce("rejected@" + job.finishedAt(), "kr-ip-rejected",
                    job)) {
                sent++;
            }
            if (job.state() == HostJobState.FAILED && alertOnce("failed@" + job.finishedAt(), "kr-ip-failed", job)) {
                sent++;
            }
        }
        KrIpListStatus list = krIpRanges.status();
        if (list.configured() && !list.available() && ipAccess.domesticOnly()
                && alertOnce("unavailable@" + KstTime.today(clock), "kr-ip-unavailable", null)) {
            sent++;
        }
        return sent;
    }

    private boolean alertOnce(String alertId, String kind, @Nullable HostJobStatus job) {
        long already = auditLog.count(AuditLogQuery.builder()
                .action(AccessAuditAction.KR_LIST_ALERT)
                .target(TARGET, alertId)
                .build());
        if (already > 0) {
            return false;
        }
        Instant now = clock.instant();
        MailTemplate.Builder template = MailTemplate.builder("kasl.mail.ops." + kind + ".subject")
                .paragraph("kasl.mail.ops." + kind + ".body")
                .fact("kasl.mail.ops.common.at", KstTime.format(now, Locale.KOREAN));
        if (job != null) {
            // 작업이 남긴 설명은 대역 수 같은 요약이다. 개인정보나 파일 내용이 들어가지 않는다.
            template.fact("kasl.mail.ops.kr-ip.job-message", job.message());
        }
        transaction.executeWithoutResult(tx -> {
            int recipients = opsAlerts.send(kind, template.build());
            auditLog.record(AuditEntry.builder(AccessAuditAction.KR_LIST_ALERT)
                    .target(TARGET, alertId)
                    .detail("kind", kind)
                    .detail("recipients", recipients)
                    .build());
        });
        return true;
    }
}
