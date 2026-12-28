package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.auth.AdminMenuZone;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.auth.AdminPermission;
import dev.isaacwell.kasl.auth.AdminRole;
import dev.isaacwell.kasl.auth.AdminRoles;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresReauth;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 역할과 권한 API ({@code /api/admin/roles/**}).
 *
 * <p>
 * 최고관리자 전용이고 재인증이 필요하다. 모든 변경은 사유가 필수다(없으면 400). 권한은 {@code 메뉴:동작} 글자(예: {@code notice:UPDATE})로 주고받는다. 역할의 권한을 바꾸면 그
 * 역할을 가진 계정의 세션이 모두 끝난다.
 */
@RestController
@SuperAdminOnly
@RequiresReauth
public class AdminRoleController {

    private static final String BASE = "/api/admin/roles";

    private final AdminRoles roles;

    private final AdminMenus menus;

    private final AdminMenuLabels labels;

    private final TransactionTemplate transaction;

    /**
     * @param roles
     *            역할 관리
     * @param menus
     *            등록된 메뉴
     * @param labels
     *            메뉴의 표시 이름
     * @param transactionManager
     *            버전 확인과 변경을 묶는 데 쓴다
     */
    public AdminRoleController(AdminRoles roles, AdminMenus menus, AdminMenuLabels labels,
            PlatformTransactionManager transactionManager) {
        this.roles = roles;
        this.menus = menus;
        this.labels = labels;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * 모든 역할. 최고관리자가 먼저이고 그 뒤는 이름 순이다.
     */
    @GetMapping(BASE)
    List<RoleView> list() {
        return roles.list()
                .stream()
                .map(this::toView)
                .toList();
    }

    /**
     * 역할 편집 화면의 메뉴 × 동작 목록: 등록된 메뉴마다 쓸 수 있는 동작과 개인정보 처리 여부, 그리고 권한을 준 역할이 하나도 없는 메뉴. 없어진 메뉴의 남은 권한 행은 역할마다
     * {@code orphanedPermissions}에 있다.
     */
    @GetMapping(BASE + "/menus")
    MenuCatalog menus() {
        List<MenuItem> items = menus.all()
                .stream()
                .map(this::toItem)
                .toList();
        List<String> unassigned = roles.menusWithoutRole()
                .stream()
                .map(AdminMenu::key)
                .toList();
        return new MenuCatalog(items, unassigned, roles.superAdminOnlyMenus());
    }

    /**
     * 메뉴를 "최고관리자만 씀"으로 표시하거나 표시를 푼다. 표시한 메뉴는 역할에 배정되지 않아도 대시보드 알림에서 빠진다. 바뀐 메뉴 목록을 돌려준다.
     */
    @PutMapping(BASE + "/menus/{key}/super-admin-only")
    MenuCatalog markSuperAdminOnly(@PathVariable String key, @Valid @RequestBody SuperAdminOnlyRequest body) {
        roles.markSuperAdminOnly(key, Boolean.TRUE.equals(body.superAdminOnly()), body.reason());
        return menus();
    }

    /**
     * 역할 하나.
     */
    @GetMapping(BASE + "/{id}")
    RoleView get(@PathVariable long id) {
        return toView(roles.get(id));
    }

    /**
     * 역할을 만든다.
     */
    @PostMapping(BASE)
    ResponseEntity<RoleView> create(@Valid @RequestBody RoleRequest body) {
        AdminRole created = roles.create(body.name(), body.description(), parse(body.permissions()), body.reason());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(toView(created));
    }

    /**
     * 역할의 이름, 설명, 권한을 바꾼다. 준 권한 목록이 기존 권한을 통째로 대신한다. 최고관리자 역할은 고칠 수 없다(403).
     */
    @PutMapping(BASE + "/{id}")
    RoleView update(@PathVariable long id,
            @Valid @RequestBody RoleRequest body) {
        Set<AdminPermission> granted = parse(body.permissions());
        Long version = body.version();
        return toView(Objects.requireNonNull(transaction.execute(status -> {
            if (version != null) {
                roles.requireVersion(id, version);
            }
            return roles.update(id, body.name(), body.description(), granted, body.reason());
        })));
    }

    /**
     * 역할을 지운다. 그 역할을 가진 계정이 있으면 409다. 사유는 요청 본문으로 받는다.
     */
    @DeleteMapping(BASE + "/{id}")
    ResponseEntity<Void> delete(@PathVariable long id,
            @Valid @RequestBody DeleteRequest body) {
        roles.delete(id, body.reason());
        return ResponseEntity.noContent()
                .build();
    }

    private static Set<AdminPermission> parse(List<String> permissions) {
        Set<AdminPermission> parsed = new LinkedHashSet<>();
        for (String text : permissions) {
            try {
                parsed.add(AdminPermission.parse(text));
            } catch (IllegalArgumentException e) {
                throw InvalidInputException.of("permissions", "kasl.auth.error.unknown-permission", text);
            }
        }
        return parsed;
    }

    private RoleView toView(AdminRole role) {
        return new RoleView(role.id(), role.name(), role.description(), role.system(), toStrings(role.permissions()),
                toStrings(role.orphanedPermissions()), roles.accountCount(role.id()), role.version());
    }

    private MenuItem toItem(AdminMenu menu) {
        return new MenuItem(menu.key(), labels.of(menu), menu.group(), menu.zone(),
                menu.order(), menu.personalData(), menu.actions()
                        .stream()
                        .sorted()
                        .toList());
    }

    private static List<String> toStrings(List<AdminPermission> permissions) {
        return permissions.stream()
                .map(AdminPermission::toString)
                .toList();
    }

    /**
     * 역할 생성·수정 요청.
     *
     * @param name
     *            이름
     * @param description
     *            설명
     * @param permissions
     *            줄 권한({@code 메뉴:동작}). 등록된 메뉴가 쓰는 동작만 줄 수 있다
     * @param version
     *            화면이 읽은 버전. 수정할 때 보낸다
     * @param reason
     *            사유
     */
    public record RoleRequest(@NotBlank @Size(max = 50) String name, @Size(max = 200) @Nullable String description,
            @NotNull List<@NotBlank String> permissions, @Nullable Long version,
            @NotBlank @Size(max = 500) String reason) {
    }

    /**
     * "최고관리자만 씀" 표시 요청.
     *
     * @param superAdminOnly
     *            참이면 표시, 거짓이면 표시를 푼다
     * @param reason
     *            사유
     */
    public record SuperAdminOnlyRequest(@NotNull Boolean superAdminOnly, @NotBlank @Size(max = 500) String reason) {
    }

    /**
     * 역할 삭제 요청.
     *
     * @param reason
     *            사유
     */
    public record DeleteRequest(@NotBlank @Size(max = 500) String reason) {
    }

    /**
     * 역할 하나.
     *
     * @param id
     *            역할 id
     * @param name
     *            이름
     * @param description
     *            설명
     * @param system
     *            고정 역할 "최고관리자"인지. 고치거나 지울 수 없다
     * @param permissions
     *            등록된 메뉴의 권한({@code 메뉴:동작})
     * @param orphanedPermissions
     *            코드에서 없어진 메뉴나 동작의 남은 권한 행. 판정에서는 무시된다. 역할을 저장하면 지워진다
     * @param accountCount
     *            이 역할을 가진 계정의 수. 0이어야 지울 수 있다
     * @param version
     *            낙관적 잠금 버전
     */
    public record RoleView(long id, String name, @Nullable String description, boolean system, List<String> permissions,
            List<String> orphanedPermissions, long accountCount, long version) {
    }

    /**
     * 역할 편집 화면의 메뉴 목록.
     *
     * @param menus
     *            등록된 메뉴(코어 구역이 먼저)
     * @param unassignedMenus
     *            권한을 준 역할이 하나도 없는 메뉴의 키. 새로 생긴 메뉴는 어느 역할에도 자동으로 붙지 않는다. "최고관리자만 씀"으로 표시한 메뉴는 빠진다
     * @param superAdminOnlyMenus
     *            "최고관리자만 씀"으로 표시한 메뉴의 키
     */
    public record MenuCatalog(List<MenuItem> menus, List<String> unassignedMenus, List<String> superAdminOnlyMenus) {
    }

    /**
     * 메뉴 하나.
     *
     * @param key
     *            메뉴 키
     * @param label
     *            표시 이름
     * @param group
     *            업무 묶음(관리자 메뉴와 권한 표의 묶음)
     * @param zone
     *            구역
     * @param order
     *            구역 안의 순서
     * @param personalData
     *            개인정보를 처리하는 메뉴인지
     * @param actions
     *            이 메뉴가 쓰는 동작
     */
    public record MenuItem(String key, String label, AdminMenuGroup group, AdminMenuZone zone, int order,
            boolean personalData, List<PermissionAction> actions) {
    }
}
