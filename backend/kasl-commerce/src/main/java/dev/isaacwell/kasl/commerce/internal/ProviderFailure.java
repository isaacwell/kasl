package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.payment.PaymentProviderException;
import java.io.Serial;
import java.util.function.Supplier;

/**
 * 결제대행 업체의 구현이 던진 예상하지 못한 예외. 예외의 메시지에는 업체의 응답에 있는 구매자의 이름처럼 형식으로 찾아 가릴 수 없는 개인정보가 있을 수 있으므로, 메시지는 버리고 예외의 종류와 발생한 위치만
 * 남긴다.
 */
public final class ProviderFailure extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private static final int MAX_CAUSES = 5;

    private ProviderFailure(String text) {
        super(text);
    }

    /**
     * 업체의 구현을 호출한다. 규격에서 정한 예외는 그대로 던지고, 그 밖의 예외는 메시지를 버린 {@link ProviderFailure}로 던진다.
     *
     * @param request
     *            업체의 구현을 호출하는 일
     */
    public static <T> T guard(Supplier<T> request) {
        try {
            return request.get();
        } catch (PaymentProviderException e) {
            throw e;
        } catch (RuntimeException e) {
            StackTraceElement[] trace = e.getStackTrace();
            String at = trace.length == 0
                    ? ""
                    : " (" + trace[0].getFileName() + ":" + trace[0].getLineNumber() + ")";
            throw new ProviderFailure("결제대행 업체 구현의 예외 " + e.getClass()
                    .getSimpleName() + at + causes(e));
        }
    }

    /** 원인이 된 예외의 종류. 시간 초과와 연결 실패를 구분할 수 있게 한다. */
    static String causes(Throwable failure) {
        StringBuilder names = new StringBuilder();
        Throwable cause = failure.getCause();
        for (int i = 0; cause != null && i < MAX_CAUSES; i++) {
            names.append(i == 0 ? ", 원인 " : " < ")
                    .append(cause.getClass()
                            .getSimpleName());
            cause = cause.getCause();
        }
        return names.toString();
    }
}
