package dev.isaacwell.kasl.devtools.site.rundev;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntPredicate;
import java.util.function.ToIntFunction;
import java.util.zip.ZipFile;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.BrowserContainer;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.HostLocks;
import dev.isaacwell.kasl.devtools.core.LinkIssue;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.OwnedProcess;
import dev.isaacwell.kasl.devtools.core.Podman;
import dev.isaacwell.kasl.devtools.core.Ports;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcessTree;
import dev.isaacwell.kasl.devtools.core.RunningProc;
import dev.isaacwell.kasl.devtools.core.SetupLinkNotice;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.site.services.ServicesCommand;
import dev.isaacwell.kasl.devtools.site.services.ServicesSettings;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 이 PC의 개발용 실행 {@code start [--no-app]}·{@code stop}·{@code status}·{@code restart}·{@code reset}. 사이트
 * 저장소({@code ./kasl …})와 KASL 저장소의 데모({@code ./kasl-repo demo …})가 함께 쓴다. {@code dev}({@link RunDev})와 개발용 컨테이너·데이터·설정
 * 링크를 함께 쓴다.
 *
 * <ul>
 * <li>{@code start}: 개발용 컨테이너 → 실행 jar(프론트 포함) → 스키마 변경 → 앱(백엔드)을 이 명령이 끝나도 남게 실행한다. 값은 {@code dev}와 같다(관리자 주소
 * {@value RunDev#ADMIN_PATH}, 첫 관리자 아이디, 업로드 {@code build/dev-uploads}, 횟수 제한 켬). 사이트 주소는 앱 자신의 주소다.
 * <li>설정 링크는 데이터마다 하나({@code <상태 폴더>/setup-link})다: 파일이 없거나, DB를 새로 만들었거나, {@code --setup-link}일 때만 발급한다.
 * <li>경계: {@code start}·{@code restart}·{@code stop}·{@code reset}은 도는 동안 {@code dev}와 같은 작업 트리 잠금을 쥔다. 잡지 못하면(dev나 다른
 * 터미널의 같은 명령) 거부한다. 앱이나 컨테이너가 실행 중이면 {@code reset}을 거부한다. 앱은 pid 파일과 jar 복사본의 경로·시작 시각이 맞을 때만 자기 것으로 본다.
 * <li>앱은 {@code build/dev-libs}의 jar가 아니라 상태 폴더의 복사본({@value #APP_JAR})으로 실행한다.
 * <li>IDE에서 띄운 앱은 추적하지 않는다.
 * </ul>
 */
public final class DevApp {

    /** 앱이 {@code /health}에 답하기를 기다리는 횟수(1초 간격). */
    static final int HEALTH_TRIES = 180;

    static final Duration STOP_GRACE = Duration.ofSeconds(30);

    /** 실행 jar 안에서 화면(프론트 빌드 산출물)이 있는지 보는 파일. */
    static final String FRONTEND_ENTRY = "BOOT-INF/classes/kasl-frontend/kasl-manifest.json";

    /** {@code start}가 실행하는 jar의 복사본(상태 폴더 안). */
    static final String APP_JAR = "app.jar";

    /** 기본 구성의 이름. */
    public static final String DEFAULT_CONFIG = "default";

    /**
     * 지금 실행 중인 것.
     *
     * @param devRunning
     *            다른 프로세스가 이 작업 트리의 dev 잠금을 쥐고 있는가(dev, 또는 다른 start·stop·restart·reset)
     * @param devPid
     *            dev가 적은 pid(알림용. 모르면 0)
     * @param unproven
     *            pid 파일의 번호가 살아 있는데 {@code start}가 띄운 앱임을 보이지 못했을 때의 알림({@link OwnedProcess#unprovenNotice}). 없으면 빈
     *            문자열. 그 기록은 지우지도 덮어쓰지도 않는다
     */
    record State(boolean devRunning, long devPid, long appPid, int containers, String config, String url,
            String unproven) {

        boolean appRunning() {
            return appPid > 0;
        }
    }

    /** 경계 판단의 결과: 계속할지, 아니면 그 코드와 알림으로 끝낼지. */
    record Verdict(boolean proceed, int exit, String message) {

        static Verdict go() {
            return new Verdict(true, Exit.OK, "");
        }

        static Verdict end(int exit, String message) {
            return new Verdict(false, exit, message);
        }
    }

    private final Context context;
    private final DevAppSettings settings;
    private final RunDevSettings dev;
    private final PrintStream out;
    private final Path stateDir;
    private final Path ideEnv;
    private final Path appPidFile;
    private final Path appLog;
    private final Path appState;
    private final Path builtJar;
    private final Path linkFile;
    private final Path migrateLog;
    private final Path buildLog;
    /** {@link #state()}가 자기 것으로 확인한 앱의 핸들. */
    private @Nullable ProcessHandle appHandle;

    public DevApp(Context context, DevAppSettings settings) {
        this.context = context;
        this.settings = settings;
        this.dev = settings.dev();
        this.out = context.out();
        this.stateDir = dev.stateDir();
        this.appPidFile = stateDir.resolve("start-app.pid");
        this.appLog = stateDir.resolve("start-app.log");
        this.appState = stateDir.resolve("start-app.env");
        this.builtJar = stateDir.resolve("built-jar.env");
        this.linkFile = stateDir.resolve("setup-link");
        this.migrateLog = stateDir.resolve("start-migrate.log");
        this.buildLog = stateDir.resolve("start-build.log");
        this.ideEnv = stateDir.resolve(RunDev.IDE_ENV);
    }

    // ---- 경계 판단(순수 함수) ----

    /** {@code start}의 경계. */
    static Verdict decideStart(State state, boolean noApp, @Nullable String config, String commands) {
        if (state.devRunning()) {
            return Verdict.end(Exit.FAIL, devRunningMessage(state.devPid()));
        }
        if (noApp && state.appRunning()) {
            return Verdict.end(Exit.OK, new GuideText()
                    .line("사이트가 이미 실행 중입니다 (pid " + state.appPid() + ")")
                    .blank()
                    .text("앱 없이 개발용 컨테이너만 사용하려면 아래 명령을 차례로 실행합니다.")
                    .command(commands + " stop")
                    .command(commands + " start --no-app")
                    .toString());
        }
        if (!noApp && !state.unproven()
                .isEmpty()) {
            return Verdict.end(Exit.FAIL, state.unproven());
        }
        if (!noApp && state.appRunning()) {
            if (config != null && !config.equals(state.config())) {
                return Verdict.end(Exit.FAIL, new GuideText()
                        .line("사이트가 다른 구성으로 실행 중입니다 (구성: " + state.config() + ")")
                        .blank()
                        .text("구성을 변경하려면 아래 명령을 실행합니다.")
                        .command(commands + " restart --config " + config)
                        .toString());
            }
            return Verdict.end(Exit.OK, new GuideText()
                    .line("사이트가 이미 실행 중입니다 (구성: " + state.config() + ", pid " + state.appPid() + ")")
                    .blank()
                    .item("사이트", state.url() + "/")
                    .item("관리자 화면", state.url() + RunDev.ADMIN_PATH)
                    .blank()
                    .item("상태 보기", commands + " status")
                    .item("다시 빌드해 실행", commands + " restart")
                    .item("중지", commands + " stop")
                    .toString());
        }
        return Verdict.go();
    }

    /** {@code stop}의 경계. */
    static Verdict decideStop(State state, String commands) {
        if (state.devRunning()) {
            return Verdict.end(Exit.FAIL, new GuideText().line("dev가 실행 중입니다" + pidNote(state.devPid()))
                    .blank()
                    .text("dev를 실행한 터미널에서 Ctrl+C로 끝내세요.")
                    .text("개발용 컨테이너까지 중지하려면 그 뒤에 아래 명령을 실행합니다.")
                    .command(commands + " stop")
                    .toString());
        }
        if (!state.appRunning() && state.containers() == 0) {
            return Verdict.end(Exit.OK, "실행 중인 것이 없습니다.");
        }
        return Verdict.go();
    }

    /** {@code restart}의 경계. */
    static Verdict decideRestart(State state, String commands) {
        if (state.devRunning()) {
            return Verdict.end(Exit.FAIL, devRunningMessage(state.devPid()));
        }
        if (!state.appRunning()) {
            return Verdict.end(Exit.FAIL, new GuideText().line("실행 중인 사이트가 없습니다.")
                    .blank()
                    .item("실행하기", commands + " start")
                    .toString());
        }
        return Verdict.go();
    }

    /** {@code reset}의 경계: 실행 중인 것이 있으면 거부한다. */
    static Verdict decideReset(State state, String commands) {
        if (!state.unproven()
                .isEmpty()) {
            return Verdict.end(Exit.FAIL, state.unproven());
        }
        if (!state.devRunning() && !state.appRunning() && state.containers() == 0) {
            return Verdict.go();
        }
        GuideText guide = new GuideText().line("실행 중이라 데이터를 삭제할 수 없습니다.")
                .blank();
        if (state.devRunning()) {
            guide.item("dev", state.devPid() > 0 ? "실행 중 (pid " + state.devPid() + ")" : "실행 중");
        }
        if (state.appRunning()) {
            guide.item("앱(백엔드)", "실행 중 (pid " + state.appPid() + ")");
        }
        if (state.containers() > 0) {
            guide.item("개발용 컨테이너", state.containers() + "개 실행 중");
        }
        guide.blank();
        if (state.devRunning()) {
            guide.text("dev를 실행한 터미널에서 Ctrl+C로 끝낸 뒤 아래 명령을 차례로 실행합니다.");
        } else {
            guide.text("아래 명령을 차례로 실행합니다.");
        }
        return Verdict.end(Exit.FAIL, guide.command(commands + " stop")
                .command(commands + " reset")
                .toString());
    }

    static String devRunningMessage(long pid) {
        return new GuideText().line("dev가 실행 중입니다" + pidNote(pid))
                .blank()
                .text("dev를 실행한 터미널에서 Ctrl+C로 끝낸 뒤 다시 실행하세요.")
                .toString();
    }

    /** 잠금을 잡지 못했을 때: dev이거나, 다른 터미널의 start·stop·restart·reset이다. */
    static String busyMessage(long devPid) {
        return new GuideText()
                .line("이 작업 트리에서 다른 개발용 실행 명령이 실행 중입니다" + pidNote(devPid))
                .blank()
                .text("dev라면 그 터미널에서 Ctrl+C로 끝낸 뒤 다시 실행하세요.")
                .text("start·stop·restart·reset이라면 끝난 뒤 다시 실행하세요.")
                .toString();
    }

    private static String pidNote(long pid) {
        return pid > 0 ? " (dev pid " + pid + ")" : "";
    }

    // ---- 명령 ----

    /**
     * {@code start}. {@code --no-app}이면 개발용 컨테이너만 실행하고, IDE의 앱에 필요한 값을 모두 담은 파일({@value RunDev#IDE_ENV})을 작성한다.
     *
     * @param options
     *            {@code --no-app}, {@code --skip-build}, {@code --setup-link}, {@code --app-port N},
     *            {@code --config <구성>}
     */
    public int start(List<String> options) throws InterruptedException {
        Options parsed = Options.parse(options, settings, true);
        if (!lock()) {
            return finish(Verdict.end(Exit.FAIL, busyMessage(readPid(devPidFile()))));
        }
        State state = state();
        Verdict verdict = decideStart(state, parsed.noApp(), parsed.config(), settings.commands());
        if (!verdict.proceed()) {
            return finish(verdict);
        }
        if (parsed.noApp()) {
            boolean newDb = services();
            if (newDb) {
                deleteQuietly(linkFile);
            }
            writeIdeEnv(parsed.appPort() == null ? RunDev.APP_PORT_BASE : parsed.appPort());
            out.println(noAppGuide());
            return Exit.OK;
        }
        String config = parsed.config() == null ? DEFAULT_CONFIG : parsed.config();
        launch(parsed, config, 0);
        return Exit.OK;
    }

    /**
     * {@code restart}: 다시 빌드하고({@code --skip-build}면 빌드 없이) 앱만 다시 실행한다. 구성과 포트({@code --app-port})를 주지 않으면 지금 것을 그대로
     * 쓴다: 주소가 바뀌면 열어 둔 화면과 설정 링크가 맞지 않는다.
     */
    public int restart(List<String> options) throws InterruptedException {
        Options parsed = Options.parse(options, settings, false);
        if (!lock()) {
            return finish(Verdict.end(Exit.FAIL, busyMessage(readPid(devPidFile()))));
        }
        State state = state();
        Verdict verdict = decideRestart(state, settings.commands());
        if (!verdict.proceed()) {
            return finish(verdict);
        }
        String config = parsed.config() == null ? state.config() : parsed.config();
        stopApp(state);
        // 빌드하는 동안 다른 개발용 실행이 가져가지 않게 멈추자마자 예약한다
        int port = parsed.appPort() == null ? keepPort(portOf(state.url()), Ports::claim, out::println) : 0;
        launch(parsed, config, port);
        return Exit.OK;
    }

    /** {@code stop}: 앱과 개발용 컨테이너를 멈춘다. 데이터는 남긴다. */
    public int stop() {
        if (!lock()) {
            return finish(Verdict.end(Exit.FAIL, busyMessage(readPid(devPidFile()))));
        }
        State state = state();
        Verdict verdict = decideStop(state, settings.commands());
        if (!verdict.proceed()) {
            return finish(verdict);
        }
        if (state.appRunning()) {
            stopApp(state);
        }
        ServicesCommand.run(context, List.of("down"), dev.services());
        if (!state.unproven()
                .isEmpty()) {
            out.println(state.unproven());
            out.println();
        }
        out.println(new GuideText()
                .line((state.appRunning() ? "사이트를 중지했습니다." : "개발용 컨테이너를 중지했습니다.") + " 데이터는 남아 있습니다.")
                .blank()
                .item("다시 실행", settings.commands() + " start")
                .item("데이터까지 삭제", settings.commands() + " reset"));
        return Exit.OK;
    }

    /** {@code status}: 실행 중인 것과 주소, 컨테이너, 파일의 위치, 설정 링크. */
    public int status() {
        State state = state();
        ServicesSettings services = servicesSettings();
        GuideText guide = new GuideText().line("이 PC의 개발용 실행")
                .blank();
        if (state.devRunning()) {
            guide.item("dev", "실행 중 (pid " + state.devPid() + ", 실행한 터미널에서 Ctrl+C로 끝냅니다)");
        }
        if (state.appRunning()) {
            guide.item("앱(백엔드)", "실행 중 (구성: " + state.config() + ", pid " + state.appPid() + ")");
        } else if (!state.devRunning()) {
            guide.item("앱(백엔드)", "실행하지 않음");
        }
        guide.item("작업 트리", dev.root()
                .toString());
        String mailUrl = ServicesCommand.mailUrl(context, services);
        if (state.appRunning()) {
            guide.blank()
                    .line("주소");
            addresses(guide, state.url(), mailUrl);
        } else if (mailUrl != null) {
            guide.blank()
                    .line("주소")
                    .item("이메일 보기", mailUrl);
        }
        if (!state.unproven()
                .isEmpty()) {
            guide.blank()
                    .line(state.unproven());
        }
        guide.blank()
                .line("개발용 컨테이너");
        ServicesCommand.describe(context, services, guide);
        guide.blank()
                .line("파일과 데이터")
                .item("앱 기록", relative(appLog).toString())
                .item("스키마 변경 기록", relative(migrateLog).toString())
                .item("앱에 줄 환경 변수", relative(services.stateFile()).toString())
                .item("DB 볼륨", services.dbVolume());
        if (!ServicesCommand.adminReady(context, services, dev.bootstrapUsername())) {
            addLink(guide, state.appRunning() ? state.url() : null);
        }
        out.println(guide);
        return Exit.OK;
    }

    /** {@code reset}: 이 PC의 개발용 데이터를 지운다. 실행 중이면 거부한다. 확인을 묻지 않는다. */
    public int reset() {
        if (!lock()) {
            return finish(Verdict.end(Exit.FAIL, busyMessage(readPid(devPidFile()))));
        }
        State state = state();
        Verdict verdict = decideReset(state, settings.commands());
        if (!verdict.proceed()) {
            return finish(verdict);
        }
        ServicesSettings services = servicesSettings();
        // 강제로 끝난 화면 테스트가 남긴 브라우저 컨테이너(주인 프로세스가 없는 것)도 치운다(지운 것은 한 줄씩 알린다)
        BrowserContainer.removeOrphans(context);
        GuideText removed = new GuideText();
        boolean any = false;
        boolean volume = Podman.require()
                .volumeExists(services.dbVolume());
        ServicesCommand.run(context, List.of("down", "--purge"), dev.services());
        if (volume) {
            removed.item("DB 볼륨", services.dbVolume());
            any = true;
        }
        Path uploads = dev.root()
                .resolve("build/dev-uploads");
        if (Files.exists(uploads)) {
            FileOps.deleteRecursively(uploads);
            removed.item("업로드한 파일", relative(uploads).toString());
            any = true;
        }
        if (Files.exists(stateDir)) {
            FileOps.deleteRecursively(stateDir);
            removed.item("기록·상태 파일", relative(stateDir).toString());
            removed.text("첫 관리자 설정 링크와 IDE용 환경 변수 파일(ide.env)도 이 폴더와 함께 삭제했습니다.");
            any = true;
        }
        if (Files.exists(services.stateFile())) {
            deleteQuietly(services.stateFile());
        }
        if (any) {
            out.println("이 PC의 개발용 데이터를 삭제했습니다. 운영 서버와는 관계없습니다.");
            out.println();
            out.println(removed);
        } else {
            out.println("이 PC에 삭제할 개발용 데이터가 없습니다. 운영 서버와는 관계없습니다.");
        }
        out.println();
        out.println(new GuideText().text("기기에 등록한 패스키는 남습니다.")
                .text("다음에 실행하면 첫 관리자 설정 링크를 새로 발급합니다."));
        return Exit.OK;
    }

    /** 실패한 빌드 단계와 그 종료 코드(0이 아니다). */
    public record FailedStep(RunDevSettings.Step step, int exitCode) {
    }

    /**
     * {@code start}·{@code restart}의 실행 jar 만들기: 단계를 준 차례대로 돌리고 처음 실패한 단계에서 멈춘다(뒤 단계는 돌리지 않는다). 돌리는 방법은 {@code runner}가
     * 정한다(실제는 빌드 기록에 붙여 쓰는 프로세스, 테스트는 기록만 하는 가짜).
     *
     * @return 실패한 단계. 모두 성공하면 null
     */
    public static @Nullable FailedStep runSteps(List<RunDevSettings.Step> steps,
            ToIntFunction<RunDevSettings.Step> runner) {
        for (RunDevSettings.Step step : steps) {
            int code = runner.applyAsInt(step);
            if (code != Exit.OK) {
                return new FailedStep(step, code);
            }
        }
        return null;
    }

    // ---- 띄우기 ----

    /** 앱 주소({@code http://localhost:8080})의 포트. 없거나 읽지 못하면 0. */
    static int portOf(String url) {
        int colon = url.lastIndexOf(':');
        try {
            return colon < 0 ? 0 : Integer.parseInt(url.substring(colon + 1));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * {@code restart}가 이어 쓸 포트. 그 사이 다른 프로그램이 가져갔으면 알리고 0(빈 포트를 고른다): 이 포트를 이번에 정한 것은 사용자가 아니라 실패로 끝내지 않는다.
     *
     * @param claim
     *            포트를 예약한다. 쓸 수 없으면 거짓
     */
    static int keepPort(int previous, IntPredicate claim, Consumer<String> notice) {
        if (previous == 0) {
            return 0;
        }
        if (claim.test(previous)) {
            return previous;
        }
        notice.accept("앞서 사용한 포트 " + previous + "을(를) 다른 프로그램이 사용하고 있어 빈 포트로 실행합니다");
        return 0;
    }

    /**
     * 빌드하고 스키마를 바꾸고 앱을 실행한다.
     *
     * @param reservedPort
     *            이미 예약한 포트. 0이면 {@code --app-port}나 빈 포트를 쓴다
     */
    private void launch(Options options, String config, int reservedPort) throws InterruptedException {
        createDirectories(stateDir);
        if (!options.skipBuild()) {
            out.println("빌드합니다(화면 포함)…");
            out.flush();
            deleteQuietly(buildLog);
            FailedStep failed = runSteps(settings.prepare(config), step -> {
                if (step.notice() != null) {
                    out.println(step.notice());
                    out.flush();
                }
                return Proc.of(step.command())
                        .dir(step.dir())
                        .stdout(Sink.append(buildLog))
                        .mergeStderr()
                        .run()
                        .exitCode();
            });
            if (failed != null) {
                printTail(buildLog);
                throw new DevToolException(failed.exitCode(), new GuideText().line("빌드가 실패했습니다.")
                        .blank()
                        .item("실패한 명령", String.join(" ", failed.step()
                                .command()))
                        .item("기록", relative(buildLog).toString())
                        .toString());
            }
        }
        Path jar = dev.jar()
                .get();
        if (jar == null || !Files.isRegularFile(jar)) {
            throw DevToolException.fail(missingJar(jar, options.skipBuild()));
        }
        if (!hasFrontend(jar)) {
            throw DevToolException.fail(new GuideText().line("실행 jar에 화면(프론트 빌드 산출물)이 없습니다.")
                    .blank()
                    .item("실행 jar", relative(jar).toString())
                    .blank()
                    .text("dev가 만든 jar일 수 있습니다. --skip-build를 제외하고 다시 실행하세요.")
                    .toString());
        }

        if (!options.skipBuild()) {
            recordBuild(jar, config);
        } else {
            String built = builtConfig(jar);
            if (!settings.prepare(built)
                    .equals(settings.prepare(config))) {
                throw DevToolException.fail(otherBuild(built, config));
            }
        }

        // 실행하는 동안 빌드(build, test e2e, dev)가 build/dev-libs의 jar를 다시 써도 앱이 흔들리지 않게 복사본으로 실행한다(Windows는 실행 중인 jar를 잠근다)
        Path source = jar;
        jar = stateDir.resolve(APP_JAR);
        copy(source, jar);

        boolean newDb = services();
        if (newDb) {
            deleteQuietly(linkFile);
        }
        Map<String, String> env = appEnv();

        out.println("스키마를 변경합니다…");
        out.flush();
        if (!jarProc(jar, RunDev.MIGRATE_ARGS).env(env)
                .stdout(Sink.file(migrateLog))
                .mergeStderr()
                .run()
                .ok()) {
            printTail(migrateLog);
            throw DevToolException
                    .fail(RunDev.migrateFailure(migrateLog, relative(migrateLog).toString(), settings.commands()));
        }

        int port = reservedPort;
        if (port == 0) {
            // 중지한 뒤 바로 다시 실행해도 같은 주소를 사용한다. 끝난 연결이 남은 포트도 Tomcat은 열 수 있다
            port = options.appPort() == null
                    ? Ports.listenableFrom(RunDev.APP_PORT_BASE)
                    : claim(options.appPort());
        }
        String url = "http://localhost:" + port;
        List<String> args = appArgs(port, url, config);
        out.println("앱을 실행합니다…");
        out.flush();
        Proc proc = jarProc(jar, args).env(env)
                .stdout(Sink.file(appLog))
                .mergeStderr();
        if (Proc.canStartNewSession()) {
            // 터미널의 Ctrl+C가 남겨 둘 앱에 닿지 않게 한다
            proc = proc.newSession();
        }
        RunningProc app = proc.start();
        // 이 명령이 끝나도 앱은 남는다. 멈추는 것은 stop·restart가 pid 파일로 한다. 기록을 먼저 적고 정리 목록에서 뗀다: 기록에 실패하면 정리 목록이 앱을 끈다(찾을 길
        // 없는 앱을 남기지 않는다)
        OwnedProcess.record(appPidFile, app.handle());
        EnvFile.writePrivate(appState, List.of("CONFIG=" + config, "URL=" + url, "JAR=" + jar));
        app.detach();
        waitForHealth(app, port);

        boolean issue = options.setupLink() || !Files.isRegularFile(linkFile);
        if (issue) {
            issueSetupLink(jar, env, url);
        }
        // 첫 관리자가 패스키를 이미 등록했으면 처음 로그인하는 안내는 필요 없다. 방금 링크를 발급했으면 알린다
        boolean firstLogin = issue || !ServicesCommand.adminReady(context, servicesSettings(), dev
                .bootstrapUsername());
        out.println();
        out.println(startGuide(url, config, ServicesCommand.mailUrl(context, servicesSettings()), firstLogin));
        out.flush();
    }

    /**
     * {@code start}·{@code restart}가 끝날 때의 안내.
     *
     * @param firstLogin
     *            처음 로그인하는 방법(설정 링크)을 함께 알릴지
     */
    String startGuide(String url, String config, @Nullable String mailUrl, boolean firstLogin) {
        GuideText guide = new GuideText().line("사이트를 실행했습니다 (구성: " + config + ")")
                .blank();
        addresses(guide, url, mailUrl);
        if (firstLogin) {
            addLink(guide, url);
        }
        String commands = settings.commands();
        return guide.blank()
                .line("자주 사용하는 명령")
                .item("상태 보기", commands + " status")
                .item("다시 빌드해 실행", commands + " restart")
                .item("중지", commands + " stop")
                .item("중지한 뒤 데이터 삭제", commands + " reset")
                .blank()
                .line("문제가 있을 때")
                .item("앱 기록", relative(appLog).toString())
                .toString();
    }

    private static void addresses(GuideText guide, String url, @Nullable String mailUrl) {
        guide.item("사이트", url + "/")
                .item("관리자 화면", url + RunDev.ADMIN_PATH);
        if (mailUrl != null) {
            guide.item("이메일 보기", mailUrl);
        }
    }

    /** {@code start --no-app}이 끝날 때의 안내. */
    String noAppGuide() {
        ServicesSettings services = servicesSettings();
        GuideText guide = new GuideText().blank()
                .line("개발용 컨테이너를 실행했습니다. 앱은 IDE에서 실행하세요.")
                .blank()
                .item("환경 변수 파일", relative(ideEnv).toString())
                .text("앱에 필요한 값이 모두 들어 있습니다. IDE의 실행 설정이 이 파일을 읽게 하세요(VS Code: launch.json의 envFile).")
                .text("빈 DB이거나 스키마 변경 파일을 수정했으면 앱보다 먼저 --kasl.mode=migrate 인자로 한 번 실행하세요.");
        String mailUrl = ServicesCommand.mailUrl(context, services);
        if (mailUrl != null) {
            guide.item("이메일 보기", mailUrl);
        }
        return guide.blank()
                .line("중지할 때")
                .text("IDE에서 실행한 앱을 먼저 중지한 뒤 아래 명령을 실행합니다.")
                .text("IDE의 앱은 이 명령이 중지하지 않습니다.")
                .command(settings.commands() + " stop")
                .toString();
    }

    /** 이 jar를 빌드한 구성을 기록한다. 화면이 다른 구성의 jar를 {@code --skip-build}로 실행하지 않게 한다. */
    void recordBuild(Path jar, String config) {
        EnvFile.writePrivate(builtJar, List.of("CONFIG=" + config, "MODIFIED=" + modified(jar)));
    }

    /** 이 jar를 빌드한 구성. 기록한 뒤에 다른 명령(build, test e2e)이 다시 만든 jar는 기본 구성이다. */
    String builtConfig(Path jar) {
        EnvFile built = EnvFile.readIfExists(builtJar);
        String config = built.get("CONFIG");
        return config != null && settings.configs()
                .containsKey(config) && modified(jar).equals(built.get("MODIFIED")) ? config : DEFAULT_CONFIG;
    }

    private static String modified(Path jar) {
        try {
            return Files.getLastModifiedTime(jar)
                    .toString();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String otherBuild(String built, String config) {
        return new GuideText().line("실행 jar를 다른 구성으로 빌드했습니다.")
                .blank()
                .item("빌드한 구성", built)
                .item("실행할 구성", config)
                .blank()
                .text("구성마다 화면이 다릅니다. --skip-build를 제외하고 다시 실행하세요.")
                .toString();
    }

    /** 실행 jar가 없을 때. */
    static String missingJar(@Nullable Path jar, boolean skipBuild) {
        GuideText guide = new GuideText().line("실행 jar가 없습니다.");
        if (jar != null) {
            guide.blank()
                    .item("찾은 자리", jar.toString());
        }
        if (skipBuild) {
            guide.blank()
                    .text("--skip-build를 제외하고 다시 실행하세요.");
        }
        return guide.toString();
    }

    /** 개발용 컨테이너를 실행한다. DB를 새로 만들었으면 참. */
    private boolean services() {
        ServicesSettings services = servicesSettings();
        String before = EnvFile.readIfExists(services.stateFile())
                .getOrDefault("KASL_DEV_DB_SUPERUSER_PASSWORD", "");
        out.println("개발용 컨테이너를 실행합니다…");
        out.flush();
        int code = ServicesCommand.run(context, List.of("up"), dev.services());
        if (code != Exit.OK) {
            throw new DevToolException(code, "개발용 컨테이너를 실행하지 못했습니다");
        }
        EnvFile state = EnvFile.readIfExists(services.stateFile());
        if (state.getOrDefault("SPRING_DATASOURCE_PASSWORD", "")
                .isEmpty()) {
            throw DevToolException.fail(new GuideText().line("DB 역할을 만들지 못했습니다.")
                    .blank()
                    .item("부트스트랩 SQL", services.bootstrapSql()
                            .toString())
                    .toString());
        }
        return before.isEmpty() || !before.equals(state.getOrDefault("KASL_DEV_DB_SUPERUSER_PASSWORD", ""));
    }

    /** 앱의 인자: 주소와 포트, 사이트 주소, 이 저장소의 추가 인자, 구성의 인자. */
    private List<String> appArgs(int port, String url, String config) {
        List<String> args = new ArrayList<>(List.of("--server.address=127.0.0.1", "--server.port=" + port,
                "--kasl.site.base-url=" + url));
        args.addAll(dev.extraAppArgs());
        args.addAll(settings.configs()
                .get(config));
        return args;
    }

    /**
     * IDE의 앱에 줄 값을 한 파일에 작성한다. 컨테이너의 상태 파일에는 접속 정보만 있어 그것만으로는 앱이 시작하지 않는다. {@code dev --no-app}과 같은 파일이라 IDE의 실행 설정 하나로
     * 두 명령을 모두 사용할 수 있다. 다만 화면을 내주는 Vite가 없으므로 사이트 주소는 앱 자신의 주소다.
     */
    void writeIdeEnv(int port) {
        EnvFile.writePrivate(ideEnv, RunDev.ideEnvLines(settings.commands() + " start --no-app", appEnv(),
                appArgs(port, "http://localhost:" + port, DEFAULT_CONFIG)));
    }

    private Map<String, String> appEnv() {
        ServicesSettings services = servicesSettings();
        Map<String, String> env = new LinkedHashMap<>(EnvFile.readIfExists(services.stateFile())
                .asMap());
        Path uploads = dev.root()
                .resolve("build/dev-uploads");
        createDirectories(uploads);
        env.put("KASL_SITE_CODE", services.site());
        env.put("KASL_FILES_DIR", uploads.toString());
        env.put("KASL_ADMIN_PATH", RunDev.ADMIN_PATH);
        env.put("KASL_ADMIN_BOOTSTRAPUSERNAME", dev.bootstrapUsername());
        return env;
    }

    private void issueSetupLink(Path jar, Map<String, String> env, String url) {
        deleteQuietly(linkFile);
        Path log = stateDir.resolve("issue-reset-link.log");
        List<String> links = LinkIssue.run(
                jarProc(jar, List.of("--kasl.ops=issue-reset-link", "--kasl.site.base-url=" + url,
                        "--username=" + dev.bootstrapUsername(), "--reason=개발 PC 첫 관리자 설정")).env(env),
                LinkIssue.setupLink(url), log);
        if (links.isEmpty()) {
            context.err()
                    .println(new GuideText().blank()
                            .line("첫 관리자 설정 링크를 발급하지 못했습니다. 앱은 계속 실행합니다.")
                            .item("기록", relative(log).toString())
                            .item("다시 발급", settings.commands() + " restart --setup-link"));
            return;
        }
        FileOps.writePrivate(linkFile, String.join("\n", links) + "\n");
    }

    /**
     * 설정 링크를 보는 명령. 링크가 가리키는 주소가 지금 주소와 다르거나 링크가 없으면 다시 받는 명령을 함께 알린다.
     *
     * @param current
     *            실행 중인 앱의 주소. 실행하지 않았으면 null
     */
    void addLink(GuideText guide, @Nullable String current) {
        String again = settings.commands() + (current == null ? " start" : " restart") + " --setup-link";
        if (!Files.isRegularFile(linkFile)) {
            guide.blank()
                    .line("처음 로그인할 때")
                    .text("첫 관리자 설정 링크가 없습니다. DB를 새로 만들 때 발급합니다.")
                    .text("지금 받으려면 아래 명령을 실행합니다.")
                    .command(again);
            return;
        }
        SetupLinkNotice.addTo(guide, relative(linkFile), Os.isWindows());
        String base = linkBase(readTrimmed(linkFile));
        if (current != null && !base.isEmpty() && !base.equals(current)) {
            guide.text("이 링크의 주소는 지금 사이트의 주소와 다릅니다.")
                    .command(base)
                    .text("지금 주소의 링크가 필요하면 아래 명령으로 다시 받습니다.")
                    .command(again);
        }
    }

    /** 링크의 {@code scheme://host:port}. */
    static String linkBase(String link) {
        int scheme = link.indexOf("://");
        if (scheme < 0) {
            return "";
        }
        int slash = link.indexOf('/', scheme + 3);
        return slash < 0 ? link : link.substring(0, slash);
    }

    // ---- 상태 ----

    /**
     * 지금 실행 중인 것. 이 명령이 잠금을 쥐었으면 dev는 없다. 끝났거나 다른 프로그램임이 드러난 앱의 pid 파일은 지운다. 그 번호가 살아 있는데 자기 것임을 보이지 못하면 끄지도 지우지도 않고
     * 알림을 싣는다.
     */
    State state() {
        boolean devRunning = HostLocks.heldElsewhere(dev.lockName());
        long devPid = devRunning ? readPid(devPidFile()) : 0;
        OwnedProcess.Lookup found = lookupStartedApp(stateDir);
        appHandle = found.process()
                .orElse(null);
        long appPid = found.match() == OwnedProcess.Match.OURS ? found.pid() : 0;
        String unproven = found.match() == OwnedProcess.Match.UNPROVEN
                ? OwnedProcess.unprovenNotice(appPidFile, found.pid())
                : "";
        if (found.match() == OwnedProcess.Match.GONE) {
            deleteQuietly(appPidFile);
        }
        EnvFile saved = EnvFile.readIfExists(appState);
        ServicesSettings services = servicesSettings();
        int containers = 0;
        if (Files.exists(services.stateFile()) || Files.exists(stateDir)) {
            Podman podman = Podman.require();
            for (String name : List.of(services.dbContainer(), services.imagingContainer(), services.mailContainer())) {
                if (podman.running(name)) {
                    containers++;
                }
            }
        }
        return new State(devRunning, devPid, appPid, containers, saved.getOrDefault("CONFIG", DEFAULT_CONFIG),
                saved.getOrDefault("URL", ""), unproven);
    }

    /**
     * {@code start}가 실행한 앱의 pid. 살아 있고 자기 것일 때만, 아니면 0. 번호를 물려받은 다른 프로그램(Gradle 데몬, IDE)을 끄지 않게 pid 파일에 적은 시작 시각이 같은지
     * 보고, 명령줄을 아는 OS에서는 그 실행의 jar 복사본({@code JAR=})도 본다({@link OwnedProcess}).
     */
    public static long startedAppPid(Path stateDir) {
        return lookupStartedApp(stateDir).process()
                .map(ProcessHandle::pid)
                .orElse(0L);
    }

    static OwnedProcess.Lookup lookupStartedApp(Path stateDir) {
        String jar = EnvFile.readIfExists(stateDir.resolve("start-app.env"))
                .getOrDefault("JAR", "");
        return OwnedProcess.lookup(stateDir.resolve("start-app.pid"), jar);
    }

    private Path devPidFile() {
        return stateDir.resolve("run-dev.pid");
    }

    /** 이 작업 트리의 dev 잠금을 이 프로세스가 끝날 때까지 쥔다. 다른 프로세스가 쥐고 있으면 거짓. */
    private boolean lock() {
        createDirectories(stateDir);
        return HostLocks.holdUntilExit(dev.lockName());
    }

    private static long readPid(Path pidFile) {
        try {
            return Long.parseLong(readTrimmed(pidFile));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** {@link #state()}가 자기 것으로 확인한 핸들을 그대로 끈다(번호로 다시 찾지 않는다). */
    private void stopApp(State state) {
        ProcessHandle handle = appHandle;
        if (state.appRunning() && handle != null) {
            ProcessTree.kill(handle, STOP_GRACE);
        }
        appHandle = null;
        deleteQuietly(appPidFile);
    }

    private int finish(Verdict verdict) {
        PrintStream stream = verdict.exit() == Exit.OK ? out : context.err();
        stream.println(verdict.message());
        return verdict.exit();
    }

    private ServicesSettings servicesSettings() {
        return dev.services()
                .apply(context);
    }

    static boolean hasFrontend(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            return zip.getEntry(FRONTEND_ENTRY) != null;
        } catch (IOException e) {
            return false;
        }
    }

    private static Proc jarProc(Path jar, List<String> args) {
        return Proc.javaJar(jar, args);
    }

    private static int claim(int port) {
        if (!Ports.claim(port)) {
            throw DevToolException.fail("포트 " + port + "을(를) 다른 프로그램이 사용하고 있습니다.\n--app-port를 제외하면 빈 포트를 선택합니다.");
        }
        return port;
    }

    private void waitForHealth(RunningProc app, int port) throws InterruptedException {
        HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/health"))
                .timeout(Duration.ofSeconds(10))
                .build();
        for (int tries = 0; tries < HEALTH_TRIES; tries++) {
            try {
                if (client.send(request, HttpResponse.BodyHandlers.discarding())
                        .statusCode() < 400) {
                    return;
                }
            } catch (IOException e) {
                // 아직 열지 않았다
            }
            if (!app.isAlive()) {
                deleteQuietly(appPidFile);
                printTail(appLog);
                throw DevToolException.fail(new GuideText().line("앱(백엔드)이 시작하지 못했습니다.")
                        .blank()
                        .item("기록", relative(appLog).toString())
                        .toString());
            }
            Thread.sleep(Duration.ofSeconds(1));
        }
        throw DevToolException.fail(new GuideText().line("앱(백엔드)이 " + HEALTH_TRIES + "초 안에 답하지 않았습니다.")
                .blank()
                .item("기록", relative(appLog).toString())
                .item("중지", settings.commands() + " stop")
                .toString());
    }

    private void printTail(Path log) {
        for (String line : RunDev.tail(log, RunDev.LOG_TAIL)) {
            context.err()
                    .println(line);
        }
        context.err()
                .flush();
    }

    private Path relative(Path path) {
        Path root = dev.root();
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

    private static void copy(Path from, Path to) {
        try {
            Files.copy(from, to, StandardCopyOption.REPLACE_EXISTING);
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

    /** 옵션. */
    record Options(boolean noApp, boolean skipBuild, boolean setupLink, @Nullable Integer appPort,
            @Nullable String config) {

        static Options parse(List<String> args, DevAppSettings settings, boolean start) {
            boolean noApp = false;
            boolean skipBuild = false;
            boolean setupLink = false;
            Integer appPort = null;
            String config = null;
            for (int i = 0; i < args.size(); i++) {
                String arg = args.get(i);
                String value = null;
                String name = arg;
                int equals = arg.indexOf('=');
                if (arg.startsWith("--") && equals > 0) {
                    name = arg.substring(0, equals);
                    value = arg.substring(equals + 1);
                }
                switch (name) {
                    case "--no-app" -> {
                        if (!start) {
                            throw DevToolException.usage(settings.usage());
                        }
                        noApp = true;
                    }
                    case "--skip-build" -> skipBuild = true;
                    case "--setup-link" -> setupLink = true;
                    case "--app-port", "--config" -> {
                        if (value == null) {
                            if (i + 1 >= args.size()) {
                                throw DevToolException.usage(settings.usage());
                            }
                            value = args.get(++i);
                        }
                        if (name.equals("--config")) {
                            if (!settings.configs()
                                    .containsKey(value)) {
                                throw DevToolException.usage("모르는 구성: " + value + " (사용할 수 있는 것: " + String.join(", ",
                                        settings.configs()
                                                .keySet())
                                        + ")");
                            }
                            config = value;
                        } else {
                            try {
                                appPort = Integer.parseInt(value);
                            } catch (NumberFormatException e) {
                                throw DevToolException.usage(settings.usage());
                            }
                        }
                    }
                    default -> throw DevToolException.usage(settings.usage());
                }
            }
            if (noApp && (skipBuild || setupLink || config != null)) {
                throw DevToolException.usage("--no-app에는 --app-port만 함께 줄 수 있습니다");
            }
            return new Options(noApp, skipBuild, setupLink, appPort, config);
        }
    }
}
