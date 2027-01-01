package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.review.ReviewAlertType;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.context.MessageSource;

/**
 * 점검 알림의 종류({@link ReviewAlertType})를 쓸 수 있는지 웹 앱이 시작할 때 본다. 알림은 조건이 맞는 날에야 나오므로 그 전에는 잘못을 알 수 없다: 이름이 겹치면 화면이 두 알림을
 * 하나로 다루고, 문구가 없으면 메시지 키가 그대로 보이고, 없는 메뉴를 적으면 담당자에게 알림이 나오지 않는다.
 *
 * <p>
 * 사유마다의 글({@code <messageKey>.<사유>})은 보지 못한다: 사유는 알림을 만들 때 정해진다.
 */
public final class ReviewAlertTypeCheck {

    private static final Pattern CODE = Pattern.compile("[a-z][a-z0-9-]*");

    private ReviewAlertTypeCheck() {
    }

    /**
     * 등록된 제공자가 내놓는 종류를 모두 본다.
     *
     * @throws IllegalStateException
     *             쓸 수 없는 종류가 있을 때
     */
    public static void verify(List<ReviewAlertProvider> providers, AdminMenus menus, MessageSource messages) {
        Map<String, ReviewAlertType> seen = new HashMap<>();
        // 관리자 한 사람의 알림처럼 제공자가 따로인 코어의 종류도 이름을 차지한다
        for (ReviewAlertType type : CoreReviewAlertType.values()) {
            verify(type, seen, menus, messages);
        }
        for (ReviewAlertProvider provider : providers) {
            if (provider.types()
                    .isEmpty()) {
                throw new IllegalStateException("점검 알림의 제공자가 내놓을 종류를 알리지 않았습니다: " + provider
                        + ". types()가 ReviewAlertType을 하나 이상 돌려주게 하세요");
            }
            for (ReviewAlertType type : provider.types()) {
                verify(type, seen, menus, messages);
            }
        }
    }

    private static void verify(ReviewAlertType type, Map<String, ReviewAlertType> seen, AdminMenus menus,
            MessageSource messages) {
        String code = type.code();
        if (!CODE.matcher(code)
                .matches()) {
            throw new IllegalStateException("점검 알림의 종류 이름이 규칙에 맞지 않습니다: " + code + "(" + describe(type)
                    + "). code()는 소문자로 시작하고 소문자, 숫자, 붙임표만 사용하세요");
        }
        ReviewAlertType other = seen.putIfAbsent(code, type);
        // 제공자 여럿이 같은 종류를 함께 내놓는 것은 겹친 것이 아니다
        if (other != null) {
            if (!other.equals(type)) {
                throw new IllegalStateException("같은 이름의 점검 알림 종류가 둘입니다: " + code + "(" + describe(other) + ", "
                        + describe(type) + "). ReviewAlertType.code()마다 다른 이름을 사용하세요");
            }
            return;
        }
        String labelKey = type.messageKey() + ".label";
        if (messages.getMessage(labelKey, null, null, KaslLocales.ADMIN_LOCALE) == null) {
            throw new IllegalStateException("점검 알림의 종류 " + code + "(" + describe(type) + ")의 표시 이름이 문구 사전에 없습니다. "
                    + "사이트 사전(messages/site…)에 문구를 두세요: " + labelKey);
        }
        String menu = type.menu();
        if (menu != null && !menus.supports(menu, type.menuAction()) && !menus.withheld(menu)) {
            throw new IllegalStateException("점검 알림의 종류 " + code + "(" + describe(type) + ")가 볼 관리자를 정하는 메뉴 " + menu
                    + "가 등록되지 않았거나 그 메뉴에 " + type.menuAction()
                    + " 동작이 없습니다. menu()에 등록한 AdminMenu의 키를 지정하고, menuAction()은 그 메뉴가 사용하는 동작으로 정하세요");
        }
    }

    private static String describe(ReviewAlertType type) {
        return type instanceof Enum<?> constant
                ? constant.getDeclaringClass()
                        .getName() + "." + constant.name()
                : type.getClass()
                        .getName();
    }
}
