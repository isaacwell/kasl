package dev.isaacwell.kasl.db;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.EngineConnection;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslPostgres.CommandResult;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 엔진 API를 오래 쓰지 않은 뒤의 컨테이너 명령({@link EngineConnection}). Podman의 API 서비스는 쉬는 keep-alive 연결을 약 10초 뒤 닫는다. docker-java는 그
 * 연결을 확인 없이 다시 쓰므로, 컨테이너 안 명령을 만드는 POST가 {@code NoHttpResponseException} 등으로 실패할 수 있다. {@link EngineConnection}이 이 실패를
 * 막는지 본다.
 */
class EngineConnectionIdleTest {

    /** Podman이 쉬는 연결을 닫는 시간(약 10초)보다 길게. */
    private static final Duration IDLE = Duration.ofSeconds(12);

    @Nested
    @DisplayName("exec 테스트")
    class ExecTest {

        @Test
        @DisplayName("엔진 API를 12초 쓰지 않은 뒤에도 컨테이너 안의 명령이 연결 끊김 없이 돈다")
        void exec_afterIdle_runs() throws InterruptedException {
            // Given
            KaslPostgres postgres = KaslPostgres.shared();
            postgres.exec("true");
            Thread.sleep(IDLE);

            // When
            CommandResult result = postgres.exec("echo", "ok");

            // Then
            assertThat(result.stdout()
                    .strip()).isEqualTo("ok");
        }
    }
}
