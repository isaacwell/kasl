package org.example.demo.shop;

import dev.isaacwell.kasl.commerce.OrderGuard;
import dev.isaacwell.kasl.commerce.OrderGuardContext;
import dev.isaacwell.kasl.commerce.OrderGuardResult;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * 구매자가 주문을 확인하거나 결제를 승인하기 직전에 진행해도 되는지 답하는 견본. 실제 사이트는 재고, 판매 기간, 진행 중인 작업의 상태를 여기서 확인한다. 거부하면 대금을 결제하지 않고 구매자에게 이유를
 * 표시한다.
 */
@Component
@Profile(ShopFeature.SELLING)
class ShopOrderGuard implements OrderGuard {

    private final ShopOrderTrials trials;

    ShopOrderGuard(ShopOrderTrials trials) {
        this.trials = trials;
    }

    @Override
    public OrderGuardResult check(OrderGuardContext context) {
        return trials.takeRefusal(context.stage())
                ? OrderGuardResult.refuse("site.shop.guard.refused")
                : OrderGuardResult.proceed();
    }
}
