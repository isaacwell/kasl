package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminAccountStatus;
import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.auth.AdminTokenKind;
import dev.isaacwell.kasl.auth.internal.AuthExceptions.LoginFailedException;
import dev.isaacwell.kasl.auth.internal.AuthExceptions.PasskeyRejectedException;
import dev.isaacwell.kasl.auth.internal.AuthExceptions.ReauthFailedException;
import dev.isaacwell.kasl.auth.internal.PasskeyChallenges.Pending;
import dev.isaacwell.kasl.auth.internal.PasskeyChallenges.Purpose;
import dev.isaacwell.kasl.auth.internal.PasskeyVerificationException.Reason;
import dev.isaacwell.kasl.auth.internal.PasskeyVerifier.Assertion;
import dev.isaacwell.kasl.auth.internal.PasskeyVerifier.AssertionResult;
import dev.isaacwell.kasl.auth.internal.PasskeyVerifier.PasskeyData;
import dev.isaacwell.kasl.core.ApiException;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.security.ClientAddress;
import dev.isaacwell.kasl.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * 패스키의 등록, 로그인, 재인증 절차.
 *
 * <p>
 * 옵션을 만들 때 challenge를 세션에 두고, 응답이 오면 한 번만 꺼내 검증한다. 서명 검증 자체는 {@link PasskeyVerifier}가 하고, 여기서는 그 앞뒤를 맡는다: 키와 계정 찾기, 상태
 * 확인(중지·잠금·일시 중지·사용 기간), user handle 대조, 실패 횟수와 감사 기록, 서명 횟수 갱신.
 *
 * <p>
 * 로그인과 재인증은 일부러 하나의 트랜잭션으로 묶지 않는다. 실패 횟수와 감사 기록이 예외와 함께 되돌려지면 안 되기 때문이다.
 */
public class PasskeyCeremonies {

    private static final Set<AdminTokenKind> SETUP_KINDS = Set.of(AdminTokenKind.INVITE, AdminTokenKind.RESET);

    private final PasskeyVerifier verifier;

    private final PasskeyChallenges challenges;

    private final AdminUserRepository users;

    private final AdminCredentialRepository credentials;

    private final AdminTokens tokens;

    private final LoginGuard guard;

    private final AuditLog auditLog;

    private final ClientIpResolver clientIpResolver;

    private final ApplicationEventPublisher events;

    private final TransactionTemplate transaction;

    private final Clock clock;

    private final AuthSettings settings;

    private final AdminRecoveryCodes recoveryCodes;

    /**
     * @param verifier
     *            패스키 응답 검증
     * @param challenges
     *            challenge 보관
     * @param users
     *            계정 저장소
     * @param credentials
     *            패스키 저장소
     * @param tokens
     *            링크 토큰
     * @param guard
     *            잠금과 실패 기록
     * @param auditLog
     *            감사 로그
     * @param clientIpResolver
     *            방문자 IP 판정
     * @param events
     *            보안 알림 이벤트를 내는 곳
     * @param transactionManager
     *            등록과 서명 횟수 갱신을 묶는 데 쓴다
     * @param clock
     *            현재 시각의 출처
     * @param settings
     *            인증 설정
     * @param recoveryCodes
     *            복구 코드(첫 패스키를 등록한 직후 발급한다)
     */
    public PasskeyCeremonies(PasskeyVerifier verifier, PasskeyChallenges challenges, AdminUserRepository users,
            AdminCredentialRepository credentials, AdminTokens tokens, LoginGuard guard, AuditLog auditLog,
            ClientIpResolver clientIpResolver, ApplicationEventPublisher events,
            PlatformTransactionManager transactionManager, Clock clock, AuthSettings settings,
            AdminRecoveryCodes recoveryCodes) {
        this.verifier = verifier;
        this.challenges = challenges;
        this.users = users;
        this.credentials = credentials;
        this.tokens = tokens;
        this.guard = guard;
        this.auditLog = auditLog;
        this.clientIpResolver = clientIpResolver;
        this.events = events;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
        this.settings = settings;
        this.recoveryCodes = recoveryCodes;
    }

    // ---- 로그인 ----

    /**
     * 로그인 옵션. 사용자 이름을 받지 않고 키 목록({@code allowCredentials})도 내주지 않으므로 계정이 있는지 드러나지 않는다.
     */
    public Map<String, Object> loginOptions(HttpServletRequest request) {
        guard.requireIpAllowed(clientIpResolver.resolve(request));
        byte[] challenge = challenges.start(request, Purpose.LOGIN, null);
        return requestOptions(challenge, List.of());
    }

    /**
     * 로그인하지 못했다는 응답. 사이트의 잠금 정책(횟수와 시간)을 담는다.
     */
    public LoginFailedException loginFailed() {
        return new LoginFailedException(settings);
    }

    /**
     * 로그인 응답을 검증한다. 서명 하나로 판정한다.
     *
     * @return 로그인한 계정과 쓴 패스키
     * @throws LoginFailedException
     *             어떤 이유로든 로그인하지 못했을 때. 사유는 감사 로그에만 남는다
     */
    public Verified login(JsonNode credentialJson, HttpServletRequest request) {
        Verified verified = verifyAssertion(credentialJson, request, Purpose.LOGIN, null, AuthAuditAction.LOGIN_FAILURE,
                this::loginFailed);
        long userId = verified.user()
                .requiredId();
        guard.loginSucceeded(userId);
        ClientAddress client = clientIpResolver.resolve(request);
        auditLog.recordInNewTransaction(AuditEntry.builder(AuthAuditAction.LOGIN)
                .actor(AuditActor.admin(userId, verified.user()
                        .getUsername()))
                .target(AuthSupport.TARGET_ADMIN, userId, verified.user()
                        .getUsername())
                .detail("credential", verified.credential()
                        .requiredId())
                .build());
        events.publishEvent(
                new AdminSecurityEvent(AdminSecurityEvent.Type.LOGIN, userId, clock.instant(), client.ip()));
        return verified;
    }

    // ---- 재인증 ----

    /**
     * 재인증 옵션. 로그인한 계정의 패스키만 허용한다.
     */
    public Map<String, Object> reauthOptions(long adminUserId, HttpServletRequest request) {
        byte[] challenge = challenges.start(request, Purpose.REAUTH, adminUserId);
        return requestOptions(challenge, descriptors(adminUserId, false));
    }

    /**
     * 재인증 응답을 검증한다. 로그인한 계정의 패스키가 아니면 거부하고, 그 실패는 <b>로그인한 계정</b>에만 센다(다른 계정의 패스키를 내밀어 그 계정을 잠그지 못하게).
     *
     * @throws ReauthFailedException
     *             재인증하지 못했을 때
     */
    public Verified reauth(long adminUserId, JsonNode credentialJson, HttpServletRequest request) {
        Verified verified = verifyAssertion(credentialJson, request, Purpose.REAUTH, adminUserId,
                AuthAuditAction.REAUTH_FAILURE, ReauthFailedException::new);
        guard.reauthSucceeded(adminUserId);
        auditLog.recordInNewTransaction(AuditEntry.builder(AuthAuditAction.REAUTH)
                .target(AuthSupport.TARGET_ADMIN, adminUserId, verified.user()
                        .getUsername())
                .detail("credential", verified.credential()
                        .requiredId())
                .build());
        return verified;
    }

    // ---- 링크로 설정 ----

    /**
     * 초대·재설정 링크의 토큰으로 식별한 계정의 등록 옵션. 로그인 세션 없이 부른다.
     *
     * @throws NotFoundException
     *             토큰이 없거나, 썼거나, 취소됐거나, 기한이 지났을 때
     * @throws ConflictException
     *             패스키가 이미 한도만큼 있을 때
     */
    public SetupOptions setupOptions(String token, HttpServletRequest request) {
        SetupTarget target = findSetupUser(token);
        AdminUserEntity user = target.user();
        requireRoomForPasskey(user.requiredId());
        byte[] challenge = challenges.start(request, Purpose.SETUP, user.requiredId());
        return new SetupOptions(user.getUsername(), user.getDisplayName(), target.token()
                .getKind(), user.getEmail() == null, creationOptions(user, challenge));
    }

    /**
     * 등록 응답을 검증해 패스키를 저장하고, 토큰을 사용 처리하고, 계정을 사용 중으로 바꾼다. 초대 링크로 마쳤으면 이메일 확인도 끝난 것으로 본다. 첫 패스키이므로 복구 코드를 발급해 한 번만 돌려준다.
     *
     * <p>
     * 이메일이 없는 계정(서버 명령의 링크로 설정하는 첫 관리자)은 여기서 주소를 받는다. 받은 주소는 확인 링크를 누를 때까지 "확인을 기다리는 주소"로만 둔다. 확인 메일은 부른 쪽이 돌려받은 값으로
     * 보낸다.
     *
     * @param email
     *            계정에 이메일이 없을 때 등록할 주소. 이미 있으면 무시한다
     * @return 복구 코드와, 보낼 확인 메일이 있으면 그 값
     * @throws NotFoundException
     *             토큰을 쓸 수 없을 때
     * @throws PasskeyRejectedException
     *             등록 응답이 검증을 통과하지 못했을 때(옵션을 받은 계정과 다른 토큰을 섞어 보낸 경우 포함)
     */
    public SetupResult setupRegister(String token, @Nullable String name, @Nullable String email,
            JsonNode credentialJson, HttpServletRequest request) {
        String checkedName = AdminPasskeys.requireName(name);
        String checkedEmail = email == null || email.isBlank() ? null : AdminAccounts.requireEmail(email);
        Pending pending = challenges.consume(request, Purpose.SETUP);
        ClientAddress client = clientIpResolver.resolve(request);
        SetupResult result = transaction.execute(status -> {
            SetupTarget target = findSetupUser(token);
            AdminUserEntity user = target.user();
            if (pending == null || !pending.isFor(user.requiredId())) {
                throw new PasskeyRejectedException();
            }
            Instant now = clock.instant();
            AdminCredentialEntity credential = register(user, checkedName, credentialJson, pending.challenge(),
                    client);
            target.token()
                    .markUsed(now);
            tokens.revokeAll(user.requiredId());
            user.changeStatus(AdminAccountStatus.ACTIVE);
            if (target.token()
                    .getKind() == AdminTokenKind.INVITE && user.getEmail() != null) {
                user.markEmailVerified(now);
            }
            auditLog.record(AuditEntry.builder(AuthAuditAction.PASSKEY_REGISTER)
                    .actor(AuditActor.admin(user.requiredId(), user.getUsername()))
                    .target(AuthSupport.TARGET_CREDENTIAL, credential.requiredId(), checkedName)
                    .detail("admin_user_id", user.requiredId())
                    .detail("via", target.token()
                            .getKind()
                            .name())
                    .build());
            List<String> codes = recoveryCodes.issueInitial(user.requiredId());
            EmailVerification verification = null;
            if (user.getEmail() == null && checkedEmail != null) {
                user.requestEmailChange(checkedEmail);
                AdminTokens.Issued issued = tokens.issue(user.requiredId(), AdminTokenKind.EMAIL_VERIFY,
                        AuthSettings.EMAIL_VERIFY_VALIDITY);
                verification = new EmailVerification(user.getUsername(), checkedEmail,
                        issued.token(), settings.verifyEmailUrl(issued.token()), issued.expiresAt());
            }
            return new SetupResult(codes, verification);
        });
        if (result == null) {
            throw new IllegalStateException("패스키를 저장하지 못했습니다");
        }
        return result;
    }

    // ---- 기기 추가 링크 ----

    /**
     * 기기 추가 링크의 토큰으로 식별한 계정의 등록 옵션. 새 기기에서 로그인 없이 부른다.
     *
     * @throws NotFoundException
     *             토큰이 없거나, 썼거나, 취소됐거나, 기한(10분)이 지났을 때
     */
    public SetupOptions deviceOptions(String token, HttpServletRequest request) {
        AdminUserEntity user = findDeviceUser(token).user();
        requireRoomForPasskey(user.requiredId());
        byte[] challenge = challenges.start(request, Purpose.DEVICE, user.requiredId());
        return new SetupOptions(user.getUsername(), user.getDisplayName(), AdminTokenKind.ADD_DEVICE, false,
                creationOptions(user, challenge));
    }

    /**
     * 기기 추가 링크로 패스키를 등록하고 토큰을 사용 처리한다. 링크는 그 계정에만, 한 번만 쓸 수 있다. 로그인은 되지 않는다(등록한 패스키로 로그인한다).
     *
     * @throws NotFoundException
     *             토큰을 쓸 수 없을 때
     * @throws PasskeyRejectedException
     *             등록 응답이 검증을 통과하지 못했을 때
     */
    public void deviceRegister(String token, @Nullable String name, JsonNode credentialJson,
            HttpServletRequest request) {
        String checkedName = AdminPasskeys.requireName(name);
        Pending pending = challenges.consume(request, Purpose.DEVICE);
        ClientAddress client = clientIpResolver.resolve(request);
        transaction.executeWithoutResult(status -> {
            SetupTarget target = findDeviceUser(token);
            AdminUserEntity user = target.user();
            if (pending == null || !pending.isFor(user.requiredId())) {
                throw new PasskeyRejectedException();
            }
            AdminCredentialEntity credential = register(user, checkedName, credentialJson, pending.challenge(),
                    client);
            target.token()
                    .markUsed(clock.instant());
            auditLog.record(AuditEntry.builder(AuthAuditAction.PASSKEY_REGISTER)
                    .actor(AuditActor.admin(user.requiredId(), user.getUsername()))
                    .target(AuthSupport.TARGET_CREDENTIAL, credential.requiredId(), checkedName)
                    .detail("admin_user_id", user.requiredId())
                    .detail("via", AdminTokenKind.ADD_DEVICE.name())
                    .build());
        });
    }

    // ---- 복구 제한 세션 ----

    /**
     * 복구 제한 세션의 등록 옵션. 복구를 마치면 기존 패스키는 모두 지워지므로 패스키 수의 한도를 보지 않고, 기존 패스키를 제외 목록에 넣지도 않는다(옛 패스키가 남은 기기에서도 새로 등록할 수 있다).
     */
    public SetupOptions recoveryOptions(long adminUserId, HttpServletRequest request) {
        AdminUserEntity user = findActiveUser(adminUserId);
        byte[] challenge = challenges.start(request, Purpose.RECOVERY, adminUserId);
        return new SetupOptions(user.getUsername(), user.getDisplayName(), AdminTokenKind.RECOVERY_CONFIRM, false,
                creationOptions(user, challenge, false));
    }

    /**
     * 복구 제한 세션에서 새 패스키를 등록한다. 부른 쪽({@link AdminRecovery})이 같은 트랜잭션에서 기존 패스키를 먼저 지우고, 등록 뒤에 세션·링크·복구 코드를 무효로 한다.
     *
     * @return 새 패스키의 id
     */
    public long recoveryRegister(long adminUserId, @Nullable String name, JsonNode credentialJson,
            HttpServletRequest request) {
        String checkedName = AdminPasskeys.requireName(name);
        Pending pending = challenges.consume(request, Purpose.RECOVERY);
        if (pending == null || !pending.isFor(adminUserId)) {
            throw new PasskeyRejectedException();
        }
        ClientAddress client = clientIpResolver.resolve(request);
        Long created = transaction.execute(status -> {
            AdminUserEntity user = findActiveUser(adminUserId);
            AdminCredentialEntity credential = register(user, checkedName, credentialJson, pending.challenge(),
                    client);
            auditLog.record(AuditEntry.builder(AuthAuditAction.PASSKEY_REGISTER)
                    .actor(AuditActor.admin(adminUserId, user.getUsername()))
                    .target(AuthSupport.TARGET_CREDENTIAL, credential.requiredId(), checkedName)
                    .detail("admin_user_id", adminUserId)
                    .detail("via", "RECOVERY")
                    .build());
            return credential.requiredId();
        });
        if (created == null) {
            throw new IllegalStateException("패스키를 저장하지 못했습니다");
        }
        return created;
    }

    // ---- 로그인한 계정의 패스키 추가 ----

    /**
     * 로그인한 계정에 패스키를 더하는 등록 옵션(지금 쓰는 기기에 하나 더 만들 때).
     */
    public Map<String, Object> addOptions(long adminUserId, HttpServletRequest request) {
        AdminUserEntity user = users.findById(adminUserId)
                .orElseThrow(NotFoundException::new);
        requireRoomForPasskey(adminUserId);
        byte[] challenge = challenges.start(request, Purpose.ADD, adminUserId);
        return creationOptions(user, challenge);
    }

    /**
     * 로그인한 계정에 패스키를 더한다.
     *
     * @return 새 패스키의 id
     */
    public long addRegister(long adminUserId, @Nullable String name, JsonNode credentialJson,
            HttpServletRequest request) {
        String checkedName = AdminPasskeys.requireName(name);
        Pending pending = challenges.consume(request, Purpose.ADD);
        if (pending == null || !pending.isFor(adminUserId)) {
            throw new PasskeyRejectedException();
        }
        ClientAddress client = clientIpResolver.resolve(request);
        Long created = transaction.execute(status -> {
            AdminUserEntity user = users.findById(adminUserId)
                    .orElseThrow(NotFoundException::new);
            AdminCredentialEntity credential = register(user, checkedName, credentialJson, pending.challenge(),
                    client);
            auditLog.record(AuditEntry.builder(AuthAuditAction.PASSKEY_REGISTER)
                    .target(AuthSupport.TARGET_CREDENTIAL, credential.requiredId(), checkedName)
                    .detail("admin_user_id", adminUserId)
                    .detail("via", "SESSION")
                    .build());
            return credential.requiredId();
        });
        if (created == null) {
            throw new IllegalStateException("패스키를 저장하지 못했습니다");
        }
        return created;
    }

    // ---- 공통 ----

    private Verified verifyAssertion(JsonNode credentialJson, HttpServletRequest request, Purpose purpose,
            @Nullable Long expectedUserId, AuthAuditAction failureAction,
            Supplier<? extends ApiException> rejection) {
        ClientAddress client = clientIpResolver.resolve(request);
        if (purpose == Purpose.LOGIN) {
            guard.requireIpAllowed(client);
        }
        Pending pending = challenges.consume(request, purpose);
        if (pending == null || (expectedUserId != null && !pending.isFor(expectedUserId))) {
            recordAnonymousFailure(failureAction, "no-challenge");
            throw rejection.get();
        }
        Assertion assertion = parseAssertion(credentialJson);
        if (assertion == null) {
            recordAnonymousFailure(failureAction, Reason.MALFORMED.code());
            throw rejection.get();
        }
        AdminUserEntity expectedUser = expectedUserId == null
                ? null
                : users.findById(expectedUserId)
                        .orElseThrow(rejection);
        Optional<AdminCredentialEntity> found = credentials.findByCredentialId(assertion.credentialId());
        AdminUserEntity owner = found.flatMap(credential -> users.findById(credential.getAdminUserId()))
                .orElse(null);
        if (found.isEmpty() || owner == null) {
            if (expectedUser == null) {
                guard.unknownKey(client, failureAction);
            } else {
                guard.verificationFailed(expectedUser, null, failureAction, "unknown-key");
            }
            if (purpose == Purpose.LOGIN) {
                // 회원용 패스키나 기기에 남은 예전 패스키다: 화면이 안내한다. 드러나는 것은 보낸 credential id가 등록되어 있는지뿐이다
                // (AuthExceptions.LoginFailedException 설명)
                throw LoginFailedException.unknownCredential(settings);
            }
            throw rejection.get();
        }
        AdminCredentialEntity credential = found.get();
        long credentialId = credential.requiredId();
        if (expectedUser != null && owner.requiredId() != expectedUser.requiredId()) {
            // 다른 계정의 패스키다. 그 계정이 아니라 로그인한 계정의 실패로 센다.
            guard.verificationFailed(expectedUser, null, failureAction, "other-account");
            throw rejection.get();
        }
        if (guard.rejectionBeforeVerify(owner, credential, failureAction) != null) {
            throw rejection.get();
        }
        byte[] userHandle = assertion.userHandle();
        boolean handleMatches = userHandle == null
                ? purpose != Purpose.LOGIN
                : MessageDigest.isEqual(userHandle, owner.getWebauthnUserHandle());
        if (!handleMatches) {
            guard.verificationFailed(owner, credentialId, failureAction, Reason.USER_HANDLE.code());
            throw rejection.get();
        }
        AssertionResult result;
        try {
            result = verifier.verifyAssertion(pending.challenge(), credential.toPasskeyData(), assertion);
        } catch (PasskeyVerificationException e) {
            if (e.reason() == Reason.SIGN_COUNT) {
                guard.signCountAnomaly(owner, credentialId);
            }
            guard.verificationFailed(owner, credentialId, failureAction, e.reason()
                    .code());
            throw rejection.get();
        }
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> credentials.findById(credentialId)
                .ifPresent(stored -> stored.markUsed(result.signCount(), result.backupState(), now)));
        return new Verified(owner, credential);
    }

    private void recordAnonymousFailure(AuthAuditAction action, String reason) {
        auditLog.recordInNewTransaction(AuditEntry.builder(action)
                .detail("reason", reason)
                .build());
    }

    /** 부른 쪽의 트랜잭션 안에서 등록 응답을 검증하고 저장한다. */
    private AdminCredentialEntity register(AdminUserEntity user, String name, JsonNode credentialJson,
            byte[] challenge, ClientAddress client) {
        requireRoomForPasskey(user.requiredId());
        byte[] attestationObject = decode(credentialJson.path("response"), "attestationObject");
        byte[] clientDataJson = decode(credentialJson.path("response"), "clientDataJSON");
        if (attestationObject == null || clientDataJson == null) {
            throw new PasskeyRejectedException();
        }
        PasskeyData data;
        try {
            data = verifier.verifyRegistration(challenge, attestationObject, clientDataJson);
        } catch (PasskeyVerificationException e) {
            throw new PasskeyRejectedException();
        }
        if (credentials.findByCredentialId(data.credentialId())
                .isPresent()) {
            throw new PasskeyRejectedException();
        }
        AdminCredentialEntity saved = credentials.save(new AdminCredentialEntity(user.requiredId(), data, name));
        events.publishEvent(new AdminSecurityEvent(AdminSecurityEvent.Type.PASSKEY_REGISTERED, user.requiredId(),
                clock.instant(), client.ip()));
        return saved;
    }

    private SetupTarget findSetupUser(String token) {
        AdminTokenEntity found = tokens.findUsable(token, SETUP_KINDS)
                .orElseThrow(() -> new NotFoundException("kasl.auth.error.link-invalid"));
        AdminUserEntity user = users.findById(found.getAdminUserId())
                .filter(candidate -> candidate.getStatus() == AdminAccountStatus.PENDING)
                .filter(candidate -> !candidate.isExpired(clock))
                .orElseThrow(() -> new NotFoundException("kasl.auth.error.link-invalid"));
        return new SetupTarget(found, user);
    }

    private SetupTarget findDeviceUser(String token) {
        AdminTokenEntity found = tokens.findUsable(token, Set.of(AdminTokenKind.ADD_DEVICE))
                .orElseThrow(() -> new NotFoundException("kasl.auth.error.link-invalid"));
        return new SetupTarget(found, findActiveUser(found.getAdminUserId()));
    }

    private AdminUserEntity findActiveUser(long adminUserId) {
        return users.findById(adminUserId)
                .filter(candidate -> candidate.getStatus() == AdminAccountStatus.ACTIVE)
                .filter(candidate -> !candidate.isExpired(clock))
                .orElseThrow(() -> new NotFoundException("kasl.auth.error.link-invalid"));
    }

    private void requireRoomForPasskey(long adminUserId) {
        if (credentials.countByAdminUserId(adminUserId) >= AuthSettings.MAX_PASSKEYS) {
            throw new ConflictException("kasl.auth.error.passkey-limit", AuthSettings.MAX_PASSKEYS);
        }
    }

    private Map<String, Object> creationOptions(AdminUserEntity user, byte[] challenge) {
        return creationOptions(user, challenge, true);
    }

    private Map<String, Object> creationOptions(AdminUserEntity user, byte[] challenge, boolean excludeExisting) {
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("rp", Map.of("id", settings.rpId(), "name", settings.rpId()));
        options.put("user", Map.of("id", encode(user.getWebauthnUserHandle()), "name", user.getUsername(),
                "displayName", user.getDisplayName()));
        options.put("challenge", encode(challenge));
        options.put("pubKeyCredParams",
                List.of(Map.of("type", "public-key", "alg", -7), Map.of("type", "public-key", "alg", -257)));
        options.put("timeout", PasskeyChallenges.TIMEOUT.toMillis());
        options.put("excludeCredentials", excludeExisting ? descriptors(user.requiredId(), true) : List.of());
        options.put("authenticatorSelection",
                Map.of("residentKey", "required", "requireResidentKey", true, "userVerification", "required"));
        options.put("attestation", "none");
        return options;
    }

    private Map<String, Object> requestOptions(byte[] challenge, List<Map<String, Object>> allowCredentials) {
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("challenge", encode(challenge));
        options.put("timeout", PasskeyChallenges.TIMEOUT.toMillis());
        options.put("rpId", settings.rpId());
        options.put("allowCredentials", allowCredentials);
        options.put("userVerification", "required");
        return options;
    }

    private List<Map<String, Object>> descriptors(long adminUserId, boolean includeSuspended) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (AdminCredentialEntity credential : credentials.findByAdminUserIdOrderByIdAsc(adminUserId)) {
            if (includeSuspended || credential.getSuspendedAt() == null) {
                result.add(Map.of("type", "public-key", "id", encode(credential.getCredentialId())));
            }
        }
        return result;
    }

    private static @Nullable Assertion parseAssertion(JsonNode credentialJson) {
        JsonNode response = credentialJson.path("response");
        byte[] credentialId = decode(credentialJson, "rawId");
        byte[] authenticatorData = decode(response, "authenticatorData");
        byte[] clientDataJson = decode(response, "clientDataJSON");
        byte[] signature = decode(response, "signature");
        if (credentialId == null || authenticatorData == null || clientDataJson == null || signature == null) {
            return null;
        }
        return new Assertion(credentialId, decode(response, "userHandle"), authenticatorData, clientDataJson,
                signature);
    }

    private static byte @Nullable [] decode(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (!value.isString()) {
            return null;
        }
        try {
            byte[] decoded = Base64.getUrlDecoder()
                    .decode(value.asString());
            return decoded.length == 0 ? null : decoded;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String encode(byte[] value) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(value);
    }

    /**
     * 검증을 통과한 서명의 주인.
     *
     * @param user
     *            계정
     * @param credential
     *            쓴 패스키
     */
    public record Verified(AdminUserEntity user, AdminCredentialEntity credential) {
    }

    /**
     * 링크로 설정하는 화면에 내줄 값.
     *
     * @param username
     *            아이디
     * @param displayName
     *            표시 이름
     * @param kind
     *            링크의 종류. 화면이 종류에 맞는 안내를 보여 준다
     * @param emailRequired
     *            계정에 이메일이 없어 등록할 때 주소를 함께 받아야 하는지(첫 관리자)
     * @param publicKey
     *            등록 옵션({@code PublicKeyCredentialCreationOptions}의 JSON 모양)
     */
    public record SetupOptions(String username, String displayName, AdminTokenKind kind, boolean emailRequired,
            Map<String, Object> publicKey) {
    }

    /**
     * 링크로 설정을 마친 결과.
     *
     * @param recoveryCodes
     *            복구 코드의 원문. 이 응답에서 한 번만 보인다
     * @param emailVerification
     *            보낼 이메일 확인 메일. 없으면 {@code null}
     */
    public record SetupResult(List<String> recoveryCodes, @Nullable EmailVerification emailVerification) {

        /**
         * 복구 코드가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "SetupResult[recoveryCodes=****]";
        }
    }

    private record SetupTarget(AdminTokenEntity token, AdminUserEntity user) {
    }
}
