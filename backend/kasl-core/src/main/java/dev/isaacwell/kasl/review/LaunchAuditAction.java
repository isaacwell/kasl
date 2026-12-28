package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 사이트 공개 준비가 감사 로그에 남기는 작업 종류. 대상은 단계의 이름뿐이고 개인정보가 없다.
 */
enum LaunchAuditAction implements AuditActionType {

    /** 공개 준비 단계 하나를 [나중에 하기]로 미뤘다. 사이트 전체의 상태라 다른 최고관리자에게도 보인다. 사유는 묻지 않는다. */
    STEP_DEFER("launch.step.defer"),

    /** 미룬 단계를 [다시 할 일로] 되돌렸다. */
    STEP_RESUME("launch.step.resume");

    private final String code;

    LaunchAuditAction(String code) {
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
        return AuditCategory.SETTING;
    }
}
