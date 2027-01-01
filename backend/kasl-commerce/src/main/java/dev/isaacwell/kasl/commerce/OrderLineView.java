package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.legal.SalesKind;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * 주문한 상품 한 줄. 모듈이 만든다. 접근자가 추가될 수 있다.
 */
public interface OrderLineView {

    /** 주문 안의 순서. 1부터다. */
    int seq();

    /** 상품의 종류. */
    SalesKind kind();

    /** 상품의 이름. */
    String name();

    /** 선택한 옵션. */
    Optional<String> option();

    /** 한 개의 금액(원). */
    long unitPriceWon();

    /** 수량. */
    int quantity();

    /** 이 줄의 금액(원). */
    long amountWon();

    /** 사이트의 상품을 가리키는 값. */
    Optional<String> siteItemReference();

    /** 공급 방법과 시기. */
    Optional<String> supplyTerms();

    /** 상품 정보. */
    List<OrderLineInfo> info();

    /** 청약철회 조건. */
    WithdrawalTerms withdrawalTerms();

    /** 청약철회를 할 수 있는 일수. */
    int withdrawalDays();

    /** 청약철회를 수락한 수량. 공급할 수량은 {@link #quantity()}에서 이 값을 뺀 수량이다. */
    int withdrawnQuantity();

    /** 공급을 시작한 때(발송, 제공 개시). */
    Optional<Instant> supplyStartedAt();

    /** 공급이 끝난 때(물건은 구매자가 받은 때, 용역은 제공을 마친 때). */
    Optional<Instant> suppliedAt();
}
