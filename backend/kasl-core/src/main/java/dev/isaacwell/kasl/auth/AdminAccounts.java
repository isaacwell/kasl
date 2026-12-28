package dev.isaacwell.kasl.auth;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.internal.AdminCredentialRepository;
import dev.isaacwell.kasl.auth.internal.AdminRecoveryCodes;
import dev.isaacwell.kasl.auth.internal.AdminRoleEntity;
import dev.isaacwell.kasl.auth.internal.AdminRoleRepository;
import dev.isaacwell.kasl.auth.internal.AdminSecurityEvent;
import dev.isaacwell.kasl.auth.internal.AdminSessions;
import dev.isaacwell.kasl.auth.internal.AdminTokens;
import dev.isaacwell.kasl.auth.internal.AdminUserEntity;
import dev.isaacwell.kasl.auth.internal.AdminUserRepository;
import dev.isaacwell.kasl.auth.internal.AuthAuditAction;
import dev.isaacwell.kasl.auth.internal.AuthSettings;
import dev.isaacwell.kasl.auth.internal.AuthSupport;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.EmailAddresses;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자 계정 관리. 최고관리자 전용 기능의 서비스 계층이다. HTTP API는 {@code /api/admin/accounts/**}가 제공한다.
 *
 * <ul>
 * <li>계정은 초대 링크로만 만든다. 링크의 토큰 원문은 {@link AdminLink}로 한 번만 돌려주고 DB에는 해시만 남는다. 메일 발송은 부른 쪽이 한다.
 * <li><b>보호 규칙</b>: 마지막 최고관리자는 중지·강등할 수 없다. 자기 계정은 중지, 역할 변경, 재설정 링크 발급을 할 수 없다. 최고관리자에게는 사용 기한을 두지 않는다.
 * <li>역할 변경, 중지, 재설정 링크 발급은 그 계정의 <b>세션을 모두 끝낸다</b>.
 * <li>모든 변경에는 <b>사유</b>가 필요하고 감사 로그에 변경 전후와 함께 남는다.
 * <li>중지, 역할 변경, 재설정 링크 발급, 사용 기한을 당긴 변경, 링크 취소는 다시 적용 기록에 남긴다. 재개나 기한 연장처럼 권한을 넓히는 변경은 남기지 않는다.
 * <li>이메일을 바꾸면 앞서 옛 주소로 보낸 링크를 모두 취소한다.
 * </ul>
 */
@Transactional
@ModuleApi
public class AdminAccounts {

    private static final Pattern USERNAME = Pattern.compile("[a-z0-9][a-z0-9._-]{2,31}");

    private static final int MAX_DISPLAY_NAME_LENGTH = 50;

    private static final int USER_HANDLE_BYTES = 32;

    private final AdminUserRepository users;

    private final AdminRoleRepository roles;

    private final AdminCredentialRepository credentials;

    private final AdminTokens tokens;

    private final AdminSessions sessions;

    private final AuditLog auditLog;

    private final ReplayLog replayLog;

    private final ApplicationEventPublisher events;

    private final Clock clock;

    private final AuthSettings settings;

    private final AdminRecoveryCodes recoveryCodes;

    private final SecureRandom random = new SecureRandom();

    /**
     * @param users
     *            계정 저장소
     * @param roles
     *            역할 저장소
     * @param credentials
     *            패스키 저장소
     * @param tokens
     *            링크 토큰
     * @param sessions
     *            세션 종료 도구
     * @param auditLog
     *            감사 로그
     * @param replayLog
     *            다시 적용 기록
     * @param events
     *            보안 알림 이벤트를 내는 곳
     * @param clock
     *            현재 시각의 출처
     * @param settings
     *            인증 설정
     * @param recoveryCodes
     *            복구 코드(재설정 링크를 발급할 때 무효로 한다)
     */
    public AdminAccounts(AdminUserRepository users, AdminRoleRepository roles, AdminCredentialRepository credentials,
            AdminTokens tokens, AdminSessions sessions, AuditLog auditLog, ReplayLog replayLog,
            ApplicationEventPublisher events, Clock clock, AuthSettings settings, AdminRecoveryCodes recoveryCodes) {
        this.users = users;
        this.roles = roles;
        this.credentials = credentials;
        this.tokens = tokens;
        this.sessions = sessions;
        this.auditLog = auditLog;
        this.replayLog = replayLog;
        this.events = events;
        this.clock = clock;
        this.settings = settings;
        this.recoveryCodes = recoveryCodes;
    }

    /**
     * 이메일 주소를 다듬어 돌려준다.
     *
     * @throws InvalidInputException
     *             비었거나 형식이 맞지 않을 때
     */
    public static String requireEmail(@Nullable String email) {
        String cleaned = cleanEmail(email);
        if (cleaned == null) {
            throw InvalidInputException.of("email", "kasl.auth.error.required");
        }
        return cleaned;
    }

    /**
     * 계정 목록의 한 쪽(아이디 순). 검색어가 있으면 아이디, 표시 이름, 이메일에 그 글자가 든 계정만 준다.
     *
     * @param query
     *            검색어. 없으면 {@code null}
     * @param page
     *            쪽
     */
    @Transactional(readOnly = true)
    public PageResponse<AdminAccount> search(@Nullable String query, PageRequestParams page) {
        Pageable pageable = page.toPageable(Sort.by("username"));
        Optional<String> pattern = SearchPattern.contains(query);
        Page<AdminUserEntity> found = pattern.isPresent()
                ? users.search(pattern.get(), pageable)
                : users.findAll(pageable);
        return PageResponse.of(found.map(this::toAccount));
    }

    /**
     * 화면이 읽은 뒤로 계정이 바뀌지 않았는지 본다. 수정 API가 변경과 같은 트랜잭션에서 부른다.
     *
     * @param expectedVersion
     *            화면이 가진 버전
     * @throws ConflictException
     *             그 사이에 다른 사람이 고쳤을 때(409)
     */
    @Transactional(readOnly = true)
    public void requireVersion(long id, long expectedVersion) {
        if (find(id).getVersion() != expectedVersion) {
            throw new ConflictException();
        }
    }

    /**
     * 중지되지 않은 최고관리자 계정 전부.
     */
    @Transactional(readOnly = true)
    public List<AdminAccount> activeSuperAdmins() {
        return roles.findBySystemTrue()
                .map(role -> users.findByAdminRoleId(role.requiredId())
                        .stream()
                        .filter(user -> user.getStatus() != AdminAccountStatus.DISABLED)
                        .map(this::toAccount)
                        .toList())
                .orElse(List.of());
    }

    /**
     * 모든 계정(아이디 순).
     */
    @Transactional(readOnly = true)
    public List<AdminAccount> list() {
        return users.findAllByOrderByUsernameAsc()
                .stream()
                .map(this::toAccount)
                .toList();
    }

    /**
     * 계정 하나.
     *
     * @throws NotFoundException
     *             없을 때
     */
    @Transactional(readOnly = true)
    public AdminAccount get(long id) {
        return toAccount(find(id));
    }

    /**
     * 아이디로 계정을 찾는다.
     */
    @Transactional(readOnly = true)
    public Optional<AdminAccount> findByUsername(String username) {
        return users.findByUsername(username.strip()
                .toLowerCase(Locale.ROOT))
                .map(this::toAccount);
    }

    /**
     * 계정을 만들고(설정 대기 상태) 48시간짜리 초대 링크를 발급한다.
     *
     * @param draft
     *            만들 계정
     * @param reason
     *            권한을 주는 사유
     * @return 초대 링크. 부른 쪽이 그 이메일로 보낸다
     * @throws InvalidInputException
     *             값이 맞지 않거나 아이디가 이미 있을 때, 없는 역할일 때, 사용 기한이 지난 날짜이거나 최고관리자에게 기한을 줄 때, 사유가 없을 때
     */
    public AdminLink invite(AdminAccountDraft draft, String reason) {
        String checkedReason = AuthSupport.requireReason(reason);
        String username = requireUsername(draft.username());
        String displayName = requireDisplayName(draft.displayName());
        String email = cleanEmail(draft.email());
        AdminRoleEntity role = roles.findById(draft.roleId())
                .orElseThrow(() -> InvalidInputException.of("roleId", "kasl.auth.error.unknown-role"));
        requireNotPast(draft.expiresOn());
        requireNoExpiryForSuperAdmin(role, draft.expiresOn());
        byte[] handle = new byte[USER_HANDLE_BYTES];
        random.nextBytes(handle);
        AdminUserEntity user = users
                .save(new AdminUserEntity(handle, username, displayName, email, role.requiredId(), draft.expiresOn()));
        AdminTokens.Issued issued = tokens.issue(user.requiredId(), AdminTokenKind.INVITE,
                AuthSettings.SETUP_LINK_VALIDITY);
        auditLog.record(AuditEntry.builder(AuthAuditAction.ACCOUNT_CREATE)
                .target(AuthSupport.TARGET_ADMIN, user.requiredId(), username)
                .detail("role", roleDetail(role))
                .detail("expires_on", draft.expiresOn() == null ? null : String.valueOf(draft.expiresOn()))
                .detail("reason", checkedReason)
                .build());
        return toLink(user, AdminTokenKind.INVITE, issued);
    }

    /**
     * 아직 설정을 마치지 않은 계정의 초대 링크를 다시 발급한다. 이전 링크는 취소된다.
     *
     * @throws ConflictException
     *             설정 대기 상태가 아니거나 이미 패스키가 있거나 로그인한 적이 있을 때(그때는 재설정 링크를 쓴다), 사용 기한이 지났을 때
     */
    public AdminLink reissueInvite(long id, String reason) {
        String checkedReason = AuthSupport.requireReason(reason);
        AdminUserEntity user = find(id);
        if (!awaitsInvite(user)) {
            throw new ConflictException("kasl.auth.error.not-pending");
        }
        requireNotExpired(user);
        tokens.revokeAll(id);
        AdminTokens.Issued issued = tokens.issue(id, AdminTokenKind.INVITE, AuthSettings.SETUP_LINK_VALIDITY);
        recordLinkIssue(user, AdminTokenKind.INVITE, issued, 0, checkedReason);
        return toLink(user, AdminTokenKind.INVITE, issued);
    }

    /**
     * 초대 링크를 다시 보낼 수 있는 계정인지: 초대를 받고 아직 설정을 마치지 않았고 사용 기한이 남았다.
     *
     * @throws NotFoundException
     *             없을 때
     */
    @Transactional(readOnly = true)
    public boolean canReissueInvite(long id) {
        AdminUserEntity user = find(id);
        return awaitsInvite(user) && !user.isExpired(clock);
    }

    private boolean awaitsInvite(AdminUserEntity user) {
        return user.getStatus() == AdminAccountStatus.PENDING && credentials.countByAdminUserId(user.requiredId()) == 0
                && user.getLastLoginAt() == null;
    }

    /**
     * 표시 이름, 이메일, 사용 기한을 고친다. 이미 기한이 지난 계정도 기한을 그대로 두면 다른 값을 고칠 수 있다.
     *
     * <p>
     * 이메일을 바꾸면 확인 상태가 풀리고 앞서 보낸 링크가 모두 취소된다. 초대 링크로 설정을 마치면 지금 주소가 확인된 것으로 바뀌므로, 옛 주소로 보낸 링크를 살려 두면 그 메일을 받은 사람이 새 주소의
     * 계정을 갖게 된다. 새 링크는 부른 쪽이 {@link #reissueInvite}로 보낸다.
     *
     * @throws InvalidInputException
     *             값이 맞지 않을 때, 사용 기한을 지난 날짜로 바꾸거나 최고관리자에게 기한을 줄 때, 사유가 없을 때
     */
    public AdminAccount update(long id, String displayName, @Nullable String email, @Nullable LocalDate expiresOn,
            String reason) {
        String checkedReason = AuthSupport.requireReason(reason);
        AdminUserEntity user = find(id);
        String checkedName = requireDisplayName(displayName);
        String checkedEmail = cleanEmail(email);
        if (!Objects.equals(expiresOn, user.getExpiresOn())) {
            requireNotPast(expiresOn);
        }
        requireNoExpiryForSuperAdmin(roleOf(user), expiresOn);
        Map<String, @Nullable Object> before = new LinkedHashMap<>();
        before.put("display_name", user.getDisplayName());
        before.put("expires_on", user.getExpiresOn() == null ? null : String.valueOf(user.getExpiresOn()));
        boolean emailChanged = checkedEmail == null ? user.getEmail() != null : !checkedEmail.equals(user.getEmail());
        LocalDate previousExpiry = user.getExpiresOn();
        user.changeProfile(checkedName, checkedEmail, expiresOn);
        if (expiresOn != null && (previousExpiry == null || expiresOn.isBefore(previousExpiry))) {
            replayLog.record(AuthSupport.REPLAY_ACCOUNT_EXPIRY, ReplayTarget.of(AuthSupport.TARGET_ADMIN, id),
                    Map.of("expires_on", expiresOn.toString()));
        }
        int linksRevoked = emailChanged ? tokens.revokeAll(id) : 0;
        if (linksRevoked > 0) {
            replayLog.record(AuthSupport.REPLAY_TOKEN_REVOKE, ReplayTarget.of(AuthSupport.TARGET_ADMIN, id), Map.of());
        }
        Map<String, @Nullable Object> after = new LinkedHashMap<>();
        after.put("display_name", checkedName);
        after.put("expires_on", expiresOn == null ? null : String.valueOf(expiresOn));
        auditLog.record(AuditEntry.builder(AuthAuditAction.ACCOUNT_UPDATE)
                .target(AuthSupport.TARGET_ADMIN, id, user.getUsername())
                .detail("before", before)
                .detail("after", after)
                .detail("email_changed", emailChanged)
                .detail("links_revoked", linksRevoked)
                .detail("reason", checkedReason)
                .build());
        users.flush();
        return toAccount(user);
    }

    /**
     * 계정의 역할을 바꾸고 그 계정의 세션을 모두 끝낸다.
     *
     * @throws ForbiddenException
     *             자기 자신의 역할을 바꾸려 할 때
     * @throws ConflictException
     *             마지막 최고관리자를 다른 역할로 바꾸려 할 때, 사용 기한이 있는 계정을 최고관리자로 바꾸려 할 때
     */
    public AdminAccount changeRole(long id, long roleId, String reason) {
        String checkedReason = AuthSupport.requireReason(reason);
        AdminUserEntity user = find(id);
        requireNotSelf(id, "kasl.auth.error.self-role-change");
        AdminRoleEntity from = roleOf(user);
        AdminRoleEntity to = roles.findById(roleId)
                .orElseThrow(() -> InvalidInputException.of("roleId", "kasl.auth.error.unknown-role"));
        if (from.requiredId() == to.requiredId()) {
            return toAccount(user);
        }
        if (from.isSystem()) {
            requireNotLastSuperAdmin(user);
        }
        if (to.isSystem() && user.getExpiresOn() != null) {
            throw new ConflictException("kasl.auth.error.expires-role");
        }
        user.changeRole(to.requiredId());
        int ended = sessions.terminateAll(id);
        replayLog.record(AuthSupport.REPLAY_ACCOUNT_ROLE_CHANGE, ReplayTarget.of(AuthSupport.TARGET_ADMIN, id),
                Map.of("roleId", to.requiredId()));
        auditLog.record(AuditEntry.builder(AuthAuditAction.ACCOUNT_ROLE_CHANGE)
                .target(AuthSupport.TARGET_ADMIN, id, user.getUsername())
                .detail("before", roleDetail(from))
                .detail("after", roleDetail(to))
                .detail("sessions_ended", ended)
                .detail("reason", checkedReason)
                .build());
        publish(AdminSecurityEvent.Type.ROLE_CHANGED, id);
        users.flush();
        return toAccount(user);
    }

    /**
     * 계정을 중지한다. 세션을 모두 끝내고 발급한 링크도 취소한다.
     *
     * @throws ForbiddenException
     *             자기 자신을 중지하려 할 때
     * @throws ConflictException
     *             마지막 최고관리자를 중지하려 할 때
     */
    public AdminAccount suspend(long id, String reason) {
        String checkedReason = AuthSupport.requireReason(reason);
        AdminUserEntity user = find(id);
        requireNotSelf(id, "kasl.auth.error.self-suspend");
        if (user.getStatus() == AdminAccountStatus.DISABLED) {
            return toAccount(user);
        }
        if (isSuperAdmin(user)) {
            requireNotLastSuperAdmin(user);
        }
        AdminAccountStatus before = user.getStatus();
        user.changeStatus(AdminAccountStatus.DISABLED);
        tokens.revokeAll(id);
        int ended = sessions.terminateAll(id);
        replayLog.record(AuthSupport.REPLAY_ACCOUNT_SUSPEND, ReplayTarget.of(AuthSupport.TARGET_ADMIN, id), Map.of());
        auditLog.record(AuditEntry.builder(AuthAuditAction.ACCOUNT_SUSPEND)
                .target(AuthSupport.TARGET_ADMIN, id, user.getUsername())
                .detail("before", before.name())
                .detail("after", AdminAccountStatus.DISABLED.name())
                .detail("sessions_ended", ended)
                .detail("reason", checkedReason)
                .build());
        publish(AdminSecurityEvent.Type.ACCOUNT_SUSPENDED, id);
        users.flush();
        return toAccount(user);
    }

    /**
     * 중지한 계정을 다시 쓰게 한다. 패스키가 남아 있으면 사용 중, 없으면 설정 대기 상태가 된다.
     */
    public AdminAccount resume(long id, String reason) {
        String checkedReason = AuthSupport.requireReason(reason);
        AdminUserEntity user = find(id);
        if (user.getStatus() != AdminAccountStatus.DISABLED) {
            return toAccount(user);
        }
        AdminAccountStatus after = credentials.countByAdminUserId(id) > 0
                ? AdminAccountStatus.ACTIVE
                : AdminAccountStatus.PENDING;
        user.changeStatus(after);
        auditLog.record(AuditEntry.builder(AuthAuditAction.ACCOUNT_RESUME)
                .target(AuthSupport.TARGET_ADMIN, id, user.getUsername())
                .detail("before", AdminAccountStatus.DISABLED.name())
                .detail("after", after.name())
                .detail("reason", checkedReason)
                .build());
        users.flush();
        return toAccount(user);
    }

    /**
     * 재설정 링크를 발급한다. <b>발급하는 즉시</b> 그 계정의 기존 패스키와 세션, 앞서 발급한 링크를 모두 무효로 하고 계정을 설정 대기 상태로 돌린다(계정 탈취 대응).
     *
     * <p>
     * 자기 계정에는 발급할 수 없다: 로그인한 본인은 내 계정에서 패스키와 복구 코드를 관리하고, 로그인하지 못하는 관리자는 다른 최고관리자나 서버 명령({@code issue-reset-link})으로
     * 링크를 받는다.
     *
     * @return 재설정 링크(48시간)
     * @throws ForbiddenException
     *             자기 계정일 때
     * @throws ConflictException
     *             중지된 계정이거나(먼저 재개한다) 사용 기한이 지났을 때(먼저 기한을 바꾼다)
     */
    public AdminLink issueResetLink(long id, String reason) {
        String checkedReason = AuthSupport.requireReason(reason);
        AdminUserEntity user = find(id);
        requireNotSelf(id, "kasl.auth.error.self-reset");
        if (user.getStatus() == AdminAccountStatus.DISABLED) {
            throw new ConflictException("kasl.auth.error.account-disabled");
        }
        requireNotExpired(user);
        int removed = (int) credentials.countByAdminUserId(id);
        credentials.deleteAll(credentials.findByAdminUserIdOrderByIdAsc(id));
        // 복구 코드도 무효로 한다. 새 코드는 재설정 링크로 첫 패스키를 등록할 때 다시 나온다.
        recoveryCodes.revokeAll(id);
        tokens.revokeAll(id);
        sessions.terminateAll(id);
        user.changeStatus(AdminAccountStatus.PENDING);
        AdminTokens.Issued issued = tokens.issue(id, AdminTokenKind.RESET, AuthSettings.SETUP_LINK_VALIDITY);
        replayLog.record(AuthSupport.REPLAY_ACCOUNT_RESET, ReplayTarget.of(AuthSupport.TARGET_ADMIN, id), Map.of());
        recordLinkIssue(user, AdminTokenKind.RESET, issued, removed, checkedReason);
        publish(AdminSecurityEvent.Type.RESET_LINK_ISSUED, id);
        return toLink(user, AdminTokenKind.RESET, issued);
    }

    /**
     * 그 계정에 발급한, 아직 쓰지 않은 링크를 모두 취소한다.
     *
     * @return 취소한 수
     */
    public int revokeLinks(long id, String reason) {
        String checkedReason = AuthSupport.requireReason(reason);
        AdminUserEntity user = find(id);
        int revoked = tokens.revokeAll(id);
        if (revoked > 0) {
            replayLog.record(AuthSupport.REPLAY_TOKEN_REVOKE, ReplayTarget.of(AuthSupport.TARGET_ADMIN, id), Map.of());
        }
        auditLog.record(AuditEntry.builder(AuthAuditAction.ACCOUNT_LINK_REVOKE)
                .target(AuthSupport.TARGET_ADMIN, id, user.getUsername())
                .detail("revoked", revoked)
                .detail("reason", checkedReason)
                .build());
        return revoked;
    }

    /**
     * 그 계정의 세션을 모두 끝낸다.
     *
     * @return 끝낸 세션 수
     */
    public int terminateSessions(long id, String reason) {
        String checkedReason = AuthSupport.requireReason(reason);
        AdminUserEntity user = find(id);
        int ended = sessions.terminateAll(id);
        auditLog.record(AuditEntry.builder(AuthAuditAction.ACCOUNT_SESSIONS_TERMINATE)
                .target(AuthSupport.TARGET_ADMIN, id, user.getUsername())
                .detail("sessions_ended", ended)
                .detail("reason", checkedReason)
                .build());
        return ended;
    }

    private AdminUserEntity find(long id) {
        return users.findById(id)
                .orElseThrow(NotFoundException::new);
    }

    private void recordLinkIssue(AdminUserEntity user, AdminTokenKind kind, AdminTokens.Issued issued,
            int passkeysRemoved, String reason) {
        // 링크와 토큰은 기록하지 않는다.
        auditLog.record(AuditEntry.builder(AuthAuditAction.ACCOUNT_LINK_ISSUE)
                .target(AuthSupport.TARGET_ADMIN, user.requiredId(), user.getUsername())
                .detail("kind", kind.name())
                .detail("expires_at", issued.expiresAt()
                        .toString())
                .detail("passkeys_removed", passkeysRemoved)
                .detail("reason", reason)
                .build());
    }

    private void publish(AdminSecurityEvent.Type type, long adminUserId) {
        Instant now = clock.instant();
        events.publishEvent(new AdminSecurityEvent(type, adminUserId, now, null));
    }

    private AdminLink toLink(AdminUserEntity user, AdminTokenKind kind, AdminTokens.Issued issued) {
        return new AdminLink(user.requiredId(), user.getUsername(), kind, issued.token(),
                settings.setupUrl(issued.token()), issued.expiresAt());
    }

    private AdminAccount toAccount(AdminUserEntity user) {
        AdminRoleEntity role = roleOf(user);
        Instant lockedUntil = user.isLocked(clock.instant()) ? user.getLockedUntil() : null;
        return new AdminAccount(user.requiredId(), user.getUsername(), user.getDisplayName(), user.getEmail(),
                user.getEmailVerifiedAt() != null, role.requiredId(), role.getName(), role.isSystem(),
                user.getStatus(), lockedUntil, user.getExpiresOn(), user.getLastLoginAt(),
                (int) credentials.countByAdminUserId(user.requiredId()), user.getPendingEmail(),
                user.getLinkMailStatus(), user.getVersion());
    }

    private AdminRoleEntity roleOf(AdminUserEntity user) {
        return roles.findById(user.getAdminRoleId())
                .orElseThrow(() -> new IllegalStateException("계정의 역할이 없습니다: " + user.requiredId()));
    }

    /** 사용 기한으로 새로 정하는 날은 오늘(한국 시간)이나 그 뒤여야 한다. 지난 날짜는 정지와 같은데 세션 종료와 알림이 없다. */
    private void requireNotPast(@Nullable LocalDate expiresOn) {
        if (expiresOn != null && expiresOn.isBefore(KstTime.today(clock))) {
            throw InvalidInputException.of("expiresOn", "kasl.auth.error.expires-past");
        }
    }

    /** 최고관리자에게는 사용 기한을 두지 않는다. 기한이 지나 최고관리자가 하나도 남지 않는 일이 없게 한다. */
    private static void requireNoExpiryForSuperAdmin(AdminRoleEntity role, @Nullable LocalDate expiresOn) {
        if (role.isSystem() && expiresOn != null) {
            throw InvalidInputException.of("expiresOn", "kasl.auth.error.expires-super-admin");
        }
    }

    /** 사용 기한이 지난 계정의 링크는 열어도 쓸 수 없으므로 발급하지 않는다. */
    private void requireNotExpired(AdminUserEntity user) {
        if (user.isExpired(clock)) {
            throw new ConflictException("kasl.auth.error.account-expired");
        }
    }

    private boolean isSuperAdmin(AdminUserEntity user) {
        return roles.findById(user.getAdminRoleId())
                .map(AdminRoleEntity::isSystem)
                .orElse(false);
    }

    private static void requireNotSelf(long targetId, String messageKey) {
        Long actorId = AuthSupport.currentAdminId();
        if (actorId != null && actorId == targetId) {
            throw new ForbiddenException(messageKey);
        }
    }

    /**
     * 중지되지 않은 다른 최고관리자가 하나도 없으면 막는다.
     *
     * <p>
     * 세기 전에 최고관리자 역할의 행을 잠근다. 잠그지 않으면 최고관리자 둘이 동시에 서로를 중지·강등할 때 두 트랜잭션이 모두 상대가 남아 있다고 보고 커밋해, 최고관리자가 하나도 남지 않을 수 있다.
     * 잠금은 트랜잭션이 끝날 때 풀린다. 기다리던 쪽은 앞선 변경이 커밋된 뒤의 수를 센다(READ COMMITTED). 최고관리자를 줄이는 변경은 모두 이 메소드를 거친다.
     */
    private void requireNotLastSuperAdmin(AdminUserEntity user) {
        if (roles.lockById(user.getAdminRoleId())
                .isEmpty()) {
            throw new IllegalStateException("계정의 역할이 없습니다: " + user.requiredId());
        }
        long others = users.countOthersInRole(user.getAdminRoleId(), AdminAccountStatus.DISABLED, user.requiredId());
        if (others == 0) {
            throw new ConflictException("kasl.auth.error.last-super-admin");
        }
    }

    private String requireUsername(String username) {
        String normalized = username.strip()
                .toLowerCase(Locale.ROOT);
        if (!USERNAME.matcher(normalized)
                .matches()) {
            throw InvalidInputException.of("username", "kasl.auth.error.username-format");
        }
        if (users.existsByUsername(normalized)) {
            throw InvalidInputException.of("username", "kasl.auth.error.username-taken");
        }
        return normalized;
    }

    private static String requireDisplayName(String displayName) {
        String trimmed = displayName.strip();
        if (trimmed.isEmpty()) {
            throw InvalidInputException.of("displayName", "kasl.auth.error.required");
        }
        if (trimmed.length() > MAX_DISPLAY_NAME_LENGTH) {
            throw InvalidInputException.of("displayName", "kasl.auth.error.too-long", MAX_DISPLAY_NAME_LENGTH);
        }
        return trimmed;
    }

    private static @Nullable String cleanEmail(@Nullable String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        // 받는 사람 하나의 주소만 받고 도메인을 소문자로 바꾼다
        return EmailAddresses.normalize(email)
                .orElseThrow(() -> InvalidInputException.of("email", "kasl.auth.error.email-format"));
    }

    private static Map<String, Object> roleDetail(AdminRoleEntity role) {
        return Map.of("id", role.requiredId(), "name", role.getName());
    }
}
