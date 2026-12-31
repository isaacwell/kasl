package dev.isaacwell.kasl.legal;

import java.util.Optional;
import java.util.Set;

/**
 * 설정 파일의 판매 선언({@code kasl.legal.sales})을 사이트의 코드가 조회하는 자리. 상품의 종류에 따라 화면이나 검사를 나눌 때 설정 값을 직접 읽어 해석하지 않고 이 빈을 주입받는다.
 *
 * <p>
 * 팔지 않는 사이트에도 있는 빈이다. 값은 앱이 도는 동안 바뀌지 않는다.
 */
public interface SalesLookup {

    /** 파는 것의 종류. 팔지 않으면 비어 있다({@link SalesKind#NONE}은 들어 있지 않다). */
    Set<SalesKind> kinds();

    /** 주문할 수 있는 사람. 팔지 않으면 비어 있다. */
    Optional<SalesBuyers> buyers();

    /** 정기 결제와 해지한 뒤의 동작. 팔지 않으면 {@link RecurringPayment#NONE}이다. */
    RecurringPayment recurring();

    /** 물건이나 유료 서비스를 파는지. */
    default boolean sells() {
        return !kinds().isEmpty();
    }

    /** 판매하는 종류로 선언했는지. */
    default boolean sells(SalesKind kind) {
        return kinds().contains(kind);
    }
}
