package dev.isaacwell.kasl.publishing.internal;

import dev.isaacwell.kasl.review.ReviewAlertType;

/**
 * 글의 언어에서 나오는 점검 알림의 종류.
 */
public enum ContentLocaleAlertType implements ReviewAlertType {

    /**
     * 사이트 언어 목록({@code kasl.i18n.locales})에 없는 언어로 쓴 글이 남아 있다. 콘텐츠 종류마다 하나이고 그 종류의 메뉴 담당자도 본다. 화면은 알림의
     * 메뉴({@code menu})를 가진 메뉴 항목의 화면(그 종류의 목록)으로 잇는다({@code link}가 {@code menu-list}).
     */
    DISABLED_LOCALE_CONTENT("disabled-locale-content", "menu-list");

    private final String code;

    private final String link;

    ContentLocaleAlertType(String code, String link) {
        this.code = code;
        this.link = link;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return "kasl.review.alert." + code;
    }

    @Override
    public String link() {
        return link;
    }
}
