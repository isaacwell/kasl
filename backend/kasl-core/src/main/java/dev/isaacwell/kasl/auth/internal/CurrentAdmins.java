package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminAccountStatus;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.auth.AdminPermission;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 지금 로그인한 관리자를 DB의 계정·역할·권한으로 풀어 낸다.
 *
 * <p>
 * 세션에는 계정 id와 로그인에 쓴 패스키 id만 있고, 권한은 요청마다 DB에서 읽는다. 역할이나 권한이 바뀌면 세션을 끝내지만, 그와 별개로 판정은 언제나 지금 값으로 한다. 계정이 사용 중이 아니거나 사용
 * 기간이 지났거나, 세션을 만든 패스키가 지워졌거나 일시 중지됐으면 로그인하지 않은 것으로 본다. 한 요청 안에서는 한 번만 읽는다.
 */
public class CurrentAdmins {

    private static final String ATTRIBUTE = CurrentAdmins.class.getName() + ".principal";

    private final AdminUserRepository users;

    private final AdminRoleRepository roles;

    private final AdminRolePermissionRepository permissions;

    private final AdminCredentialRepository credentials;

    private final AdminMenus menus;

    private final Clock clock;

    /**
     * @param users
     *            계정 저장소
     * @param roles
     *            역할 저장소
     * @param permissions
     *            권한 저장소
     * @param credentials
     *            패스키 저장소(세션을 만든 패스키가 아직 쓸 수 있는지 본다)
     * @param menus
     *            등록된 메뉴
     * @param clock
     *            현재 시각의 출처
     */
    public CurrentAdmins(AdminUserRepository users, AdminRoleRepository roles,
            AdminRolePermissionRepository permissions, AdminCredentialRepository credentials, AdminMenus menus,
            Clock clock) {
        this.credentials = credentials;
        this.users = users;
        this.roles = roles;
        this.permissions = permissions;
        this.menus = menus;
        this.clock = clock;
    }

    /**
     * 지금 요청의 요청 객체. 요청 밖이면 {@code null}.
     */
    public static @Nullable HttpServletRequest currentRequest() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        return attributes instanceof ServletRequestAttributes servlet ? servlet.getRequest() : null;
    }

    /**
     * 인증 정보의 주인을 푼다.
     *
     * @param authentication
     *            요청의 인증 정보
     * @param request
     *            지금 요청. 세션에서 로그인에 쓴 패스키를 읽고, 결과를 요청에 붙여 둔다
     * @return 사용 중인 관리자 계정. 관리자 로그인이 아니거나 계정을 쓸 수 없으면 빈 값
     */
    public Optional<AdminPrincipal> resolve(@Nullable Authentication authentication,
            @Nullable HttpServletRequest request) {
        if (!(authentication instanceof AdminAuthentication admin)) {
            return Optional.empty();
        }
        if (request != null && request.getAttribute(ATTRIBUTE) instanceof AdminPrincipal cached
                && cached.id() == admin.adminUserId()) {
            return Optional.of(cached);
        }
        Optional<AdminPrincipal> loaded = load(admin.adminUserId(), request);
        if (request != null && loaded.isPresent()) {
            request.setAttribute(ATTRIBUTE, loaded.get());
        }
        return loaded;
    }

    private Optional<AdminPrincipal> load(long adminUserId, @Nullable HttpServletRequest request) {
        AdminUserEntity user = users.findById(adminUserId)
                .orElse(null);
        if (user == null || user.getStatus() != AdminAccountStatus.ACTIVE || user.isExpired(clock)) {
            return Optional.empty();
        }
        AdminRoleEntity role = roles.findById(user.getAdminRoleId())
                .orElse(null);
        if (role == null) {
            return Optional.empty();
        }
        Set<AdminPermission> granted = new HashSet<>();
        for (AdminRolePermissionEntity row : permissions.findByAdminRoleId(role.requiredId())) {
            AdminPermission permission = row.toPermission();
            // 코드에서 사라진 메뉴나 동작의 행은 무시한다.
            if (menus.supports(permission)) {
                granted.add(permission);
            }
        }
        HttpSession session = request == null ? null : request.getSession(false);
        Long credentialId = session == null ? null : AdminSessionState.credentialId(session);
        if (credentialId != null && !isUsable(adminUserId, credentialId)) {
            return Optional.empty();
        }
        return Optional.of(new AdminPrincipal(adminUserId, user.getUsername(), user.getDisplayName(),
                role.requiredId(), role.getName(), role.isSystem(), granted, credentialId));
    }

    /**
     * 세션을 만든 패스키가 아직 그 계정의 것으로 남아 있고 일시 중지되지 않았는지. 패스키를 지우거나 중지할 때(복구 완료 포함) 그 세션 행을 지우지만, 그 순간 진행 중이던 로그인이 뒤늦게 만든 세션은
     * 지워지지 않는다. 그런 세션을 쓸 수 없게 요청마다 확인한다.
     */
    private boolean isUsable(long adminUserId, long credentialId) {
        return credentials.findById(credentialId)
                .filter(credential -> credential.getAdminUserId() == adminUserId)
                .filter(credential -> credential.getSuspendedAt() == null)
                .isPresent();
    }
}
