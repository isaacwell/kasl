package dev.isaacwell.kasl.devtools.site.rundev;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.ChildOutput;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.FrontendModules;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.OwnedProcess;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.SetupLinkNotice;
import dev.isaacwell.kasl.devtools.site.services.ServicesSettings;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * {@code ./kasl dev}: 고치면서 보는 개발 서버. 사이트 저장소와 KASL 저장소(데모 사이트)가 함께 쓴다. 다른 곳은 {@link RunDevSettings}다.
 *
 * <p>
 * 차례: ① 잠금(작업 트리마다 하나. 다른 작업 트리와는 겹치지 않는다) ② 앞선 실행이 남긴 백엔드·Vite 끄기 ③ 포트(백엔드 8080~, 화면은 Vite 기본값부터 빈 포트를 PC 전체에 예약. 사용자가
 * 정한 포트가 쓰이고 있으면 바꾸지 않고 실패) ④ 준비(jar, 프론트. {@code --skip-build}면 건너뜀) ⑤ 개발용 컨테이너({@code start --no-app}) ⑥ 스키마
 * 변경({@code --kasl.mode=migrate}) ⑦ 백엔드(앱) 기동과 {@code /health} 기다리기 ⑧ 첫 관리자 설정 링크(파일이 없거나, DB를 새로 만들었거나,
 * {@code --setup-link}) ⑨ Vite 개발 서버({@code --strictPort}) ⑩ 알림 ⑪ 둘 중 하나가 끝나거나 Ctrl+C를 받을 때까지 기다린다.
 *
 * <ul>
 * <li>백엔드의 사이트 주소({@code kasl.site.base-url})는 Vite 주소({@code http://localhost:<화면 포트>})다: 설정 링크와 패스키가 Vite 화면에서 통한다.
 * 백엔드 주소는 {@code kasl.auth.additional-origin}으로 함께 허용한다. 둘 다 호스트가 {@code localhost}라 RP ID가 같다.
 * <li>관리자 주소는 {@value #ADMIN_PATH}다(Vite 개발 서버의 관리자 주소 기본값. 사이트의 {@code kasl.admin.path}보다 앞선다).
 * <li>Ctrl+C·TERM·HUP: 정리 목록이 백엔드와 Vite를 하위 프로세스까지 끄고 pid 파일을 지운다. 컨테이너와 데이터는 남긴다.
 * <li>설정 링크는 화면에 찍지 않고 파일(권한 600)로만 둔다.
 * <li>{@code --no-app}: ⑦을 하지 않는다. 백엔드는 IDE가 실행한다(디버거, 핫스왑). 백엔드 포트({@code --app-port}, 기본 {@value #APP_PORT_BASE})는
 * IDE가 열므로 빈 포트를 고르지 않고, 이미 열려 있으면 알리기만 한다(비어 있으면 개발용 컨테이너가 고르지 않게 예약만 해 둔다). ⑥ 뒤에 IDE에 줄 환경 변수를 {@value #IDE_ENV}(권한
 * 600)에 쓴다: 백엔드에 주는 환경 변수({@link #appEnv})에서 개발용 컨테이너의 관리 값({@code KASL_DEV_*})을 빼고, 백엔드 인자({@link #appArgs})를
 * {@code SPRING_APPLICATION_JSON} 한 줄로 더한다(빈 값도 OS와 관계없이 넘어간다). 값은 화면과 기록에 찍지 않고 경로만 알린다. Vite를 띄운 뒤에는 IDE 앱의
 * {@code /health}를 보다가 처음 답하면 한 번 알린다(답하지 않아도 실패가 아니다).
 * </ul>
 */
public final class RunDev {

    /** 개발 서버의 관리자 주소(Vite 플러그인 {@code kasl()}의 {@code adminBase} 기본값과 같다). */
    static final String ADMIN_PATH = "/admin";

    static final int APP_PORT_BASE = 8080;

    static final int HEALTH_TRIES = 120;

    static final int VITE_TRIES = 60;

    static final int LOG_TAIL = 40;

    static final Duration POLL = Duration.ofMillis(500);

    /** {@code --no-app}이 IDE 앱의 {@code /health}를 묻는 간격(기다림 {@link #POLL}의 횟수). */
    static final int HEALTH_POLL_EVERY = 4;

    /** {@code --no-app}이 쓰는 IDE용 환경 변수 파일(상태 폴더 안. {@code reset}이 상태 폴더와 함께 지운다). */
    static final String IDE_ENV = "ide.env";

    /** IDE용 파일에서 뺄 키의 앞부분: 개발용 컨테이너의 관리 값(DB 슈퍼유저 비밀번호 등). 앱이 읽지 않는다. */
    static final String DEV_ONLY_PREFIX = "KASL_DEV_";

    private static final Pattern BASE_URL_JSON = Pattern.compile("\"kasl\\.site\\.base-url\":\"([^\"]*)\"");

    private final Context context;
    private final RunDevSettings settings;
    private final RunDevHost host;
    private final PrintStream out;
    private final PrintStream err;
    private final boolean windows;

    private final Path runPid;
    private final Path appPid;
    private final Path vitePid;
    private final Path appLog;
    private final Path migrateLog;
    private final Path linkFile;
    private final Path ideEnv;

    /** 준비가 끝난 뒤 정한 실행 jar. */
    private @Nullable Path jar;

    RunDev(Context context, RunDevSettings settings, RunDevHost host, boolean windows) {
        this.context = context;
        this.settings = settings;
        this.host = host;
        this.out = context.out();
        this.err = context.err();
        this.windows = windows;
        Path state = settings.stateDir();
        this.runPid = state.resolve("run-dev.pid");
        this.appPid = state.resolve("app.pid");
        this.vitePid = state.resolve("vite.pid");
        this.appLog = state.resolve("app.log");
        this.migrateLog = state.resolve("migrate.log");
        this.linkFile = state.resolve("setup-link");
        this.ideEnv = state.resolve(IDE_ENV);
    }

    /** 실제 PC에서 돌린다. */
    public static int main(Context context, List<String> args, RunDevSettings settings) {
        RunDevOptions options = RunDevOptions.parse(args, RunDevOptions.usage(settings.commands() + " dev"));
        return new RunDev(context, settings, new SystemRunDevHost(context, settings.services()), Os.isWindows())
                .run(options);
    }

    /** 작업 트리 루트의 이름 조각: 절대 경로(심볼릭 링크를 푼 것)의 SHA-256 앞 8글자. KASL 저장소의 {@code CheckoutId}와 같은 값이다. */
    public static String checkoutHash(Path root) {
        Path absolute = root.toAbsolutePath()
                .normalize();
        try {
            absolute = absolute.toRealPath();
        } catch (IOException e) {
            // 아직 없는 경로: 정규화한 절대 경로를 쓴다
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(absolute.toString()
                            .getBytes(StandardCharsets.UTF_8));
            return HexFormat.of()
                    .formatHex(digest)
                    .substring(0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    int run(RunDevOptions options) {
        createDirectories(settings.stateDir());
        if (!host.lock(settings.lockName())) {
            throw DevToolException.fail(DevApp.busyMessage(parsePid(readTrimmed(runPid))));
        }
        long started = DevApp.startedAppPid(settings.stateDir());
        if (started > 0) {
            throw DevToolException.fail(new GuideText().line("앱(백엔드)이 start로 실행 중입니다 (pid " + started + ")")
                    .blank()
                    .text("아래 명령으로 앱을 멈춘 뒤 다시 실행하세요.")
                    .command(settings.commands() + " stop")
                    .toString());
        }
        // 같은 번호를 물려받은 다른 프로그램을 끄지 않게 시작 시각이 같은 것만 끈다(명령줄을 아는 OS에서는 이 작업 트리의 경로도 본다).
        // 상태 파일을 지우는 정리를 올리기 전에 한다: 자기 것임을 보이지 못해 멈출 때 그 기록이 남아야 한다
        String marker = settings.root()
                .toString();
        stopLeftover(appPid, marker);
        stopLeftover(vitePid, marker);
        writeString(runPid, host.pid() + "\n");
        context.cleanups()
                .register("dev 상태 파일 지우기", this::deletePidFiles);
        // 정상 종료, 실패, Ctrl+C 모두 끝 안내를 찍는다(정리 목록이 끝날 때 돈다)
        context.cleanups()
                .register("dev 끝 안내", () -> {
                    out.println(endNotice(options.noApp()));
                    out.flush();
                });
        out.println(startNotice(options.noApp()));
        out.flush();

        int appPort = options.noApp()
                ? ideAppPort(options.appPort())
                : port(options.appPort(), APP_PORT_BASE, "--app-port");
        int webPort = port(options.webPort(), settings.webPortBase(), "--web-port");
        String web = "http://localhost:" + webPort;
        String app = "http://localhost:" + appPort;

        if (!options.skipBuild()) {
            for (RunDevSettings.Step step : settings.prepare()) {
                if (step.notice() != null) {
                    out.println(step.notice());
                }
                out.println("== " + String.join(" ", step.command()));
                out.flush();
                int code = host.run(step.command(), step.dir(), Map.of(), null);
                if (code != Exit.OK) {
                    throw new DevToolException(code, "준비가 실패했습니다: " + String.join(" ", step.command()));
                }
            }
        }
        Path built = settings.jar()
                .get();
        if (built == null || !Files.isRegularFile(built)) {
            throw DevToolException.fail(DevApp.missingJar(built, options.skipBuild()));
        }
        this.jar = built;
        if (!Files.isRegularFile(settings.viteScript())) {
            String frontendLabel = settings.root()
                    .relativize(settings.frontendDir())
                    .toString()
                    .replace('\\', '/');
            throw DevToolException.fail(new GuideText().line("Vite가 없습니다.")
                    .blank()
                    .item("찾은 자리", settings.viteScript()
                            .toString())
                    .blank()
                    .text(options.skipBuild()
                            ? "--skip-build를 빼고 다시 실행하세요(프론트 의존성을 설치합니다)."
                            : FrontendModules.reinstallAdvice(frontendLabel))
                    .toString());
        }

        out.println("개발용 컨테이너를 실행합니다…");
        out.flush();
        ServicesSettings services = settings.services()
                .apply(context);
        String dbBefore = EnvFile.readIfExists(services.stateFile())
                .getOrDefault("KASL_DEV_DB_SUPERUSER_PASSWORD", "");
        host.services(List.of("up"));
        EnvFile state = EnvFile.readIfExists(services.stateFile());
        if (state.getOrDefault("SPRING_DATASOURCE_PASSWORD", "")
                .isEmpty()) {
            throw DevToolException.fail(new GuideText().line("DB 역할을 만들지 못했습니다.")
                    .blank()
                    .item("부트스트랩 SQL", services.bootstrapSql()
                            .toString())
                    .blank()
                    .text("--skip-build를 빼고 다시 실행하세요.")
                    .toString());
        }
        boolean newDb = dbBefore.isEmpty()
                || !dbBefore.equals(state.getOrDefault("KASL_DEV_DB_SUPERUSER_PASSWORD", ""));
        Map<String, String> env = appEnv(state.asMap(), services.site());

        out.println("스키마를 변경합니다…");
        out.flush();
        if (host.run(jarCommand(List.of("--kasl.mode=migrate")), settings.root(), env, migrateLog) != Exit.OK) {
            printTail(migrateLog);
            throw DevToolException
                    .fail(migrateFailure(migrateLog, relative(migrateLog).toString(), settings.commands()));
        }
        if (options.noApp()) {
            return runWithoutApp(options, env, appPort, webPort, web, newDb, mailUrl(state));
        }

        out.println("백엔드를 실행합니다…");
        out.flush();
        RunDevHost.Child backend = host.start(jarCommand(appArgs(appPort, webPort)), settings.root(), env, appLog);
        backend.recordPid(appPid);
        waitFor(backend, URI.create("http://127.0.0.1:" + appPort + "/health"), HEALTH_TRIES, true);

        // 설정 링크는 데이터마다 하나다: 파일이 없거나, DB를 새로 만들었거나, --setup-link일 때만 발급한다. 주소가 다르면 알림이 알린다
        if (options.setupLink() || newDb || !Files.isRegularFile(linkFile)) {
            issueSetupLink(env, web);
        }

        Map<String, String> viteEnv = new LinkedHashMap<>();
        viteEnv.put(settings.portEnv(), Integer.toString(webPort));
        viteEnv.put(settings.backendEnv(), "http://127.0.0.1:" + appPort);
        RunDevHost.Child vite = host.start(List.of("node", settings.viteScript()
                .toString(), "--strictPort"), settings.frontendDir(), viteEnv, null);
        vite.recordPid(vitePid);
        waitFor(vite, URI.create("http://127.0.0.1:" + webPort + "/"), VITE_TRIES, false);

        out.println(notice(web, app, mailUrl(state)));
        out.flush();

        while (true) {
            if (host.interrupted()) {
                awaitExit();
            }
            if (!backend.alive()) {
                vite.stop();
                err.println(new GuideText().blank()
                        .line("백엔드가 끝났습니다. 기록의 마지막 " + LOG_TAIL + "줄은 다음과 같습니다.")
                        .item("기록", relative(appLog).toString())
                        .blank());
                printTail(appLog);
                return Exit.FAIL;
            }
            if (!vite.alive()) {
                backend.stop();
                err.println("Vite 개발 서버가 끝났습니다(위의 출력을 보세요). 백엔드도 중지했습니다.");
                return Exit.FAIL;
            }
            host.sleep(POLL);
        }
    }

    /**
     * {@code --no-app}의 나머지: IDE용 환경 변수 파일, 설정 링크, Vite, 알림. Vite가 끝나거나 Ctrl+C를 받을 때까지 기다리며 IDE 앱이 처음 답하면 알린다.
     */
    private int runWithoutApp(RunDevOptions options, Map<String, String> env, int appPort, int webPort, String web,
            boolean newDb, @Nullable String mailUrl) {
        String previousBase = previousBaseUrl(ideEnv);
        EnvFile.writePrivate(ideEnv, ideEnvLines(env, appPort, webPort));
        if (previousBase != null && !previousBase.equals(web)) {
            out.println(new GuideText().line("화면 주소가 바뀌었습니다. IDE의 앱을 다시 시작하세요.")
                    .item("새 주소", web));
        }
        if (options.setupLink() || newDb || !Files.isRegularFile(linkFile)) {
            issueSetupLink(env, web);
        }
        Map<String, String> viteEnv = new LinkedHashMap<>();
        viteEnv.put(settings.portEnv(), Integer.toString(webPort));
        viteEnv.put(settings.backendEnv(), "http://127.0.0.1:" + appPort);
        RunDevHost.Child vite = host.start(List.of("node", settings.viteScript()
                .toString(), "--strictPort"), settings.frontendDir(), viteEnv, null);
        vite.recordPid(vitePid);
        waitFor(vite, URI.create("http://127.0.0.1:" + webPort + "/"), VITE_TRIES, false);

        out.println(noAppNotice(web, appPort, mailUrl));
        out.flush();

        URI health = URI.create("http://127.0.0.1:" + appPort + "/health");
        boolean answered = false;
        int polls = 0;
        while (true) {
            if (host.interrupted()) {
                awaitExit();
            }
            if (!vite.alive()) {
                err.println("Vite 개발 서버가 끝났습니다(위의 출력을 보세요).");
                return Exit.FAIL;
            }
            if (!answered && polls++ % HEALTH_POLL_EVERY == 0 && host.responds(health)) {
                answered = true;
                out.println(new GuideText().line("백엔드가 응답합니다.")
                        .item("백엔드", "http://localhost:" + appPort));
                out.flush();
            }
            host.sleep(POLL);
        }
    }

    /**
     * {@code --no-app}의 백엔드 포트: 빈 포트를 고르지 않는다(IDE가 연다). 이미 열려 있으면 실패하지 않고 알리기만 한다. 비어 있으면 이 실행 동안 PC 전체에 예약만 해 둔다(소켓을
     * 열지 않으므로 IDE는 그대로 연다): 개발용 컨테이너가 같은 포트를 고르지 않게 한다.
     */
    private int ideAppPort(@Nullable Integer fixed) {
        int port = fixed == null ? APP_PORT_BASE : fixed;
        if (host.listening(port) || !host.claimPort(port)) {
            out.println(new GuideText().line("포트 " + port + "이(가) 이미 열려 있습니다.")
                    .text("IDE에서 실행한 앱이면 그대로 사용하세요.")
                    .text("다른 프로그램이면 --app-port로 다른 포트를 정하세요."));
        }
        return port;
    }

    /**
     * IDE용 환경 변수 파일의 줄: 백엔드에 주는 환경 변수({@link #appEnv}. {@value #DEV_ONLY_PREFIX}로 시작하는 키는 뺀다)와, 백엔드
     * 인자({@link #appArgs})를 옮긴 {@code SPRING_APPLICATION_JSON}.
     */
    List<String> ideEnvLines(Map<String, String> env, int appPort, int webPort) {
        List<String> lines = new ArrayList<>();
        lines.add("# " + settings.commands()
                + " dev --no-app이 쓴 파일입니다. IDE의 실행 설정이 읽습니다(VS Code: launch.json의 envFile).");
        lines.add("# 비밀번호가 들어 있습니다. 다른 곳에 옮기지 마세요. 실행할 때마다 다시 씁니다.");
        for (Map.Entry<String, String> entry : env.entrySet()) {
            if (!entry.getKey()
                    .startsWith(DEV_ONLY_PREFIX)) {
                lines.add(entry.getKey() + "=" + entry.getValue());
            }
        }
        lines.add("SPRING_APPLICATION_JSON=" + springJson(appArgs(appPort, webPort)));
        return lines;
    }

    /** {@code --키=값} 인자들을 Spring이 읽는 JSON 한 줄로 옮긴다({@code --키}만 있으면 빈 값). */
    static String springJson(List<String> args) {
        StringBuilder json = new StringBuilder("{");
        for (String arg : args) {
            if (!arg.startsWith("--") || arg.length() < 3) {
                throw new IllegalArgumentException("--키=값 모양이 아닌 인자입니다: " + arg);
            }
            // 값 없는 --키는 Spring의 명령줄 인자처럼 빈 값이다
            int eq = arg.indexOf('=');
            String key = eq < 0 ? arg.substring(2) : arg.substring(2, eq);
            String value = eq < 0 ? "" : arg.substring(eq + 1);
            if (json.length() > 1) {
                json.append(',');
            }
            json.append(jsonString(key))
                    .append(':')
                    .append(jsonString(value));
        }
        return json.append('}')
                .toString();
    }

    private static String jsonString(String value) {
        StringBuilder text = new StringBuilder("\"");
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> text.append("\\\"");
                case '\\' -> text.append("\\\\");
                default -> {
                    if (c < 0x20) {
                        text.append(String.format("\\u%04x", (int) c));
                    } else {
                        text.append(c);
                    }
                }
            }
        }
        return text.append('"')
                .toString();
    }

    /** 지난번 IDE용 파일의 사이트 주소. 파일이 없거나 값이 없으면 null. */
    static @Nullable String previousBaseUrl(Path file) {
        String json = EnvFile.readIfExists(file)
                .get("SPRING_APPLICATION_JSON");
        if (json == null) {
            return null;
        }
        Matcher matcher = BASE_URL_JSON.matcher(json);
        return matcher.find() ? matcher.group(1) : null;
    }

    /** {@code --no-app}이 Vite까지 띄운 뒤의 알림. */
    String noAppNotice(String web, int appPort, @Nullable String mailUrl) {
        GuideText guide = new GuideText().blank()
                .line("개발용 컨테이너와 Vite 개발 서버를 실행했습니다. 백엔드는 IDE에서 실행하세요.")
                .blank();
        addresses(guide, web, mailUrl);
        guide.blank()
                .line("IDE에서 백엔드를 실행할 때")
                .item("포트", Integer.toString(appPort))
                .item("환경 변수 파일", relative(ideEnv).toString());
        addLink(guide, web);
        addPasskeyTip(guide);
        return guide.blank()
                .line("알아 둘 것")
                .text("화면은 고치면 바로 반영됩니다.")
                .text("스키마 변경 파일을 고쳤으면 Ctrl+C로 끝낸 뒤 다시 실행하세요.")
                .text("Ctrl+C로 끝내도 IDE의 앱은 멈추지 않습니다.")
                .item("컨테이너 상태", settings.commands() + " status")
                .toString();
    }

    private static void addresses(GuideText guide, String web, @Nullable String mailUrl) {
        guide.item("화면", web + "/")
                .item("관리자 화면", web + ADMIN_PATH);
        if (mailUrl != null) {
            guide.item("이메일 보기", mailUrl);
        }
    }

    /** 첫 관리자 설정 링크를 보는 명령. 링크가 없거나 주소가 지금 화면과 다르면 다시 받는 법을 함께 알린다. */
    private void addLink(GuideText guide, String web) {
        if (!Files.isRegularFile(linkFile)) {
            guide.blank()
                    .line("처음 로그인할 때")
                    .text("첫 관리자 설정 링크가 없습니다. 새로 받으려면 --setup-link를 붙여 다시 실행하세요.");
            return;
        }
        SetupLinkNotice.addTo(guide, relative(linkFile), windows);
        String base = DevApp.linkBase(readTrimmed(linkFile));
        if (!base.isEmpty() && !base.equals(web)) {
            guide.text("이 링크의 주소는 지금 화면의 주소와 다릅니다.")
                    .command(base)
                    .text("지금 주소의 링크가 필요하면 --setup-link를 붙여 다시 실행하세요.");
        }
    }

    private static void addPasskeyTip(GuideText guide) {
        guide.blank()
                .line("패스키를 등록할 때")
                .text("패스키는 localhost에 등록됩니다. 실제 기기에 쌓이지 않게 브라우저 개발자 도구의 가상 인증기(Chrome: WebAuthn 탭)를 권합니다.");
    }

    /** Vite까지 띄운 뒤의 알림. */
    String notice(String web, String app, @Nullable String mailUrl) {
        GuideText guide = new GuideText().blank()
                .line("개발 서버를 실행했습니다.")
                .blank();
        addresses(guide, web, mailUrl);
        guide.item("백엔드", app)
                .item("백엔드 기록", relative(appLog).toString());
        addLink(guide, web);
        addPasskeyTip(guide);
        return guide.blank()
                .line("알아 둘 것")
                .text("화면은 고치면 바로 반영됩니다.")
                .text("백엔드 코드를 고쳤으면 Ctrl+C로 끝낸 뒤 다시 실행하세요.")
                .item("컨테이너 상태", settings.commands() + " status")
                .toString();
    }

    /** 시작할 때의 안내: 이 PC의 개발용 실행이고, 끝내는 법. */
    String startNotice(boolean noApp) {
        GuideText guide = new GuideText().line("이 PC의 개발용 실행")
                .blank()
                .item("작업 트리", settings.root()
                        .toString())
                .blank();
        if (noApp) {
            guide.text("이 터미널에서 실행합니다. Ctrl+C로 끝냅니다.")
                    .text("끝내면 Vite가 멈추고 개발용 컨테이너는 남습니다. IDE의 앱은 멈추지 않습니다.");
        } else {
            guide.text("이 터미널에서 실행합니다. Ctrl+C로 끝냅니다.")
                    .text("끝내면 앱(백엔드)과 Vite가 멈추고 개발용 컨테이너는 남습니다.");
        }
        return guide.blank()
                .toString();
    }

    /** 끝날 때의 안내(실패로 끝날 때도). */
    String endNotice(boolean noApp) {
        GuideText guide = new GuideText().blank();
        if (noApp) {
            guide.line("dev --no-app을 끝냈습니다. 개발용 컨테이너와 데이터는 남아 있습니다.")
                    .blank()
                    .text("IDE의 앱은 IDE에서 멈추세요.");
        } else {
            guide.line("dev를 끝냈습니다. 개발용 컨테이너와 데이터는 남아 있습니다.");
        }
        return guide.blank()
                .item("컨테이너 멈추기", settings.commands() + " stop")
                .item("멈춘 뒤 데이터 지우기", settings.commands() + " reset")
                .toString();
    }

    /** 상태 파일이 알려 주는 이메일 보기 주소. 상태 파일에 그 값이 없으면 null. */
    private static @Nullable String mailUrl(EnvFile state) {
        String url = state.getOrDefault("KASL_DEV_MAIL_UI", "");
        return url.isEmpty() ? null : url.replace("127.0.0.1", "localhost") + "/";
    }

    /** 백엔드 인자: 주소와 포트, 사이트 주소(Vite), 함께 허용할 origin(백엔드 자신). */
    List<String> appArgs(int appPort, int webPort) {
        List<String> args = new ArrayList<>(List.of("--server.address=127.0.0.1", "--server.port=" + appPort,
                "--kasl.site.base-url=http://localhost:" + webPort,
                "--kasl.auth.additional-origin=http://localhost:" + appPort));
        args.addAll(settings.extraAppArgs());
        return args;
    }

    /** 앱에 줄 환경 변수: 개발용 컨테이너의 상태 파일에 사이트 값 넷을 더한다. */
    Map<String, String> appEnv(Map<String, String> state, String site) {
        Map<String, String> env = new LinkedHashMap<>(state);
        Path uploads = settings.root()
                .resolve("build/dev-uploads");
        createDirectories(uploads);
        env.put("KASL_SITE_CODE", site);
        env.put("KASL_FILES_DIR", uploads.toString());
        env.put("KASL_ADMIN_PATH", ADMIN_PATH);
        env.put("KASL_ADMIN_BOOTSTRAPUSERNAME", settings.bootstrapUsername());
        return env;
    }

    private void issueSetupLink(Map<String, String> env, String web) {
        deleteQuietly(linkFile);
        Path log = settings.stateDir()
                .resolve("issue-reset-link.log");
        String output = host.capture(jarCommand(List.of("--kasl.ops=issue-reset-link", "--kasl.site.base-url=" + web,
                "--username=" + settings.bootstrapUsername(), "--reason=개발 PC 첫 관리자 설정")), settings.root(), env, log);
        List<String> links = output == null ? List.of() : setupLinks(output, web);
        if (links.isEmpty()) {
            err.println(new GuideText().blank()
                    .line("첫 관리자 설정 링크를 발급하지 못했습니다. 개발 서버는 계속 실행합니다.")
                    .item("기록", relative(log).toString())
                    .text("--setup-link를 붙여 다시 실행해 보세요."));
            return;
        }
        FileOps.writePrivate(linkFile, String.join("\n", links) + "\n");
    }

    /** 서버 명령의 출력에서 줄 첫머리의 {@code <주소>/…#…}. */
    static List<String> setupLinks(String output, String baseUrl) {
        Pattern link = Pattern.compile("^" + Pattern.quote(baseUrl) + "/\\S*#\\S*");
        List<String> found = new ArrayList<>();
        for (String line : output.split("\\R", -1)) {
            Matcher matcher = link.matcher(line);
            if (matcher.find()) {
                found.add(matcher.group());
            }
        }
        return found;
    }

    private List<String> jarCommand(List<String> args) {
        Path built = jar;
        if (built == null) {
            throw new IllegalStateException("실행 jar를 정하기 전입니다");
        }
        return Proc.javaJarCommand(built, args);
    }

    private int port(@Nullable Integer fixed, int base, String option) {
        if (fixed == null) {
            return host.freePort(base);
        }
        if (!host.claimPort(fixed)) {
            throw DevToolException.fail(
                    "포트 " + fixed + "을(를) 다른 프로그램이 사용하고 있습니다.\n" + option + "를 빼면 빈 포트를 선택합니다.");
        }
        return fixed;
    }

    /** 앞선 실행이 남긴 개발 서버를 끈다. 살아 있는데 자기 것임을 보이지 못한 번호는 끄지 않고 기록도 덮어쓰지 않게 멈춘다. */
    private void stopLeftover(Path pidFile, String marker) {
        OwnedProcess.Lookup found = host.stopLeftover(pidFile, marker);
        if (found.match() == OwnedProcess.Match.UNPROVEN) {
            throw DevToolException.fail(OwnedProcess.unprovenNotice(pidFile, found.pid()));
        }
        if (found.match() == OwnedProcess.Match.OURS) {
            out.println("앞선 실행이 남긴 개발 서버(pid " + found.pid() + ")를 중지했습니다.");
        }
        deleteQuietly(pidFile);
    }

    /** 그 주소가 답할 때까지 1초마다 묻는다. 프로세스가 먼저 끝나거나 {@code tries}번을 넘기면 멈춘다. 백엔드면 기록의 끝을 찍는다. */
    private void waitFor(RunDevHost.Child child, URI uri, int tries, boolean backend) {
        String name = backend ? "백엔드" : "Vite 개발 서버";
        String where = "\n\n" + (backend
                ? new GuideText().item("기록", relative(appLog).toString())
                : "  위의 출력을 확인하세요.");
        int tried = 0;
        while (!host.responds(uri)) {
            tried++;
            if (host.interrupted()) {
                awaitExit();
            }
            if (!child.alive()) {
                if (backend) {
                    printTail(appLog);
                }
                throw DevToolException.fail(name + "가 시작하지 못했습니다." + where);
            }
            if (tried >= tries) {
                throw DevToolException.fail(name + "가 " + tries + "초 안에 답하지 않았습니다." + where);
            }
            host.sleep(Duration.ofSeconds(1));
        }
    }

    /** 중단 신호를 받았으면 종료 훅이 정리를 마치고 끝낼 때까지 기다린다(실패를 알리지 않는다). */
    private void awaitExit() {
        while (true) {
            host.sleep(POLL);
        }
    }

    private void printTail(Path log) {
        for (String line : tail(log, LOG_TAIL)) {
            err.println(line);
        }
        err.flush();
    }

    /**
     * 스키마 변경이 실패한 까닭. 이 PC의 데이터를 만든 스키마 변경 파일이 지금 코드의 것과 다르면(Flyway가 이미 실행한 파일이 바뀌었거나 없어졌다고 알린다) 데이터를 지우고 다시 시작하는 길을 함께
     * 알린다. Flyway의 글은 운영 DB를 고치는 법(repair)만 말한다.
     */
    static String migrateFailure(Path log, String logName, String commands) {
        GuideText guide = new GuideText().line("스키마 변경이 실패했습니다.")
                .blank()
                .item("기록", logName);
        boolean otherSchema = tail(log, Integer.MAX_VALUE).stream()
                .anyMatch(line -> line.contains("checksum mismatch") || line.contains("not resolved locally"));
        if (otherSchema) {
            guide.blank()
                    .text("이 PC의 개발용 데이터는 지금 코드와 다른 스키마 변경 파일로 만든 것입니다.")
                    .text("데이터를 지우고 새로 시작하려면 아래 명령을 차례로 실행한 뒤 다시 실행하세요.")
                    .command(commands + " stop")
                    .command(commands + " reset");
        }
        return guide.toString();
    }

    static List<String> tail(Path log, int count) {
        if (!Files.isReadable(log)) {
            return List.of();
        }
        try {
            // 앱의 기록: Windows에서 앱(Java)의 System.out 줄은 MS949다
            List<String> lines = ChildOutput.readLines(log);
            return lines.subList(Math.max(0, lines.size() - count), lines.size());
        } catch (IOException | UncheckedIOException e) {
            return List.of();
        }
    }

    private void deletePidFiles() {
        deleteQuietly(appPid);
        deleteQuietly(vitePid);
        deleteQuietly(runPid);
    }

    private Path relative(Path path) {
        Path root = settings.root();
        return path.startsWith(root) ? root.relativize(path) : path;
    }

    private static String readTrimmed(Path file) {
        try {
            return Files.isReadable(file)
                    ? Files.readString(file, StandardCharsets.UTF_8)
                            .strip()
                    : "";
        } catch (IOException e) {
            return "";
        }
    }

    private static void writeString(Path file, String text) {
        try {
            Files.writeString(file, text, StandardCharsets.UTF_8);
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

    private static long parsePid(String text) {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
