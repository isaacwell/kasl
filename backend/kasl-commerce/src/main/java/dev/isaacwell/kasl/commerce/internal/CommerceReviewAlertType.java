package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.review.ReviewAlertType;

/**
 * 주문의 점검 알림.
 */
public enum CommerceReviewAlertType implements ReviewAlertType {

    /** 결제되었지만 처리하지 못한 주문, 결제 전 사이트의 확인이 끝나지 못한 주문. */
    ORDER_FOLLOWUP("commerce-order-followup");

    private final String code;

    CommerceReviewAlertType(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return "kasl.commerce.review." + code;
    }

    @Override
    public String link() {
        return CommerceFeature.ORDERS_MENU;
    }

    @Override
    public String menu() {
        return CommerceFeature.ORDERS_MENU;
    }
}
