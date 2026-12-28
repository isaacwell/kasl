package dev.isaacwell.kasl.security.internal;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 이 요청에는 관리자 화면 주소를 "없는 주소"로 다루라는 표시.
 *
 * <p>
 * IP 접근 제어에 막힌 요청이 관리자 화면 주소를 부르면 주소가 있다는 것도 알리지 않아야 한다. 404 응답을 따로 지어내면 진짜 없는 주소의 응답과 헤더나 본문이 조금이라도 달라질 수 있으므로, 필터가
 * 요청에 이 표시만 남기고 그대로 넘긴다. 화면 주소를 맡는 처리기와 보안 헤더는 표시가 있으면 관리자 주소가 설정되지 않은 것처럼 움직여, 응답이 없는 주소와 글자 하나까지 같아진다.
 */
public final class HiddenAdminArea {

    private static final String ATTRIBUTE = HiddenAdminArea.class.getName() + ".hidden";

    private HiddenAdminArea() {
    }

    /**
     * 이 요청에 표시를 남긴다.
     */
    public static void hide(HttpServletRequest request) {
        request.setAttribute(ATTRIBUTE, true);
    }

    /**
     * 이 요청에 표시가 있는지.
     */
    public static boolean isHidden(HttpServletRequest request) {
        return Boolean.TRUE.equals(request.getAttribute(ATTRIBUTE));
    }
}
