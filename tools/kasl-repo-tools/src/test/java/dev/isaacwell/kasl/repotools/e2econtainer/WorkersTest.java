package dev.isaacwell.kasl.repotools.e2econtainer;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.devtools.core.HostResources;
import dev.isaacwell.kasl.repotools.taskqueue.Budget;
import dev.isaacwell.kasl.repotools.taskqueue.Costs;

class WorkersTest {

    private static final long GB = 1024L * 1024 * 1024;

    private static HostResources.Memory createMemory(double gb) {
        return new HostResources.Memory((long) (gb * GB), "MemAvailable");
    }

    private static int linux(int cpus, double gb, String engine) {
        return Workers.standalone(cpus, createMemory(gb), true, Optional.empty(), engine)
                .workers();
    }

    @Nested
    @DisplayName("standalone 테스트")
    class StandaloneTest {

        @Test
        @DisplayName("CPU 12에서 엔진 하나가 혼자 돌면 Chromium·Firefox와 WebKit 모두 상한 4다")
        void standalone_twelveCpus_four() {
            // When / Then
            assertThat(linux(12, 20, "chromium")).isEqualTo(4);
            assertThat(linux(12, 20, "firefox")).isEqualTo(4);
            assertThat(linux(12, 20, "webkit")).isEqualTo(4);
        }

        @Test
        @DisplayName("CPU 8이면 WebKit은 (8 − 1) ÷ 2.0 = 3, Chromium은 (8 − 1) ÷ 1.7 = 4다")
        void standalone_eightCpus_webkitCost() {
            // When / Then
            assertThat(linux(8, 20, "webkit")).isEqualTo(3);
            assertThat(linux(8, 20, "chromium")).isEqualTo(4);
        }

        @Test
        @DisplayName("메모리가 적으면 메모리 상한을 따른다: (6.5GB − 2) ÷ 1.25 = 3")
        void standalone_littleMemory_memoryCap() {
            // When / Then
            assertThat(linux(12, 6.5, "chromium")).isEqualTo(3);
        }

        @Test
        @DisplayName("작은 PC에서도 하한 2보다 줄이지 않는다")
        void standalone_smallMachine_atLeastTwo() {
            // When / Then
            assertThat(linux(4, 4, "webkit")).isEqualTo(2);
        }

        @Test
        @DisplayName("단독 값은 비용표(Costs) 한 곳에서 온다: 계산이 Costs.standaloneWorkers와 같다")
        void standalone_sameAsCosts() {
            // Given
            HostResources.Memory memory = createMemory(9);

            // When / Then
            for (String engine : List.of("chromium", "firefox", "webkit")) {
                for (int cpus : List.of(4, 6, 8, 12, 16)) {
                    assertThat(Workers.standalone(cpus, memory, true, Optional.empty(), engine)
                            .workers()).as(engine + " " + cpus)
                            .isEqualTo(Costs.standaloneWorkers(Budget.of(cpus, memory, true, Optional.empty()),
                                    Workers.cost(engine)));
                }
            }
        }

        @Test
        @DisplayName("알림 줄에 일꾼 수와 그 까닭(CPU, 메모리, 엔진, 일꾼 하나의 비용)을 적는다")
        void standalone_linux_explainsInOneLine() {
            // When
            Workers.Plan plan = Workers.standalone(12, createMemory(20), true, Optional.empty(), "chromium");

            // Then
            assertThat(plan.lines()).containsExactly(
                    "== 브라우저 일꾼 4 (CPU 12, 쓸 수 있는 메모리 20.0GB, chromium 혼자, 일꾼 하나에 CPU 1.7·메모리 1.25GB)");
        }

        @Test
        @DisplayName("macOS·Windows의 머신(CPU 7·6GB)이 이 PC 기준보다 일꾼을 줄이면 머신을 키우라고 알린다")
        void standalone_smallMachine_resizeHint() {
            // Given
            Optional<HostResources.Vm> machine = Optional.of(new HostResources.Vm(7, 6 * GB));

            // When
            Workers.Plan plan = Workers.standalone(14, createMemory(20), false, machine, "chromium");

            // Then
            // CPU: min(14, 7) − 1 = 6, 6 ÷ 1.7 = 3. 이 PC 기준은 (14 − 1) ÷ 1.7 = 7 → 4
            assertThat(plan.workers()).isEqualTo(3);
            assertThat(plan.lines()).hasSize(2);
            assertThat(plan.lines()
                    .get(0)).isEqualTo(
                            "== 브라우저 일꾼 3 (CPU 14, 쓸 수 있는 메모리 20.0GB, podman machine CPU 7·메모리 6.0GB, chromium 혼자, 일꾼 하나에 CPU 1.7·이 PC 0.50GB·컨테이너 0.75GB)");
            assertThat(plan.lines()
                    .get(1))
                    .startsWith("   podman machine이 작아 브라우저 일꾼을 4개에서 3개로 줄였습니다. 4개로 늘리려면 머신을 CPU 8개·메모리 6GB 이상으로");
        }

        @Test
        @DisplayName("머신이 이 PC 기준보다 크면 키우라고 알리지 않는다")
        void standalone_largeMachine_noHint() {
            // Given
            Optional<HostResources.Vm> machine = Optional.of(new HostResources.Vm(16, 32 * GB));

            // When
            Workers.Plan plan = Workers.standalone(12, createMemory(20), false, machine, "webkit");

            // Then
            assertThat(plan.workers()).isEqualTo(4);
            assertThat(plan.lines()).hasSize(1);
        }

        @Test
        @DisplayName("머신의 크기를 읽지 못하면 이 PC 기준만 쓰고 그렇다고 적는다")
        void standalone_machineUnreadable_hostOnly() {
            // When
            Workers.Plan plan = Workers.standalone(12, createMemory(20), false, Optional.empty(), "webkit");

            // Then
            assertThat(plan.workers()).isEqualTo(4);
            assertThat(plan.lines()).singleElement()
                    .asString()
                    .contains("podman machine의 크기를 읽지 못해(podman info) 이 PC 기준만");
        }
    }

    @Nested
    @DisplayName("containerCpus 테스트")
    class ContainerCpusTest {

        private Optional<HostResources.Machine> machine(int cpus, boolean cpuLimits) {
            return Optional.of(new HostResources.Machine(new HostResources.Vm(cpus, 8 * GB), cpuLimits));
        }

        @Test
        @DisplayName("리눅스는 상한을 주지 않고 아무것도 찍지 않는다")
        void containerCpus_linux_none() {
            // When
            Workers.CpuLimit limit = Workers.containerCpus(true, machine(16, true), 3,
                    Costs.CHROMIUM_FIREFOX_WORKER.concurrent());

            // Then
            assertThat(limit.cpus()).isNull();
            assertThat(limit.lines()).isEmpty();
        }

        @Test
        @DisplayName("머신이면 상한은 대기열이 잡은 CPU(일꾼 3 × 1.2 = 3.6)다")
        void containerCpus_machine_taskBudget() {
            // When
            Workers.CpuLimit limit = Workers.containerCpus(false, machine(16, true), 3,
                    Costs.CHROMIUM_FIREFOX_WORKER.concurrent());

            // Then
            assertThat(limit.cpus()).isCloseTo(3.6, org.assertj.core.api.Assertions.within(1e-9));
            assertThat(limit.lines()).containsExactly("== 브라우저 컨테이너 CPU 상한 3.60 (일꾼 3 × 1.2, podman machine CPU 16)");
        }

        @Test
        @DisplayName("상한은 머신의 CPU 수를 넘지 않는다(podman은 그보다 큰 --cpus를 거부한다)")
        void containerCpus_smallMachine_clamped() {
            // When
            Workers.CpuLimit limit = Workers.containerCpus(false, machine(4, true), 4,
                    Costs.WEBKIT_WORKER.standalone());

            // Then
            assertThat(limit.cpus()).isEqualTo(4.0);
        }

        @Test
        @DisplayName("머신에서 CPU를 묶을 수 없거나 머신을 읽지 못하면 상한 없이 돌고 그 까닭을 찍는다")
        void containerCpus_noController_noneWithReason() {
            // When
            Workers.CpuLimit noController = Workers.containerCpus(false, machine(16, false), 3,
                    Costs.CHROMIUM_FIREFOX_WORKER.concurrent());
            Workers.CpuLimit unreadable = Workers.containerCpus(false, Optional.empty(), 3,
                    Costs.CHROMIUM_FIREFOX_WORKER.concurrent());

            // Then
            assertThat(noController.cpus()).isNull();
            assertThat(noController.lines()).singleElement()
                    .asString()
                    .contains("cgroupControllers에 cpu가 없음");
            assertThat(unreadable.cpus()).isNull();
            assertThat(unreadable.lines()).singleElement()
                    .asString()
                    .contains("읽지 못함");
        }
    }

    @Nested
    @DisplayName("cost 테스트")
    class CostTest {

        @Test
        @DisplayName("WebKit만 WebKit 비용이고 Chromium·Firefox와 모르는 엔진은 Chromium·Firefox 비용이다")
        void cost_engines_webkitSeparate() {
            // When / Then
            assertThat(Workers.cost("webkit")).isEqualTo(Costs.WEBKIT_WORKER);
            assertThat(Workers.cost("chromium")).isEqualTo(Costs.CHROMIUM_FIREFOX_WORKER);
            assertThat(Workers.cost("firefox")).isEqualTo(Costs.CHROMIUM_FIREFOX_WORKER);
        }
    }

    @Nested
    @DisplayName("given 테스트")
    class GivenTest {

        @Test
        @DisplayName("--workers·-j를 어느 형식으로 주든 사람이 준 값으로 본다")
        void given_workerArgs_true() {
            // When / Then
            for (List<String> args : List.of(List.of("--workers=3"), List.of("--workers", "3"), List.of("-j", "3"),
                    List.of("-j3"), List.of("--project=webkit", "--workers=50%"))) {
                assertThat(Workers.given(args)).as(args.toString())
                        .isTrue();
            }
        }

        @Test
        @DisplayName("일꾼 수가 없는 인자(프로젝트, spec 파일)는 주지 않은 것이다")
        void given_otherArgs_false() {
            // When / Then
            assertThat(Workers.given(List.of("--project=chromium", "e2e/auth.spec.ts", "--repeat-each=2"))).isFalse();
        }
    }

    @Nested
    @DisplayName("givenCount 테스트")
    class GivenCountTest {

        @Test
        @DisplayName("정수로 준 일꾼 수는 어느 형식이든 읽고, 백분율이나 없으면 비어 있다")
        void givenCount_forms_value() {
            // When / Then
            for (List<String> args : List.of(List.of("--workers=3"), List.of("--workers", "3"), List.of("-j", "3"),
                    List.of("-j3"))) {
                assertThat(Workers.givenCount(args)).as(args.toString())
                        .hasValue(3);
            }
            assertThat(Workers.givenCount(List.of("--workers=50%"))).isEmpty();
            assertThat(Workers.givenCount(List.of("e2e/auth.spec.ts"))).isEmpty();
        }
    }
}
