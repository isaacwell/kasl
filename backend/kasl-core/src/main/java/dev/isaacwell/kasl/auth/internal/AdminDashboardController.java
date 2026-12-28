package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.auth.AdminRoles;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 최고관리자 대시보드의 안내에 쓰는 조회.
 *
 * <p>
 * 새로 생긴 메뉴는 어느 역할에도 자동으로 붙지 않으므로, 최고관리자가 대시보드에서 "역할에 배정되지 않은 메뉴"를 보고 역할 편집으로 가게 한다. 역할 관리 API는 재인증이 필요하지만 이 조회는 메뉴의 이름만
 * 내므로 <b>재인증 없이</b> 부른다(대시보드를 열 때마다 패스키를 확인하게 하지 않는다).
 */
@RestController
public class AdminDashboardController {

    /** 역할에 배정되지 않은 메뉴를 받는 주소. */
    public static final String UNASSIGNED_MENUS_PATH = "/api/admin/dashboard/unassigned-menus";

    private final AdminRoles roles;

    private final AdminMenuLabels labels;

    /**
     * @param roles
     *            역할 서비스
     * @param labels
     *            메뉴의 표시 이름
     */
    public AdminDashboardController(AdminRoles roles, AdminMenuLabels labels) {
        this.roles = roles;
        this.labels = labels;
    }

    /**
     * 권한을 준 역할이 하나도 없는 메뉴. 없거나 최고관리자가 아닌 관리자가 없으면 빈 목록이다.
     */
    @GetMapping(UNASSIGNED_MENUS_PATH)
    @SuperAdminOnly
    List<UnassignedMenu> unassignedMenus() {
        return roles.menusToAssign()
                .stream()
                .map(this::toView)
                .toList();
    }

    private UnassignedMenu toView(AdminMenu menu) {
        return new UnassignedMenu(menu.key(), labels.of(menu), menu.group(), menu.personalData());
    }

    /**
     * 역할에 배정되지 않은 메뉴 하나.
     *
     * @param key
     *            메뉴 키
     * @param label
     *            표시 이름
     * @param group
     *            업무 묶음(관리자 메뉴와 권한 표의 묶음)
     * @param personalData
     *            개인정보를 처리하는 메뉴인지. 권한을 줄 때 더 조심해야 한다
     */
    public record UnassignedMenu(String key, String label, AdminMenuGroup group, boolean personalData) {
    }
}
