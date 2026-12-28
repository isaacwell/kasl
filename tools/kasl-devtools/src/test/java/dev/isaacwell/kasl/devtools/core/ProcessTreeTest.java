package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProcessTreeTest {

    @Nested
    @DisplayName("kill 테스트")
    class KillTest {

        @Test
        @DisplayName("하위 프로세스까지 한 번에 끄는 OS의 방법(Windows의 taskkill /T)을 맨 위 pid로 먼저 부르고, 남은 것은 하나씩 끈다")
        void kill_treeKill_calledWithRootThenAllStopped(@TempDir Path dir) throws Exception {
            // Given
            Path pidFile = dir.resolve("child.pid");
            Process root = new ProcessBuilder(Helper.command("tree", pidFile.toString(), "60")).start();
            long deadline = System.nanoTime() + Duration.ofSeconds(30)
                    .toNanos();
            while (!Files.exists(pidFile) && System.nanoTime() < deadline) {
                Thread.sleep(50);
            }
            ProcessHandle child = ProcessHandle.of(Long.parseLong(Files.readString(pidFile)
                    .trim()))
                    .orElseThrow();
            List<Long> treeKilled = new ArrayList<>();

            // When
            boolean stopped = ProcessTree.kill(root.toHandle(), Duration.ofSeconds(10), treeKilled::add);
            // Windows는 끝났다고 알린 직후에도 Process.isAlive()가 잠깐 true일 수 있다
            root.waitFor(5, TimeUnit.SECONDS);

            // Then
            assertThat(List.of(stopped, treeKilled, root.isAlive(), child.isAlive()))
                    .containsExactly(true, List.of(root.pid()), false, false);
        }
    }
}
