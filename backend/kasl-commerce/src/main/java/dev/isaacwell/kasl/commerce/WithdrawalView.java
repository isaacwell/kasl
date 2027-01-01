package dev.isaacwell.kasl.commerce;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 접수한 청약철회. 모듈이 만든다. 접근자가 추가될 수 있다.
 */
public interface WithdrawalView {

    /** 번호. */
    long id();

    /** 주문. */
    OrderView order();

    /** 이유의 구분. */
    WithdrawalGround ground();

    /** 받은 방법. */
    WithdrawalChannel channel();

    /** 처리 상태. */
    WithdrawalStatus status();

    /** 청약철회를 한 날. */
    LocalDate declaredOn();

    /** 접수한 때. */
    Instant receivedAt();

    /** 철회한 상품과 수량, 상품마다의 결과. 상품의 순서다. */
    List<? extends WithdrawalItemView> items();

    /** {@link WithdrawalStatus#ACCEPTED}인데 신청한 상품이나 수량의 일부를 거절했는지. 거절한 내용은 {@link #items()}에 있다. */
    boolean partlyRejected();

    /** 배송한 물건을 돌려받은 날. */
    Optional<LocalDate> returnedOn();

    /**
     * 대금을 환급해야 하는 기한. 배송한 물건이면 돌려받은 날을 기록한 뒤에 있다. 물건과 그 밖의 상품을 함께 철회했으면 그 밖의 상품의 기한이고, 물건의 기한은 돌려받은 날부터 따로 계산한다. 토요일의
     * 처리를 선택하지 않은 개발 환경에서는 이른 쪽으로 계산한다.
     */
    Optional<LocalDate> refundDueOn();

    /** 수락하면서 정한 환급 금액(원). 환급이 실패해 관리자가 금액을 정정했으면 정정한 총액이다. */
    Optional<Long> acceptedRefundWon();

    /** 수락하거나 거절한 때. */
    Optional<Instant> decidedAt();

    /** 환급까지 끝난 때. */
    Optional<Instant> closedAt();

    /**
     * 수락한 근거. {@link #ground()}가 {@link WithdrawalGround#NOT_AS_AGREED}인데 이 값이
     * {@link WithdrawalGround#CHANGE_OF_MIND}이면 일반 청약철회로 수락했고, 반환 비용은 구매자가 부담한다. 수락하지 않았으면 비어 있다.
     */
    Optional<WithdrawalGround> acceptedGround();
}
