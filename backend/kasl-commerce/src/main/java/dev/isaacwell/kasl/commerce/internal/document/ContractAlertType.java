package dev.isaacwell.kasl.commerce.internal.document;

import dev.isaacwell.kasl.commerce.internal.CommerceFeature;
import dev.isaacwell.kasl.review.ReviewAlertType;

/** 계약 문서의 점검 알림. */
public enum ContractAlertType implements ReviewAlertType {

    /** 구매자가 계약 문서를 받지 못했다. */
    UNDELIVERED("commerce-contract-undelivered");

    private final String code;

    ContractAlertType(String code) {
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
