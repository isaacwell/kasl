package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.io.PrintStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * 화면 E2E의 브라우저를 Playwright 공식 컨테이너 이미지 안에서 띄운다. Playwright 테스트 러너(Playwright Test)와 개발 서버·앱은 이 PC에서 돌고, 브라우저만 컨테이너의
 * {@code playwright run-server}가 띄운다. 테스트 러너는 환경 변수 {@code PW_TEST_CONNECT_WS_ENDPOINT}로 그 서버에 붙는다(Playwright Test가 읽는
 * 값이라 설정 파일을 고치지 않는다).
 *
 * <ul>
 * <li>OS와 관계없이 같은 엔진이다: 세 엔진(Chromium·Firefox·WebKit) 모두 리눅스 컨테이너의 것이다. macOS의 WebKit은 시스템 설정(키보드 탐색)을 따라 Tab이
 * 버튼·링크·체크박스를 건너뛰어 키보드 테스트의 결과가 OS마다 달라진다. 이 PC에 브라우저를 받지 않는다.
 * <li>브라우저가 이 PC의 {@code localhost}에 닿는 길: {@code PW_TEST_CONNECT_EXPOSE_NETWORK=<loopback>}. 브라우저가 여는
 * localhost·127.0.0.1 연결을 Playwright가 웹소켓으로 이 PC의 테스트 러너에 넘기고 테스트 러너가 이 PC에서 연다. 그래서 주소(origin)가 그대로 localhost라 패스키와
 * http 예외가 통하고, podman machine(macOS·Windows)의 네트워크와도 관계가 없다. 컨테이너는 서버의 포트 하나만 이 PC의 127.0.0.1에 게시한다.
 * <li>컨테이너는 이 PC의 {@code node_modules}를 보지 않는다. 서버 코드는 설치된 {@code playwright-core}(네이티브 부품이 없는 JavaScript) 폴더 하나만 읽기
 * 전용으로 연결한다. 버전이 이미지의 버전과 다르면 멈춘다(브라우저 버전이 Playwright 버전에 묶여 있다).
 * <li>이미지는 개발 이미지 목록({@code kasl/dev-images.env}의 {@value #IMAGE_KEY})에 버전과 다이제스트로 고정한다. 없으면 처음 띄울 때 받는다(약 3GB). 환경 변수
 * {@value #IMAGE_OVERRIDE_ENV}가 있으면 그 이미지를 띄운다: 저장소의 설명서 PDF가 이 이미지에 한글 글꼴과 한국어 UI 언어를 더한 파생 이미지를 준다. 화면 E2E는 이 값을 주지
 * 않는다.
 * <li>컨테이너 이름은 {@value #NAME_PREFIX}{@code <pid>-<번호>}이고 이 명령이 끝나면(중단해도) 지운다. 컨테이너 도구는 {@code KASL_CONTAINER}(기본
 * podman)로 바꾼다.
 * <li>주인 프로세스가 강제로 끝나(kill -9, 터미널 닫기, IDE 강제 중지, 충돌) 지우지 못하고 남은 컨테이너는 다음에 브라우저 컨테이너를 띄울 때와
 * {@code demo reset}·{@code reset}이 지운다({@link #removeOrphans(Context)}).
 * </ul>
 */
public final class BrowserContainer {

    /** 개발 이미지 목록의 이름. */
    public static final String IMAGE_KEY = "IMAGE_BROWSERS";

    /** 컨테이너 이름의 접두어. {@code check all}이 중단 뒤 남은 것을 이 이름으로 찾는다. */
    public static final String NAME_PREFIX = "kasl-dev-browsers-";

    /** Playwright Test가 읽는 서버 주소. */
    public static final String ENDPOINT_ENV = "PW_TEST_CONNECT_WS_ENDPOINT";

    /** Playwright Test가 읽는, 브라우저가 테스트 러너를 거쳐 닿을 주소의 목록. */
    public static final String EXPOSE_ENV = "PW_TEST_CONNECT_EXPOSE_NETWORK";

    /** 브라우저가 이 PC의 localhost·127.0.0.1·::1에 닿게 한다. */
    public static final String LOOPBACK = "<loopback>";

    /** 띄울 이미지를 바꾸는 환경 변수(저장소의 설명서 PDF의 파생 이미지). */
    static final String IMAGE_OVERRIDE_ENV = "KASL_BROWSERS_IMAGE";

    /**
     * WebKit(WPE)이 타일을 Skia GPU 경로가 아니라 CPU로 그리게 하는 환경 변수. GPU가 없는 컨테이너에서 WPE는 기본으로 Mesa llvmpipe(소프트웨어 OpenGL) 위에서
     * Skia GPU 래스터를 돌리고, WebKit CPU의 약 75%를 llvmpipe 스레드가 쓴다. 이 값을 주면 WebKit 단계의 CPU가 약 65%, 걸린 시간이 약 30% 준다.
     * Chromium·Firefox는 읽지 않는다.
     */
    static final String WEBKIT_CPU_RENDERING_ENV = "WEBKIT_SKIA_ENABLE_CPU_RENDERING";

    /** 이미지 안 WPE WebKit 라이브러리(Playwright 이미지의 배치). {@link #WEBKIT_CPU_RENDERING_ENV}를 읽는지 이 파일에서 본다. */
    static final String WEBKIT_LIBRARY_GLOB = "/ms-playwright/webkit-*/minibrowser-wpe/lib/libWPEWebKit-*.so*";

    static final int SERVER_PORT = 3000;
    static final String CORE_MOUNT = "/playwright-core";
    static final Duration START_LIMIT = Duration.ofSeconds(90);

    /** 남은 컨테이너를 치우는 동안 잡는 PC 전체 잠금({@link HostLocks}). */
    static final String ORPHAN_LOCK = "browser-containers";

    /**
     * pid 재사용을 가릴 때 컨테이너의 만든 시각에 더하는 여유. 만든 시각은 초 단위로 잘리고, macOS·Windows에서는 podman machine의 시계라 이 PC의 시계와 조금 어긋날 수 있다.
     */
    static final Duration CLOCK_MARGIN = Duration.ofMinutes(1);

    /** {@code <접두어><이 PC의 pid>-<번호>}. 이 모양이 아닌 이름은 건드리지 않는다. */
    private static final Pattern NAME = Pattern.compile(Pattern.quote(NAME_PREFIX) + "([0-9]{1,18})-[0-9]+");

    private static final Pattern IMAGE_VERSION = Pattern.compile(":v([0-9]+\\.[0-9]+\\.[0-9]+)-");
    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    private final String name;
    private final Map<String, String> env;

    private BrowserContainer(String name, Map<String, String> env) {
        this.name = name;
        this.env = env;
    }

    /** 컨테이너 이름. */
    public String name() {
        return name;
    }

    /** Playwright Test에 줄 환경 변수({@value #ENDPOINT_ENV}, {@value #EXPOSE_ENV}). */
    public Map<String, String> env() {
        return env;
    }

    /** 고정한 이미지(개발 이미지 목록의 {@value #IMAGE_KEY}). */
    public static String image() {
        return DevImages.bundled()
                .require(IMAGE_KEY);
    }

    /** 띄울 이미지: {@value #IMAGE_OVERRIDE_ENV}가 있으면 그것, 없으면 고정한 이미지. */
    static String image(Context context) {
        return context.env(IMAGE_OVERRIDE_ENV, image());
    }

    /** 이미지 태그의 Playwright 버전({@code …:v1.65.1-noble@…}의 {@code 1.65.1}). 없으면 null. */
    public static @Nullable String imageVersion(String image) {
        Matcher matcher = IMAGE_VERSION.matcher(image);
        return matcher.find() ? matcher.group(1) : null;
    }

    /** 고정한 이미지의 Playwright 버전. */
    public static String version() {
        String version = imageVersion(image());
        if (version == null) {
            throw new IllegalStateException(IMAGE_KEY + "의 태그에서 Playwright 버전을 읽지 못했습니다: " + image());
        }
        return version;
    }

    /** 이 프론트 폴더에 설치된 {@code playwright-core}의 폴더. */
    static Path corePath(Path frontend) {
        return frontend.resolve("node_modules/playwright-core");
    }

    /** 이 프론트 폴더에 설치된 {@code playwright-core}의 버전. 설치되지 않았으면 null. */
    public static @Nullable String installedVersion(Path frontend) {
        Path packageJson = corePath(frontend).resolve("package.json");
        if (!Files.isReadable(packageJson)) {
            return null;
        }
        try {
            String version = new ObjectMapper().readTree(packageJson.toFile())
                    .path("version")
                    .asString();
            return version.isEmpty() ? null : version;
        } catch (JacksonException e) {
            return null;
        }
    }

    /**
     * 띄우기 전에 볼 것: 설치된 Playwright가 있고 버전이 이미지와 같은가. 문제가 없으면 null, 있으면 무엇이 문제이고 어떻게 고치는지.
     *
     * @param frontendLabel
     *            안내에 쓸 프론트 폴더의 이름(예: {@code frontend})
     */
    public static @Nullable String versionProblem(Path frontend, String frontendLabel) {
        String installed = installedVersion(frontend);
        if (installed == null) {
            return "Playwright가 설치되어 있지 않습니다(" + corePath(frontend) + "). " + FrontendModules.reinstallAdvice(
                    frontendLabel);
        }
        String pinned = version();
        if (!installed.equals(pinned)) {
            return "설치된 Playwright(" + installed + ")와 브라우저 컨테이너 이미지의 버전(" + pinned
                    + ")이 다릅니다. @playwright/test를 " + pinned + "로 맞추거나 KASL을 새 버전으로 변경하세요";
        }
        return null;
    }

    /**
     * 이미지가 없으면 받는다. 받지 못하면 멈춘다(브라우저가 없으면 화면 E2E를 돌릴 수 없다. 건너뛰지 않는다).
     */
    public static void ensureImage(Context context) {
        Podman podman = podman(context);
        String image = image(context);
        if (podman.imageExists(image)) {
            return;
        }
        context.out()
                .println("브라우저 컨테이너 이미지를 내려받습니다(처음 한 번, 약 3GB): " + image);
        context.out()
                .flush();
        if (!podman.command("pull", "--quiet", image)
                .stdout(Sink.discard())
                .run()
                .ok()) {
            throw DevToolException
                    .fail("브라우저 컨테이너 이미지를 받지 못했습니다. 인터넷 연결을 확인하고 다시 실행하거나 미리 받으세요: pull images browsers ("
                            + image + ")");
        }
    }

    private static Podman podman(Context context) {
        String tool = context.env("KASL_CONTAINER", "podman");
        if (!Tools.has(tool)) {
            throw DevToolException
                    .fail("화면 E2E의 브라우저는 컨테이너에서 실행됩니다. " + tool + "가 없습니다(KASL 저장소에서는 ./kasl-repo doctor로 설치 방법을 보세요)");
        }
        return Podman.using(tool);
    }

    /**
     * 브라우저 서버를 띄운다. 이 명령이 끝나면(중단해도) 지운다.
     *
     * @param frontend
     *            Playwright가 설치된 프론트 폴더({@code node_modules/playwright-core}가 있는 곳)
     * @param frontendLabel
     *            안내에 쓸 그 폴더의 이름
     */
    public static BrowserContainer start(Context context, Path frontend, String frontendLabel) {
        return start(context, frontend, frontendLabel, null);
    }

    /**
     * 브라우저 서버를 CPU 상한을 주고 띄운다({@code --cpus}). 상한은 macOS·Windows의 podman machine 안에서 여러 브라우저 컨테이너와 DB가 CPU를 나눠 쓸 때 한
     * 컨테이너가 예산을 넘어 다른 작업을 굶기지 않게 준다. null이면 주지 않는다.
     *
     * @param cpus
     *            컨테이너의 CPU 상한(코어). null이면 상한 없음
     */
    public static BrowserContainer start(Context context, Path frontend, String frontendLabel, @Nullable Double cpus) {
        String problem = versionProblem(frontend, frontendLabel);
        if (problem != null) {
            throw DevToolException.fail(problem);
        }
        ensureImage(context);
        Podman podman = podman(context);
        removeOrphans(context, podman);
        String name = NAME_PREFIX + ProcessHandle.current()
                .pid() + "-" + SEQUENCE.incrementAndGet();
        context.cleanups()
                .register("브라우저 컨테이너 삭제", () -> podman.command("rm", "--force", "--ignore", name)
                        .quiet()
                        .run());
        ProcResult started = podman.command(runArgs(name, image(context), corePath(frontend).toAbsolutePath(), cpus))
                .capture()
                .run();
        if (!started.ok()) {
            throw DevToolException.fail("브라우저 컨테이너를 시작하지 못했습니다: " + started.stderr()
                    .strip());
        }
        int port = waitUntilListening(podman, name);
        requireWebkitCpuRendering(podman, name);
        Map<String, String> env = new LinkedHashMap<>();
        env.put(ENDPOINT_ENV, "ws://127.0.0.1:" + port + "/");
        env.put(EXPOSE_ENV, LOOPBACK);
        return new BrowserContainer(name, Map.copyOf(env));
    }

    /**
     * {@code podman run …}의 인자(도구 이름 뒤).
     *
     * <p>
     * run-server는 테스트 러너가 보낸 launch 옵션을 걸러 브라우저에 넘긴다(playwright-core {@code filterLaunchOptions}, 1.65.1에서 확인).
     * <ul>
     * <li>{@code env}는 늘 버린다. 브라우저는 run-server 프로세스의 환경을 물려받으므로 브라우저에 줄 환경 변수는 설정 파일의 {@code launchOptions.env}가 아니라 이
     * {@code podman run}의 {@code --env}로 준다.
     * <li>{@code args}·{@code ignoreDefaultArgs}·{@code chromiumSandbox}·{@code firefoxUserPrefs}·{@code executablePath}는
     * {@code --unsafe}가 있을 때만 넘긴다. 없으면 오류 없이 조용히 빠진다. 코어·데모·사이트(kasl-config) 설정의 Firefox
     * {@code browser.formfill.enable=false}(입력 기록 자동 완성 목록이 클릭을 가로채지 않게 한다)가 이것으로 닿는다. 닿았는지는 {@code DEBUG=pw:protocol}의
     * {@code Browser.enable}에 든 {@code userPrefs}로 본다. {@code --unsafe}를 켜도 서버는 이 PC의 127.0.0.1에 게시한 무작위 포트로만 닿고 이 명령이
     * 끝나면 지워진다.
     * <li>{@code downloadsPath}·{@code artifactsDir}는 늘 버린다.
     * </ul>
     * WebKit에 {@link #WEBKIT_CPU_RENDERING_ENV}{@code =1}을 준다. 이미지가 그 이름을 아는지는 엔진과 관계없이 띄울 때마다 본다: Chromium·Firefox만 도는
     * 실행도 막지만, 막히는 것은 Playwright 버전을 바꿨을 때뿐이라 일부러 그렇게 둔다.
     */
    static List<String> runArgs(String name, String image, Path core) {
        return runArgs(name, image, core, null);
    }

    /** {@link #runArgs(String, String, Path)}에 CPU 상한({@code --cpus=N}, 소수 둘째 자리)을 더한다. null이면 더하지 않는다. */
    static List<String> runArgs(String name, String image, Path core, @Nullable Double cpus) {
        List<String> args = new ArrayList<>(List.of("run", "--detach", "--rm", "--name", name, "--init", "--ipc=host",
                "--security-opt", "label=disable", "--user", "pwuser", "--publish", "127.0.0.1::" + SERVER_PORT));
        if (cpus != null) {
            args.add(String.format(Locale.ROOT, "--cpus=%.2f", cpus));
        }
        args.addAll(
                List.of("--env", WEBKIT_CPU_RENDERING_ENV + "=1", "--volume", core + ":" + CORE_MOUNT + ":ro", image,
                        "node", CORE_MOUNT + "/cli.js", "run-server", "--port", String.valueOf(SERVER_PORT), "--host",
                        "0.0.0.0",
                        "--unsafe"));
        return List.copyOf(args);
    }

    /**
     * 이미지의 WebKit이 {@link #WEBKIT_CPU_RENDERING_ENV}를 아직 읽는지 본다(라이브러리에 그 이름이 있는가). Playwright 버전을 바꿨는데 WebKit이 이름을 바꾸거나
     * 없앴으면 오류 없이 효과만 사라져 WebKit 단계가 세 배 가까이 CPU를 쓰므로 여기서 멈춘다.
     */
    private static void requireWebkitCpuRendering(Podman podman, String name) {
        ProcResult found = podman.command(webkitCheckArgs(name))
                .capture()
                .mergeStderr()
                .run();
        String problem = webkitCheckProblem(found.exitCode(), found.stdout());
        if (problem != null) {
            throw DevToolException.fail(problem);
        }
    }

    /**
     * {@link #webkitCheckArgs}의 결과로 본 문제. 없으면 null.
     * <ul>
     * <li>0: 라이브러리에 이름이 있다.
     * <li>1(grep이 찾지 못함): 라이브러리는 있는데 이름이 없다. WebKit이 변수 이름을 바꾸거나 없앴다.
     * <li>그 밖(grep 2: 라이브러리 경로가 바뀌어 파일이 없거나 읽지 못함, 125·126·127: podman exec·컨테이너 오류, 컨테이너가 멈춤 등): 확인하지 못했다. 종료 코드와 출력을
     * 함께 알린다.
     * </ul>
     */
    static @Nullable String webkitCheckProblem(int exitCode, String output) {
        if (exitCode == 0) {
            return null;
        }
        String detail = output.isBlank() ? "" : ": " + output.strip();
        if (exitCode == 1) {
            return "브라우저 컨테이너 이미지의 WebKit(" + WEBKIT_LIBRARY_GLOB + ")에 환경 변수 " + WEBKIT_CPU_RENDERING_ENV
                    + "의 이름이 없습니다. Playwright 버전을 변경하며 이름이 변경되었을 수 있습니다. 그 버전의 WebKit에서 CPU 렌더링을 활성화하는 방법을 확인해 "
                    + "BrowserContainer를 수정하세요(KASL 문서 docs/dev-setup/build-and-run.md \"브라우저 컨테이너\")";
        }
        return "브라우저 컨테이너 이미지의 WebKit이 환경 변수 " + WEBKIT_CPU_RENDERING_ENV + "를 아는지 확인하지 못했습니다(종료 코드 " + exitCode
                + "). 라이브러리 경로(" + WEBKIT_LIBRARY_GLOB + ")가 변경되었거나 컨테이너가 중지되었을 수 있습니다(KASL 문서 "
                + "docs/dev-setup/build-and-run.md \"브라우저 컨테이너\")" + detail;
    }

    /** {@link #requireWebkitCpuRendering}의 {@code podman exec …} 인자(도구 이름 뒤). */
    static List<String> webkitCheckArgs(String name) {
        return List.of("exec", name, "sh", "-c", "grep -qaF " + WEBKIT_CPU_RENDERING_ENV + " " + WEBKIT_LIBRARY_GLOB);
    }

    /** 이 PC의 살아 있는 프로세스. {@code started}는 시작 시각이고 OS가 알려 주지 않으면 null이다. */
    record LiveProcess(@Nullable Instant started) {
    }

    /** pid로 이 PC의 프로세스를 찾는다(테스트에서 바꿔 끼운다). */
    interface Processes {

        /** 살아 있으면 그 프로세스, 없으면 null. */
        @Nullable
        LiveProcess find(long pid);
    }

    /** 이 PC의 프로세스 표. */
    static final Processes HOST_PROCESSES = pid -> ProcessHandle.of(pid)
            .filter(ProcessHandle::isAlive)
            .map(handle -> new LiveProcess(handle.info()
                    .startInstant()
                    .orElse(null)))
            .orElse(null);

    /**
     * 주인 프로세스가 없어진 브라우저 컨테이너를 지운다({@code demo reset}·{@code reset}). 컨테이너 도구가 없으면 아무것도 하지 않는다.
     */
    public static void removeOrphans(Context context) {
        String tool = context.env("KASL_CONTAINER", "podman");
        if (!Tools.has(tool)) {
            return;
        }
        removeOrphans(context, Podman.using(tool));
    }

    private static void removeOrphans(Context context, Podman podman) {
        HostLocks.run(ORPHAN_LOCK, () -> removeOrphans(args -> podman.command(args)
                .capture()
                .run(), HOST_PROCESSES, context.out(), context.err()));
    }

    /**
     * 이름이 {@value #NAME_PREFIX}{@code <pid>-<번호>}인 컨테이너 가운데 주인 프로세스가 이 PC에 없는 것을 지운다. 지운 것마다 한 줄을 찍고, 컨테이너 도구가 실패하면 알리고
     * 이어 간다(남은 컨테이너를 치우지 못해도 띄우기·내리기는 멈추지 않는다).
     *
     * <p>
     * 이름의 pid는 컨테이너를 띄운 이 PC의 JVM pid다(macOS·Windows에서도 컨테이너는 podman machine 안에 있지만 pid는 이 PC의 것이라 살았는지를 이 PC에서 본다). 같은
     * Podman을 여러 PC가 함께 쓰는 구성은 없다고 본다.
     *
     * @param tool
     *            컨테이너 도구의 인자(도구 이름 뒤)를 받아 돌린 결과
     * @return 지운 컨테이너의 이름
     */
    static List<String> removeOrphans(Function<List<String>, ProcResult> tool, Processes processes, PrintStream out,
            PrintStream err) {
        ProcResult listed;
        try {
            listed = tool.apply(listArgs());
        } catch (RuntimeException e) {
            err.println("경고: 브라우저 컨테이너 목록을 읽지 못해 남은 것을 치우지 않았습니다: " + e.getMessage());
            return List.of();
        }
        if (!listed.ok()) {
            err.println("경고: 브라우저 컨테이너 목록을 읽지 못해 남은 것을 치우지 않았습니다: " + listed.stderr()
                    .strip());
            return List.of();
        }
        List<String> removed = new ArrayList<>();
        for (String line : listed.lines()) {
            String[] fields = line.strip()
                    .split("\\s+", 2);
            Matcher matcher = NAME.matcher(fields[0]);
            if (!matcher.matches()) {
                continue;
            }
            long pid;
            try {
                pid = Long.parseLong(matcher.group(1));
            } catch (NumberFormatException e) {
                continue;
            }
            Instant created = fields.length > 1 ? createdAt(fields[1]) : null;
            if (!orphan(pid, created, processes)) {
                continue;
            }
            String name = fields[0];
            ProcResult result;
            try {
                result = tool.apply(List.of("rm", "--force", "--ignore", name));
            } catch (RuntimeException e) {
                err.println("경고: 남은 브라우저 컨테이너를 삭제하지 못했습니다(" + name + "): " + e.getMessage());
                continue;
            }
            if (result.ok()) {
                out.println("주인 프로세스(pid " + pid + ")가 없어 남은 브라우저 컨테이너를 삭제했습니다: " + name);
                removed.add(name);
            } else {
                err.println("경고: 남은 브라우저 컨테이너를 삭제하지 못했습니다(" + name + "): " + result.stderr()
                        .strip());
            }
        }
        out.flush();
        return removed;
    }

    /** 브라우저 컨테이너의 이름과 만든 시각(유닉스 초)을 빈칸으로 나눠 한 줄에 하나씩 읽는 인자(도구 이름 뒤). */
    static List<String> listArgs() {
        return List.of("ps", "--all", "--filter", "name=^" + NAME_PREFIX, "--format", "{{.Names}} {{.Created.Unix}}");
    }

    private static @Nullable Instant createdAt(String seconds) {
        try {
            return Instant.ofEpochSecond(Long.parseLong(seconds.strip()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 주인 프로세스가 없어졌는가. pid의 프로세스가 없으면 참이다. 있어도 컨테이너를 만든 뒤({@link #CLOCK_MARGIN}보다 늦게) 시작했으면 pid가 다른 프로세스에 다시 쓰인 것이라 참이다.
     * 시각을 모르면 살아 있는 것으로 본다(살아 있는 주인의 컨테이너는 지우지 않는다).
     */
    static boolean orphan(long pid, @Nullable Instant created, Processes processes) {
        LiveProcess process = processes.find(pid);
        if (process == null) {
            return true;
        }
        Instant started = process.started();
        return started != null && created != null && started.isAfter(created.plus(CLOCK_MARGIN));
    }

    /** 서버가 듣기 시작하고 게시한 포트가 이 PC에서 열릴 때까지 기다린다. 그 포트를 돌려준다. */
    private static int waitUntilListening(Podman podman, String name) {
        Instant limit = Instant.now()
                .plus(START_LIMIT);
        String logs = "";
        while (Instant.now()
                .isBefore(limit)) {
            ProcResult result = podman.command("logs", name)
                    .capture()
                    .mergeStderr()
                    .run();
            logs = result.stdout();
            if (logs.contains("Listening on")) {
                String port = podman.hostPort(name, SERVER_PORT + "/tcp");
                if (!port.isEmpty() && canConnect(Integer.parseInt(port))) {
                    return Integer.parseInt(port);
                }
            } else if (!podman.running(name)) {
                break;
            }
            pause();
        }
        throw DevToolException.fail("브라우저 컨테이너의 서버가 시작되지 않았습니다(" + name + "): " + logs.strip());
    }

    private static boolean canConnect(int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}), port), 1000);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static void pause() {
        try {
            Thread.sleep(250);
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            throw DevToolException.fail("중단했습니다");
        }
    }
}
