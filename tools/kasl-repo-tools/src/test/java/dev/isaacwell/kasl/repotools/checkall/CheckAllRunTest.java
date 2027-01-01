package dev.isaacwell.kasl.repotools.checkall;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.HostResources;
import dev.isaacwell.kasl.newsite.text.GuideText;
import dev.isaacwell.kasl.repotools.taskqueue.Budget;

/**
 * {@code check all}의 실행: 요약의 계산과 대기열. 단계를 Java 가짜로 바꿔 컨테이너·Gradle 없이 돈다.
 */
class CheckAllRunTest {

    /** 테스트의 가짜 단계. 적지 않은 단계는 아무것도 하지 않고 통과한다. */
    static final class Fakes implements StageTable {

        final Map<String, StageJob> jobs = new HashMap<>();
        StageJob prepare = io -> 0;
        ExpectedCheck expected = (io, step, log, file) -> 0;
        /** 단계가 끝난 순서. */
        final List<String> finished = Collections.synchronizedList(new ArrayList<>());
        /** 단계마다 받은 일꾼 수. */
        final Map<String, Integer> workers = new ConcurrentHashMap<>();

        Fakes put(String step, StageJob job) {
            jobs.put(step, job);
            return this;
        }

        @Override
        public StageJob job(String step, Options options, int workers) {
            this.workers.put(step, workers);
            StageJob job = jobs.getOrDefault(step, io -> 0);
            return io -> {
                int status = job.run(io);
                finished.add(step);
                return status;
            };
        }

        @Override
        public StageJob prepare(Stages.PrepareParts parts) {
            return prepare;
        }

        @Override
        public ExpectedCheck expected() {
            return expected;
        }
    }

    record Outcome(int code, String out) {

        /** 요약 표의 단계 이름(차례대로). */
        List<String> summaryOrder() {
            List<String> names = new ArrayList<>();
            boolean inSummary = false;
            for (String line : out.split("\n", -1)) {
                if (line.startsWith("== 요약")) {
                    inSummary = true;
                    continue;
                }
                if (inSummary) {
                    String name = line.split(" ", 2)[0];
                    names.add(name);
                    if (name.equals("전체")) {
                        break;
                    }
                }
            }
            return names;
        }

        /** 요약 표에서 그 이름의 줄. */
        String row(String name) {
            boolean inSummary = false;
            for (String line : out.split("\n", -1)) {
                if (line.startsWith("== 요약")) {
                    inSummary = true;
                } else if (inSummary && line.startsWith(name + " ")) {
                    return line;
                }
            }
            throw new AssertionError("요약에 없는 줄: " + name);
        }
    }

    private static CheckAllRun createRun(Path dir, Fakes fakes, PrintStream out, @Nullable Path expectedFile,
            Map<String, String> env, Set<String> removedEnv, String... args) throws Exception {
        Options options = Options.parse(List.of(args));
        CheckAllRun.Settings settings = new CheckAllRun.Settings(options, CheckAllRunTest::measuredPc, dir,
                dir.resolve("logs"),
                expectedFile,
                true, env, removedEnv, () -> "abc1234", List::of, List::of, Duration.ofMinutes(3), true, null);
        return new CheckAllRun(settings, fakes, out, new Cleanups());
    }

    private static Outcome run(Path dir, Fakes fakes, String... args) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        int code = createRun(dir, fakes, out, null, Map.of(), Set.of(), args).run();
        return new Outcome(code, text(bytes));
    }

    /** 모은 출력. 출력은 println·printf %n이라 OS의 줄바꿈(Windows는 CRLF)으로 끝나므로 비교하기 전에 {@code \n}으로 맞춘다. */
    private static String text(ByteArrayOutputStream bytes) {
        return bytes.toString(StandardCharsets.UTF_8)
                .replace(System.lineSeparator(), "\n");
    }

    private static StageTable.StageJob print(int status, String... lines) {
        return io -> {
            for (String line : lines) {
                io.log()
                        .println(line);
            }
            return status;
        };
    }

    /** CPU 12개, 쓸 수 있는 메모리 29GB인 리눅스 PC의 예산(CPU 11, 메모리 27GB): Chromium·Firefox 일꾼 3, WebKit 2. */
    static Stages.Measured measuredPc() {
        return new Stages.Measured(Budget.shared(11, 27), List.of());
    }

    /** 대기열의 가짜 작업: 성공·실패·77. */
    private static Fakes createQueueFakes() {
        return new Fakes().put("ui-core-chromium", io -> {
            Thread.sleep(300);
            return 0;
        })
                .put("ui-core-webkit", print(77, "SKIPPED: WebKit E2E: 이미지 없음"))
                .put("e2e", print(1, "깨졌다"));
    }

    @Nested
    @DisplayName("run 테스트: 요약의 계산")
    class RunSummaryTest {

        @Test
        @DisplayName("건너뛴 검사가 없으면 마지막 줄이 '가짜 단계 검사 통과' 그대로다")
        void run_noSkips_passesWithoutNote(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes();

            // When
            Outcome outcome = run(dir, fakes);

            // Then
            assertThat(outcome.code()).isZero();
            assertThat(outcome.out()).endsWith("\n가짜 단계 검사 통과\n")
                    .doesNotContain("건너뛴 검사");
        }

        @Test
        @DisplayName("가짜 단계의 결과는 '전체 검사 통과'로 적히지 않고 요약 머리에 가짜라고 적는다")
        void run_fake_isNotReportedAsRealCheck(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes();

            // When
            Outcome outcome = run(dir, fakes);

            // Then
            assertThat(outcome.out()).contains("[가짜 단계: 자기 검사. 실제 검사는 하나도 실행하지 않았습니다]")
                    .doesNotContain("전체 검사 통과");
        }

        @Test
        @DisplayName("--strict도 건너뛴 검사가 없으면 통과한다")
        void run_strictWithoutSkips_passes(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes();

            // When
            Outcome outcome = run(dir, fakes, "--strict");

            // Then
            assertThat(outcome.code()).isZero();
            assertThat(outcome.out()).contains("가짜 단계 검사 통과")
                    .doesNotContain("실패");
        }

        @Test
        @DisplayName("건너뛴 검사를 세어(같은 줄은 한 번) 요약과 마지막 줄에 적는다")
        void run_skippedChecks_areCountedOnce(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes()
                    .put("schema-sql",
                            print(0, "SKIPPED: squawk: 도구 없음", "SKIPPED: squawk: 도구 없음", "SKIPPED: 기준선: 없음"))
                    .put("ui-core-webkit", print(77, "SKIPPED: WebKit E2E: 이미지 없음"));

            // When
            Outcome outcome = run(dir, fakes, "--all-engines");

            // Then
            assertThat(outcome.code()).isZero();
            assertThat(outcome.row("schema-sql")).endsWith("0초  통과(건너뜀 2건)");
            assertThat(outcome.out()).contains("""

                    건너뛴 검사 3건:
                      ui-core-webkit: WebKit E2E: 이미지 없음
                      schema-sql: squawk: 도구 없음
                      schema-sql: 기준선: 없음

                    """)
                    .contains("== ui-core-webkit 건너뜀: WebKit E2E: 이미지 없음")
                    .endsWith("가짜 단계 검사 통과(건너뛴 검사 3건: ui-core-webkit,schema-sql)\n");
        }

        @Test
        @DisplayName("--strict는 건너뛴 검사가 있으면 실패한다")
        void run_strictWithSkips_fails(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes().put("schema-sql", print(0, "SKIPPED: 기준선: 없음"));

            // When
            Outcome outcome = run(dir, fakes, "--strict");

            // Then
            assertThat(outcome.code()).isEqualTo(1);
            assertThat(outcome.out())
                    .endsWith("가짜 단계 검사 실패(--strict): 실행한 단계는 통과했지만 건너뛴 검사 1건: schema-sql\n");
        }

        @Test
        @DisplayName("--strict는 --skip으로 뺀 단계도 건너뜀으로 센다")
        void run_strictWithSkipOption_countsSkippedStage(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes();

            // When
            Outcome outcome = run(dir, fakes, "--strict", "--skip", "schema-sql,ui-core-webkit,deploy");

            // Then
            assertThat(outcome.code()).isEqualTo(1);
            assertThat(outcome.out()).contains("  deploy: 단계 전체: --skip으로 뺐습니다");
            assertThat(outcome.row("deploy")).endsWith("0초  돌리지 않음(--skip)");
        }

        @Test
        @DisplayName("--fail-on-skipped는 선택한 단계 안에 건너뛴 검사가 있으면 실패한다")
        void run_failOnSkippedWithSkipInSelected_fails(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes().put("schema-sql", print(0, "SKIPPED: 기준선: 없음"));

            // When
            Outcome outcome = run(dir, fakes, "--fail-on-skipped", "--only", "schema-sql");

            // Then
            assertThat(outcome.code()).isEqualTo(1);
            assertThat(outcome.out()).contains("가짜 단계 검사 실패(--fail-on-skipped): ")
                    .contains("선택한 단계에서 건너뛴 검사가 있습니다: schema-sql (");
        }

        @Test
        @DisplayName("--fail-on-skipped는 --only로 뺀 단계를 건너뜀으로 세지 않아 통과한다")
        void run_failOnSkippedWithOnlyOption_ignoresExcludedStages(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes();

            // When
            Outcome outcome = run(dir, fakes, "--fail-on-skipped", "--only", "deploy");

            // Then
            assertThat(outcome.code()).isZero();
            assertThat(outcome.row("schema-sql")).endsWith("0초  돌리지 않음(--only)");
            assertThat(outcome.out()).contains("가짜 단계 검사 통과(건너뛴 검사 ");
        }

        @Test
        @DisplayName("--fail-on-skipped는 --skip으로 뺀 단계를 세지 않지만 선택한 단계의 건너뜀은 센다")
        void run_failOnSkippedWithSkipOption_countsOnlySelected(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes().put("ui-core-webkit", print(77, "SKIPPED: WebKit E2E: 이미지 없음"));

            // When
            Outcome outcome = run(dir, fakes, "--all-engines", "--fail-on-skipped", "--skip", "deploy");

            // Then
            assertThat(outcome.code()).isEqualTo(1);
            assertThat(outcome.out()).contains("선택한 단계에서 건너뛴 검사가 있습니다: ui-core-webkit (")
                    .doesNotContain("선택한 단계에서 건너뛴 검사가 있습니다: ui-core-webkit,deploy");
        }

        @Test
        @DisplayName("이유 없이 77로 끝난 단계도 기록의 마지막 줄을 이유로 건너뜀에 센다")
        void run_skippedWithoutReason_usesLastLogLine(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes().put("deploy", print(77, "이유를 내지 않았다"));

            // When
            Outcome outcome = run(dir, fakes);

            // Then
            assertThat(outcome.out()).contains("  deploy: 단계 전체: 이유를 내지 않았다");
        }

        @Test
        @DisplayName("실행한 단계가 하나도 없으면 오류(2)다")
        void run_nothingExecuted_isUsageError(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes().put("ui-core-webkit", print(77, "SKIPPED: WebKit E2E: 이미지 없음"))
                    .put("deploy", print(77, "이유를 내지 않았다"));

            // When
            Outcome outcome = run(dir, fakes, "--only", "ui-core-webkit,deploy");

            // Then
            assertThat(outcome.code()).isEqualTo(2);
            assertThat(outcome.out()).contains("오류: 실행한 단계가 하나도 없습니다(건너뛴 검사 ");
        }

        @Test
        @DisplayName("실패한 단계가 있으면 실패이고 기록의 끝을 찍으며 건너뜀도 함께 적는다")
        void run_failedStage_fails(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes().put("backend", print(1, "깨졌다"))
                    .put("deploy", print(77, "이유를 내지 않았다"));

            // When
            Outcome outcome = run(dir, fakes);

            // Then
            assertThat(outcome.code()).isEqualTo(1);
            assertThat(outcome.out())
                    .contains("== backend 실패 (0초, 기록: " + dir.resolve("logs/backend.log") + ")\n    깨졌다\n")
                    .endsWith("가짜 단계 검사 실패 (기록: " + dir.resolve("logs") + ", 건너뛴 검사 1건: deploy)\n")
                    .doesNotContain("검사 통과");
        }

        @Test
        @DisplayName("실패한 단계의 기록에 다시 돌린 테스트의 줄이 있으면 결과에 테스트 수를 적고 불안정 의심 테스트를 요약에 적되 실패로 끝난다")
        void run_rerunLines_countedAndReportedAsFailure(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes().put("ui-core-webkit", print(1, "  1) 메뉴 › 키보드로 연다",
                    "FLAKY: core-webkit: e2e/menu.spec.ts:10 메뉴 › 키보드로 연다 [core-webkit]",
                    "REPRODUCED: core-webkit: e2e/form.spec.ts:5 양식 › 보낸다 [core-webkit]",
                    "REPRODUCED: core-webkit: e2e/form.spec.ts:9 양식 › 고친다 [core-webkit]"));

            // When
            Outcome outcome = run(dir, fakes, "--only", "ui-core-webkit");

            // Then
            assertThat(outcome.code()).isEqualTo(1);
            assertThat(outcome.row("ui-core-webkit")).endsWith("실패(다시 돌린 테스트 3개: 재현 2, 불안정 의심 1)");
            assertThat(outcome.out()).contains("""

                    불안정 의심 테스트 1개(첫 실행에서 실패했고 기록을 켜고 다시 돌리자 통과했습니다. 실패로 셉니다):
                      ui-core-webkit: core-webkit: e2e/menu.spec.ts:10 메뉴 › 키보드로 연다 [core-webkit]
                    """)
                    .contains("가짜 단계 검사 실패");
        }

        @Test
        @DisplayName("실패한 단위 테스트의 이름은 뒤의 출력에 밀려 기록의 끝에 없어도 요약에 적고, 작업의 실패 줄은 세지 않는다")
        void run_failedUnitTests_listedInSummary(@TempDir Path dir) throws Exception {
            // Given
            List<String> lines = new ArrayList<>(List.of("> Task :kasl-core:test",
                    "PostTest > save 테스트 > 저장한다 FAILED", "    java.lang.AssertionError at PostTest.java:10",
                    "PostTest > save 테스트 > 저장한다 FAILED", "> Task :kasl-core:test FAILED"));
            lines.addAll(Collections.nCopies(30, "다른 모듈의 출력"));
            Fakes fakes = new Fakes().put("backend", print(1, lines.toArray(String[]::new)));

            // When
            Outcome outcome = run(dir, fakes, "--only", "backend");

            // Then
            assertThat(outcome.out()).contains("""

                    실패한 단위 테스트 1개:
                      backend: PostTest > save 테스트 > 저장한다
                    """);
        }

        @Test
        @DisplayName("첫 실행의 오류 문구는 다시 돌린 출력에 밀려 기록의 끝에 없어도 화면에 찍는다")
        void run_firstErrorLines_arePrinted(@TempDir Path dir) throws Exception {
            // Given
            List<String> lines = new ArrayList<>(List.of("FIRST-ERROR: e2e-firefox-default: a.spec.ts:3 회원 [firefox]",
                    "FIRST-ERROR: | Expected: visible"));
            lines.addAll(Collections.nCopies(30, "다시 돌린 출력"));
            Fakes fakes = new Fakes().put("e2e", print(1, lines.toArray(String[]::new)));

            // When
            Outcome outcome = run(dir, fakes, "--only", "e2e");

            // Then
            assertThat(outcome.out()).contains("""
                       첫 실행의 오류:
                        e2e-firefox-default: a.spec.ts:3 회원 [firefox]
                        | Expected: visible
                    """);
        }

        @Test
        @DisplayName("실패한 단계의 결과에 처음에 돌지 않은 테스트와 setup 실패를 따로 적고, setup뿐이면 테스트 0개라고 적지 않는다")
        void failureResult_setupAndNotRunFirst() {
            // When / Then
            assertThat(CheckAllRun.failureResult(List.of("x"))).isEqualTo("실패");
            assertThat(CheckAllRun.failureResult(List.of("SETUP: e2e-chromium-default: s [setup]: 다시 돌린 결과 통과",
                    "NOT-RUN-FIRST: e2e-chromium-default: a [chromium]: 다시 돌린 결과 통과",
                    "UNCONFIRMED: e2e-chromium-default: b [chromium]")))
                    .isEqualTo("실패(다시 돌린 테스트 2개: 재현 0, 불안정 의심 0, 확인 못 함 1, 처음에 돌지 않음 1; setup 실패 1개)");
            assertThat(CheckAllRun.failureResult(List.of("SETUP: e2e-chromium-default: s [setup]: 다시 돌린 결과 재현")))
                    .isEqualTo("실패(setup 실패 1개)");
        }

        @Test
        @DisplayName("--fail-fast는 실패한 앞 단계에서 멈추고 나머지를 '돌리지 않음'으로 적는다")
        void run_failFastInFrontStage_stops(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes().put("backend", print(1, "깨졌다"));

            // When
            Outcome outcome = run(dir, fakes, "--fail-fast");

            // Then
            assertThat(outcome.code()).isEqualTo(1);
            assertThat(outcome.out()).doesNotContain("== frontend")
                    .doesNotContain("== 대기열 계획");
            assertThat(outcome.row("frontend")).endsWith("0초  돌리지 않음(--fail-fast)");
            assertThat(outcome.row("ui-core-chromium")).endsWith("0초  돌리지 않음(--fail-fast)");
        }

        @Test
        @DisplayName("leaks는 backend와 함께 돌고, manual-operator는 그 앞에, frontend는 둘이 끝난 뒤에 돈다")
        void run_leaksWithBackend_runTogether(@TempDir Path dir) throws Exception {
            // Given: backend와 leaks가 서로 시작하기를 기다린다. 함께 돌지 않으면 기다림이 끝나지 않아 실패한다
            List<String> events = Collections.synchronizedList(new ArrayList<>());
            CountDownLatch backendStarted = new CountDownLatch(1);
            CountDownLatch leaksStarted = new CountDownLatch(1);
            Fakes fakes = new Fakes().put("manual-operator", io -> {
                events.add("manual-operator");
                return 0;
            })
                    .put("backend", io -> {
                        backendStarted.countDown();
                        boolean together = leaksStarted.await(10, TimeUnit.SECONDS);
                        events.add("backend");
                        return together ? 0 : 1;
                    })
                    .put("leaks", io -> {
                        leaksStarted.countDown();
                        boolean together = backendStarted.await(10, TimeUnit.SECONDS);
                        events.add("leaks");
                        return together ? 0 : 1;
                    })
                    .put("frontend", io -> {
                        events.add("frontend");
                        return 0;
                    });

            // When
            Outcome outcome = run(dir, fakes, "--only", "leaks,manual-operator,backend,frontend");

            // Then
            assertThat(outcome.code()).isZero();
            assertThat(events).hasSize(4);
            assertThat(events.getFirst()).isEqualTo("manual-operator");
            assertThat(events.subList(1, 3)).containsExactlyInAnyOrder("backend", "leaks");
            assertThat(events.getLast()).isEqualTo("frontend");
            assertThat(outcome.out()).contains("== backend 시작\n== leaks 시작 (함께 도는 단계: backend)\n");
            assertThat(outcome.summaryOrder()).startsWith("leaks", "manual-operator", "backend", "frontend");
        }

        @Test
        @DisplayName("--jobs 1이면 leaks와 backend도 하나씩 돈다")
        void run_jobsOne_runsFrontStagesOneByOne(@TempDir Path dir) throws Exception {
            // Given
            AtomicInteger running = new AtomicInteger();
            AtomicInteger most = new AtomicInteger();
            StageTable.StageJob counted = io -> {
                most.accumulateAndGet(running.incrementAndGet(), Math::max);
                Thread.sleep(200);
                running.decrementAndGet();
                return 0;
            };
            Fakes fakes = new Fakes().put("leaks", counted)
                    .put("backend", counted);

            // When
            Outcome outcome = run(dir, fakes, "--only", "leaks,backend", "--jobs", "1");

            // Then
            assertThat(outcome.code()).isZero();
            assertThat(most.get()).isEqualTo(1);
            assertThat(outcome.out()).doesNotContain("함께 도는 단계");
        }

        @Test
        @DisplayName("--fail-fast로 leaks가 실패하면 함께 돌던 backend는 끝까지 기다리고 frontend는 돌리지 않는다")
        void run_failFastInLeaks_waitsBackend(@TempDir Path dir) throws Exception {
            // Given
            CountDownLatch leaksFailed = new CountDownLatch(1);
            Fakes fakes = new Fakes().put("leaks", io -> {
                io.log()
                        .println("비밀 값");
                leaksFailed.countDown();
                return 1;
            })
                    .put("backend", io -> leaksFailed.await(10, TimeUnit.SECONDS) ? 0 : 1);

            // When
            Outcome outcome = run(dir, fakes, "--fail-fast");

            // Then
            assertThat(outcome.code()).isEqualTo(1);
            assertThat(fakes.finished).contains("leaks", "backend")
                    .doesNotContain("frontend");
            assertThat(outcome.row("backend")).endsWith("통과");
            assertThat(outcome.row("frontend")).endsWith("0초  돌리지 않음(--fail-fast)");
        }

        @Test
        @DisplayName("지울 환경 변수는 단계의 명령에 닿지 않고 나머지는 닿는다")
        void run_removedEnv_doesNotReachStageCommands(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes().put("schema-sql", io -> io.exec(FakeProcess.command("env", "HOME"))
                    + io.exec(FakeProcess.command("env", "PATH")));
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);
            CheckAllRun run = createRun(dir, fakes, out, null, System.getenv(), Set.of("HOME"), "--only",
                    "schema-sql");

            // When
            run.run();

            // Then: 가짜 단계(Java)는 기록에 OS의 기본 문자셋으로 쓴다(Windows는 MS949). 검사와 같은 읽기로 본다
            assertThat(CheckAllRun.readLines(dir.resolve("logs/schema-sql.log"))).contains("HOME=(none)")
                    .doesNotContain("PATH=(none)");
        }

        @Test
        @DisplayName("통과한 단계의 '돌지 않은 검사'가 고정값과 다르면 그 단계가 실패한다")
        void run_expectedCheckFails_failsStage(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes();
            AtomicInteger checked = new AtomicInteger();
            fakes.expected = (io, step, log, file) -> {
                checked.incrementAndGet();
                io.log()
                        .println("실행 순서대로 8건, 기대 7건");
                return 1;
            };
            Path expected = Files.writeString(dir.resolve("check-expected.txt"), "playwright ui-core-chromium 7\n");
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);
            CheckAllRun run = createRun(dir, fakes, out, expected, Map.of(), Set.of(), "--only", "ui-core-chromium");

            // When
            int code = run.run();

            // Then
            assertThat(code).isEqualTo(1);
            assertThat(bytes.toString(StandardCharsets.UTF_8)).contains("== ui-core-chromium 실패")
                    .contains("    실행 순서대로 8건, 기대 7건");
        }

        @Test
        @DisplayName("단계 안의 예외는 기록에 적고 그 단계를 실패로 적는다")
        void run_jobThrows_failsStage(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes().put("leaks", io -> {
                throw new IllegalStateException("터졌습니다");
            });

            // When
            Outcome outcome = run(dir, fakes, "--only", "leaks");

            // Then
            assertThat(outcome.code()).isEqualTo(1);
            assertThat(outcome.out()).contains("    오류: java.lang.IllegalStateException: 터졌습니다");
        }

        @Test
        @DisplayName("자원 기록을 켜면 resources.log를 남기고 요약의 '전체' 줄 뒤에 단계별 CPU를 적는다(판정은 그대로)")
        void run_withResources_logsAndSummarizes(@TempDir Path dir) throws Exception {
            // Given
            // 표본은 단계가 시작한 뒤에 읽고, 단계는 그 표본이 기록에 적힐 때까지 끝나지 않는다(시간에 기대지 않는다)
            CountDownLatch started = new CountDownLatch(1);
            Path resourceLog = dir.resolve("logs/resources.log");
            Fakes fakes = new Fakes().put("leaks", io -> {
                started.countDown();
                Instant limit = Instant.now()
                        .plusSeconds(30);
                while (!(Files.exists(resourceLog) && Files.readString(resourceLog)
                        .contains("| leaks |")) && Instant.now()
                                .isBefore(limit)) {
                    Thread.sleep(20);
                }
                return 0;
            });
            ResourceProbe probe = () -> {
                try {
                    started.await(30, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread()
                            .interrupt();
                }
                return new ResourceProbe.Sample(0.5, new HostResources.Memory(8L << 30, "MemAvailable"), List.of(),
                        null);
            };
            Options options = Options.parse(List.of("--only", "leaks"));
            CheckAllRun.Settings settings = new CheckAllRun.Settings(options, CheckAllRunTest::measuredPc, dir,
                    dir.resolve("logs"), null,
                    true, Map.of(), Set.of(), () -> "abc1234", List::of, List::of, Duration.ofMinutes(3), true, probe);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();

            // When
            int code = new CheckAllRun(settings, fakes, new PrintStream(bytes, true, StandardCharsets.UTF_8),
                    new Cleanups()).run();

            // Then
            assertThat(code).isZero();
            String out = text(bytes);
            String section = "자원(30초마다, 기록: " + dir.resolve("logs/resources.log") + ". 판정에는 쓰지 않습니다):\n"
                    + "  leaks            이 PC CPU 평균 50%·최고 50%(표본 1개)\n";
            assertThat(out).contains(section);
            assertThat(out.indexOf(section)).isGreaterThan(out.indexOf("\n전체 "));
            assertThat(Files.readString(resourceLog)).contains("| CPU 50% 메모리 8.0GB | leaks |");
        }

        @Test
        @DisplayName("커밋되지 않은 생성 파일이 있으면 요약에 알림과 목록을 적고, 통과는 그대로다")
        void run_uncommittedGenerated_noticesWithoutFailing(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes().put("leaks", io -> 0);
            Options options = Options.parse(List.of("--only", "leaks"));
            CheckAllRun.Settings settings = new CheckAllRun.Settings(options, CheckAllRunTest::measuredPc, dir,
                    dir.resolve("logs"), null, true, Map.of(), Set.of(), () -> "abc1234", List::of,
                    () -> List.of("frontend/packages/kasl/src/api/generated/schema.ts"), Duration.ofMinutes(3), true,
                    null);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();

            // When
            int code = new CheckAllRun(settings, fakes, new PrintStream(bytes, true, StandardCharsets.UTF_8),
                    new Cleanups()).run();

            // Then
            assertThat(code).isZero();
            assertThat(text(bytes)).contains(CheckAllRun.UNCOMMITTED_GENERATED + "\n"
                    + "  frontend/packages/kasl/src/api/generated/schema.ts\n")
                    .contains("가짜 단계 검사 통과");
        }
    }

    @Nested
    @DisplayName("run 테스트: 대기열")
    class RunQueueTest {

        @Test
        @DisplayName("계획 표를 먼저 찍고 작업마다 성공·실패·77을 그대로 세며 건너뜀을 마지막 줄에 적는다")
        void run_queue_countsEachResult(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = createQueueFakes();

            // When
            Outcome outcome = run(dir, fakes, "--all-engines");

            // Then
            assertThat(outcome.code()).isEqualTo(1);
            assertThat(outcome.out())
                    .endsWith("가짜 단계 검사 실패 (기록: " + dir.resolve("logs") + ", 건너뛴 검사 1건: ui-core-webkit)\n")
                    .contains("== 대기열 계획 (예산: CPU 11, 메모리 27.0GB, 동시 작업 수는 예산으로 정함)\n")
                    .contains("== e2e 시작 (함께 도는 작업 없음)\n")
                    .contains("== ui-core-webkit 시작 (일꾼 2, 함께 도는 작업: e2e)\n")
                    .contains("== new-site 통과");
            assertThat(outcome.out()
                    .indexOf("== 대기열 계획")).isLessThan(outcome.out()
                            .indexOf("== ui-core-webkit 시작"));
        }

        @Test
        @DisplayName("요약은 끝난 순서가 아니라 단계 순서이고 시작 시각·일꾼 수와 실제 소요된 시간을 적는다")
        void run_queue_summaryIsInStageOrder(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = createQueueFakes();

            // When
            Outcome outcome = run(dir, fakes, "--all-engines");

            // Then
            assertThat(outcome.summaryOrder()).containsExactly("leaks", "manual-operator", "backend", "frontend",
                    "(준비)", "ui-core-chromium", "ui-core-firefox", "ui-core-webkit", "ui-demo-chromium",
                    "ui-demo-firefox", "ui-demo-webkit", "e2e", "new-site", "upgrade", "deploy", "code", "schema-sql",
                    "public-api", "dependency-locks", "전체");
            assertThat(outcome.row("e2e")).matches("e2e +\\+\\d+초 +\\d+초  실패");
            assertThat(outcome.row("ui-core-webkit")).matches("ui-core-webkit +\\+\\d+초  일꾼 2 +\\d+초  건너뜀");
            assertThat(outcome.row("ui-core-chromium")).contains("일꾼 3");
            assertThat(outcome.out())
                    .containsPattern("전체 +\\d+초  \\(실제 소요된 시간 0분 \\d+초\\. 단계 시간의 합 \\d+초, 동시 작업 수는 예산으로\\)");
        }

        @Test
        @DisplayName("요약의 칸은 한글이 든 줄과 가장 긴 이름의 줄에서 같은 자리에 선다")
        void summaryLine_columnsAlign() {
            // When
            String prepare = CheckAllRun.summaryLine("(준비)", "+300초", 0, 12, "통과");
            String longest = CheckAllRun.summaryLine("ui-core-chromium", "+1200초", 3, 701, "통과");

            // Then
            assertThat(GuideText.columns(prepare)).isEqualTo(GuideText.columns(longest));
            assertThat(longest).isEqualTo("ui-core-chromium   +1200초  일꾼 3    701초  통과");
        }

        @Test
        @DisplayName("--jobs 1은 예상 시간이 긴 순서대로 하나씩 돌리고 일꾼 수는 혼자 돌 때의 값이다")
        void run_oneJob_runsInEstimateOrder(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = createQueueFakes();

            // When
            Outcome outcome = run(dir, fakes, "--all-engines", "--jobs", "1");

            // Then
            assertThat(fakes.finished).containsSubsequence("e2e", "ui-core-webkit", "ui-core-firefox",
                    "ui-core-chromium", "new-site", "ui-demo-firefox", "dependency-locks", "ui-demo-webkit",
                    "ui-demo-chromium", "deploy", "upgrade", "code", "schema-sql");
            assertThat(outcome.out()).contains("== ui-core-chromium 시작 (일꾼 4, 함께 도는 작업 없음)\n")
                    .contains("동시 작업 최대 1개(--jobs 1)")
                    .doesNotContain("함께 도는 작업: ");
        }

        @Test
        @DisplayName("--jobs 2는 동시에 도는 작업을 둘까지로 막는다")
        void run_twoJobs_capsConcurrentTasks(@TempDir Path dir) throws Exception {
            // Given: 처음 둘은 서로를 기다린다(함께 돌지 않으면 시간 초과로 1이 남는다)
            AtomicInteger running = new AtomicInteger();
            AtomicInteger max = new AtomicInteger();
            CountDownLatch both = new CountDownLatch(2);
            Fakes fakes = new Fakes();
            for (String step : Stages.QUEUE) {
                fakes.put(step, io -> {
                    max.accumulateAndGet(running.incrementAndGet(), Math::max);
                    both.countDown();
                    both.await(10, TimeUnit.SECONDS);
                    running.decrementAndGet();
                    return 0;
                });
            }

            // When
            Outcome outcome = run(dir, fakes, "--all-engines", "--jobs", "2");

            // Then
            assertThat(outcome.code()).isZero();
            assertThat(max.get()).isEqualTo(2);
            assertThat(outcome.out()).contains("== ui-core-webkit 시작 (일꾼 2, 함께 도는 작업: e2e)");
        }

        @Test
        @DisplayName("화면 E2E 작업은 계획이 정한 일꾼 수를 받고 KASL_E2E_CONCURRENT는 주지 않는다")
        void run_queue_passesPlannedWorkers(@TempDir Path dir) throws Exception {
            // Given
            Map<String, String> seen = new ConcurrentHashMap<>();
            Fakes fakes = new Fakes();
            for (String step : List.of("ui-core-chromium", "ui-demo-webkit", "e2e")) {
                fakes.put(step, io -> {
                    seen.put(step, io.childEnv()
                            .getOrDefault("KASL_E2E_CONCURRENT", "없음"));
                    return 0;
                });
            }

            // When
            run(dir, fakes, "--only", "ui-core-chromium,ui-demo-webkit,e2e");

            // Then
            assertThat(fakes.workers).containsExactlyInAnyOrderEntriesOf(
                    Map.of("ui-core-chromium", 3, "ui-demo-webkit", 2, "e2e", 0));
            assertThat(seen).containsExactlyInAnyOrderEntriesOf(
                    Map.of("ui-core-chromium", "없음", "ui-demo-webkit", "없음", "e2e", "없음"));
        }

        @Test
        @DisplayName("--only의 묶음 이름 ui-core는 그 세 작업만 돌리고 나머지는 --only로 적는다")
        void run_onlyGroup_runsGroupTasks(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes();

            // When
            Outcome outcome = run(dir, fakes, "--all-engines", "--only", "ui-core");

            // Then
            assertThat(outcome.code()).isZero();
            assertThat(fakes.finished).containsExactlyInAnyOrder("ui-core-chromium", "ui-core-firefox",
                    "ui-core-webkit");
            assertThat(outcome.row("ui-demo-webkit")).endsWith("0초  돌리지 않음(--only)");
            assertThat(outcome.row("ui-core-webkit")).endsWith("통과");
        }

        @Test
        @DisplayName("기본 실행은 Firefox·WebKit의 화면 E2E를 돌리지 않고, 건너뛴 검사로 세지 않으며, 돌린 엔진과 돌리지 않은 엔진을 한 줄로 알린다")
        void run_default_chromiumOnlyWithNotice(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes();

            // When
            Outcome outcome = run(dir, fakes, "--fail-on-skipped");

            // Then
            assertThat(outcome.code()).isZero();
            assertThat(fakes.finished).contains("ui-core-chromium", "ui-demo-chromium", "e2e")
                    .doesNotContain("ui-core-firefox", "ui-core-webkit", "ui-demo-firefox", "ui-demo-webkit");
            assertThat(outcome.row("ui-core-webkit")).endsWith("0초  돌리지 않음(기본은 Chromium)");
            assertThat(outcome.out()).containsOnlyOnce(
                    "\n브라우저 엔진: 화면 E2E Chromium, 실제 서버 E2E Chromium. Firefox·WebKit은 돌리지 않았습니다(릴리스 전에는 --strict나 --all-engines로 세 엔진을 돌립니다)\n")
                    .endsWith("\n가짜 단계 검사 통과\n");
        }

        @Test
        @DisplayName("엔진 줄은 고른 단계에 맞춰 적고, 화면 E2E와 실제 서버 E2E를 고르지 않으면 없다")
        void engineLine_followsSelection() throws Exception {
            // When, Then
            assertThat(CheckAllRun.engineLine(Options.parse(List.of("--strict"))))
                    .isEqualTo("브라우저 엔진: 화면 E2E Chromium·Firefox·WebKit, 실제 서버 E2E Chromium·Firefox·WebKit");
            assertThat(CheckAllRun.engineLine(Options.parse(List.of("--only", "ui-core-webkit"))))
                    .startsWith("브라우저 엔진: 화면 E2E WebKit. Chromium·Firefox는 돌리지 않았습니다(");
            assertThat(CheckAllRun.engineLine(Options.parse(List.of("--only", "deploy")))).isNull();
        }

        @Test
        @DisplayName("돌지 않은 검사는 e2e가 돌린 엔진에 맞는 고정값과 비교한다(하나면 e2e-chromium, 셋이면 e2e)")
        void run_e2e_comparesWithScopeExpectation(@TempDir Path dir) throws Exception {
            // Given
            List<String> names = Collections.synchronizedList(new ArrayList<>());
            Fakes fakes = new Fakes();
            fakes.expected = (io, name, log, file) -> {
                names.add(name);
                return 0;
            };
            PrintStream out = new PrintStream(OutputStream.nullOutputStream(), true, StandardCharsets.UTF_8);

            // When
            createRun(dir, fakes, out, dir.resolve("expected.txt"), Map.of(), Set.of(), "--only", "e2e").run();
            createRun(dir, fakes, out, dir.resolve("expected.txt"), Map.of(), Set.of(), "--only", "e2e",
                    "--all-engines").run();

            // Then
            assertThat(names).containsExactly("e2e-chromium", "e2e");
        }

        @Test
        @DisplayName("두 작업이 잇달아 끝나도 대기열의 다음 작업을 시작한다")
        void run_twoTasksFinishTogether_startsNextTask(@TempDir Path dir) throws Exception {
            // Given: ui-core-chromium의 끝을 알리는 동안(진행 줄을 찍는 동안) e2e도 끝나 그 끝남이 대기열에 쌓인다.
            // 둘째 끝남은 다음 순회가 처리한다. 그래도 new-site가 돌아야 한다
            CountDownLatch chromiumReported = new CountDownLatch(1);
            List<Thread> e2eThread = Collections.synchronizedList(new ArrayList<>());
            Fakes fakes = new Fakes().put("e2e", io -> {
                e2eThread.add(Thread.currentThread());
                chromiumReported.await(10, TimeUnit.SECONDS);
                return 0;
            });
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            OutputStream hook = new OutputStream() {

                @Override
                public void write(int b) {
                    bytes.write(b);
                }

                @Override
                public void write(byte[] buffer, int offset, int length) {
                    bytes.write(buffer, offset, length);
                    if (chromiumReported.getCount() > 0 && bytes.toString(StandardCharsets.UTF_8)
                            .contains("== ui-core-chromium 통과")) {
                        chromiumReported.countDown();
                        try {
                            // e2e의 스레드가 끝났으면 그 끝남은 이미 대기열에 있다
                            while (e2eThread.isEmpty()) {
                                Thread.onSpinWait();
                            }
                            e2eThread.get(0)
                                    .join(10_000);
                        } catch (InterruptedException e) {
                            Thread.currentThread()
                                    .interrupt();
                        }
                    }
                }
            };
            PrintStream out = new PrintStream(hook, true, StandardCharsets.UTF_8);

            // When
            int code = createRun(dir, fakes, out, null, Map.of(), Set.of(), "--jobs", "2", "--only",
                    "ui-core-chromium,e2e,new-site").run();

            // Then
            assertThat(code).isZero();
            assertThat(fakes.finished).contains("new-site");
            assertThat(bytes.toString(StandardCharsets.UTF_8)).contains("== new-site 통과");
        }

        @Test
        @DisplayName("--fail-fast는 다음 작업을 시작하지 않고 돌고 있던 작업은 끝까지 기다린다")
        void run_failFastInQueue_waitsRunningTasks(@TempDir Path dir) throws Exception {
            // Given
            CountDownLatch e2eFailed = new CountDownLatch(1);
            Fakes fakes = createQueueFakes().put("ui-core-chromium", io -> {
                e2eFailed.await(10, TimeUnit.SECONDS);
                Thread.sleep(500);
                return 0;
            })
                    .put("e2e", io -> {
                        io.log()
                                .println("깨졌다");
                        e2eFailed.countDown();
                        return 1;
                    });

            // When
            Outcome outcome = run(dir, fakes, "--jobs", "2", "--fail-fast");

            // Then
            assertThat(outcome.code()).isEqualTo(1);
            assertThat(outcome.row("deploy")).endsWith("0초  돌리지 않음(--fail-fast)");
            assertThat(outcome.out()).doesNotContain("== deploy 시작")
                    .contains("== e2e 실패 (0초, 기록: " + dir.resolve("logs/e2e.log") + ")\n    깨졌다\n")
                    .contains("== ui-core-chromium 통과");
        }

        @Test
        @DisplayName("실패한 작업이 있어도 나머지 작업은 끝까지 돈다")
        void run_failedTask_othersContinue(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = createQueueFakes();

            // When
            Outcome outcome = run(dir, fakes, "--jobs", "2");

            // Then
            assertThat(outcome.code()).isEqualTo(1);
            assertThat(fakes.finished).contains("dependency-locks", "ui-demo-chromium", "deploy");
        }

        @Test
        @DisplayName("준비가 실패하면 그것을 읽는 작업은 실패로 적고 돌리지 않는다")
        void run_prepareFails_failsDependentTasks(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = createQueueFakes();
            fakes.prepare = print(1, "준비가 깨졌다");

            // When
            Outcome outcome = run(dir, fakes);

            // Then
            assertThat(outcome.row("(준비)")).endsWith("0초  실패");
            assertThat(outcome.row("ui-demo-chromium")).endsWith("0초  실패(준비 실패)");
            assertThat(outcome.out()).doesNotContain("== ui-demo-chromium 시작");
        }

        @Test
        @DisplayName("준비가 필요 없는 작업은 준비가 실패해도 돈다")
        void run_prepareFails_runsIndependentTasks(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = createQueueFakes();
            fakes.prepare = print(1, "준비가 깨졌다");

            // When
            Outcome outcome = run(dir, fakes);

            // Then
            assertThat(outcome.out()).contains("== 준비 실패 (0초, 기록: " + dir.resolve("logs/prepare.log") + ")")
                    .contains("== deploy 통과");
        }

        @Test
        @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Windows에는 한 프로세스에 보내는 TERM이 없습니다: 프로세스 끄기는 정리 기회 없이 바로 끝내고, "
                + "단계가 정리할 기회는 콘솔의 Ctrl+C가 모든 프로세스에 함께 가는 것뿐이라 테스트가 흉내 낼 수 없습니다(windows.md 14절)")
        @DisplayName("중단 신호를 받으면 작업의 정리를 기다린 뒤 요약을 찍고 143으로 끝나며 다음 작업을 시작하지 않는다")
        void run_terminated_waitsForTaskCleanup(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes().put("ui-core-chromium",
                    io -> io.exec(FakeProcess.command("trap", dir.toString())));
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);
            CheckAllRun run = createRun(dir, fakes, out, null, Map.of(), Set.of(), "--jobs", "1", "--only",
                    "ui-core-chromium,schema-sql");
            AtomicInteger code = new AtomicInteger(-1);
            Thread runner = Thread.ofPlatform()
                    .start(() -> {
                        try {
                            code.set(run.run());
                        } catch (InterruptedException e) {
                            Thread.currentThread()
                                    .interrupt();
                        }
                    });
            Instant limit = Instant.now()
                    .plusSeconds(30);
            while (!Files.exists(dir.resolve("started")) && Instant.now()
                    .isBefore(limit)) {
                Thread.sleep(50);
            }

            // When
            run.signal("TERM");
            runner.join(30_000);

            // Then
            assertThat(code.get()).isEqualTo(143);
            assertThat(dir.resolve("cleaned")).exists();
            Outcome outcome = new Outcome(code.get(), text(bytes));
            assertThat(outcome.row("schema-sql")).endsWith("0초  돌리지 않음(중단)");
            assertThat(outcome.out()).contains("== 중단 신호(TERM): 돌고 있는 단계 1개에 TERM을 보내고 정리를 기다립니다")
                    .contains("== ui-core-chromium 중단됨")
                    .endsWith("가짜 단계 검사 중단 (TERM 신호, 기록: " + dir.resolve("logs") + ")\n")
                    .doesNotContain("== schema-sql 시작");
        }

        @Test
        @DisplayName("두 번째 신호를 받으면 정리를 더 기다리지 않고 KILL한다")
        void run_secondSignal_kills(@TempDir Path dir) throws Exception {
            // Given
            Fakes fakes = new Fakes().put("ui-core-chromium",
                    io -> io.exec(FakeProcess.command("trap", dir.toString())));
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);
            CheckAllRun run = createRun(dir, fakes, out, null, Map.of(), Set.of(), "--only", "ui-core-chromium");
            AtomicInteger code = new AtomicInteger(-1);
            Thread runner = Thread.ofPlatform()
                    .start(() -> {
                        try {
                            code.set(run.run());
                        } catch (InterruptedException e) {
                            Thread.currentThread()
                                    .interrupt();
                        }
                    });
            Instant limit = Instant.now()
                    .plusSeconds(30);
            while (!Files.exists(dir.resolve("started")) && Instant.now()
                    .isBefore(limit)) {
                Thread.sleep(50);
            }

            // When
            run.signal("INT");
            run.signal("INT");
            runner.join(30_000);

            // Then
            assertThat(code.get()).isEqualTo(130);
            assertThat(bytes.toString(StandardCharsets.UTF_8))
                    .contains("== 정리를 더 기다리지 않습니다: 남은 프로세스를 KILL합니다(컨테이너가 남을 수 있습니다)");
        }
    }

    @Nested
    @DisplayName("readLines 테스트")
    class ReadLinesTest {

        @Test
        @DisplayName("깨진 UTF-8도 읽고 마지막 줄바꿈 뒤의 빈 줄은 세지 않는다")
        void readLines_brokenUtf8_isRead(@TempDir Path dir) throws Exception {
            // Given
            Path log = Files.write(dir.resolve("a.log"), new byte[]{'a', '\n', (byte) 0xff, 'b', '\n'});

            // When
            List<String> lines = CheckAllRun.readLines(log);

            // Then
            assertThat(lines).hasSize(2);
            Matcher matcher = Pattern.compile("b$")
                    .matcher(lines.getLast());
            assertThat(matcher.find()).isTrue();
        }

        @Test
        @DisplayName("CRLF로 적힌 기록도 줄 끝의 CR 없이 읽는다(Windows의 println)")
        void readLines_crlf_withoutCarriageReturn(@TempDir Path dir) throws Exception {
            // Given
            Path log = Files.writeString(dir.resolve("a.log"), "SKIPPED: 하나\r\n둘\r\n", StandardCharsets.UTF_8);

            // When
            List<String> lines = CheckAllRun.readLines(log);

            // Then
            assertThat(lines).containsExactly("SKIPPED: 하나", "둘");
        }
    }
}
