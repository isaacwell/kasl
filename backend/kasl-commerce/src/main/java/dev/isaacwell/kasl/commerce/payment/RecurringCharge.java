package dev.isaacwell.kasl.commerce.payment;

import java.util.Optional;

/**
 * 저장한 결제 수단으로 요청할 결제. 모듈이 만든다. 접근자가 추가될 수 있다.
 */
public interface RecurringCharge {

    /** 결제 시도의 참조 번호. */
    String attemptRef();

    /** 금액(원). */
    long amountWon();

    /** 상품 이름. */
    String title();

    /** 용역의 제공 기간. */
    Optional<String> servicePeriod();

    /** 중복 방지 키. ASCII 64자 이하이고 시도마다 같다. */
    String requestKey();

    /** 결제 수단의 식별값. */
    StoredCredential credential();

    /** 구매자. */
    PaymentBuyer buyer();
}
