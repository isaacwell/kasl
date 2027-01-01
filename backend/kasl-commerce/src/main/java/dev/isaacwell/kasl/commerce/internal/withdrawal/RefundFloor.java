package dev.isaacwell.kasl.commerce.internal.withdrawal;

import dev.isaacwell.kasl.commerce.OrderChargeKind;
import dev.isaacwell.kasl.commerce.RefundShortfallBasis;
import dev.isaacwell.kasl.commerce.WithdrawalGround;
import dev.isaacwell.kasl.commerce.internal.CommerceErrors;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import org.jspecify.annotations.Nullable;

/**
 * 청약철회로 환급하는 금액의 기준. 수락할 때와 실패한 환급의 금액을 정정할 때 같은 기준을 적용한다.
 *
 * @param fullWon
 *            이 금액 이상이면 공제한 금액이 없는 것으로 본다
 * @param leastWon
 *            근거 없이 환급할 수 있는 가장 적은 금액
 */
record RefundFloor(long fullWon, long leastWon) {

    /**
     * 모든 상품이 철회되면 남은 결제 금액이 기준이다. 상품이 남으면 수락한 상품의 금액에서 주문의 할인을 모두 뺀 금액이 기준이다: 할인을 어느 상품에 적용했는지는 모듈이 알 수 없으므로, 적게 환급하는
     * 것이 분명할 때만 근거를 요구한다.
     *
     * @param remainingWon
     *            이 청약철회로 환급하기 전의 남은 결제 금액
     * @param itemsWon
     *            수락한 상품의 대금
     * @param whole
     *            주문의 모든 상품이 철회되는지
     */
    static RefundFloor of(StoredOrder order, long remainingWon, long itemsWon, boolean whole) {
        if (whole) {
            return new RefundFloor(remainingWon, remainingWon);
        }
        long discount = order.charges()
                .stream()
                .filter(charge -> charge.kind() == OrderChargeKind.DISCOUNT)
                .mapToLong(StoredOrder.Charge::amountWon)
                .sum();
        return new RefundFloor(Math.min(remainingWon, itemsWon), Math.max(0, Math.min(remainingWon, itemsWon
                - discount)));
    }

    /**
     * 환급하는 금액과 근거를 확인한다.
     *
     * @param ground
     *            수락한 근거
     * @return 근거를 기록할 만큼 적게 환급하는지
     */
    boolean shortfall(long refundWon, @Nullable RefundShortfallBasis basis, WithdrawalGround ground) {
        if (basis == null) {
            if (refundWon < leastWon || (refundWon == 0 && fullWon > 0)) {
                throw CommerceErrors.conflict("withdrawal-shortfall-basis", leastWon == 0 ? fullWon : leastWon);
            }
            return false;
        }
        if (refundWon >= fullWon) {
            return false;
        }
        if (ground == WithdrawalGround.NOT_AS_AGREED && WithdrawalRules.sellerBears(basis)) {
            throw CommerceErrors.conflict(basis == RefundShortfallBasis.RETURN_COST_AGREED
                    ? "withdrawal-return-cost"
                    : "withdrawal-initial-shipping");
        }
        return true;
    }
}
