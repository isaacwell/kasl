package dev.isaacwell.kasl.commerce.internal.withdrawal;

import dev.isaacwell.kasl.commerce.internal.CommerceFeature;
import dev.isaacwell.kasl.review.ReviewAlertType;

/** 청약철회와 공급의 점검 알림. */
public enum WithdrawalAlertType implements ReviewAlertType {

    /** 처리가 끝나지 않은 청약철회와 환급 기한. */
    DUE("commerce-withdrawal-due", CommerceFeature.REFUNDS_MENU),

    /** 사이트의 처리에 전달하지 못한 청약철회. */
    DELIVERY("commerce-withdrawal-delivery", CommerceFeature.REFUNDS_MENU),

    /** 공급의 완료를 기록하지 않은 오래된 주문. 기록하지 않으면 거래가 끝나지 않아 보존 기간이 시작하지 않는다. */
    UNSUPPLIED("commerce-order-unsupplied", CommerceFeature.ORDERS_MENU);

    private final String code;

    private final String menu;

    WithdrawalAlertType(String code, String menu) {
        this.code = code;
        this.menu = menu;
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
        return menu;
    }

    @Override
    public String menu() {
        return menu;
    }
}
