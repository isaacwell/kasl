package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.legal.SalesKind;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 주문하는 상품 한 줄. 만든 뒤에는 이름, 금액, 조건을 변경할 수 없다.
 */
public final class OrderLine {

    private static final int MAX_NAME = 200;

    private static final int MAX_TEXT = 2_000;

    private static final int MAX_INFO = 50;

    private final SalesKind kind;

    private final String name;

    private final long unitPriceWon;

    private final int quantity;

    private final @Nullable String option;

    private final @Nullable String siteItemReference;

    private final @Nullable String supplyTerms;

    private final List<OrderLineInfo> info;

    private final WithdrawalTerms withdrawal;

    private final int withdrawalDays;

    private OrderLine(Builder builder) {
        this.kind = builder.kind;
        this.name = builder.name;
        this.unitPriceWon = builder.unitPriceWon;
        this.quantity = builder.quantity;
        this.option = builder.option;
        this.siteItemReference = builder.siteItemReference;
        this.supplyTerms = builder.supplyTerms;
        this.info = List.copyOf(builder.info);
        this.withdrawal = builder.withdrawal;
        this.withdrawalDays = builder.withdrawalDays;
    }

    /**
     * 상품을 만들기 시작한다.
     *
     * @param kind
     *            상품의 종류. {@code kasl.legal.sales.kinds}에 선언한 것이어야 한다
     * @param name
     *            상품의 이름
     * @param unitPriceWon
     *            한 개의 금액(원, 부가가치세 포함). 0원이면 무료다
     * @param quantity
     *            수량. 1 이상
     */
    public static Builder builder(SalesKind kind, String name, long unitPriceWon, int quantity) {
        return new Builder(kind, name, unitPriceWon, quantity);
    }

    /** 상품의 종류. */
    public SalesKind kind() {
        return kind;
    }

    /** 상품의 이름. */
    public String name() {
        return name;
    }

    /** 한 개의 금액(원). */
    public long unitPriceWon() {
        return unitPriceWon;
    }

    /** 수량. */
    public int quantity() {
        return quantity;
    }

    /** 이 줄의 금액(원). */
    public long amountWon() {
        return Math.multiplyExact(unitPriceWon, quantity);
    }

    /** 선택한 옵션. 없으면 {@code null}. */
    public @Nullable String option() {
        return option;
    }

    /** 사이트의 상품을 가리키는 값. 없으면 {@code null}. */
    public @Nullable String siteItemReference() {
        return siteItemReference;
    }

    /** 공급 방법과 시기. 없으면 {@code null}. */
    public @Nullable String supplyTerms() {
        return supplyTerms;
    }

    /** 상품 정보. */
    public List<OrderLineInfo> info() {
        return info;
    }

    /** 청약철회 조건. */
    public WithdrawalTerms withdrawal() {
        return withdrawal;
    }

    /** 청약철회를 할 수 있는 일수. */
    public int withdrawalDays() {
        return withdrawalDays;
    }

    /**
     * {@link OrderLine}을 만든다.
     */
    public static final class Builder {

        private final SalesKind kind;

        private final String name;

        private final long unitPriceWon;

        private final int quantity;

        private @Nullable String option;

        private @Nullable String siteItemReference;

        private @Nullable String supplyTerms;

        private final List<OrderLineInfo> info = new ArrayList<>();

        private WithdrawalTerms withdrawal = WithdrawalTerms.unrestricted();

        private int withdrawalDays = ComplianceDefaults.PURCHASE_WITHDRAWAL_DAYS;

        private Builder(SalesKind kind, String name, long unitPriceWon, int quantity) {
            if (kind == SalesKind.NONE) {
                throw new IllegalArgumentException("상품의 종류는 GOODS, DIGITAL, SERVICE 가운데 하나여야 합니다");
            }
            if (unitPriceWon < 0 || quantity < 1) {
                throw new IllegalArgumentException("상품의 금액은 0원 이상, 수량은 1 이상이어야 합니다");
            }
            this.kind = kind;
            this.name = InputTexts.required("상품의 이름", name, MAX_NAME);
            this.unitPriceWon = unitPriceWon;
            this.quantity = quantity;
            Math.multiplyExact(unitPriceWon, quantity);
        }

        /** 선택한 옵션. */
        public Builder option(String option) {
            this.option = InputTexts.optional("상품의 옵션", option, MAX_NAME);
            return this;
        }

        /** 사이트의 상품을 가리키는 값. 정기 결제의 금액 변경을 상품 단위로 예고할 때도 사용한다. */
        public Builder siteItemReference(String reference) {
            this.siteItemReference = InputTexts.optional("사이트의 상품 참조값", reference, MAX_NAME);
            return this;
        }

        /** 공급 방법과 시기. 용역이면 제공 기간을 포함한다. 주문 확인 화면과 계약 내용을 적은 문서에 표시한다. */
        public Builder supplyTerms(String text) {
            this.supplyTerms = InputTexts.optional("공급 방법과 시기", text, MAX_TEXT);
            return this;
        }

        /**
         * 상품 정보나 판매 조건의 제한을 추가한다. 계약 내용을 적은 문서에 기재한다(전자상거래법 제13조 제2항).
         *
         * @param labelKey
         *            항목 이름의 문구 키
         * @param value
         *            값
         */
        public Builder info(String labelKey, String value) {
            if (info.size() >= MAX_INFO) {
                throw new IllegalArgumentException("상품 정보는 " + MAX_INFO + "개까지 추가할 수 있습니다");
            }
            info.add(new OrderLineInfo(InputTexts.messageKey("상품 정보의 이름", labelKey), InputTexts.required(
                    "상품 정보의 값", value, MAX_TEXT)));
            return this;
        }

        /** 청약철회 조건. 지정하지 않으면 제한하지 않는다. */
        public Builder withdrawal(WithdrawalTerms terms) {
            this.withdrawal = terms;
            return this;
        }

        /** 구매자와 약정한 청약철회 기간. 법정 기간인 7일보다 길 때만 지정한다(전자상거래법 제17조 제1항). 7보다 작으면 거부한다(제35조). */
        public Builder withdrawalDays(int days) {
            if (days < ComplianceDefaults.PURCHASE_WITHDRAWAL_DAYS || days > 3650) {
                throw new IllegalArgumentException("청약철회 기간은 " + ComplianceDefaults.PURCHASE_WITHDRAWAL_DAYS
                        + "일보다 짧게 정할 수 없습니다(전자상거래법 제35조)");
            }
            this.withdrawalDays = days;
            return this;
        }

        /** 값을 만든다. */
        public OrderLine build() {
            WithdrawalTerms.Rule rule = withdrawal.rule();
            if ((rule == WithdrawalTerms.Rule.SERVICE_ONCE_STARTED && kind != SalesKind.SERVICE)
                    || (rule == WithdrawalTerms.Rule.DIGITAL_ONCE_STARTED && kind != SalesKind.DIGITAL)) {
                throw new IllegalArgumentException("청약철회 조건이 상품의 종류와 맞지 않습니다: " + rule + ", " + kind);
            }
            return new OrderLine(this);
        }
    }
}
