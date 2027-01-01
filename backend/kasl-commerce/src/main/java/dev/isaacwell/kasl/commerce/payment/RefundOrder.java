package dev.isaacwell.kasl.commerce.payment;

import java.util.Optional;

/**
 * 업체에 요청할 환급. 모듈이 만든다. 접근자가 추가될 수 있다.
 */
public interface RefundOrder {

    /** 결제 시도의 참조 번호. */
    String attemptRef();

    /** 업체의 결제 번호. 알고 있으면 있다. */
    Optional<String> providerPaymentId();

    /** 결제를 시작한 방법. */
    PaymentOrigin origin();

    /** 환급할 금액(원). */
    long amountWon();

    /** 결제 금액 전부를 환급하는지. */
    boolean whole();

    /**
     * 이 환급을 요청하기 전에 환급할 수 있는 금액(원): 결제한 금액에서 끝난 환급의 합을 뺀 값. 업체가 잔액을 조건으로 하는 환급을 지원하면 함께 보내고, 업체의 잔액과 다르면 환급하지 않고
     * {@link PaymentProviderException.Kind#REJECTED}를 던진다.
     */
    long refundableBeforeWon();

    /** 업체에 보낼 이유. 개인정보가 없다. */
    String reason();

    /** 중복 방지 키. ASCII 64자 이하이고 환급마다 같다. */
    String requestKey();
}
