package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.forms.PublicForm;
import dev.isaacwell.kasl.i18n.KaslLocales;
import org.springframework.context.MessageSource;

/**
 * 관리자 메뉴의 표시 이름. 역할의 권한 표, 역할 고르기, 대시보드의 배정되지 않은 메뉴 안내, 로그인한 사용자의 메뉴가 같은 이름을 쓰게 한 곳에서 푼다.
 *
 * <p>
 * 공개 폼은 권한이 폼마다 따로지만 화면은 "폼 접수" 하나다. 폼의 이름만 보이면 왼쪽 메뉴에서 찾을 수 없으므로 "폼 접수: 문의하기"처럼 화면 이름을 앞에 붙인다.
 */
public final class AdminMenuLabels {

    private static final String FORM_LABEL_KEY = "kasl.forms.menu.named";

    private final MessageSource messages;

    /**
     * @param messages
     *            문구 사전
     */
    public AdminMenuLabels(MessageSource messages) {
        this.messages = messages;
    }

    /**
     * 메뉴의 표시 이름. 문구가 없으면 메시지 키 그대로다.
     */
    public String of(AdminMenu menu) {
        String name = message(menu.labelKey());
        return menu.key()
                .startsWith(PublicForm.MENU_PREFIX) ? message(FORM_LABEL_KEY, name) : name;
    }

    private String message(String key, Object... arguments) {
        String text = messages.getMessage(key, arguments, key, KaslLocales.ADMIN_LOCALE);
        return text == null ? key : text;
    }
}
