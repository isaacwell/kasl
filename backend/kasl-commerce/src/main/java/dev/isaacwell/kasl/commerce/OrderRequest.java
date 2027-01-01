package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.legal.SalesKind;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * 만들 주문의 내용. 견적처럼 확정하기 전에 여러 번 수정하는 내용은 사이트의 테이블에 두고, 확정한 것만 넘긴다.
 */
public final class OrderRequest {

    private static final int MAX_LINES = 200;

    private static final int MAX_SITE_REFERENCE = 200;

    private final Buyer buyer;

    private final List<OrderLine> lines;

    private final List<OrderCharge> charges;

    private final @Nullable Recipient recipient;

    private final @Nullable OrderSubject subject;

    private final @Nullable String siteReference;

    private final @Nullable Instant payableUntil;

    private final @Nullable RecurringTerms recurring;

    private final @Nullable Locale locale;

    private final @Nullable ReturnCost returnCost;

    private final long totalWon;

    private OrderRequest(Builder builder, @Nullable ReturnCost returnCost, long totalWon) {
        this.buyer = builder.buyer;
        this.lines = List.copyOf(builder.lines);
        this.charges = List.copyOf(builder.charges);
        this.recipient = builder.recipient;
        this.subject = builder.subject;
        this.siteReference = builder.siteReference;
        this.payableUntil = builder.payableUntil;
        this.recurring = builder.recurring;
        this.locale = builder.locale;
        this.returnCost = returnCost;
        this.totalWon = totalWon;
    }

    /** 구매자를 지정해 만들기 시작한다. */
    public static Builder builder(Buyer buyer) {
        return new Builder(buyer);
    }

    /** 구매자. */
    public Buyer buyer() {
        return buyer;
    }

    /** 상품. */
    public List<OrderLine> lines() {
        return lines;
    }

    /** 배송비, 그 밖의 비용, 할인. */
    public List<OrderCharge> charges() {
        return charges;
    }

    /** 받는 사람. 배송하는 물건이 없으면 {@code null}일 수 있다. */
    public @Nullable Recipient recipient() {
        return recipient;
    }

    /** 주문의 대상. 지정하지 않았으면 {@code null}. */
    public @Nullable OrderSubject subject() {
        return subject;
    }

    /** 사이트의 기록과 연결하는 값. 지정하지 않았으면 {@code null}. */
    public @Nullable String siteReference() {
        return siteReference;
    }

    /** 구매자의 확인·결제를 기다리는 기한. 지정하지 않았으면 {@code null}. */
    public @Nullable Instant payableUntil() {
        return payableUntil;
    }

    /** 정기 결제의 조건. 정기 결제가 아니면 {@code null}. */
    public @Nullable RecurringTerms recurring() {
        return recurring;
    }

    /** 구매자에게 표시할 언어. 지정하지 않았으면 {@code null}이고 사이트의 기본 언어를 적용한다. */
    public @Nullable Locale locale() {
        return locale;
    }

    /** 청약철회로 물건을 반환할 때의 비용. 배송하는 물건이 없는 주문이면 {@code null}. */
    public @Nullable ReturnCost returnCost() {
        return returnCost;
    }

    /** 총금액(원). */
    public long totalWon() {
        return totalWon;
    }

    /**
     * {@link OrderRequest}를 만든다.
     */
    public static final class Builder {

        private final Buyer buyer;

        private final List<OrderLine> lines = new ArrayList<>();

        private final List<OrderCharge> charges = new ArrayList<>();

        private @Nullable Recipient recipient;

        private @Nullable OrderSubject subject;

        private @Nullable String siteReference;

        private @Nullable Instant payableUntil;

        private @Nullable RecurringTerms recurring;

        private @Nullable Locale locale;

        private @Nullable ReturnCost returnCost;

        private Builder(Buyer buyer) {
            this.buyer = buyer;
        }

        /** 상품을 추가한다. 하나 이상 있어야 한다. */
        public Builder line(OrderLine line) {
            lines.add(line);
            return this;
        }

        /** 배송비, 그 밖의 비용, 할인을 추가한다. */
        public Builder charge(OrderCharge charge) {
            charges.add(charge);
            return this;
        }

        /** 받는 사람. 배송하는 물건이 있으면 필수다. */
        public Builder recipient(Recipient recipient) {
            this.recipient = recipient;
            return this;
        }

        /** 주문의 대상. 지정하면 그 대상의 유효한 주문은 하나만 있을 수 있다. */
        public Builder subject(OrderSubject subject) {
            this.subject = subject;
            return this;
        }

        /** 사이트의 기록과 연결하는 값. 개인정보를 넣지 않는다. */
        public Builder siteReference(String reference) {
            this.siteReference = InputTexts.optional("사이트의 참조값", reference, MAX_SITE_REFERENCE);
            return this;
        }

        /**
         * 구매자의 확인·결제를 기다리는 기한. 지나면 주문이 무효가 된다. 지정하지 않으면 기한으로 무효로 하지 않으므로, 끝내려면 {@link Orders#voidPending}을 호출하고 결제를
         * 제한하려면 {@link OrderGuard}에서 거부한다. 기한만 변경할 수는 없다: 변경하려면 {@link Orders#replace}로 새 주문을 만든다.
         */
        public Builder payableUntil(Instant deadline) {
            this.payableUntil = deadline;
            return this;
        }

        /** 정기 결제의 첫 주문으로 만든다. */
        public Builder recurring(RecurringTerms terms) {
            this.recurring = terms;
            return this;
        }

        /** 주문 확인 화면, 계약 내용을 적은 문서, 안내 메일의 언어. 지정하지 않으면 사이트의 기본 언어다. */
        public Builder locale(Locale locale) {
            this.locale = locale;
            return this;
        }

        /**
         * 구매자가 청약철회로 물건을 반환할 때의 비용. 청약철회할 수 있는 물건이 있는 주문에는 필수다: 계약 전에 구매자에게 내용과 금액을 표시해야 한다(전자상거래법 제13조 제2항, 시행령 제20조
         * 제1호). 배송하는 물건이 없는 주문에는 필요하지 않고, 지정해도 사용하지 않는다.
         */
        public Builder returnCost(ReturnCost cost) {
            this.returnCost = cost;
            return this;
        }

        /**
         * 필수 항목과 총금액을 검사하고 만든다.
         *
         * @throws IllegalArgumentException
         *             상품이 없거나, 총금액이 0원보다 작거나, 물건이 있는데 받는 사람이 없거나, 청약철회할 수 있는 물건이 있는데 반환 비용이 없거나, 정기 결제의 조건이 맞지 않을 때
         */
        public OrderRequest build() {
            if (lines.isEmpty() || lines.size() > MAX_LINES) {
                throw new IllegalArgumentException("주문의 상품은 1개부터 " + MAX_LINES + "개까지 지정해야 합니다");
            }
            long total = 0;
            for (OrderLine line : lines) {
                total = Math.addExact(total, line.amountWon());
            }
            for (OrderCharge charge : charges) {
                total = charge.kind() == OrderChargeKind.DISCOUNT
                        ? Math.subtractExact(total, charge.amountWon())
                        : Math.addExact(total, charge.amountWon());
            }
            if (total < 0) {
                throw new IllegalArgumentException("할인이 상품과 비용의 합계보다 큽니다: 총금액은 0원 이상이어야 합니다");
            }
            boolean goods = lines.stream()
                    .anyMatch(line -> line.kind() == SalesKind.GOODS);
            if (goods && recipient == null) {
                throw new IllegalArgumentException("배송하는 물건이 있는 주문에는 받는 사람을 지정해야 합니다");
            }
            // 주문 제작 상품만 있으면 단순 변심의 청약철회가 없어 구매자가 부담하는 반환 비용도 없다
            if (returnCost == null && lines.stream()
                    .anyMatch(line -> line.kind() == SalesKind.GOODS && line.withdrawal()
                            .rule() != WithdrawalTerms.Rule.MADE_TO_ORDER)) {
                throw new IllegalArgumentException(
                        "배송하는 물건이 있는 주문에는 구매자가 청약철회로 물건을 반환할 때의 비용을 지정해야 합니다. 구매자가 추가로 부담하는 비용은 내용과 금액을 계약 전에 표시해야 합니다(전자상거래법 시행령 제20조 제1호). returnCost에 ReturnCost.buyerPays(금액), ReturnCost.buyerPaysBy(산정 방법), ReturnCost.sellerPays() 가운데 하나를 지정하세요");
            }
            requireRecurring(goods, total);
            return new OrderRequest(this, goods ? returnCost : null, total);
        }

        private void requireRecurring(boolean goods, long total) {
            if (recurring == null) {
                return;
            }
            if (goods) {
                throw new IllegalArgumentException("물건을 정기로 배송하는 주문은 지원하지 않습니다. 정기 결제는 기간으로 제공하는 용역과 디지털 콘텐츠만 지원합니다");
            }
            if (recurring.introCycles() == 0 && total != recurring.regularPriceWon()) {
                throw new IllegalArgumentException(
                        "정기 결제의 첫 주문 금액이 정상 금액과 다릅니다. 처음에 다른 금액을 적용하려면 introCycles로 회차 수를 지정하세요");
            }
            if (recurring.introCycles() > 0 && total > recurring.regularPriceWon()) {
                throw new IllegalArgumentException("정기 결제의 처음 금액은 정상 금액보다 클 수 없습니다");
            }
        }
    }
}
