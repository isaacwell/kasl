package dev.isaacwell.kasl.commerce.payment;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 결제창이나 결제 수단의 등록 창에서 돌아온 요청. 모듈이 만든다. 접근자가 추가될 수 있다.
 */
public interface PaymentReturn {

    /** 결제 시도의 참조 번호. 결제 수단의 등록이면 등록의 참조 번호다. */
    String attemptRef();

    /**
     * 결제할 금액(원). 복귀 값에 있는 금액이 이 값과 다르면 확정하지 않는다.
     *
     * <p>
     * 결제 수단의 등록 창에서 돌아온 요청이면 {@link EnrollmentBegin#amountWon()}과 같은 값이다. 등록은 대금을 확정하지 않으므로 이 금액의 결제를 요청하지 않는다. 결제는 모듈이
     * {@link RecurringPaymentProvider#charge}로 따로 요청한다.
     */
    long amountWon();

    /** 중복 방지 키. ASCII 64자 이하이고 시도마다 같다. */
    String requestKey();

    /** 복귀 요청의 쿼리와 폼의 값. 업체가 보낸 그대로라 믿을 수 없는 값이다. */
    Map<String, List<String>> parameters();

    /** 이름이 하나뿐인 값. 없거나 같은 이름이 둘 이상이면 {@code null}이다. */
    default @Nullable String parameter(String name) {
        List<String> values = parameters().get(name);
        return values == null || values.size() != 1 ? null : values.getFirst();
    }
}
