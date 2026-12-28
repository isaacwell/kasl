package dev.isaacwell.kasl.repotools.e2econtainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.IntUnaryOperator;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.repotools.taskqueue.Budget;

/** 프로세스 없이 가짜 작업으로 여러 엔진의 계획과 실행을 본다. */
@Timeout(30)
class EngineQueueTest {

    /** CPU 12개인 리눅스 PC의 예산(CPU 12 − 1, 메모리 27GB). 대기열의 일꾼 수는 Chromium·Firefox 3, WebKit 2다. */
    private static final Budget VM = Budget.shared(11, 27);

    /** 아무것도 들어가지 않는 예산: 맨 앞 작업이 혼자 하나씩 돈다(교착 막기). */
    private static final Budget TINY = Budget.shared(0.1, 100);

    /** 끝날 종료 코드를 정해 둔 가짜 작업. {@code blocks}면 TERM이나 KILL을 받을 때까지 기다린다. */
    private static final class FakeChild implements EngineQueue.Child {

        private final int status;
        private final boolean blocks;
        private final long pid;
        private final CountDownLatch release = new CountDownLatch(1);

        FakeChild(int status, boolean blocks, long pid) {
            this.status = status;
            this.blocks = blocks;
            this.pid = pid;
        }

        @Override
        public int waitFor() {
            if (blocks) {
                try {
                    release.await();
                } catch (InterruptedException e) {
                    Thread.currentThread()
                            .interrupt();
                }
                return Exit.signal(15);
            }
            return status;
        }

        @Override
        public void terminate(boolean sendSignal) {
            release.countDown();
        }

        @Override
        public boolean processesAlive() {
            return false;
        }

        @Override
        public void kill() {
            release.countDown();
        }

        @Override
        public Set<Long> processIds() {
            return Set.of(pid);
        }

        @Override
        public Set<Long> knownPids() {
            return Set.of(pid);
        }
    }

    /** 띄운 작업을 적는 가짜. */
    private static final class FakeLauncher implements EngineQueue.Launcher {

        final List<String> started = Collections.synchronizedList(new ArrayList<>());
        final Map<String, List<String>> args = Collections.synchronizedMap(new LinkedHashMap<>());
        final Map<String, Map<String, String>> env = Collections.synchronizedMap(new LinkedHashMap<>());
        final CountDownLatch allStarted;
        private final Map<String, Integer> statuses;
        private final boolean blocks;

        FakeLauncher(Map<String, Integer> statuses, boolean blocks, int expected) {
            this.statuses = statuses;
            this.blocks = blocks;
            this.allStarted = new CountDownLatch(expected);
        }

        @Override
        public EngineQueue.Child start(EngineQueue.EngineTask task, List<String> childArgs,
                Map<String, String> childEnv, Path log) {
            started.add(task.name());
            args.put(task.name(), childArgs);
            env.put(task.name(), childEnv);
            int status = statuses.getOrDefault(task.name(), 0);
            try {
                Files.writeString(log, task.name() + " 출력\n" + (status == 0 ? "" : "실패한 테스트\n"),
                        StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            allStarted.countDown();
            return new FakeChild(status, blocks, 100 + started.size());
        }
    }

    /** 이미 준 포트는 건너뛰는 가짜 빈 포트 찾기({@code Ports.freeFrom}처럼 예약한다). */
    private static IntUnaryOperator fakePorts() {
        Set<Integer> reserved = new HashSet<>();
        return base -> {
            int port = base;
            while (!reserved.add(port)) {
                port++;
            }
            return port;
        };
    }

    private static EngineQueue.Settings createSettings(Budget budget, Path logs, Map<String, String> givenEnv,
            List<String> containers, EngineQueue.Launcher launcher) {
        return new EngineQueue.Settings(budget, logs, true, false, name -> givenEnv.getOrDefault(name, ""),
                fakePorts(), () -> containers, launcher);
    }

    @Nested
    @DisplayName("split 테스트")
    class SplitTest {

        @Test
        @DisplayName("--project=X와 --project X를 프로젝트로, 나머지는 그대로 둔다")
        void split_bothForms_projectsAndOthers() {
            // When
            EngineQueue.Split split = EngineQueue.split(
                    List.of("--project=chromium", "e2e/auth.spec.ts", "--project", "public-webkit", "--workers=2"));

            // Then
            assertThat(split.projects()).containsExactly("chromium", "public-webkit");
            assertThat(split.others()).containsExactly("e2e/auth.spec.ts", "--workers=2");
        }
    }

    @Nested
    @DisplayName("tasks 테스트")
    class TasksTest {

        @Test
        @DisplayName("--all-engines면 코어는 엔진마다 작업 하나(세 엔진)다")
        void tasks_coreAllEngines_threeEngines() {
            // When
            List<EngineQueue.EngineTask> tasks = EngineQueue.tasks("core", List.of(), true);

            // Then
            assertThat(tasks).extracting(EngineQueue.EngineTask::name)
                    .containsExactly("ui-core-chromium", "ui-core-firefox", "ui-core-webkit");
            assertThat(tasks.getLast()
                    .projects()).containsExactly("webkit");
        }

        @Test
        @DisplayName("--all-engines면 데모는 엔진마다 관리자와 공개 화면의 두 프로젝트를 한 작업으로 돈다")
        void tasks_demoAllEngines_pairsPerEngine() {
            // When
            List<EngineQueue.EngineTask> tasks = EngineQueue.tasks("demo", List.of(), true);

            // Then
            assertThat(tasks).extracting(EngineQueue.EngineTask::name)
                    .containsExactly("ui-demo-chromium", "ui-demo-firefox", "ui-demo-webkit");
            assertThat(tasks.get(1)
                    .projects()).containsExactly("firefox", "public-firefox");
            assertThat(tasks.get(1)
                    .label()).isEqualTo("demo-firefox");
        }

        @Test
        @DisplayName("프로젝트도 --all-engines도 없으면 Chromium 작업 하나이고, 그 프로젝트를 Playwright에 넘긴다")
        void tasks_noProject_chromiumOnly() {
            // When
            List<EngineQueue.EngineTask> demo = EngineQueue.tasks("demo", List.of(), false);

            // Then
            assertThat(EngineQueue.tasks("core", List.of(), false)).singleElement()
                    .extracting(EngineQueue.EngineTask::projects)
                    .isEqualTo(List.of("chromium"));
            assertThat(demo).singleElement()
                    .extracting(EngineQueue.EngineTask::projects)
                    .isEqualTo(List.of("chromium", "public-chromium"));
            assertThat(EngineQueue.playwrightArgs(demo.getFirst(), List.of("e2e/a.spec.ts")))
                    .containsExactly("--project=chromium", "--project=public-chromium", "e2e/a.spec.ts");
        }

        @Test
        @DisplayName("--project와 --all-engines를 함께 주면 사용법 오류(2)다")
        void tasks_projectWithAllEngines_usageError() {
            // When / Then
            assertThatThrownBy(() -> EngineQueue.tasks("core", List.of("webkit"), true))
                    .isInstanceOf(DevToolException.class)
                    .hasMessageStartingWith("--project와 --all-engines는 함께 쓰지 않습니다");
        }

        @Test
        @DisplayName("준 프로젝트는 엔진으로 묶는다: 한 엔진이면 작업 하나(바로 돈다), 여러 엔진이면 엔진마다")
        void tasks_givenProjects_groupedByEngine() {
            // When / Then
            assertThat(EngineQueue.tasks("demo", List.of("webkit", "public-webkit"), false)).singleElement()
                    .extracting(EngineQueue.EngineTask::projects)
                    .isEqualTo(List.of("webkit", "public-webkit"));
            assertThat(EngineQueue.tasks("demo", List.of("chromium", "public-firefox", "public-chromium"), false))
                    .extracting(EngineQueue.EngineTask::projects)
                    .containsExactly(List.of("chromium", "public-chromium"), List.of("public-firefox"));
        }

    }

    @Nested
    @DisplayName("expectedSeconds 테스트")
    class ExpectedSecondsTest {

        @Test
        @DisplayName("예상 시간은 WebKit이 가장 길어 먼저 시작하고, 데모는 코어보다 짧다")
        void expectedSeconds_engines_webkitLongest() {
            // When / Then
            List<EngineQueue.EngineTask> core = EngineQueue.tasks("core", List.of(), true);
            List<EngineQueue.EngineTask> demo = EngineQueue.tasks("demo", List.of(), true);
            assertThat(EngineQueue.expectedSeconds(core.get(2))).isGreaterThan(EngineQueue.expectedSeconds(core.get(1)))
                    .isGreaterThan(EngineQueue.expectedSeconds(demo.get(2)));
            assertThat(EngineQueue.expectedSeconds(core.get(1)))
                    .isGreaterThan(EngineQueue.expectedSeconds(core.get(0)));
        }
    }

    @Nested
    @DisplayName("portBase 테스트")
    class PortBaseTest {

        @Test
        @DisplayName("엔진마다 기본 시작점이 다르다: 코어 5331·5341·5431, 데모 5351·5361·5451, 데모 공개 5371·5381·5471")
        void portBase_engines_distinctTable() {
            // When / Then
            assertThat(EngineQueue.ENGINES.stream()
                    .map(engine -> EngineQueue.portBase("core", engine, false))
                    .toList()).containsExactly(5331, 5341, 5431);
            assertThat(EngineQueue.ENGINES.stream()
                    .map(engine -> EngineQueue.portBase("demo", engine, false))
                    .toList()).containsExactly(5351, 5361, 5451);
            assertThat(EngineQueue.ENGINES.stream()
                    .map(engine -> EngineQueue.portBase("demo", engine, true))
                    .toList()).containsExactly(5371, 5381, 5471);
        }

    }

    @Nested
    @DisplayName("ports 테스트")
    class PortsTest {

        @Test
        @DisplayName("포트 변수가 없으면 엔진의 기본 시작점부터 빈 포트를 찾는다(데모는 두 포트)")
        void ports_noEnv_engineBases() {
            // Given
            EngineQueue.EngineTask task = EngineQueue.tasks("demo", List.of(), true)
                    .get(2);

            // When
            Map<String, String> env = EngineQueue.ports(task, name -> "", fakePorts());

            // Then
            assertThat(env).containsExactly(Map.entry("KASL_DEMO_E2E_PORT", "5451"),
                    Map.entry("KASL_DEMO_PUBLIC_E2E_PORT", "5471"));
        }

        @Test
        @DisplayName("KASL_E2E_PORT를 주어도 엔진 셋이 같은 포트를 받지 않는다: 준 값은 찾기의 시작점이다")
        void ports_givenEnv_startingPointOnly() {
            // Given
            IntUnaryOperator freeFrom = fakePorts();

            // When
            List<String> ports = new ArrayList<>();
            for (EngineQueue.EngineTask task : EngineQueue.tasks("core", List.of(), true)) {
                ports.add(EngineQueue.ports(task, name -> name.equals("KASL_E2E_PORT") ? "6001" : "", freeFrom)
                        .get("KASL_E2E_PORT"));
            }

            // Then
            assertThat(ports).containsExactly("6001", "6002", "6003");
        }

        @Test
        @DisplayName("포트 변수가 수가 아니면 사용법 오류다")
        void ports_invalid_usage() {
            // Given
            EngineQueue.EngineTask task = EngineQueue.tasks("core", List.of(), true)
                    .getFirst();

            // When / Then
            assertThatThrownBy(() -> EngineQueue.ports(task, name -> "abc", fakePorts()))
                    .isInstanceOf(DevToolException.class)
                    .hasMessageContaining("KASL_E2E_PORT");
        }
    }

    @Nested
    @DisplayName("childArgs 테스트")
    class ChildArgsTest {

        @Test
        @DisplayName("작업은 엔진 하나짜리 test ui다: 그 엔진의 프로젝트, 나머지 인자, 정한 일꾼 수")
        void childArgs_engine_singleEngineCommand() {
            // Given
            EngineQueue.EngineTask task = EngineQueue.tasks("demo", List.of(), true)
                    .get(2);

            // When / Then
            assertThat(EngineQueue.childArgs(task, List.of("e2e/a.spec.ts"), 2)).containsExactly("test", "ui", "demo",
                    "--project=webkit", "--project=public-webkit", "e2e/a.spec.ts", "--workers=2");
        }

        @Test
        @DisplayName("인자에 일꾼 수가 있으면 정한 수를 더하지 않는다")
        void childArgs_givenWorkers_kept() {
            // Given
            EngineQueue.EngineTask task = EngineQueue.tasks("core", List.of(), true)
                    .getFirst();

            // When / Then
            assertThat(EngineQueue.childArgs(task, List.of("-j", "1"), 3)).containsExactly("test", "ui", "core",
                    "--project=chromium", "-j", "1");
        }
    }

    @Nested
    @DisplayName("leftovers 테스트")
    class LeftoversTest {

        @Test
        @DisplayName("작업 프로세스의 pid가 든 브라우저 컨테이너만 고른다(다른 세션의 것, pid가 앞자리만 같은 것은 보지 않는다)")
        void leftovers_mixedNames_onlyChildPids() {
            // When
            List<String> found = EngineQueue.leftovers(List.of("kasl-dev-browsers-101-1", "kasl-dev-browsers-1011-1",
                    "kasl-dev-browsers-555-2", "demoe2e-abc-db", "kasl-dev-browsers-102-3"), List.of(101L, 102L));

            // Then
            assertThat(found).containsExactly("kasl-dev-browsers-101-1", "kasl-dev-browsers-102-3");
        }
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("예산이 CPU 11, 메모리 27GB이면 세 엔진이 함께 돌고, 작업마다 정한 일꾼 수·내부 표시·서로 다른 포트를 받는다")
        void run_vmBudget_allTogether(@TempDir Path logs) throws InterruptedException {
            // Given
            FakeLauncher launcher = new FakeLauncher(Map.of(), false, 3);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            EngineQueue queue = new EngineQueue(createSettings(VM, logs, Map.of(), List.of(), launcher),
                    new PrintStream(bytes, true, StandardCharsets.UTF_8));

            // When
            int code = queue.run(EngineQueue.tasks("core", List.of(), true), List.of());

            // Then
            String out = bytes.toString(StandardCharsets.UTF_8);
            assertThat(code).isEqualTo(Exit.OK);
            assertThat(launcher.started).containsExactly("ui-core-webkit", "ui-core-firefox", "ui-core-chromium");
            assertThat(launcher.args.get("ui-core-webkit")).endsWith("--project=webkit", "--workers=2");
            assertThat(launcher.args.get("ui-core-chromium")).endsWith("--project=chromium", "--workers=3");
            assertThat(launcher.env.values())
                    .allSatisfy(env -> assertThat(env).containsEntry(EngineQueue.PREBUILT_ENV, "1")
                            .doesNotContainKey("KASL_E2E_SKIP_BUILD"));
            assertThat(launcher.env.values()
                    .stream()
                    .map(env -> env.get("KASL_E2E_PORT"))
                    .toList()).containsExactly("5431", "5341", "5331");
            assertThat(out).contains("== 대기열 계획")
                    .contains("== ui-core-webkit 시작 (일꾼 2, 함께 도는 작업: ui-core-firefox, ui-core-chromium)")
                    .contains("== ui-core-chromium 통과 (")
                    .contains("== 요약")
                    .endsWith("test ui 통과" + System.lineSeparator());
            assertThat(logs.resolve("ui-core-firefox.log")).hasContent("ui-core-firefox 출력");
        }

        @Test
        @DisplayName("한 작업이 실패해도 나머지는 돌고, 종료 코드는 처음 실패한 작업의 것이며 실패한 작업의 기록 끝을 찍는다")
        void run_failures_firstFailureCode(@TempDir Path logs) throws InterruptedException {
            // Given
            // 예산이 작아 하나씩 돈다(예상 시간 순서: webkit, firefox, chromium)
            FakeLauncher launcher = new FakeLauncher(Map.of("ui-core-webkit", 5, "ui-core-chromium", 7), false, 3);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            EngineQueue queue = new EngineQueue(createSettings(TINY, logs, Map.of(), List.of(), launcher),
                    new PrintStream(bytes, true, StandardCharsets.UTF_8));

            // When
            int code = queue.run(EngineQueue.tasks("core", List.of(), true), List.of());

            // Then
            String out = bytes.toString(StandardCharsets.UTF_8);
            assertThat(code).isEqualTo(5);
            assertThat(launcher.started).containsExactly("ui-core-webkit", "ui-core-firefox", "ui-core-chromium");
            assertThat(out).contains("== ui-core-webkit 실패 (")
                    .contains("    실패한 테스트")
                    .contains("== ui-core-firefox 통과 (")
                    .contains("== ui-core-chromium 실패 (")
                    .contains("== ui-core-firefox 시작 (일꾼 2, 함께 도는 작업: 없음)")
                    .contains("test ui 실패 (기록: " + logs + ")");
        }

        @Test
        @DisplayName("일꾼 수를 인자로 주면 작업에 그 값을 그대로 넘기고 정한 수를 더하지 않는다")
        void run_givenWorkers_passedThrough(@TempDir Path logs) throws InterruptedException {
            // Given
            FakeLauncher launcher = new FakeLauncher(Map.of(), false, 3);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            EngineQueue queue = new EngineQueue(createSettings(VM, logs, Map.of(), List.of(), launcher),
                    new PrintStream(bytes, true, StandardCharsets.UTF_8));

            // When
            int code = queue.run(EngineQueue.tasks("demo", List.of(), true), List.of("--workers=1"));

            // Then
            assertThat(code).isEqualTo(Exit.OK);
            assertThat(launcher.args.values()).allSatisfy(args -> assertThat(args).endsWith("--workers=1")
                    .filteredOn(arg -> arg.startsWith("--workers"))
                    .hasSize(1));
            assertThat(bytes.toString(StandardCharsets.UTF_8)).contains("일꾼 1, 함께 도는 작업");
        }

        @Test
        @DisplayName("중단 신호면 도는 작업에 TERM을 보내고, 신호의 종료 코드로 끝나며, 작업 pid가 든 컨테이너만 남았다고 알린다")
        void run_signal_terminatesAndReportsOwnLeftovers(@TempDir Path logs) throws Exception {
            // Given
            FakeLauncher launcher = new FakeLauncher(Map.of(), true, 3);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            List<String> containers = List.of("kasl-dev-browsers-101-1", "kasl-dev-browsers-999-1");
            EngineQueue queue = new EngineQueue(createSettings(VM, logs, Map.of(), containers, launcher),
                    new PrintStream(bytes, true, StandardCharsets.UTF_8));
            int[] code = new int[1];
            Thread thread = new Thread(() -> {
                try {
                    code[0] = queue.run(EngineQueue.tasks("core", List.of(), true), List.of());
                } catch (InterruptedException e) {
                    Thread.currentThread()
                            .interrupt();
                }
            });
            thread.start();
            assertThat(launcher.allStarted.await(10, TimeUnit.SECONDS)).isTrue();

            // When
            queue.signal("TERM");
            thread.join(20_000);

            // Then
            String out = bytes.toString(StandardCharsets.UTF_8);
            assertThat(code[0]).isEqualTo(Exit.signal(15));
            assertThat(out).contains("== 중단 신호(TERM): 돌고 있는 작업 3개에")
                    .contains("남은 브라우저 컨테이너: kasl-dev-browsers-101-1 (")
                    .doesNotContain("kasl-dev-browsers-999-1")
                    .contains("test ui 중단 (TERM 신호");
        }
    }
}
