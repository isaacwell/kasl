package dev.isaacwell.kasl.repotools.taskqueue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.devtools.core.HostResources;

class SchedulerTest {

    private static final long GB = 1024L * 1024 * 1024;

    /** CPU 12개, 쓸 수 있는 메모리 약 29GB인 리눅스 PC의 예산: CPU 11, 메모리 27GB. */
    private static final Budget THIS_VM = Budget.shared(11, 27);

    /**
     * {@link #THIS_VM}의 PC에서 {@code check all}의 대기열로 잰 작업 시간(초)과 그때의 일꾼 수. dependency-locks는 빈 캐시로 돈 값이다.
     * {@code Stages.ESTIMATE}와 같은 값이고 자세한 근거도 거기에 있다.
     */
    private static final Map<String, long[]> MEASURED = Map.ofEntries(Map.entry("ui-core-webkit", new long[]{1326, 2}),
            Map.entry("e2e", new long[]{1481, 0}), Map.entry("ui-core-firefox", new long[]{1074, 3}),
            Map.entry("ui-core-chromium", new long[]{774, 3}), Map.entry("new-site", new long[]{765, 0}),
            Map.entry("ui-demo-webkit", new long[]{406, 2}), Map.entry("deploy", new long[]{257, 0}),
            Map.entry("ui-demo-firefox", new long[]{447, 3}), Map.entry("ui-demo-chromium", new long[]{328, 3}),
            Map.entry("upgrade", new long[]{146, 0}), Map.entry("code", new long[]{31, 0}),
            Map.entry("schema-sql", new long[]{1, 0}), Map.entry("public-api", new long[]{1, 0}),
            Map.entry("dependency-locks", new long[]{444, 0}));

    /** 대기열 작업 14개(이름과 비용은 {@code Stages}와 같다). 예상 시간은 잰 시간. 일부러 순서를 섞어 준다. */
    private static List<TaskSpec> queueTasks() {
        return List.of(TaskSpec.fixed("schema-sql", 1, Costs.SCHEMA_SQL),
                TaskSpec.fixed("public-api", 1, Costs.PUBLIC_API),
                TaskSpec.browser("ui-demo-chromium", 328, Costs.CHROMIUM_FIREFOX_WORKER),
                TaskSpec.fixed("deploy", 257, Costs.DEPLOY), TaskSpec.fixed("e2e", 1481, Costs.E2E),
                TaskSpec.browser("ui-core-chromium", 774, Costs.CHROMIUM_FIREFOX_WORKER),
                TaskSpec.browser("ui-demo-webkit", 406, Costs.WEBKIT_WORKER),
                TaskSpec.fixed("new-site", 765, Costs.NEW_SITE), TaskSpec.fixed("upgrade", 146, Costs.UPGRADE),
                TaskSpec.fixed("code", 31, Costs.CODE),
                TaskSpec.browser("ui-core-firefox", 1074, Costs.CHROMIUM_FIREFOX_WORKER),
                TaskSpec.fixed("dependency-locks", 444, Costs.DEPENDENCY_LOCKS),
                TaskSpec.browser("ui-demo-firefox", 447, Costs.CHROMIUM_FIREFOX_WORKER),
                TaskSpec.browser("ui-core-webkit", 1326, Costs.WEBKIT_WORKER));
    }

    /** 일꾼 수가 잰 때와 다르면 "일꾼 × 초"가 일정하다고 본다. */
    private static long measuredDuration(Scheduler.Planned task) {
        long[] measured = measured(task.name());
        if (measured[1] == 0) {
            return measured[0];
        }
        return Math.round((double) measured[0] * measured[1] / task.workers());
    }

    private static long[] measured(String name) {
        return Objects.requireNonNull(MEASURED.get(name), name);
    }

    private static Simulation.Result simulate(Budget budget, List<TaskSpec> tasks, @Nullable Integer jobs) {
        return Simulation.run(new Scheduler(Scheduler.plan(budget, tasks, jobs)), SchedulerTest::measuredDuration);
    }

    @Nested
    @DisplayName("plan 테스트")
    class PlanTest {

        @Test
        @DisplayName("예상 시간이 긴 순서로 세우고 같으면 준 순서를 지킨다")
        void plan_mixedOrder_longestFirstStable() {
            // Given
            List<TaskSpec> tasks = List.of(TaskSpec.fixed("b", 10, Costs.DEPLOY), TaskSpec.fixed("a", 30, Costs.DEPLOY),
                    TaskSpec.fixed("c", 10, Costs.DEPLOY));

            // When
            Scheduler.Plan plan = Scheduler.plan(THIS_VM, tasks, null);

            // Then
            assertThat(plan.order()).extracting(Scheduler.Planned::name)
                    .containsExactly("a", "b", "c");
        }

        @Test
        @DisplayName("CPU 예산 11이면 Chromium·Firefox는 일꾼 3, WebKit은 일꾼 2다")
        void plan_referencePc_fixedWorkers() {
            // When
            Scheduler.Plan plan = Scheduler.plan(THIS_VM, queueTasks(), null);

            // Then
            assertThat(plan.get("ui-core-chromium")
                    .workers()).isEqualTo(3);
            assertThat(plan.get("ui-demo-firefox")
                    .workers()).isEqualTo(3);
            assertThat(plan.get("ui-core-webkit")
                    .workers()).isEqualTo(2);
            assertThat(plan.get("e2e")
                    .workers()).isZero();
            assertThat(plan.get("ui-core-webkit")
                    .cost()
                    .cpu()).isEqualTo(3.4, org.assertj.core.data.Offset.offset(1e-9));
        }

        @Test
        @DisplayName("일꾼 수는 2에서 4 사이로 자른다")
        void plan_budgetExtremes_workersClamped() {
            // When
            Scheduler.Plan small = Scheduler.plan(Budget.shared(3, 8), queueTasks(), null);
            Scheduler.Plan large = Scheduler.plan(Budget.shared(63, 200), queueTasks(), null);

            // Then
            assertThat(small.get("ui-core-chromium")
                    .workers()).isEqualTo(2);
            assertThat(large.get("ui-core-chromium")
                    .workers()).isEqualTo(4);
            assertThat(large.get("ui-core-webkit")
                    .workers()).isEqualTo(4);
        }

        @Test
        @DisplayName("--jobs 1이면 일꾼 수를 단독 비용으로 정한다")
        void plan_jobsOne_standaloneWorkers() {
            // When
            Scheduler.Plan plan = Scheduler.plan(THIS_VM, queueTasks(), 1);

            // Then: floor(11 ÷ 1.7) = 6, floor(11 ÷ 2.0) = 5, 상한 4
            assertThat(plan.get("ui-core-chromium")
                    .workers()).isEqualTo(4);
            assertThat(plan.get("ui-core-webkit")
                    .workers()).isEqualTo(4);
            assertThat(Costs.standaloneWorkers(Budget.shared(5, 27), Costs.CHROMIUM_FIREFOX_WORKER)).isEqualTo(2);
        }

        @Test
        @DisplayName("같은 입력이면 같은 계획과 같은 실행 순서가 나온다")
        void plan_sameInput_samePlan() {
            // When
            Scheduler.Plan first = Scheduler.plan(THIS_VM, queueTasks(), null);
            Scheduler.Plan second = Scheduler.plan(THIS_VM, queueTasks(), null);

            // Then
            assertThat(second).isEqualTo(first);
            assertThat(second.table()).isEqualTo(first.table());
            assertThat(simulate(THIS_VM, queueTasks(), null)).isEqualTo(simulate(THIS_VM, queueTasks(), null));
        }

        @Test
        @DisplayName("계획 표는 예산과 작업마다 일꾼 수를 적고 이름 칸을 가장 긴 이름에 맞춘다")
        void table_referencePc_listsWorkersAligned() {
            // When
            List<String> table = Scheduler.plan(THIS_VM, queueTasks(), null)
                    .table();

            // Then
            assertThat(table.getFirst()).isEqualTo("== 대기열 계획 (예산: CPU 11, 메모리 27.0GB, 동시 작업 수는 예산으로 정함)");
            assertThat(table).hasSize(15);
            assertThat(table.get(1)).startsWith("   e2e               일꾼 -  CPU  3.0");
            assertThat(table.get(2)).startsWith("   ui-core-webkit    일꾼 2  CPU  3.4");
        }

        @Test
        @DisplayName("--jobs가 1보다 작거나 이름이 겹치면 거부한다")
        void plan_invalidInput_rejected() {
            // When / Then
            assertThatThrownBy(() -> Scheduler.plan(THIS_VM, queueTasks(), 0))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> Scheduler.plan(THIS_VM,
                    List.of(TaskSpec.fixed("a", 1, Costs.DEPLOY), TaskSpec.fixed("a", 2, Costs.DEPLOY)), null))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("next 테스트")
    class NextTest {

        @Test
        @DisplayName("처음에는 앞에서부터 들어가는 것을 모두 시작한다(first-fit)")
        void next_referencePc_startsAllThatFit() {
            // Given
            Scheduler scheduler = new Scheduler(Scheduler.plan(THIS_VM, queueTasks(), null));

            // When
            List<Scheduler.Planned> started = scheduler.next();

            // Then: 3 + 3.4 + 3.6 = 10.0, 남은 1에는 deploy(1)만 들어간다
            assertThat(started).extracting(Scheduler.Planned::name)
                    .containsExactly("e2e", "ui-core-webkit", "ui-core-firefox", "deploy");
            assertThat(scheduler.used()
                    .cpu()).isLessThanOrEqualTo(11);
        }

        @Test
        @DisplayName("작업이 끝날 때마다 앞에서부터 다시 훑어 빈자리를 채운다")
        void next_afterFinish_backfillsFromHead() {
            // Given
            Scheduler scheduler = new Scheduler(Scheduler.plan(THIS_VM, queueTasks(), null));
            scheduler.next();

            // When: ui-core-webkit(3.4)이 끝나면 7.6에 ui-core-chromium(3.6)은 넘고 new-site(2.5)가 들어가 10.1, 그다음 긴 것들은 넘고
            // schema-sql(0.5)이 들어가 10.6
            scheduler.finished("ui-core-webkit");
            List<Scheduler.Planned> started = scheduler.next();

            // Then
            assertThat(started).extracting(Scheduler.Planned::name)
                    .containsExactly("new-site", "schema-sql");
        }

        @Test
        @DisplayName("어떤 시점에도 둘 이상 돌 때 예산을 넘지 않는다")
        void run_anyBudget_neverOverBudget() {
            // Given
            List<Budget> budgets = List.of(THIS_VM, Budget.shared(7, 12), Budget.shared(5, 6), Budget.machine(6, 10, 4),
                    Budget.machine(15, 30, 8));

            for (Budget budget : budgets) {
                // When
                Simulation.Result result = simulate(budget, queueTasks(), null);

                // Then
                assertThat(result.overBudget()).as(budget.toString())
                        .isFalse();
                assertThat(result.spans()).as(budget.toString())
                        .hasSize(14);
            }
        }

        @Test
        @DisplayName("도는 것이 없는데 아무것도 들어가지 않으면 맨 앞 작업을 혼자 시작한다")
        void next_nothingFits_startsHeadAlone() {
            // Given: CPU 2·메모리 3GB에는 new-site(CPU 2.5)도 e2e(CPU 3, 메모리 6GB)도 들어가지 않는다
            Budget tiny = Budget.shared(2, 3);
            List<TaskSpec> tasks = List.of(TaskSpec.fixed("new-site", 564, Costs.NEW_SITE),
                    TaskSpec.fixed("e2e", 912, Costs.E2E));
            Scheduler scheduler = new Scheduler(Scheduler.plan(tiny, tasks, null));

            // When
            List<Scheduler.Planned> first = scheduler.next();

            // Then: 맨 앞(e2e, 더 길다)이 혼자 돌고, 다른 것은 그것이 끝날 때까지 기다린다
            assertThat(first).extracting(Scheduler.Planned::name)
                    .containsExactly("e2e");
            assertThat(scheduler.next()).isEmpty();
            scheduler.finished("e2e");
            assertThat(scheduler.next()).extracting(Scheduler.Planned::name)
                    .containsExactly("new-site");
        }

        @Test
        @DisplayName("--jobs 1이면 고정 순서대로 하나씩 돈다")
        void run_jobsOne_sequentialInFixedOrder() {
            // When
            Scheduler scheduler = new Scheduler(Scheduler.plan(THIS_VM, queueTasks(), 1));
            List<String> order = scheduler.plan()
                    .order()
                    .stream()
                    .map(Scheduler.Planned::name)
                    .toList();
            Simulation.Result result = Simulation.run(scheduler, SchedulerTest::measuredDuration);

            // Then
            assertThat(result.maxConcurrent()).isEqualTo(1);
            assertThat(result.startOrder()).isEqualTo(order);
        }

        @Test
        @DisplayName("--jobs 2면 예산이 남아도 둘까지만 함께 돈다")
        void run_jobsTwo_atMostTwo() {
            // When
            Simulation.Result result = simulate(THIS_VM, queueTasks(), 2);

            // Then
            assertThat(result.maxConcurrent()).isEqualTo(2);
            assertThat(result.spans()).hasSize(14);
        }

        @Test
        @DisplayName("CPU가 남아도 메모리가 모자라면 기다린다")
        void next_memoryBound_waitsDespiteFreeCpu() {
            // Given: CPU는 넉넉하고 메모리는 7GB. e2e(6GB) 다음 new-site(4GB)는 메모리를 넘고 deploy(1GB)는 들어간다
            Budget budget = Budget.shared(40, 7);
            List<TaskSpec> tasks = List.of(TaskSpec.fixed("e2e", 912, Costs.E2E),
                    TaskSpec.fixed("new-site", 564, Costs.NEW_SITE), TaskSpec.fixed("deploy", 195, Costs.DEPLOY));
            Scheduler scheduler = new Scheduler(Scheduler.plan(budget, tasks, null));

            // When
            List<Scheduler.Planned> started = scheduler.next();

            // Then
            assertThat(started).extracting(Scheduler.Planned::name)
                    .containsExactly("e2e", "deploy");
            assertThat(scheduler.waiting()).extracting(Scheduler.Planned::name)
                    .containsExactly("new-site");
        }

        @Test
        @DisplayName("macOS·Windows: CPU 7·머신 6GB에서도 두 작업 이상이 함께 돈다(메모리를 이 PC와 머신으로 나눠 센다)")
        void run_smallMachine_atLeastTwoTogether() {
            // Given: 이 PC CPU 8·쓸 수 있는 메모리 16GB, podman machine CPU 7·메모리 6GB
            Budget budget = Budget.of(8, new HostResources.Memory(16 * GB, "테스트"), false,
                    Optional.of(new HostResources.Vm(7, 6 * GB)));

            // When
            Scheduler scheduler = new Scheduler(Scheduler.plan(budget, queueTasks(), null));
            List<Scheduler.Planned> first = scheduler.next();
            Simulation.Result result = simulate(budget, queueTasks(), null);

            // Then
            assertThat(budget).isEqualTo(Budget.machine(6, 14, 4));
            assertThat(first).hasSizeGreaterThanOrEqualTo(2);
            assertThat(result.maxConcurrent()).isGreaterThanOrEqualTo(2);
            assertThat(result.overBudget()).isFalse();
        }

        @Test
        @DisplayName("한 작업이 실패해도(끝나기만 하면) 나머지는 계속 시작한다")
        void next_afterFailure_continues() {
            // Given
            Scheduler scheduler = new Scheduler(Scheduler.plan(THIS_VM, queueTasks(), 2));
            scheduler.next();

            // When: 실패든 통과든 이 계산에는 끝났다는 것만 온다
            scheduler.finished("ui-core-webkit");
            List<Scheduler.Planned> started = scheduler.next();

            // Then
            assertThat(started).extracting(Scheduler.Planned::name)
                    .containsExactly("ui-core-firefox");
        }

        @Test
        @DisplayName("stop 뒤에는 새로 시작하지 않고 도는 작업이 끝나면 다 끝난 것이다")
        void next_afterStop_startsNothing() {
            // Given
            Scheduler scheduler = new Scheduler(Scheduler.plan(THIS_VM, queueTasks(), null));
            scheduler.next();

            // When
            scheduler.stop();
            for (String name : scheduler.running()) {
                scheduler.finished(name);
            }

            // Then
            assertThat(scheduler.next()).isEmpty();
            assertThat(scheduler.done()).isTrue();
            assertThat(scheduler.waiting()).hasSize(10);
        }
    }

    @Nested
    @DisplayName("podman machine(macOS·Windows) 예산 테스트")
    class MachineBudgetTest {

        /** 실제 Windows PC에서 잰 값: 논리 CPU 16, Windows 사용 가능 6.8GB, podman machine(WSL2) CPU 16·7.8GB. */
        private Budget windows() {
            return Budget.of(16, new HostResources.Memory((long) (6.8 * GB), "테스트"), false,
                    Optional.of(new HostResources.Vm(16, (long) (7.8 * GB))));
        }

        @Test
        @DisplayName("Windows 수치: CPU는 min(이 PC, 머신) − 1 = 15, 메모리는 이 PC 몫과 머신 몫을 합쳐 6.8 − 2 = 4.8GB, 컨테이너는 그 가운데 7.8 − 2 = 5.8GB까지")
        void of_windows_onePool() {
            // When
            Budget budget = windows();

            // Then
            assertThat(budget.cpu()).isEqualTo(15);
            assertThat(budget.memoryGb()).isCloseTo(4.8, within(1e-6));
            assertThat(budget.containerGb()).isCloseTo(5.8, within(1e-6));
            assertThat(budget.machine()).isTrue();
            assertThat(budget.hostMemoryBinds()).isTrue();
        }

        @Test
        @DisplayName("머신이면 이 PC 몫과 컨테이너 몫의 합이 메모리 예산을 넘으면 들어가지 않는다")
        void fits_machine_hostAndContainerTogether() {
            // Given
            Budget budget = Budget.machine(15, 4.8, 5.8);

            // When / Then: 이 PC 3GB와 컨테이너 3GB는 각각은 들어가지만 합 6GB는 4.8GB를 넘는다
            assertThat(budget.fits(Cost.ZERO, new Cost(1, 3, 3))).isFalse();
            assertThat(budget.fits(Cost.ZERO, new Cost(1, 2, 2.5))).isTrue();
            // 컨테이너 몫은 머신 크기로 한 번 더 묶인다
            assertThat(Budget.machine(15, 10, 3)
                    .fits(Cost.ZERO, new Cost(1, 1, 3.5))).isFalse();
        }

        @Test
        @DisplayName("Windows 수치의 계획: 일꾼은 메모리에 맞춰 Chromium·Firefox 3(CPU만 보면 4), WebKit 2이고, 함께 도는 작업의 메모리 합이 4.8GB를 넘지 않는다")
        void plan_windows_neverOverCombinedMemory() {
            // Given
            Budget budget = windows();

            // When
            Scheduler.Plan plan = Scheduler.plan(budget, queueTasks(), null);
            List<Scheduler.Planned> first = new Scheduler(plan).next();
            Simulation.Result result = Simulation.run(new Scheduler(plan), task -> task.spec()
                    .expectedSeconds());

            // Then: 메모리를 이 PC와 컨테이너로 따로 세면 ui-core-webkit과 e2e가 함께 시작해 합이 10GB가 된다
            assertThat(plan.get("ui-core-firefox")
                    .workers()).isEqualTo(3);
            assertThat(plan.get("ui-core-chromium")
                    .workers()).isEqualTo(3);
            assertThat(plan.get("ui-core-webkit")
                    .workers()).isEqualTo(2);
            assertThat(first).extracting(Scheduler.Planned::name)
                    .containsExactly("ui-core-webkit", "schema-sql");
            assertThat(result.overBudget()).isFalse();
            assertThat(result.maxConcurrent()).isEqualTo(2);
            assertThat(result.spans()).hasSize(14);
        }

        @Test
        @DisplayName("리눅스 예산의 일꾼 수는 메모리 상한을 더해도 CPU로 정한 값 그대로다(CPU 11, 메모리 27GB: Chromium·Firefox 3, WebKit 2)")
        void concurrentWorkers_linux_unchanged() {
            // When / Then
            for (WorkerCost worker : List.of(Costs.CHROMIUM_FIREFOX_WORKER, Costs.WEBKIT_WORKER)) {
                int cpuOnly = (int) Math.max(Costs.MIN_WORKERS, Math.min(Costs.MAX_WORKERS,
                        Math.floor(THIS_VM.cpu() / Costs.CONCURRENT_SHARE / worker.concurrent()
                                .cpu())));
                assertThat(Costs.concurrentWorkers(THIS_VM, worker)).isEqualTo(cpuOnly);
            }
            assertThat(Costs.concurrentWorkers(THIS_VM, Costs.CHROMIUM_FIREFOX_WORKER)).isEqualTo(3);
            assertThat(Costs.concurrentWorkers(THIS_VM, Costs.WEBKIT_WORKER)).isEqualTo(2);
            assertThat(THIS_VM.machine()).isFalse();
            assertThat(THIS_VM).hasToString("CPU 11, 메모리 27.0GB");
        }
    }

    @Test
    @DisplayName("골든: CPU 12개인 PC에서 잰 시간으로 대기열이 약 2400~2440초에 끝난다")
    void golden_referencePc_queueEndsWithinEstimate() {
        // Given: 가정은 MEASURED와 THIS_VM의 설명. 함께 도는 부하는 잰 때와 비슷하다고 보고(작업 시간이 겹침에 따라 늘지 않는다), 일꾼 수가
        // 다르면 "일꾼 × 초"가 일정하다고 본다. 앞 단계(약 407초)는 대기열에 들어가지 않는다

        // When
        Simulation.Result result = simulate(THIS_VM, queueTasks(), null);

        // Then
        assertThat(result.overBudget()).isFalse();
        assertThat(result.end()).isBetween(2400L, 2440L);
        // 가장 긴 셋(e2e 3 + WebKit 3.4 + Firefox 3.6 = 10.0)과 deploy(1)가 함께 시작하고, ui-core-chromium(3.6)은 Firefox가 끝난 자리에
        // 든다
        for (String first : List.of("e2e", "ui-core-webkit", "ui-core-firefox", "deploy")) {
            assertThat(result.span(first)
                    .start()).as(first)
                    .isZero();
        }
        assertThat(result.span("ui-core-chromium")
                .start()).isEqualTo(1074);
        assertThat(result.span("new-site")
                .start()).isEqualTo(1326);
        assertThat(result.span("ui-demo-firefox")
                .start()).isEqualTo(1481);
        assertThat(result.span("dependency-locks")
                .start()).isEqualTo(1848);
        assertThat(result.span("ui-demo-webkit")
                .start()).isEqualTo(1928);
        assertThat(result.spans()).allSatisfy(span -> assertThat(span.workers()).isEqualTo(
                measured(span.name())[1]));
    }

    @Test
    @DisplayName("골든: 엔진 하나로 도는 기본 실행이면 대기열이 e2e의 시간에 끝나고 예산을 넘지 않는다")
    void golden_singleEngine_queueEndsWithE2e() {
        // Given: Firefox·WebKit의 화면 E2E가 없고 e2e는 스택 하나(Stages.E2E_SINGLE_ENGINE_SECONDS와 같은 값)
        long e2eSeconds = 1420;
        List<TaskSpec> tasks = new ArrayList<>(queueTasks());
        tasks.removeIf(task -> {
            String name = task.name();
            return name.equals("e2e") || (name.startsWith("ui-") && !name.endsWith("-chromium"));
        });
        tasks.add(TaskSpec.fixed("e2e", e2eSeconds, Costs.E2E_SINGLE_ENGINE));

        // When
        Simulation.Result result = Simulation.run(new Scheduler(Scheduler.plan(THIS_VM, tasks, null)),
                task -> task.name()
                        .equals("e2e") ? e2eSeconds : measuredDuration(task));

        // Then: 가장 긴 e2e가 처음부터 돌고 나머지는 모두 그 안에 끝난다. 그래서 일꾼 수를 늘려도 대기열은 짧아지지 않는다
        assertThat(result.overBudget()).isFalse();
        assertThat(result.end()).isEqualTo(e2eSeconds);
        for (String first : List.of("e2e", "ui-core-chromium", "new-site", "dependency-locks", "deploy")) {
            assertThat(result.span(first)
                    .start()).as(first)
                    .isZero();
        }
    }
}
