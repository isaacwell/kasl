package dev.isaacwell.kasl.commerce;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * 주문. 모듈이 만든다. 접근자가 추가될 수 있다.
 *
 * <p>
 * 구매자의 연락처는 여기에 없다. 회원은 {@link #memberId()}로 조회한다.
 */
public interface OrderView {

    /** 주문의 번호(내부). */
    long id();

    /** 구매자에게 표시하는 주문 번호. 추측할 수 없는 값이다. */
    String orderNumber();

    /** 상태. */
    OrderStatus status();

    /** 총금액(원). */
    long totalWon();

    /** 결제된 금액(원). 결제 확인과 주문 확인 사이에는 주문이 {@link OrderStatus#PENDING}이어도 0보다 크다. */
    long paidWon();

    /** 환급한 금액(원). */
    long refundedWon();

    /** 상품. */
    List<? extends OrderLineView> lines();

    /** 배송비, 그 밖의 비용, 할인. */
    List<? extends OrderChargeView> charges();

    /** 구매자가 청약철회로 물건을 반환할 때의 비용. 배송하는 물건이 없는 주문이면 비어 있다. */
    Optional<ReturnCost> returnCost();

    /** 주문을 만든 때. */
    Instant placedAt();

    /** 구매자의 확인·결제를 기다리는 기한. */
    Optional<Instant> payableUntil();

    /** 확인된 때. */
    Optional<Instant> confirmedAt();

    /** 끝난 때(공급이 끝났거나 계약이 해소된 때). */
    Optional<Instant> completedAt();

    /** 주문의 대상. */
    Optional<OrderSubject> subject();

    /** 이 주문이 대체한 이전 주문. */
    Optional<Long> replaces();

    /** 이 주문을 대체한 새 주문. */
    Optional<Long> replacedBy();

    /** 무효가 된 이유의 종류. */
    Optional<VoidCause> voidCause();

    /** 무효로 하면서 기록한 이유. */
    Optional<String> voidReason();

    /** 사이트의 기록과 연결하는 값. */
    Optional<String> siteReference();

    /** 주문한 회원. 회원이 탈퇴했으면 비어 있다. */
    Optional<Long> memberId();

    /** 정기 결제의 조건. 정기 결제로 받은 첫 주문에만 있다. */
    Optional<RecurringTerms> recurring();

    /** 이 주문이 속한 정기 결제. 첫 주문은 확인된 뒤에 있다. */
    Optional<Long> subscriptionId();

    /** 정기 결제의 회차. 1부터다. */
    Optional<Integer> cycleNo();

    /** 주문 확인 화면의 주소(사이트 안의 경로). 사이트의 화면이나 안내 메일이 구매자를 이 주소로 이동시킨다. */
    String confirmationPath();
}
