package dev.isaacwell.kasl.ai.testapp;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 테스트용 도구가 서비스를 대신해 남기는 감사 기록 종류(챗봇 경유 기록의 경로와 행위자를 확인한다).
 */
public enum TestAuditAction implements AuditActionType {

    /** 테스트용 변경. */
    CHANGE("test.change");

    private final String code;

    TestAuditAction(String code) {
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
