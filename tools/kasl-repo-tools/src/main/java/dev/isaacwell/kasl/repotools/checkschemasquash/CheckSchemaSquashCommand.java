package dev.isaacwell.kasl.repotools.checkschemasquash;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevImages;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Podman;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;

/**
 * {@code check squashed-schema-sql} — 스키마 변경 파일을 합치기 전(git 커밋)과 뒤(작업 폴더)의 DB 스키마가 같은지 본다.
 *
 * <pre>
 *   ./kasl-repo check squashed-schema-sql [--compare-with &lt;git 커밋&gt;] [--keep]
 * </pre>
 *
 * <p>
 * 첫 릴리스 전에 모듈마다 스키마 변경 파일을 {@code V1} 하나로 합칠 때 쓴다. PostgreSQL 18 컨테이너에 DB를 두 개 만들어, 하나에는 합치기 전 커밋(기본 {@code HEAD})의
 * 파일을, 다른 하나에는 작업 폴더의 파일을 적용하고 두 DB의 덤프를 비교한다.
 *
 * <ul>
 * <li>적용하는 것: 부트스트랩 SQL, 이어서 스키마 변경 파일(코어 → 선택 모듈 → 데모의 견본). 순서는 {@code KaslMigrator}와 같다.
 * <li>비교하는 것: {@code pg_dump --schema-only}(열 순서, 제약 이름, 색인, 함수 본문, 권한, 기본 권한, 주석)와 {@code pg_dump --data-only}(스키마 변경이
 * 넣는 기본 행).
 * </ul>
 *
 * <ul>
 * <li>파일은 Flyway처럼 하나씩 트랜잭션으로(그 파일에 {@code CONCURRENTLY}가 있으면 트랜잭션 밖에서) {@code migrator} 역할로 적용한다. 이력 테이블은 만들지 않으므로 비교에
 * 끼지 않는다.
 * <li>역할 이름의 Flyway placeholder({@code ${app_role}} 등)는 기본 이름으로 바꾼다. 모르는 placeholder가 있으면 멈춘다.
 * <li>{@code NOT VALID}로 건 제약은 양쪽 모두 적용 뒤에 {@code VALIDATE}한다: 합친 파일은 단계를 나누지 않고 처음부터 검증된 제약으로 만들기 때문이다. 검증한 제약은 목록으로
 * 알린다.
 * <li>다르면 두 덤프의 차이를 보이고 1로 끝난다. 의도한 차이(합치며 뺀 열 등)는 사람이 차이를 읽고 판단한다. 덤프는 {@code build/check-schema-squash/}에 남는다.
 * <li>컨테이너는 이 명령이 띄운 {@code kasl-squash-*} 하나이고 끝나면 지운다({@code --keep}이면 남긴다). 포트를 열지 않는다.
 * </ul>
 */
public final class CheckSchemaSquashCommand implements Command {

    static final String USAGE = "사용법: ./kasl-repo check squashed-schema-sql [--compare-with <git 커밋>] [--keep]";

    static final String BOOTSTRAP = "backend/kasl-core/src/main/resources/db/bootstrap/bootstrap.sql";

    private static final String DEMO_DB = "examples/demo-site/backend/src/main/resources/db";

    /** 실행 순서(코어 → 선택 모듈의 order → 데모의 견본)대로의 단계. 새 선택 모듈이나 견본을 더하면 여기에도 더한다. */
    static final List<Stage> STAGES = List.of(new Stage("core", "backend/kasl-core/src/main/resources/db/kasl", "kasl"),
            new Stage("moderation", "backend/kasl-moderation/src/main/resources/db/kasl-moderation", "kasl"),
            new Stage("member", "backend/kasl-member/src/main/resources/db/kasl-member", "kasl"),
            new Stage("board", "backend/kasl-board/src/main/resources/db/kasl-board", "kasl"),
            new Stage("ai", "backend/kasl-ai/src/main/resources/db/kasl-ai", "kasl"),
            new Stage("comment", "backend/kasl-comment/src/main/resources/db/kasl-comment", "kasl"),
            new Stage("comment-member", "backend/kasl-comment/src/main/resources/db/kasl-comment-member", "kasl"),
            new Stage("example-post", DEMO_DB + "/example-post", "site"),
            new Stage("example-ordered", DEMO_DB + "/example-ordered", "site"),
            new Stage("example-page", DEMO_DB + "/example-page", "site"),
            new Stage("member-post", DEMO_DB + "/member-post", "site"),
            new Stage("sample-order", DEMO_DB + "/sample-order", "site"),
            new Stage("helpful-vote", DEMO_DB + "/helpful-vote", "site"),
            new Stage("seminar", DEMO_DB + "/seminar", "site"),
            new Stage("club-room", DEMO_DB + "/club-room", "site"),
            new Stage("club-profile", DEMO_DB + "/club-profile", "site"),
            new Stage("club-grade", DEMO_DB + "/club-grade", "site"),
            new Stage("partner-visit", DEMO_DB + "/partner-visit", "site"),
            new Stage("open-post", DEMO_DB + "/open-post", "site"));

    /** 스키마 변경 SQL이 쓰는 역할 이름의 placeholder와 기본 이름. */
    static final Map<String, String> ROLE_PLACEHOLDERS = Map.of("migrator_role", "migrator", "app_role", "app",
            "backup_role", "backup", "ops_role", "ops");

    private static final Pattern VERSIONED = Pattern.compile("^V([0-9]+)__[^/]*\\.sql$");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}]*)}");
    private static final Pattern CONCURRENTLY = Pattern.compile("(?im)^(?:(?!--).)*\\bCONCURRENTLY\\b");
    private static final Pattern MODULE_DIR = Pattern
            .compile("^(?:backend/[^/]+/src/main/resources/db/kasl-[^/]+|" + DEMO_DB + "/[^/]+)$");
    private static final String SCHEMAS = "('kasl', 'kasl_audit', 'site', 'kasl_retained')";

    @Override
    public String name() {
        return "check squashed-schema-sql";
    }

    @Override
    public String summary() {
        return "스키마 변경 파일을 합치기 전과 뒤의 DB 스키마를 비교합니다";
    }

    @Override
    public String usage() {
        return USAGE;
    }

    @Override
    public Section section() {
        return Section.CHECK;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.KASL);
    }

    @Override
    public int run(Context context, List<String> args) throws Exception {
        String before = "HEAD";
        boolean keep = false;
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            if (arg.equals("--compare-with") && i + 1 < args.size()) {
                before = args.get(++i);
            } else if (arg.equals("--keep")) {
                keep = true;
            } else {
                throw DevToolException.usage(USAGE);
            }
        }
        Path root = context.root();
        checkStages(root);
        Source beforeSource = new GitSource(root, before);
        Source afterSource = new TreeSource(root);
        Path out = root.resolve("build/check-schema-squash");
        Files.createDirectories(out);

        Podman podman = Podman.require();
        String container = "kasl-squash-" + UUID.randomUUID()
                .toString()
                .substring(0, 8);
        String image = DevImages.bundled()
                .require("IMAGE_DB");
        PrintStream console = context.out();
        // Ctrl+C로 끝나면 finally가 돌지 않으므로 정리 목록에도 올린다
        Cleanups.Registration cleanup = keep
                ? null
                : context.cleanups()
                        .register("비교용 DB 컨테이너 지우기", () -> podman.removeContainers(container));
        try {
            // 포트를 열지 않고 컨테이너 안에서만 붙으므로 비밀번호 없이(trust) 띄운다
            podman.command("run", "--detach", "--name", container, "--env", "POSTGRES_HOST_AUTH_METHOD=trust",
                    image)
                    .capture()
                    .check();
            waitReady(podman, container);
            Database beforeDb = new Database(podman, container, "squash_before");
            Database afterDb = new Database(podman, container, "squash_after");
            console.println("== 합치기 전: " + before);
            beforeDb.build(beforeSource, console);
            console.println("== 합친 뒤: 작업 폴더");
            afterDb.build(afterSource, console);

            boolean same = true;
            for (String kind : List.of("schema", "data")) {
                Path a = out.resolve("before-" + kind + ".sql");
                Path b = out.resolve("after-" + kind + ".sql");
                Files.writeString(a, beforeDb.dump(kind), StandardCharsets.UTF_8);
                Files.writeString(b, afterDb.dump(kind), StandardCharsets.UTF_8);
                ProcResult diff = Proc.of("git", "diff", "--no-index", "--no-color", "--", a.toString(), b.toString())
                        .dir(root)
                        .capture()
                        .run();
                if (diff.exitCode() == 0) {
                    console.println(kind + ": 같습니다");
                } else if (diff.exitCode() == 1) {
                    same = false;
                    console.println(kind + ": 다릅니다");
                    console.println(diff.stdout());
                } else {
                    throw DevToolException.fail("덤프를 비교하지 못했습니다: " + diff.stderr());
                }
            }
            console.println("덤프: " + root.relativize(out));
            if (!same) {
                console.println("합치기 전과 뒤의 스키마가 다릅니다. 의도한 차이인지 읽고 판단하세요");
                return Exit.FAIL;
            }
            console.println("합치기 전과 뒤의 스키마가 같습니다");
            return Exit.OK;
        } finally {
            if (keep) {
                console.println("컨테이너를 지우지 않고 남겼습니다: " + container + " (지우기: podman rm -f -v " + container + ")");
            } else {
                podman.removeContainers(container);
            }
            if (cleanup != null) {
                cleanup.close();
            }
        }
    }

    /** 작업 폴더의 선택 모듈과 견본의 폴더가 모두 단계 목록에 있는지 본다(빠지면 비교에서 조용히 빠진다). */
    private static void checkStages(Path root) throws IOException {
        List<Path> modules = new ArrayList<>();
        try (Stream<Path> backend = Files.list(root.resolve("backend"))) {
            modules.addAll(backend.toList());
        }
        modules.add(root.resolve("examples/demo-site/backend"));
        for (Path module : modules) {
            Path db = module.resolve("src/main/resources/db");
            if (!Files.isDirectory(db)) {
                continue;
            }
            try (Stream<Path> dirs = Files.list(db)) {
                for (Path dir : dirs.toList()) {
                    String relative = root.relativize(dir)
                            .toString()
                            .replace('\\', '/');
                    if (MODULE_DIR.matcher(relative)
                            .matches()
                            && STAGES.stream()
                                    .noneMatch(stage -> stage.dir()
                                            .equals(relative))) {
                        throw DevToolException.fail("단계 목록에 없는 스키마 변경 폴더: " + relative
                                + " (CheckSchemaSquashCommand.STAGES에 실행 순서대로 더하세요)");
                    }
                }
            }
        }
    }

    private static void waitReady(Podman podman, String container) throws InterruptedException {
        // 이미지는 초기화하는 동안 소켓으로만 받는 임시 서버를 띄운다. TCP로 접속해야 초기화를 마친 진짜 서버인지 알 수 있다
        for (int i = 0; i < 120; i++) {
            if (podman.exec(container, "pg_isready", "--host=127.0.0.1", "--username=postgres", "--quiet")
                    .capture()
                    .run()
                    .ok()) {
                return;
            }
            Thread.sleep(500);
        }
        throw DevToolException.fail("PostgreSQL 컨테이너가 시작되지 않았습니다: " + container);
    }

    /** placeholder({@code ${이름}})를 기본 역할 이름으로 바꾼다. 모르는 이름이면 멈춘다. */
    static String fillPlaceholders(String path, String sql) {
        Matcher matcher = PLACEHOLDER.matcher(sql);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String value = ROLE_PLACEHOLDERS.get(matcher.group(1));
            if (value == null) {
                throw DevToolException.fail(path + ": 모르는 자리 ${" + matcher.group(1) + "}");
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /** 스키마 변경 파일({@code V<번호>__….sql})만 골라 Flyway처럼 번호 순서로 정렬한다. */
    static List<String> versioned(List<String> paths) {
        List<String> result = new ArrayList<>();
        for (String path : paths) {
            String name = path.substring(path.lastIndexOf('/') + 1);
            if (VERSIONED.matcher(name)
                    .matches()) {
                result.add(path);
            }
        }
        result.sort(Comparator.comparingLong(CheckSchemaSquashCommand::version));
        return result;
    }

    private static long version(String path) {
        Matcher matcher = VERSIONED.matcher(path.substring(path.lastIndexOf('/') + 1));
        if (!matcher.matches()) {
            throw new IllegalArgumentException(path);
        }
        return Long.parseLong(matcher.group(1));
    }

    /** pg_dump가 실행마다 다르게 쓰는 줄({@code \restrict} 키)을 뺀다. */
    static String normalizeDump(String dump) {
        StringBuilder out = new StringBuilder();
        for (String line : dump.split("\n", -1)) {
            if (line.startsWith("\\restrict ") || line.startsWith("\\unrestrict ")) {
                continue;
            }
            out.append(line)
                    .append('\n');
        }
        return out.toString();
    }

    record Stage(String name, String dir, String schema) {
    }

    /** 스키마 변경 파일을 읽는 곳(git 커밋이나 작업 폴더). 경로는 저장소 루트 기준이다. */
    interface Source {

        List<String> list(String dir);

        String read(String path);
    }

    private record TreeSource(Path root) implements Source {

        @Override
        public List<String> list(String dir) {
            Path path = root.resolve(dir);
            if (!Files.isDirectory(path)) {
                return List.of();
            }
            try (Stream<Path> files = Files.list(path)) {
                return files.map(file -> dir + "/" + file.getFileName())
                        .toList();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        @Override
        public String read(String path) {
            try {
                return Files.readString(root.resolve(path), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    private record GitSource(Path root, String revision) implements Source {

        @Override
        public List<String> list(String dir) {
            ProcResult result = Proc.of("git", "ls-tree", "--name-only", revision + ":" + dir)
                    .dir(root)
                    .capture()
                    .run();
            if (!result.ok()) {
                return List.of();
            }
            return result.lines()
                    .stream()
                    .filter(line -> !line.isBlank())
                    .map(line -> dir + "/" + line)
                    .toList();
        }

        @Override
        public String read(String path) {
            return Proc.of("git", "show", revision + ":" + path)
                    .dir(root)
                    .capture()
                    .check()
                    .stdout();
        }
    }

    /** 컨테이너 안의 DB 하나. */
    private record Database(Podman podman, String container, String name) {

        void build(Source source, PrintStream console) {
            psql("postgres", "CREATE DATABASE " + name);
            psql(name, source.read(BOOTSTRAP));
            Map<String, Integer> applied = new LinkedHashMap<>();
            for (Stage stage : STAGES) {
                List<String> files = versioned(source.list(stage.dir()));
                for (String file : files) {
                    String sql = fillPlaceholders(file, source.read(file));
                    String prefix = "SET ROLE migrator;\nSET search_path = " + stage.schema() + ";\n";
                    if (CONCURRENTLY.matcher(sql)
                            .find()) {
                        psql(name, prefix + sql);
                    } else {
                        psql(name, "BEGIN;\n" + prefix + sql + "\nCOMMIT;\n");
                    }
                }
                applied.put(stage.name(), files.size());
            }
            console.println("적용한 파일: " + applied);
            // PostgreSQL format()의 %s·%I를 Java의 formatted()가 바꾸지 않게 %%로 적는다
            String validate = psql(name, """
                    SELECT format('ALTER TABLE %%s VALIDATE CONSTRAINT %%I;', c.conrelid::regclass, c.conname)
                      FROM pg_catalog.pg_constraint c
                      JOIN pg_catalog.pg_namespace n ON n.oid = c.connamespace
                     WHERE NOT c.convalidated AND n.nspname IN %s
                     ORDER BY 1
                    """.formatted(SCHEMAS), "--tuples-only", "--no-align");
            List<String> statements = validate.lines()
                    .filter(line -> !line.isBlank())
                    .toList();
            if (!statements.isEmpty()) {
                psql(name, "SET ROLE migrator;\n" + String.join("\n", statements) + "\n");
                console.println("NOT VALID 제약을 검증했습니다(" + statements.size() + "개):");
                statements.forEach(statement -> console.println("  " + statement));
            }
        }

        String dump(String kind) {
            return normalizeDump(podman.exec(container, "pg_dump", "--host=127.0.0.1", "--username=postgres",
                    "--dbname=" + name, "--" + kind + "-only")
                    .capture()
                    .timeout(Duration.ofMinutes(2))
                    .check()
                    .stdout());
        }

        private String psql(String database, String sql, String... options) {
            List<String> command = new ArrayList<>(List.of("exec", "-i", container, "psql", "--host=127.0.0.1",
                    "--username=postgres", "--dbname=" + database, "--no-psqlrc", "--quiet", "--set=ON_ERROR_STOP=1"));
            command.addAll(List.of(options));
            ProcResult result = podman.command(command)
                    .stdin(sql)
                    .capture()
                    .timeout(Duration.ofMinutes(2))
                    .run();
            if (!result.ok()) {
                throw DevToolException.fail("SQL 실행 실패(" + database + "): " + result.stderr());
            }
            return result.stdout();
        }
    }
}
