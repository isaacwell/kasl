package dev.isaacwell.kasl.commerce.internal.withdrawal;

import dev.isaacwell.kasl.commerce.RefundShortfallBasis;
import dev.isaacwell.kasl.commerce.WithdrawalGround;
import dev.isaacwell.kasl.commerce.internal.CommerceErrors;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.RefundCorrectionBasis;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionWithdrawal;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import java.time.Instant;
import java.util.Objects;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** 실패한 환급의 금액을 정정할 때 청약철회에 적용하는 검사와 변경. 수락을 취소하지 않는다: 철회한 상품과 수량은 그대로이고 환급액과 그 근거만 정정한다. */
public class WithdrawalCorrections {

    private final WithdrawalStore store;

    private final OrderStore orders;

    private final WithdrawalMails mails;

    private final Supplier<@Nullable SubscriptionLink> subscriptions;

    /**
     * @param store
     *            청약철회
     * @param orders
     *            주문
     * @param mails
     *            구매자에게 보내는 이메일
     * @param subscriptions
     *            정기 결제의 잠금. 정기 결제를 제공하지 않으면 {@code null}
     */
    public WithdrawalCorrections(WithdrawalStore store, OrderStore orders, WithdrawalMails mails,
            Supplier<@Nullable SubscriptionLink> subscriptions) {
        this.store = store;
        this.orders = orders;
        this.mails = mails;
        this.subscriptions = subscriptions;
    }

    /**
     * 정정할 청약철회.
     *
     * @param refundedWon
     *            이 청약철회로 이미 환급한 금액
     */
    public record Target(StoredWithdrawal withdrawal, RefundFloor floor, long refundedWon) {

        /** 수락하면서 정한 환급액. */
        public long acceptedWon() {
            return withdrawal.acceptedRefundWon()
                    .orElse(0L);
        }

        /** 구매자에게 알릴 주소. */
        public @Nullable String notifyTo() {
            return withdrawal.notifyTo();
        }

        /** 화면에 표시하는 값. */
        public CorrectionWithdrawal view() {
            StoredWithdrawal.Decision decision = withdrawal.decision();
            return new CorrectionWithdrawal(withdrawal.id(), acceptedWon(), floor.fullWon(), floor.leastWon(), ground(),
                    decision.shortfallBasis(), decision.shortfallReason());
        }

        private WithdrawalGround ground() {
            return Objects.requireNonNull(withdrawal.decision()
                    .acceptedGround());
        }

        /**
         * 정정한 총액에 이 근거를 사용할 수 있는지 확인한다.
         *
         * @return 청약철회에 새로 기록할 공제의 근거. 기록하지 않으면 {@code null}
         */
        public @Nullable RefundShortfallBasis require(RefundCorrectionBasis basis, long totalWon) {
            RefundShortfallBasis shortfall = switch (basis) {
                case ENTRY_MISTAKE -> null;
                case PARTIAL_USE -> RefundShortfallBasis.PARTIAL_USE;
                case RETURN_COST_AGREED -> RefundShortfallBasis.RETURN_COST_AGREED;
                case INITIAL_SHIPPING -> RefundShortfallBasis.INITIAL_SHIPPING;
                case OTHER -> RefundShortfallBasis.OTHER;
                case SUPPLIED, AGREED_WITH_BUYER, REFUNDED_BEFORE_RESTORE ->
                    throw CommerceErrors.conflict("refund-correct-basis");
            };
            if (shortfall == RefundShortfallBasis.OTHER && totalWon == 0) {
                throw CommerceErrors.conflict("refund-correct-zero-withdrawal");
            }
            if (ground() == WithdrawalGround.NOT_AS_AGREED && shortfall != null && WithdrawalRules.sellerBears(
                    shortfall)) {
                // 정정할 때는 금액과 관계없이 거부한다. 선택할 수 없는 근거를 구매자에게 안내하게 된다
                throw CommerceErrors.conflict(shortfall == RefundShortfallBasis.RETURN_COST_AGREED
                        ? "withdrawal-return-cost"
                        : "withdrawal-initial-shipping");
            }
            return floor.shortfall(totalWon, shortfall, ground()) ? shortfall : null;
        }
    }

    /** 정기 결제의 주문이면 정기 결제를 잠근다. 잠금의 순서를 수락과 같게 하도록 주문을 잠그기 전에 호출한다. */
    public void lockSubscription(StoredOrder found) {
        SubscriptionLink link = found.subscriptionIdOrNull() == null ? null : subscriptions.get();
        if (link != null) {
            link.lockForOrder(found.id());
        }
    }

    /**
     * 정정할 청약철회를 조회한다.
     *
     * @param withdrawalId
     *            수락한 청약철회
     * @param refundableWon
     *            결제에서 더 환급할 수 있는 금액
     */
    public Target find(long withdrawalId, long refundableWon) {
        StoredWithdrawal withdrawal = store.require(withdrawalId);
        long refunded = store.refundedSince(withdrawal);
        long items = withdrawal.items()
                .stream()
                .mapToLong(item -> item.line()
                        .unitPriceWon() * item.acceptedQuantity())
                .sum();
        StoredOrder order = withdrawal.order();
        return new Target(withdrawal, RefundFloor.of(order, refundableWon + refunded, items, order.fullyWithdrawn()),
                refunded);
    }

    /** 정정한 총액과 근거를 기록한다. 더 환급할 금액이 없으면 청약철회를 끝낸다. */
    public void correct(Target target, long totalWon, @Nullable RefundShortfallBasis basis, String reason,
            Instant now) {
        long id = target.withdrawal()
                .id();
        store.correct(id, totalWon, basis, reason);
        if (totalWon == target.refundedWon()) {
            store.close(id, now);
            store.settleOrder(target.withdrawal()
                    .order()
                    .id(), now);
        }
    }

    /** 환급한 금액이 환급하기로 한 금액 이상인 청약철회를 끝낸다. 주문을 잠그고 호출한다. */
    public void closeRefunded(long orderId, Instant now) {
        store.closeRefunded(orders.require(orderId), now);
    }

    /** 정정한 내용을 구매자에게 알린다. 보낼 주소가 없으면 거짓이다. */
    public boolean announce(long orderId, @Nullable Target target, Notice notice) {
        return mails.corrected(orders.require(orderId), target == null ? null : target.withdrawal(), notice);
    }

    /**
     * 구매자에게 알리는 내용.
     *
     * @param beforeWon
     *            정정하기 전에 환급하기로 한 금액
     * @param totalWon
     *            정정한 환급액
     * @param refundedWon
     *            그 가운데 이미 환급한 금액
     */
    public record Notice(long beforeWon, long totalWon, long refundedWon, RefundCorrectionBasis basis, String reason) {
    }
}
