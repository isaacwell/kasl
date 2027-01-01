package dev.isaacwell.kasl.commerce.payment;

import dev.isaacwell.kasl.commerce.CycleUnit;
import java.net.URI;
import java.util.Locale;
import java.util.Set;

/**
 * 시작할 결제 수단의 등록. 모듈이 만든다. 접근자가 추가될 수 있다.
 *
 * <p>
 * 상품 이름, 금액, 주기는 등록 창에 표시할 수 있는 구현({@link PaymentCapability#ENROLLMENT_SHOWS_TERMS})만 사용한다.
 */
public interface EnrollmentBegin {

    /** 등록의 참조 번호. 대문자와 숫자 24자다. */
    String enrollRef();

    /** 상품 이름. */
    String title();

    /** 한 회차의 금액(원). */
    long amountWon();

    /** 주기의 단위. */
    CycleUnit cycleUnit();

    /** 주기의 개수. */
    int cycleCount();

    /** 등록 창이 끝나면 돌아올 주소. */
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
