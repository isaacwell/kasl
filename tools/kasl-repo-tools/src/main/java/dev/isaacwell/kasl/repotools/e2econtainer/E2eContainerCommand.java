package dev.isaacwell.kasl.repotools.e2econtainer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import dev.isaacwell.kasl.devtools.core.Alias;
import dev.isaacwell.kasl.devtools.core.BrowserContainer;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.CommandAction;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.FrontendModules;
import dev.isaacwell.kasl.devtools.core.HostResources;
import dev.isaacwell.kasl.devtools.core.Ports;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.SystemInfo;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.repotools.taskqueue.Budget;

/**
 * {@code test ui}. 가짜 API를 쓰는 화면 E2E(코어의 스타일 가이드, 데모 사이트)를 Playwright 컨테이너의 브라우저로 돌린다.
 *
 * <pre>
 *   ./kasl-repo test ui core [&lt;playwright 인자&gt;]        코어 화면의 E2E. 프로젝트를 주지 않으면 Chromium
 *   ./kasl-repo test ui demo [&lt;playwright 인자&gt;]        데모 사이트의 E2E. 프로젝트를 주지 않으면 Chromium(chromium과 public-chromium)
 *   ./kasl-repo test ui (core | demo) --all-engines    세 엔진(chromium, firefox, webkit)
 * </pre>
 *
 * <ul>
 * <li>OS와 관계없이 같다: Playwright 테스트 러너와 개발 서버(Vite)는 이 PC에서 돌고, 브라우저(세 엔진 모두)는 {@link BrowserContainer}가 띄운 리눅스 컨테이너 안에서
 * 돈다. 이 PC에 브라우저를 받지 않는다. 컨테이너는 이 PC의 {@code node_modules}를 쓰지 않으므로 그 안의 네이티브 모듈(rolldown 등)이 어느 OS의 것이든 상관없다.
 * <li><b>엔진이 둘 이상이면</b>({@value EngineScope#OPTION}를 주었거나 여러 엔진의 프로젝트를 주었으면) 엔진마다 작업 하나({@code ui-<묶음>-<엔진>})를 자기 브라우저
 * 컨테이너로, 예산이 허락하는 만큼 함께 돌린다({@link EngineQueue}). 작업은 엔진 하나짜리 이 명령이다. 기록은
 * {@code build/e2e-container/ui-<묶음>-<엔진>.log}이고, 화면에는 일꾼 표와 작업의 시작·끝 줄, 요약을 찍는다.
 * <li><b>묶음(core·demo)은 꼭 고른다</b>: {@code test ui}만으로는 아무것도 돌지 않고, 명령 그룹의 하위 명령을 찍고 2로 끝난다. 무엇을 돌릴지는 개발자가 정한다.
 * <li><b>엔진이 하나면</b> 대기열 없이 바로 돌고 출력을 그대로 보여 준다({@code check all}의 {@code ui-*} 단계가 이렇게 부른다).
 * <li>빌드(코어 패키지, 데모의 vite build)를 먼저 한다. 여러 엔진이면 이 프로세스가 한 번 하고 작업에는 내부 표시({@link EngineQueue#PREBUILT_ENV})로 그 빌드만
 * 건너뛰게 한다. {@code KASL_E2E_SKIP_BUILD=1}이면 빌드를 하지 않는다({@code check all}은 준비 단계에서 만든다). 코어 화면이 보는 스타일 가이드의 개발 모드 번들은
 * Playwright의 webServer가 실행마다 자기 폴더({@code run-<pid>})에 만든다. {@code KASL_E2E_SKIP_BUILD=1}이면 만들지 않고 준비된 번들이 지금 소스로 만든
 * 것인지만 본다.
 * <li>결과(trace 등)는 {@code build/e2e-container/<묶음>-<엔진>/}에 둔다. 같은 때에 다른 엔진으로 도는 실행과 겹치지 않게 개발 서버의 포트는 엔진마다 다른 곳부터 빈 것을
 * 고르고({@link EngineQueue#portBase}), 데모의 Vite 의존성 캐시도 {@code build/e2e-container/vite-cache/<묶음>-<엔진>}에 따로
 * 둔다({@code KASL_VITE_CACHE_DIR}. 코어는 개발 서버가 아니라 개발 모드 번들을 내주므로 캐시가 없다). 엔진 하나짜리는 {@code KASL_E2E_PORT},
 * {@code KASL_DEMO_E2E_PORT}, {@code KASL_DEMO_PUBLIC_E2E_PORT}를 그대로 쓰고, 여러 엔진이면 그 값을 빈 포트 찾기의 시작점으로만 쓴다.
 * <li>Playwright 일꾼 수: 엔진 하나면 CPU·메모리로 정해({@link Workers}) {@code --workers=N}으로 넘기고 그 까닭을 한 줄로 알린다. 여러 엔진이면 대기열이 시작하기
 * 전에 정해 표로 찍고 작업마다 {@code --workers=N}으로 넘긴다. 인자에 {@code --workers}나 {@code -j}가 있으면 그대로 쓴다.
 * <li>macOS·Windows에서는 브라우저 컨테이너에 CPU 상한({@code --cpus}, 일꾼 수 × 일꾼 하나의 비용)을 준다({@link Workers#containerCpus}). 리눅스는 주지
 * 않는다.
 * </ul>
 */
public final class E2eContainerCommand implements CommandAction {

    static final String USAGE = """
            사용법: ./kasl-repo test ui (core | demo) [--all-engines] [<playwright 인자>]
              프로젝트(--project=X)를 주지 않으면 Chromium 하나로 돌립니다(데모는 chromium과 public-chromium).
              --all-engines: 세 엔진(chromium, firefox, webkit. 데모는 X와 public-X)을 엔진마다 따로 함께 돌립니다. --project와 함께 쓰지 않습니다.
              엔진이 하나면 바로 돌고, --workers=N을 주면 그 일꾼 수를 씁니다. 묶음(core, demo)은 꼭 고릅니다.
              --trace-on-rerun: 처음에는 trace·스크린샷 없이 돌리고, 실패한 테스트만 기록을 켜고 다시 돌립니다(다시 돌려 통과해도 실패입니다).
              브라우저 이미지를 미리 받으려면 ./kasl-repo pull images browsers.""";

    /** 등록할 경로: {@code test ui core|demo}. {@code test ui}만은 명령이 아니라 그룹이다(묶음을 꼭 고른다). */
    public static List<Command> commands() {
        E2eContainerCommand e2e = new E2eContainerCommand();
        Set<Workspace.Kind> kasl = EnumSet.of(Workspace.Kind.KASL);
        return List.of(
                new Alias("test ui core", e2e, List.of("core"), "코어 화면의 가짜 API E2E를 실행합니다(기본: Chromium)", USAGE,
                        Section.BUILD_TEST, kasl),
                new Alias("test ui demo", e2e, List.of("demo"), "데모 사이트의 가짜 API E2E를 실행합니다(기본: Chromium)", USAGE,
                        Section.BUILD_TEST, kasl));
    }

    @Override
    public int run(Context context, List<String> args) {
        String suite = args.isEmpty() ? "" : args.getFirst();
        List<String> rest = args.isEmpty() ? List.of() : withoutSeparator(args.subList(1, args.size()));
        return switch (suite) {
            case "core", "demo" -> {
                EngineQueue.Split split = EngineQueue.split(rest);
                List<String> others = new ArrayList<>(split.others());
                boolean allEngines = others.removeIf(EngineScope.OPTION::equals);
                List<EngineQueue.EngineTask> tasks = EngineQueue.tasks(suite, split.projects(), allEngines);
                if (tasks.size() == 1) {
                    EngineQueue.EngineTask only = tasks.getFirst();
                    yield runSuite(context, suite, EngineQueue.playwrightArgs(only, others), only.engine(),
                            buildsItself(context));
                }
                yield runEngines(context, suite, tasks, others);
            }
            default -> throw DevToolException.usage(USAGE);
        };
    }

    /**
     * 구분 표시 {@code --}를 뺀다. {@code test e2e demo}는 playwright 인자를 {@code --} 뒤에 받으므로 여기서도 같은 습관으로 적기 쉬운데, 그대로 넘기면
     * playwright가 뒤의 파일 이름을 무시하고 전체를 돌린다.
     */
    static List<String> withoutSeparator(List<String> args) {
        return args.stream()
                .filter(arg -> !arg.equals("--"))
                .toList();
    }

    /** 엔진 하나짜리 실행이 코어·데모를 직접 빌드하는가: {@code KASL_E2E_SKIP_BUILD}도 내부 표시({@link EngineQueue#PREBUILT_ENV})도 없을 때. */
    static boolean buildsItself(Context context) {
        return !context.flag("KASL_E2E_SKIP_BUILD") && !context.flag(EngineQueue.PREBUILT_ENV);
    }

    /**
     * 여러 엔진: 한 번 빌드하고 엔진마다의 작업을 대기열로 돌린다({@link EngineQueue}).
     *
     * @param suite
     *            묶음({@code demo}면 코어도 함께 빌드한다)
     */
    private static int runEngines(Context context, String suite, List<EngineQueue.EngineTask> tasks,
            List<String> others) {
        Path root = context.root();
        requireTools(context);
        if (!context.flag("KASL_E2E_SKIP_BUILD")) {
            build(root, suite);
        }
        boolean onHost = HostResources.containersOnHost();
        Budget budget = Budget.of(SystemInfo.cpus(), SystemInfo.availableMemory(), onHost,
                onHost ? Optional.empty() : SystemInfo.containerVm());
        String containerTool = context.env("KASL_CONTAINER", "podman");
        EngineQueue.Settings settings = new EngineQueue.Settings(budget, root.resolve("build/e2e-container"),
                Proc.canStartNewSession(), true, name -> context.env(name, ""), Ports::freeFrom,
                () -> containerNames(containerTool), EngineQueue.processLauncher(root, context.cleanups()));
        try {
            return new EngineQueue(settings, context.out()).run(tasks, others);
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            return Exit.signal(2);
        }
    }

    private static List<String> containerNames(String tool) {
        if (!Tools.has(tool)) {
            return List.of();
        }
        return Proc.of(tool, "ps", "-a", "--format", "{{.Names}}")
                .capture()
                .stderr(Sink.discard())
                .run()
                .lines();
    }

    /** node·npm이 있는지 보고, {@code frontend/node_modules}가 없으면 먼저 설치한다({@link FrontendModules}). */
    private static void requireTools(Context context) {
        for (String needed : List.of("node", "npm")) {
            if (!Tools.has(needed)) {
                throw DevToolException.fail("도구가 없습니다: " + needed);
            }
        }
        Path root = context.root();
        FrontendModules.ensureOrFail(root, root.resolve("frontend"), context.out());
    }

    /** 엔진 하나: 바로 돌고 출력을 그대로 보여 준다. */
    private static int runSuite(Context context, String suite, List<String> rest, String engine, boolean build) {
        Path root = context.root();
        requireTools(context);
        List<String> playwrightArgs = new ArrayList<>(rest);
        String label = suite + "-" + engine;
        boolean onHost = HostResources.containersOnHost();
        Optional<HostResources.Machine> machine = onHost ? Optional.empty() : SystemInfo.containerMachine();
        // 브라우저 컨테이너의 CPU 상한(macOS·Windows)은 일꾼 수로 정한다. 일꾼 수를 대기열이나 사람이 주었으면 동시 비용, 스스로 정했으면 단독 비용으로 센다.
        // 백분율로 받았으면 일꾼 수를 알 수 없어 상한을 주지 않는다
        Workers.CpuLimit limit = new Workers.CpuLimit(null, List.of());
        if (!Workers.given(playwrightArgs)) {
            int count = workers(context, engine, onHost, machine);
            playwrightArgs.add("--workers=" + count);
            limit = Workers.containerCpus(onHost, machine, count, Workers.cost(engine)
                    .standalone());
        } else {
            OptionalInt given = Workers.givenCount(playwrightArgs);
            if (given.isPresent()) {
                limit = Workers.containerCpus(onHost, machine, given.getAsInt(), Workers.cost(engine)
                        .concurrent());
            }
        }
        for (String line : limit.lines()) {
            context.out()
                    .println(line);
        }
        context.out()
                .flush();

        if (build) {
            build(root, suite);
        }
        BrowserContainer browsers = BrowserContainer.start(context, root.resolve("frontend"), "frontend", limit.cpus());
        Path output = root.resolve("build/e2e-container/" + label);
        FileOps.deleteRecursively(output);
        createDirectories(output);

        Map<String, String> env = new LinkedHashMap<>(serverEnv(context, suite, engine, root));
        env.putAll(browsers.env());
        boolean rerun = playwrightArgs.removeIf(FailedRerun.OPTION::equals);
        FailedRerun.Playwright playwright = (extraArgs, extraEnv, dir) -> {
            List<String> args = new ArrayList<>(playwrightArgs);
            args.addAll(extraArgs);
            Map<String, String> all = new LinkedHashMap<>(env);
            all.putAll(extraEnv);
            return Proc.of(command(root, dir, args))
                    .dir(workdir(suite, root))
                    .env(all)
                    .run()
                    .exitCode();
        };
        if (!rerun) {
            return playwright.run(List.of(), Map.of(), output);
        }
        return FailedRerun.run(label, output, playwright,
                FailedRerun.Evidence.of(context.env(FailedRerun.EVIDENCE_ENV), null), context.out());
    }

    /** 엔진 하나로 혼자 도는 실행의 일꾼 수를 정하고 알린다({@link Workers#standalone}). */
    private static int workers(Context context, String engine, boolean onHost,
            Optional<HostResources.Machine> machine) {
        Workers.Plan plan = Workers.standalone(SystemInfo.cpus(), SystemInfo.availableMemory(), onHost,
                machine.map(HostResources.Machine::vm), engine);
        for (String line : plan.lines()) {
            context.out()
                    .println(line);
        }
        context.out()
                .flush();
        return plan.workers();
    }

    /** 코어 패키지(와 demo면 데모 사이트)를 먼저 빌드한다. {@code KASL_E2E_SKIP_BUILD=1}이나 내부 표시가 있으면 부르지 않는다. */
    private static void build(Path root, String suite) {
        Proc.of(Tools.npm(), "--prefix", root.resolve("frontend")
                .toString(), "run", "build", "-w", "@isaacwell/kasl")
                .check();
        if (suite.equals("demo")) {
            Proc.of("node", root.resolve("frontend/scripts/link-demo-site.js")
                    .toString())
                    .check();
            Proc.of(Tools.npm(), "--prefix", root.resolve("examples/demo-site/frontend")
                    .toString(), "run", "build")
                    .check();
        }
    }

    static Path workdir(String suite, Path root) {
        return suite.equals("core")
                ? root.resolve("frontend/packages/kasl")
                : root.resolve("examples/demo-site/frontend");
    }

    /** Playwright 실행 명령(작업 폴더는 {@link #workdir}). Windows의 {@code node}는 {@link Proc}이 {@code node.exe}로 찾는다. */
    static List<String> command(Path root, Path output, List<String> playwrightArgs) {
        List<String> args = new ArrayList<>(
                List.of("node", root.resolve("frontend/node_modules/@playwright/test/cli.js")
                        .toString(), "test", "--config", "playwright.config.ts", "--output", output.toString()));
        args.addAll(playwrightArgs);
        return args;
    }

    /**
     * 화면 서버의 환경 변수. 포트는 주어진 값을 쓰고, 없으면 엔진마다 다른 곳({@link EngineQueue#portBase})부터 빈 포트를 골라 동시에 도는 다른 엔진의 실행과 부딪히지 않게 한다.
     * 데모는 Vite의 의존성 캐시도 묶음·엔진마다 따로 둔다(데모의 vite.config.ts가 읽는다): 두 개발 서버가 같은 {@code node_modules/.vite}를 함께 다시 쓰지 않게 한다.
     * 코어는 개발 모드 번들을 미리보기 서버로 내주므로 캐시가 없다.
     */
    static Map<String, String> serverEnv(Context context, String suite, String engine, Path root) {
        Map<String, String> env = new LinkedHashMap<>();
        env.put("CI", "1");
        EngineQueue.portNames(suite)
                .forEach((name, publicSite) -> env.put(name,
                        port(context, name, EngineQueue.portBase(suite, engine, publicSite))));
        if (suite.equals("demo")) {
            env.put("KASL_VITE_CACHE_DIR", root.resolve("build/e2e-container/vite-cache/" + suite + "-" + engine)
                    .toString());
        }
        return env;
    }

    private static String port(Context context, String name, int base) {
        String given = context.env(name, "");
        return given.isEmpty() ? String.valueOf(Ports.freeFrom(base)) : given;
    }

    private static void createDirectories(Path directory) {
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
