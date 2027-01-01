package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 주문·결제의 감사 기록.
 */
public enum CommerceAuditAction implements AuditActionType {

    /** 주문을 만듦. */
    ORDER_PLACE("commerce.order.place"),

    /** 주문을 새 주문으로 대체함. */
    ORDER_REPLACE("commerce.order.replace"),

    /** 확인 전의 주문을 무효로 함. */
    ORDER_VOID("commerce.order.void"),

    /** 공급의 시작이나 끝을 기록함. */
    ORDER_SUPPLY("commerce.order.supply"),

    /** 확인한 결제를 주문에 반영하는 처리가 실패함. */
    FOLLOWUP_FAILED("commerce.order.followup-failed"),

    /** 관리자가 주문의 처리를 다시 시도함. */
    FOLLOWUP_RETRY("commerce.order.followup-retry"),

    /** 결제 전 사이트의 확인이 끝나지 못함. */
    GUARD_FAILED("commerce.order.guard-failed");

    /** 대상의 종류: 주문. */
    public static final String ORDER = "commerce-order";

    private final String code;

    CommerceAuditAction(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return "kasl.audit.action." + code;
    }

    @Override
    public AuditCategory category() {
        return AuditCategory.CONTENT;
    }
}
