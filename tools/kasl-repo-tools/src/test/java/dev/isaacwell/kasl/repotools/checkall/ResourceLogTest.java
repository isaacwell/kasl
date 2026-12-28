package dev.isaacwell.kasl.repotools.checkall;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.HostResources;

class ResourceLogTest {

    private static final long GB = 1024L * 1024 * 1024;

    private static final long SECOND = 1_000_000_000L;

    private static final HostResources.Memory MEMORY = new HostResources.Memory(12 * GB, "MemAvailable");

    private static ResourceProbe.Sample sample(double cpu, ResourceProbe.Container... containers) {
        return new ResourceProbe.Sample(cpu, MEMORY, List.of(containers), null);
    }

    private static ResourceProbe.Container container(String name, long cpuSeconds, long memoryGb) {
        return new ResourceProbe.Container(name + "-id", name, cpuSeconds * SECOND, memoryGb * GB, 0);
    }

    private static ResourceLog createLog(Path dir) {
        return new ResourceLog(() -> sample(0.5), dir.resolve(ResourceLog.FILE), Duration.ofSeconds(30), Map::of);
    }

    @Nested
    @DisplayName("parseStats 테스트")
    class ParseStatsTest {

        @Test
        @DisplayName("podman stats의 줄마다 JSON에서 이름·쓴 CPU 시간·메모리를 읽는다")
        void parseStats_podmanJsonLines_readsContainers() {
            // Given
            String output = """
                    {"AvgCPU":5.7,"ContainerID":"3991","Name":"kasl-dev-browsers-42-1","CPU":5.7,"CPUNano":2877000,"MemUsage":512000,"PIDs":1,"SystemNano":1797361970350960625}
                    {"ContainerID":"abcd","Name":"demoe2e-x-db","CPUNano":9000000000,"MemUsage":1073741824}
                    """;

            // When
            List<ResourceProbe.Container> containers = ResourceProbe.parseStats(output);

            // Then
            assertThat(containers).containsExactly(
                    new ResourceProbe.Container("3991", "kasl-dev-browsers-42-1", 2_877_000, 512_000,
                            1_797_361_970_350_960_625L),
                    new ResourceProbe.Container("abcd", "demoe2e-x-db", 9_000_000_000L, GB, 0));
        }

        @Test
        @DisplayName("돌고 있는 컨테이너가 없으면(빈 출력) 빈 목록이다")
        void parseStats_empty_noContainers() {
            // When / Then
            assertThat(ResourceProbe.parseStats("\n")).isEmpty();
        }

        @Test
        @DisplayName("CPUNano가 없는 형식(다른 컨테이너 도구)은 까닭과 함께 거부한다")
        void parseStats_withoutCpuNano_rejected() {
            // When / Then
            assertThatThrownBy(() -> ResourceProbe.parseStats("{\"Name\":\"a\",\"CPUPerc\":\"1.0%\"}"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("CPUNano");
        }
    }

    @Nested
    @DisplayName("stageOf 테스트")
    class StageOfTest {

        @Test
        @DisplayName("브라우저 컨테이너 이름의 pid가 든 단계를 고른다")
        void stageOf_pidInStage_thatStage() {
            // Given
            Map<String, Set<Long>> stages = Map.of("ui-core-chromium", Set.of(10L, 11L), "ui-core-webkit",
                    Set.of(20L, 21L));

            // When / Then
            assertThat(ResourceLog.stageOf("kasl-dev-browsers-21-1", stages)).isEqualTo("ui-core-webkit");
        }

        @Test
        @DisplayName("다른 작업의 브라우저 컨테이너와 브라우저가 아닌 컨테이너는 단계에 넣지 않는다")
        void stageOf_otherPidOrName_null() {
            // Given
            Map<String, Set<Long>> stages = Map.of("ui-core-chromium", Set.of(10L));

            // When / Then
            assertThat(ResourceLog.stageOf("kasl-dev-browsers-99-1", stages)).isNull();
            assertThat(ResourceLog.stageOf("demoe2e-abc-db", stages)).isNull();
            assertThat(ResourceLog.stageOf("kasl-dev-browsers-x-1", stages)).isNull();
        }
    }

    @Nested
    @DisplayName("record 테스트")
    class RecordTest {

        @Test
        @DisplayName("컨테이너의 코어 수는 두 표본의 쓴 CPU 시간 차이 ÷ 그 사이의 시간이고, 처음 보인 표본은 세지 않는다")
        void record_twoSamples_coresFromDifference(@TempDir Path dir) {
            // Given
            ResourceLog log = createLog(dir);
            Map<String, Set<Long>> stages = Map.of("ui-core-chromium", Set.of(42L));

            // When
            String first = log.record(0, "t1", sample(0.5, container("kasl-dev-browsers-42-1", 10, 2)), stages);
            String second = log.record(30 * SECOND, "t2", sample(0.9, container("kasl-dev-browsers-42-1", 85, 3)),
                    stages);

            // Then
            assertThat(first)
                    .isEqualTo(
                            "t1 | CPU 50% 메모리 12.0GB | ui-core-chromium | kasl-dev-browsers-42-1 - 2.0GB [ui-core-chromium];");
            assertThat(second).contains("CPU 90%")
                    .contains("kasl-dev-browsers-42-1 2.50코어 3.0GB [ui-core-chromium]");
            assertThat(log.summary(List.of("backend", "ui-core-chromium"), Path.of("resources.log"))).containsExactly(
                    "자원(30초마다, 기록: resources.log. 판정에는 쓰지 않습니다):",
                    "  ui-core-chromium 이 PC CPU 평균 70%·최고 90%(표본 2개), kasl-dev-browsers-42-1 평균 2.5코어·최고 2.5코어·메모리 최고 3.0GB");
        }

        @Test
        @DisplayName("컨테이너 도구가 읽은 때(SystemNano)를 주면 그 차이로 나눈다(podman stats가 도는 시간이 섞이지 않는다)")
        void record_systemNanos_dividesByToolTime(@TempDir Path dir) {
            // Given
            ResourceLog log = createLog(dir);
            Map<String, Set<Long>> stages = Map.of("ui-core-chromium", Set.of(42L));
            long base = 1_000 * SECOND;

            // When
            log.record(0, "t1", sample(0.5, new ResourceProbe.Container("c", "kasl-dev-browsers-42-1", 10 * SECOND, GB,
                    base)), stages);
            String second = log.record(45 * SECOND, "t2", sample(0.5,
                    new ResourceProbe.Container("c", "kasl-dev-browsers-42-1", 70 * SECOND, GB, base + 30 * SECOND)),
                    stages);

            // Then
            assertThat(second).contains("kasl-dev-browsers-42-1 2.00코어");
        }

        @Test
        @DisplayName("컨테이너 값을 읽지 못한 표본은 줄에 까닭을 적고 요약에 개수를 적는다(이 PC의 CPU는 센다)")
        void record_containerError_notedAndCounted(@TempDir Path dir) {
            // Given
            ResourceLog log = createLog(dir);
            ResourceProbe.Sample failed = new ResourceProbe.Sample(0.4, MEMORY, List.of(), "podman이 없습니다");

            // When
            String line = log.record(0, "t1", failed, Map.of("backend", Set.of()));

            // Then
            assertThat(line).endsWith("| backend | 컨테이너 값을 읽지 못함: podman이 없습니다");
            assertThat(log.summary(List.of("backend"), Path.of("r.log"))).contains(
                    "  backend 이 PC CPU 평균 40%·최고 40%(표본 1개)",
                    "  컨테이너 값을 읽지 못한 표본 1개(마지막 까닭: podman이 없습니다)");
        }

        @Test
        @DisplayName("이 PC의 CPU를 읽지 못한 표본은 평균에 넣지 않는다")
        void record_hostCpuUnknown_notCounted(@TempDir Path dir) {
            // Given
            ResourceLog log = createLog(dir);

            // When
            String line = log.record(0, "t1", sample(-1), Map.of("backend", Set.of()));

            // Then
            assertThat(line).startsWith("t1 | CPU 읽지 못함 메모리 12.0GB | backend |")
                    .endsWith(" 없음");
            assertThat(log.summary(List.of("backend"), Path.of("r.log"))).hasSize(1);
        }
    }

    @Nested
    @DisplayName("start 테스트")
    class StartTest {

        @Test
        @DisplayName("시작하면 머리 줄과 표본 줄을 기록 파일에 쓰고 stop으로 멈춘다")
        void start_writesHeaderAndSamples(@TempDir Path dir) throws Exception {
            // Given
            Path file = dir.resolve(ResourceLog.FILE);
            Files.writeString(file, "지난 실행의 기록\n");
            ResourceLog log = new ResourceLog(() -> sample(0.25), file, Duration.ofMillis(20),
                    () -> Map.of("ui-core-chromium", Set.of()));

            // When
            log.start(12);
            Thread.sleep(200);
            log.stop();

            // Then
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            assertThat(lines.getFirst()).startsWith("# 자원 기록(0초마다")
                    .contains("CPU 12개");
            assertThat(lines).doesNotContain("지난 실행의 기록");
            assertThat(lines.subList(1, lines.size())).isNotEmpty()
                    .allMatch(line -> line.contains("| CPU 25% 메모리 12.0GB | ui-core-chromium |"));
        }
    }
}
