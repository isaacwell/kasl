package dev.isaacwell.kasl.devtools.site.services;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevImages;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.HostLocks;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Podman;
import dev.isaacwell.kasl.devtools.core.Ports;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Secrets;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 개발 PC용 컨테이너 (루트 없는 Podman). 개발 PC에서는 Quadlet이 아니라 podman run으로 띄운다.
 *
 * <pre>
 *   up              PostgreSQL 18, imaging(imgproxy), 개발용 메일 수신(mailpit)을 띄운다
 *   down [--purge]  컨테이너를 내린다. --purge면 DB 볼륨과 상태 파일도 지운다
 *   status          띄운 컨테이너와 포트({@link #describe}의 항목)
 *   env             앱에 줄 환경 변수 파일의 경로(없으면 실패)
 * </pre>
 *
 * <ul>
 * <li>이미지는 이 도구의 개발 이미지 목록({@code kasl/dev-images.env}, {@link DevImages})의 것을 쓴다(다이제스트 고정. DB와 imaging은 권장 인프라의 운영
 * 이미지와 같은 값). 메일 수신 이미지(mailpit)도 같은 파일의 {@code IMAGE_DEV_MAIL}에 버전과 다이제스트로 고정해 둔다.
 * <li>포트는 고정하지 않는다. 비어 있는 포트를 골라 쓰고 상태 파일에 적는다(같은 PC에서 다른 사이트와 함께 쓴다). DB 15432~, imgproxy 18080~, imaging 원본 18181~,
 * 메일 11025~·18025~. 고른 포트는 PC 전체에 예약한다({@code Ports}). 앱이 나중에 여는 imaging 원본 포트는 imaging 컨테이너가 있는 동안 PC 전체 표시로
 * 남긴다({@link SourcePorts}): 같은 PC에서 함께 띄운 사이트나 검사의 앱끼리 원본 포트가 겹쳐 늦게 뜬 앱이 시작하지 못하는 일을 막는다.
 * <li>이 명령이 만든 컨테이너와 볼륨만 이름으로 다룬다({@link ServicesSettings}). 전체 정리 명령(prune)은 쓰지 않는다.
 * <li>업로드 검사(clamd)는 띄우지 않는다. 개발 환경의 앱은 테스트용 검사기를 쓴다.
 * <li>DB의 개발용 비밀번호는 실행할 때 무작위로 만들어 상태 파일(권한 600, git 제외)에만 둔다.
 * </ul>
 */
public final class Services {

    static final String USAGE = "하위 명령: up | down [--purge] | status | env";

    /** DB 컨테이너 안에서 DB 관리자 비밀번호 파일의 자리. */
    static final String PGPASS = "/run/pgpass";

    private static final int DB_PORT_BASE = 15432;
    private static final int IMAGING_PORT_BASE = 18080;
    private static final int SOURCE_PORT_BASE = 18181;
    private static final int MAIL_SMTP_PORT_BASE = 11025;
    private static final int MAIL_UI_PORT_BASE = 18025;
    private static final int READY_TRIES = 60;

    private final ServicesSettings settings;
    private final Podman podman;
    private final PrintStream out;
    private final PrintStream err;

    Services(ServicesSettings settings, Podman podman, PrintStream out, PrintStream err) {
        this.settings = settings;
        this.podman = podman;
        this.out = out;
        this.err = err;
    }

    /**
     * 인자대로 돌린다. 사이트 저장소({@link ServicesCommand})와 KASL 저장소({@code DevServicesCommand}, kasl-repo-tools)가 함께 쓴다. 도구, 사이트
     * 코드, 하위 명령의 차례로 확인한다. {@code down}은 둘째 인자만 보고 나머지는 무시한다.
     */
    static int main(Context context, List<String> args, Function<Context, ServicesSettings> settingsOf) {
        Podman podman = Podman.require();
        ServicesSettings settings = settingsOf.apply(context);
        Services services = new Services(settings, podman, context.out(), context.err());
        // 이름을 정한 기록은 사이트만 남긴다: KASL 저장소의 이름은 늘 작업 트리 id로 정해져 이어 쓸 옛 이름이 없다
        DevDataNames names = context.workspace()
                .kind() == Workspace.Kind.SITE ? DevDataNames.of(context.root(), settings) : null;
        String command = args.isEmpty() ? "" : args.getFirst();
        String option = args.size() > 1 ? args.get(1) : "";
        switch (command) {
            case "up" -> services.up(names != null && names.begin(settings.names(), context.out()));
            case "down" -> {
                boolean purge = option.equals("--purge");
                services.down(purge);
                if (purge && names != null) {
                    names.purged(settings.names());
                }
            }
            case "status" -> services.status();
            case "env" -> services.env();
            default -> throw DevToolException.fail(USAGE);
        }
        return Exit.OK;
    }

    /**
     * 띄운다.
     *
     * @param renewPasswords
     *            DB 역할(app, migrator)의 비밀번호를 새로 정할지. 상태 파일의 값이 맞는지 알 수 없을 때(여러 작업 트리가 함께 쓰던 DB를 이어 쓸 때)
     */
    void up(boolean renewPasswords) {
        createDirectories(settings.stateDir());

        EnvFile previous = EnvFile.readIfExists(settings.stateFile());
        String dbPassword = previous.getOrDefault("KASL_DEV_DB_SUPERUSER_PASSWORD", "");
        String appPassword = renewPasswords ? "" : previous.getOrDefault("SPRING_DATASOURCE_PASSWORD", "");
        String migratorPassword = previous.getOrDefault("KASL_MIGRATE_PASSWORD", "");
        String sourcePort = previous.getOrDefault("KASL_IMAGING_SOURCEPORT", "");

        // PostgreSQL
        String db = settings.dbContainer();
        if (!podman.running(db)) {
            podman.removeContainers(db);
            if (!podman.volumeExists(settings.dbVolume()) || dbPassword.isEmpty()) {
                // 볼륨이 없거나 비밀번호를 모르면 처음부터 만든다(볼륨은 이 명령이 만든 것만 지운다)
                podman.removeVolumeQuietly(settings.dbVolume());
                podman.createVolume(settings.dbVolume(), Map.of("kasl.dev", settings.names()));
                dbPassword = Secrets.randomHex(24);
                appPassword = "";
                migratorPassword = "";
            }
            FileOps.writePrivate(settings.pgpassFile(), dbPassword);
            String image = imageOf("IMAGE_DB");
            podman.command(dbRunArgs(settings, Ports.freeFrom(DB_PORT_BASE), image))
                    .stdout(Sink.discard())
                    .check();
        }
        waitForDb();

        // 역할과 스키마(부트스트랩 SQL). 한 번만 넣고 개발용 비밀번호를 정한다
        if (appRoleCount().equals("0")) {
            if (Files.isReadable(settings.bootstrapSql())) {
                psql().stdinFile(settings.bootstrapSql())
                        .check();
                appPassword = "";
            } else {
                err.println(new GuideText().line("부트스트랩 SQL이 없어 DB의 역할과 스키마를 만들지 않았습니다.")
                        .item("없는 파일", settings.bootstrapSql()
                                .toString())
                        .text("파일을 만든 뒤 개발용 컨테이너를 다시 실행하세요(start --no-app).")
                        .text("사이트에서는 아래 명령으로 만듭니다.")
                        .command("./gradlew extractBootstrapSql"));
            }
        }
        if (appRoleCount().equals("1") && appPassword.isEmpty()) {
            appPassword = Secrets.randomHex(24);
            migratorPassword = Secrets.randomHex(24);
            // 값은 영문 소문자와 숫자뿐이라 따옴표 처리가 필요 없다. 표준 입력으로 넘겨 명령줄에 남기지 않는다
            psql().stdin("ALTER ROLE app PASSWORD '" + appPassword + "';\nALTER ROLE migrator PASSWORD '"
                    + migratorPassword + "';\n")
                    .label("psql: ALTER ROLE app, migrator PASSWORD …")
                    .check();
        }

        // imaging: 운영과 같은 격리 옵션. 원본은 PC에서 뜬 앱의 전용 포트로 가지러 온다.
        // 루트 없는 Podman의 host.containers.internal은 링크 로컬 주소라 그 출처를 허용해야 한다
        // 원본 포트는 imaging을 띄울 때 정하지만 앱이 뜰 때에야 열린다: 그사이 다른 사이트·검사(다른 작업 트리 포함)가 같은 포트를 고르지 않게
        // PC 전체 표시를 남긴다(SourcePorts). 표시는 그 imaging 컨테이너가 있는 동안 유효하다
        String imaging = settings.imagingContainer();
        String previousSourcePort = sourcePort;
        sourcePort = HostLocks.call(SourcePorts.LOCK, () -> {
            SourcePorts claims = new SourcePorts(HostLocks.dir()
                    .resolve(SourcePorts.LOCK), podman::exists);
            if (podman.running(imaging) && !previousSourcePort.isEmpty()) {
                claims.mark(Integer.parseInt(previousSourcePort), imaging);
                return previousSourcePort;
            }
            podman.removeContainers(imaging);
            String port = Integer.toString(claims.claim(SOURCE_PORT_BASE, imaging));
            String image = imageOf("IMAGE_IMAGING");
            podman.command(imagingRunArgs(settings, Ports.freeFrom(IMAGING_PORT_BASE), port, image))
                    .stdout(Sink.discard())
                    .check();
            return port;
        });

        // 개발용 메일 수신: 앱이 SMTP로 보낸 메일을 받아 화면으로 보인다. 받은 메일은 컨테이너의 메모리에만 있다
        String mail = settings.mailContainer();
        if (!podman.running(mail)) {
            String mailImage = settings.mailImage();
            if (mailImage == null) {
                mailImage = imageOf("IMAGE_DEV_MAIL");
            }
            if (!mailImage.contains("@sha256:")) {
                throw DevToolException.fail("이메일 수신 이미지는 다이제스트까지 지정해야 합니다: " + mailImage);
            }
            podman.removeContainers(mail);
            int smtp = Ports.freeFrom(MAIL_SMTP_PORT_BASE);
            int ui = Ports.freeFrom(MAIL_UI_PORT_BASE);
            podman.command(mailRunArgs(settings, smtp, ui, mailImage))
                    .stdout(Sink.discard())
                    .check();
        }

        // 상태 파일: 앱에 그대로 줄 수 있는 환경 변수
        StateFile.MailPorts mailPorts = new StateFile.MailPorts(podman.hostPort(mail, "1025/tcp"),
                podman.hostPort(mail, "8025/tcp"));
        StateFile state = new StateFile(settings.site(), podman.hostPort(db, "5432/tcp"), appPassword, migratorPassword,
                podman.hostPort(imaging, "8080/tcp"), sourcePort, mailPorts, dbPassword);
        EnvFile.writePrivate(settings.stateFile(), state.lines());
    }

    void down(boolean purge) {
        podman.removeContainers(10, settings.dbContainer(), settings.imagingContainer(), settings.mailContainer());
        if (purge) {
            podman.removeVolumeQuietly(settings.dbVolume());
            deleteQuietly(settings.stateFile());
            deleteQuietly(settings.pgpassFile());
        }
    }

    void status() {
        GuideText guide = new GuideText();
        describe(guide);
        out.println(guide);
    }

    /** 개발용 컨테이너마다 이름, 컨테이너 안의 포트, 이 PC의 주소를 항목으로 더한다. */
    void describe(GuideText guide) {
        describe(guide, "데이터베이스", settings.dbContainer());
        describe(guide, "이미지 변환", settings.imagingContainer());
        describe(guide, "이메일 수신", settings.mailContainer());
    }

    private void describe(GuideText guide, String label, String container) {
        describe(guide, label, container, podman.running(container) ? podman.ports(container) : null);
    }

    /**
     * 컨테이너 하나의 항목. 포트가 여럿이면 줄을 나눈다.
     *
     * @param ports
     *            {@code podman port}의 줄들(예: {@code 5432/tcp -> 127.0.0.1:15432}). 실행하지 않았으면 null
     */
    static void describe(GuideText guide, String label, String container, @Nullable List<String> ports) {
        if (ports == null) {
            guide.item(label, "실행하지 않음");
            return;
        }
        guide.item(label, container);
        for (String port : ports) {
            guide.item("", port);
        }
    }

    /** 이메일 수신이 실행 중이면 받은 이메일을 보는 주소, 아니면 null. */
    @Nullable
    String mailUrl() {
        String mail = settings.mailContainer();
        return podman.running(mail) ? "http://localhost:" + podman.hostPort(mail, "8025/tcp") + "/" : null;
    }

    /**
     * 그 아이디의 관리자가 패스키를 등록해 이미 로그인할 수 있는지. DB가 실행 중이 아니거나 스키마가 아직 없어 묻지 못하면 {@code false}다.
     */
    boolean adminReady(String username) {
        if (!podman.running(settings.dbContainer())) {
            return false;
        }
        // 아이디를 SQL에 이어 붙이지 않는다. psql의 변수는 --command에서 풀리지 않아 표준 입력으로 준다
        ProcResult result = psql("--tuples-only", "--no-align", "--set", "admin=" + username)
                .stdin("""
                        SELECT count(*) FROM kasl.admin_credential c
                          JOIN kasl.admin_user u ON u.id = c.admin_user_id
                         WHERE u.username = :'admin' AND u.status = 'ACTIVE' AND c.suspended_at IS NULL;
                        """)
                .capture()
                .stderr(Sink.discard())
                .run();
        return result.ok() && !result.out()
                .equals("0");
    }

    void env() {
        if (!Files.isReadable(settings.stateFile())) {
            throw DevToolException.fail("상태 파일이 없습니다. 개발용 컨테이너를 먼저 실행하세요(start --no-app)");
        }
        out.println(settings.stateFile());
    }

    private String imageOf(String key) {
        return Podman.imageByDigest(DevImages.load(settings.imagesEnv())
                .require(key));
    }

    private void waitForDb() {
        String db = settings.dbContainer();
        int tries = 0;
        while (!dbReady()) {
            tries++;
            if (tries >= READY_TRIES) {
                throw DevToolException.fail("PostgreSQL이 시작되지 않았습니다: podman logs " + db);
            }
            if (!podman.exec(db, "true")
                    .quiet()
                    .run()
                    .ok()) {
                throw DevToolException.fail("PostgreSQL 컨테이너가 종료되었습니다: podman logs " + db);
            }
            sleep(Duration.ofSeconds(1));
        }
    }

    /**
     * 공식 이미지는 처음 뜰 때 초기화용 임시 서버를 유닉스 소켓에서만 띄웠다가 내리고 진짜 서버를 다시 띄운다. 소켓만 보면 임시 서버를 준비된 것으로 보고, 그 뒤의 부트스트랩이 내려가는 서버에 붙어
     * 실패한다(느린 에뮬레이션에서 드러났다). 그래서 TCP(127.0.0.1)로 묻는다: 임시 서버는 TCP를 듣지 않는다.
     */
    private boolean dbReady() {
        boolean ready = podman.exec(settings.dbContainer(), "pg_isready", "--quiet", "--host=127.0.0.1",
                "--username=postgres", "--dbname=" + settings.site())
                .stderr(Sink.discard())
                .run()
                .ok();
        return ready && psql("--command", "SELECT 1").quiet()
                .run()
                .ok();
    }

    /**
     * {@code SELECT count(*) FROM pg_roles WHERE rolname = 'app'}의 결과. 묻지 못하면 실패로 멈춘다: 빈 값으로 넘어가면 역할과 비밀번호를 만들지 않은 채 상태
     * 파일을 쓰고 성공으로 끝나, 앱이 나중에 비밀번호가 없다며 실패한다.
     */
    private String appRoleCount() {
        ProcResult result = psql("--tuples-only", "--no-align", "--command",
                "SELECT count(*) FROM pg_roles WHERE rolname = 'app'").capture()
                .run();
        if (!result.ok()) {
            throw DevToolException.fail("PostgreSQL에 역할을 묻지 못했습니다: podman logs " + settings.dbContainer());
        }
        return result.out();
    }

    /**
     * 컨테이너를 이 기기의 CPU 아키텍처로 띄운다. 같은 다이제스트(여러 아키텍처 목록)의 다른 아키텍처 이미지가 로컬에 있으면(예: x86_64용 이미지를 빌드하며 받은 것) Podman은 경고만 내고
     * 그것을 에뮬레이션으로 띄운다. 아키텍처를 밝히면 맞는 이미지를 쓰거나 받는다.
     */
    static String hostArch() {
        return Os.containerArch();
    }

    private Proc psql(String... extra) {
        List<String> args = new ArrayList<>(List.of("psql", "--username=postgres", "--dbname=" + settings.site(),
                "--no-psqlrc", "--quiet", "--set", "ON_ERROR_STOP=1"));
        args.addAll(List.of(extra));
        return podman.execInteractive(settings.dbContainer(), args.toArray(String[]::new));
    }

    static List<String> dbRunArgs(ServicesSettings settings, int hostPort, String image) {
        return List.of("run", "--detach", "--arch", hostArch(), "--name", settings.dbContainer(), "--label",
                settings.label(), "--publish",
                "127.0.0.1:" + hostPort + ":5432", "--volume", settings.dbVolume() + ":/var/lib/postgresql", "--volume",
                settings.pgpassFile() + ":" + PGPASS + ":ro,Z", "--env", "POSTGRES_DB=" + settings.site(), "--env",
                "POSTGRES_PASSWORD_FILE=" + PGPASS, "--env",
                "POSTGRES_INITDB_ARGS=--encoding=UTF8 --locale-provider=builtin --locale=C.UTF-8", image);
    }

    static List<String> imagingRunArgs(ServicesSettings settings, int hostPort, String sourcePort, String image) {
        return List.of("run", "--detach", "--arch", hostArch(), "--name", settings.imagingContainer(), "--label",
                settings.label(),
                "--publish", "127.0.0.1:" + hostPort + ":8080", "--user", "999:999", "--read-only", "--cap-drop", "all",
                "--security-opt", "no-new-privileges", "--memory", "256m", "--pids-limit", "128", "--tmpfs",
                "/tmp:rw,noexec,nosuid,nodev,size=16m", "--add-host", "host.containers.internal:host-gateway", "--env",
                "IMGPROXY_BIND=:8080", "--env",
                "IMGPROXY_ALLOWED_SOURCES=http://host.containers.internal:" + sourcePort + "/src/", "--env",
                "IMGPROXY_ALLOW_LINK_LOCAL_SOURCE_ADDRESSES=true", "--env", "IMGPROXY_MAX_REDIRECTS=0", "--env",
                "IMGPROXY_MAX_SRC_RESOLUTION=50", "--env", "IMGPROXY_WORKERS=1", "--env", "IMGPROXY_TIMEOUT=30",
                "--env",
                "IMGPROXY_DOWNLOAD_TIMEOUT=10", "--env", "IMGPROXY_QUALITY=82", "--env",
                "IMGPROXY_JPEG_PROGRESSIVE=true",
                "--env", "IMGPROXY_KEEP_COPYRIGHT=false", image);
    }

    static List<String> mailRunArgs(ServicesSettings settings, int smtpPort, int uiPort, String image) {
        return List.of("run", "--detach", "--arch", hostArch(), "--name", settings.mailContainer(), "--label",
                settings.label(), "--publish",
                "127.0.0.1:" + smtpPort + ":1025", "--publish", "127.0.0.1:" + uiPort + ":8025", "--read-only",
                "--cap-drop", "all", "--security-opt", "no-new-privileges", "--memory", "256m", "--tmpfs",
                "/tmp:rw,noexec,nosuid,nodev,size=64m", image);
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            // 지우지 못해도 넘어간다
        }
    }

    private static void createDirectories(Path dir) {
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            throw DevToolException.fail("기다리는 중에 중단되었습니다");
        }
    }
}
