package dev.isaacwell.kasl.commerce.internal;

/**
 * 주문의 상태를 변경하는 트랜잭션에서 모듈의 다른 영역이 함께 처리할 일. 사이트의 {@code OrderTransactionHandler}보다 먼저 호출하고, 빈이 여러 개이면 순서대로 호출한다.
 *
 * <p>
 * 예외를 던지면 상태의 변경이 취소된다. 다른 서버를 호출하지 않는다: 메일은 발송함에 추가하고, 업체에 대한 요청은 커밋한 뒤에 실행하도록 등록한다.
 */
public interface OrderLifecycleStep {

    /**
     * 주문을 확인했다. 계약 내용을 적은 문서의 작성, 정기 결제의 시작이 여기서 이루어진다.
     *
     * @param order
     *            확인한 주문. 이 단계가 연결한 정기 결제는 아직 없다
     */
    default void confirmed(StoredOrder order) {
    }

    /**
     * 확인하기 전에 주문이 끝났다.
     *
     * @param order
     *            무효가 된 주문. 구매자의 정보는 이미 비웠다
     */
    default void voided(StoredOrder order) {
    }
}
