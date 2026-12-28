package org.example.demo.examplepost;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 견본 게시물의 감사 기록 종류. 등록과 수정만 있다: 공개·공개 해제·휴지통은 코어가 자기 종류({@code content.*})로 남긴다.
 */
public enum ExamplePostAction implements AuditActionType {

    CREATE("example-post.create"),

    UPDATE("example-post.update");

    private final String code;

    ExamplePostAction(String code) {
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
