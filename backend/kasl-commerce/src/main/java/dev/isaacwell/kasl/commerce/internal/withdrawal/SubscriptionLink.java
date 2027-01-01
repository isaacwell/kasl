package dev.isaacwell.kasl.commerce.internal.withdrawal;

import dev.isaacwell.kasl.commerce.internal.StoredOrder;

/**
 * 정기 결제의 회차 주문 전체의 청약철회를 수락할 때 정기 결제를 끝내는 처리. 정기 결제의 구현이 빈으로 등록한다. 정기 결제를 제공한다고 선언한 사이트에 빈이 없으면 앱이 시작하지 않는다. 환급은 청약철회가
 * 요청한다. 잠금의 순서는 정기 결제 → 주문 → 결제 → 환급이다.
 */
public interface SubscriptionLink {

    /** 그 주문의 정기 결제를 잠근다. 주문을 잠그기 전에 호출한다. */
    void lockForOrder(long orderId);

    /**
     * 주문 전체의 청약철회를 수락했다. 수락하는 트랜잭션 안에서 호출한다.
     *
     * @param order
     *            청약철회한 주문
     * @param actor
     *            수락한 사람
     */
    void withdrawn(StoredOrder order, String actor);
}
