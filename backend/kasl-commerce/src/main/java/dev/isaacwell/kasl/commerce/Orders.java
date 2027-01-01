package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.NotFoundException;
import java.util.List;
import java.util.Optional;

/**
 * 주문을 만들고 진행 상황을 기록한다. 사이트의 서버 코드가 주입받아 호출한다.
 *
 * <p>
 * 호출한 쪽에 트랜잭션이 있으면 참여한다. 호출하는 사람의 권한은 확인하지 않으므로 사이트의 컨트롤러가 먼저 확인한다. 관리자의 요청에서 호출하면 감사 로그에 그 관리자와 이유가 남는다.
 */
public interface Orders {

    /**
     * 주문을 만든다. 이때 금액이 확정되고 그 뒤에는 변경되지 않는다. 결제는 시작하지 않는다. 구매자를 {@link OrderView#confirmationPath()}로 이동시키면 주문 확인 화면이 확인과
     * 결제를 받는다.
     *
     * @throws ConflictException
     *             대상에 유효한 주문이 이미 있을 때, 판매 선언({@code kasl.legal.sales})과 맞지 않는 주문일 때, 운영 환경에서 사업자 정보가 완성되지 않았거나 토요일의 처리를
     *             선택하지 않았을 때
     */
    OrderView place(OrderRequest request);

    /**
     * 구매자가 확인하기 전의 주문을 무효로 하고 새 주문으로 대체한다(금액, 내용, 기한, 구매자를 변경할 때). 한 트랜잭션이다. 새 주문에 대상을 지정하지 않으면 이전 주문의 대상을 이어받는다. 열려 있던
     * 결제창의 시도는 만료된다.
     *
     * @param orderId
     *            이전 주문
     * @param request
     *            새 주문
     * @param reason
     *            변경한 이유. 관리자에게 표시한다. 개인정보를 넣지 않는다
     * @throws NotFoundException
     *             이전 주문이 없을 때
     * @throws ConflictException
     *             결제 결과를 확인하는 중이거나 이미 결제·확인된 주문일 때
     */
    OrderView replace(long orderId, OrderRequest request, String reason);

    /** 번호로 조회한다. 구매자가 확인하기 전의 주문도 조회된다. */
    Optional<OrderView> find(long orderId);

    /** 구매자에게 표시하는 주문 번호로 조회한다. */
    Optional<OrderView> findByNumber(String orderNumber);

    /** 그 대상의 유효한 주문. */
    Optional<OrderView> findActive(OrderSubject subject);

    /** 그 대상의 주문 전체(무효가 된 주문 포함)를 만든 순서로. 대체한 관계는 {@link OrderView#replaces()}로 확인한다. */
    List<? extends OrderView> history(OrderSubject subject);

    /**
     * 공급을 시작했거나 끝났음을 기록한다. 같은 기록을 다시 호출하면 처음 기록한 때를 유지한다. 모든 상품의 공급이 끝나면 주문이 {@link OrderStatus#COMPLETED}가 된다.
     *
     * @throws ConflictException
     *             확인되지 않았거나 무효·해소된 주문일 때
     */
    void reportSupply(SupplyReport report);

    /**
     * 구매자가 확인하기 전의 주문을 무효로 한다. 조건은 {@link #replace}와 같다.
     *
     * @param orderId
     *            주문
     * @param reason
     *            이유. 관리자에게 표시한다. 개인정보를 넣지 않는다
     */
    void voidPending(long orderId, String reason);
}
