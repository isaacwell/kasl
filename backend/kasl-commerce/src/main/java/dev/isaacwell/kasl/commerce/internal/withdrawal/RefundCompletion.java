package dev.isaacwell.kasl.commerce.internal.withdrawal;

import dev.isaacwell.kasl.commerce.OrderTransactionHandler;
import dev.isaacwell.kasl.commerce.RefundView;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.AdminRefund;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import java.time.Clock;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.core.Ordered;

/** 환급이 끝나면 그 환급을 기다리던 청약철회를 끝내고 구매자에게 알린다. 사이트의 처리가 끝난 청약철회를 볼 수 있게 먼저 실행한다. */
public class RefundCompletion implements OrderTransactionHandler, Ordered {

    private final WithdrawalStore store;

    private final OrderStore orders;

    private final WithdrawalMails mails;

    private final Supplier<@Nullable RefundOperations> refunds;

    private final Clock clock;

    /**
     * @param store
     *            청약철회
     * @param orders
     *            주문
     * @param mails
     *            구매자에게 보내는 메일
     * @param refunds
     *            확정된 지연배상금을 조회하는 환급의 처리
     * @param clock
     *            시각
     */
    public RefundCompletion(WithdrawalStore store, OrderStore orders, WithdrawalMails mails,
            Supplier<@Nullable RefundOperations> refunds, Clock clock) {
        this.store = store;
        this.orders = orders;
        this.mails = mails;
        this.refunds = refunds;
        this.clock = clock;
    }

    @Override
    public void refunded(RefundView refund) {
        StoredOrder order = orders.lock(refund.order()
                .id());
        StoredWithdrawal belongs = null;
        for (StoredWithdrawal withdrawal : store.load(order)) {
            if (refund.withdrawalId()
                    .filter(id -> id == withdrawal.id())
                    .isPresent()) {
                belongs = withdrawal;
            }
        }
        store.closeRefunded(order, clock.instant());
        RefundOperations operations = refunds.get();
        AdminRefund detail = operations == null ? null : operations.get(refund.id());
        if (detail != null && (detail.restoreMatchedAt() != null || RefundOperations.REPLAY.equals(
                detail.actor()))) {
            // 복원 전에 처리한 환급이다. 구매자는 그때 환급 완료 이메일을 받았다
            return;
        }
        WithdrawalStore.RefundNotice notice = store.notice(refund.id());
        if (!notice.notified()) {
            mails.refunded(order, refund, belongs, notice);
        }
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
