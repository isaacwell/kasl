package dev.isaacwell.kasl.commerce.internal.restore;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/** 복원의 감지와 보류의 감사 기록. */
enum RestoreAuditAction implements AuditActionType {

    /** 복원한 것을 감지해 자동 결제를 보류함. */
    HOLD("commerce.restore.hold"),

    /** 자동 결제의 보류를 해제함. */
    RELEASE("commerce.restore.release");

    /** 대상의 종류. */
    static final String RESTORE = "commerce-restore";

    private final String code;

    RestoreAuditAction(String code) {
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
