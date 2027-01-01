package org.example.demo.shop;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/** 상점의 감사 기록 종류. 주문을 만들거나 대체한 기록은 주문·결제 모듈이 남긴다. */
public enum ShopAction implements AuditActionType {

    TRIAL_UPDATE("shop.trial-update");

    private final String code;

    ShopAction(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return "site.audit.action." + code;
    }

    @Override
    public AuditCategory category() {
        return AuditCategory.SETTING;
    }
}
