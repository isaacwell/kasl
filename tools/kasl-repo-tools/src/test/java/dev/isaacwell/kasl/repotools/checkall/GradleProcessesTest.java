package dev.isaacwell.kasl.repotools.checkall;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class GradleProcessesTest {

    private static final long GIB = 1024L * 1024 * 1024;

    @Test
    @DisplayName("Gradle 데몬과 worker를 명령줄로 세고 메모리를 더한다(다른 프로세스는 세지 않는다)")
    void line_daemonsAndWorkers_areCountedWithMemory() {
        // Given
        List<GradleProcesses.Seen> seen = List.of(
                new GradleProcesses.Seen("java -Xmx3g -cp gradle.jar " + GradleProcesses.DAEMON_MAIN + " 9.9.2",
                        2 * GIB),
                new GradleProcesses.Seen(
                        "java worker.org.gradle.process.internal.worker.GradleWorkerMain 'Gradle Worker Daemon 3'",
                        GIB / 2),
                new GradleProcesses.Seen(
                        "java worker.org.gradle.process.internal.worker.GradleWorkerMain 'Gradle Worker Daemon 4'",
                        GIB / 2),
                new GradleProcesses.Seen("java -jar app.jar", 5 * GIB));

        // When
        String line = GradleProcesses.line(seen);

        // Then
        assertThat(line).isEqualTo(
                "   실행 중인 Gradle 데몬 1개·worker(Gradle Worker Daemon) 2개(이 PC 전체, 다른 프로젝트 포함, 메모리 3.0GB. 판정에는 쓰지 않습니다)");
    }

    @Test
    @DisplayName("메모리를 읽지 못한 OS면 그렇다고 적고, 없으면 0개로 적는다")
    void line_unknownMemoryOrNone_saysSo() {
        // When
        String unknown = GradleProcesses.line(List.of(new GradleProcesses.Seen(GradleProcesses.DAEMON_MAIN, -1)));
        String none = GradleProcesses.line(List.of());

        // Then
        assertThat(unknown).isEqualTo(
                "   실행 중인 Gradle 데몬 1개·worker(Gradle Worker Daemon) 0개(이 PC 전체, 다른 프로젝트 포함, 메모리는 이 OS에서 재지 않습니다. 판정에는 쓰지 않습니다)");
        assertThat(none)
                .isEqualTo("   실행 중인 Gradle 데몬 0개·worker(Gradle Worker Daemon) 0개(이 PC 전체, 다른 프로젝트 포함. 판정에는 쓰지 않습니다)");
    }
}
