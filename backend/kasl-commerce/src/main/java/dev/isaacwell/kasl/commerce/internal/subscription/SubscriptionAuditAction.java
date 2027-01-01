package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/** 정기 결제의 감사 기록. */
enum SubscriptionAuditAction implements AuditActionType {

    /** 해지를 예약함. */
    CANCEL_SCHEDULE("commerce.subscription.cancel-schedule"),

    /** 해지 예약을 취소함. */
    CANCEL_UNDO("commerce.subscription.cancel-undo"),

    /** 정기 결제를 종료함. */
    END("commerce.subscription.end"),

    /** 금액 변경을 예고함. */
    PRICE_ANNOUNCE("commerce.subscription.price-announce"),

    /** 구매자가 금액 변경에 응답함. */
    PRICE_ANSWER("commerce.subscription.price-answer"),

    /** 업체에 발급되었을 수 있는 결제 수단의 식별값을 폐기하지 못함. */
    CREDENTIAL_UNKNOWN("commerce.subscription.credential-unknown"),

    /** 업체의 응답이 요청한 등록과 달라 결제 수단을 저장하지 않음. */
    CREDENTIAL_MISMATCH("commerce.subscription.credential-mismatch"),

    /** 결제 수단의 식별값을 폐기하지 못함. */
    REVOKE_FAILED("commerce.subscription.revoke-failed"),

    /** 복원한 뒤 업체에서 발견한 회차의 결제를 반영함. */
    RESTORE_ADOPT("commerce.subscription.restore-adopt"),

    /** 복원한 뒤 업체에서 발견한 결제를 관리자가 확인해야 함. */
    RESTORE_REVIEW("commerce.subscription.restore-review"),

    /** 관리자가 발견한 결제의 확인을 끝냄. */
    RESTORE_CLEAR("commerce.subscription.restore-clear"),

    /** 다시 적용으로 종료한 정기 결제의 환급을 확인함. */
    REFUND_CHECK("commerce.subscription.refund-check"),

    /** 개발 환경에서 정기 결제의 날짜를 앞당김. */
    DATE_ADVANCE("commerce.subscription.date-advance");

    /** 대상의 종류: 정기 결제. */
    static final String SUBSCRIPTION = "commerce-subscription";

    /** 대상의 종류: 금액 변경의 예고. */
    static final String PRICE_CHANGE = "commerce-price-change";

    private final String code;

    SubscriptionAuditAction(String code) {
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
