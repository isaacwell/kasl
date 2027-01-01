package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.core.ConflictException;
import java.util.List;
import java.util.Optional;

/**
 * 정기 결제의 조회, 해지, 금액 변경. {@link OrderRequest.Builder#recurring}으로 만든 주문이 확인되면 정기 결제가 시작된다. 호출하는 사람의 권한은 확인하지 않으므로 사이트의
 * 컨트롤러가 먼저 확인한다.
 */
public interface Subscriptions {

    /** 번호로 조회한다. */
    Optional<SubscriptionView> find(long subscriptionId);

    /** 첫 주문으로 조회한다. 첫 주문이 확인되기 전에는 없다. */
    Optional<SubscriptionView> findByFirstOrder(long orderId);

    /** 회원의 정기 결제 전체. 시작한 순서다. */
    List<? extends SubscriptionView> findByMember(long memberId);

    /** 지금 해지하면 방법마다 언제 종료되고 얼마를 환급하는지. 저장하지 않는다. */
    CancellationQuote quote(long subscriptionId);

    /**
     * 해지한다. 해지를 예약한 정기 결제를 바로 종료로 변경할 때도 호출한다. 환급할 금액이 있으면 환급을 등록하고 커밋된 뒤에 업체에 요청한다.
     *
     * @throws ConflictException
     *             이미 종료되었거나 {@code kasl.legal.sales.recurring}이 허용하지 않는 방법일 때
     */
    SubscriptionView cancel(long subscriptionId, CancellationRequest request);

    /** 금액 변경을 예고한다. 인상이면 구매자에게 동의를 요청하고, 동의한 정기 결제에만 새 금액으로 결제한다. */
    PriceChangeView announcePriceChange(PriceChange change);
}
