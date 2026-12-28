package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminAccountStatus;
import dev.isaacwell.kasl.auth.AdminTokenKind;
import dev.isaacwell.kasl.auth.internal.AuthExceptions.RecoveryExtensionLimitException;
import dev.isaacwell.kasl.auth.internal.AuthExceptions.RecoveryMailUnavailableException;
import dev.isaacwell.kasl.auth.internal.AuthExceptions.RecoverySessionExpiredException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.mail.internal.MailHealth;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.security.ClientAddress;
import dev.isaacwell.kasl.security.RateLimitExceededException;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.io.Serializable;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * 복구 코드로 하는 복구.
 *
 * <ol>
 * <li><b>요청</b>: 아이디와 복구 코드를 받는다. 맞으면 등록된 이메일로 10분짜리 확인 링크를 보낸다. 계정이 없거나, 코드가 틀리거나, 이메일을 확인하지 않은 계정이어도 <b>같은 응답</b>이다.
 * 메일은 응답 뒤에 보내므로 맞을 때와 틀릴 때의 처리 시간이 다르지 않다. 메일 장애 상태이면 코드를 보지도 않고 "복구 메일을 보낼 수 없습니다"로 답한다.
 * <li><b>확인</b>: 메일의 링크를 연 브라우저에서 15분짜리 제한 세션을 시작한다. 이때 복구 코드를 사용 처리하고 본인에게 알린다.
 * <li><b>연장</b> (KWCAG 6.2.1·WCAG 2.2.1): 그 제한 세션 안에서만 끝나는 시각을 지금부터 15분으로 늘린다. 10번까지이고 시작한 때부터 165분(처음 15분 + 15분 × 10)을
 * 넘지 않는다. 늘릴 때마다 감사 로그를 남긴다.
 * <li><b>등록</b>: 제한 세션은 새 패스키 등록만 할 수 있다. 로그인한 세션이 아니므로 다른 관리자 API는 모두 401이다. 등록과 같은 트랜잭션에서 그 계정의 <b>기존 패스키를 모두 지우고,
 * 세션을 모두 끝내고, 쓰지 않은 링크를 취소하고, 복구 코드를 새로 발급한다</b>. 복구는 패스키를 모두 잃었을 때 쓰는 수단이기 때문이다. 제한 세션도 끝나므로 새 패스키로 다시 로그인한다. 본인과
 * 최고관리자 전체에 알린다. 복구 뒤의 세션에는 따로 제한이 없다.
 * </ol>
 *
 * <p>
 * 실패는 <b>아이디 + IP</b> 단위로 따로 센다(5회 30분). 다른 사람이 일부러 실패를 쌓아 그 계정의 패스키 로그인까지 막지 못하게, 패스키 로그인의 계정 잠금에는 넣지 않는다.
 */
public class AdminRecovery {

    /** 복구 코드를 틀릴 수 있는 횟수(아이디 + IP별). 넘으면 30분 동안 429다. */
    public static final RateLimitPolicy FAILURE_POLICY = RateLimitPolicy.of("admin-recovery-failure", 5,
            Duration.ofMinutes(30));

    private static final String SESSION_ATTRIBUTE = "kasl.auth.recovery";

    private static final int MAX_USERNAME_LENGTH = 64;

    private final AdminUserRepository users;

    private final AdminCredentialRepository credentials;

    private final AdminSessions sessions;

    private final AdminTokens tokens;

    private final AdminRecoveryCodes recoveryCodes;

    private final PasskeyCeremonies ceremonies;

    private final AdminMails mails;

    private final MailHealth mailHealth;

    private final RateLimiter rateLimiter;

    private final AuditLog auditLog;

    private final ReplayLog replayLog;

    private final ApplicationEventPublisher events;

    private final TransactionTemplate transaction;

    private final Clock clock;

    private final AuthSettings settings;

    /**
     * @param users
     *            계정 저장소
     * @param credentials
     *            패스키 저장소(복구를 마칠 때 기존 패스키를 지운다)
     * @param sessions
     *            세션 종료 도구
     * @param tokens
     *            링크 토큰
     * @param recoveryCodes
     *            복구 코드
     * @param ceremonies
     *            패스키 절차
     * @param mails
     *            확인 링크 메일
     * @param mailHealth
     *            메일 장애 상태
     * @param rateLimiter
     *            횟수 제한기
     * @param auditLog
     *            감사 로그
     * @param replayLog
     *            다시 적용 기록
     * @param events
     *            보안 알림 이벤트를 내는 곳
     * @param transactionManager
     *            토큰 발급과 코드 사용을 묶는 데 쓴다
     * @param clock
     *            현재 시각의 출처
     * @param settings
     *            인증 설정
     */
    public AdminRecovery(AdminUserRepository users, AdminCredentialRepository credentials, AdminSessions sessions,
            AdminTokens tokens, AdminRecoveryCodes recoveryCodes, PasskeyCeremonies ceremonies, AdminMails mails,
            MailHealth mailHealth, RateLimiter rateLimiter, AuditLog auditLog, ReplayLog replayLog,
            ApplicationEventPublisher events, PlatformTransactionManager transactionManager, Clock clock,
            AuthSettings settings) {
        this.users = users;
        this.credentials = credentials;
        this.sessions = sessions;
        this.replayLog = replayLog;
        this.tokens = tokens;
        this.recoveryCodes = recoveryCodes;
        this.ceremonies = ceremonies;
        this.mails = mails;
        this.mailHealth = mailHealth;
        this.rateLimiter = rateLimiter;
        this.auditLog = auditLog;
        this.events = events;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
        this.settings = settings;
    }

    /**
     * 복구를 요청한다. 돌아오면 "메일을 확인하세요"로 답한다(실제로 보냈는지는 알려 주지 않는다).
     *
     * @throws RecoveryMailUnavailableException
     *             메일 장애 상태일 때. 코드의 맞고 틀림과 관계없다
     * @throws RateLimitExceededException
     *             이 아이디와 IP로 너무 많이 틀렸을 때
     */
    public void request(@Nullable String username, @Nullable String code, ClientAddress client) {
        if (!mailHealth.isAvailable()) {
            throw new RecoveryMailUnavailableException();
        }
        String name = normalizeUsername(username);
        String failureKey = name + "|" + client.rateLimitKey();
        RateLimitResult limit = rateLimiter.peek(FAILURE_POLICY, failureKey);
        if (!limit.allowed()) {
            throw new RateLimitExceededException(limit);
        }
        AdminUserEntity user = users.findByUsername(name)
                .orElse(null);
        Long codeId;
        if (user == null) {
            recoveryCodes.matchNothing(code);
            codeId = null;
        } else {
            codeId = recoveryCodes.match(user.requiredId(), code)
                    .orElse(null);
        }
        if (user == null || codeId == null) {
            rateLimiter.hit(FAILURE_POLICY, failureKey);
            recordFailure(user, user == null ? "unknown-account" : "wrong-code");
            return;
        }
        String address = user.getEmail();
        if (user.getStatus() != AdminAccountStatus.ACTIVE || user.isExpired(clock)) {
            recordFailure(user, "account-not-active");
            return;
        }
        if (address == null || user.getEmailVerifiedAt() == null) {
            // 메일함이라는 두 번째 요소가 없다. 복구 코드만으로는 복구할 수 없다.
            recordFailure(user, "email-unverified");
            return;
        }
        long userId = user.requiredId();
        Instant now = clock.instant();
        AdminTokens.Issued issued = transaction.execute(status -> {
            tokens.revokeKind(userId, AdminTokenKind.RECOVERY_CONFIRM);
            AdminTokens.Issued token = tokens.issue(userId, AdminTokenKind.RECOVERY_CONFIRM,
                    AuthSettings.RECOVERY_CONFIRM_VALIDITY, codeId);
            auditLog.record(AuditEntry.builder(AuthAuditAction.RECOVERY_REQUEST)
                    .actor(AuditActor.admin(userId, user.getUsername()))
                    .target(AuthSupport.TARGET_ADMIN, userId, user.getUsername())
                    .build());
            return token;
        });
        if (issued == null) {
            throw new IllegalStateException("복구 확인 토큰을 만들지 못했습니다");
        }
        // 응답 뒤에 보낸다. 요청이 발송을 기다리면 코드가 맞을 때만 느려져 계정이 있는지 드러난다.
        mails.sendRecoveryConfirm(user.getUsername(), address, settings.recoveryUrl(issued.token()), issued,
                client.ip(), now);
    }

    /**
     * 확인 링크를 열었다. 복구 코드를 사용 처리하고 이 브라우저에 15분짜리 제한 세션을 시작한다.
     *
     * @throws NotFoundException
     *             링크를 쓸 수 없을 때(기한이 지났거나, 이미 썼거나, 그 사이에 코드가 무효가 됐을 때)
     */
    public RecoverySession confirm(String token, HttpServletRequest request, ClientAddress client) {
        Instant now = clock.instant();
        AdminUserEntity confirmed = transaction.execute(status -> {
            AdminTokenEntity found = tokens.findUsable(token, Set.of(AdminTokenKind.RECOVERY_CONFIRM))
                    .orElseThrow(() -> new NotFoundException("kasl.auth.error.link-invalid"));
            AdminUserEntity user = users.findById(found.getAdminUserId())
                    .filter(candidate -> candidate.getStatus() == AdminAccountStatus.ACTIVE)
                    .filter(candidate -> !candidate.isExpired(clock))
                    .orElseThrow(() -> new NotFoundException("kasl.auth.error.link-invalid"));
            Long codeId = found.getRecoveryCodeId();
            if (codeId == null || !recoveryCodes.use(user.requiredId(), codeId)) {
                throw new NotFoundException("kasl.auth.error.link-invalid");
            }
            found.markUsed(now);
            auditLog.record(AuditEntry.builder(AuthAuditAction.RECOVERY_CONFIRM)
                    .actor(AuditActor.admin(user.requiredId(), user.getUsername()))
                    .target(AuthSupport.TARGET_ADMIN, user.requiredId(), user.getUsername())
                    .detail("codes_remaining", recoveryCodes.remaining(user.requiredId()))
                    .build());
            events.publishEvent(new AdminSecurityEvent(AdminSecurityEvent.Type.RECOVERY_CODE_USED,
                    user.requiredId(), now, client.ip()));
            return user;
        });
        if (confirmed == null) {
            throw new NotFoundException("kasl.auth.error.link-invalid");
        }
        rateLimiter.reset(FAILURE_POLICY, confirmed.getUsername() + "|" + client.rateLimitKey());
        request.getSession();
        // 링크를 열기 전에 쓰던 세션 ID를 버린다(세션 고정 공격 방지).
        request.changeSessionId();
        HttpSession session = request.getSession();
        Instant expiresAt = now.plus(AuthSettings.RECOVERY_SESSION_VALIDITY);
        session.setAttribute(SESSION_ATTRIBUTE, new State(confirmed.requiredId(), now.toEpochMilli(), expiresAt
                .toEpochMilli(), 0));
        // 계정의 세션을 모두 끝낼 때(재설정 링크, 중지, 강제 종료) 이 제한 세션도 찾아 지우게 하는 표시
        session.setAttribute(AdminSessions.recoveryAttribute(confirmed.requiredId()), true);
        return new RecoverySession(confirmed.getUsername(), confirmed.getDisplayName(), expiresAt,
                AuthSettings.RECOVERY_SESSION_MAX_EXTENSIONS);
    }

    /**
     * 제한 세션의 끝나는 시각을 지금부터 {@link AuthSettings#RECOVERY_SESSION_VALIDITY}로 늘린다. 그 제한 세션을 연 브라우저에서만 된다.
     * {@link AuthSettings#RECOVERY_SESSION_MAX_EXTENSIONS}번까지이고, 시작한 때부터
     * {@link AuthSettings#RECOVERY_SESSION_MAX_LIFETIME}을 넘지 않는다. 늘리면 감사 로그를 남긴다. 늘어나는 것이 없으면(받자마자 누름) 세지 않고 지금 끝나는 시각을
     * 준다.
     *
     * @throws RecoverySessionExpiredException
     *             제한 세션이 없거나 끝났을 때
     * @throws RecoveryExtensionLimitException
     *             더 연장할 수 없을 때
     */
    public Extension extend(HttpServletRequest request) {
        State state = requireState(request);
        HttpSession session = request.getSession(false);
        if (session == null) {
            throw new RecoverySessionExpiredException();
        }
        Instant now = clock.instant();
        Instant current = Instant.ofEpochMilli(state.expiresAtMillis());
        Instant cap = Instant.ofEpochMilli(state.startedAtMillis())
                .plus(AuthSettings.RECOVERY_SESSION_MAX_LIFETIME);
        if (state.extensions() >= AuthSettings.RECOVERY_SESSION_MAX_EXTENSIONS || !current.isBefore(cap)) {
            throw new RecoveryExtensionLimitException();
        }
        Instant next = now.plus(AuthSettings.RECOVERY_SESSION_VALIDITY);
        if (next.isAfter(cap)) {
            next = cap;
        }
        if (!next.isAfter(current)) {
            return new Extension(current, AuthSettings.RECOVERY_SESSION_MAX_EXTENSIONS - state.extensions());
        }
        int extensions = state.extensions() + 1;
        Instant expiresAt = next;
        transaction.executeWithoutResult(status -> {
            AdminUserEntity user = users.findById(state.adminUserId())
                    .orElseThrow(RecoverySessionExpiredException::new);
            auditLog.record(AuditEntry.builder(AuthAuditAction.RECOVERY_EXTEND)
                    .actor(AuditActor.admin(user.requiredId(), user.getUsername()))
                    .target(AuthSupport.TARGET_ADMIN, user.requiredId(), user.getUsername())
                    .detail("extension", extensions)
                    .detail("expires_at", expiresAt.toString())
                    .build());
        });
        session.setAttribute(SESSION_ATTRIBUTE, new State(state.adminUserId(), state.startedAtMillis(), expiresAt
                .toEpochMilli(), extensions));
        return new Extension(expiresAt, AuthSettings.RECOVERY_SESSION_MAX_EXTENSIONS - extensions);
    }

    /**
     * 제한 세션의 패스키 등록 옵션.
     *
     * @throws RecoverySessionExpiredException
     *             제한 세션이 없거나 15분이 지났을 때
     */
    public PasskeyCeremonies.SetupOptions options(HttpServletRequest request) {
        State state = requireState(request);
        return ceremonies.recoveryOptions(state.adminUserId(), request);
    }

    /**
     * 제한 세션에서 새 패스키를 등록해 복구를 마친다. 로그인은 되지 않는다(새 패스키로 다시 로그인한다).
     *
     * <p>
     * 등록과 한 트랜잭션에서 그 계정의 기존 패스키를 모두 지우고, 세션(로그인한 세션과 다른 제한 세션)을 모두 끝내고, 쓰지 않은 링크(기기 추가, 이메일 확인 등)를 취소하고, 복구 코드를 새로
     * 발급한다. 등록 응답이 검증을 통과하지 못하면 아무것도 바뀌지 않는다. 지운 패스키와 취소한 링크는 다시 적용 기록에 남긴다. 이 브라우저의 세션 행도 함께 지워지므로, 부른 쪽은 응답을 쓰기 전에 이
     * 요청의 세션을 끝내야 한다({@link AdminLoginSessions#end}).
     *
     * @return 새 복구 코드의 원문. 이 응답에서 한 번만 보인다
     * @throws RecoverySessionExpiredException
     *             제한 세션이 없거나 15분이 지났을 때
     */
    public List<String> register(@Nullable String name, JsonNode credentialJson, HttpServletRequest request,
            ClientAddress client) {
        State state = requireState(request);
        long userId = state.adminUserId();
        List<String> codes = transaction.execute(status -> {
            List<AdminCredentialEntity> old = credentials.findByAdminUserIdOrderByIdAsc(userId);
            List<Long> oldIds = old.stream()
                    .map(AdminCredentialEntity::requiredId)
                    .toList();
            credentials.deleteAll(old);
            credentials.flush();
            ceremonies.recoveryRegister(userId, name, credentialJson, request);
            for (Long oldId : oldIds) {
                replayLog.record(AuthSupport.REPLAY_CREDENTIAL_DELETE,
                        ReplayTarget.of(AuthSupport.TARGET_CREDENTIAL, oldId), Map.of("adminUserId", userId));
            }
            if (tokens.revokeAll(userId) > 0) {
                replayLog.record(AuthSupport.REPLAY_TOKEN_REVOKE, ReplayTarget.of(AuthSupport.TARGET_ADMIN, userId),
                        Map.of());
            }
            int ended = sessions.terminateAll(userId);
            List<String> issued = recoveryCodes.issueAfterRecovery(userId);
            AdminUserEntity user = users.findById(userId)
                    .orElseThrow(() -> new NotFoundException("kasl.auth.error.link-invalid"));
            auditLog.record(AuditEntry.builder(AuthAuditAction.RECOVERY_COMPLETE)
                    .actor(AuditActor.admin(userId, user.getUsername()))
                    .target(AuthSupport.TARGET_ADMIN, userId, user.getUsername())
                    .detail("passkeys_removed", oldIds.size())
                    .detail("sessions_ended", ended)
                    .build());
            events.publishEvent(new AdminSecurityEvent(AdminSecurityEvent.Type.RECOVERY_COMPLETED, userId,
                    clock.instant(), client.ip()));
            return issued;
        });
        if (codes == null) {
            throw new IllegalStateException("복구를 마치지 못했습니다");
        }
        return codes;
    }

    private State requireState(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object stored = session == null ? null : session.getAttribute(SESSION_ATTRIBUTE);
        if (!(stored instanceof State state)) {
            throw new RecoverySessionExpiredException();
        }
        Instant expiresAt = Instant.ofEpochMilli(state.expiresAtMillis());
        if (!clock.instant()
                .isBefore(expiresAt)) {
            if (session != null) {
                end(session, state.adminUserId());
            }
            throw new RecoverySessionExpiredException();
        }
        return state;
    }

    private static void end(HttpSession session, long adminUserId) {
        session.removeAttribute(SESSION_ATTRIBUTE);
        session.removeAttribute(AdminSessions.recoveryAttribute(adminUserId));
    }

    private void recordFailure(@Nullable AdminUserEntity user, String reason) {
        AuditEntry.Builder entry = AuditEntry.builder(AuthAuditAction.RECOVERY_REQUEST_FAILURE)
                .detail("reason", reason);
        if (user != null) {
            entry.actor(AuditActor.admin(user.requiredId(), user.getUsername()))
                    .target(AuthSupport.TARGET_ADMIN, user.requiredId(), user.getUsername());
        }
        auditLog.recordInNewTransaction(entry.build());
    }

    private static String normalizeUsername(@Nullable String username) {
        String name = username == null
                ? ""
                : username.strip()
                        .toLowerCase(Locale.ROOT);
        return name.length() > MAX_USERNAME_LENGTH ? name.substring(0, MAX_USERNAME_LENGTH) : name;
    }

    /**
     * 시작한 제한 세션.
     *
     * @param username
     *            아이디
     * @param displayName
     *            표시 이름
     * @param expiresAt
     *            제한 세션이 끝나는 시각
     * @param extensionsLeft
     *            더 연장할 수 있는 수
     */
    public record RecoverySession(String username, String displayName, Instant expiresAt, int extensionsLeft) {
    }

    /**
     * 연장한 결과.
     *
     * @param expiresAt
     *            제한 세션이 새로 끝나는 시각
     * @param extensionsLeft
     *            더 연장할 수 있는 수
     */
    public record Extension(Instant expiresAt, int extensionsLeft) {
    }

    /**
     * 세션에 두는 제한 세션의 값.
     *
     * @param adminUserId
     *            복구하는 계정
     * @param startedAtMillis
     *            시작한 시각
     * @param expiresAtMillis
     *            끝나는 시각. 연장하면 바뀐다
     * @param extensions
     *            연장한 수
     */
    record State(long adminUserId, long startedAtMillis, long expiresAtMillis, int extensions) implements Serializable {

        private static final long serialVersionUID = 2L;
    }
}
