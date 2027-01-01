package dev.isaacwell.kasl.commerce.internal.withdrawal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/** 감사 기록에 남기는 청약철회의 작업. 대상은 주문이다. */
public enum WithdrawalAuditAction implements AuditActionType {

    /** 접수했다. */
    REQUEST("commerce.withdrawal.request"),

    /** 구매자가 신청을 취소했다. */
    CANCEL("commerce.withdrawal.cancel"),

    /** 수락했다. */
    ACCEPT("commerce.withdrawal.accept"),

    /** 거절했다. */
    REJECT("commerce.withdrawal.reject"),

    /** 상품을 돌려받은 날을 기록했다. */
    RETURNED("commerce.withdrawal.returned"),

    /** 접수나 신청 취소를 사이트의 처리에 전달하지 못했다. */
    DELIVERY_FAILED("commerce.withdrawal.delivery-failed"),

    /** 관리자가 사이트의 처리에 다시 전달했다. */
    REDELIVER("commerce.withdrawal.redeliver");

    private final String code;

    WithdrawalAuditAction(String code) {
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
