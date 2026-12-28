package dev.isaacwell.kasl.repotools.dependencylocks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.DevToolException;

class SingleUseDaemonsTest {

    /** Gradle 데몬이 쓰는 기록 파일({@code GRADLE_USER_HOME/daemon/<버전>/daemon-<pid>.out.log})을 만든다. */
    private static void createDaemonLog(Path home, long pid, Instant modified) throws IOException {
        Path log = home.resolve("daemon/9.9.2/daemon-" + pid + ".out.log");
        Files.createDirectories(log.getParent());
        Files.writeString(log, "log");
        Files.setLastModifiedTime(log, FileTime.from(modified));
    }

    @Nested
    @DisplayName("recorded 테스트")
    class RecordedTest {

        @Test
        @DisplayName("데몬 기록 파일 이름에서 pid를, 파일의 마지막 수정 시각을 함께 읽고 다른 파일(registry.bin)은 넘긴다")
        void recorded_daemonLogAndRegistry_readsPidOnly(@TempDir Path home) throws IOException {
            // Given
            Instant modified = Instant.parse("2026-12-16T11:00:00Z");
            createDaemonLog(home, 1234, modified);
            Files.writeString(home.resolve("daemon/9.9.2/registry.bin"), "");

            // When
            List<SingleUseDaemons.Daemon> daemons = SingleUseDaemons.recorded(home);

            // Then
            assertThat(daemons).containsExactly(new SingleUseDaemons.Daemon(1234, modified));
        }

        @Test
        @DisplayName("빌드가 클라이언트 안에서 돌아 daemon 폴더가 없으면 기다릴 데몬이 없다")
        void recorded_noDaemonDir_isEmpty(@TempDir Path home) {
            // When
            List<SingleUseDaemons.Daemon> daemons = SingleUseDaemons.recorded(home);

            // Then
            assertThat(daemons).isEmpty();
        }
    }

    @Nested
    @DisplayName("startedBy 테스트")
    class StartedByTest {

        private static final Instant LOG = Instant.parse("2026-12-16T11:00:00Z");

        @Test
        @DisplayName("기록 파일을 마지막으로 고치기 전에 시작한 프로세스는 그 데몬이다")
        void startedBy_startedBeforeLog_isDaemon() {
            // When
            boolean daemon = SingleUseDaemons.startedBy(Optional.of(LOG.minusSeconds(60)), LOG);

            // Then
            assertThat(daemon).isTrue();
        }

        @Test
        @DisplayName("기록 파일보다 뒤에 시작한 프로세스는 데몬이 끝난 뒤 같은 pid를 받은 다른 프로세스다")
        void startedBy_startedAfterLog_isNotDaemon() {
            // When
            boolean daemon = SingleUseDaemons.startedBy(Optional.of(LOG.plusSeconds(1)), LOG);

            // Then
            assertThat(daemon).isFalse();
        }

        @Test
        @DisplayName("시작 시각을 모르면 데몬으로 본다(지우다 실패하는 대신 기다린다)")
        void startedBy_unknownStart_isDaemon() {
            // When
            boolean daemon = SingleUseDaemons.startedBy(Optional.empty(), LOG);

            // Then
            assertThat(daemon).isTrue();
        }
    }

    @Nested
    @DisplayName("awaitExit 테스트")
    class AwaitExitTest {

        @Test
        @DisplayName("기록한 데몬 프로세스가 끝날 때까지 기다린 뒤 돌아온다")
        void awaitExit_runningDaemon_returnsAfterExit(@TempDir Path home) throws IOException {
            // Given
            String java = ProcessHandle.current()
                    .info()
                    .command()
                    .orElseThrow();
            Process child = new ProcessBuilder(List.of(java, "-version")).redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start();
            createDaemonLog(home, child.pid(), Instant.now()
                    .plusSeconds(60));

            // When
            SingleUseDaemons.awaitExit(home, Duration.ofMinutes(1));

            // Then
            assertThat(child.isAlive()).isFalse();
        }

        @Test
        @DisplayName("데몬이 시간 안에 끝나지 않으면 그 pid를 알리며 실패한다(캐시를 지우지 않는다)")
        void awaitExit_daemonNotEnding_failsWithPid(@TempDir Path home, @TempDir Path source) throws IOException {
            // Given: 1분 동안 끝나지 않는 프로세스를 기록 파일을 쓴 데몬으로 둔다
            Path sleep = source.resolve("Sleep.java");
            Files.writeString(sleep, """
                    class Sleep {
                        public static void main(String[] args) throws Exception {
                            Thread.sleep(60_000);
                        }
                    }
                    """);
            String java = ProcessHandle.current()
                    .info()
                    .command()
                    .orElseThrow();
            Process child = new ProcessBuilder(List.of(java, sleep.toString())).redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start();
            try {
                createDaemonLog(home, child.pid(), Instant.now()
                        .plusSeconds(60));

                // When, Then
                assertThatThrownBy(() -> SingleUseDaemons.awaitExit(home, Duration.ofMillis(200)))
                        .isInstanceOf(DevToolException.class)
                        .hasMessageContaining("pid " + child.pid());
            } finally {
                child.destroyForcibly();
            }
        }

        @Test
        @DisplayName("데몬이 끝난 뒤 같은 pid를 받은 프로세스는 기다리지 않는다")
        void awaitExit_reusedPid_returnsImmediately(@TempDir Path home) throws IOException {
            // Given: 이 JVM이 기록 파일보다 뒤에 시작한 것으로 둔다
            createDaemonLog(home, ProcessHandle.current()
                    .pid(), Instant.EPOCH);

            // When, Then: 끝나지 않는 프로세스지만 1ms 안에 돌아온다(기다렸다면 실패)
            SingleUseDaemons.awaitExit(home, Duration.ofMillis(1));
        }
    }
}
