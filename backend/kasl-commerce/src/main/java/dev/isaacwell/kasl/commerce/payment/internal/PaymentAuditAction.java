package dev.isaacwell.kasl.commerce.payment.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/** 결제와 환급의 감사 기록. */
public enum PaymentAuditAction implements AuditActionType {

    /** 이 주문의 결제로 인정하지 않는 결제를 발견해 자동으로 취소함. */
    AUTO_CANCEL("commerce.payment.auto-cancel"),

    /** 업체의 응답이 시도의 참조 번호나 결제 번호와 맞지 않음. */
    MISMATCH("commerce.payment.mismatch"),

    /** 일치하는 결제가 없는 통지를 받음. */
    UNMATCHED_NOTICE("commerce.payment.unmatched-notice"),

    /** 관리자가 결제의 상태를 다시 확인함. */
    CHECK("commerce.payment.check"),

    /** 관리자가 결제를 취소함. */
    CANCEL("commerce.payment.cancel"),

    /** 환급을 요청함. */
    REFUND_REQUEST("commerce.refund.request"),

    /** 업체를 거치지 않은 환급을 기록함. */
    REFUND_MANUAL("commerce.refund.manual"),

    /** 복원한 뒤 적용하지 못한 직접 환급을 관리자가 확인함. */
    UNAPPLIED_CONFIRM("commerce.refund.unapplied-confirm"),

    /** 지연배상금을 따로 지급한 사실을 기록함. */
    DELAY_INTEREST_PAID("commerce.refund.delay-interest-paid"),

    /** 실패한 환급을 다시 요청함. */
    REFUND_RETRY("commerce.refund.retry"),

    /** 실패한 환급을 환급하지 않기로 하고 끝냄. */
    REFUND_DISMISS("commerce.refund.dismiss"),

    /** 법에 따라 돌려주어야 하는 환급이 실패해 금액을 정정함. */
    REFUND_CORRECT("commerce.refund.correct"),

    /** 업체의 관리 화면에서 한 환급이 실패한 환급과 같은 것임을 관리자가 확인함. */
    REFUND_CONFIRM_PROVIDER("commerce.refund.confirm-provider"),

    /** 환급이 끝남. */
    REFUND_COMPLETE("commerce.refund.complete"),

    /** 환급이 실패함. */
    REFUND_FAILED("commerce.refund.failed"),

    /** 업체의 관리 화면에서 환급한 것을 발견함. */
    REFUND_FOUND("commerce.refund.found"),

    /** 업체의 환급액이 기록과 달라 남은 결제 금액보다 많이 환급되었음을 발견함. */
    REFUND_EXCESS("commerce.refund.excess"),

    /** 끝난 환급을 주문에 반영하는 처리가 실패함. */
    REFUND_FOLLOWUP_FAILED("commerce.refund.followup-failed"),

    /** 처리하지 못한 결제와 환급을 운영자에게 메일로 알림. */
    ALERT("commerce.payment.alert");

    private final String code;

    PaymentAuditAction(String code) {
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
