package org.example.demo.examplepage;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 견본 페이지의 감사 기록 종류.
 */
public enum ExamplePageAction implements AuditActionType {

    UPDATE("example-page.update");

    private final String code;

    ExamplePageAction(String code) {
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
