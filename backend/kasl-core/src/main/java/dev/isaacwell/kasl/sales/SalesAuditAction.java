package dev.isaacwell.kasl.sales;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 거래 기록 보관의 감사 로그 작업 종류. 기록의 이름과 건수만 남기고 거래와 구매자의 내용은 남기지 않는다. 최고관리자가 찾고 연 것은 개인정보 열람 기록에 남는다.
 */
enum SalesAuditAction implements AuditActionType {

    /** 탈퇴한 구매자의 거래 기록을 분리해 보관했다. */
    SEPARATE("sales.trade-record.separate"),

    /** 보존 기간이 지난 거래 기록을 매일 작업이 지웠다. 파기 기록에 든다. */
    PURGE("sales.trade-record.purge");

    private final String code;

    SalesAuditAction(String code) {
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
