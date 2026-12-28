package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ContainerStartsTest {

    /** 셰이딩된 HttpCore 5의 예외를 흉내 낸다. 판별은 패키지가 아니라 단순 이름으로 한다. */
    static final class NoHttpResponseException extends IOException {

        private static final long serialVersionUID = 1L;

        NoHttpResponseException(String message) {
            super(message);
        }
    }

    /** 셰이딩된 HttpCore 5의 예외를 흉내 낸다. */
    static final class ConnectionClosedException extends IOException {

        private static final long serialVersionUID = 1L;

        ConnectionClosedException(String message) {
            super(message);
        }
    }

    @Nested
    @DisplayName("isConnectionDrop 테스트")
    class IsConnectionDropTest {

        @Test
        @DisplayName("원인 사슬 깊은 곳에 응답 없음 예외가 있으면 다시 할 실패로 본다")
        void isConnectionDrop_noHttpResponseDeepInChain_returnsTrue() {
            // Given: 실제 실패와 같은 모양의 사슬
            Throwable failure = new IllegalStateException("Container startup failed",
                    new RuntimeException("Retry limit hit with exception",
                            new IllegalStateException("Could not create/start container", new RuntimeException(
                                    new NoHttpResponseException("localhost:2375 failed to respond")))));

            // When
            boolean drop = ContainerStarts.isConnectionDrop(failure);

            // Then
            assertThat(drop).isTrue();
        }

        @Test
        @DisplayName("연결이 닫힘 예외도 다시 할 실패로 본다")
        void isConnectionDrop_connectionClosed_returnsTrue() {
            // Given
            Throwable failure = new RuntimeException(new ConnectionClosedException("Connection closed by peer"));

            // When
            boolean drop = ContainerStarts.isConnectionDrop(failure);

            // Then
            assertThat(drop).isTrue();
        }

        @Test
        @DisplayName("대기 시간 초과처럼 연결과 관계없는 실패는 다시 하지 않는다")
        void isConnectionDrop_timeout_returnsFalse() {
            // Given
            Throwable failure = new IllegalStateException("Container startup failed",
                    new RuntimeException("Timed out waiting for container port to open", new TimeoutException()));

            // When
            boolean drop = ContainerStarts.isConnectionDrop(failure);

            // Then
            assertThat(drop).isFalse();
        }

        @Test
        @DisplayName("메시지에만 이름이 나오고 예외 종류가 다르면 다시 하지 않는다")
        void isConnectionDrop_nameOnlyInMessage_returnsFalse() {
            // Given
            Throwable failure = new RuntimeException("NoHttpResponseException", new IOException("No such image"));

            // When
            boolean drop = ContainerStarts.isConnectionDrop(failure);

            // Then
            assertThat(drop).isFalse();
        }

        @Test
        @DisplayName("원인 사슬이 돌아도 끝난다")
        void isConnectionDrop_cyclicChain_returnsFalse() {
            // Given
            RuntimeException first = new RuntimeException("first");
            RuntimeException second = new RuntimeException("second", first);
            first.initCause(second);

            // When
            boolean drop = ContainerStarts.isConnectionDrop(first);

            // Then
            assertThat(drop).isFalse();
        }
    }
}
