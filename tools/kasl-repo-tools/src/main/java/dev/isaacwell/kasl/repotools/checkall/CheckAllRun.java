package dev.isaacwell.kasl.repotools.checkall;

import java.io.PrintStream;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Skips;
import dev.isaacwell.kasl.newsite.text.GuideText;
import dev.isaacwell.kasl.repotools.e2econtainer.EngineScope;
import dev.isaacwell.kasl.repotools.e2econtainer.FailedRerun;
import dev.isaacwell.kasl.repotools.taskqueue.QueueRunner;
import dev.isaacwell.kasl.repotools.taskqueue.Scheduler;
import dev.isaacwell.kasl.repotools.taskqueue.TaskLogs;

/**
 * 단계를 돌리고 요약을 찍는다. 앞 단계를 차례로(leaks는 backend와 함께), 준비를 한 번, 대기열 작업을 예산에 맞춰 함께 돌린다({@link CheckAllCommand}의 "도는 순서").
 *
 * <p>
 * 진행 줄과 요약은 이 객체를 돌리는 스레드 하나만 찍는다. 단계를 띄우고 끝나기와 중단 신호를 기다리는 것은 {@link QueueRunner}가 한다(단계마다 스레드 하나, {@link StageIo}). 이
 * 클래스는 대기열의 계획({@link Scheduler})을 찍고 그 계산대로 작업을 시작하며 결과·요약을 맡는다.
 */
final class CheckAllRun {

    /** 요약에 적는 실패한 단위 테스트의 최대 수. */
    private static final int MAX_FAILED_TESTS = 50;

    private static final Pattern FAILED_TEST = Pattern.compile("(\\S.* > .*\\S) FAILED");

    /**
     * 한 번의 실행에 필요한 값.
     *
     * @param budget
     *            대기열의 예산. 대기열을 시작할 때 한 번 부른다(앞 단계의 테스트 JVM과 실행 스크립트의 Gradle 데몬이 쓰던 메모리가 풀린 뒤에 잰다). 알리는 줄은 계획 표 앞에 찍는다
     * @param logs
     *            단계의 기록 폴더({@code build/check-all}, 가짜 단계는 {@code <가짜 폴더>/logs})
     * @param expectedFile
     *            "돌지 않은 검사"의 고정값. 없으면 비교하지 않는다
     * @param fake
     *            가짜 단계인가(요약과 마지막 줄의 글자가 다르다)
     * @param env
     *            물려받은 환경 변수
     * @param removedEnv
     *            단계에 넘기지 않을 환경 변수({@code KASL_*})
     * @param commit
     *            요약 머리의 커밋({@code git rev-parse --short HEAD}, 없으면 {@code 커밋 없음})
     * @param leftovers
     *            중단된 뒤 남은 이 검사의 컨테이너 이름
     * @param uncommittedGenerated
     *            커밋되지 않은 생성 파일(git이 없으면 빈 목록). 요약에 알리기만 하고 실패로 보지 않는다: check all은 커밋 전에 돌리는 것이라 커밋되지 않은 파일이 있는 것이 정상이다.
     *            생성 파일의 엄격 모드도 커밋이 아니라 실행 전의 작업 트리와 비교한다
     * @param cleanupLimit
     *            중단 신호 뒤 단계의 정리를 기다리는 시간(180초)
     * @param stagesDetached
     *            단계가 새 세션에서 도는가({@code setsid}). 아니면 터미널의 Ctrl+C(INT)가 단계에도 바로 닿으므로 INT에는 TERM을 더 보내지 않는다. 더 보내면 두 번째
     *            신호로 읽혀 하위 명령이 정리 없이 끝난다
     * @param resources
     *            자원 기록이 읽을 곳({@link ResourceLog}). null이면 기록하지 않는다(JUnit)
     */
    record Settings(Options options, Supplier<Stages.Measured> budget, Path root, Path logs,
            @Nullable Path expectedFile, boolean fake,
            Map<String, String> env, Set<String> removedEnv, Supplier<String> commit,
            Supplier<List<String>> leftovers, Supplier<List<String>> uncommittedGenerated, Duration cleanupLimit,
            boolean stagesDetached,
            @Nullable ResourceProbe resources) {
    }

    /** 요약의 알림: 커밋되지 않은 생성 파일(실패는 아니다). */
    static final String UNCOMMITTED_GENERATED = "알림: 커밋되지 않은 생성 파일이 있습니다(실패는 아닙니다. 빌드가 다시 만든 파일이면 함께 커밋하세요):";

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final Settings settings;
    private final Options options;
    private final StageTable table;
    private final PrintStream out;
    private final Cleanups cleanups;
    private final QueueRunner runner;
    private final Map<String, Long> startedAt = new HashMap<>();
    private final Map<String, Integer> workersOf = new HashMap<>();
    private final Map<String, String> result = new HashMap<>();
    private final Map<String, Long> seconds = new HashMap<>();
    private final Map<String, List<String>> stepSkips = new HashMap<>();
    private final Map<String, List<String>> stepFlaky = new HashMap<>();
    private final Map<String, List<String>> stepFailedTests = new HashMap<>();
    private boolean failed;
    private int executed;
    private @Nullable String stopReason;
    /** 실행을 시작한 때(요약의 시작 시각 +초). */
    private long wallStarted;
    /** 대기열의 계산. 대기열이 도는 동안만 있다. */
    private @Nullable Scheduler queue;
    /** 대기열을 돌렸는가(요약의 "전체" 줄에 상한을 적는다). */
    private boolean queued;
    private @Nullable String prepResult;
    private long prepSeconds;
    private String prepParts = "";
    private Stages.PrepareParts parts = new Stages.PrepareParts(false, false, false, false, false, false);

    CheckAllRun(Settings settings, StageTable table, PrintStream out, Cleanups cleanups) {
        this.settings = settings;
        this.options = settings.options();
        this.table = table;
        this.out = out;
        this.cleanups = cleanups;
        this.runner = new QueueRunner(settings.cleanupLimit(), settings.stagesDetached(), "check-all-",
                new QueueRunner.Listener() {
                    @Override
                    public void finished(String task, int status, boolean interrupted) {
                        finish(task, status, interrupted);
                    }

                    @Override
                    public void interrupting(String signal, int running) {
                        onSignal(signal, running);
                    }

                    @Override
                    public void killing() {
                        out.println("== 정리를 더 기다리지 않습니다: 남은 프로세스를 KILL합니다(컨테이너가 남을 수 있습니다)");
                        out.flush();
                    }
                });
    }

    /** 중단 신호(INT, TERM, HUP). 어느 스레드에서 불러도 된다(신호 처리 스레드). */
    void signal(String name) {
        runner.signal(name);
    }

    /** 이 프로세스가 받는 중단 신호를 이 실행으로 돌린다({@link QueueRunner#interceptSignals}). 끝나면 닫는다. */
    Cleanups.Registration interceptSignals() {
        return runner.interceptSignals();
    }

    /** 돌리고 종료 코드를 돌려준다. */
    int run() throws InterruptedException {
        wallStarted = System.nanoTime();
        ResourceLog resources = startResources();
        try {
            return runStages(resources);
        } finally {
            // 예외로 나갈 때를 위한 것이다: 정상이면 runStages가 요약 전에 이미 멈췄고, 두 번째 stop은 아무것도 하지 않는다.
            // stop은 던지지 않으므로 원래 예외를 가리지 않는다
            if (resources != null) {
                resources.stop();
            }
        }
    }

    /** 자원 기록을 시작한다. 설정에 읽을 곳이 없으면 null. */
    private @Nullable ResourceLog startResources() {
        ResourceProbe probe = settings.resources();
        if (probe == null) {
            return null;
        }
        ResourceLog log = new ResourceLog(probe, settings.logs()
                .resolve(ResourceLog.FILE), ResourceLog.INTERVAL, runner::liveProcesses);
        log.start(Runtime.getRuntime()
                .availableProcessors());
        return log;
    }

    private int runStages(@Nullable ResourceLog resources) throws InterruptedException {
        // ① 앞 단계: 묶음을 차례로, 한 묶음 안은 함께. --jobs 1이면 모두 하나씩
        boolean oneByOne = Integer.valueOf(1)
                .equals(options.jobs());
        for (List<String> group : Stages.FRONT_GROUPS) {
            List<String> steps = group.stream()
                    .filter(options::selected)
                    .toList();
            if (oneByOne) {
                for (String step : steps) {
                    runTogether(List.of(step));
                }
            } else if (!steps.isEmpty()) {
                runTogether(steps);
            }
        }
        // ② 준비: 고른 대기열 작업이 읽는 것만 만든다
        List<String> needsPrepare = Stages.QUEUE.stream()
                .filter(options::selected)
                .filter(Stages::needsPrepare)
                .toList();
        if (!needsPrepare.isEmpty()) {
            parts = Stages.prepareParts(needsPrepare, result.getOrDefault("frontend", "")
                    .startsWith("통과"));
            prepParts = parts.describe();
            if (stopReason == null) {
                runTogether(List.of(Stages.PREPARE));
            }
        }
        // ③ 대기열 작업: 예산에 맞춰 함께
        Set<String> kept = new LinkedHashSet<>();
        for (String step : Stages.QUEUE) {
            if (!options.selected(step)) {
                continue;
            }
            if ("실패".equals(prepResult) && needsPrepare.contains(step)) {
                // 준비가 실패했다: 이 작업이 읽을 산출물이 없다
                result.put(step, "실패(준비 실패)");
                seconds.put(step, 0L);
                executed++;
                continue;
            }
            kept.add(step);
        }
        if (!kept.isEmpty() && stopReason == null) {
            runQueue(kept);
        }
        long wallSeconds = secondsSince(wallStarted);
        runner.drain();

        // 앞 단계에서 멈췄으면(--fail-fast, 중단) 돌지 않은 단계를 적는다
        for (String step : Stages.ALL) {
            if (options.selected(step) && !result.containsKey(step)) {
                result.put(step, "돌리지 않음(" + (stopReason == null ? "앞 단계에서 멈춤" : stopReason) + ")");
                seconds.put(step, 0L);
            }
        }
        // 요약이 셈을 읽기 전에 기록 스레드를 멈춘다
        if (resources != null) {
            resources.stop();
        }
        return summarize(wallSeconds, resources);
    }

    // ---- 돌리기 ----

    /** 단계들을 함께 시작하고 모두 끝나기를 기다린다(앞 단계의 한 묶음, 준비). 하나가 실패해도 이미 시작한 것은 끝까지 기다린다. */
    private void runTogether(List<String> steps) throws InterruptedException {
        boolean[] started = {false};
        runner.runUntilIdle(() -> {
            // --fail-fast나 중단으로 멈췄으면 시작하지 않는다(요약에 "돌리지 않음"으로 적힌다)
            if (!started[0] && stopReason == null) {
                started[0] = true;
                for (String step : steps) {
                    launch(step, 0);
                }
            }
        });
    }

    /**
     * 대기열을 돌린다. 예산을 재고 계획(작업마다 일꾼 수, 비용, 예상 시간)을 찍은 뒤, 작업이 시작하거나 끝날 때마다 {@link Scheduler#next()}가 고른 작업을 시작한다. 실패해도
     * 나머지는 계속 돌고, {@code --fail-fast}나 중단이면 더 시작하지 않는다.
     */
    private void runQueue(Set<String> tasks) throws InterruptedException {
        Stages.Measured measured = settings.budget()
                .get();
        Scheduler.Plan plan = Scheduler.plan(measured.budget(), Stages.specs(tasks, options.everyEngine()),
                options.jobs());
        for (String line : measured.lines()) {
            out.println(line);
        }
        for (String line : plan.table()) {
            out.println(line);
        }
        out.flush();
        Scheduler scheduler = new Scheduler(plan);
        queue = scheduler;
        queued = true;
        try {
            runner.runUntilIdle(() -> {
                if (stopReason != null) {
                    scheduler.stop();
                }
                for (Scheduler.Planned task : scheduler.next()) {
                    launch(task.name(), task.workers());
                }
            });
        } finally {
            queue = null;
        }
        // 시작하지 않은 작업
        for (Scheduler.Planned task : scheduler.waiting()) {
            result.put(task.name(), "돌리지 않음(" + stopReason + ")");
            seconds.put(task.name(), 0L);
        }
    }

    private void launch(String step, int workers) {
        List<String> together = runner.runningTasks();
        startedAt.put(step, System.nanoTime());
        workersOf.put(step, workers);
        boolean prepare = step.equals(Stages.PREPARE);
        if (prepare) {
            out.println("== 준비 시작: " + prepParts);
        } else {
            List<String> notes = new ArrayList<>();
            if (workers > 0) {
                notes.add("일꾼 " + workers);
            }
            if (queue != null) {
                notes.add(together.isEmpty() ? "함께 도는 작업 없음" : "함께 도는 작업: " + String.join(", ", together));
            } else if (!together.isEmpty()) {
                notes.add("함께 도는 단계: " + String.join(", ", together));
            }
            out.printf("== %s 시작%s%n", step, notes.isEmpty() ? "" : " (" + String.join(", ", notes) + ")");
        }
        out.flush();
        Path log = settings.logs()
                .resolve(step + ".log");
        StageIo io = new StageIo(settings.root(), log, settings.env(), settings.removedEnv(), Map.of(), cleanups);
        StageTable.StageJob job = prepare ? table.prepare(parts) : table.job(step, options, workers);
        Path expectedFile = settings.expectedFile();
        runner.start(step, io, () -> {
            int status;
            try {
                status = job.run(io);
                // 통과했으면 단계 안의 "돌지 않은 검사"를 고정값과 비교한다. 결과는 기록 끝에 붙는다
                if (status == 0 && !prepare && expectedFile != null && table.expected()
                        .check(io, Stages.expectedName(step, options.everyEngine()), log, expectedFile) != 0) {
                    status = Exit.FAIL;
                }
            } catch (Exception e) {
                io.log()
                        .println("오류: " + e);
                status = Exit.FAIL;
            }
            io.close();
            return status;
        });
    }

    // ---- 중단 ----

    /** 첫 중단 신호. 이 뒤에 {@link QueueRunner}가 돌고 있는 단계에 TERM을 보내고 정리를 기다린다. */
    private void onSignal(String name, int runningSteps) {
        stopReason = "중단";
        out.printf("%n== 중단 신호(%s): 돌고 있는 단계 %d개에 TERM을 보내고 정리를 기다립니다(최대 180초. 한 번 더 받으면 기다리지 않습니다)%n", name,
                runningSteps);
        out.flush();
    }

    // ---- 결과 ----

    private static long secondsSince(long started) {
        return Duration.ofNanos(System.nanoTime() - started)
                .toSeconds();
    }

    /** 끝난 단계의 결과를 적는다. */
    private void finish(String step, int status, boolean wasInterrupted) {
        Scheduler scheduler = queue;
        if (scheduler != null && scheduler.running()
                .contains(step)) {
            scheduler.finished(step);
        }
        long elapsed = secondsSince(startedAt.getOrDefault(step, System.nanoTime()));
        Path log = settings.logs()
                .resolve(step + ".log");
        if (step.equals(Stages.PREPARE)) {
            prepSeconds = elapsed;
            if (wasInterrupted) {
                prepResult = "중단됨";
                out.printf("== 준비 중단됨 (%d초)%n", elapsed);
            } else if (status == 0) {
                prepResult = "통과";
                out.printf("== 준비 통과 (%d초)%n", elapsed);
            } else {
                prepResult = "실패";
                failed = true;
                out.printf("== 준비 실패 (%d초, 기록: %s)%n", elapsed, log);
                printTail(log);
                if (options.failFast()) {
                    stopReason = "--fail-fast";
                }
            }
            out.flush();
            return;
        }
        seconds.put(step, elapsed);
        if (wasInterrupted) {
            result.put(step, "중단됨");
            out.printf("== %s 중단됨 (%d초, 기록: %s)%n", step, elapsed, log);
            out.flush();
            return;
        }
        List<String> lines = readLines(log);
        List<String> skips = new ArrayList<>(Skips.collect(lines));
        if (status == Exit.SKIPPED && skips.isEmpty()) {
            // 이유를 내지 않고 77로 끝난 단계도 조용히 넘기지 않는다
            skips.add("단계 전체: " + (lines.isEmpty() ? "" : lines.getLast()));
        }
        stepSkips.put(step, skips);
        if (status == 0) {
            executed++;
            if (skips.isEmpty()) {
                result.put(step, "통과");
                out.printf("== %s 통과 (%d초)%n", step, elapsed);
            } else {
                result.put(step, "통과(건너뜀 " + skips.size() + "건)");
                out.printf("== %s 통과, 건너뛴 검사 %d건 (%d초)%n", step, skips.size(), elapsed);
            }
        } else if (status == Exit.SKIPPED) {
            result.put(step, "건너뜀");
            out.printf("== %s 건너뜀: %s%n", step, skips.getFirst());
        } else {
            executed++;
            stepFlaky.put(step, rerunLines(lines, FailedRerun.FLAKY));
            stepFailedTests.put(step, failedTests(lines));
            result.put(step, failureResult(lines));
            failed = true;
            out.printf("== %s 실패 (%d초, 기록: %s)%n", step, elapsed, log);
            printTail(log);
            // 다시 돌린 실행이 기록의 끝을 차지하므로 첫 실패의 오류는 따로 찍는다
            List<String> firstErrors = rerunLines(lines, FailedRerun.FIRST_ERROR);
            if (!firstErrors.isEmpty()) {
                out.println("   첫 실행의 오류:");
                for (String line : firstErrors) {
                    out.println("    " + line);
                }
            }
            if (options.failFast()) {
                stopReason = "--fail-fast";
            }
        }
        out.flush();
    }

    /**
     * 실패한 단계의 결과 글. 실패한 테스트만 다시 돌렸으면({@link FailedRerun}) 그 테스트의 수를 결과별로 적는다. 수는 실행이 아니라 테스트의 수이고, setup은 따로 센다. 한 단계가
     * 여러 번 돌리면 합한다.
     */
    static String failureResult(List<String> lines) {
        int reproduced = rerunLines(lines, FailedRerun.REPRODUCED).size();
        int flaky = rerunLines(lines, FailedRerun.FLAKY).size();
        int unconfirmed = rerunLines(lines, FailedRerun.UNCONFIRMED).size();
        int notRun = rerunLines(lines, FailedRerun.NOT_RUN_FIRST).size();
        int setup = rerunLines(lines, FailedRerun.SETUP).size();
        int tests = reproduced + flaky + unconfirmed + notRun;
        List<String> parts = new ArrayList<>();
        if (tests > 0) {
            String counts = "다시 돌린 테스트 " + tests + "개: 재현 " + reproduced + ", 불안정 의심 " + flaky;
            if (unconfirmed > 0) {
                counts += ", 확인 못 함 " + unconfirmed;
            }
            if (notRun > 0) {
                counts += ", 처음에 돌지 않음 " + notRun;
            }
            parts.add(counts);
        }
        if (setup > 0) {
            parts.add("setup 실패 " + setup + "개");
        }
        return parts.isEmpty() ? "실패" : "실패(" + String.join("; ", parts) + ")";
    }

    /** 기록에서 {@code prefix}로 시작하는 줄을 접두어를 떼고 모은다({@link FailedRerun}이 테스트마다 한 줄씩 찍는다). */
    static List<String> rerunLines(List<String> lines, String prefix) {
        List<String> found = new ArrayList<>();
        for (String line : lines) {
            if (line.startsWith(prefix)) {
                found.add(line.substring(prefix.length())
                        .strip());
            }
        }
        return List.copyOf(found);
    }

    /** 기록의 마지막 줄들을 들여 찍는다({@link TaskLogs#tail}). */
    private void printTail(Path log) {
        for (String line : TaskLogs.tail(log)) {
            out.println(line);
        }
    }

    /**
     * Gradle이 실패한 테스트마다 찍는 줄({@code <클래스> > <테스트> FAILED})에서 이름. 작업의 실패 줄({@code > Task … FAILED})은 빼고, 같은 이름은 한 번만
     * 적는다.
     */
    static List<String> failedTests(List<String> lines) {
        return lines.stream()
                .map(FAILED_TEST::matcher)
                .filter(Matcher::matches)
                .map(matcher -> matcher.group(1))
                .distinct()
                .toList();
    }

    static List<String> readLines(Path log) {
        return TaskLogs.readLines(log);
    }

    private int summarize(long wallSeconds, @Nullable ResourceLog resources) {
        // 건너뛴 검사: "<단계>: <검사>: <이유>" 줄. 단계 순서대로 모은다(끝난 순서와 무관하게 같은 요약)
        List<String> skipped = new ArrayList<>();
        Set<String> skippedSteps = new LinkedHashSet<>();
        // 선택한 단계 안에서 건너뛴 검사가 있는 단계(--fail-on-skipped가 센다. --only·--skip으로 뺀 단계는 넣지 않는다)
        Set<String> skippedInSelected = new LinkedHashSet<>();
        for (String step : Stages.ALL) {
            List<String> notes = new ArrayList<>();
            boolean excluded = true;
            if (!options.only()
                    .isEmpty() && !Options.listed(options.only(), step)) {
                result.put(step, "돌리지 않음(--only)");
                seconds.put(step, 0L);
                notes.add("단계 전체: --only에 없어 실행하지 않았습니다");
            } else if (Options.listed(options.skip(), step)) {
                result.put(step, "돌리지 않음(--skip)");
                seconds.put(step, 0L);
                notes.add("단계 전체: --skip으로 뺐습니다");
            } else if (options.otherEngine(step)) {
                // 기본 실행의 범위가 아니라서 건너뛴 검사로 세지 않는다. 아래 "브라우저 엔진" 줄이 한 번 알린다
                result.put(step, "돌리지 않음(기본은 Chromium)");
                seconds.put(step, 0L);
            } else {
                excluded = false;
                notes.addAll(stepSkips.getOrDefault(step, List.of()));
            }
            for (String note : notes) {
                if (!note.isEmpty()) {
                    skipped.add(step + ": " + note);
                    skippedSteps.add(step);
                    if (!excluded) {
                        skippedInSelected.add(step);
                    }
                }
            }
        }

        out.printf("%n== 요약 (%s, %s)%s%n", settings.commit()
                .get(),
                LocalDateTime.now(ZoneId.systemDefault())
                        .format(DATE),
                settings.fake() ? " [가짜 단계: 자기 검사. 실제 검사는 하나도 실행하지 않았습니다]" : "");
        long total = 0;
        for (String step : Stages.ALL) {
            if (step.equals(Stages.QUEUE.getFirst()) && prepResult != null) {
                out.println(summaryLine("(준비)", startOffset(Stages.PREPARE), 0, prepSeconds, prepResult));
                total += prepSeconds;
            }
            long stepSeconds = seconds.getOrDefault(step, 0L);
            out.println(summaryLine(step, startOffset(step), workersOf.getOrDefault(step, 0), stepSeconds,
                    result.getOrDefault(step, "")));
            total += stepSeconds;
        }
        Integer cap = options.jobs();
        String limit = !queued ? "" : cap == null ? ", 동시 작업 수는 예산으로" : ", 동시 작업 최대 " + cap + "개(--jobs " + cap + ")";
        out.println(
                summaryLine("전체", "", 0, wallSeconds, String.format(Locale.ROOT, "(실제 소요된 시간 %d분 %d초. 단계 시간의 합 %d초%s)",
                        wallSeconds / 60, wallSeconds % 60, total, limit)));
        String engines = engineLine(options);
        if (engines != null) {
            out.println(engines);
        }
        if (resources != null) {
            List<String> order = new ArrayList<>(Stages.FRONT);
            order.add(Stages.PREPARE);
            order.addAll(Stages.QUEUE);
            out.println();
            for (String line : resources.summary(order, settings.logs()
                    .resolve(ResourceLog.FILE))) {
                out.println(line);
            }
        }
        // 실패한 뒤에도 다른 모듈의 출력이 이어져 기록의 끝에 이름이 없을 수 있다. CI에서는 기록 파일을 바로 열 수 없으므로 요약에 적는다
        List<String> failedTests = new ArrayList<>();
        for (String step : Stages.ALL) {
            for (String line : stepFailedTests.getOrDefault(step, List.of())) {
                failedTests.add(step + ": " + line);
            }
        }
        if (!failedTests.isEmpty()) {
            out.printf("%n실패한 단위 테스트 %d개:%n", failedTests.size());
            failedTests.stream()
                    .limit(MAX_FAILED_TESTS)
                    .forEach(line -> out.println("  " + line));
            if (failedTests.size() > MAX_FAILED_TESTS) {
                out.printf("  … 외 %d개%n", failedTests.size() - MAX_FAILED_TESTS);
            }
        }
        List<String> flaky = new ArrayList<>();
        for (String step : Stages.ALL) {
            for (String line : stepFlaky.getOrDefault(step, List.of())) {
                flaky.add(step + ": " + line);
            }
        }
        if (!flaky.isEmpty()) {
            out.printf("%n불안정 의심 테스트 %d개(첫 실행에서 실패했고 기록을 켜고 다시 돌리자 통과했습니다. 실패로 셉니다):%n", flaky.size());
            for (String line : flaky) {
                out.println("  " + line);
            }
        }
        if (!skipped.isEmpty()) {
            out.printf("%n건너뛴 검사 %d건:%n", skipped.size());
            for (String line : skipped) {
                out.println("  " + line);
            }
            out.println();
        }
        List<String> uncommitted = settings.uncommittedGenerated()
                .get();
        if (!uncommitted.isEmpty()) {
            out.printf("%n%s%n", UNCOMMITTED_GENERATED);
            for (String line : uncommitted) {
                out.println("  " + line);
            }
            out.println();
        }
        // 가짜 단계의 결과는 실제 검사의 결과와 글자가 다르다(기록을 글자로 찾는 사람·도구가 헷갈리지 않게)
        String title = settings.fake() ? "가짜 단계 검사" : "전체 검사";
        String skipNote = "건너뛴 검사 " + skipped.size() + "건: " + String.join(",", skippedSteps);
        Path logs = settings.logs();
        String signal = runner.interrupted();
        if (signal != null) {
            if (!settings.fake()) {
                List<String> leftover = settings.leftovers()
                        .get();
                if (!leftover.isEmpty()) {
                    out.printf("남은 컨테이너·볼륨: %s (%s)%n", String.join(", ", leftover),
                            CheckAllCommand.leftoverAdvice(leftover));
                }
            }
            out.printf("%s 중단 (%s 신호, 기록: %s)%n", title, signal, logs);
            out.flush();
            return switch (signal) {
                case "INT" -> Exit.signal(2);
                case "HUP" -> Exit.signal(1);
                default -> Exit.signal(15);
            };
        }
        if (executed == 0) {
            out.printf("오류: 실행한 단계가 하나도 없습니다(%s)%n", skipNote);
            out.flush();
            return Exit.USAGE;
        }
        if (failed) {
            out.printf("%s 실패 (기록: %s%s)%n", title, logs, skipped.isEmpty() ? "" : ", " + skipNote);
            out.flush();
            return Exit.FAIL;
        }
        if (skipped.isEmpty()) {
            out.printf("%s 통과%n", title);
        } else if (options.strict()) {
            out.printf("%s 실패(--strict): 실행한 단계는 통과했지만 %s%n", title, skipNote);
            out.flush();
            return Exit.FAIL;
        } else if (options.failOnSkipped() && !skippedInSelected.isEmpty()) {
            out.printf("%s 실패(--fail-on-skipped): 실행한 단계는 통과했지만 선택한 단계에서 건너뛴 검사가 있습니다: %s (%s)%n", title,
                    String.join(",", skippedInSelected), skipNote);
            out.flush();
            return Exit.FAIL;
        } else {
            out.printf("%s 통과(%s)%n", title, skipNote);
        }
        out.flush();
        return Exit.OK;
    }

    /**
     * 화면 E2E와 실제 서버 E2E를 어느 엔진으로 돌리는 실행인지 알리는 한 줄. 돌리지 않는 엔진이 있으면 그 이름과 세 엔진을 돌리는 방법을 적는다. 둘 다 고르지 않은 실행이면 null.
     */
    static @Nullable String engineLine(Options options) {
        Set<String> screen = new LinkedHashSet<>();
        for (String step : Stages.QUEUE) {
            Stages.UiTask ui = Stages.ui(step);
            if (ui != null && options.selected(step)) {
                screen.add(ui.engine());
            }
        }
        List<String> real = options.selected("e2e") ? options.realEngines() : List.of();
        List<String> parts = new ArrayList<>();
        if (!screen.isEmpty()) {
            parts.add("화면 E2E " + engineNames(screen));
        }
        if (!real.isEmpty()) {
            parts.add("실제 서버 E2E " + engineNames(real));
        }
        if (parts.isEmpty()) {
            return null;
        }
        List<String> missing = new ArrayList<>(EngineScope.ALL);
        missing.removeAll(screen);
        missing.removeAll(real);
        return "브라우저 엔진: " + String.join(", ", parts) + (missing.isEmpty()
                ? ""
                : ". " + engineNames(missing) + (missing.getLast()
                        .equals("firefox") ? "는" : "은") + " 돌리지 않았습니다(릴리스 전에는 --strict나 " + EngineScope.OPTION
                        + "로 세 엔진을 돌립니다)");
    }

    private static String engineNames(Collection<String> engines) {
        return engines.stream()
                .map(engine -> switch (engine) {
                    case "chromium" -> "Chromium";
                    case "firefox" -> "Firefox";
                    case "webkit" -> "WebKit";
                    default -> engine;
                })
                .collect(Collectors.joining("·"));
    }

    /** 요약 표의 이름 칸 너비(화면 칸): 가장 긴 단계 이름. */
    static final int NAME_COLUMNS = Stages.ALL.stream()
            .mapToInt(String::length)
            .max()
            .orElse(0);

    /**
     * 요약 표의 한 줄: 이름, 시작 시각(실행을 시작한 때부터 +초), 일꾼 수, 시간, 결과. 한글은 화면에서 두 칸이라 {@code %-Ns}로 맞지 않으므로 칸을 직접 채운다.
     */
    static String summaryLine(String name, String start, int workers, long seconds, String result) {
        return pad(name, NAME_COLUMNS, false) + "  " + pad(start, 8, true) + "  "
                + pad(workers > 0 ? "일꾼 " + workers : "", 6, true) + "  " + pad(seconds + "초", 7, true) + "  "
                + result;
    }

    /** 시작 시각(+초). 시작하지 않았으면 빈 글. */
    private String startOffset(String step) {
        Long started = startedAt.get(step);
        return started == null
                ? ""
                : "+" + Duration.ofNanos(started - wallStarted)
                        .toSeconds() + "초";
    }

    /** 화면 칸 수로 채운다(한글 등 넓은 글자는 두 칸). */
    static String pad(String text, int columns, boolean right) {
        int width = GuideText.columns(text);
        if (width >= columns) {
            return text;
        }
        String space = " ".repeat(columns - width);
        return right ? space + text : text + space;
    }
}
