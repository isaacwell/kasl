package dev.isaacwell.kasl.devtools.site.e2ereal;

import java.io.IOException;
import java.io.OutputStream;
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
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.ChildOutput;
import dev.isaacwell.kasl.devtools.core.BrowserContainer;
import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.FrontendModules;
import dev.isaacwell.kasl.devtools.core.HostLocks;
import dev.isaacwell.kasl.devtools.core.LinkIssue;
import dev.isaacwell.kasl.devtools.core.LogLeaks;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.OwnedProcess;
import dev.isaacwell.kasl.devtools.core.Podman;
import dev.isaacwell.kasl.devtools.core.Ports;
import dev.isaacwell.kasl.devtools.core.SiteCode;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.RunningProc;
import dev.isaacwell.kasl.devtools.core.SetupLinkNotice;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.WorkTreeId;
import dev.isaacwell.kasl.devtools.site.rundev.RunDevCommand;
import dev.isaacwell.kasl.devtools.site.services.ServicesCommand;
import dev.isaacwell.kasl.devtools.site.services.ServicesSettings;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 이 사이트를 실제로 띄워(PostgreSQL 18, imgproxy, 프론트 빌드 산출물을 넣은 실행 jar) 브라우저로 확인한다. KASL 저장소의 {@code test e2e demo}를 사이트용으로 줄인
 * 것이다.
 *
 * <pre>
 *   ./kasl test e2e [--only-browser=&lt;엔진&gt;] [-- &lt;playwright 인자&gt;]       실행하고 → 확인하고(Chromium, Firefox) → 중지한다(실패해도 중지한다)
 * </pre>
 *
 * <p>
 * 앞선 실행이 강제로 끝나 남긴 것(앱, 컨테이너, 데이터, 브라우저 컨테이너)은 다음 실행이 시작할 때 지운다. 평소 개발용 실행({@code start}·{@code dev})과는 사이트 코드와 상태 폴더가
 * 달라 서로 건드리지 않는다.
 *
 * <p>
 * 하는 일: ① 개발용 컨테이너({@code start --no-app}의 코드, 사이트 코드 {@code <사이트 코드 앞 13자>e2e}, 빈 포트) ② 실행
 * jar({@code ./gradlew bootDevJar}: 프론트 빌드를 포함한다) ③ {@code --kasl.mode=migrate} ④ 앱 기동(개발 환경,
 * {@code http://localhost:<빈 포트>}) ⑤ 서버 명령 {@code issue-reset-link}로 첫 관리자의 설정 링크 발급(파일로만 넘긴다) ⑥
 * Playwright({@code frontend/playwright.real.config.ts}) ⑦ 로그 누출 검사(앱 기록에 E2E가 알린 값이나 개인정보·비밀 값의 모양이 나오면 실패,
 * {@link LogLeaks}) ⑧ 정리.
 *
 * <ul>
 * <li>인증을 우회하지 않는다. 첫 관리자는 설정 링크와 Playwright의 가상 인증기로 패스키를 등록해 로그인한다.
 * <li>메일은 밖으로 나가지 않는다. 앱이 SMTP로 보낸 것을 개발용 컨테이너의 mailpit이 받고 테스트가 {@code KASL_E2E_MAIL_URL}로 꺼낸다. IP별 횟수 제한은 끈다(모든 테스트가
 * 한 IP에서 로그인한다).
 * <li>이 명령이 만든 것만 지운다: 개발용 컨테이너 코드가 만든 {@code <코드>e2e-<작업 트리 id>-dev-*} 컨테이너와 볼륨, {@code build/e2e-real/}, 띄운 앱 프로세스.
 * <li>포트는 고정하지 않는다. 비어 있는 것(18600부터)을 골라 {@code build/e2e-real/stack.env}에 적는다.
 * <li>중단(Ctrl+C)되어도 내린다.
 * <li>브라우저는 이 PC에 받지 않는다. OS와 관계없이 Playwright 공식 컨테이너 이미지의 브라우저로 돈다({@link BrowserContainer}): Playwright 테스트 러너는 이
 * PC에서 돌고 브라우저의 localhost 연결을 이 PC로 넘겨 받는다(주소가 그대로 localhost라 패스키가 통한다). 이미지는 처음 돌 때 받는다(약 3GB). test e2e는 띄우기 전에 설치된
 * Playwright의 버전이 이미지와 같은지 본다.
 * </ul>
 *
 * <p>
 * 환경 변수: {@code KASL_E2E_SKIP_BUILD=1}이면 jar를 다시 만들지 않는다(이미 만든 것을 쓴다).
 */
public final class SiteE2eReal {

    static final String USAGE = E2eRealCommand.TEST_USAGE;

    /**
     * 개발용 실행 jar({@code ./gradlew bootDevJar})가 있는 폴더. 배포하는 실행 jar({@code backend/build/libs})에 개발 전용 의존성(모의 결제 등)을 더한
     * 것이라, 이미지를 만드는 명령이 잘못 사용하지 않게 폴더가 다르다.
     */
    public static final String DEV_LIBS = "backend/build/dev-libs";

    /** 작업 트리마다 하나인 잠금의 이름 앞부분(뒤는 작업 트리 id). */
    static final String LOCK_PREFIX = "test-e2e-";

    static final String BUSY = "이 작업 트리에서 다른 test e2e가 이미 실행 중입니다(다른 터미널). 그 실행이 끝난 뒤에 다시 실행하세요";
    static final String BOOTSTRAP_USERNAME = "e2e-owner";
    static final String ADMIN_PATH = "/e2e-admin";

    private static final int APP_PORT_BASE = 18600;
    private static final int HEALTH_TRIES = 120;
    private static final Duration STOP_GRACE = Duration.ofSeconds(30);
    private static final Pattern SITE_CODE = Pattern.compile("[a-z][a-z0-9]{1,15}");
    private static final Pattern ENV_LINE = Pattern.compile("^[A-Z0-9_]+=");

    private final Context context;
    private final Path root;
    private final String site;
    private final Path stateDir;
    private final Path stack;
    private final Path appLog;
    private final Path pidFile;
    /** 이 실행이 띄운 앱. 정리 목록에도 올라 있다. */
    private volatile @Nullable RunningProc app;
    private final Path linkFile;
    private final Path authDir;
    private final Path leakMarkers;
    private final PrintStream out;
    private final PrintStream err;

    SiteE2eReal(Context context, String site) {
        this.context = context;
        this.root = context.root();
        this.site = site;
        this.stateDir = root.resolve("build/e2e-real");
        this.stack = stateDir.resolve("stack.env");
        this.appLog = stateDir.resolve("app.log");
        this.pidFile = stateDir.resolve("app.pid");
        this.linkFile = stateDir.resolve("setup-link");
        this.authDir = stateDir.resolve("auth");
        this.leakMarkers = stateDir.resolve(LogLeaks.MARKERS_FILE);
        this.out = context.out();
        this.err = context.err();
    }

    /** 띄우기 전에 필요한 것(podman·node, 사이트 코드, 프론트 의존성, 브라우저 컨테이너)을 차례로 확인하고 돌린다. */
    static int main(Context context, List<String> args) throws InterruptedException {
        List<String> playwrightArgs = playwrightArgs(args);
        Tools.require("podman");
        Tools.require("node");
        String code = siteCode(context.root());
        SiteE2eReal e2e = new SiteE2eReal(context, e2eSite(code));
        // 프론트 의존성이 없으면 잠금 파일대로 먼저 설치한다(./kasl build와 같다)
        FrontendModules.ensureOrFail(context.root(), context.root()
                .resolve("frontend"), context.out());
        // 띄우기 전에 브라우저 컨테이너를 쓸 수 있는지 본다(Playwright 버전, 이미지)
        String problem = BrowserContainer.versionProblem(context.root()
                .resolve("frontend"), "frontend");
        if (problem != null) {
            throw DevToolException.fail(problem);
        }
        BrowserContainer.ensureImage(context);
        return e2e.runAll(playwrightArgs);
    }

    /** 사이트 코드({@code application.yaml}의 {@code kasl.site.code}, {@link SiteCode}). 없거나 모양이 틀리면 멈춘다. */
    static String siteCode(Path siteRoot) {
        String code = SiteCode.read(siteRoot);
        if (code == null || !SITE_CODE.matcher(code)
                .matches()) {
            throw DevToolException.fail(SiteCode.APPLICATION_YAML + "의 " + SiteCode.KEY + "를 읽을 수 없습니다");
        }
        return code;
    }

    /** 개발용 컨테이너는 평소 개발({@code start --no-app})과 겹치지 않는 이름으로 실행한다: 사이트 코드 앞 13자 + {@code e2e}. */
    static String e2eSite(String siteCode) {
        return siteCode.substring(0, Math.min(13, siteCode.length())) + "e2e";
    }

    /**
     * @param playwrightArgs
     *            {@link #playwrightArgs}가 만든 인자
     */
    int runAll(List<String> playwrightArgs) throws InterruptedException {
        // 같은 작업 트리에서 두 번 겹치면 앞 실행의 앱과 데이터를 지우게 되므로 늦게 시작한 쪽이 멈춘다(다른 작업 트리와는 이름이 달라 막지 않는다)
        if (!HostLocks.holdUntilExit(LOCK_PREFIX + WorkTreeId.of(root))) {
            throw DevToolException.fail(BUSY);
        }
        // 중단(Ctrl+C)되어도 앱과 컨테이너가 남지 않게 내린다
        Cleanups.Registration interrupted = context.cleanups()
                .register("E2E 정리", this::down);
        // 앞선 실행이 강제로 끝나 남긴 앱·컨테이너·데이터와 브라우저 컨테이너를 먼저 치운다(그 실행의 정리가 돌지 못했다)
        if (hasLeftovers()) {
            out.println("앞선 실행이 남긴 E2E 앱과 데이터를 삭제합니다.");
            down();
        }
        BrowserContainer.removeOrphans(context);
        int status = Exit.OK;
        boolean tested = false;
        try {
            up();
        } catch (DevToolException e) {
            status = report(e);
        }
        if (status == Exit.OK) {
            tested = true;
            try {
                status = playwright(playwrightArgs);
            } catch (DevToolException e) {
                status = report(e);
            }
        }
        if (status != Exit.OK && Files.isReadable(appLog)) {
            for (String line : errorLines(readChildLog(appLog), 5)) {
                err.println(line);
            }
        }
        interrupted.close();
        down();
        if (tested) {
            List<String> skipped = enginesNotRun(playwrightArgs);
            if (!skipped.isEmpty()) {
                out.println("실행하지 않은 브라우저 엔진: " + String.join(", ", skipped));
            }
        }
        return status;
    }

    private int report(DevToolException e) {
        String message = e.getMessage();
        if (message != null && !message.isBlank()) {
            err.println(message);
        }
        return e.exitCode();
    }

    /** 앱 기록에서 {@code ' ERROR '}가 든 줄을 앞에서 {@code limit}개. */
    static List<String> errorLines(List<String> lines, int limit) {
        return lines.stream()
                .filter(line -> line.contains(" ERROR "))
                .limit(limit)
                .toList();
    }

    void up() throws InterruptedException {
        createDirectories(stateDir);
        createDirectories(authDir);
        createDirectories(stateDir.resolve("uploads"));
        if (Os.isPosix()) {
            try {
                Files.setPosixFilePermissions(authDir, PosixFilePermissions.fromString("rwx------"));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        build();
        // 로그 누출 검사의 표시 값은 실행할 때마다 새로 쌓는다
        deleteQuietly(leakMarkers);
        out.println("개발용 컨테이너…");
        // 부트스트랩 SQL(역할과 스키마)은 빌드가 꺼내 둔 것을 쓴다
        Path bootstrapLog = stateDir.resolve("bootstrap.log");
        if (!gradle("extractBootstrapSql").stdout(Sink.file(bootstrapLog))
                .mergeStderr()
                .run()
                .ok()) {
            throw DevToolException.fail("부트스트랩 SQL을 추출하지 못했습니다: " + bootstrapLog);
        }
        Path servicesLog = stateDir.resolve("dev-services.log");
        if (!services(servicesLog, "up")) {
            throw DevToolException.fail("개발용 컨테이너 실패: " + servicesLog);
        }
        if (EnvFile.readIfExists(servicesState())
                .getOrDefault("SPRING_DATASOURCE_PASSWORD", "")
                .isEmpty()) {
            throw DevToolException.fail("DB 역할을 만들지 못했습니다");
        }

        out.println("스키마 변경(migrate)…");
        Path migrateLog = stateDir.resolve("migrate.log");
        if (!runJar(List.of("--kasl.mode=migrate")).stdout(Sink.file(migrateLog))
                .mergeStderr()
                .run()
                .ok()) {
            throw DevToolException.fail("migrate 실패: " + migrateLog);
        }

        int port = Ports.freeFrom(APP_PORT_BASE);
        // 주소는 localhost여야 한다: 개발 환경의 http 예외가 localhost뿐이고, 패스키의 origin도 이 주소다
        String baseUrl = "http://localhost:" + port;
        out.println("앱 기동: " + baseUrl);
        // 살아 있는데 자기 것임을 보이지 못한 앞 기록은 덮어쓰지 않는다(그 앱을 다시 찾을 길이 없어진다)
        Path jar = jarPath();
        if (OwnedProcess.lookup(pidFile, jar == null ? "" : jar.toString())
                .match() == OwnedProcess.Match.UNPROVEN) {
            throw DevToolException.fail(OwnedProcess.unprovenNotice(pidFile, OwnedProcess.recordedPid(pidFile)));
        }
        RunningProc app = runJar(appArgs(baseUrl, port))
                .stdout(Sink.file(appLog))
                .mergeStderr()
                .stopGrace(STOP_GRACE)
                .start();
        // 앱은 정리 목록에 남겨 둔다: 어디서 실패하든 이 명령이 끝날 때 핸들로 끈다. pid 파일은 다음 실행이 남은 것을 찾을 때 쓴다
        this.app = app;
        OwnedProcess.record(pidFile, app.handle());
        waitForHealth(port);

        EnvFile.writePrivate(stack, stackLines(baseUrl, stateDir, EnvFile.readIfExists(servicesState())
                .getOrDefault("KASL_DEV_MAIL_UI", "")));
        deleteJsonFiles(authDir);
        Path issueLog = stateDir.resolve("issue-reset-link.log");
        List<String> links = LinkIssue.run(
                runJar(List.of("--kasl.ops=issue-reset-link", "--kasl.site.base-url=" + baseUrl,
                        "--username=" + BOOTSTRAP_USERNAME, "--reason=E2E 첫 관리자 설정")),
                LinkIssue.setupLink(baseUrl), issueLog);
        if (links.isEmpty()) {
            throw DevToolException.fail("설정 링크를 발급하지 못했습니다: " + issueLog);
        }
        FileOps.writePrivate(linkFile, String.join("\n", links) + "\n");
        // 링크의 토큰은 표준 출력으로만 넘긴다: 앱 기록에 나오면 누출이다
        List<String> tokens = new ArrayList<>();
        for (String link : links) {
            String token = LogLeaks.fragment(link);
            if (token != null) {
                tokens.add(token);
            }
        }
        LogLeaks.register(leakMarkers, tokens);
        // 링크 자체는 찍지 않는다(비밀번호와 같다). 보는 명령만 알린다
        out.println(upNotice(baseUrl, Os.isWindows()));
        out.flush();
    }

    /** up이 끝날 때의 안내. 설정 링크의 위치는 사이트 루트 기준({@code ./kasl}을 실행하는 곳)이다. */
    String upNotice(String baseUrl, boolean windows) {
        GuideText guide = new GuideText().blank()
                .line("E2E용 사이트를 실행했습니다. 테스트가 끝나면 중지하고 삭제합니다.")
                .blank()
                .item("사이트", baseUrl + "/")
                .item("관리자 화면", baseUrl + ADMIN_PATH);
        SetupLinkNotice.addTo(guide, root.relativize(linkFile), windows);
        return guide.blank()
                .toString();
    }

    /**
     * 앱의 인자. 이 PC에는 media 도메인이 없으므로 {@code dev}·{@code start}처럼 media 주소를 비워 올린 파일을 사이트의 {@code /uploads/} 아래로 내준다.
     */
    static List<String> appArgs(String baseUrl, int port) {
        return List.of("--server.port=" + port, "--server.address=127.0.0.1", "--kasl.site.base-url=" + baseUrl,
                RunDevCommand.NO_MEDIA_DOMAIN, "--kasl.security.rate-limit.enabled=false");
    }

    /** Playwright가 읽는 {@code stack.env}의 줄. */
    static List<String> stackLines(String baseUrl, Path stateDir, String mailUrl) {
        return List.of("# ./kasl test e2e가 만든 파일. Playwright가 읽습니다.", "KASL_E2E_BASE_URL=" + baseUrl,
                "KASL_E2E_ADMIN_PATH=" + ADMIN_PATH, "KASL_E2E_ADMIN_USERNAME=" + BOOTSTRAP_USERNAME,
                "KASL_E2E_STATE_DIR=" + stateDir, "KASL_E2E_MAIL_URL=" + mailUrl);
    }

    /** Playwright 설정의 엔진(프로젝트 이름). */
    static final List<String> ENGINES = List.of("chromium", "firefox", "webkit");

    /** {@code --only-browser}가 없을 때 실행하는 엔진. */
    static final List<String> DEFAULT_ENGINES = List.of("chromium", "firefox");

    private static final String ONLY_BROWSER = "--only-browser";
    private static final String PROJECT = "--project";

    /**
     * 명령의 인자를 Playwright 인자로 옮긴다: 실행할 엔진의 {@code --project} 뒤에 나머지 인자를 붙인다.
     *
     * <p>
     * {@code --only-browser=<엔진>}이 없으면 {@link #DEFAULT_ENGINES}를 항상 앞에 둔다. {@code --project}가 하나도 없으면 Playwright가
     * WebKit을 포함한 모든 프로젝트를 실행하기 때문이고, 그래서 {@code -- --project=webkit}은 기본 엔진에 WebKit을 추가하는 뜻이다. 그 뜻을 바꾸지 않으려고 엔진 하나만
     * 실행하는 옵션을 따로 둔다.
     *
     * @throws DevToolException
     *             모르는 엔진이거나 {@code --only-browser}와 {@code --project}를 함께 주었을 때(사용법 오류)
     */
    static List<String> playwrightArgs(List<String> args) {
        int separator = args.indexOf("--");
        List<String> own = separator < 0 ? args : args.subList(0, separator);
        List<String> rest = new ArrayList<>(separator < 0 ? List.of() : args.subList(separator + 1, args.size()));
        String only = null;
        List<String> before = new ArrayList<>();
        for (String arg : own) {
            if (arg.equals(ONLY_BROWSER) || arg.startsWith(ONLY_BROWSER + "=")) {
                String engine = arg.substring(Math.min(arg.length(), ONLY_BROWSER.length() + 1));
                if (only != null || !ENGINES.contains(engine)) {
                    throw DevToolException.usage(ONLY_BROWSER + "=에는 " + String.join(", ", ENGINES)
                            + " 가운데 하나를 지정하세요");
                }
                only = engine;
            } else {
                before.add(arg);
            }
        }
        rest.addAll(0, before);
        if (only != null && rest.stream()
                .anyMatch(arg -> arg.equals(PROJECT) || arg.startsWith(PROJECT + "="))) {
            throw DevToolException.usage(ONLY_BROWSER + "와 " + PROJECT + "는 함께 지정할 수 없습니다");
        }
        List<String> result = new ArrayList<>();
        for (String engine : only == null ? DEFAULT_ENGINES : List.of(only)) {
            result.add(PROJECT + "=" + engine);
        }
        result.addAll(rest);
        return result;
    }

    /** {@link #playwrightArgs}가 만든 인자로 실행하지 않는 엔진. 확인하지 않은 엔진을 통과한 것으로 여기지 않게 끝에 표시한다. */
    static List<String> enginesNotRun(List<String> playwrightArgs) {
        List<String> skipped = new ArrayList<>(ENGINES);
        for (int i = 0; i < playwrightArgs.size(); i++) {
            String arg = playwrightArgs.get(i);
            if (arg.startsWith(PROJECT + "=")) {
                skipped.remove(arg.substring(PROJECT.length() + 1));
            } else if (arg.equals(PROJECT)) {
                // --project 뒤에는 이름을 여럿 둘 수 있다
                for (int j = i + 1; j < playwrightArgs.size() && ENGINES.contains(playwrightArgs.get(j)); j++) {
                    skipped.remove(playwrightArgs.get(j));
                }
            }
        }
        return skipped;
    }

    int playwright(List<String> args) {
        if (!Files.isReadable(stack) || !appRunning()) {
            throw DevToolException.fail("E2E용 앱이 실행 중이 아닙니다(앱 기록: " + appLog + ")");
        }
        List<String> command = new ArrayList<>(List.of("node", "node_modules/@playwright/test/cli.js", "test",
                "--config", "playwright.real.config.ts"));
        command.addAll(args);
        BrowserContainer browsers = BrowserContainer.start(context, root.resolve("frontend"), "frontend");
        int status = Proc.of(command)
                .dir(root.resolve("frontend"))
                .env("KASL_E2E_STACK", stack.toString())
                .env(browsers.env())
                .stdinInherit()
                .run()
                .exitCode();
        int leaks = checkLogs();
        return status != Exit.OK ? status : leaks;
    }

    /**
     * 로그 누출 검사: 앱·스키마 변경·서버 명령의 기록에서 E2E가 알린 값({@link LogLeaks#MARKERS_FILE})과 개인정보·비밀 값의 모양을 찾는다. 나오면 실패(1)이고 값 전체는 찍지
     * 않는다.
     */
    int checkLogs() {
        LogLeaks.Markers markers = LogLeaks.readMarkers(leakMarkers);
        List<LogLeaks.Finding> found = LogLeaks.scan(List.of(appLog, stateDir.resolve("migrate.log"),
                stateDir.resolve("issue-reset-link.log")), markers);
        if (!found.isEmpty()) {
            err.println(LogLeaks.report("실제 서버 E2E", found));
            err.flush();
            return Exit.FAIL;
        }
        out.printf("로그 누출 검사(실제 서버 E2E): 표시 값 %d개와 개인정보·비밀 값의 모양을 앱 기록에서 찾았습니다: 없음%n",
                markers.find()
                        .size());
        out.flush();
        return Exit.OK;
    }

    /** 앞선 실행이 남긴 것(앱, 상태 파일, 개발용 컨테이너의 상태 파일·컨테이너·볼륨)이 있는가. */
    boolean hasLeftovers() {
        if (appRunning() || Files.exists(stack) || Files.exists(servicesState())) {
            return true;
        }
        ServicesSettings services = ServicesSettings
                .forSite(servicesContext(new PrintStream(OutputStream.nullOutputStream(),
                        true, StandardCharsets.UTF_8)));
        Podman podman = Podman.require();
        return podman.exists(services.dbContainer()) || podman.exists(services.imagingContainer())
                || podman.volumeExists(services.dbVolume());
    }

    void down() {
        stopApp();
        deleteQuietly(stack);
        deleteQuietly(linkFile);
        deleteQuietly(leakMarkers);
        FileOps.deleteRecursively(authDir);
        FileOps.deleteRecursively(stateDir.resolve("uploads"));
        services(null, "down", "--purge");
        out.println("사이트를 중지하고 E2E 데이터를 삭제했습니다: " + site);
    }

    private void build() {
        if (context.flag("KASL_E2E_SKIP_BUILD")) {
            if (jarPath() == null) {
                throw DevToolException.fail("실행 jar가 없습니다(./gradlew bootDevJar)");
            }
            return;
        }
        out.println("실행 jar 만들기(프론트 빌드 포함)…");
        Path log = stateDir.resolve("bootjar.log");
        if (!gradle("bootDevJar").stdout(Sink.file(log))
                .mergeStderr()
                .run()
                .ok()) {
            throw DevToolException.fail("bootDevJar 실패: " + log);
        }
    }

    private Proc gradle(String task) {
        return Proc.of(Tools.gradlew(root)
                .toString(), "--no-daemon", "--quiet", task)
                .dir(root);
    }

    /**
     * 개발용 컨테이너를 다룬다. {@link ServicesCommand}를 같은 프로세스에서 사이트 코드({@code KASL_DEV_SITE})와 상태
     * 폴더({@code KASL_DEV_STATE_DIR})만 바꿔 부른다. 출력은 {@code log}에 쓰고, 없으면 버린다.
     *
     * @return 성공했는가
     */
    private boolean services(@Nullable Path log, String... args) {
        try (PrintStream stream = log == null
                ? new PrintStream(OutputStream.nullOutputStream(), true, StandardCharsets.UTF_8)
                : new PrintStream(Files.newOutputStream(log), true, StandardCharsets.UTF_8)) {
            Context own = servicesContext(stream);
            try {
                return ServicesCommand.run(own, List.of(args), ServicesSettings::forSite) == Exit.OK;
            } catch (DevToolException e) {
                String message = e.getMessage();
                if (message != null) {
                    stream.println(message);
                }
                return false;
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 개발용 컨테이너를 이 E2E의 사이트 코드와 상태 폴더로 부르는 문맥. */
    private Context servicesContext(PrintStream stream) {
        Map<String, String> env = new LinkedHashMap<>(context.env());
        env.put("KASL_DEV_ROOT", root.toString());
        env.put("KASL_DEV_SITE", site);
        env.put("KASL_DEV_STATE_DIR", stateDir.toString());
        return new Context(context.workspace(), context.cwd(), env, stream, stream, context.cleanups());
    }

    private Path servicesState() {
        return stateDir.resolve(site + ".env");
    }

    /** 개발용 컨테이너의 상태 파일(DB 접속 정보, imaging 주소)을 환경 변수로 싣고 jar를 실행한다. */
    private Proc runJar(List<String> args) {
        Path jar = jarPath();
        if (jar == null) {
            throw DevToolException.fail("실행 jar가 없습니다(./gradlew bootDevJar)");
        }
        return Proc.javaJar(jar, args)
                .env(appEnv(readLines(servicesState()), site, stateDir));
    }

    /** 앱에 줄 환경 변수: 상태 파일의 {@code ^[A-Z0-9_]+=} 줄과 E2E용 값 넷. */
    static Map<String, String> appEnv(List<String> stateLines, String site, Path stateDir) {
        Map<String, String> env = new LinkedHashMap<>();
        for (String raw : stateLines) {
            String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
            if (ENV_LINE.matcher(line)
                    .find()) {
                int equals = line.indexOf('=');
                env.put(line.substring(0, equals), line.substring(equals + 1));
            }
        }
        env.put("KASL_SITE_CODE", site);
        env.put("KASL_FILES_DIR", stateDir.resolve("uploads")
                .toString());
        env.put("KASL_ADMIN_BOOTSTRAPUSERNAME", BOOTSTRAP_USERNAME);
        env.put("KASL_ADMIN_PATH", ADMIN_PATH);
        return env;
    }

    /** {@link #DEV_LIBS}의 실행 jar({@code -plain.jar}가 아닌 것). 여럿이면 이름 순으로 첫째. */
    @Nullable
    Path jarPath() {
        return jarIn(root.resolve(DEV_LIBS));
    }

    public static @Nullable Path jarIn(Path libs) {
        if (!Files.isDirectory(libs)) {
            return null;
        }
        try (Stream<Path> files = Files.list(libs)) {
            return files.filter(path -> {
                String name = path.getFileName()
                        .toString();
                return name.endsWith(".jar") && !name.endsWith("-plain.jar") && Files.isRegularFile(path);
            })
                    .sorted()
                    .findFirst()
                    .orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * pid 파일의 프로세스가 살아 있고 up이 띄운 이 사이트의 앱이면 그것. 시작 시각으로 확인하고, 명령줄을 아는 OS에서는 jar 경로도 본다({@link OwnedProcess}).
     */
    Optional<ProcessHandle> appProcess() {
        Path jar = jarPath();
        return OwnedProcess.find(pidFile, jar == null ? "" : jar.toString());
    }

    /** 앱이 실행 중인가: 이 실행이 띄운 핸들을 먼저 보고, 없으면 pid 파일로 찾는다. */
    boolean appRunning() {
        RunningProc started = app;
        return (started != null && started.isAlive()) || appProcess().isPresent();
    }

    /**
     * 이 실행이 띄운 앱은 핸들로 끄고 pid 파일만 지운다. 아니면 앞선 실행이 남긴 앱을 pid 파일로 찾아 끈다({@link OwnedProcess}). 살아 있는데 자기 것임을 보이지 못한 번호는 끄지
     * 않고 기록도 남긴 채 알린다.
     */
    private void stopApp() {
        RunningProc started = app;
        if (started != null) {
            started.stop(STOP_GRACE);
            app = null;
            OwnedProcess.delete(pidFile);
            return;
        }
        Path jar = jarPath();
        OwnedProcess.Lookup found = OwnedProcess.stop(pidFile, jar == null ? "" : jar.toString(), STOP_GRACE);
        if (found.match() == OwnedProcess.Match.UNPROVEN) {
            out.println(OwnedProcess.unprovenNotice(pidFile, found.pid()));
            out.flush();
        }
    }

    private void waitForHealth(int port) throws InterruptedException {
        HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/health"))
                .timeout(Duration.ofSeconds(10))
                .build();
        int tries = 0;
        while (!healthy(client, request)) {
            tries++;
            if (tries >= 3 && !appRunning()) {
                throw DevToolException.fail("앱이 시작되지 못했습니다: " + appLog);
            }
            if (tries >= HEALTH_TRIES) {
                throw DevToolException.fail("앱이 시작되지 않았습니다: " + appLog);
            }
            Thread.sleep(Duration.ofSeconds(1));
        }
    }

    /** 응답 코드가 400 미만이면 된다(리다이렉트는 따라가지 않는다). */
    private static boolean healthy(HttpClient client, HttpRequest request) throws InterruptedException {
        try {
            return client.send(request, HttpResponse.BodyHandlers.discarding())
                    .statusCode() < 400;
        } catch (IOException e) {
            return false;
        }
    }

    /** 앱의 기록. Windows에서 앱(Java)의 System.out 줄은 MS949다({@link ChildOutput}). */
    private static List<String> readChildLog(Path file) {
        if (!Files.isReadable(file)) {
            return List.of();
        }
        try {
            return ChildOutput.readLines(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<String> readLines(Path file) {
        if (!Files.isReadable(file)) {
            return List.of();
        }
        try {
            return Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void deleteJsonFiles(Path dir) {
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "*.json")) {
            for (Path file : files) {
                Files.deleteIfExists(file);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void createDirectories(Path dir) {
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            // 지우지 못해도 넘어간다
        }
    }
}
