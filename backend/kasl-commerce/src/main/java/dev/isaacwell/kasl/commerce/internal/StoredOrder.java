package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.OrderChargeKind;
import dev.isaacwell.kasl.commerce.OrderChargeView;
import dev.isaacwell.kasl.commerce.OrderLineInfo;
import dev.isaacwell.kasl.commerce.OrderLineView;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.OrderSubject;
import dev.isaacwell.kasl.commerce.OrderView;
import dev.isaacwell.kasl.commerce.RecurringTerms;
import dev.isaacwell.kasl.commerce.ReturnCost;
import dev.isaacwell.kasl.commerce.VoidCause;
import dev.isaacwell.kasl.commerce.WithdrawalTerms;
import dev.isaacwell.kasl.legal.SalesKind;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * DB에서 읽은 주문. 사이트에는 {@link OrderView}로 넘기고, 모듈 안에서는 구매자의 정보와 처리 상태도 읽는다.
 *
 * @param paidWon
 *            결제된 시도의 금액. 결제 행에서 계산한다
 * @param refundedWon
 *            결제된 시도에서 환급이 끝난 금액. 결제 행에서 계산한다
 * @param person
 *            구매자와 받는 사람. 무효가 되었거나 거래 기록을 분리 보관했으면 값이 비어 있다
 * @param termsOrNull
 *            적용되는 이용약관. 시행 중인 이용약관이 없었으면 {@code null}
 * @param followup
 *            확인한 결제를 주문에 반영하는 처리의 실패와, 결제 전 사이트의 확인이 끝나지 못한 기록
 */
public record StoredOrder(long id, String orderNumber, OrderStatus status, long totalWon, long paidWon,
        long refundedWon, List<Line> lines, List<Charge> charges, Person person, Locale locale,
        @Nullable OrderSubject subjectOrNull, @Nullable Long replacesOrNull, @Nullable Long replacedByOrNull,
        @Nullable VoidCause voidCauseOrNull, @Nullable String voidReasonOrNull, @Nullable String voidedBy,
        @Nullable Instant voidedAt, @Nullable String siteReferenceOrNull, @Nullable Instant payableUntilOrNull,
        @Nullable RecurringTerms recurringOrNull, @Nullable Long subscriptionIdOrNull, @Nullable Integer cycleNoOrNull,
        Instant placedAt, String placedBy, @Nullable Instant confirmedAtOrNull, @Nullable Instant completedAtOrNull,
        @Nullable Long memberIdOrNull, boolean withdrawn, @Nullable ReturnCost returnCostOrNull,
        @Nullable OrderTerms termsOrNull, Followup followup) implements OrderView {

    /**
     * 구매자와 받는 사람.
     */
    public record Person(@Nullable String buyerName, @Nullable String buyerEmail, @Nullable String buyerPhone,
            @Nullable String recipientName, @Nullable String recipientPhone, @Nullable String recipientAddress) {

        /** 로그에 개인정보가 남지 않게 한다. */
        @Override
        public String toString() {
            return "Person[]";
        }
    }

    /**
     * 처리의 실패.
     *
     * @param failures
     *            이어서 실패한 횟수
     * @param failedAt
     *            마지막으로 실패한 시각
     * @param error
     *            이유(개인정보 없음)
     * @param guardFailedAt
     *            결제 전 사이트의 확인이 끝나지 못한 시각
     * @param guardError
     *            그 이유(개인정보 없음)
     */
    public record Followup(int failures, @Nullable Instant failedAt, @Nullable String error,
            @Nullable Instant guardFailedAt, @Nullable String guardError) {
    }

    /**
     * 주문의 상품.
     *
     * @param lineId
     *            행의 번호
     */
    public record Line(long lineId, int seq, SalesKind kind, String name, @Nullable String optionOrNull,
            long unitPriceWon, int quantity, @Nullable String siteItemReferenceOrNull,
            @Nullable String supplyTermsOrNull, List<OrderLineInfo> info, WithdrawalTerms withdrawalTerms,
            int withdrawalDays, @Nullable Instant supplyStartedAtOrNull,
            @Nullable Instant suppliedAtOrNull, int withdrawnQuantity) implements OrderLineView {

        /** 청약철회를 수락하지 않은 수량. */
        public int remainingQuantity() {
            return quantity - withdrawnQuantity;
        }

        @Override
        public Optional<String> option() {
            return Optional.ofNullable(optionOrNull);
        }

        @Override
        public long amountWon() {
            return Math.multiplyExact(unitPriceWon, quantity);
        }

        @Override
        public Optional<String> siteItemReference() {
            return Optional.ofNullable(siteItemReferenceOrNull);
        }

        @Override
        public Optional<String> supplyTerms() {
            return Optional.ofNullable(supplyTermsOrNull);
        }

        @Override
        public Optional<Instant> supplyStartedAt() {
            return Optional.ofNullable(supplyStartedAtOrNull);
        }

        @Override
        public Optional<Instant> suppliedAt() {
            return Optional.ofNullable(suppliedAtOrNull);
        }
    }

    /**
     * 비용이나 할인.
     */
    public record Charge(OrderChargeKind kind, String labelKey, long amountWon) implements OrderChargeView {
    }

    /** 모든 상품의 모든 수량에 청약철회를 수락했는지. */
    public boolean fullyWithdrawn() {
        return lines.stream()
                .allMatch(line -> line.remainingQuantity() == 0);
    }

    /**
     * 청약철회하지 않은 상품의 공급이 모두 끝난 때. 끝나지 않은 상품이 있거나 모두 철회했으면 비어 있다. 거래 기록의 보존 기간을 여기서부터 계산하므로 철회한 상품을 포함해 가장 늦게 공급한 때를
     * 돌려준다.
     */
    public Optional<Instant> supplyFinishedAt() {
        if (fullyWithdrawn() || lines.stream()
                .anyMatch(line -> line.remainingQuantity() > 0 && line.suppliedAtOrNull() == null)) {
            return Optional.empty();
        }
        return lines.stream()
                .flatMap(line -> line.suppliedAt()
                        .stream())
                .max(Instant::compareTo);
    }

    @Override
    public Optional<ReturnCost> returnCost() {
        return Optional.ofNullable(returnCostOrNull);
    }

    @Override
    public Optional<Instant> payableUntil() {
        return Optional.ofNullable(payableUntilOrNull);
    }

    @Override
    public Optional<Instant> confirmedAt() {
        return Optional.ofNullable(confirmedAtOrNull);
    }

    @Override
    public Optional<Instant> completedAt() {
        return Optional.ofNullable(completedAtOrNull);
    }

    @Override
    public Optional<OrderSubject> subject() {
        return Optional.ofNullable(subjectOrNull);
    }

    @Override
    public Optional<Long> replaces() {
        return Optional.ofNullable(replacesOrNull);
    }

    @Override
    public Optional<Long> replacedBy() {
        return Optional.ofNullable(replacedByOrNull);
    }

    @Override
    public Optional<VoidCause> voidCause() {
        return Optional.ofNullable(voidCauseOrNull);
    }

    @Override
    public Optional<String> voidReason() {
        return Optional.ofNullable(voidReasonOrNull);
    }

    @Override
    public Optional<String> siteReference() {
        return Optional.ofNullable(siteReferenceOrNull);
    }

    @Override
    public Optional<Long> memberId() {
        return Optional.ofNullable(memberIdOrNull);
    }

    @Override
    public Optional<RecurringTerms> recurring() {
        return Optional.ofNullable(recurringOrNull);
    }

    @Override
    public Optional<Long> subscriptionId() {
        return Optional.ofNullable(subscriptionIdOrNull);
    }

    @Override
    public Optional<Integer> cycleNo() {
        return Optional.ofNullable(cycleNoOrNull);
    }

    @Override
    public String confirmationPath() {
        return CommerceFeature.confirmationPath(orderNumber);
    }

    /** 로그에 개인정보가 남지 않게 한다. */
    @Override
    public String toString() {
        return "Order[" + orderNumber + ", " + status + "]";
    }
}
