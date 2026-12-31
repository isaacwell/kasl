package dev.isaacwell.kasl.retention.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/** 기한 삭제 선언({@code RetentionSchedule})의 감사 기록. */
public enum RetentionScheduleAuditAction implements AuditActionType {

    /** 기한이 지난 행을 매시 작업이 삭제했다. 선언의 이름, 테이블, 건수만 남긴다. */
    PURGE("retention.purge");

    private final String code;

    RetentionScheduleAuditAction(String code) {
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
        return AuditCategory.PERSONAL_DATA;
    }
}
