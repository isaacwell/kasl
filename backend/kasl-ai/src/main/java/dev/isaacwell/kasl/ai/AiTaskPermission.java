package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.security.PermissionAction;
import org.jspecify.annotations.Nullable;

/**
 * 작업을 부를 수 있는 관리자. AI는 요청자보다 큰 권한을 갖지 않는다.
 *
 * @param superAdminOnly
 *            최고관리자만
 * @param menu
 *            필요한 메뉴 권한의 메뉴(없으면 로그인한 관리자 누구나)
 * @param action
 *            필요한 메뉴 권한의 동작
 * @param editTarget
 *            편집 화면의 작업: 요청이 알린 글({@link AiEditTarget})을 편집할 권한이 있어야 한다
 */
public record AiTaskPermission(boolean superAdminOnly, @Nullable String menu, @Nullable PermissionAction action,
        boolean editTarget) {

    public AiTaskPermission {
        if ((menu == null) != (action == null)) {
            throw new IllegalArgumentException("메뉴와 동작은 함께 지정하거나 둘 다 비워야 합니다");
        }
        if (editTarget && (superAdminOnly || menu != null)) {
            throw new IllegalArgumentException("편집 화면의 작업에는 다른 권한을 함께 지정할 수 없습니다");
        }
    }

    /** 로그인한 관리자 누구나. 입력이 요청자가 직접 넣은 글뿐이고 어느 글에도 매이지 않는 작업에 쓴다. */
    public static AiTaskPermission anyAdmin() {
        return new AiTaskPermission(false, null, null, false);
    }

    /**
     * 편집 화면의 작업: 요청이 알린 글을 편집할 수 있는 관리자(만들기면 그 종류 메뉴의 {@code CREATE}, 고치기면 {@code UPDATE}). 작성 보조가 쓴다.
     */
    public static AiTaskPermission editing() {
        return new AiTaskPermission(false, null, null, true);
    }

    /** 그 메뉴의 그 동작 권한이 있는 관리자. */
    public static AiTaskPermission of(String menu, PermissionAction action) {
        return new AiTaskPermission(false, menu, action, false);
    }

    /** 최고관리자만. */
    public static AiTaskPermission superAdmin() {
        return new AiTaskPermission(true, null, null, false);
    }

    /**
     * 그 관리자가 이 작업을 부를 수 있는지(글에 매이지 않은 확인). 편집 화면의 작업은 글을 알아야 하므로 {@link #allows(AdminPrincipal, AiEditTarget)}로 본다.
     * 여기서는 참이다(목록에 보이고, 부를 때 글의 권한을 본다).
     */
    public boolean allows(AdminPrincipal admin) {
        if (superAdminOnly) {
            return admin.superAdmin();
        }
        return menu == null || action == null || admin.has(menu, action);
    }

    /**
     * 그 관리자가 이 글에 대해 이 작업을 부를 수 있는지.
     *
     * @param target
     *            요청이 알린 글. 편집 화면의 작업은 없으면 거짓이다
     */
    public boolean allows(AdminPrincipal admin, @Nullable AiEditTarget target) {
        if (editTarget) {
            return target != null && target.allows(admin);
        }
        return allows(admin);
    }
}
