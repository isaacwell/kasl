package dev.isaacwell.kasl.inbound.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 외부 서버의 요청을 받는 기능의 감사 로그 작업 종류. 요청마다의 결과는 사람의 행위가 아니고 양이 많아 앱 로그에만 남긴다.
 */
public enum InboundAuditAction implements AuditActionType {

    /** 외부 서버의 요청이 계속 실패한다고 운영 알림 메일로 알렸다. 호출자의 이름과 횟수만 남긴다. */
    FAILURE_ALERT("inbound.failure-alert");

    private final String code;

    InboundAuditAction(String code) {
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
        return AuditCategory.SYSTEM;
    }
}
