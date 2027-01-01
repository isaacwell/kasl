package dev.isaacwell.kasl.commerce.internal;

import java.util.Locale;
import java.util.function.Supplier;

/**
 * 구매자가 주문을 확인한 뒤 결제창이나 결제 수단의 등록 창으로 이동시키는 일. 일회성 결제와 정기 결제의 등록이 각각 구현한다.
 */
public interface CheckoutStarter {

    /** 그 주문의 결제를 담당하는지. */
    boolean supports(StoredOrder order);

    /**
     * 결제를 시작할 수 있는지 검사한다(업체의 최소 금액 등). 시작할 수 없으면 이유를 알리고 거부한다. 아직 아무것도 기록하지 않았고, 사이트의 확인을 호출하기 전이다.
     */
    void requireStartable(StoredOrder order);

    /**
     * 결제 시도(또는 등록)를 만든다. 주문 행을 잠근 트랜잭션에서 호출하고, 이 안에서 업체를 호출하지 않는다.
     *
     * @param order
     *            잠근 주문. 확인 전이고 결과를 확인하는 중인 시도가 없다
     * @param locale
     *            구매자의 언어
     * @return 커밋한 뒤에 실행할 일: 업체에 시작을 요청하고 구매자가 이동할 주소(이 사이트의 경로)를 돌려준다. 업체가 거부하면 시도를 닫고 {@code CommerceErrors}의 예외를 던진다
     */
    Supplier<String> open(StoredOrder order, Locale locale);
}
