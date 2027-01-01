package dev.isaacwell.kasl.commerce.payment;

import java.time.Duration;
import java.util.Optional;
import java.util.Set;

/**
 * 결제대행 업체 하나의 구현. 빈으로 등록하고 설정의 {@code kasl.commerce.payment.provider}에 {@link #key()}를 지정하면 새 결제에 사용한다. 설정에 지정하지 않은 구현은
 * 자기 이름으로 저장된 결제의 조회와 환급에만 호출된다.
 */
public interface PaymentProvider {

    /** {@link #callTimeout()}의 상한. 모듈은 이보다 긴 시간 동안 끝나지 않은 처리를 중단된 것으로 보고 다른 곳에서 이어서 처리한다. */
    Duration MAX_CALL_TIMEOUT = Duration.ofMinutes(2);

    /** 구현의 이름. 소문자, 숫자, 하이픈 30자 이하이고 {@code none}과 {@code manual}은 사용할 수 없다. 결제 기록에 저장되므로 정한 뒤에는 변경하지 않는다. */
    String key();

    /** 제공하는 기능. */
    Set<PaymentCapability> capabilities();

    /**
     * {@link #begin}부터 이 시간이 지나면 그 시도로 대금이 새로 확정될 수 없는 시간. 모듈은 이 시간이 지난 뒤의 조회에서 결제가 없음을 확인해야 시도를 닫으므로, 짧게 선언하면 구매자가 결제한
     * 대금을 찾지 못한다. 그래서 기본값이 없다.
     *
     * <p>
     * 결제창에서 돌아온 뒤에 확정되는 구현은 결제창의 유효 시간, 인증의 유효 시간, 확정 요청의 제한 시간을 더한 값을 선언한다. 이 시간이 지나서 돌아온 요청은 모듈이 확정하지 않는다.
     */
    Duration settlementWindow();

    /**
     * 메소드 하나의 호출이 끝나는 가장 긴 시간. {@link #MAX_CALL_TIMEOUT} 이하여야 하고, 다르면 앱이 시작하지 않는다.
     *
     * <p>
     * 연결, 요청, 응답의 제한 시간과 구현이 스스로 반복하는 요청까지 더한 값이고, 구현은 이 시간 안에 반드시 결과를 돌려주거나 예외를 던져야 한다. 이 시간보다 오래 걸리면 모듈이 같은 결제나 환급을
     * 동시에 두 번 요청할 수 있다. 실제로 지켜지는 시간을 선언해야 하므로 기본값이 없다.
     */
    Duration callTimeout();

    /**
     * 결제창으로 가는 방법을 만든다. 트랜잭션 밖에서 호출된다.
     *
     * <p>
     * 구매자가 연결 주소를 열 때 호출하며, 새로 고치면 같은 참조 번호로 다시 호출될 수 있다. 다시 호출해도 결제나 등록이 하나만 만들어져야 한다.
     */
    PaymentLaunch begin(PaymentBegin request);

    /**
     * 결제창에서 돌아온 요청으로 결제를 확정한다. 같은 {@link PaymentReturn#requestKey()}로 다시 호출되어도 한 번만 처리한다. 업체가 거절하면 예외가 아니라
     * {@link PaymentReport#failed}를 돌려준다.
     */
    PaymentReport complete(PaymentReturn returned);

    /** 업체가 알고 있는 현재 상태를 조회한다. 모듈이 결제의 결과를 정하는 기준이다. */
    PaymentReport inquire(PaymentInquiry inquiry);

    /**
     * 전액이나 일부를 환급한다. 같은 {@link RefundOrder#requestKey()}로 다시 호출되어도 한 번만 처리한다.
     *
     * <p>
     * 모듈은 응답을 받지 못한 환급을 조회한 뒤, 처리되지 않았으면 같은 요청 키로 다시 요청한다. 업체의 조회에 환급이 늦게 반영되면 이미 처리한 환급을 다시 요청할 수 있으므로, 이 조건을 지키지 않는
     * 구현은 두 번 환급한다. 업체가 같은 키의 요청을 한 번만 처리하는 것을 보장하지 않으면, 구현이 이 요청 키의 환급이 있는지 업체에 조회해 확인한 뒤에 요청해야 한다. 확인할 수 없으면 요청하지 않고
     * {@link PaymentProviderException.Kind#UNKNOWN_RESULT}를 던진다.
     */
    RefundReport refund(RefundOrder order);

    /** 결제할 수 있는 최소 금액(원). 이보다 작은 주문은 모듈이 결제를 시작하지 않고 이유를 표시한다. */
    default long minimumAmountWon() {
        return 1;
    }

    /**
     * 복귀 요청의 값에서 업체의 결제 번호를 읽는다. 업체를 호출하지 않는다. {@link PaymentCapability#INQUIRE_BY_ATTEMPT_REF}를 선언하지 않은 구현은 반드시 값을
     * 돌려줘야 한다: 확정의 응답을 받지 못해도 이 번호로 조회한다.
     */
    default Optional<String> providerPaymentId(PaymentReturn returned) {
        return Optional.empty();
    }

    /**
     * 복귀 요청의 값에서 실패나 구매자의 취소를 읽는다. 업체를 호출하지 않는다. 값이 있으면 모듈은 {@link #complete}를 호출하지 않는다. 결제 수단의 등록 창에서 돌아온 요청에도 호출된다.
     */
    default Optional<ReturnedFailure> returnedFailure(PaymentReturn returned) {
        return Optional.empty();
    }

    /** 결제에 필요해 업체에 넘기는 구매자의 항목. 개인정보 처리방침에 기재된다. */
    default Set<BuyerField> buyerFields() {
        return Set.of();
    }

    /** 연결 페이지에 필요한 스크립트와 출처. {@link PaymentLaunch#redirect}만 사용하는 구현은 비워 둔다. */
    default Optional<PaymentBridge> bridge() {
        return Optional.empty();
    }
}
