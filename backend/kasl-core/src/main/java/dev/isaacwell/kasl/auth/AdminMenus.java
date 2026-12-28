package dev.isaacwell.kasl.auth;

import dev.isaacwell.kasl.security.PermissionAction;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 등록된 관리자 메뉴의 목록. {@link AdminMenu} 빈을 모은 결과다.
 *
 * <p>
 * 권한 판정, 역할 편집, 현재 사용자 응답이 모두 이 목록 하나를 본다. DB의 권한 행 가운데 여기에 없는 메뉴나 동작의 것은 판정에서 무시한다.
 */
public final class AdminMenus {

    private static final Comparator<AdminMenu> ORDER = Comparator.comparing(AdminMenu::group)
            .thenComparing(AdminMenu::zone)
            .thenComparingInt(AdminMenu::order)
            .thenComparing(AdminMenu::key);

    private final Map<String, AdminMenu> menus;

    private final Set<String> withheldKeys;

    /**
     * @param menus
     *            등록된 메뉴
     * @throws IllegalStateException
     *             같은 키의 메뉴가 둘일 때. 앱이 시작하지 않는다
     */
    public AdminMenus(List<AdminMenu> menus) {
        this(menus, Set.of());
    }

    /**
     * @param menus
     *            등록된 메뉴
     * @param withheldKeys
     *            지금은 내놓지 않지만 API가 권한 선언에 쓰는 메뉴 키({@link AdminMenuProvider#withheldMenuKeys()})
     * @throws IllegalStateException
     *             같은 키의 메뉴가 둘일 때. 앱이 시작하지 않는다
     */
    public AdminMenus(List<AdminMenu> menus, Set<String> withheldKeys) {
        this.withheldKeys = Set.copyOf(withheldKeys);
        Map<String, AdminMenu> collected = new LinkedHashMap<>();
        for (AdminMenu menu : menus.stream()
                .sorted(ORDER)
                .toList()) {
            if (collected.put(menu.key(), menu) != null) {
                throw new IllegalStateException("같은 키의 관리자 메뉴가 두 번 등록됐습니다: " + menu.key());
            }
        }
        this.menus = Map.copyOf(collected);
    }

    /**
     * 모든 메뉴. 업무 묶음의 순서, 묶음 안에서는 코어 구역이 먼저이고 구역 안에서는 순서, 키 순이다. 관리자 화면의 왼쪽 메뉴와 권한 표가 이 순서를 쓴다.
     */
    public List<AdminMenu> all() {
        return menus.values()
                .stream()
                .sorted(ORDER)
                .toList();
    }

    /**
     * 키로 메뉴를 찾는다.
     */
    public Optional<AdminMenu> find(String key) {
        return Optional.ofNullable(menus.get(key));
    }

    /**
     * 지금은 내놓지 않는 메뉴의 키인지({@link AdminMenuProvider#withheldMenuKeys()}). 이 메뉴의 권한은 화면에 보이지 않지만 없어진 메뉴의 것이 아니므로 지우지 않는다.
     */
    public boolean withheld(String key) {
        return withheldKeys.contains(key) && !menus.containsKey(key);
    }

    /**
     * 등록된 메뉴가 쓰는 동작인지.
     */
    public boolean supports(String menu, PermissionAction action) {
        AdminMenu found = menus.get(menu);
        return found != null && found.actions()
                .contains(action);
    }

    /**
     * 메뉴 키마다 그 메뉴가 쓰는 동작. 권한 선언({@code @RequiresPermission})의 메뉴 키와 동작이 등록된 것인지 시작할 때 비교하는 데 쓴다. 지금 내놓지 않는 메뉴의
     * 키({@link AdminMenuProvider#withheldMenuKeys()})는 모든 동작으로 넣는다: 키만 비교한다.
     */
    public Map<String, Set<PermissionAction>> actionsByKey() {
        Map<String, Set<PermissionAction>> found = new LinkedHashMap<>();
        for (String key : withheldKeys) {
            found.put(key, Collections.unmodifiableSet(EnumSet.allOf(PermissionAction.class)));
        }
        for (AdminMenu menu : all()) {
            found.put(menu.key(), menu.actions());
        }
        return Collections.unmodifiableMap(found);
    }

    /**
     * 등록된 메뉴가 쓰는 권한인지.
     */
    public boolean supports(AdminPermission permission) {
        return supports(permission.menu(), permission.action());
    }
}
