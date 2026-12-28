package dev.isaacwell.kasl.status.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 서버 작업 결과의 감사 로그 작업 종류.
 */
public enum StatusAuditAction implements AuditActionType {

    /** 서버 작업(백업, 감사 반출, 서버 접속기록 내보내기, {@code clamd} 복구)의 문제나 복구를 운영 알림 메일로 알림. */
    HOST_JOB_ALERT("status.host-job.alert");

    private final String code;

    StatusAuditAction(String code) {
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
        return AuditCategory.SECURITY;
    }
}
