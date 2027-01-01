package dev.isaacwell.kasl.commerce.mock.internal;

import dev.isaacwell.kasl.commerce.OrderTransactionHandler;
import dev.isaacwell.kasl.commerce.OrderView;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** 모의 결제창에서 "사이트의 주문 처리가 한 번 실패함"을 선택한 주문의 처리를 한 번 실패하게 한다. */
public class MockSiteFailure implements OrderTransactionHandler {

    private final MockPaymentStore store;

    private final TransactionTemplate transaction;

    /**
     * @param store
     *            저장
     * @param transactionManager
     *            트랜잭션
     */
    public MockSiteFailure(MockPaymentStore store, PlatformTransactionManager transactionManager) {
        this.store = store;
        // 주문의 처리는 되돌아가지만 실패하게 한 선택은 지워져야 다음 처리가 성공한다
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public void confirmed(OrderView order) {
        if (Boolean.TRUE.equals(transaction.execute(status -> store.takeSiteFailure(order.id())))) {
            throw new IllegalStateException("모의 결제창에서 선택한 대로 주문의 처리가 한 번 실패했습니다. 다시 처리하면 성공합니다");
        }
    }
}
