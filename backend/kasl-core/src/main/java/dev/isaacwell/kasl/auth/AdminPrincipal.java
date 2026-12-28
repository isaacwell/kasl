package dev.isaacwell.kasl.auth;

import dev.isaacwell.kasl.security.PermissionAction;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 지금 로그인한 관리자. {@link CurrentAdmin}으로 받는다.
 *
 * <p>
 * 요청마다 DB의 계정·역할·권한으로 다시 만든다. 세션에는 계정 id와 로그인에 쓴 패스키만 있다. 역할이나 권한이 바뀌면 그 계정의 세션이 끝나지만, 판정은 언제나 지금의 DB 값으로 한다.
 *
 * @param id
 *            계정 id
 * @param username
 *            아이디
 * @param displayName
 *            표시 이름
 * @param roleId
 *            역할 id
 * @param roleName
 *            역할 이름
 * @param superAdmin
 *            최고관리자인지
 * @param permissions
 *            역할이 가진 권한. 등록된 메뉴의 것만 담는다(없어진 메뉴의 행은 뺀다). 최고관리자는 이 목록과 관계없이 모든 권한을 갖는다
 * @param credentialId
 *            이 세션을 만든 패스키의 id({@code admin_credential.id}). 요청 밖에서 만들었으면 {@code null}
 */
public record AdminPrincipal(long id, String username, String displayName, long roleId, String roleName,
        boolean superAdmin, Set<AdminPermission> permissions, @Nullable Long credentialId) {

    /**
     * 권한 목록을 고칠 수 없게 복사한다.
     */
    public AdminPrincipal {
        permissions = Set.copyOf(permissions);
    }

    /**
     * 이 메뉴의 이 동작을 할 수 있는지. 최고관리자는 모두 할 수 있다.
     */
    public boolean has(String menu, PermissionAction action) {
        return superAdmin || permissions.contains(new AdminPermission(menu, action));
    }
}
