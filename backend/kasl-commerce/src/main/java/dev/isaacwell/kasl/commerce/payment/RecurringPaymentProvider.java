package dev.isaacwell.kasl.commerce.payment;

/**
 * 저장한 결제 수단으로 다시 결제하는 기능. {@code kasl.legal.sales.recurring}이 {@code none}이 아닌 사이트에 필요하다.
 * {@link PaymentCapability#INQUIRE_BY_ATTEMPT_REF}를 선언해야 한다: 서버가 요청한 결제에는 복귀가 없어 참조 번호의 조회가 결과를 확인하는 유일한 방법이다.
 *
 * <p>
 * 모듈은 회차를 결제하기 전에 그 회차에 사용할 참조 번호로 {@link #inquire}를 호출해, 백업에서 복원한 DB가 모르는 결제가 업체에 있는지 확인한다. 따라서 조회는 다음 조건을 지켜야 한다.
 * <ul>
 * <li>사용한 적이 없는 참조 번호이면 {@link PaymentReport#notFound}를 돌려준다. 실패나 진행 중으로 답하면 회차를 결제하지 못한다.</li>
 * <li>확인할 수 없으면(응답 없음, 업체의 장애, 요청 수의 제한) 예외를 던진다. 결제가 없다고 답하면 구매자에게 두 번 결제될 수 있다.</li>
 * <li>거절한 결제를 업체가 보관하지 않으면 {@link PaymentReport#notFound}를 돌려주어도 된다.</li>
 * </ul>
 */
public interface RecurringPaymentProvider extends PaymentProvider {

    /**
     * 결제 수단의 등록 창으로 가는 방법을 만든다. 등록은 대금을 확정하지 않는다.
     *
     * <p>
     * 구매자가 연결 주소를 열 때 호출하며, 새로 고치면 같은 참조 번호로 다시 호출될 수 있다. 다시 호출해도 결제나 등록이 하나만 만들어져야 한다.
     */
    PaymentLaunch beginEnrollment(EnrollmentBegin request);

    /**
     * 등록 창에서 돌아온 요청으로 식별값을 발급받는다. {@link PaymentReturn#attemptRef()}는 등록의 참조 번호다. 업체의 응답에 있는 참조 번호를
     * {@link EnrollmentReport#enrollRef()}로 돌려주며, 요청한 등록과 다르면 모듈이 식별값을 저장하지 않는다. 결과를 알 수 없어 같은
     * {@link PaymentReturn#requestKey()}로 다시 호출되면 같은 식별값을 돌려준다. 업체가 거절하면 예외가 아니라 {@link EnrollmentReport#failed}를 돌려준다.
     */
    EnrollmentReport completeEnrollment(PaymentReturn returned);

    /**
     * 저장한 결제 수단으로 결제한다. 같은 {@link RecurringCharge#requestKey()}로 다시 호출되어도 한 번만 처리한다. 업체가 거절하면 예외가 아니라
     * {@link PaymentReport#failed}를 돌려준다.
     */
    PaymentReport charge(RecurringCharge charge);

    /** 식별값을 폐기한다. 이미 폐기된 값이면 예외 없이 끝낸다. */
    void revoke(StoredCredential credential);
}
