package dev.isaacwell.kasl.commerce.testapp;

import dev.isaacwell.kasl.commerce.OrderTransactionHandler;
import dev.isaacwell.kasl.commerce.OrderView;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** 사이트의 처리. 호출된 순서를 기록하고, 지정한 횟수만큼 실패한다. */
public class TestOrderHandler implements OrderTransactionHandler {

    /**
     * 호출 하나.
     *
     * @param method
     *            메소드의 이름
     * @param order
     *            넘겨받은 주문
     */
    public record Call(String method, OrderView order) {
    }

    private final List<Call> calls = new CopyOnWriteArrayList<>();

    private final AtomicInteger failures = new AtomicInteger();

    private final AtomicReference<Runnable> during = new AtomicReference<>(() -> {
    });

    @Override
    public void confirmed(OrderView order) {
        record("confirmed", order);
    }

    @Override
    public void voided(OrderView order) {
        record("voided", order);
    }

    /** 다음 호출부터 지정한 횟수만큼 예외를 던진다. */
    public void failNext(int times) {
        failures.set(times);
    }

    /** 처리하는 중에 실행할 일을 지정한다. */
    public void during(Runnable work) {
        during.set(work);
    }

    /** 끝까지 실행된 호출. 되돌린 트랜잭션의 호출도 남으므로 주문의 상태와 함께 확인한다. */
    public List<Call> calls() {
        return List.copyOf(calls);
    }

    /** 처음 상태로 되돌린다. */
    public void reset() {
        calls.clear();
        failures.set(0);
        during.set(() -> {
        });
    }

    private void record(String method, OrderView order) {
        if (failures.getAndUpdate(left -> Math.max(0, left - 1)) > 0) {
            throw new IllegalStateException("사이트의 처리 실패: 구매자 buyer@example.com");
        }
        during.get()
                .run();
        calls.add(new Call(method, order));
    }
}
