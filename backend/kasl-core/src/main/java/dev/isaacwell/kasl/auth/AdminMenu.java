package dev.isaacwell.kasl.auth;

import dev.isaacwell.kasl.auth.internal.SuperAdminFeature;
import dev.isaacwell.kasl.security.PermissionAction;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 관리자 메뉴 하나. 코어, 선택 모듈, 사이트 기능이 빈으로 등록한다.
 *
 * <p>
 * 권한은 메뉴 × 동작이다. 메뉴 목록은 DB가 아니라 이 등록에서 오고, 등록한 메뉴는 역할 편집 화면에 자동으로 나타난다. 새 메뉴는 어느 역할에도 자동으로 붙지 않는다(사유 없는 권한 부여가 되므로).
 * 코드에서 사라진 메뉴의 권한 행은 판정에서 무시한다.
 *
 * <pre>
 * &#64;Bean
 * AdminMenu noticeMenu() {
 *     return AdminMenu.site("notice", "site.notice.menu", AdminMenuGroup.CONTENT, PermissionAction.VIEW,
 *             PermissionAction.CREATE, PermissionAction.UPDATE, PermissionAction.DELETE);
 * }
 * </pre>
 *
 * <p>
 * 최고관리자 전용 기능(계정·역할 관리, 감사 로그 등)은 역할로 나눠 줄 수 없으므로 메뉴로 등록하지 않는다({@link SuperAdminFeature}).
 *
 * @param key
 *            메뉴 키. {@code @RequiresPermission(menu = …)}에 쓰는 값이다. 소문자, 숫자, 붙임표만 쓴다
 * @param labelKey
 *            표시 이름의 메시지 키
 * @param group
 *            업무 묶음. 관리자 화면의 왼쪽 메뉴와 역할 편집 화면의 권한 표가 이 묶음으로 나눈다. 기본 역할 "콘텐츠 담당자"는 첫 관리자를 만들 때 콘텐츠 묶음의 메뉴로 만든다
 * @param actions
 *            이 메뉴가 쓰는 동작. 역할 편집 화면은 이 동작만 보여 준다
 * @param personalData
 *            개인정보를 처리하는 메뉴인지. 기본 역할 "콘텐츠 담당자"에 넣지 않고, 조회·내려받기가 감사 로그에 남아야 한다
 * @param zone
 *            관리자 메뉴의 구역. 사이트 기능의 메뉴는 관리자 화면의 같은 업무 묶음에서 코어 메뉴 뒤에 온다
 * @param order
 *            구역 안의 순서. 작은 값이 앞이다
 */
public record AdminMenu(String key, String labelKey, AdminMenuGroup group, Set<PermissionAction> actions,
        boolean personalData, AdminMenuZone zone, int order) {

    private static final Pattern KEY = Pattern.compile("[a-z][a-z0-9-]{0,49}");

    /**
     * 값을 검증하고 동작 목록을 고칠 수 없게 복사한다.
     */
    public AdminMenu {
        if (!KEY.matcher(key)
                .matches()) {
            throw new IllegalArgumentException("메뉴 키는 소문자로 시작하고 소문자, 숫자, 붙임표만 사용할 수 있습니다: " + key);
        }
        if (actions.isEmpty()) {
            throw new IllegalArgumentException("메뉴에는 동작이 하나 이상 있어야 합니다: " + key);
        }
        actions = Collections.unmodifiableSet(EnumSet.copyOf(actions));
    }

    /**
     * 사이트 기능의 메뉴. 관리자 화면과 권한 표에서는 정한 업무 묶음의 코어 메뉴 뒤에 온다.
     */
    public static AdminMenu site(String key, String labelKey, AdminMenuGroup group, PermissionAction... actions) {
        return new AdminMenu(key, labelKey, group, toSet(actions), false, AdminMenuZone.SITE, 0);
    }

    /**
     * 코어와 선택 모듈의 메뉴. 코어 구역에 들어간다. 사이트 코드는 쓰지 않는다.
     */
    public static AdminMenu core(String key, String labelKey, AdminMenuGroup group, PermissionAction... actions) {
        return new AdminMenu(key, labelKey, group, toSet(actions), false, AdminMenuZone.CORE, 0);
    }

    /**
     * 개인정보를 처리하는 메뉴로 표시한다.
     */
    public AdminMenu withPersonalData() {
        return new AdminMenu(key, labelKey, group, actions, true, zone, order);
    }

    /**
     * 구역 안의 순서를 정한다.
     */
    public AdminMenu withOrder(int newOrder) {
        return new AdminMenu(key, labelKey, group, actions, personalData, zone, newOrder);
    }

    private static Set<PermissionAction> toSet(PermissionAction... actions) {
        if (actions.length == 0) {
            return Set.of();
        }
        return EnumSet.copyOf(Arrays.asList(actions));
    }
}
