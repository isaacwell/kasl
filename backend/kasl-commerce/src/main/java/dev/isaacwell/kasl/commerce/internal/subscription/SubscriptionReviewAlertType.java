package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.commerce.internal.CommerceFeature;
import dev.isaacwell.kasl.review.ReviewAlertType;

/** 정기 결제의 점검 알림. */
public enum SubscriptionReviewAlertType implements ReviewAlertType {

    /** 담당자가 확인해야 하는 정기 결제: 밀린 결제, 발송하지 못한 종료일 통지, 폐기하지 못한 결제 수단. */
    SUBSCRIPTION_FOLLOWUP("commerce-subscription-followup"),

    /** 금액 변경의 동의 요청을 발송하지 못한 정기 결제. 화면이 그 정기 결제만 있는 목록으로 연결하게 종류를 나누었다. */
    SUBSCRIPTION_CONSENT_REQUEST("commerce-subscription-consent-request"),

    /** 백업에서 복원한 뒤의 자동 결제 보류와 확인할 정기 결제. 처리할 수 있는 담당자에게만 알린다. */
    RESTORE_HOLD("commerce-restore-hold");

    private final String code;

    SubscriptionReviewAlertType(String code) {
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
        return CommerceFeature.SUBSCRIPTIONS_MENU;
    }

    @Override
    public String menu() {
        return CommerceFeature.SUBSCRIPTIONS_MENU;
    }

    @Override
    public PermissionAction menuAction() {
        return this == RESTORE_HOLD ? PermissionAction.UPDATE : PermissionAction.VIEW;
    }
}
