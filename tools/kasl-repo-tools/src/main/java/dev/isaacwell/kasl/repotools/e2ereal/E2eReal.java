package dev.isaacwell.kasl.repotools.e2ereal;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.BrowserContainer;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.LinkIssue;
import dev.isaacwell.kasl.devtools.core.LogLeaks;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.OwnedProcess;
import dev.isaacwell.kasl.devtools.core.Podman;
import dev.isaacwell.kasl.devtools.core.Ports;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.RunningProc;
import dev.isaacwell.kasl.devtools.core.SetupLinkNotice;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.newsite.text.GuideText;
import dev.isaacwell.kasl.repotools.CheckoutId;
import dev.isaacwell.kasl.repotools.e2econtainer.FailedRerun;
import dev.isaacwell.kasl.repotools.DevServicesCommand;

/**
 * 띄운 데모 사이트 하나(스택 하나, {@link Stack}. 첫 스택은 상태 폴더 {@code build/e2e-real/}, 컨테이너 {@code demoe2e-<작업 트리 id>-dev-*}).
 * {@link E2eRealCommand}가 쓴다.
 *
 * <p>
 * 이전 실행이 강제로 끝나 남긴 앱은 pid 파일과 시작 시각으로 찾는다({@link #appProcess}).
 */
public final class E2eReal {

    static final String SITE = "demoe2e";
    static final String DEFAULT_USERNAME = "e2e-owner";
    /** 관리자 화면의 주소. 운영에서는 사이트마다 정하는 값이고, 여기서는 개발 환경의 기본값과 같게 둔다. */
    static final String ADMIN_PATH = "/kasl-admin";
    static final int APP_PORT_BASE = 18400;
    /** 앱을 끌 때 TERM 뒤 KILL까지 기다리는 시간. */
    static final Duration APP_STOP_GRACE = Duration.ofSeconds(30);

    static final String NOT_UP = "E2E용 앱이 실행 중이 아닙니다";
    static final String ALREADY_UP = "E2E용 앱이 이미 실행 중입니다(같은 작업 트리의 다른 test e2e demo 실행)";

    /**
     * Playwright를 돌릴 때마다 먼저 비우는 횟수 제한 기록. 앱 인자로 끄는 것은 요청 수 제한(필터)뿐이고, 로그인 실패의 잠금(등록되지 않은 키의 IP별 10회/30분)과 업무의 횟수 제한은
     * 그대로 돈다. 테스트는 모두 127.0.0.1에서 오고(브라우저 컨테이너의 연결도 이 PC의 Playwright 테스트 러너가 연다) 기록은 DB에 남는다. 등록되지 않은 키로 시도하는
     * 테스트(admin-auth, admin-account의 복구)가 있어, 비우지 않으면 여러 번 돌린 시도가 쌓여 정상 로그인이 429로 막힌다. 테스트 도중에는 건드리지 않는다(인증을 우회하지 않는다).
     */
    static final String RESET_RATE_LIMITS_SQL = "DELETE FROM kasl.rate_limit";

    private static final Pattern USERNAME = Pattern.compile("[a-z0-9][a-z0-9._-]{2,31}");
    private static final Pattern EXPORT_LINE = Pattern.compile("[A-Z0-9_]+=.*");

    /**
     * 데모의 테스트용 본인인증 업체 연동을 켠다. 보호자 동의 E2E가 본인인증까지 실제 흐름대로 지나가게 한다. 데모의 설정 파일에는 없어 평소의 개발 실행과 운영에는 켜지지 않고, 운영 환경에서 켜면 앱이
     * 시작하지 않는다.
     */
    public static final String TEST_IDENTITY_ARG = "--demo.member.test-identity=true";

    /**
     * 둘째 구성의 설정(데모 application.yaml의 기본값을 바꾼다). 공급자는 가짜(fake)라 실제 LLM API를 부르지 않는다. 방문자 AI의 대화 하나는 3문까지(한도를 화면으로 확인한다),
     * 관리자 챗봇의 변경 도구는 확인 카드로만 실행된다. 회원 가입 방식은 초대(invite)다: 초대 메일의 링크로만 가입한다.
     *
     * <p>
     * AI 번역의 공개 표시는 기본이 끔이다. 둘째 구성은 켜서 공개 화면의 표시까지 본다. 방문자(IP)별·세션별 횟수 한도는 정해 둔 범위의 가장 큰 값으로 둔다(분당 60, 하루 1,000): 모든
     * 테스트가 한 IP에서 오므로 기본값(분당 5회)이면 결과가 실행 속도에 따라 달라진다. 한도는 대화의 질문 수(3문)로 화면까지 확인하고, 횟수 한도는 백엔드 통합 테스트가 본다.
     */
    public static final List<String> AI_INVITE_ARGS = List.of("--kasl.member.signup-mode=invite",
            "--kasl.ai.enabled=true",
            "--kasl.ai.tasks.translate.enabled=true", "--kasl.ai.disclose-translation=true",
            "--kasl.ai.admin-assistant.enabled=true", "--kasl.ai.visitor-assistant.enabled=true",
            "--kasl.ai.visitor-assistant.name=챗봇", "--kasl.ai.visitor-assistant.contact-path=/contact",
            "--kasl.ai.visitor-assistant.max-questions=3", "--kasl.ai.visitor-assistant.ip-per-minute=60",
            "--kasl.ai.visitor-assistant.ip-per-day=1000", "--kasl.ai.visitor-assistant.session-per-day=1000");

    /**
     * 셋째 구성의 설정(데모 application.yaml의 기본값을 바꾼다): 가입한 사람을 관리자가 승인하는 방식(approval)과, 이 PC를 앞단 서버로 믿어 전달 헤더의 방문자 IP로 판정하는 IP
     * 접근 제어. 테스트는 브라우저의 요청 헤더로 방문자 IP를 바꾼다. 국내 IP 목록 파일의 경로는 {@link #guardedArgs}가 더한다. 부가통신사업자로 답해(데모는 "아니요") 불법촬영물
     * 신고의 심의 요청도 본다.
     */
    static final List<String> GUARDED_ARGS = List.of("--kasl.member.signup-mode=approval",
            "--kasl.proxy.trusted-addresses=127.0.0.1", "--kasl.legal.telecom-business=yes",
            "--kasl.legal.preventive-measure-operator=no");

    /**
     * 넷째 구성의 설정: 데모를 물건과 디지털 콘텐츠를 판매하는 사이트로 실행한다. 판매 설정은 데모의 {@code application-selling.yaml}에 있다. 주문·결제 화면과 상점은 판매하는
     * 사이트의 프론트 빌드({@code npm run build:selling})에만 있어 이 구성은 따로 만든 jar({@link #sellingJar})로 실행한다.
     */
    public static final List<String> SELLING_ARGS = List.of("--spring.profiles.active=selling");

    /**
     * 셋째 구성의 국내 IP 목록: 이 PC(헤더가 없는 요청)와 문서용 대역(RFC 5737) 하나. 다른 문서용 대역(198.51.100.0/24)은 목록에 없어 국외로 판정된다
     * ({@code e2e/real/guarded/access-control.spec.ts}).
     */
    static final List<String> KR_IP_RANGES = List.of("# 실제 서버 E2E의 국내 IP 목록(지어낸 값)", "127.0.0.0/8",
            "203.0.113.0/24");

    private final Context context;
    private final Stack stack;
    /** 하위 프로세스의 출력을 받을 파일. 없으면(첫 스택) 하위 프로세스가 이 프로세스의 출력에 바로 쓴다. */
    private final @Nullable Path log;
    private final Path root;
    private final Path stateDir;
    private final Path stackFile;
    private final Path appLog;
    private final Path pidFile;
    private final Path linkFile;
    private final Path maintDir;
    private final Path maintMarker;
    private final Path previewLinkFile;
    private final Path krIpRangesFile;
    private final Path authDir;
    private final Path leakMarkers;
    private final Path defaultJar;
    private final Path sellingJar;
    private final Path demoFrontend;
    private final String bootstrapUsername;
    private final PrintStream out;
    private boolean traceOnRerun;

    /** 이 실행이 띄운 앱. 정리 목록에도 올라 있다. */
    private volatile @Nullable RunningProc app;

    /** 브라우저 컨테이너(처음 Playwright를 돌릴 때 실행하고, 이 명령이 끝나면 지운다). */
    private @Nullable BrowserContainer browsers;

    /**
     * 환경을 읽고 도구(podman, node, npm)가 있는지 확인한다.
     *
     * @param log
     *            하위 프로세스(Playwright)의 출력을 덧붙일 파일(동시에 도는 스택의 기록). 주면 {@code context}의 출력도 같은 파일에 덧붙이는 것이어야 한다. 없으면 하위
     *            프로세스가 이 프로세스의 출력에 바로 쓴다
     */
    public E2eReal(Context context, Stack stack, @Nullable Path log) {
        this.context = context;
        this.stack = stack;
        this.log = log;
        this.root = context.root();
        this.stateDir = stack.stateDir(root);
        this.stackFile = stateDir.resolve("stack.env");
        this.appLog = stateDir.resolve("app.log");
        this.pidFile = stateDir.resolve("app.pid");
        this.linkFile = stateDir.resolve("setup-link");
        this.maintDir = stateDir.resolve("maint");
        this.maintMarker = maintDir.resolve("on");
        this.previewLinkFile = stateDir.resolve("preview-link");
        this.krIpRangesFile = stateDir.resolve("kr-ip-ranges");
        this.authDir = stateDir.resolve("auth");
        this.leakMarkers = stateDir.resolve(LogLeaks.MARKERS_FILE);
        this.defaultJar = demoJar(root);
        this.sellingJar = sellingJar(root);
        this.demoFrontend = root.resolve("examples/demo-site/frontend");
        this.out = context.out();
        this.bootstrapUsername = bootstrapUsername(context.env("KASL_E2E_BOOTSTRAP_USERNAME"),
                EnvFile.readIfExists(stackFile)
                        .get("KASL_E2E_ADMIN_USERNAME"));
        for (String tool : List.of("podman", "node", "npm")) {
            Tools.require(tool);
        }
    }

    /**
     * 첫 관리자의 아이디. 환경 변수, 이미 띄운 스택의 stack.env, 기본값({@value #DEFAULT_USERNAME}) 순서로 찾는다. 형식이 틀리면 사용법 오류(2).
     */
    static String bootstrapUsername(@Nullable String fromEnv, @Nullable String fromStack) {
        String name = fromEnv;
        if (name == null || name.isEmpty()) {
            name = fromStack;
        }
        if (name == null || name.isEmpty()) {
            name = DEFAULT_USERNAME;
        }
        if (!USERNAME.matcher(name)
                .matches()) {
            throw DevToolException.usage("KASL_E2E_BOOTSTRAP_USERNAME의 모양이 틀렸습니다");
        }
        return name;
    }

    /** 데모 사이트의 개발용 실행 jar({@code bootDevJar}). 버전은 저장소의 {@code gradle.properties}의 {@code version}에서 읽는다. */
    public static Path demoJar(Path root) {
        Properties properties = new Properties();
        Path file = root.resolve("gradle.properties");
        try (InputStream in = Files.newInputStream(file)) {
            properties.load(in);
        } catch (IOException e) {
            throw DevToolException.fail("gradle.properties를 읽지 못했습니다: " + file);
        }
        String version = properties.getProperty("version", "")
                .strip();
        if (version.isEmpty()) {
            throw DevToolException.fail("gradle.properties에 version이 없습니다: " + file);
        }
        return root.resolve("examples/demo-site/backend/build/dev-libs/demo-site-" + version + ".jar");
    }

    /** 판매하는 사이트의 프론트 빌드를 넣은 실행 jar. Gradle의 결과 폴더에는 기본 구성의 jar가 남도록 따로 복사해 둔다. */
    public static Path sellingJar(Path root) {
        return root.resolve("build/e2e-selling")
                .resolve(demoJar(root).getFileName());
    }

    /**
     * 데모의 실행 jar를 두 번 만드는 명령의 순서: 판매하는 사이트의 것을 만들어 {@link #sellingJar}로 옮긴 뒤 기본 구성의 것을 만든다. 두 빌드가 같은 {@code dist/}에
     * 기록하므로 기본 구성을 나중에 만들어, 화면 E2E가 읽는 {@code dist/}와 Gradle의 결과 폴더에 기본 구성이 남게 한다.
     */
    public static void keepSellingJar(Path root) {
        Path kept = sellingJar(root);
        try {
            Files.createDirectories(kept.getParent());
            Files.copy(demoJar(root), kept, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 지금 구성이 실행하는 jar. */
    private Path jar() {
        return stackValue("KASL_E2E_VARIANT").equals("selling") ? sellingJar : defaultJar;
    }

    /** 이 작업 트리의 그 스택의 잠금을 프로세스가 끝날 때까지 잡는다. 다른 실행이 쥐고 있으면 멈춘다. 스택마다 잠금이 따로라 스택끼리는 서로 막지 않는다. */
    public static void lock(Context context, Stack stack) {
        CheckoutId.lockOrFail(stack.lockName(), "test e2e demo", context.root());
    }

    /** 이 사이트의 스택. */
    public Stack stack() {
        return stack;
    }

    /** 이 사이트의 알림을 찍는 곳. */
    public PrintStream out() {
        return out;
    }

    public Path stateDir() {
        return stateDir;
    }

    /** stack.env의 값. 없으면 빈 문자열. */
    public String stackValue(String key) {
        String value = EnvFile.readIfExists(stackFile)
                .get(key);
        return value == null ? "" : value;
    }

    /** Playwright에 줄 브라우저 컨테이너의 환경 변수. 처음 부를 때 실행한다. */
    public Map<String, String> browserEnv() {
        BrowserContainer started = browsers;
        if (started == null) {
            started = BrowserContainer.start(context, root.resolve("frontend"), "frontend");
            browsers = started;
        }
        return started.env();
    }

    // ---- 앱 프로세스

    /**
     * pid 파일로 다시 찾은 앱(이전 실행이 남긴 것 포함). 다른 프로세스가 같은 pid를 받았을 수 있으므로 시작 시각으로 이 도구가 띄운 것인지 확인한다({@link OwnedProcess}).
     * Windows의 JDK는 다른 프로세스의 명령줄을 주지 않으므로 명령줄이 없어도 받아들인다.
     */
    Optional<ProcessHandle> appProcess() {
        return OwnedProcess.find(pidFile, jar().toString());
    }

    public boolean appRunning() {
        RunningProc started = app;
        return (started != null && started.isAlive()) || appProcess().isPresent();
    }

    /** 컨테이너 상태 파일의 값(DB 접속 정보, imaging 주소)을 환경 변수로 주어 jar를 실행하는 명령. */
    Proc jarProc(List<String> args) {
        // 이 도구를 돌리는 JDK의 java로 띄운다(데모 사이트도 같은 JDK 25로 돈다).
        // 실행 스크립트(kasl-repo)가 자기 명령에 주는 환경 변수는 앱에 넘기지 않는다
        return Proc.javaJar(jar(), args)
                .envRemove("KASL_DEV_ROOT")
                .envRemove("KASL_DEV_LAUNCHED")
                .env(appEnv(stateDir.resolve(SITE + ".env"), stateDir, bootstrapUsername));
    }

    /** jar에 줄 환경 변수. 상태 파일의 {@code [A-Z0-9_]+=} 줄(같은 이름이면 뒤의 줄)에 사이트의 값을 더한다. */
    static Map<String, String> appEnv(Path servicesEnv, Path stateDir, String username) {
        Map<String, String> env = new LinkedHashMap<>();
        if (Files.isReadable(servicesEnv)) {
            try {
                for (String raw : Files.readAllLines(servicesEnv, StandardCharsets.UTF_8)) {
                    String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
                    if (EXPORT_LINE.matcher(line)
                            .matches()) {
                        int eq = line.indexOf('=');
                        env.put(line.substring(0, eq), line.substring(eq + 1));
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        env.put("KASL_SITE_CODE", SITE);
        env.put("KASL_FILES_DIR", stateDir.resolve("uploads")
                .toString());
        env.put("KASL_ADMIN_BOOTSTRAPUSERNAME", username);
        // 서버 작업 결과 파일 폴더. 운영 서버의 /srv/<사이트>/status에 해당하고, 앱이 운영자 정기 작업의 결과 파일을 여기서 읽는다
        env.put("KASL_STATUS_DIR", statusDir(stateDir).toString());
        env.put("KASL_ADMIN_PATH", ADMIN_PATH);
        return env;
    }

    /** 서버 작업 결과 파일 폴더: 서버 도구의 {@code KASL_SRV_ROOT}를 {@code <상태 폴더>/srv}로 두었을 때의 {@code <사이트>/status}. */
    static Path statusDir(Path stateDir) {
        return stateDir.resolve("srv")
                .resolve(SITE)
                .resolve("status");
    }

    /** 앱 기동 인자. */
    static List<String> startArgs(int port, String variant, Path maintMarker) {
        List<String> args = new ArrayList<>(List.of("--server.port=" + port, "--server.address=127.0.0.1",
                "--kasl.site.base-url=http://localhost:" + port, "--kasl.security.rate-limit.enabled=false",
                "--kasl.maintenance.marker=" + maintMarker, TEST_IDENTITY_ARG));
        if (variant.equals("alt")) {
            args.addAll(AI_INVITE_ARGS);
        }
        if (variant.equals("selling")) {
            args.addAll(SELLING_ARGS);
        }
        return args;
    }

    /** 셋째 구성이 기본 인자에 더하는 인자. */
    static List<String> guardedArgs(Path krIpRangesFile) {
        List<String> args = new ArrayList<>(GUARDED_ARGS);
        args.add("--kasl.access.kr-ip-ranges-file=" + krIpRangesFile);
        return List.copyOf(args);
    }

    /**
     * 앱을 실행하고 /health가 답할 때까지 기다린다. 앱은 이 명령의 정리 목록에 올린다: 어디서 실패하든(예외, Ctrl+C) 이 명령이 끝날 때 핸들로 끈다. pid 파일에는 pid와 시작 시각을
     * 적어, 이 명령이 강제로 끝나도 다음 실행이 남은 앱을 찾게 한다.
     *
     * <ul>
     * <li>주소는 localhost여야 한다: 패스키의 RP ID는 도메인이고, 개발 환경의 http 예외도 localhost뿐이다.
     * <li>공개·인증 API의 IP별 횟수 제한은 끈다(개발 환경에서만 끌 수 있다). 테스트가 모두 한 IP에서 오고 테스트마다 실제로 로그인하므로, 켜 두면 관리자 로그인 한도(분당 60회)에 걸려
     * 결과가 실행 속도에 따라 달라진다.
     * <li>점검 표시 파일의 경로를 준다. 파일이 없으면 평소대로 돌고, 점검 구성({@link #maintenanceRun})이 만들고 지운다.
     * </ul>
     */
    void startApp(int port, String variant) throws InterruptedException {
        String effective = variant.isEmpty() ? "default" : variant;
        out.printf("앱 기동: http://localhost:%d (구성 %s)%n", port, effective);
        out.flush();
        createDirectories(stateDir.resolve("uploads"));
        createDirectories(statusDir(stateDir));
        createDirectories(maintDir);
        // pid 파일의 프로세스가 살아 있는데 이 도구의 앱인지 확인하지 못하면 덮어쓰지 않는다: 덮어쓰면 그 앱을 다시 찾을 수 없다
        if (OwnedProcess.lookup(pidFile, jar().toString())
                .match() == OwnedProcess.Match.UNPROVEN) {
            throw DevToolException.fail(OwnedProcess.unprovenNotice(pidFile, OwnedProcess.recordedPid(pidFile)));
        }
        List<String> args = startArgs(port, effective, maintMarker);
        if (effective.equals("guarded")) {
            writeString(krIpRangesFile, joinLines(KR_IP_RANGES));
            args.addAll(guardedArgs(krIpRangesFile));
        }
        RunningProc app = jarProc(args).stdout(Sink.file(appLog))
                .mergeStderr()
                .stopGrace(APP_STOP_GRACE)
                .cleanups(context.cleanups())
                .start();
        this.app = app;
        OwnedProcess.record(pidFile, app.handle());

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        URI health = URI.create("http://127.0.0.1:" + port + "/health");
        int tries = 0;
        while (!healthy(client, health)) {
            tries++;
            if (tries >= 3 && !app.isAlive()) {
                throw DevToolException.fail("앱이 시작하지 못했습니다: " + appLog);
            }
            if (tries >= 120) {
                throw DevToolException.fail("앱이 준비되지 않았습니다: " + appLog);
            }
            Thread.sleep(1000);
        }
    }

    /** 연결되고 상태 코드가 400보다 작으면 참. */
    private static boolean healthy(HttpClient client, URI uri) throws InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();
        try {
            return client.send(request, HttpResponse.BodyHandlers.discarding())
                    .statusCode() < 400;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * 이 실행이 띄운 앱은 핸들로 끄고 pid 파일을 지운다. 띄운 앱이 없으면 이전 실행이 남긴 앱을 pid 파일로 찾아 끈다({@link OwnedProcess}). 그 프로세스가 이 도구의 앱인지
     * 확인하지 못하면 끄지 않고, pid 파일도 남긴 채 알린다.
     */
    void stopApp() {
        RunningProc started = app;
        if (started != null) {
            started.stop(APP_STOP_GRACE);
            app = null;
            OwnedProcess.delete(pidFile);
            return;
        }
        OwnedProcess.Lookup found = OwnedProcess.stop(pidFile, jar().toString(), APP_STOP_GRACE);
        if (found.match() == OwnedProcess.Match.UNPROVEN) {
            out.println(OwnedProcess.unprovenNotice(pidFile, found.pid()));
            out.flush();
        }
    }

    // ---- 빌드

    void build() {
        if (context.flag("KASL_E2E_SKIP_BUILD")) {
            for (Path jar : List.of(defaultJar, sellingJar)) {
                if (!Files.isReadable(jar)) {
                    throw DevToolException.fail("jar가 없습니다: " + jar);
                }
            }
            return;
        }
        out.println("프론트 빌드…");
        out.flush();
        Proc.of("node", root.resolve("frontend/scripts/link-demo-site.js")
                .toString())
                .check();
        Path coreLog = stateDir.resolve("frontend-core-build.log");
        if (!Proc.of(Tools.npm(), "--prefix", root.resolve("frontend")
                .toString(), "run", "build", "-w", "@isaacwell/kasl")
                .stdout(Sink.file(coreLog))
                .mergeStderr()
                .run()
                .ok()) {
            throw DevToolException.fail("코어 프론트 빌드 실패: " + coreLog);
        }
        buildJar("build:selling", "-selling");
        keepSellingJar(root);
        buildJar("build", "");
    }

    /** 데모 프론트(그 npm 스크립트)와 그것을 넣은 실행 jar를 만든다. */
    private void buildJar(String script, String logSuffix) {
        Path demoLog = stateDir.resolve("frontend-demo-build" + logSuffix + ".log");
        if (!Proc.of(Tools.npm(), "--prefix", demoFrontend.toString(), "run", script)
                .stdout(Sink.file(demoLog))
                .mergeStderr()
                .run()
                .ok()) {
            throw DevToolException.fail("데모 프론트 빌드 실패: " + demoLog);
        }
        out.println("실행 jar 만들기…");
        out.flush();
        Path bootJarLog = stateDir.resolve("bootjar" + logSuffix + ".log");
        if (!Proc.of(Tools.gradlew(root)
                .toString(), "--no-daemon", "--quiet", ":demo-site:bootDevJar")
                .dir(root)
                .stdout(Sink.file(bootJarLog))
                .mergeStderr()
                .run()
                .ok()) {
            throw DevToolException.fail("bootDevJar 실패: " + bootJarLog);
        }
    }

    private void migrate() {
        Path log = stateDir.resolve("migrate.log");
        if (!jarProc(List.of("--kasl.mode=migrate")).stdout(Sink.file(log))
                .mergeStderr()
                .run()
                .ok()) {
            throw DevToolException.fail("migrate 실패: " + log);
        }
    }

    // ---- 하위 명령

    public void up() throws InterruptedException {
        createDirectories(stateDir);
        createDirectories(authDir);
        if (Os.isPosix()) {
            try {
                Files.setPosixFilePermissions(authDir, PosixFilePermissions.fromString("rwx------"));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        if (appRunning()) {
            throw DevToolException.fail(ALREADY_UP);
        }

        build();
        // 로그 누출 검사의 표시 값은 실행할 때마다 새로 쌓는다
        deleteIfExists(leakMarkers);
        out.println("개발용 컨테이너…");
        out.flush();
        devServices("up");
        if (EnvFile.readIfExists(stateDir.resolve(SITE + ".env"))
                .getOrDefault("SPRING_DATASOURCE_PASSWORD", "")
                .isEmpty()) {
            throw DevToolException.fail("DB 역할을 만들지 못했습니다");
        }

        out.println("스키마 변경(migrate)…");
        out.flush();
        migrate();

        int port = Ports.freeFrom(APP_PORT_BASE);
        String baseUrl = "http://localhost:" + port;
        startApp(port, "default");

        EnvFile.writePrivate(stackFile, stackLines(baseUrl, bootstrapUsername, stateDir, mailUrl()));

        // 첫 관리자의 설정 링크: 서버 명령의 표준 출력에서 링크 줄만 파일로 옮긴다(화면에 찍지 않는다)
        deleteMatching(authDir, "*.json");
        Path log = stateDir.resolve("issue-reset-link.log");
        List<String> links = LinkIssue.run(
                jarProc(List.of("--kasl.ops=issue-reset-link", "--kasl.site.base-url=" + baseUrl,
                        "--username=" + bootstrapUsername, "--reason=E2E 첫 관리자 설정")),
                LinkIssue.setupLink(baseUrl), log);
        FileOps.writePrivate(linkFile, joinLines(links));
        registerLinkTokens(links);
        if (links.isEmpty()) {
            throw DevToolException.fail("설정 링크를 발급하지 못했습니다: " + log);
        }
        GuideText guide = new GuideText().blank()
                .line("E2E용 데모 사이트를 실행했습니다. 테스트가 끝나면 멈추고 지웁니다.")
                .blank()
                .item("사이트", baseUrl + "/")
                .item("관리자 화면", baseUrl + ADMIN_PATH);
        // 링크 자체는 찍지 않는다(비밀번호와 같다). 보는 명령만 알린다. 문장은 사이트의 test e2e와 함께 쓴다
        SetupLinkNotice.addTo(guide, root.relativize(linkFile), Os.isWindows());
        out.println(guide.blank());
        out.flush();
    }

    /** 빌드 없이 앱만 다른 구성으로 다시 실행한다(같은 DB, 같은 주소). 구성은 stack.env에 적어 Playwright가 그 구성의 테스트를 고르게 한다. */
    public void switchVariant(String variant) throws InterruptedException {
        String baseUrl = stackValue("KASL_E2E_BASE_URL");
        if (baseUrl.isEmpty()) {
            throw DevToolException.fail(NOT_UP);
        }
        stopApp();
        setVariant(variant);
        startApp(portOf(baseUrl), variant);
    }

    public void down() {
        stopApp();
        deleteIfExists(maintMarker);
        deleteIfExists(previewLinkFile);
        deleteIfExists(krIpRangesFile);
        deleteIfExists(stackFile);
        deleteIfExists(linkFile);
        deleteIfExists(leakMarkers);
        FileOps.deleteRecursively(authDir);
        FileOps.deleteRecursively(stateDir.resolve("uploads"));
        FileOps.deleteRecursively(stateDir.resolve("srv"));
        devServices("down", "--purge");
    }

    /**
     * 이 스택에 남은 것이 있는가: 앱, 상태 파일, 개발용 컨테이너(DB·imaging), DB 볼륨. {@code test e2e demo}가 시작할 때 이전 실행이 강제로 끝나 남긴 것을 찾는 데 쓴다.
     */
    public boolean hasLeftovers() {
        if (appRunning() || Files.exists(stackFile) || Files.exists(stateDir.resolve(SITE + ".env"))) {
            return true;
        }
        Podman podman = Podman.require();
        String names = stack.names(root);
        return podman.exists(names + "-dev-db") || podman.exists(names + "-dev-imaging")
                || podman.volumeExists(names + "-dev-db-data");
    }

    /** 첫 실행은 기록 없이 돌리고 실패한 테스트만 기록을 켜고 다시 돌릴지 정한다({@link FailedRerun}). */
    public void traceOnRerun(boolean on) {
        traceOnRerun = on;
    }

    /**
     * 횟수 제한 기록을 비우고 브라우저 컨테이너로 Playwright를 돌린 뒤 로그 누출 검사를 한다. {@link #traceOnRerun}이면 실패한 테스트만 기록을 켜고 같은 서버(같은 DB 상태)에서
     * 곧바로 다시 돌린다(결과는 첫 실행의 것).
     */
    private int runPlaywright(List<String> playwrightArgs) {
        requireUp();
        FailedRerun.Playwright playwright = (extraArgs, env, output) -> {
            resetRateLimits();
            List<String> command = new ArrayList<>(
                    List.of("node", "node_modules/@playwright/test/cli.js", "test", "--config",
                            "playwright.real.config.ts"));
            command.addAll(playwrightArgs);
            if (!extraArgs.isEmpty()) {
                // 다시 돌릴 때만 결과 폴더를 바꾼다(스택의 --output보다 뒤에 두어 그것을 덮는다)
                command.add("--output=" + output);
                command.addAll(extraArgs);
            }
            Proc proc = Proc.of(command)
                    .dir(demoFrontend)
                    .env("KASL_E2E_STACK", stackFile.toString())
                    .env(browserEnv())
                    .env(env);
            Path target = log;
            if (target != null) {
                out.flush();
                proc.stdout(Sink.append(target))
                        .mergeStderr();
            }
            return proc.run()
                    .exitCode();
        };
        Path output = outputDir(playwrightArgs);
        if (!traceOnRerun) {
            int status = playwright.run(List.of(), Map.of(), output);
            int leaks = checkLogs();
            return status != Exit.OK ? status : leaks;
        }
        String variant = stackValue("KASL_E2E_VARIANT");
        return FailedRerun.run(rerunLabel(stack, variant), output, rerunDir(output, variant), playwright,
                new FailedRerun.AfterCheck("로그 누출 검사", this::checkLogs),
                FailedRerun.Evidence.of(context.env(FailedRerun.EVIDENCE_ENV), leakMarkers), out);
    }

    /** 구성의 이름(다시 돌릴 결과 폴더에 붙는다). */
    static final List<String> VARIANTS = List.of("default", "maintenance", "alt", "guarded", "selling");

    /**
     * 이 스택의 모든 구성의 다시 돌린 결과(폴더와 보고)를 지운다. 한 스택의 다섯 구성을 돌리기 전에 부른다: 앞 구성에서 실패해 멈추면 뒤 구성의 이전 trace가 이번 것처럼 남기 때문이다. 다른
     * 스택의 것은 이름이 달라 건드리지 않는다.
     */
    public void clearOldReruns(List<String> args) {
        for (Path rerun : oldReruns(outputDir(variantArgs(stack, args)))) {
            FailedRerun.clear(rerun);
        }
    }

    /** {@link #clearOldReruns}가 지우는 다시 돌릴 결과 폴더(구성마다 하나, 보고는 {@link FailedRerun#clear}가 함께 지운다). */
    static List<Path> oldReruns(Path output) {
        List<Path> reruns = new ArrayList<>();
        for (String variant : VARIANTS) {
            reruns.add(rerunDir(output, variant));
        }
        return List.copyOf(reruns);
    }

    /** 다시 돌린 실행을 알리는 이름: {@code e2e-<스택>-<구성>}. */
    static String rerunLabel(Stack stack, String variant) {
        return "e2e-" + stack.name() + "-" + (variant.isEmpty() ? "default" : variant);
    }

    /**
     * 다시 돌릴 결과 폴더: {@code <결과 폴더>-<구성>-rerun}. 구성(기본·점검·둘째·셋째)마다 따로 두어 한 실행의 다른 구성이 앞 구성의 기록을 덮지 않게 한다(첫 실행의 결과 폴더는
     * Playwright가 시작할 때마다 비운다).
     */
    static Path rerunDir(Path output, String variant) {
        return output.resolveSibling(output.getFileName() + "-" + (variant.isEmpty() ? "default" : variant) + "-rerun");
    }

    /** Playwright의 결과 폴더: 인자의 마지막 {@code --output=}, 없으면 설정의 {@code test-results/real}. */
    private Path outputDir(List<String> playwrightArgs) {
        String output = "test-results/real";
        for (String arg : playwrightArgs) {
            if (arg.startsWith("--output=")) {
                output = arg.substring("--output=".length());
            }
        }
        return demoFrontend.resolve(output);
    }

    /** 앱 기록의 로그 누출 검사가 보는 파일: 앱, 스키마 변경, 서버 명령의 표준 오류. */
    List<Path> appLogs() {
        return List.of(appLog, stateDir.resolve("migrate.log"), stateDir.resolve("issue-reset-link.log"),
                stateDir.resolve("issue-preview-link.log"));
    }

    /**
     * 로그 누출 검사: 띄운 앱의 기록에서 E2E가 알린 값({@link LogLeaks#MARKERS_FILE})과 개인정보·비밀 값의 형식을 찾는다. 나오면 실패(1)이고 값 전체는 찍지 않는다.
     * Playwright가 끝날 때마다 돈다(구성을 바꾸면 앱 기록이 새로 시작한다).
     */
    int checkLogs() {
        LogLeaks.Markers markers = LogLeaks.readMarkers(leakMarkers);
        List<LogLeaks.Finding> found = LogLeaks.scan(appLogs(), markers);
        if (!found.isEmpty()) {
            context.err()
                    .println(LogLeaks.report("실제 서버 E2E", found));
            context.err()
                    .flush();
            return Exit.FAIL;
        }
        out.printf("로그 누출 검사(실제 서버 E2E): 표시 값 %d개와 개인정보·비밀 값의 모양을 앱 기록에서 찾았습니다: 없음%n",
                markers.find()
                        .size());
        out.flush();
        return Exit.OK;
    }

    /** 서버 명령이 발급한 링크의 토큰을 로그 누출 검사의 표시 값으로 알린다(표준 출력으로만 넘기고 앱 기록에는 없어야 한다). */
    private void registerLinkTokens(List<String> links) {
        List<String> tokens = new ArrayList<>();
        for (String link : links) {
            String token = LogLeaks.fragment(link);
            if (token != null) {
                tokens.add(token);
            }
        }
        LogLeaks.register(leakMarkers, tokens);
    }

    /**
     * 지금 구성의 테스트를 이 스택의 엔진으로 돌린다. 첫 관리자를 등록하는 setup 프로젝트가 함께 돌고, 이미 등록했으면 건너뛴다. Playwright 인자를 주면 스택의
     * {@code --project}와 결과 폴더 뒤에 붙이고 {@code --pass-with-no-tests}를 더한다: 인자(파일, {@code --grep})에 맞는 테스트가 이 구성에 없어도 실패하지
     * 않아야 한다. Playwright는 의존 프로젝트에 파일·{@code --grep} 필터를 적용하지 않으므로 setup은 빠지지 않는다(Playwright 1.65에서 확인).
     */
    int runVariant(List<String> args) {
        return runPlaywright(variantArgs(stack, args));
    }

    /** {@link #runVariant}가 Playwright에 넘기는 인자. */
    static List<String> variantArgs(Stack stack, List<String> args) {
        List<String> all = new ArrayList<>(stack.playwrightArgs());
        if (!args.isEmpty()) {
            all.add("--pass-with-no-tests");
            all.addAll(args);
        }
        return List.copyOf(all);
    }

    /**
     * 점검 구성: 앱을 다시 띄우지 않고 점검 표시 파일을 만들어 서버 명령 issue-preview-link로 확인 링크를 받은 뒤 e2e/real/maintenance/*.spec.ts를 돌린다(이 스택의
     * 엔진). 끝나면 표시 파일을 지우고 구성을 되돌린다(실패해도).
     */
    int maintenanceRun(List<String> args) {
        String baseUrl = stackValue("KASL_E2E_BASE_URL");
        String previous = stackValue("KASL_E2E_VARIANT");
        if (baseUrl.isEmpty() || !appRunning()) {
            throw DevToolException.fail(NOT_UP);
        }
        setVariant("maintenance");
        try {
            createDirectories(maintDir);
            writeString(maintMarker, maintMarkerLine(Instant.now(), ProcessHandle.current()
                    .pid()));
            Path log = stateDir.resolve("issue-preview-link.log");
            List<String> links = LinkIssue.run(
                    jarProc(List.of("--kasl.ops=issue-preview-link", "--kasl.site.base-url=" + baseUrl,
                            "--kasl.maintenance.marker=" + maintMarker, "--reason=E2E 점검 중 확인", "--valid-for=30m")),
                    previewLinkPattern(baseUrl), log);
            FileOps.writePrivate(previewLinkFile, joinLines(links));
            registerLinkTokens(links);
            if (links.isEmpty()) {
                context.err()
                        .println("확인 링크를 발급하지 못했습니다: " + log);
                return Exit.FAIL;
            }
            return runVariant(args);
        } finally {
            deleteIfExists(maintMarker);
            deleteIfExists(previewLinkFile);
            setVariant(previous.isEmpty() ? "default" : previous);
        }
    }

    /** 횟수 제한 기록을 비운다({@link #RESET_RATE_LIMITS_SQL}). DB 컨테이너 안의 psql로 한다: 앱에 테스트용 우회 기능을 두지 않는다. */
    private void resetRateLimits() {
        String db = stack.names(root) + "-dev-db";
        if (!Podman.require()
                .command(resetRateLimitsArgs(db))
                .capture()
                .run()
                .ok()) {
            throw DevToolException.fail("횟수 제한 기록을 비우지 못했습니다(DB 컨테이너 " + db + ")");
        }
    }

    static List<String> resetRateLimitsArgs(String dbContainer) {
        return List.of("exec", dbContainer, "psql", "--username=postgres", "--dbname=" + SITE, "--no-psqlrc",
                "--quiet", "--set", "ON_ERROR_STOP=1", "--command", RESET_RATE_LIMITS_SQL);
    }

    private void requireUp() {
        if (!Files.isReadable(stackFile) || !appRunning()) {
            throw DevToolException.fail(NOT_UP);
        }
    }

    private void devServices(String... args) {
        Map<String, String> env = new LinkedHashMap<>(context.env());
        env.put("KASL_DEV_SITE", SITE);
        env.put("KASL_DEV_STATE_DIR", stateDir.toString());
        env.put("KASL_DEV_NAME_SUFFIX", stack.nameSuffix());
        Context services = new Context(context.workspace(), context.cwd(), env, context.out(), context.err(),
                context.cleanups());
        new DevServicesCommand().run(services, List.of(args));
    }

    /** 받은 메일을 읽는 주소(개발용 컨테이너의 mailpit). 테스트가 그 API로 메일을 꺼낸다. */
    private String mailUrl() {
        return EnvFile.readIfExists(stateDir.resolve(SITE + ".env"))
                .getOrDefault("KASL_DEV_MAIL_UI", "");
    }

    private void setVariant(String variant) {
        String text;
        try {
            text = Files.readString(stackFile, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        FileOps.writePrivate(stackFile, withVariant(text, variant));
    }

    // ---- 순수한 계산(테스트가 본다)

    /** stack.env의 줄. Playwright가 읽는다. */
    static List<String> stackLines(String baseUrl, String username, Path stateDir, String mailUrl) {
        return List.of("# ./kasl-repo test e2e demo가 만든 파일. Playwright가 읽습니다.",
                "KASL_E2E_BASE_URL=" + baseUrl,
                "KASL_E2E_ADMIN_PATH=" + ADMIN_PATH, "KASL_E2E_ADMIN_USERNAME=" + username,
                "KASL_E2E_STATE_DIR=" + stateDir, "KASL_E2E_MAIL_URL=" + mailUrl, "KASL_E2E_VARIANT=default");
    }

    /** {@code KASL_E2E_VARIANT=} 줄을 빼고 끝에 새 값을 붙인다. */
    static String withVariant(String stackText, String variant) {
        StringBuilder rest = new StringBuilder();
        for (String line : stackText.split("\n", -1)) {
            if (!line.startsWith("KASL_E2E_VARIANT=")) {
                rest.append(line)
                        .append('\n');
            }
        }
        String kept = rest.toString()
                .replaceAll("\n+$", "");
        return kept + "\nKASL_E2E_VARIANT=" + variant + "\n";
    }

    /** 점검 중 확인 링크({@code <주소>/maintenance-preview#<토큰>}). */
    static Pattern previewLinkPattern(String baseUrl) {
        return Pattern.compile("^" + Pattern.quote(baseUrl) + "/maintenance-preview#\\S*");
    }

    /** 점검 표시 파일의 내용: {@code <UTC 시각(초까지)> e2e-<pid>}. */
    static String maintMarkerLine(Instant now, long pid) {
        return now.truncatedTo(ChronoUnit.SECONDS) + " e2e-" + pid + "\n";
    }

    static int portOf(String baseUrl) {
        return Integer.parseInt(baseUrl.substring(baseUrl.lastIndexOf(':') + 1));
    }

    private static String joinLines(List<String> lines) {
        StringBuilder text = new StringBuilder();
        for (String line : lines) {
            text.append(line)
                    .append('\n');
        }
        return text.toString();
    }

    // ---- 파일

    private static void createDirectories(Path directory) {
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void deleteIfExists(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void writeString(Path file, String text) {
        try {
            Files.writeString(file, text, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void deleteMatching(Path directory, String glob) {
        if (!Files.isDirectory(directory)) {
            return;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, glob)) {
            for (Path file : files) {
                Files.deleteIfExists(file);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
