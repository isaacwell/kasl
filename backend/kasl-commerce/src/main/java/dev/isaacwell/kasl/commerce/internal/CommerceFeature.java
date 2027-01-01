package dev.isaacwell.kasl.commerce.internal;

import java.time.ZoneId;

/**
 * 주문·결제 모듈이 여러 곳에서 사용하는 이름과 주소.
 */
public final class CommerceFeature {

    /** 관리자 메뉴: 주문의 열람과 공급 처리. */
    public static final String ORDERS_MENU = "commerce-orders";

    /** 관리자 메뉴: 청약철회의 수락·거절과 환급. */
    public static final String REFUNDS_MENU = "commerce-refunds";

    /** 관리자 메뉴: 정기 결제의 금액 인상 예고와 판매자의 해지. */
    public static final String SUBSCRIPTIONS_MENU = "commerce-subscriptions";

    /** 구매자 API의 바탕. 회원 로그인이 필요하다. */
    public static final String BUYER_API = "/api/member/commerce";

    /** 결제창과 등록 창을 오가는 주소의 바탕. 다른 사이트에서 돌아오는 요청이라 세션 없이 주소의 토큰으로만 구분한다. */
    public static final String CONNECTION_API = "/api/public/commerce";

    /** 관리자 API의 바탕. */
    public static final String ADMIN_API = "/api/admin/commerce";

    /** 구매자 화면의 바탕: 주문 내역. 프론트의 {@code createCommerceRoutes}가 같은 주소를 사용한다. */
    public static final String PAGES = "/orders";

    /** 업체를 연결하지 않았음을 나타내는 {@code kasl.commerce.payment.provider}의 값. */
    public static final String NO_PROVIDER = "none";

    /** 날짜를 계산하는 시간대. */
    public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    private CommerceFeature() {
    }

    /**
     * 주문 확인 화면의 주소.
     *
     * @param orderNumber
     *            주문 번호
     */
    public static String confirmationPath(String orderNumber) {
        return PAGES + "/" + orderNumber + "/confirm";
    }
}
