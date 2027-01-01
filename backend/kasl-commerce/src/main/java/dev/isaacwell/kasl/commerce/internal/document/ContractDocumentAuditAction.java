package dev.isaacwell.kasl.commerce.internal.document;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/** 감사 기록에 남기는 계약 문서의 작업. 대상은 주문이다. */
public enum ContractDocumentAuditAction implements AuditActionType {

    /** 구매자에게 다시 보냈다. */
    RESEND("commerce.contract.resend"),

    /** 판매자의 주소가 없는 문서를 보냈던 구매자에게 판매자의 정보를 추가한 새 문서를 작성해 보냈다. */
    REWRITE("commerce.contract.rewrite");

    private final String code;

    ContractDocumentAuditAction(String code) {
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
