package dev.isaacwell.kasl.commerce.internal;

import java.util.Optional;

/** 계약 내용을 적은 문서. 주문을 확인할 때 만든다({@link OrderLifecycleStep}). */
public interface ContractDocuments {

    /** 그 주문의 최신 문서. 확인하기 전이면 없다. */
    Optional<OrderDtos.ContractDocumentView> find(long orderId);

    /**
     * 구매자에게 다시 보낸다. 판매자의 주소가 없는 문서이면 현재의 사업자 정보로 새 문서를 작성해 보내고, 이전 문서는 변경하지 않는다.
     *
     * @throws dev.isaacwell.kasl.core.ConflictException
     *             구매자의 이메일 주소가 없거나, 문서와 현재의 사업자 정보에 모두 판매자의 주소가 없을 때
     */
    void resend(long orderId);
}
