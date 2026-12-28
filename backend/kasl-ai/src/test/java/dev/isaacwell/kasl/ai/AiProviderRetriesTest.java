package dev.isaacwell.kasl.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 공급자 호출의 재시도 규칙: 다시 보내도 되는 실패만 다시 보내고, 시간 초과는 다시 보내지 않는다.
 */
class AiProviderRetriesTest {

    private static AiProviderException createRetryable(Duration retryAfter) {
        return new AiProviderException(AiProviderException.Kind.UNAVAILABLE, "503", true, retryAfter);
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("다시 보내도 되는 실패는 재시도 횟수까지 다시 보내고 공급자가 알린 시간만큼 기다린다")
        void run_retryableThenOk_retriesWithRetryAfter() {
            // Given
            AtomicInteger calls = new AtomicInteger();
            List<Duration> waits = new ArrayList<>();

            // When
            String result = AiProviderRetries.run(2, () -> {
                if (calls.incrementAndGet() < 3) {
                    throw createRetryable(Duration.ofSeconds(3));
                }
                return "ok";
            }, waits::add);

            // Then
            assertThat(List.of(result, String.valueOf(calls.get()), waits.toString())).containsExactly("ok", "3",
                    "[PT3S, PT3S]");
        }

        @Test
        @DisplayName("시간 초과는 다시 보내지 않는다(이미 과금됐을 수 있다)")
        void run_timeout_isNotRetried() {
            // Given
            AtomicInteger calls = new AtomicInteger();

            // When
            AiProviderException failure = catchThrowableOfType(AiProviderException.class, () -> AiProviderRetries.run(
                    2, () -> {
                        calls.incrementAndGet();
                        throw new AiProviderException(AiProviderException.Kind.TIMEOUT, "시간 제한", true, null);
                    }, duration -> {
                    }));

            // Then
            assertThat(List.of(failure.kind()
                    .name(), String.valueOf(calls.get()))).containsExactly("TIMEOUT", "1");
        }

        @Test
        @DisplayName("공급자가 20초보다 오래 기다리라고 하면 다시 보내지 않는다")
        void run_longRetryAfter_isNotRetried() {
            // Given
            AtomicInteger calls = new AtomicInteger();

            // When
            AiProviderException failure = catchThrowableOfType(AiProviderException.class, () -> AiProviderRetries.run(
                    2, () -> {
                        calls.incrementAndGet();
                        throw createRetryable(Duration.ofSeconds(60));
                    }, duration -> {
                    }));

            // Then
            assertThat(List.of(failure.kind()
                    .name(), String.valueOf(calls.get()))).containsExactly("UNAVAILABLE", "1");
        }

        @Test
        @DisplayName("재시도 횟수를 넘기면 마지막 실패를 던진다")
        void run_alwaysFailing_throwsAfterMaxRetries() {
            // Given
            AtomicInteger calls = new AtomicInteger();

            // When
            AiProviderException failure = catchThrowableOfType(AiProviderException.class, () -> AiProviderRetries.run(
                    1, () -> {
                        calls.incrementAndGet();
                        throw new AiProviderException(AiProviderException.Kind.UNAVAILABLE, "연결", true, null);
                    }, duration -> {
                    }));

            // Then
            assertThat(List.of(failure.kind()
                    .name(), String.valueOf(calls.get()))).containsExactly("UNAVAILABLE", "2");
        }

        @Test
        @DisplayName("사용 한도(QUOTA)와 받지 않은 요청은 다시 보내지 않는다")
        void run_quotaOrRejected_isNotRetried() {
            // Given
            AtomicInteger calls = new AtomicInteger();

            // When
            AiProviderException failure = catchThrowableOfType(AiProviderException.class, () -> AiProviderRetries.run(
                    2, () -> {
                        calls.incrementAndGet();
                        throw new AiProviderException(AiProviderException.Kind.QUOTA, "402", true, null);
                    }, duration -> {
                    }));

            // Then
            assertThat(List.of(failure.kind()
                    .name(), String.valueOf(calls.get()))).containsExactly("QUOTA", "1");
        }
    }
}
