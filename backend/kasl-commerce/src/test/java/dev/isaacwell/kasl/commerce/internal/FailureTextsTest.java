package dev.isaacwell.kasl.commerce.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import dev.isaacwell.kasl.commerce.payment.PaymentProviderException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.SocketTimeoutException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 업체의 구현이 던진 예외에서 로그와 기록에 남기는 내용. */
class FailureTextsTest {

    private static final String NAME = "김구매";

    private static String logged(Throwable failure) {
        StringWriter text = new StringWriter();
        FailureTexts.loggable(failure)
                .printStackTrace(new PrintWriter(text));
        return text + FailureTexts.of(failure);
    }

    @Test
    @DisplayName("규격의 예외는 종류, 오류 코드, 원인의 종류만 남기고 메시지에 있는 이름을 남기지 않는다")
    void of_providerException_keepsKindAndCodeOnly() {
        // Given
        PaymentProviderException failure = new PaymentProviderException(PaymentProviderException.Kind.REJECTED, NAME
                + " 고객의 카드가 정지됨", "CARD-51", NAME + " 고객님의 카드를 확인해 주세요",
                new IllegalStateException(NAME,
                        new SocketTimeoutException(NAME)));

        // When
        String text = logged(failure);

        // Then
        assertThat(text).contains("REJECTED", "CARD-51", "IllegalStateException", "SocketTimeoutException")
                .doesNotContain(NAME);
    }

    @Test
    @DisplayName("규격에 없는 예외는 종류와 발생한 위치만 남긴다")
    void guard_unexpectedException_dropsMessage() {
        // When
        Throwable failure = catchThrowable(() -> ProviderFailure.guard(() -> {
            throw new IllegalArgumentException("응답을 읽지 못함: " + NAME, new SocketTimeoutException(NAME));
        }));

        // Then
        assertThat(failure).isInstanceOf(ProviderFailure.class)
                .hasNoCause();
        assertThat(logged(failure)).contains("IllegalArgumentException", "FailureTextsTest.java:",
                "SocketTimeoutException")
                .doesNotContain(NAME);
    }

    @Test
    @DisplayName("코드의 형식이 아닌 값은 오류 코드로 남기지 않는다")
    void code_notCodeFormat_isDropped() {
        assertThat(new PaymentProviderException(PaymentProviderException.Kind.REJECTED, "거절", NAME + " 거절", null, null)
                .code()).isNull();
    }
}
