package dev.isaacwell.kasl.auth;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 역할: 권한 묶음. 계정에는 역할 하나를 준다.
 *
 * @param id
 *            역할 id
 * @param name
 *            이름
 * @param description
 *            설명
 * @param system
 *            고정 역할 "최고관리자"인지. 고칠 수 없고 모든 권한을 갖는다
 * @param permissions
 *            등록된 메뉴의 권한(메뉴, 동작 순)
 * @param orphanedPermissions
 *            코드에서 사라진 메뉴나 동작의 권한 행. 판정에서는 무시하고, 역할 편집 화면이 "없어진 메뉴"로 보여 정리하게 한다
 * @param version
 *            낙관적 잠금 버전
 */
@ModuleApi
public record AdminRole(long id, String name, @Nullable String description, boolean system,
        List<AdminPermission> permissions, List<AdminPermission> orphanedPermissions, long version) {

    /**
     * 목록을 고칠 수 없게 복사한다.
     */
    public AdminRole {
        permissions = List.copyOf(permissions);
        orphanedPermissions = List.copyOf(orphanedPermissions);
    }
}
