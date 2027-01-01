package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.CycleUnit;
import dev.isaacwell.kasl.commerce.payment.EnrollmentBegin;
import dev.isaacwell.kasl.commerce.payment.PaymentBuyer;
import dev.isaacwell.kasl.commerce.payment.PaymentMethodKind;
import dev.isaacwell.kasl.commerce.payment.PaymentReturn;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** 등록 창의 요청으로 업체 구현에 넘기는 값. 로그에 구매자의 정보와 주소의 토큰이 남지 않게 문자열로는 참조 번호만 표시한다. */
final class EnrollmentValues {

    private EnrollmentValues() {
    }

    /** 돌아온 요청. 요청 키는 등록마다 하나라 다시 호출해도 같은 식별값을 받는다. */
    static PaymentReturn returned(String enrollRef, long amountWon, Map<String, List<String>> parameters) {
        return new Returned(enrollRef, amountWon, "enroll-" + enrollRef, Map.copyOf(parameters));
    }

    record Begin(String enrollRef, String title, long amountWon, CycleUnit cycleUnit, int cycleCount, URI returnUrl,
            URI cancelUrl, Locale locale, Set<PaymentMethodKind> methods,
            PaymentBuyer buyer) implements EnrollmentBegin {

        @Override
        public String toString() {
            return "EnrollmentBegin[" + enrollRef + "]";
        }
    }

    private record Returned(String attemptRef, long amountWon, String requestKey,
            Map<String, List<String>> parameters) implements PaymentReturn {

        @Override
        public String toString() {
            return "PaymentReturn[" + attemptRef + "]";
        }
    }
}
