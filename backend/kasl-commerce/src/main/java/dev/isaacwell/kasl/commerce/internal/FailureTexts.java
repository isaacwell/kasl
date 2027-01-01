package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.payment.PaymentProviderException;
import dev.isaacwell.kasl.core.ApiException;
import java.io.Serial;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * DB와 관리자 화면에 남기는 실패의 이유. 예외의 종류와 메시지의 첫 줄만 사용하고 개인정보로 보이는 값을 가린다(DB 오류의 둘째 줄부터는 행의 값이 있을 수 있다). 이름은 형식으로 찾을 수 없으므로,
 * 결제대행 업체의 구현이 던진 예외는 메시지를 사용하지 않고 종류와 업체의 오류 코드만 남긴다.
 */
public final class FailureTexts {

    /** 저장하는 최대 글자 수. */
    public static final int MAX_LENGTH = 200;

    private static final Pattern EMAIL = Pattern.compile("[^\\s@\"']+@[^\\s@\"']+");

    private static final Pattern NUMBER = Pattern.compile("\\d[\\d-]{6,}\\d");

    private static final Pattern QUOTED = Pattern.compile("\\([^)]*\\)=\\([^)]*\\)");

    private static final int MAX_CAUSES = 5;

    private FailureTexts() {
    }

    /** 예외를 설명하는 글. */
    public static String of(Throwable failure) {
        if (failure instanceof ApiException api) {
            return shortened(api.code() + " (" + api.messageKey() + ")");
        }
        if (failure instanceof ProviderFailure provider) {
            return shortened(String.valueOf(provider.getMessage()));
        }
        if (failure instanceof PaymentProviderException provider) {
            String code = provider.code();
            return shortened(
                    "결제대행 업체의 응답 " + provider.kind() + (code == null ? "" : ", 오류 코드 " + code) + ProviderFailure
                            .causes(provider));
        }
        String message = firstLine(failure.getMessage());
        String type = failure.getClass()
                .getSimpleName();
        return shortened(message == null ? type : type + ": " + message);
    }

    /**
     * 로그에 남길 예외. 발생한 위치와 원인은 그대로이고 글에서 개인정보로 보이는 값만 가린다: 사이트의 처리가 던진 예외의 글에는 구매자의 값이 있을 수 있다.
     *
     * @param failure
     *            실패의 원인
     */
    public static Throwable loggable(Throwable failure) {
        return loggable(failure, MAX_CAUSES);
    }

    private static Throwable loggable(Throwable failure, int causes) {
        // 업체 예외의 원인에는 응답의 내용이 있을 수 있다. 종류는 글에 있다
        Throwable cause = failure instanceof PaymentProviderException ? null : failure.getCause();
        return new Masked(of(failure), cause == null || causes == 0 ? null : loggable(cause, causes - 1), failure
                .getStackTrace());
    }

    private static @Nullable String firstLine(@Nullable String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        String line = message.strip()
                .lines()
                .findFirst()
                .orElse("");
        line = EMAIL.matcher(line)
                .replaceAll("***");
        line = NUMBER.matcher(line)
                .replaceAll("***");
        return QUOTED.matcher(line)
                .replaceAll("***");
    }

    private static String shortened(String text) {
        return text.length() <= MAX_LENGTH ? text : text.substring(0, MAX_LENGTH);
    }

    /** 글을 가린 예외의 사본. */
    private static final class Masked extends RuntimeException {

        @Serial
        private static final long serialVersionUID = 1L;

        Masked(String text, @Nullable Throwable cause, StackTraceElement[] trace) {
            super(text, cause);
            setStackTrace(trace);
        }
    }
}
