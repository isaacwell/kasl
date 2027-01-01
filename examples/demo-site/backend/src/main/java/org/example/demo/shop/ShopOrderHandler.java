package org.example.demo.shop;

import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.OrderTransactionHandler;
import dev.isaacwell.kasl.commerce.OrderView;
import dev.isaacwell.kasl.commerce.RefundView;
import dev.isaacwell.kasl.commerce.SubscriptionView;
import dev.isaacwell.kasl.commerce.WithdrawalItemView;
import dev.isaacwell.kasl.commerce.WithdrawalView;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * 주문의 상태를 변경하는 트랜잭션 안에서 실행하는 견본: 주문이 확정되면 이용 권한을 부여하고, 주문이 해소되면 회수한다. 주문의 상태와 이용 권한이 함께 저장되거나 함께 취소된다.
 *
 * <p>
 * 메일 발송이나 다른 서버의 호출은 취소할 수 없으므로 여기서 하지 않는다.
 */
@Component
@Profile(ShopFeature.SELLING)
class ShopOrderHandler implements OrderTransactionHandler {

    private final ShopEntitlements entitlements;

    private final ShopOrderTrials trials;

    ShopOrderHandler(ShopEntitlements entitlements, ShopOrderTrials trials) {
        this.entitlements = entitlements;
        this.trials = trials;
    }

    @Override
    public void confirmed(OrderView order) {
        entitlements.grant(order);
        if (trials.takeFailure()) {
            // 이미 부여한 이용 권한도 이 트랜잭션과 함께 취소된다. 모듈이 결제한 사실을 유지하고 다시 시도한다
            throw new IllegalStateException("관리자가 예약한 실패입니다. 주문을 확정하는 처리를 한 번 중단합니다: " + order.orderNumber());
        }
    }

    @Override
    public void withdrawalAccepted(WithdrawalView withdrawal) {
        // 한 주문의 상품을 따로 철회하거나 일부만 수락할 수 있다. 수락한 상품의 이용 권한만 회수하고 나머지는 계속 제공한다
        for (WithdrawalItemView item : withdrawal.items()) {
            if (item.acceptedQuantity() > 0) {
                entitlements.revokeLine(withdrawal.order()
                        .id(),
                        item.line()
                                .seq());
            }
        }
    }

    @Override
    public void refunded(RefundView refund) {
        // 일부 환급은 계약을 유지한다. 주문이 해소된 전액 환급에서만 회수한다
        if (refund.order()
                .status() == OrderStatus.CANCELLED) {
            entitlements.revokeOrder(refund.order()
                    .id());
        }
    }

    @Override
    public void subscriptionEnded(SubscriptionView subscription) {
        entitlements.revokeSubscription(subscription.id());
    }
}
