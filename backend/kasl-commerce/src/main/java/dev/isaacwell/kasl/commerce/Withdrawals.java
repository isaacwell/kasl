package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.core.ConflictException;
import java.util.List;
import java.util.Map;

/**
 * 청약철회의 접수와 처리(전자상거래법 제17조, 제18조). 호출하는 사람의 권한은 확인하지 않으므로 사이트의 컨트롤러가 먼저 확인한다.
 */
public interface Withdrawals {

    /** 지금 청약철회를 할 수 있는지와 기한. */
    WithdrawalEligibility eligibility(long orderId);

    /**
     * 그 주문에 처리하는 중인({@link WithdrawalStatus#REQUESTED}) 청약철회. 접수한 순서다. 상품마다 따로 신청할 수 있으므로 여러 개일 수 있다. 되돌리기 어려운 작업을 실행하기
     * 직전에 그 상품이 {@link WithdrawalView#items()}에 있는지 확인한다.
     */
    List<? extends WithdrawalView> findOpen(long orderId);

    /**
     * 신청을 접수한다. 접수를 먼저 커밋하고 {@link OrderTransactionHandler#withdrawalRequested}에 전달한다: 청약철회는 구매자의 의사표시로 효력이 생기므로 사이트의
     * 처리가 실패해도 접수는 유지된다.
     *
     * @throws ConflictException
     *             확인되지 않은 주문이거나, 신청할 수 있는 수량이 남아 있지 않을 때
     */
    WithdrawalView request(WithdrawalRequest request);

    /**
     * 수락한다. 신청한 상품이나 수량의 일부만 수락하려면 나머지의 근거와 이유를 {@link WithdrawalAcceptance#rejecting}으로 지정한다. 환급할 금액이 있으면 환급을 등록하고 커밋된
     * 뒤에 업체에 요청한다. 호출한 쪽의 트랜잭션에 참여하므로, 사이트의 관리 화면이 자기 선택을 저장하고 호출하면 함께 커밋되거나 함께 취소된다.
     * {@link OrderTransactionHandler#withdrawalAccepted}는 그 안에서 호출된다.
     *
     * @throws ConflictException
     *             처리하는 중인 신청이 아닐 때, 거절하는 상품에 사용할 수 없는 근거일 때, 금액이 남은 결제 금액보다 클 때, 근거 없이 수락한 상품의 대금보다 적을 때
     */
    WithdrawalView accept(long withdrawalId, WithdrawalAcceptance acceptance);

    /**
     * 신청한 상품을 모두 같은 근거로 거절한다. 상품마다 근거를 검사하므로 그 근거가 해당하지 않는 상품이 하나라도 있으면 거부된다. 근거로 선택한 제한을 주문할 때 선언하지 않았거나, 표시·광고나 계약과
     * 다르다는 신청이면 제한을 근거로 거절할 수 없다.
     *
     * @throws ConflictException
     *             처리하는 중인 신청이 아니거나 근거로 사용할 수 없는 제한일 때
     */
    WithdrawalView reject(long withdrawalId, WithdrawalRejection rejection);

    /**
     * 신청한 상품을 모두 거절하고 근거를 상품마다 지정한다.
     *
     * @param rejections
     *            상품의 순서({@link OrderLineView#seq()})와 근거. 신청한 상품이 모두 있어야 한다
     * @throws ConflictException
     *             {@link #reject(long, WithdrawalRejection)}와 같을 때
     */
    WithdrawalView reject(long withdrawalId, Map<Integer, WithdrawalRejection> rejections);
}
