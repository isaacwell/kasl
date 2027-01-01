package dev.isaacwell.kasl.commerce.testapp;

import dev.isaacwell.kasl.commerce.OrderGuard;
import dev.isaacwell.kasl.commerce.OrderGuardContext;
import dev.isaacwell.kasl.commerce.OrderGuardResult;
import java.util.concurrent.atomic.AtomicReference;

/** 결제 전 사이트의 확인. 테스트가 동작을 지정하고, 지정하지 않으면 통과한다. */
public class TestOrderGuard implements OrderGuard {

    private final AtomicReference<OrderGuard> behavior = new AtomicReference<>(context -> OrderGuardResult.proceed());

    @Override
    public OrderGuardResult check(OrderGuardContext context) {
        return behavior.get()
                .check(context);
    }

    /** 동작을 지정한다. */
    public void behave(OrderGuard guard) {
        behavior.set(guard);
    }

    /** 통과하는 동작으로 되돌린다. */
    public void reset() {
        behavior.set(context -> OrderGuardResult.proceed());
    }
}
