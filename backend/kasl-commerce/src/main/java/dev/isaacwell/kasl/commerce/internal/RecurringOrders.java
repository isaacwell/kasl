package dev.isaacwell.kasl.commerce.internal;

/**
 * 정기 결제 주문을 받을 수 있는지. 정기 결제의 실행이 이 빈을 등록하기 전에는 정기 결제 주문을 받지 않는다.
 */
public interface RecurringOrders {

    /** 받을 수 없으면 이유를 알리고 거부한다. */
    void requireOrderable();
}
