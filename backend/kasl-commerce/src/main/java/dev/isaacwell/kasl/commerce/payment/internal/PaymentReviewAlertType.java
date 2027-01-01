package dev.isaacwell.kasl.commerce.payment.internal;

import dev.isaacwell.kasl.commerce.internal.CommerceFeature;
import dev.isaacwell.kasl.review.ReviewAlertType;

/** 결제와 환급의 점검 알림. */
public enum PaymentReviewAlertType implements ReviewAlertType {

    /** 실패했거나 결과를 확인하지 못한 결제와 환급. */
    PAYMENT("commerce-payment");

    private final String code;

    PaymentReviewAlertType(String code) {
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
        return CommerceFeature.REFUNDS_MENU;
    }

    @Override
    public String menu() {
        return CommerceFeature.REFUNDS_MENU;
    }
}
