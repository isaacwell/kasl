package dev.isaacwell.kasl.sales;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import java.time.Period;

/**
 * 보존해야 하는 거래 기록의 종류와 보존 기간(전자상거래법 제6조 ③, 시행령 제6조 ①). 기간은 법이 정한 값이라 설정으로 바꿀 수 없다: 줄이면 보존 의무를 어기고, 늘리면 근거 없이 보관한다.
 */
public enum TradeRecordKind {

    /** 표시·광고에 관한 기록(같은 항 1호, 6개월). */
    ADVERTISEMENT("advertisement", ComplianceDefaults.TRADE_ADVERTISEMENT_RECORD_RETENTION),

    /** 계약 또는 청약철회 등에 관한 기록(2호, 5년). */
    CONTRACT("contract", ComplianceDefaults.TRADE_CONTRACT_RECORD_RETENTION),

    /** 대금결제 및 재화등의 공급에 관한 기록(3호, 5년). */
    PAYMENT_AND_SUPPLY("payment-and-supply", ComplianceDefaults.TRADE_PAYMENT_RECORD_RETENTION),

    /** 소비자의 불만 또는 분쟁처리에 관한 기록(4호, 3년). */
    COMPLAINT("complaint", ComplianceDefaults.TRADE_COMPLAINT_RECORD_RETENTION);

    private final String code;

    private final Period retention;

    TradeRecordKind(String code, Period retention) {
        this.code = code;
        this.retention = retention;
    }

    /** 설정·사실·문구의 이름에 쓰는 이름(소문자). */
    public String code() {
        return code;
    }

    /** 거래가 끝난 때부터 보존하는 기간. */
    public Period retention() {
        return retention;
    }

    /** 이름의 메시지 키. */
    public String labelKey() {
        return "kasl.sales.record.kind." + code;
    }

    /** 보존의 근거 조문의 메시지 키. */
    public String basisKey() {
        return labelKey() + ".basis";
    }
}
