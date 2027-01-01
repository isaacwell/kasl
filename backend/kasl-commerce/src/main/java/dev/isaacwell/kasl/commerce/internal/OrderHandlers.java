package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.OrderTransactionHandler;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 상태를 변경하는 트랜잭션에서 모듈의 처리와 사이트의 처리를 순서대로 호출한다.
 */
public class OrderHandlers {

    private final Supplier<List<OrderLifecycleStep>> steps;

    private final Supplier<List<OrderTransactionHandler>> handlers;

    private final OrderStore store;

    /**
     * @param steps
     *            모듈의 처리
     * @param handlers
     *            사이트의 처리. 사이트의 빈이 {@code Orders}를 사용할 수 있게 호출할 때 조회한다
     * @param store
     *            주문
     */
    public OrderHandlers(Supplier<List<OrderLifecycleStep>> steps, Supplier<List<OrderTransactionHandler>> handlers,
            OrderStore store) {
        this.steps = steps;
        this.handlers = handlers;
        this.store = store;
    }

    /** 확인한 주문을 처리한다. */
    void confirmed(long orderId) {
        StoredOrder confirmed = store.require(orderId);
        steps.get()
                .forEach(step -> step.confirmed(confirmed));
        // 앞 단계가 연결한 정기 결제와 회차를 사이트의 처리가 볼 수 있게 다시 조회한다
        StoredOrder order = store.require(orderId);
        site(handler -> handler.confirmed(order));
    }

    /** 무효가 된 주문을 처리한다. */
    void voided(long orderId) {
        StoredOrder order = store.require(orderId);
        steps.get()
                .forEach(step -> step.voided(order));
        site(handler -> handler.voided(order));
    }

    /** 사이트의 처리를 순서대로 호출한다. 호출한 쪽의 트랜잭션 안에서 실행한다. */
    public void site(Consumer<OrderTransactionHandler> call) {
        handlers.get()
                .forEach(call);
    }
}
