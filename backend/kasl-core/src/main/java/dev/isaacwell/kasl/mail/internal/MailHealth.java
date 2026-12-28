package dev.isaacwell.kasl.mail.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 메일 장애 상태: "지금 메일을 보낼 수 있는가".
 *
 * <p>
 * 최근 발송 결과로 판정한다. 연속 실패가 기준({@code kasl.mail.outage-threshold})에 닿으면 장애로 보고, 한 번 성공하면 푼다. 복구 코드 요청처럼 발송 결과를 기다리지 않고 답해야
 * 하는 흐름은 이 상태만 본다. 값은 DB({@code kasl.mail_health})에 한 행으로 두어 앱 여러 개가 같은 답을 낸다.
 *
 * <p>
 * 장애 상태에서 보낼 메일이 하나도 없으면 성공으로 풀릴 기회도 없다. 그래서 마지막 실패 뒤 {@code kasl.mail.outage-probe-interval}이 지나면 다시 보내 보게 허용한다(그 발송이
 * 또 실패하면 다시 장애 상태가 이어진다).
 *
 * <p>
 * 결과 기록은 부른 쪽의 트랜잭션과 따로 커밋한다.
 */
public class MailHealth {

    private final MailHealthRepository repository;

    private final TransactionTemplate newTransaction;

    private final AuditLog auditLog;

    private final Clock clock;

    private final int outageThreshold;

    private final Duration probeInterval;

    /**
     * @param jdbcClient
     *            DB 연결
     * @param transactionManager
     *            결과를 따로 커밋하는 데 쓴다
     * @param auditLog
     *            감사 로그(장애 상태가 된 때를 남긴다)
     * @param clock
     *            현재 시각의 출처
     * @param outageThreshold
     *            장애로 보는 연속 실패 횟수
     * @param probeInterval
     *            장애 상태에서 다시 보내 보게 허용하기까지의 시간
     */
    public MailHealth(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, AuditLog auditLog,
            Clock clock, int outageThreshold, Duration probeInterval) {
        this.repository = new MailHealthRepository(jdbcClient);
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.auditLog = auditLog;
        this.clock = clock;
        this.outageThreshold = outageThreshold;
        this.probeInterval = probeInterval;
    }

    /**
     * 지금 메일을 보낼 수 있다고 보는지.
     */
    public boolean isAvailable() {
        return status().available();
    }

    /**
     * 지금 상태. 관리자 화면과 운영 알림이 쓴다.
     */
    public MailHealthStatus status() {
        Instant now = clock.instant();
        return repository.read()
                .map(row -> {
                    Instant lastFailureAt = row.lastFailureAt();
                    boolean outage = row.consecutiveFailures() >= outageThreshold && lastFailureAt != null
                            && lastFailureAt.plus(probeInterval)
                                    .isAfter(now);
                    return new MailHealthStatus(!outage, row.consecutiveFailures(), row.lastSuccessAt(),
                            lastFailureAt);
                })
                .orElseGet(() -> new MailHealthStatus(true, 0, null, null));
    }

    /**
     * 한 통을 보냈다. 연속 실패를 지운다.
     */
    public void recordSuccess() {
        Instant now = clock.instant();
        newTransaction.executeWithoutResult(status -> repository.recordSuccess(now));
    }

    /**
     * 메일 서비스나 설정의 문제로 한 통을 보내지 못했다(받는 주소만 거절된 것과, 여러 사람에게 보내는 묶음의 실패는 알리지 않는다). 연속 실패가 기준에 닿은 순간을 감사 로그에 남긴다.
     */
    public void recordFailure() {
        Instant now = clock.instant();
        Integer failures = newTransaction.execute(status -> repository.recordFailure(now));
        if (failures != null && failures == outageThreshold) {
            auditLog.recordInNewTransaction(AuditEntry.builder(MailAuditAction.OUTAGE)
                    .actor(AuditActor.system("mail"))
                    .detail("consecutive_failures", failures)
                    .build());
        }
    }
}
