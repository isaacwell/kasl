package dev.isaacwell.kasl.settings;

import dev.isaacwell.kasl.security.PermissionAction;
import org.jspecify.annotations.Nullable;

/**
 * 설정을 바꿀 수 있는 권한.
 *
 * <p>
 * 정의만 담는다. 실제 검사는 사이트 설정 API({@code /api/admin/settings})가 이 값을 읽어서 한다. {@link Settings}는 권한을 검사하지 않는다(서버 명령과 예약 작업도
 * 설정을 쓰기 때문이다).
 *
 * @param superAdminOnly
 *            최고관리자만 바꿀 수 있는지
 * @param permission
 *            필요한 권한(메뉴×동작, 예: {@code site-info:UPDATE}). 최고관리자 전용이면 {@code null}
 */
public record SettingAccess(boolean superAdminOnly, @Nullable String permission) {

    /**
     * 최고관리자 전용(보안 설정).
     */
    public static SettingAccess superAdmin() {
        return new SettingAccess(true, null);
    }

    /**
     * 주어진 권한(메뉴×동작)이 있는 관리자.
     *
     * @param permission
     *            {@code 메뉴:동작} 모양(동작은 {@link PermissionAction}의 이름)
     * @throws IllegalArgumentException
     *             모양이 맞지 않거나 모르는 동작일 때
     */
    public static SettingAccess permission(String permission) {
        int colon = permission.indexOf(':');
        if (colon <= 0 || colon == permission.length() - 1) {
            throw new IllegalArgumentException("권한은 메뉴:동작 형식이어야 합니다: " + permission);
        }
        PermissionAction.valueOf(permission.substring(colon + 1));
        return new SettingAccess(false, permission);
    }
}
