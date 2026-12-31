package dev.isaacwell.kasl.repotools.checkmigrations;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.repotools.ReleaseVersions;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Skips;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.core.codecheck.CheckTools;
import dev.isaacwell.kasl.devtools.core.codecheck.MigrationMarks;
import dev.isaacwell.kasl.devtools.core.codecheck.SquawkSamples;
import dev.isaacwell.kasl.repotools.checkimages.CheckImages;
import dev.isaacwell.kasl.repotools.newsite.ReleaseAttachments;

/**
 * {@code check schema-sql}: 스키마 변경 SQL 검사.
 *
 * <pre>
 *   ./kasl-repo check schema-sql [--require-squawk]
 * </pre>
 *
 * <ul>
 * <li>① 파일: 이름의 형식({@code V<번호>__<내용>.sql}), 폴더 안에서 번호가 겹치지 않는지, 제외 목록의 파일이 실제로 있는지, 권한 문장에 역할 이름을 직접 쓰지 않고 Flyway
 * 자리({@code ${app_role}} 등)로 썼는지, 모르는 자리가 없는지, squawk의 무시 주석({@code squawk-ignore})이 없는지
 * <li>② squawk: 테이블을 오래 잠그는 문장을 찾는다. 자리를 기본 역할 이름으로 채운 사본을 본다. 규칙은 사이트의
 * {@code ./kasl check code}·{@code release build}가 쓰는 KASL 기본 설정({@link #SQUAWK_CONFIG})과 같다
 * <li>③ 릴리스된 파일({@code scripts/migrations-released.txt}): 고치거나 지우지 않았는지(체크섬), 새 파일의 번호가 그 폴더의 릴리스된 번호보다 큰지. 한 번 릴리스한
 * 파일은 고치지 않고 새 파일만 더한다는 규칙을 지키게 한다. 목록이 비어 있으면(첫 릴리스 전) 비교할 것이 없어 건너뛴 검사로 적는다. 릴리스하지 않은 KASL 모듈의 파일은 첫 줄에
 * 표시({@code -- kasl:compatible-with-previous-app: <이유>}나 {@code -- kasl:maintenance-required})가 있어야 하고, 점검 표시가 있으면 이
 * 버전의 업그레이드 안내에 점검 모드 배포를 알리는 항목이 있어야 한다
 * </ul>
 *
 * <p>
 * 릴리스할 때({@code ./kasl-repo release freeze <버전>}, {@link #freeze}): KASL 모듈({@code backend/*})의 지금 파일을 체크섬과 함께 목록에
 * 적는다(데모 사이트의 파일은 릴리스하지 않으므로 뺀다). 릴리스 태그를 붙이는 커밋에서 한 번 실행하고 목록을 함께 커밋한다. 이미 목록에 있는 파일의 체크섬이 다르면 거부한다.
 *
 * <p>
 * squawk는 이 PC에 깔린 것을 쓰지 않고 고정한 버전({@code check-images.env}의 {@code PYPI_SQUAWK})을 {@code uv tool run}(uvx)으로 받아 돌린다:
 * OS·PC마다 버전이 다르면 결과도 다르다. 공식 이미지는 amd64 하나뿐이라 쓰지 않는다. uv가 없거나 받지 못하면 그 이유를 알린 뒤 ②를 건너뛴다({@code --require-squawk}면
 * 실패한다). 건너뛴 검사는 {@code SKIPPED: <검사>: <이유>} 줄로 낸다({@code ./kasl-repo check all}이 모아 요약한다).
 *
 * <p>
 * 환경 변수(자기 검사용): {@code KASL_MIGRATIONS_ROOT=<폴더>}면 그 폴더를 저장소 루트로 본다.
 *
 * <p>
 * squawk가 보지 않는 파일:
 * <ul>
 * <li>제외 목록({@code scripts/squawk-baseline.txt})의 파일: 첫 릴리스 전에 만든 초기 스키마와 바깥 표준 테이블(Spring Session, ShedLock). 새 테이블만
 * 만드는 파일이라 잠금 규칙이 해당하지 않는다. 릴리스 뒤에 더하는 파일은 이 목록에 넣지 않는다
 * <li>첫 줄이 {@code -- kasl:maintenance-required}인 파일: 사이트를 멈추고 적용하겠다고 선언한 변경이다
 * <li>부트스트랩 SQL({@code db/bootstrap}): 빈 DB에 한 번 넣는다
 * </ul>
 * search_path 없는 SECURITY DEFINER 함수는 squawk가 잡지 않는다. 코어의 스키마 변경 테스트가 본다.
 */
public final class CheckMigrationsCommand implements Command {

    /** 사이트의 squawk 설정과 같은 파일: kasl-devtools의 리소스(사이트에 루트 .squawk.toml이 없으면 check code·release가 쓴다). */
    static final String SQUAWK_CONFIG = "tools/kasl-devtools/src/main/resources/dev/isaacwell/kasl/devtools/release/squawk.toml";

    /** 버전마다의 업그레이드 안내가 있는 폴더(저장소 루트에 대한 경로). */
    static final String UPGRADE_NOTES = "tools/kasl-devtools/src/main/resources/kasl/upgrade";

    private static final Pattern NAME = Pattern.compile("^V([0-9]+)__[a-z0-9_]+\\.sql$");
    private static final Pattern NUMBER = Pattern.compile("^V([0-9]+)__");
    private static final Pattern COMMENT_OR_BLANK = Pattern.compile("^\\s*(#|$)");
    private static final Pattern COMMENT = Pattern.compile("^\\s*#");
    private static final Pattern FIELD_SEPARATOR = Pattern.compile("[ \\t]+");
    /** Flyway 자리({@code ${이름}}). */
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}]*)}");
    /** 역할 이름을 직접 쓴 권한 문장({@code GRANT … TO app}, {@code REVOKE … FROM ops} 등). 줄 주석을 뗀 글에서 찾는다. */
    private static final Pattern LITERAL_ROLE = Pattern
            .compile(
                    "(?is)\\b(?:GRANT|REVOKE)\\b[^;]*?\\b(?:TO|FROM)\\s+(?:[a-z0-9_\\s,\"]*?,\\s*)?\"?(migrator|app|backup|ops)\"?\\b");
    /**
     * 스키마 변경 파일이 쓸 수 있는 Flyway 자리와 squawk에 넘길 때 채우는 값(기본 역할 이름). {@code KaslMigrator}는 사이트의 역할 이름으로 채운다
     * ({@code DbRoles.placeholders()}).
     */
    static final Map<String, String> ROLE_PLACEHOLDERS = Map.of("migrator_role", "migrator", "app_role", "app",
            "backup_role", "backup", "ops_role", "ops");

    static final String USAGE = "사용법: ./kasl-repo check schema-sql [--require-squawk]";

    /** 릴리스된 스키마 변경 파일의 목록(저장소 루트에 대한 경로). */
    public static final String RELEASED = "scripts/migrations-released.txt";

    @Override
    public String name() {
        return "check schema-sql";
    }

    @Override
    public String summary() {
        return "스키마 변경 SQL을 검사합니다(이름·번호, squawk, 릴리스된 파일)";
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
    public int run(Context context, List<String> args) {
        boolean require = false;
        String first = args.isEmpty() ? "" : args.getFirst();
        switch (first) {
            case "--require-squawk" -> require = true;
            case "" -> {
                // 인자 없음
            }
            default -> {
                context.err()
                        .println(USAGE);
                return Exit.USAGE;
            }
        }
        return check(context, require, null);
    }

    /**
     * 릴리스할 때({@code release freeze}): 검사를 모두 돌리고(squawk를 받지 못하면 실패) 통과하면 지금의 KASL 스키마 변경 파일을 그 버전으로
     * {@code scripts/migrations-released.txt}에 고정한다. 검사가 실패하면 아무것도 쓰지 않는다.
     *
     * @param version
     *            릴리스 버전(세 자리, 예: 0.1.0)
     * @return 종료 코드
     */
    public static int freeze(Context context, String version) {
        if (!ReleaseVersions.valid(version)) {
            throw DevToolException.usage("버전 번호의 형식이 아닙니다(세 자리, 예: 0.1.0): " + version);
        }
        return check(context, true, version);
    }

    private static int check(Context context, boolean require, @Nullable String freeze) {
        Path root = context.envPath("KASL_MIGRATIONS_ROOT", context.root());
        Path squawkConfig = context.root()
                .resolve(SQUAWK_CONFIG);
        EnvFile pins = EnvFile.read(context.root()
                .resolve(CheckImages.FILE));
        String squawkPackage = CheckTools.pypiPackage(pins, "PYPI_SQUAWK");
        List<String> squawk = CheckTools.uvx(squawkPackage, CheckTools.pypiExcludeNewer(pins), "squawk");
        String missing = prepareSquawk(squawk, squawkPackage, context.out());
        return new Check(root, context.out(), context.err(), missing == null ? Optional.of(squawk) : Optional.empty(),
                missing == null ? "" : missing, squawkConfig, require, freeze).run();
    }

    /** 고정한 버전의 squawk를 받아 둔다(uv의 캐시. 처음 한 번만 받는다). 준비되면 null, 아니면 건너뛴 검사에 적을 이유. */
    private static @Nullable String prepareSquawk(List<String> squawk, String squawkPackage, PrintStream out) {
        if (!Tools.has("uv")) {
            return "uv가 없어 squawk(" + squawkPackage + ")를 받을 수 없습니다";
        }
        out.println("squawk(" + squawkPackage + ")를 준비합니다(처음 한 번은 내려받습니다)");
        out.flush();
        List<String> version = new ArrayList<>(squawk);
        version.add("--version");
        ProcResult result = Proc.of(version)
                .capture()
                .stderr(Sink.capture())
                .timeout(Duration.ofMinutes(10))
                .run();
        if (result.ok()) {
            return null;
        }
        List<String> errors = result.stderr()
                .strip()
                .lines()
                .toList();
        return "squawk(" + squawkPackage + ")를 받지 못했습니다" + (errors.isEmpty()
                ? ""
                : " (" + errors.getLast()
                        .strip() + ")");
    }

    /** 한 번의 검사. 경로는 모두 저장소 루트에 대한 {@code /} 경로다. */
    static final class Check {

        private final Path root;
        private final PrintStream out;
        private final PrintStream err;
        private final Optional<List<String>> squawk;
        private final String squawkMissing;
        private final Path squawkConfig;
        private final boolean require;
        private final @Nullable String freeze;
        private boolean failed;

        /**
         * squawk 설정의 자기 검사. 설정이 변경되어 규칙이 비활성화되면 ②가 알림 없이 통과하므로, 견본({@link SquawkSamples})마다 그 규칙이 실제로 찾는지 먼저 본다.
         */
        private void checkSquawkConfig(List<String> squawkTool) {
            Path dir = FileOps.tempDir(root.resolve("build"), "squawk-selftest");
            try {
                List<String> command = new ArrayList<>(squawkTool);
                command.addAll(List.of("--config", squawkConfig.toString()));
                command.addAll(SquawkSamples.OPTIONS);
                command.addAll(SquawkSamples.write(dir, SquawkSamples.all()));
                ProcResult result = Proc.of(command)
                        .dir(dir)
                        .capture()
                        .run();
                List<String> missed = SquawkSamples.missed(SquawkSamples.all(), result.stdout());
                for (String rule : missed) {
                    fail("squawk 설정(" + squawkConfig + ")이 " + rule + " 규칙의 변경을 잡지 못합니다");
                }
                if (missed.isEmpty()) {
                    out.println("squawk 설정의 자기 검사: 규칙 " + SquawkSamples.all()
                            .size() + "개가 모두 변경을 잡습니다");
                }
            } finally {
                FileOps.deleteRecursively(dir);
            }
        }

        /**
         * 릴리스하지 않은 KASL 모듈의 파일마다 표시가 하나 있는지, 점검 표시가 있으면 이 버전의 업그레이드 안내가 점검 모드 배포를 알리는지 본다. 사이트가 되는 견본(examples)은 사이트와
         * 같이 표시를 요구하지 않는다: 표시가 없으면 점검 모드로 배포되므로 안전하다. 첫 릴리스 전에는 이전 앱이 없으므로 보지 않는다.
         */
        private void checkMarks(List<String> files, Map<String, String> releasedSum) {
            List<String> maintenance = new ArrayList<>();
            for (String file : files) {
                if (releasedSum.isEmpty() || !file.startsWith("backend/") || isReleased(releasedSum, file)) {
                    continue;
                }
                String sql = readText(root.resolve(file));
                if (MigrationMarks.maintenance(sql)) {
                    maintenance.add(file);
                } else if (!MigrationMarks.compatible(sql)) {
                    fail(file + ": 첫 줄에 표시가 없습니다. 적용한 뒤에도 이전 버전의 앱이 함께 동작하고 오래 잠그지 않으면 " + MigrationMarks.COMPATIBLE
                            + " <이유>, 아니면 " + MigrationMarks.MAINTENANCE + " 를 작성하세요. 무중단 배포가 이 표시로 진행할지 정합니다");
                }
            }
            if (maintenance.isEmpty()) {
                return;
            }
            Path notes = root.resolve(UPGRADE_NOTES)
                    .resolve(ReleaseAttachments.mavenVersion(root) + ".txt");
            boolean told = Files.isRegularFile(notes) && readLines(notes).stream()
                    .anyMatch(line -> line.startsWith("== ") && line.contains("점검 모드"));
            if (!told) {
                fail("점검 표시가 있는 파일이 있는데 이 버전의 업그레이드 안내(" + notes.getFileName()
                        + ")에 점검 모드로 배포해야 한다는 항목(제목에 \"점검 모드\")이 없습니다: "
                        + String.join(", ", maintenance));
            }
        }

        /**
         * @param squawk
         *            squawk를 부르는 명령의 앞부분. 비었으면 ②를 건너뛴다
         * @param squawkMissing
         *            squawk가 없는 이유(건너뛴 검사에 적는다)
         */
        Check(Path root, PrintStream out, PrintStream err, Optional<List<String>> squawk, String squawkMissing,
                Path squawkConfig, boolean require, @Nullable String freeze) {
            this.root = root;
            this.out = out;
            this.err = err;
            this.squawk = squawk;
            this.squawkMissing = squawkMissing;
            this.squawkConfig = squawkConfig;
            this.require = require;
            this.freeze = freeze;
        }

        private void fail(String message) {
            out.println("실패: " + message);
            failed = true;
        }

        int run() {
            if (!Files.isDirectory(root.resolve("backend"))
                    || !Files.isDirectory(root.resolve("examples/demo-site/backend"))) {
                fail("backend, examples/demo-site/backend 폴더가 없습니다: " + root);
            }
            List<String> files = findMigrations(root);
            if (files.isEmpty()) {
                fail("스키마 변경 파일을 찾지 못했습니다");
            }

            out.printf("== ① 파일 이름과 번호 (%d개)%n", files.size());
            Map<String, String> seen = new HashMap<>();
            for (String file : files) {
                String name = baseName(file);
                Matcher matcher = NAME.matcher(name);
                if (!matcher.matches()) {
                    fail(file + ": 이름이 V<번호>__<소문자와 밑줄>.sql 이 아닙니다");
                    continue;
                }
                // 번호는 글자가 아니라 수로 비교한다: Flyway는 V1과 V01을 같은 버전으로 본다(flyway-core 12.4의 MigrationVersion으로 확인)
                String key = dirName(file) + "#" + new BigInteger(matcher.group(1));
                String previous = seen.get(key);
                if (previous != null) {
                    fail(file + ": 번호가 " + previous + " 와 겹칩니다");
                }
                seen.put(key, name);
            }
            for (String file : files) {
                String sql = readText(root.resolve(file));
                checkRoles(file, withoutLineComments(sql));
                if (MigrationMarks.ignoresSquawk(sql)) {
                    fail(file + ": squawk의 무시 주석(squawk-ignore)을 사용할 수 없습니다. 규칙에 걸리는 변경이 꼭 필요하면 주석을 삭제하고 첫 줄에 "
                            + MigrationMarks.MAINTENANCE + " 를 작성하세요");
                }
            }
            Path baseline = root.resolve("scripts/squawk-baseline.txt");
            List<String> excluded = listLines(baseline, false);
            for (String file : excluded) {
                if (!Files.isRegularFile(root.resolve(file))) {
                    fail("제외 목록의 파일이 없습니다: " + file + " (scripts/squawk-baseline.txt)");
                }
            }

            List<String> targets = new ArrayList<>();
            int skippedBaseline = 0;
            int skippedMaintenance = 0;
            for (String file : files) {
                if (excluded.contains(file)) {
                    skippedBaseline++;
                } else if (MigrationMarks.maintenance(readText(root.resolve(file)))) {
                    skippedMaintenance++;
                } else {
                    targets.add(file);
                }
            }

            out.printf("%n== ② squawk (대상 %d개, 초기 스키마 제외 %d개, 점검 표시 %d개)%n", targets.size(), skippedBaseline,
                    skippedMaintenance);
            if (squawk.isEmpty()) {
                if (require) {
                    fail("squawk를 준비하지 못했습니다: " + squawkMissing);
                } else {
                    out.println("squawk를 준비하지 못해 이 검사를 건너뜁니다: " + squawkMissing);
                    Skips.report(out, "squawk",
                            squawkMissing + "(오래 잠그는 문장은 검사하지 않고 이름·번호만 확인했습니다. 대상 " + targets.size() + "개)");
                }
            } else {
                checkSquawkConfig(squawk.get());
            }
            if (squawk.isPresent() && !targets.isEmpty()) {
                out.flush();
                // squawk는 Flyway 자리(${app_role} 등)를 읽지 못한다: 기본 역할 이름으로 채운 사본을 같은 상대 경로로 둔다
                Path copies = FileOps.tempDir(root.resolve("build"), "squawk-targets");
                try {
                    for (String target : targets) {
                        Path copy = copies.resolve(target);
                        Files.createDirectories(copy.getParent());
                        Files.writeString(copy, fillPlaceholders(readText(root.resolve(target))),
                                StandardCharsets.UTF_8);
                    }
                    List<String> command = new ArrayList<>(squawk.get());
                    command.addAll(List.of("--config", squawkConfig.toString()));
                    command.addAll(targets);
                    if (!Proc.of(command)
                            .dir(copies)
                            .run()
                            .ok()) {
                        fail("squawk (오래 잠그거나 이전 앱과 함께 동작할 수 없는 변경이 꼭 필요하면 첫 줄에 -- kasl:maintenance-required 를 적으세요)");
                    }
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                } finally {
                    FileOps.deleteRecursively(copies);
                }
            }

            Path releasedFile = root.resolve(RELEASED);
            out.printf("%n== ③ 릴리스된 파일 (scripts/migrations-released.txt)%n");
            if (!Files.isReadable(releasedFile)) {
                fail("릴리스된 파일의 목록이 없습니다: " + releasedFile);
            }
            List<Released> entries = releasedEntries(listLines(releasedFile, true));
            Map<String, String> releasedSum = new LinkedHashMap<>();
            Map<String, BigInteger> releasedMax = new HashMap<>();
            for (Released entry : entries) {
                releasedSum.put(entry.path(), entry.sum());
                Matcher matcher = NUMBER.matcher(baseName(entry.path()));
                if (matcher.find()) {
                    String dir = dirName(entry.path());
                    BigInteger number = new BigInteger(matcher.group(1));
                    if (number.compareTo(releasedMax.getOrDefault(dir, BigInteger.ZERO)) > 0) {
                        releasedMax.put(dir, number);
                    }
                }
            }
            int changed = 0;
            for (Map.Entry<String, String> entry : releasedSum.entrySet()) {
                String path = entry.getKey();
                Path file = root.resolve(path);
                if (!Files.isRegularFile(file)) {
                    fail("릴리스된 스키마 변경 파일이 없어졌습니다: " + path + " (릴리스한 파일은 지우지 않습니다. 되돌리려면 새 파일로 고치세요)");
                    changed++;
                } else if (!FileOps.sha256(file)
                        .equals(entry.getValue())) {
                    fail("릴리스된 스키마 변경 파일이 바뀌었습니다: " + path + " (릴리스한 파일은 고치지 않습니다. 새 V<번호> 파일을 더하세요)");
                    changed++;
                }
            }
            checkMarks(files, releasedSum);
            int added = 0;
            for (String file : files) {
                if (isReleased(releasedSum, file)) {
                    continue;
                }
                BigInteger max = releasedMax.get(dirName(file));
                if (max == null) {
                    continue;
                }
                added++;
                Matcher matcher = NUMBER.matcher(baseName(file));
                if (matcher.find() && new BigInteger(matcher.group(1)).compareTo(max) <= 0) {
                    fail(file + ": 번호가 릴리스된 파일(V" + max + "까지)보다 커야 합니다. 작으면 이미 적용한 DB에서 이 파일을 건너뜁니다");
                }
            }
            if (releasedSum.isEmpty()) {
                out.println(
                        "릴리스된 스키마가 아직 없습니다(첫 릴리스 전): 지금 파일은 고칠 수 있습니다. 릴리스할 때 ./kasl-repo release freeze <버전>으로 고정하세요");
                Skips.report(out, "릴리스된 파일의 고정",
                        "릴리스된 스키마 목록(scripts/migrations-released.txt)이 비어 있습니다(첫 릴리스 전이라 비교할 것이 없습니다)");
            } else {
                out.printf("릴리스된 파일 %d개: 바뀌거나 없어진 것 %d개, 그 뒤에 더한 파일 %d개%n", releasedSum.size(), changed, added);
            }

            if (freeze != null) {
                if (failed) {
                    out.printf("%n검사가 실패해 스키마 변경 파일을 고정하지 않았습니다%n");
                    return Exit.FAIL;
                }
                writeFrozen(releasedFile, freeze, entries, releasedSum, files);
                out.printf("%n%s: 지금의 KASL 스키마 변경 파일을 릴리스된 것으로 고정했습니다. scripts/migrations-released.txt를 함께 커밋하세요%n",
                        freeze);
                return Exit.OK;
            }

            if (!failed) {
                out.printf("%n스키마 변경 검사 통과%n");
            }
            out.flush();
            return failed ? Exit.FAIL : Exit.OK;
        }

        /** 모르는 Flyway 자리와, 권한 문장에 직접 쓴 역할 이름을 잡는다. */
        private void checkRoles(String file, String sql) {
            Matcher placeholder = PLACEHOLDER.matcher(sql);
            while (placeholder.find()) {
                if (!ROLE_PLACEHOLDERS.containsKey(placeholder.group(1))) {
                    fail(file + ": 모르는 Flyway 자리 ${" + placeholder.group(1) + "} (쓸 수 있는 것: "
                            + String.join(", ", ROLE_PLACEHOLDERS.keySet()
                                    .stream()
                                    .sorted()
                                    .toList())
                            + ")");
                }
            }
            Matcher literal = LITERAL_ROLE.matcher(sql);
            if (literal.find()) {
                fail(file + ": 권한 문장에 역할 이름(" + literal.group(1) + ")을 직접 썼습니다. 사이트마다 이름이 다를 수 있으니 ${"
                        + literal.group(1) + "_role}로 쓰세요");
            }
        }

        private void writeFrozen(Path releasedFile, String version, List<Released> entries,
                Map<String, String> releasedSum,
                List<String> files) {
            StringBuilder text = new StringBuilder();
            for (String line : readLines(releasedFile)) {
                if (COMMENT.matcher(line)
                        .find()) {
                    text.append(line)
                            .append('\n');
                }
            }
            for (Released entry : entries) {
                text.append(entry.sum())
                        .append("  ")
                        .append(entry.path())
                        .append('\n');
            }
            boolean first = true;
            for (String file : files) {
                if (!file.startsWith("backend/") || isReleased(releasedSum, file)) {
                    continue;
                }
                if (first) {
                    text.append("# ")
                            .append(version)
                            .append('\n');
                    first = false;
                }
                text.append(FileOps.sha256(root.resolve(file)))
                        .append("  ")
                        .append(file)
                        .append('\n');
            }
            Path tmp = releasedFile.resolveSibling(releasedFile.getFileName() + ".tmp");
            try {
                Files.writeString(tmp, text.toString(), StandardCharsets.UTF_8);
                Files.move(tmp, releasedFile, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        /** 주석({@code #})과 빈 줄을 뺀 줄. 파일이 없으면 표준 오류에 알리고 빈 목록. */
        private List<String> listLines(Path file, boolean quiet) {
            if (!Files.isRegularFile(file)) {
                if (!quiet) {
                    err.println("목록 파일이 없습니다: " + file);
                }
                return List.of();
            }
            List<String> result = new ArrayList<>();
            for (String line : readLines(file)) {
                if (!COMMENT_OR_BLANK.matcher(line)
                        .find()) {
                    result.add(line);
                }
            }
            return result;
        }
    }

    /** 릴리스 목록의 한 줄: 경로와 체크섬. */
    record Released(String path, String sum) {
    }

    /** 릴리스 목록의 줄({@code <sha256>  <경로>})을 읽는다. 칸이 하나뿐이면 그 칸이 경로가 되고 체크섬은 비어 있다. */
    static List<Released> releasedEntries(List<String> lines) {
        List<Released> entries = new ArrayList<>();
        for (String line : lines) {
            String[] fields = FIELD_SEPARATOR.split(line.strip(), -1);
            if (fields.length == 0 || fields[0].isEmpty()) {
                continue;
            }
            if (fields.length >= 2) {
                entries.add(new Released(fields[1], fields[0]));
            } else {
                entries.add(new Released(fields[0], ""));
            }
        }
        return entries;
    }

    /** 체크섬이 적힌 릴리스된 파일인가. */
    private static boolean isReleased(Map<String, String> releasedSum, String file) {
        String sum = releasedSum.get(file);
        return sum != null && !sum.isEmpty();
    }

    /**
     * 스키마 변경 파일. {@code backend}와 {@code examples/demo-site/backend}의 {@code src/main/resources/db} 아래에 있는
     * {@code .sql}이고, {@code build} 폴더와 {@code db/bootstrap}은 뺀다. 저장소 루트에 대한 {@code /} 경로를 문자 코드 순서로 낸다.
     */
    static List<String> findMigrations(Path root) {
        List<String> found = new ArrayList<>();
        for (String start : List.of("backend", "examples/demo-site/backend")) {
            Path dir = root.resolve(start);
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try {
                Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult preVisitDirectory(Path path, BasicFileAttributes attrs) {
                        String relative = relative(root, path);
                        if (relative.endsWith("/build")) {
                            return FileVisitResult.SKIP_SUBTREE;
                        }
                        consider(relative);
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFile(Path path, BasicFileAttributes attrs) {
                        String relative = relative(root, path);
                        if (!relative.endsWith("/build")) {
                            consider(relative);
                        }
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFileFailed(Path path, IOException exc) {
                        return FileVisitResult.CONTINUE;
                    }

                    private void consider(String relative) {
                        if (relative.contains("/src/main/resources/db/") && baseName(relative).endsWith(".sql")
                                && !relative.contains("/db/bootstrap/")) {
                            found.add(relative);
                        }
                    }
                });
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        found.sort(null);
        return found;
    }

    private static String relative(Path root, Path path) {
        return root.relativize(path)
                .toString()
                .replace('\\', '/');
    }

    static String baseName(String path) {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }

    static String dirName(String path) {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? "." : path.substring(0, slash);
    }

    /** 파일의 줄. 끝의 {@code \r}은 뗀다. */
    private static List<String> readLines(Path file) {
        try {
            String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            List<String> lines = new ArrayList<>();
            for (String line : text.split("\n", -1)) {
                lines.add(line.endsWith("\r") ? line.substring(0, line.length() - 1) : line);
            }
            if (!lines.isEmpty() && lines.getLast()
                    .isEmpty()) {
                lines.removeLast();
            }
            return lines;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Flyway 자리를 기본 역할 이름으로 채운다. 모르는 자리는 그대로 둔다(① 단계가 따로 실패시킨다). */
    static String fillPlaceholders(String sql) {
        Matcher matcher = PLACEHOLDER.matcher(sql);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String value = ROLE_PLACEHOLDERS.getOrDefault(matcher.group(1), matcher.group());
            matcher.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /** 줄 주석({@code --} 뒤)을 뗀 글. */
    static String withoutLineComments(String sql) {
        StringBuilder out = new StringBuilder(sql.length());
        for (String line : sql.split("\n", -1)) {
            int comment = line.indexOf("--");
            out.append(comment < 0 ? line : line.substring(0, comment))
                    .append('\n');
        }
        return out.toString();
    }

    private static String readText(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
