package dev.isaacwell.kasl.repotools.e2econtainer;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.BrowserContainer;
import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Ports;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.RunningProc;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.repotools.taskqueue.Budget;
import dev.isaacwell.kasl.repotools.taskqueue.Costs;
import dev.isaacwell.kasl.repotools.taskqueue.QueueRunner;
import dev.isaacwell.kasl.repotools.taskqueue.Scheduler;
import dev.isaacwell.kasl.repotools.taskqueue.TaskHandle;
import dev.isaacwell.kasl.repotools.taskqueue.TaskLogs;
import dev.isaacwell.kasl.repotools.taskqueue.TaskSpec;
import dev.isaacwell.kasl.repotools.taskqueue.WorkerCost;

/**
 * {@code ./kasl-repo test ui}를 여러 엔진으로 돌린다. 엔진마다 작업 하나({@code ui-<묶음>-<엔진>})를 띄우고, 작업은 엔진 하나짜리
 * {@code ./kasl-repo test ui <묶음> --project=X [--project=public-X] --workers=N}이다(자기 브라우저 컨테이너를 띄운다). 엔진 하나짜리는 직접 돌므로
 * 다시 나뉘지 않는다(재귀는 한 단계).
 *
 * <ul>
 * <li>언제 무엇을 시작할지는 {@code check all}의 대기열과 같은 계산으로 정한다({@link Scheduler}, 예산은 {@link Budget#of}, 일꾼 수는 대기열 시작 전에
 * {@link Costs#concurrentWorkers}로 정해 표로 찍고 바꾸지 않는다).
 * <li>코어·데모 빌드는 부르는 쪽이 한 번 하고, 작업에는 내부 표시 {@value #PREBUILT_ENV}만 준다(그 빌드만 건너뛴다). 스타일 가이드 번들은 작업마다 자기
 * {@code run-<pid>}에 만든다: {@code prepared}를 다시 쓰면 같은 작업 트리에서 도는 {@code check all}이 내주는 폴더를 덮어쓴다.
 * <li>포트는 엔진마다 다른 곳부터 골라({@link Ports#freeFrom}, PC 전체에 예약) 작업에 준다. 예약은 이 프로세스가 끝날 때까지 이어진다. 포트 환경 변수를 주었으면 그 값을 찾기의
 * 시작점으로만 쓴다(엔진마다 같은 포트를 받지 않게).
 * <li>작업의 출력은 {@code build/e2e-container/<작업>.log}에 쓴다. 시작·끝 줄과 요약은 {@code check all}과 같은 형식이고 실패하면 기록의 마지막 15줄을 찍는다. 한
 * 작업이 실패해도 나머지는 돌고, 종료 코드는 처음 실패한 작업의 것이다.
 * <li>중단 신호: 작업에 TERM을 보내고 정리를 180초까지 기다린다. 신호를 한 번 더 받으면 KILL한다({@link QueueRunner}). 남은 브라우저 컨테이너는 작업 프로세스의 pid가 든
 * 이름({@value BrowserContainer#NAME_PREFIX}{@code <pid>-})으로만 찾아 알린다(다른 세션·작업 트리의 것은 보지 않는다).
 * </ul>
 */
final class EngineQueue {

    /** 부르는 쪽이 코어·데모 빌드를 이미 했다는 내부 표시. {@code KASL_E2E_SKIP_BUILD}와 달리 스타일 가이드 번들은 작업이 직접 만든다. */
    static final String PREBUILT_ENV = "KASL_UI_PREBUILT";

    /** 엔진. 이 순서로 작업을 만든다. */
    static final List<String> ENGINES = EngineScope.ALL;

    /** 중단 신호 뒤 작업의 정리를 기다리는 시간. */
    static final Duration CLEANUP_LIMIT = Duration.ofMinutes(3);

    /** 작업 하나: 묶음의 엔진 하나. */
    record EngineTask(String suite, String engine, List<String> projects) {

        EngineTask {
            projects = List.copyOf(projects);
        }

        /** 작업 이름({@code check all}의 단계 이름과 같다). */
        String name() {
            return "ui-" + label();
        }

        /** 결과 폴더와 Vite 캐시를 작업마다 나누는 이름({@code <묶음>-<엔진>}). */
        String label() {
            return suite + "-" + engine;
        }
    }

    /** Playwright 인자를 프로젝트와 그 밖으로 나눈 것. */
    record Split(List<String> projects, List<String> others) {
    }

    /** 작업을 띄운다(테스트는 가짜를 넣는다). */
    interface Launcher {

        /**
         * 작업을 띄우고 바로 돌아온다.
         *
         * @param args
         *            {@code ./kasl-repo} 뒤의 인자
         * @param env
         *            더할 환경 변수
         * @param log
         *            출력을 붙일 파일
         */
        Child start(EngineTask task, List<String> args, Map<String, String> env, Path log);
    }

    /** 띄운 작업. */
    interface Child extends TaskHandle {

        /** 끝날 때까지 기다리고 종료 코드를 돌려준다. */
        int waitFor();

        /** 이 작업에서 본 프로세스의 pid(남은 브라우저 컨테이너를 찾을 때). */
        Set<Long> knownPids();
    }

    /**
     * 실행에 필요한 값.
     *
     * @param budget
     *            쓸 수 있는 자원
     * @param logs
     *            작업 기록 폴더({@code build/e2e-container})
     * @param tasksDetached
     *            작업이 자기 세션에서 도는가({@link Proc#canStartNewSession()})
     * @param interceptSignals
     *            이 프로세스의 중단 신호를 받는가(JUnit은 받지 않고 {@link #signal}을 부른다)
     * @param givenEnv
     *            물려받은 환경 변수(없으면 빈 문자열)
     * @param freeFrom
     *            빈 포트 찾기({@link Ports#freeFrom})
     * @param containerNames
     *            지금 있는 컨테이너의 이름(중단된 뒤 남은 것을 찾을 때)
     */
    record Settings(Budget budget, Path logs, boolean tasksDetached, boolean interceptSignals,
            Function<String, String> givenEnv, IntUnaryOperator freeFrom, Supplier<List<String>> containerNames,
            Launcher launcher) {
    }

    private final Settings settings;
    private final PrintStream out;
    private final QueueRunner runner;
    private final Map<String, EngineTask> tasks = new LinkedHashMap<>();
    private final Map<String, Child> children = new LinkedHashMap<>();
    private final Map<String, Long> startedAt = new HashMap<>();
    private final Map<String, Long> seconds = new HashMap<>();
    private final Map<String, Integer> workers = new HashMap<>();
    private final Map<String, String> result = new HashMap<>();
    private @Nullable Scheduler scheduler;
    private @Nullable Integer firstFailure;
    private long queueStarted;

    EngineQueue(Settings settings, PrintStream out) {
        this.settings = settings;
        this.out = out;
        this.runner = new QueueRunner(CLEANUP_LIMIT, settings.tasksDetached(), "test-ui-", new QueueRunner.Listener() {
            @Override
            public void finished(String task, int status, boolean interrupted) {
                finish(task, status, interrupted);
            }

            @Override
            public void interrupting(String signal, int running) {
                out.printf("%n== 중단 신호(%s): 돌고 있는 작업 %d개에 TERM을 보내고 정리를 기다립니다(최대 180초. 한 번 더 받으면 기다리지 않습니다)%n",
                        signal, running);
                out.flush();
            }

            @Override
            public void killing() {
                out.println("== 정리를 더 기다리지 않습니다: 남은 프로세스를 KILL합니다(브라우저 컨테이너가 남을 수 있습니다)");
                out.flush();
            }
        });
    }

    // ---- 계획(순수한 계산) ----

    /** {@code --project=X}와 {@code --project X}를 골라낸다. */
    static Split split(List<String> args) {
        List<String> projects = new ArrayList<>();
        List<String> others = new ArrayList<>();
        for (int index = 0; index < args.size(); index++) {
            String arg = args.get(index);
            if (arg.startsWith("--project=")) {
                projects.add(arg.substring("--project=".length()));
            } else if (arg.equals("--project") && index + 1 < args.size()) {
                index++;
                projects.add(args.get(index));
            } else {
                others.add(arg);
            }
        }
        return new Split(List.copyOf(projects), List.copyOf(others));
    }

    /** 프로젝트의 엔진({@code public-} 접두어를 뗀 이름). */
    static String engineOf(String project) {
        return project.replaceFirst("^public-", "")
                .replaceAll("[^A-Za-z0-9]", "_");
    }

    /**
     * 엔진마다의 작업. 프로젝트를 주지 않았으면 Chromium 하나나 세 엔진(데모는 엔진마다 관리자와 공개 화면의 두 프로젝트), 주었으면 그 프로젝트를 엔진으로 묶는다(나온 순서).
     *
     * @param allEngines
     *            {@value EngineScope#OPTION}를 주었는가. 프로젝트와 함께 주면 사용법 오류다
     */
    static List<EngineTask> tasks(String suite, List<String> projects, boolean allEngines) {
        if (allEngines && !projects.isEmpty()) {
            throw DevToolException
                    .usage("--project와 " + EngineScope.OPTION + "는 함께 쓰지 않습니다\n" + E2eContainerCommand.USAGE);
        }
        Map<String, List<String>> byEngine = new LinkedHashMap<>();
        if (projects.isEmpty()) {
            for (String engine : EngineScope.engines(allEngines)) {
                byEngine.put(engine, suite.equals("core") ? List.of(engine) : List.of(engine, "public-" + engine));
            }
        } else {
            for (String project : projects) {
                byEngine.computeIfAbsent(engineOf(project), engine -> new ArrayList<>())
                        .add(project);
            }
        }
        List<EngineTask> result = new ArrayList<>();
        byEngine.forEach((engine, list) -> result.add(new EngineTask(suite, engine, list)));
        return result;
    }

    /**
     * 순서를 정하는 예상 시간(초). 긴 것이 먼저 시작한다. {@code check all}에서 잰 값이고 {@code SchedulerTest}의 골든 테스트도 같은 값을 쓴다. 모르는 엔진은 0.
     */
    static long expectedSeconds(EngineTask task) {
        boolean core = task.suite()
                .equals("core");
        return switch (task.engine()) {
            case "chromium" -> core ? 774 : 328;
            case "firefox" -> core ? 1074 : 447;
            case "webkit" -> core ? 1326 : 406;
            default -> 0;
        };
    }

    /**
     * 엔진마다 포트를 찾기 시작하는 곳. 코어 5331·5341·5431, 데모 관리자 5351·5361·5451, 데모 공개 화면 5371·5381·5471(Chromium·Firefox·WebKit).
     * 모르는 엔진은 Chromium의 값에서 찾는다(이미 쓰면 다음 빈 포트).
     */
    static int portBase(String suite, String engine, boolean publicSite) {
        int index = Math.max(0, ENGINES.indexOf(engine));
        int[] bases;
        if (suite.equals("core")) {
            bases = new int[]{5331, 5341, 5431};
        } else if (publicSite) {
            bases = new int[]{5371, 5381, 5471};
        } else {
            bases = new int[]{5351, 5361, 5451};
        }
        return bases[index];
    }

    /** 묶음의 포트 환경 변수와 그것이 공개 화면의 것인지. */
    static Map<String, Boolean> portNames(String suite) {
        Map<String, Boolean> names = new LinkedHashMap<>();
        if (suite.equals("core")) {
            names.put("KASL_E2E_PORT", false);
        } else {
            names.put("KASL_DEMO_E2E_PORT", false);
            names.put("KASL_DEMO_PUBLIC_E2E_PORT", true);
        }
        return names;
    }

    /**
     * 작업에 줄 포트. 사용자가 준 포트 환경 변수는 찾기의 시작점으로만 쓴다: 엔진 셋이 같은 값을 그대로 받으면 개발 서버의 포트가 겹친다.
     *
     * @param given
     *            물려받은 환경 변수(없으면 빈 문자열)
     */
    static Map<String, String> ports(EngineTask task, Function<String, String> given, IntUnaryOperator freeFrom) {
        Map<String, String> env = new LinkedHashMap<>();
        portNames(task.suite()).forEach((name, publicSite) -> {
            String value = given.apply(name)
                    .strip();
            int start = value.isEmpty() ? portBase(task.suite(), task.engine(), publicSite) : parsePort(name, value);
            env.put(name, String.valueOf(freeFrom.applyAsInt(start)));
        });
        return env;
    }

    private static int parsePort(String name, String value) {
        try {
            int port = Integer.parseInt(value);
            if (port > 0 && port < 65536) {
                return port;
            }
        } catch (NumberFormatException e) {
            // 아래에서 알린다
        }
        throw DevToolException.usage(name + "는 포트 번호입니다: " + value);
    }

    /**
     * 작업의 명령({@code ./kasl-repo} 뒤의 인자). 일꾼 수를 인자로 주지 않았으면 정한 수를 {@code --workers=N}으로 넘긴다.
     *
     * @param workers
     *            정한 일꾼 수. 인자에 일꾼 수가 있으면 보지 않는다
     */
    static List<String> childArgs(EngineTask task, List<String> others, int workers) {
        List<String> args = new ArrayList<>(List.of("test", "ui", task.suite()));
        args.addAll(playwrightArgs(task, others));
        if (!Workers.given(others)) {
            args.add("--workers=" + workers);
        }
        return args;
    }

    /** 작업의 Playwright 인자: 그 엔진의 프로젝트와 나머지 인자. */
    static List<String> playwrightArgs(EngineTask task, List<String> others) {
        List<String> args = new ArrayList<>();
        for (String project : task.projects()) {
            args.add("--project=" + project);
        }
        args.addAll(others);
        return args;
    }

    /** 작업 프로세스의 pid가 든 브라우저 컨테이너만 고른다({@value BrowserContainer#NAME_PREFIX}{@code <pid>-<번호>}). */
    static List<String> leftovers(List<String> containerNames, Collection<Long> pids) {
        List<String> found = new ArrayList<>();
        for (String name : containerNames) {
            for (long pid : pids) {
                if (name.startsWith(BrowserContainer.NAME_PREFIX + pid + "-")) {
                    found.add(name);
                    break;
                }
            }
        }
        return found;
    }

    // ---- 실행 ----

    /** 중단 신호(INT, TERM, HUP). 어느 스레드에서 불러도 된다. */
    void signal(String name) {
        runner.signal(name);
    }

    /**
     * 작업을 돌리고 요약을 찍는다.
     *
     * @param others
     *            작업마다 넘길 Playwright 인자(프로젝트를 뺀 것)
     * @return 모두 통과면 0, 아니면 처음 실패한 작업의 종료 코드, 중단되었으면 신호의 종료 코드
     */
    int run(List<EngineTask> engineTasks, List<String> others) throws InterruptedException {
        OptionalInt givenCount = Workers.givenCount(others);
        List<TaskSpec> specs = new ArrayList<>();
        for (EngineTask task : engineTasks) {
            tasks.put(task.name(), task);
            WorkerCost worker = Workers.cost(task.engine());
            specs.add(givenCount.isPresent()
                    ? TaskSpec.fixed(task.name(), expectedSeconds(task), worker.concurrent()
                            .times(givenCount.getAsInt()))
                    : TaskSpec.browser(task.name(), expectedSeconds(task), worker));
        }
        Scheduler.Plan plan = Scheduler.plan(settings.budget(), specs, null);
        for (String line : plan.table()) {
            out.println(line);
        }
        if (Workers.given(others)) {
            out.println("   일꾼 수는 인자로 준 값을 씁니다: " + String.join(" ", others));
        }
        out.flush();
        Scheduler queue = new Scheduler(plan);
        scheduler = queue;
        queueStarted = System.nanoTime();
        Cleanups.@Nullable Registration interception = settings.interceptSignals() ? runner.interceptSignals() : null;
        try {
            runner.runUntilIdle(() -> {
                if (runner.interrupted() != null) {
                    queue.stop();
                }
                for (Scheduler.Planned planned : queue.next()) {
                    launch(planned, others, givenCount);
                }
            });
            runner.drain();
        } finally {
            if (interception != null) {
                interception.close();
            }
        }
        return summarize(plan);
    }

    private void launch(Scheduler.Planned planned, List<String> others, OptionalInt givenCount) {
        Scheduler queue = scheduler;
        String name = planned.name();
        EngineTask task = tasks.get(name);
        if (queue == null || task == null) {
            throw new IllegalStateException("계획에 없는 작업입니다: " + name);
        }
        int count = givenCount.orElse(planned.workers());
        workers.put(name, count);
        startedAt.put(name, System.nanoTime());
        List<String> together = new ArrayList<>(queue.running());
        together.remove(name);
        String countText = Workers.given(others) && givenCount.isEmpty() ? "인자대로" : String.valueOf(count);
        out.printf("== %s 시작 (일꾼 %s, 함께 도는 작업: %s)%n", name, countText,
                together.isEmpty() ? "없음" : String.join(", ", together));
        out.flush();
        Path log = log(name);
        Child child;
        try {
            Files.createDirectories(settings.logs());
            Files.write(log, new byte[0]);
            Map<String, String> env = new LinkedHashMap<>();
            env.put(PREBUILT_ENV, "1");
            // 포트는 작업이 아니라 이 프로세스가 고르고 예약한다: 예약이 작업이 끝난 뒤에도 이 프로세스가 끝날 때까지 이어진다
            env.putAll(ports(task, settings.givenEnv(), settings.freeFrom()));
            child = settings.launcher()
                    .start(task, childArgs(task, others, count), env, log);
        } catch (IOException | RuntimeException e) {
            appendLog(log, "작업을 시작하지 못했습니다: " + e.getMessage());
            runner.start(name, NOTHING, () -> Exit.FAIL);
            return;
        }
        children.put(name, child);
        runner.start(name, child, child::waitFor);
    }

    private Path log(String name) {
        return settings.logs()
                .resolve(name + ".log");
    }

    private static void appendLog(Path log, String line) {
        try {
            Files.createDirectories(log.toAbsolutePath()
                    .getParent());
            Files.writeString(log, line + System.lineSeparator(), StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void finish(String name, int status, boolean interrupted) {
        Scheduler queue = scheduler;
        if (queue != null) {
            queue.finished(name);
        }
        long elapsed = Duration.ofNanos(System.nanoTime() - startedAt.getOrDefault(name, System.nanoTime()))
                .toSeconds();
        seconds.put(name, elapsed);
        Path log = log(name);
        if (interrupted) {
            result.put(name, "중단됨");
            out.printf("== %s 중단됨 (%d초, 기록: %s)%n", name, elapsed, log);
        } else if (status == 0) {
            result.put(name, "통과");
            out.printf("== %s 통과 (%d초)%n", name, elapsed);
        } else {
            result.put(name, "실패");
            out.printf("== %s 실패 (%d초, 기록: %s)%n", name, elapsed, log);
            for (String line : TaskLogs.tail(log)) {
                out.println(line);
            }
            if (firstFailure == null) {
                firstFailure = status;
            }
        }
        out.flush();
    }

    private int summarize(Scheduler.Plan plan) {
        long wall = Duration.ofNanos(System.nanoTime() - queueStarted)
                .toSeconds();
        int width = "작업".length();
        for (Scheduler.Planned planned : plan.order()) {
            width = Math.max(width, planned.name()
                    .length());
        }
        out.printf("%n== 요약%n");
        for (Scheduler.Planned planned : plan.order()) {
            String name = planned.name();
            Long started = startedAt.get(name);
            String start = started == null
                    ? "-"
                    : "+" + Duration.ofNanos(started - queueStarted)
                            .toSeconds() + "초";
            Integer count = workers.get(name);
            out.println(String.format(Locale.ROOT, "%-" + width + "s  시작 %6s  일꾼 %s  %5d초  %s", name, start,
                    count == null ? "-" : count, seconds.getOrDefault(name, 0L),
                    result.getOrDefault(name, "돌리지 않음(중단)")));
        }
        out.printf("전체: 실제 소요된 시간 %d분 %d초%n", wall / 60, wall % 60);
        String signal = runner.interrupted();
        if (signal != null) {
            Set<Long> pids = new LinkedHashSet<>();
            for (Child child : children.values()) {
                pids.addAll(child.knownPids());
            }
            List<String> leftover = leftovers(settings.containerNames()
                    .get(), pids);
            if (!leftover.isEmpty()) {
                out.printf("남은 브라우저 컨테이너: %s (podman rm --force %s 로 지우세요)%n", String.join(" ", leftover),
                        String.join(" ", leftover));
            }
            out.printf("test ui 중단 (%s 신호, 기록: %s)%n", signal, settings.logs());
            out.flush();
            return switch (signal) {
                case "INT" -> Exit.signal(2);
                case "HUP" -> Exit.signal(1);
                default -> Exit.signal(15);
            };
        }
        Integer failure = firstFailure;
        if (failure != null) {
            out.printf("test ui 실패 (기록: %s)%n", settings.logs());
            out.flush();
            return failure;
        }
        out.println("test ui 통과");
        out.flush();
        return Exit.OK;
    }

    // ---- 실제 프로세스 ----

    /** 띄우지 못한 작업의 핸들. 다룰 프로세스가 없다. */
    private static final TaskHandle NOTHING = new TaskHandle() {
        @Override
        public void terminate(boolean sendSignal) {
        }

        @Override
        public boolean processesAlive() {
            return false;
        }

        @Override
        public void kill() {
        }

        @Override
        public Set<Long> processIds() {
            return Set.of();
        }
    };

    /** 작업을 띄우는 저장소의 실행 스크립트. */
    static Path launcherScript(Path root) {
        return root.resolve(Os.isWindows() ? "kasl-repo.cmd" : "kasl-repo");
    }

    /** 작업을 저장소 루트에서, 자기 세션에서({@link Proc#newSession()}) 띄운다. 출력은 기록 파일 끝에 붙는다. */
    static Launcher processLauncher(Path root, Cleanups cleanups) {
        return (task, args, env, log) -> {
            List<String> command = new ArrayList<>();
            command.add(launcherScript(root).toString());
            command.addAll(args);
            RunningProc running = Proc.of(command)
                    .dir(root)
                    .env(env)
                    .stdout(Sink.append(log))
                    .mergeStderr()
                    .newSession()
                    .cleanups(cleanups)
                    .start();
            return new ProcessChild(running);
        };
    }

    /** 실제 하위 프로세스. 띄운 프로세스와 그 하위의 pid를 기억해, 끝난 뒤에도 남은 브라우저 컨테이너를 pid로 찾는다. */
    static final class ProcessChild implements Child {

        private final RunningProc running;
        private final Set<ProcessHandle> known = new LinkedHashSet<>();

        ProcessChild(RunningProc running) {
            this.running = running;
            known.add(running.handle());
        }

        @Override
        public int waitFor() {
            return running.waitFor()
                    .exitCode();
        }

        private synchronized List<ProcessHandle> tree() {
            List<ProcessHandle> tree = new ArrayList<>();
            running.handle()
                    .descendants()
                    .forEach(tree::add);
            tree.add(running.handle());
            known.addAll(tree);
            return tree;
        }

        @Override
        public void terminate(boolean sendSignal) {
            List<ProcessHandle> tree = tree();
            if (sendSignal) {
                for (ProcessHandle process : tree) {
                    process.destroy();
                }
            }
        }

        @Override
        public synchronized boolean processesAlive() {
            boolean alive = false;
            for (ProcessHandle process : List.copyOf(known)) {
                if (process.isAlive()) {
                    alive = true;
                    process.descendants()
                            .forEach(known::add);
                }
            }
            return alive;
        }

        @Override
        public synchronized void kill() {
            for (ProcessHandle process : List.copyOf(known)) {
                process.descendants()
                        .forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
        }

        @Override
        public Set<Long> processIds() {
            Set<Long> pids = new LinkedHashSet<>();
            for (ProcessHandle process : tree()) {
                pids.add(process.pid());
            }
            return pids;
        }

        @Override
        public synchronized Set<Long> knownPids() {
            Set<Long> pids = new LinkedHashSet<>();
            for (ProcessHandle process : known) {
                pids.add(process.pid());
            }
            return pids;
        }
    }
}
