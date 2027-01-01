package dev.isaacwell.kasl.repotools.checkupgrade;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.math.BigInteger;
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
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.newsite.text.GuideText;
import dev.isaacwell.kasl.repotools.ReleaseVersions;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Podman;
import dev.isaacwell.kasl.devtools.core.OwnedProcess;
import dev.isaacwell.kasl.devtools.core.Ports;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.RunningProc;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.repotools.CheckoutId;
import dev.isaacwell.kasl.repotools.DevServicesCommand;

/**
 * {@code test upgrade} — 업그레이드 테스트. 이전 릴리스의 스키마와 견본 데이터가 있는 DB에 지금 버전의 migrate를 돌리고 앱이 뜨는지 본다.
 *
 * <pre>
 *   ./kasl-repo test upgrade      기준선마다: 복원 → 지금 버전의 migrate → 앱 기동 → 핵심 조회 확인
 * </pre>
 *
 * <p>
 * 기준선({@code scripts/upgrade/baselines/*.sql})은 릴리스한 시점의 스키마와 견본 데이터({@code scripts/upgrade/seed.sql})를 담은 pg_dump의 텍스트
 * 파일이다. 릴리스할 때 {@code ./kasl-repo release freeze <버전>}이 만들고({@link #makeBaseline}) 사람이
 * 커밋한다({@code scripts/upgrade/README.md}).
 *
 * <p>
 * <b>릴리스된 기준선이 아직 없으면</b>(첫 릴리스 전) 지금 스키마로 임시 기준선을 만들어 같은 절차를 돈다. 새로 적용되는 변경이 없어 업그레이드를 검사한 것은 아니고, 덤프·복원·migrate·기동·
 * 조회의 절차와 견본 데이터가 지금 스키마에 맞는지만 확인된다. 그래서 {@code SKIPPED: …} 줄을 낸다({@code ./kasl-repo check all}이 건너뛴 검사로 적는다).
 *
 * <p>
 * 기준선 하나를 확인하는 순서: ① 개발용 컨테이너를 새로 띄운다(PostgreSQL 18, 부트스트랩 SQL까지) ② 기준선을 복원한다 ③ 테이블마다 행 수를 적어 둔다 ④ 지금 버전의 실행 jar로
 * {@code --kasl.mode=migrate}(점검 표시가 있는 파일도 허용) ⑤ 새로 적용된 변경의 수를 센다 ⑥ 남아 있는 테이블에서 행이 줄지 않았는지 본다(일부러 지우는 변경이면
 * {@code scripts/upgrade/row-loss-allowed.txt}에 테이블을 적는다) ⑦ 앱을 띄워(개발 환경) /health, 견본 게시물의 공개 API와 서버가 만든 HTML, 게시판의
 * HTML, 리다이렉트, sitemap을 본다.
 *
 * <ul>
 * <li>시작할 때 이전 실행이 남긴 것(중단·강제 종료로 남은 앱, 컨테이너, 볼륨, 업로드)을 먼저 치운다. 끝날 때(실패·중단 포함)도 치운다. 정리만 하는 명령은 따로 없다.
 * <li>이 명령이 만든 것만 지운다: 컨테이너 {@code demoupg-<작업 트리 id>-dev-db}·{@code demoupg-<작업 트리 id>-dev-imaging}, 볼륨
 * {@code demoupg-<작업 트리 id>-dev-db-data}, {@code build/check-upgrade/} 아래의 파일, 여기서 띄운 앱 프로세스. 포트는 비어 있는 것을
 * 고른다(18600부터).
 * <li>동시 실행: 작업 트리 id({@link CheckoutId})를 이름에 붙여 다른 작업 트리의 test upgrade와 겹치지 않는다. 같은 작업 트리에서는 잠금으로 하나씩만 돈다(겹치면 멈춘다).
 * <li>사이트의 스키마 변경(데모 사이트)도 함께 돈다. 고객 사이트의 업그레이드(./kasl upgrade)는 여기서 보지 않는다.
 * <li>실행 jar는 {@code examples/demo-site/backend/build/libs/demo-site-<버전>.jar}다. 버전은 루트 {@code gradle.properties}의
 * {@code version}이다.
 * <li>개발용 컨테이너는 같은 프로세스에서 {@link DevServicesCommand}를 불러 띄운다({@code KASL_DEV_SITE=demoupg},
 * {@code KASL_DEV_STATE_DIR=build/check-upgrade}).
 * </ul>
 *
 * <p>
 * 환경 변수: {@code KASL_UPGRADE_SKIP_BUILD=1}이면 실행 jar를 다시 만들지 않는다(이미 만든 것을 쓴다).
 */
public final class CheckUpgradeCommand implements Command {

    static final String SITE = "demoupg";

    static final String USAGE = "사용법: ./kasl-repo test upgrade\n  앞 실행이 남긴 것을 치우고, 기준선마다 복원 → migrate → 앱 시작 → 조회를 확인한 뒤 실행한 것을 중지합니다.";

    private static final Pattern COUNT = Pattern.compile("^[0-9]+$");
    private static final int APP_PORT_BASE = 18600;
    // 견본 데이터의 값. scripts/upgrade/seed.sql이 넣는 값과 같아야 한다
    private static final String SEED_POST_TITLE = "업그레이드 기준 글";
    private static final String SEED_BOARD_SLUG = "notice";
    private static final String SEED_BOARD_POST_TITLE = "업그레이드 기준 게시글";
    private static final String SEED_REDIRECT = "/upgrade-old-path";

    @Override
    public String name() {
        return "test upgrade";
    }

    @Override
    public String summary() {
        return "업그레이드 테스트(기준선 복원 → migrate → 앱 시작)를 실행합니다";
    }

    @Override
    public String usage() {
        return USAGE;
    }

    @Override
    public Section section() {
        return Section.BUILD_TEST;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.KASL);
    }

    @Override
    public int run(Context context, List<String> args) throws Exception {
        if (!args.isEmpty()) {
            throw DevToolException.usage(USAGE);
        }
        Upgrade upgrade = start(context);
        upgrade.runAll();
        return Exit.OK;
    }

    /**
     * 릴리스할 때({@code release freeze}): 지금 스키마와 견본 데이터로 {@code scripts/upgrade/baselines/<버전>.sql}을 만든다. 이미 있으면 멈춘다(릴리스된
     * 기준선은 고치지 않는다).
     *
     * @param version
     *            릴리스 버전(세 자리, 예: 0.1.0)
     */
    public static void makeBaseline(Context context, String version) throws IOException {
        if (Files.exists(baseline(context.root(), version))) {
            throw DevToolException.fail("이미 있습니다: " + baseline(context.root(), version) + " (릴리스된 기준선은 고치지 마세요)");
        }
        start(context).makeBaseline(version);
    }

    /** 릴리스 버전의 기준선 파일. */
    public static Path baseline(Path root, String version) {
        return root.resolve("scripts/upgrade/baselines")
                .resolve(version + ".sql");
    }

    /** 잠금을 잡고 상태 폴더를 만든다. */
    private static Upgrade start(Context context) throws IOException {
        // 같은 작업 트리의 다른 test upgrade(check all이 돌리는 것 포함)와 컨테이너·상태 폴더가 같으므로 동시에 돌지 않게 한다
        CheckoutId.lockOrFail("test-upgrade", "test upgrade", context.root());
        Upgrade upgrade = new Upgrade(context);
        Files.createDirectories(upgrade.stateDir);
        return upgrade;
    }

    /** 이 작업 트리의 DB 컨테이너 {@code demoupg-<작업 트리 id>-dev-db}(dev-services가 같은 이름으로 띄운다). */
    static String dbContainer(Path root) {
        return CheckoutId.names(SITE, root) + "-dev-db";
    }

    /** psql 조회 하나. 실패하면 null, 성공하면 끝의 줄바꿈을 뗀 출력. */
    @FunctionalInterface
    interface Query {
        @Nullable
        String run(String sql);
    }

    /**
     * KASL과 사이트의 스키마 네 개에 있는 테이블마다 {@code "<테이블> <행 수>"}. 조회가 하나라도 실패하거나 숫자가 아닌 값이 오면 null이다: 실패한 테이블을 빼고 넘기면
     * {@link #lostRows}가 일부러 지운 테이블로 읽는다.
     */
    static @Nullable List<String> rowCounts(Query query, PrintStream err) {
        String tables = query
                .run("""
                        SELECT quote_ident(schemaname) || '.' || quote_ident(tablename) FROM pg_catalog.pg_tables
                         WHERE schemaname IN ('kasl', 'kasl_audit', 'site', 'kasl_retained') ORDER BY 1
                        """);
        if (tables == null) {
            return null;
        }
        if (tables.isEmpty()) {
            err.println("테이블이 하나도 없습니다");
            return null;
        }
        List<String> result = new ArrayList<>();
        for (String table : tables.split("\n", -1)) {
            if (table.isEmpty()) {
                continue;
            }
            String count = query.run("SELECT count(*) FROM " + table);
            if (count == null) {
                err.println("행 수를 세지 못했습니다: " + table);
                return null;
            }
            if (!COUNT.matcher(count)
                    .matches()) {
                err.println("행 수가 수가 아닙니다: " + table + " (" + count + ")");
                return null;
            }
            result.add(table + " " + count);
        }
        return result;
    }

    /** 적용된 스키마 변경의 수(이력 테이블 전부). 조회가 실패하면 null. */
    static @Nullable Long appliedMigrations(Query query, PrintStream err) {
        String tables = query
                .run("""
                        SELECT quote_ident(schemaname) || '.' || quote_ident(tablename) FROM pg_catalog.pg_tables
                         WHERE schemaname IN ('kasl', 'site') AND (tablename LIKE 'schema\\_history%'
                            OR tablename = 'flyway_schema_history') ORDER BY 1
                        """);
        if (tables == null) {
            return null;
        }
        if (tables.isEmpty()) {
            err.println("스키마 변경 이력 테이블이 없습니다");
            return null;
        }
        long total = 0;
        for (String table : tables.split("\n", -1)) {
            if (table.isEmpty()) {
                continue;
            }
            String count = query.run("SELECT count(*) FROM " + table + " WHERE success");
            if (count == null || !COUNT.matcher(count)
                    .matches()) {
                return null;
            }
            total += Long.parseLong(count);
        }
        return total;
    }

    /** {@code "<테이블> <수>"} 줄에서 행이 줄어든 테이블. 없어진 테이블은 따로 알린다(일부러 지운 것이다). */
    static List<String> lostRows(List<String> before, List<String> after, List<String> allowedLoss, PrintStream out) {
        Map<String, Long> now = new LinkedHashMap<>();
        for (String line : after) {
            String[] parts = line.split(" ", 2);
            now.putIfAbsent(parts[0], Long.parseLong(parts[1]));
        }
        List<String> lost = new ArrayList<>();
        for (String line : before) {
            String[] parts = line.split(" ", 2);
            String table = parts[0];
            long count = Long.parseLong(parts[1]);
            Long current = now.get(table);
            // 없어진 테이블은 스키마 변경이 일부러 지운 것이다(expand-contract의 마지막 단계). 조회 실패는 rowCounts가 이미 걸렀다
            if (current == null) {
                out.println("없어진 테이블: " + table + " (행 " + count + "개)");
                continue;
            }
            if (current < count && !allowedLoss.contains(table)) {
                out.println("행이 줄었습니다: " + table + " " + count + " → " + current);
                lost.add(table);
            }
        }
        return lost;
    }

    /** 파일 이름을 {@code sort -V}처럼 비교한다: 숫자 부분은 수로, 나머지는 문자열로. */
    static final Comparator<String> VERSION_ORDER = CheckUpgradeCommand::compareVersions;

    private static final Pattern FILE_SUFFIX = Pattern.compile("(\\.[A-Za-z~][A-Za-z0-9~]*)*$");
    private static final Pattern VERSION_PART = Pattern.compile("\\d+|\\D+");

    /** GNU {@code sort -V}처럼 끝의 확장자({@code .sql})를 떼고 비교한 뒤, 같으면 확장자까지 비교한다. */
    private static int compareVersions(String a, String b) {
        int result = compareParts(FILE_SUFFIX.matcher(a)
                .replaceFirst(""),
                FILE_SUFFIX.matcher(b)
                        .replaceFirst(""));
        return result != 0 ? result : compareParts(a, b);
    }

    private static int compareParts(String a, String b) {
        Matcher left = VERSION_PART.matcher(a);
        Matcher right = VERSION_PART.matcher(b);
        while (true) {
            boolean hasLeft = left.find();
            boolean hasRight = right.find();
            if (!hasLeft || !hasRight) {
                return Boolean.compare(hasLeft, hasRight);
            }
            String x = left.group();
            String y = right.group();
            boolean numbers = Character.isDigit(x.charAt(0)) && Character.isDigit(y.charAt(0));
            int result = numbers ? new BigInteger(x).compareTo(new BigInteger(y)) : x.compareTo(y);
            if (result != 0) {
                return result;
            }
        }
    }

    /** 실행 jar의 경로. 버전은 루트 {@code gradle.properties}의 {@code version}. */
    static Path demoJar(Path root) {
        String version = EnvFile.readIfExists(root.resolve("gradle.properties"))
                .getOrDefault("version", "")
                .strip();
        if (version.isEmpty()) {
            throw DevToolException.fail("버전을 알 수 없습니다: " + root.resolve("gradle.properties") + "에 version이 없습니다");
        }
        return root.resolve("examples/demo-site/backend/build/libs/demo-site-" + version + ".jar");
    }

    /** 한 번의 실행에서 쓰는 경로와 상태. */
    static final class Upgrade {

        private final Context context;
        private final Path root;
        final Path stateDir;
        private final Path appLog;
        private final Path pidFile;
        private final Path baselines;
        private final Path seed;
        private final Path allowedLoss;
        private final String db;
        private final PrintStream out;

        /** 앱을 끌 때 TERM 뒤 KILL까지 기다리는 시간. */
        private static final Duration APP_STOP_GRACE = Duration.ofSeconds(30);
        private @Nullable RunningProc app;
        private @Nullable Path jarPath;

        Upgrade(Context context) {
            this.context = context;
            this.root = context.root();
            this.db = dbContainer(root);
            this.stateDir = context.workspace()
                    .buildDir()
                    .resolve("check-upgrade");
            this.appLog = stateDir.resolve("app.log");
            this.pidFile = stateDir.resolve("app.pid");
            this.baselines = root.resolve("scripts/upgrade/baselines");
            this.seed = root.resolve("scripts/upgrade/seed.sql");
            this.allowedLoss = root.resolve("scripts/upgrade/row-loss-allowed.txt");
            this.out = context.out();
        }

        private Path jar() {
            if (jarPath == null) {
                jarPath = demoJar(root);
            }
            return jarPath;
        }

        void needTools() {
            Podman.require();
            Tools.require("java");
        }

        void runAll() {
            needTools();
            cleanLeftovers();
            context.cleanups()
                    .register("test upgrade 정리", this::down);
            build();
            List<Path> dumps = listBaselines();
            if (dumps.isEmpty()) {
                out.println(GuideText.fold("릴리스된 기준선이 없습니다(첫 릴리스 전): 지금 스키마로 기준선을 만들어 절차만 확인합니다(변경 없음)"));
                out.println("SKIPPED: 업그레이드: 릴리스된 기준선(scripts/upgrade/baselines/*.sql)이 없어 지금 스키마를 기준선으로 절차만 확인했습니다"
                        + "(이전 버전에서의 업그레이드는 검사하지 않았습니다)");
                out.flush();
                Path self = stateDir.resolve("self.sql");
                makeDump(self);
                checkBaseline("self", self);
            } else {
                for (Path dump : dumps) {
                    String name = dump.getFileName()
                            .toString();
                    checkBaseline(name.substring(0, name.length() - ".sql".length()), dump);
                }
            }
            out.println("업그레이드 테스트 통과");
        }

        void makeBaseline(String version) {
            if (!ReleaseVersions.valid(version)) {
                throw DevToolException.usage("버전 번호의 형식이 아닙니다(세 자리, 예: 0.1.0): " + version);
            }
            Path target = baselines.resolve(version + ".sql");
            if (Files.exists(target)) {
                throw DevToolException.fail("이미 있습니다: " + target + " (릴리스된 기준선은 고치지 마세요)");
            }
            needTools();
            cleanLeftovers();
            context.cleanups()
                    .register("test upgrade 정리", this::down);
            build();
            createDirectories(baselines);
            makeDump(target);
            out.println(GuideText.fold("기준선을 만들었습니다: scripts/upgrade/baselines/" + version
                    + ".sql (scripts/migrations-released.txt와 함께 커밋하세요)"));
        }

        private List<Path> listBaselines() {
            if (!Files.isDirectory(baselines)) {
                return List.of();
            }
            try (Stream<Path> files = Files.list(baselines)) {
                return files.filter(path -> path.getFileName()
                        .toString()
                        .endsWith(".sql"))
                        .sorted(Comparator.comparing(Path::toString, VERSION_ORDER))
                        .toList();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        private void build() {
            Path jar = jar();
            if (context.flag("KASL_UPGRADE_SKIP_BUILD")) {
                if (!Files.isReadable(jar)) {
                    throw DevToolException.fail("jar가 없습니다: " + jar);
                }
                return;
            }
            out.println("실행 jar 만들기…");
            out.flush();
            Path log = stateDir.resolve("bootjar.log");
            ProcResult result = Proc.of(Tools.gradlew(root)
                    .toString(), "--no-daemon", "--quiet", ":demo-site:bootJar")
                    .dir(root)
                    .stdout(Sink.file(log))
                    .mergeStderr()
                    .run();
            if (!result.ok()) {
                throw DevToolException.fail("bootJar 실패: " + log);
            }
        }

        /** 이전 실행이 강제로 끝나 남긴 앱·컨테이너·볼륨·업로드를 치운다. 남은 앱이 있었으면 알린다. */
        private void cleanLeftovers() {
            if (appPid().isPresent()) {
                out.println("앞 실행이 남긴 앱을 중지합니다");
            }
            out.flush();
            down();
        }

        /** 이 명령이 띄운 것을 내린다. 실패해도 멈추지 않는다. */
        void down() {
            stopApp();
            FileOps.deleteRecursively(stateDir.resolve("uploads"));
            devServices(null, "down", "--purge");
        }

        /**
         * 개발용 컨테이너({@link DevServicesCommand})를 같은 프로세스에서 사이트 코드와 상태 폴더만 바꿔 부른다. 출력은 {@code log}에 쓰고, 없으면 버린다.
         *
         * @return 성공했는가
         */
        private boolean devServices(@Nullable Path log, String... args) {
            Map<String, String> env = new LinkedHashMap<>(context.env());
            env.put("KASL_DEV_ROOT", root.toString());
            env.put("KASL_DEV_SITE", SITE);
            env.put("KASL_DEV_STATE_DIR", stateDir.toString());
            try (PrintStream stream = log == null
                    ? new PrintStream(OutputStream.nullOutputStream(), true, StandardCharsets.UTF_8)
                    : new PrintStream(Files.newOutputStream(log), true, StandardCharsets.UTF_8)) {
                Context own = new Context(context.workspace(), context.cwd(), env, stream, stream, context.cleanups());
                try {
                    return new DevServicesCommand().run(own, List.of(args)) == Exit.OK;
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

        /** 빈 DB(부트스트랩 SQL까지)를 새로 띄운다. */
        private void freshDb() {
            down();
            Path log = stateDir.resolve("dev-services.log");
            if (!devServices(log, "up")) {
                throw DevToolException.fail("개발용 컨테이너를 실행하지 못했습니다: " + log);
            }
        }

        private Proc psql(String... args) {
            List<String> command = new ArrayList<>(
                    List.of("exec", "-i", db, "psql", "--username=postgres", "--dbname=" + SITE,
                            "--no-psqlrc", "--quiet", "--set", "ON_ERROR_STOP=1"));
            command.addAll(List.of(args));
            return Podman.using("podman")
                    .command(command);
        }

        private @Nullable String query(String sql) {
            ProcResult result = psql("--tuples-only", "--no-align", "--command", sql).capture()
                    .run();
            return result.ok() ? result.out() : null;
        }

        /** 상태 파일의 값(DB 접속 정보, imaging 주소)을 환경 변수로 주어 실행 jar를 돌리는 명령. */
        private Proc jarProc(String... args) {
            Map<String, String> env = new LinkedHashMap<>();
            Path stateFile = stateDir.resolve(SITE + ".env");
            try {
                for (String line : Files.readAllLines(stateFile, StandardCharsets.UTF_8)) {
                    Matcher matcher = Pattern.compile("^([A-Z0-9_]+)=(.*)$")
                            .matcher(line);
                    if (matcher.matches()) {
                        env.put(matcher.group(1), matcher.group(2));
                    }
                }
            } catch (IOException e) {
                throw DevToolException.fail("상태 파일을 읽지 못했습니다: " + stateFile);
            }
            env.put("KASL_SITE_CODE", SITE);
            env.put("KASL_FILES_DIR", stateDir.resolve("uploads")
                    .toString());
            return Proc.javaJar(jar(), List.of(args))
                    .env(env);
        }

        private void migrate(String name) {
            Path log = stateDir.resolve("migrate-" + name + ".log");
            // 업그레이드 안내대로 점검 모드의 배포와 같게 실행한다. 점검 표시가 있는 파일도 적용한다
            if (!jarProc("--kasl.mode=migrate", "--kasl.migrate.allow-maintenance=true").stdout(Sink.file(log))
                    .mergeStderr()
                    .run()
                    .ok()) {
                throw DevToolException.fail("migrate 실패: " + log + "\n" + lastLines(log));
            }
        }

        /** CI는 이 폴더를 첨부하지 않으므로 원인을 출력에 남긴다. */
        private static String lastLines(Path log) {
            try (Stream<String> lines = Files.lines(log)) {
                List<String> all = lines.toList();
                return String.join("\n", all.subList(Math.max(0, all.size() - 40), all.size()));
            } catch (IOException e) {
                return "기록을 읽지 못했습니다: " + e.getMessage();
            }
        }

        private void startApp(int port) {
            createDirectories(stateDir.resolve("uploads"));
            if (OwnedProcess.lookup(pidFile, jar().toString())
                    .match() == OwnedProcess.Match.UNPROVEN) {
                throw DevToolException.fail(OwnedProcess.unprovenNotice(pidFile, OwnedProcess.recordedPid(pidFile)));
            }
            RunningProc started = jarProc("--server.port=" + port, "--server.address=127.0.0.1",
                    "--kasl.site.base-url=http://localhost:" + port).stdout(Sink.file(appLog))
                    .mergeStderr()
                    .stopGrace(APP_STOP_GRACE)
                    .start();
            app = started;
            OwnedProcess.record(pidFile, started.handle());
            URI health = URI.create("http://127.0.0.1:" + port + "/health");
            int tries = 0;
            while (!healthy(health)) {
                tries++;
                if (tries >= 3 && !started.isAlive()) {
                    throw DevToolException.fail("앱이 시작하지 못했습니다: " + appLog);
                }
                if (tries >= 120) {
                    throw DevToolException.fail("앱이 준비되지 않았습니다: " + appLog);
                }
                sleep(Duration.ofSeconds(1));
            }
        }

        /** pid 파일의 프로세스가 살아 있고 이 도구가 띄운 앱이면 그 핸들(시작 시각으로 확인). */
        Optional<ProcessHandle> appPid() {
            return OwnedProcess.find(pidFile, jar().toString());
        }

        /**
         * 이 실행이 띄운 앱은 핸들로 끄고 pid 파일을 지운다. 띄운 앱이 없으면 이전 실행이 남긴 앱을 pid 파일로 찾아 끈다. 그 프로세스가 이 도구의 앱인지 확인하지 못하면 끄지 않고, pid
         * 파일도 남긴 채 알린다.
         */
        private void stopApp() {
            RunningProc running = app;
            if (running != null) {
                running.stop(APP_STOP_GRACE);
                app = null;
                OwnedProcess.delete(pidFile);
                return;
            }
            OwnedProcess.Lookup found = OwnedProcess.stop(pidFile, jar().toString(), APP_STOP_GRACE);
            if (found.match() == OwnedProcess.Match.UNPROVEN) {
                out.println(OwnedProcess.unprovenNotice(pidFile, found.pid()));
            }
        }

        /** 지금 스키마와 견본 데이터로 기준선 덤프를 만든다. */
        private void makeDump(Path target) {
            freshDb();
            migrate("baseline");
            // 앱을 한 번 띄워 첫 기동 때 생기는 행(고정 역할, 첫 관리자 설정 등)까지 기준선에 담는다
            startApp(Ports.freeFrom(APP_PORT_BASE));
            stopApp();
            out.flush();
            if (!psql().stdinFile(seed)
                    .run()
                    .ok()) {
                throw DevToolException.fail("견본 데이터를 넣지 못했습니다(스키마가 바뀌었으면 scripts/upgrade/seed.sql을 맞추세요)");
            }
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            if (!Podman.using("podman")
                    .exec(db, "pg_dump", "--username=postgres", "--dbname=" + SITE, "--schema=kasl",
                            "--schema=kasl_audit",
                            "--schema=site", "--schema=kasl_retained", "--clean", "--if-exists")
                    .stdout(Sink.file(tmp))
                    .run()
                    .ok()) {
                throw DevToolException.fail("덤프를 만들지 못했습니다");
            }
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        /** 기준선 하나를 확인한다. */
        private void checkBaseline(String name, Path dump) {
            out.println("== 기준선 " + name);
            out.flush();
            freshDb();
            Path restoreLog = stateDir.resolve("restore-" + name + ".log");
            if (!psql().stdinFile(dump)
                    .stdout(Sink.file(restoreLog))
                    .mergeStderr()
                    .run()
                    .ok()) {
                throw DevToolException.fail("기준선을 복원하지 못했습니다: " + restoreLog);
            }
            PrintStream err = context.err();
            List<String> before = rowCounts(this::query, err);
            if (before == null) {
                throw DevToolException.fail("기준선의 행 수를 세지 못했습니다");
            }
            Long appliedBefore = appliedMigrations(this::query, err);
            if (appliedBefore == null) {
                throw DevToolException.fail("적용된 스키마 변경의 수를 세지 못했습니다");
            }
            migrate(name);
            Long appliedAfter = appliedMigrations(this::query, err);
            if (appliedAfter == null) {
                throw DevToolException.fail("적용된 스키마 변경의 수를 세지 못했습니다");
            }
            List<String> after = rowCounts(this::query, err);
            if (after == null) {
                throw DevToolException.fail("migrate 뒤의 행 수를 세지 못했습니다");
            }
            out.println("새로 적용된 스키마 변경: " + (appliedAfter - appliedBefore) + "개");
            if (!lostRows(before, after, readAllowedLoss(), out).isEmpty()) {
                throw DevToolException.fail(
                        "스키마 변경 뒤에 행이 줄어든 테이블이 있습니다(일부러 지운 것이면 scripts/upgrade/row-loss-allowed.txt에 테이블 이름을 적으세요)");
            }
            int port = Ports.freeFrom(APP_PORT_BASE);
            String base = "http://127.0.0.1:" + port;
            startApp(port);
            expectStatus(200, base + "/health");
            expectBody(base + "/api/public/example-posts", SEED_POST_TITLE);
            expectBody(base + "/example-posts", SEED_POST_TITLE);
            expectBody(base + "/boards/" + SEED_BOARD_SLUG, SEED_BOARD_POST_TITLE);
            expectStatus(301, base + SEED_REDIRECT);
            expectStatus(200, base + "/sitemap.xml");
            stopApp();
            out.println("통과: 기준선 " + name + " 위에서 migrate, 앱 기동, 견본 데이터 조회");
        }

        private List<String> readAllowedLoss() {
            if (!Files.isReadable(allowedLoss)) {
                return List.of();
            }
            try {
                List<String> lines = new ArrayList<>();
                for (String line : Files.readAllLines(allowedLoss, StandardCharsets.UTF_8)) {
                    lines.add(line.endsWith("\r") ? line.substring(0, line.length() - 1) : line);
                }
                return lines;
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        private void expectStatus(int expected, String url) {
            int actual = status(URI.create(url));
            if (actual != expected) {
                throw DevToolException
                        .fail("확인 실패: " + url + " 의 상태 코드가 " + String.format("%03d", actual) + " 입니다(기대 " + expected
                                + "). 앱 기록: " + appLog);
            }
        }

        /** 응답 본문에 그 문구가 있는지 본다. 실패했을 때 볼 수 있게 본문을 {@code response.txt}에 남긴다. */
        private void expectBody(String url, String text) {
            Path response = stateDir.resolve("response.txt");
            HttpResponse<byte[]> result;
            try {
                result = HTTP.send(HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(20))
                        .build(), HttpResponse.BodyHandlers.ofByteArray());
            } catch (IOException e) {
                throw DevToolException.fail("확인 실패: " + url + " 을 받지 못했습니다. 앱 기록: " + appLog);
            } catch (InterruptedException e) {
                Thread.currentThread()
                        .interrupt();
                throw DevToolException.fail("확인 실패: " + url + " 을 받지 못했습니다. 앱 기록: " + appLog);
            }
            if (result.statusCode() >= 400) {
                throw DevToolException.fail("확인 실패: " + url + " 을 받지 못했습니다. 앱 기록: " + appLog);
            }
            try {
                Files.write(response, result.body());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            if (!new String(result.body(), StandardCharsets.UTF_8).contains(text)) {
                throw DevToolException.fail("확인 실패: " + url + " 에 '" + text + "'가 없습니다. 앱 기록: " + appLog);
            }
        }
    }

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    /** 상태 코드. 연결하지 못하면 0. */
    static int status(URI uri) {
        try {
            return HTTP.send(HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(60))
                    .build(), HttpResponse.BodyHandlers.discarding())
                    .statusCode();
        } catch (IOException e) {
            return 0;
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            return 0;
        }
    }

    /** 연결되고 상태 코드가 400보다 작으면 참. */
    static boolean healthy(URI uri) {
        int code = status(uri);
        return code > 0 && code < 400;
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
            throw DevToolException.fail("기다리는 중에 멈췄습니다");
        }
    }
}
