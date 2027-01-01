package dev.isaacwell.kasl.commerce.payment;

import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 업체의 처리가 끝나지 않았거나 거절되었다. 메시지에 비밀 값, 구매자의 정보, 응답의 본문을 넣지 않는다.
 *
 * <p>
 * 모듈은 이 예외의 메시지와 원인의 메시지를 로그와 기록에 남기지 않는다: 업체의 응답에 있던 구매자의 이름은 형식으로 찾아 가릴 수 없다. 로그와 관리자 화면에는 종류, 오류
 * 코드({@link #code()}), 원인 예외의 종류만 남으므로, 업체가 오류 코드를 응답하면 반드시 지정한다.
 */
public final class PaymentProviderException extends RuntimeException {

    /** 종류. 값이 추가될 수 있다. */
    public enum Kind {

        /** 업체가 처리했는지 알 수 없다(시간 초과, 연결 끊김). 모듈은 다시 요청하지 않고 조회로 확인한다. */
        UNKNOWN_RESULT,

        /**
         * 업체가 거절했다. 결과 값으로 거절을 표현할 수 없는 메소드({@link PaymentProvider#begin},
         * {@link RecurringPaymentProvider#beginEnrollment}, {@link PaymentProvider#refund},
         * {@link RecurringPaymentProvider#revoke})에서만 던진다. 결제와 등록을 거절한 결과는 {@link PaymentReport#failed}와
         * {@link EnrollmentReport#failed}로 돌려준다.
         */
        REJECTED,

        /** 요청이 업체의 조건에 맞지 않는다(최소 금액 미만 등). 업체에 보내기 전에 확인할 수 있으면 보내지 않고 던진다. */
        INVALID_REQUEST,

        /** 업체에 요청이 도달하지 않았다. 처리되지 않은 것이 확실할 때만 사용한다. */
        UNAVAILABLE
    }

    private static final long serialVersionUID = 1L;

    private static final Pattern CODE = Pattern.compile("[A-Za-z0-9_.:-]{1,60}");

    private final Kind kind;

    private final @Nullable String code;

    private final @Nullable String buyerText;

    /**
     * 구매자에게 표시할 설명이 없는 예외.
     *
     * @param kind
     *            종류
     * @param message
     *            구현을 개발할 때 확인할 설명. 모듈은 남기지 않는다
     * @param cause
     *            원인
     */
    public PaymentProviderException(Kind kind, String message, @Nullable Throwable cause) {
        this(kind, message, null, null, cause);
    }

    /**
     * 업체의 오류 코드나 구매자에게 표시할 설명이 있는 예외.
     *
     * @param kind
     *            종류
     * @param message
     *            구현을 개발할 때 확인할 설명. 모듈은 남기지 않는다
     * @param code
     *            업체가 응답한 오류 코드. 로그와 관리자 화면에 남는다. 영문자, 숫자, {@code _ . : -}만 60자까지이고, 형식이 다르면 코드가 아닌 값일 수 있어 남기지 않는다
     * @param buyerText
     *            업체가 구매자에게 표시하라고 준 설명. 일반 텍스트로 표시한다
     * @param cause
     *            원인
     */
    public PaymentProviderException(Kind kind, String message, @Nullable String code, @Nullable String buyerText,
            @Nullable Throwable cause) {
        super(message, cause);
        this.kind = kind;
        this.code = code != null && CODE.matcher(code)
                .matches() ? code : null;
        this.buyerText = PaymentFailure.shortened(buyerText);
    }

    /** 종류. */
    public Kind kind() {
        return kind;
    }

    /** 업체의 오류 코드. */
    public @Nullable String code() {
        return code;
    }

    /** 구매자에게 표시할 수 있는 설명. */
    public @Nullable String buyerText() {
        return buyerText;
    }
}
