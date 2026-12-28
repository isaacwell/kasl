package dev.isaacwell.kasl.testapp;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 테스트용 사이트 기능의 감사 작업. 사이트 기능처럼 문구를 {@code site.audit.action.<코드>}에 둔다(`messages/site/test-site.properties`).
 */
public enum TestSiteAuditAction implements AuditActionType {

    /** 글 공개. */
    PUBLISH("test-site.publish");

    private final String code;

    TestSiteAuditAction(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return "site.audit.action." + code;
    }

    @Override
    public AuditCategory category() {
        return AuditCategory.CONTENT;
    }
}
