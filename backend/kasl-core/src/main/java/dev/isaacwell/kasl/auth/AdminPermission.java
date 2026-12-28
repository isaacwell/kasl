package dev.isaacwell.kasl.auth;

import dev.isaacwell.kasl.security.PermissionAction;
import java.util.Locale;

/**
 * 권한 하나: 메뉴 × 동작. 글자로는 {@code notice:UPDATE}처럼 쓴다.
 *
 * @param menu
 *            메뉴 키
 * @param action
 *            동작
 */
public record AdminPermission(String menu, PermissionAction action) implements Comparable<AdminPermission> {

    /**
     * {@code 메뉴:동작} 글자를 읽는다.
     *
     * @throws IllegalArgumentException
     *             모양이 맞지 않거나 모르는 동작일 때
     */
    public static AdminPermission parse(String text) {
        int colon = text.indexOf(':');
        if (colon <= 0 || colon == text.length() - 1) {
            throw new IllegalArgumentException("권한은 메뉴:동작 형식이어야 합니다: " + text);
        }
        return new AdminPermission(text.substring(0, colon), PermissionAction.valueOf(text.substring(colon + 1)
                .toUpperCase(Locale.ROOT)));
    }

    /**
     * {@code 메뉴:동작} 글자.
     */
    @Override
    public String toString() {
        return menu + ":" + action.name();
    }

    @Override
    public int compareTo(AdminPermission other) {
        int byMenu = menu.compareTo(other.menu);
        return byMenu != 0 ? byMenu : action.compareTo(other.action);
    }
}
