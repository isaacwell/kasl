package dev.isaacwell.kasl.commerce.internal;

import org.jspecify.annotations.Nullable;

/**
 * 결제의 실행. 결제 시도의 상태와 결제의 사실은 이 구현만 변경한다. 여기의 메소드는 모두 호출하는 쪽의 변경을 커밋한 뒤 트랜잭션 밖에서 호출하고, 안에서 호출하면 업체를 호출하지 않고 예외를 던진다(시도를
 * 만드는 {@link #openServerCharge}와 {@link #openRestored}만 제외).
 */
public interface PaymentOperations {

    /**
     * 저장한 결제 수단으로 서버가 시작하는 결제 시도를 만든다. 확정을 요청하는 상태({@code CONFIRMING})로 만들어 참조 번호와 요청 키를 고정한다. 호출한 쪽의 트랜잭션에 참여하고, 주문 행을
     * 이미 잠갔어야 한다.
     *
     * @param order
     *            잠근 주문
     * @param credentialId
     *            사용할 결제 수단의 식별값. 사용할 수 없게 된 결제 수단이어도 시도를 만들고, {@link #charge}가 업체에 요청하지 않고 실패로 끝낸다
     * @param cycle
     *            정기 결제의 회차에 사용할 참조 번호. 첫 주문이면 {@code null}이고 새 번호를 만든다
     * @return 결제 시도의 번호. 커밋한 뒤 {@link #charge}를 호출한다
     */
    long openServerCharge(StoredOrder order, long credentialId, @Nullable CycleAttempt cycle);

    /**
     * 백업에서 복원한 뒤 업체에서 발견한 회차의 결제를 결제 시도로 기록한다. 업체에 결제를 요청하지 않는다. 호출한 쪽의 트랜잭션에 참여하고, 주문 행을 이미 잠갔어야 한다.
     *
     * @param order
     *            잠근 주문
     * @param provider
     *            결제를 발견한 업체 구현의 이름
     * @param credentialId
     *            정기 결제의 결제 수단
     * @param cycle
     *            발견한 참조 번호
     * @return 결제 시도의 번호. 커밋한 뒤 {@link #reconcile}을 호출해 확정한다
     */
    long openRestored(StoredOrder order, String provider, @Nullable Long credentialId, CycleAttempt cycle);

    /**
     * 정기 결제의 회차에 사용하는 참조 번호.
     *
     * @param reference
     *            참조 번호
     * @param number
     *            그 회차에서 몇 번째 번호인지(1부터)
     */
    record CycleAttempt(String reference, int number) {
    }

    /**
     * 만든 시도의 결제를 업체에 요청하고 결과를 반영한다. 결제되었으면 주문의 확인까지 진행한다. 응답을 받지 못하면 시도는 결과를 확인하는 상태로 남고, 다시 요청하지 않고 조회만 한다.
     *
     * @param paymentId
     *            결제 시도
     * @return 결과. {@code UNKNOWN}이면 주기 작업이 확인한다
     * @throws IllegalStateException
     *             트랜잭션 안에서 호출했다
     */
    AttemptStatus charge(long paymentId);

    /**
     * 결제 시도를 업체에 조회하고 결과를 반영한다.
     *
     * @param paymentId
     *            결제 시도
     * @return 반영한 뒤의 상태
     * @throws IllegalStateException
     *             트랜잭션 안에서 호출했다
     */
    AttemptStatus reconcile(long paymentId);

    /**
     * 관리자가 요청한 결제 상태의 확인: 그 주문의 결제 시도를 모두 다시 조회한다.
     *
     * @param orderId
     *            주문
     * @throws IllegalStateException
     *             트랜잭션 안에서 호출했다
     */
    void recheck(long orderId);
}
