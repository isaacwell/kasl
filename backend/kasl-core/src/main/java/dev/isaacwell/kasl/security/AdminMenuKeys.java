package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.NearestNames;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 코드가 등록에 적은 관리자 메뉴의 키(권한 선언, 콘텐츠 종류, 파일 소유자 종류, 댓글 대상, AI 도구)가 등록된 메뉴에 있는지 시작할 때 본다.
 *
 * <p>
 * 없는 메뉴의 권한은 어느 역할에도 줄 수 없다. 그대로 시작하면 최고관리자만 그 기능을 쓸 수 있게 되고, 최고관리자로 확인하는 개발자에게는 아무것도 드러나지 않는다.
 */
@ModuleApi
public final class AdminMenuKeys {

    private AdminMenuKeys() {
    }

    /**
     * 메뉴 키와 동작이 등록된 관리자 메뉴에 있는지 본다.
     *
     * @param declaration
     *            키를 적은 곳(예: {@code @RequiresPermission}, {@code 콘텐츠 종류 notice}). 메시지의 앞에 나온다
     * @param menu
     *            적은 메뉴 키
     * @param action
     *            적은 동작. 키만 적는 등록이면 {@code null}
     * @param menus
     *            등록된 관리자 메뉴의 키와 그 메뉴가 쓰는 동작({@code AdminMenus.actionsByKey()})
     * @return 어긋나면 무엇을 고칠지 알리는 문장, 맞으면 빈 값
     */
    public static Optional<String> problem(String declaration, String menu, @Nullable PermissionAction action,
            Map<String, Set<PermissionAction>> menus) {
        Set<PermissionAction> actions = menus.get(menu);
        if (actions == null) {
            return Optional.of(declaration + "의 메뉴 키 '" + menu
                    + "'가 등록된 관리자 메뉴(AdminMenu 빈)에 없습니다. 어느 역할에도 줄 수 없어 최고관리자만 사용할 수 있게 됩니다."
                    + " 메뉴를 AdminMenu 빈으로 등록하거나 키를 수정하세요. " + nearestKeys(menu, menus.keySet()));
        }
        if (action != null && !actions.contains(action)) {
            return Optional.of(declaration + "의 메뉴 '" + menu + "'는 동작 " + action + "을 사용하지 않습니다(등록한 동작: " + actions
                    + "). 역할에 줄 수 없어 최고관리자만 사용할 수 있게 됩니다. AdminMenu 등록에 동작을 추가하거나 선언의 동작을 수정하세요");
        }
        return Optional.empty();
    }

    /** 잘못 적은 키와 가까운 등록된 키 셋과 등록된 키의 수. */
    private static String nearestKeys(String menu, Set<String> keys) {
        if (keys.isEmpty()) {
            return "등록된 메뉴가 하나도 없습니다";
        }
        List<String> nearest = NearestNames.find(menu, keys, 3);
        return "가까운 등록된 키: " + String.join(", ", nearest) + " (등록된 메뉴 " + keys.size() + "개)";
    }
}
