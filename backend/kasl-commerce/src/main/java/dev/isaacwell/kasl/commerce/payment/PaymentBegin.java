package dev.isaacwell.kasl.commerce.payment;

import java.net.URI;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * 시작할 결제. 모듈이 만든다. 접근자가 추가될 수 있다.
 *
 * <p>
 * 전자상거래법 제8조 제2항에 따라 결제창이 상품 이름, 금액, 용역의 제공 기간을 구매자에게 표시하도록 업체에 전달한다.
 */
public interface PaymentBegin {

    /** 결제 시도의 참조 번호. 업체에 주문 번호로 보낸다. 대문자와 숫자 24자다. */
    String attemptRef();

    /** 금액(원). */
    long amountWon();

    /** 상품 이름("상품 이름 외 n건"). 업체의 길이 제한에 맞춰 뒤를 생략할 수 있다. */
    String title();

    /** 용역의 제공 기간. 있으면 결제창에 표시되도록 업체에 전달한다. */
    Optional<String> servicePeriod();

    /** 결제창이 끝나면 돌아올 주소. GET과 POST를 모두 받는다. */
    URI returnUrl();

    /** 구매자가 취소하거나 실패하면 돌아올 주소. */
    URI cancelUrl();

    /** 구매자의 언어. */
    Locale locale();

    /** 허용하는 결제 수단. */
    Set<PaymentMethodKind> methods();

    /** 구매자. */
    PaymentBuyer buyer();
}
