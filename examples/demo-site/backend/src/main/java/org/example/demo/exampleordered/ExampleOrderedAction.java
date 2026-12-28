package org.example.demo.exampleordered;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 견본 정렬 항목의 감사 기록 종류. 휴지통 이동·복구·영구 삭제는 코어가 자기 종류({@code content.*})로 남긴다.
 */
public enum ExampleOrderedAction implements AuditActionType {

    CREATE("example-ordered.create"),

    UPDATE("example-ordered.update"),

    REORDER("example-ordered.reorder");

    private final String code;

    ExampleOrderedAction(String code) {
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
