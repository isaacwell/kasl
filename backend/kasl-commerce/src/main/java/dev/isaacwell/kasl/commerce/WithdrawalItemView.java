package dev.isaacwell.kasl.commerce;

import java.util.Optional;

/**
 * 청약철회한 상품 하나와 처리한 결과. 모듈이 만든다. 접근자가 추가될 수 있다.
 *
 * <p>
 * 수량의 일부만 수락할 수 있다. 사이트가 이용 권한이나 재고를 정리할 때는 {@link #acceptedQuantity()}를 사용한다.
 */
public interface WithdrawalItemView {

    /** 주문한 상품. */
    OrderLineView line();

    /** 신청한 수량. */
    int quantity();

    /** 수락한 수량. 처리하기 전이거나 신청을 취소했으면 0이다. */
    int acceptedQuantity();

    /** 거절한 수량. 처리하기 전이거나 신청을 취소했으면 0이다. */
    int rejectedQuantity();

    /** 거절한 근거. 거절한 수량이 있을 때만 있다. */
    Optional<WithdrawalRejectionBasis> rejectionBasis();

    /** 거절한 이유. */
    Optional<String> rejectionReason();

    /**
     * {@link WithdrawalRejectionBasis#AS_AGREED}로 거절하면서 함께 정한, 일반 청약철회(제17조 제1항)도 할 수 없는 근거. 다른 근거로 거절했거나 거절하지 않았으면 비어
     * 있다.
     */
    Optional<WithdrawalRejectionBasis> ordinaryRejectionBasis();

    /** 일반 청약철회도 할 수 없는 이유. 기간이 지나 모듈이 근거를 정했으면 비어 있다. */
    Optional<String> ordinaryRejectionReason();
}
