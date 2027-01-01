package dev.isaacwell.kasl.commerce.payment;

import java.util.Optional;

/**
 * 구현이 {@link PaymentProvider#buyerFields()}로 선언한 구매자의 항목. 선언하지 않은 항목은 비어 있다. 이름과 전화번호는 선언했어도 구매자에게서 받지 않았으면 비어 있고, 구현은
 * 그 경우에도 동작해야 한다. 모듈이 만든다. 접근자가 추가될 수 있다.
 */
public interface PaymentBuyer {

    /** 이름. */
    Optional<String> name();

    /** 전자우편주소. */
    Optional<String> email();

    /** 전화번호. */
    Optional<String> phone();
}
