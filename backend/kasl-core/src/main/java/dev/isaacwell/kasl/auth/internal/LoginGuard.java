package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminAccountStatus;
import dev.isaacwell.kasl.security.ClientAddress;
import dev.isaacwell.kasl.security.RateLimitExceededException;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 로그인 시도의 제한과 기록: 계정 잠금(기본 5회 실패에 30분), 등록되지 않은 키의 IP 횟수 제한, 실패의 감사 기록.
 *
 * <ul>
 * <li>등록된 키의 검증 실패(틀린 서명, 맞지 않는 user handle 등)는 그 계정의 실패 횟수에 넣는다. 재인증에서 등록되지 않은 키나 다른 계정의 키를 내밀면 로그인한 계정의 실패로 센다. 중지된
 * 계정, 잠긴 계정, 일시 중지한 키, 사용 기간이 지난 계정으로의 시도는 다른 사람이 일부러 잠금을 늘리지 못하게 세지 않고 감사 기록만 남긴다.
 * <li>로그인할 때 등록되지 않은 키는 계정을 알 수 없으므로 방문자 IP별로 센다.
 * <li>실패 횟수와 감사 기록은 <b>별도 트랜잭션</b>으로 바로 커밋한다. 검증 실패는 예외로 끝나므로 부른 쪽의 트랜잭션에 묶이면 함께 되돌려진다.
 * </ul>
 */
public class LoginGuard {

    /** 등록되지 않은 키로 시도할 수 있는 횟수(IP별). 넘으면 로그인 시작부터 429다. */
    public static final RateLimitPolicy UNKNOWN_KEY_POLICY = RateLimitPolicy.of("admin-login-unknown-key", 10,
            Duration.ofMinutes(30));

    private static final String TARGET_TYPE = "admin";

    private final JdbcClient jdbcClient;

    private final TransactionTemplate newTransaction;

    private final AuditLog auditLog;

    private final RateLimiter rateLimiter;

    private final ApplicationEventPublisher events;

    private final Clock clock;

    private final AuthSettings settings;

    /**
     * @param jdbcClient
     *            DB 연결
     * @param transactionManager
     *            실패 횟수를 따로 커밋하는 데 쓴다
     * @param auditLog
     *            감사 로그
     * @param rateLimiter
     *            횟수 제한기
     * @param events
     *            보안 알림 이벤트를 내는 곳
     * @param clock
     *            현재 시각의 출처
     * @param settings
     *            인증 설정
     */
    public LoginGuard(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, AuditLog auditLog,
            RateLimiter rateLimiter, ApplicationEventPublisher events, Clock clock, AuthSettings settings) {
        this.jdbcClient = jdbcClient;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.auditLog = auditLog;
        this.rateLimiter = rateLimiter;
        this.events = events;
        this.clock = clock;
        this.settings = settings;
    }

    /**
     * 이 IP가 등록되지 않은 키로 너무 많이 시도했으면 막는다.
     *
     * @throws RateLimitExceededException
     *             한도를 넘었을 때(429)
     */
    public void requireIpAllowed(ClientAddress client) {
        RateLimitResult result = rateLimiter.peek(UNKNOWN_KEY_POLICY, client.rateLimitKey());
        if (!result.allowed()) {
            throw new RateLimitExceededException(result);
        }
    }

    /**
     * 등록되지 않은 키로 시도했다. IP별로 센다.
     */
    public void unknownKey(ClientAddress client, AuthAuditAction action) {
        rateLimiter.hit(UNKNOWN_KEY_POLICY, client.rateLimitKey());
        auditLog.recordInNewTransaction(AuditEntry.builder(action)
                .detail("reason", "unknown-key")
                .build());
    }

    /**
     * 서명을 검증하기 전에 계정과 키의 상태를 본다. 통과하지 못하면 감사 기록을 남기고 사유를 돌려준다. 실패 횟수에는 넣지 않는다.
     *
     * @return 거부 사유. 통과하면 {@code null}
     */
    public @Nullable String rejectionBeforeVerify(AdminUserEntity user, AdminCredentialEntity credential,
            AuthAuditAction action) {
        String reason = null;
        if (user.getStatus() != AdminAccountStatus.ACTIVE) {
            reason = "account-" + (user.getStatus() == AdminAccountStatus.DISABLED ? "disabled" : "pending");
        } else if (user.isExpired(clock)) {
            reason = "account-expired";
        } else if (user.isLocked(clock.instant())) {
            reason = "locked";
        } else if (credential.getSuspendedAt() != null) {
            reason = "passkey-suspended";
        }
        if (reason != null) {
            recordFailure(action, user, credential.requiredId(), reason);
        }
        return reason;
    }

    /**
     * 등록된 키의 검증이 실패했다. 계정의 실패 횟수를 올리고, 한도에 닿으면 잠근다.
     *
     * @param reason
     *            실패 사유의 고정된 이름
     */
    public void verificationFailed(AdminUserEntity user, @Nullable Long credentialId, AuthAuditAction action,
            String reason) {
        long userId = user.requiredId();
        Instant now = clock.instant();
        Boolean locked = newTransaction.execute(status -> {
            int failures = jdbcClient.sql("""
                    UPDATE kasl.admin_user
                       SET failed_login_count = failed_login_count + 1
                     WHERE id = :id
                    RETURNING failed_login_count
                    """)
                    .param("id", userId)
                    .query(Integer.class)
                    .single();
            if (failures < settings.loginFailureLimit()) {
                return false;
            }
            jdbcClient.sql("UPDATE kasl.admin_user SET failed_login_count = 0, locked_until = :until WHERE id = :id")
                    .param("until", Timestamp.from(now.plus(settings.loginLockDuration())))
                    .param("id", userId)
                    .update();
            return true;
        });
        recordFailure(action, user, credentialId, reason);
        if (Boolean.TRUE.equals(locked)) {
            auditLog.recordInNewTransaction(AuditEntry.builder(AuthAuditAction.ACCOUNT_LOCKED)
                    .actor(AuditActor.admin(userId, user.getUsername()))
                    .target(TARGET_TYPE, userId, user.getUsername())
                    .detail("failures", settings.loginFailureLimit())
                    .detail("locked_minutes", settings.loginLockDuration()
                            .toMinutes())
                    .build());
            events.publishEvent(new AdminSecurityEvent(AdminSecurityEvent.Type.ACCOUNT_LOCKED, userId, now, null));
        }
    }

    /**
     * 서명 횟수가 되감긴 것을 이상 징후로 남기고 본인에게 메일로 알린다(복제된 키 의심).
     */
    public void signCountAnomaly(AdminUserEntity user, long credentialId) {
        auditLog.recordInNewTransaction(AuditEntry.builder(AuthAuditAction.PASSKEY_ANOMALY)
                .actor(AuditActor.admin(user.requiredId(), user.getUsername()))
                .target("admin-credential", credentialId)
                .detail("reason", "sign-count-rewind")
                .build());
        events.publishEvent(new AdminSecurityEvent(AdminSecurityEvent.Type.PASSKEY_ANOMALY, user.requiredId(), clock
                .instant(), null));
    }

    /**
     * 로그인에 성공했다. 실패 횟수를 지우고 마지막 로그인 시각을 적는다.
     */
    public void loginSucceeded(long adminUserId) {
        newTransaction.executeWithoutResult(status -> jdbcClient
                .sql("UPDATE kasl.admin_user SET failed_login_count = 0, last_login_at = :now WHERE id = :id")
                .param("now", Timestamp.from(clock.instant()))
                .param("id", adminUserId)
                .update());
    }

    /**
     * 재인증에 성공했다. 실패 횟수를 지운다.
     */
    public void reauthSucceeded(long adminUserId) {
        newTransaction.executeWithoutResult(
                status -> jdbcClient.sql("UPDATE kasl.admin_user SET failed_login_count = 0 WHERE id = :id")
                        .param("id", adminUserId)
                        .update());
    }

    private void recordFailure(AuthAuditAction action, AdminUserEntity user, @Nullable Long credentialId,
            String reason) {
        auditLog.recordInNewTransaction(AuditEntry.builder(action)
                .actor(AuditActor.admin(user.requiredId(), user.getUsername()))
                .target(TARGET_TYPE, user.requiredId(), user.getUsername())
                .detail("reason", reason)
                .detail("credential", credentialId)
                .build());
    }
}
