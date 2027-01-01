package dev.isaacwell.kasl.commerce.payment;

import java.util.Optional;

/**
 * 조회할 결제. 모듈이 만든다. 접근자가 추가될 수 있다.
 */
public interface PaymentInquiry {

    /** 결제 시도의 참조 번호. */
    String attemptRef();

    /** 업체의 결제 번호. 알고 있으면 있다. */
    Optional<String> providerPaymentId();

    /** 결제를 시작한 방법. */
    PaymentOrigin origin();
}
