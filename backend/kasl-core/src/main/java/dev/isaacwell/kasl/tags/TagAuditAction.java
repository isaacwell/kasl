package dev.isaacwell.kasl.tags;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;
import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 태그의 감사 기록 종류. 글의 태그가 실제로 바뀐 저장에서만 코어({@link Tags#set})가 남긴다.
 */
@ModuleApi
public enum TagAuditAction implements AuditActionType {

    /** 글의 태그를 바꿨다(더하거나 빼거나 순서를 바꿈). */
    CHANGE("content.tags");

    private final String code;

    TagAuditAction(String code) {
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
