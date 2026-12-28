package dev.isaacwell.kasl.repotools.dependencylocks;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import dev.isaacwell.kasl.devtools.core.Alias;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.CommandAction;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.text.GuideText;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * KASL 저장소의 {@code check dependency-locks}와 {@code update dependency-locks}. 의존성을 바꿀 때 함께 고칠 파일을 한 명령으로 다룬다.
 *
 * <pre>
 *   ./kasl-repo update dependency-locks [backend | frontend] [--accept-changed-checksums]
 *       backend:  ① ./gradlew --dependency-verification lenient --write-locks kaslResolveLockGraph (Gradle 잠금 파일. 의존성 그래프만 푼다)
 *                 ② 빈 Gradle 캐시로 의존성 검증 파일 두 개를 다시 만든다({@link VerificationMetadata})
 *                 ③ ./gradlew --dependency-verification strict kaslResolveLockFiles (모든 설정의 파일을 엄격한 검증으로 받는다)
 *       frontend: frontend/에서 npm install (package-lock.json)
 *   ./kasl-repo check dependency-locks [backend | frontend] [--force] [--keep]
 *       backend:  빈 Gradle 캐시로 의존성 검증 파일에 빠진 항목·달라진 체크섬이 없는지(쓰지 않는다)
 *       frontend: package.json·package-lock.json을 임시 폴더에 복사해 npm install --package-lock-only로 다시 쓴 잠금 파일이 원래와 같은지
 * </pre>
 *
 * <ul>
 * <li>대상을 적지 않으면 백엔드 다음 프론트를 차례로 돈다. 백엔드가 실패하면 멈춘다.
 * <li>백엔드의 잠금 파일과 검증 파일을 따로 고르는 옵션은 두지 않는다: 하나만 고치고 다른 것을 빠뜨리지 않게 한다.
 * <li>① 잠금 파일을 쓸 때는 검증을 느슨하게(lenient) 둔다: 새로 더한 의존성은 아직 검증 파일에 없어 엄격하면 실패한다. 검증이 느슨한 동안 도는 코드를 줄이려고 빌드를 돌리지 않고, init
 * 스크립트가 더한 작업({@code kaslResolveLockGraph})으로 의존성 그래프만 푼다. 컴파일·테스트를 돌리지 않고 jar도 받지 않는다. 다만 빌드 스크립트와 포함 빌드(Gradle 플러그인)는
 * Gradle이 늘 읽고 적용한다. 모든 프로젝트의 풀 수 있는 설정을 모두 풀므로, 커버리지의 jacoco처럼 빌드가 늘 풀지는 않는 설정도 잠금 파일에 들어간다.
 * <li>② 검증 파일은 이 PC의 캐시가 아니라 빈 캐시로 새로 받아 만든다. 이미 적힌 산출물의 체크섬이 달라졌으면 파일을 바꾸지 않고
 * 실패한다({@code --accept-changed-checksums}로만 덮어쓴다).
 * <li>③ 마지막에 같은 init 스크립트의 {@code kaslResolveLockFiles}로 모든 설정의 파일을 엄격한 검증으로 받는다. 이 PC의 캐시에 든 산출물이 새 검증 파일과 맞는지, 잠금 파일이
 * 의존성과 맞는지를 확인한다. 어느 단계든 실패하면 그 코드로 끝난다.
 * <li>프론트 검사는 {@code npm ci --dry-run}을 쓰지 않는다: package.json에서 뺀 의존성이 잠금 파일에 남아 있어도 통과하기 때문이다. 대신 package.json,
 * package-lock.json, {@code .npmrc}, 워크스페이스의 package.json을 {@code build/check-dependency-locks-frontend}에 복사해
 * {@code npm install --package-lock-only}로 잠금 파일을 다시 쓰고(설치·스크립트 없음, 캐시를 먼저 쓴다) 원래 것과 JSON으로 비교한다. npm이 레지스트리에 닿지 못해
 * 실패하면 불일치가 아니라 "확인하지 못했습니다"(종료 코드 4)다. 임시 폴더는 언제나 지운다.
 * <li>띄우는 Gradle·npm에는 출판 서명 키 환경 변수({@link #SIGNING_ENV})를 넘기지 않는다: 키가 있는 PC에서 돌려도 키가 없는 PC와 같은 잠금 파일·검증 파일이 된다.
 * </ul>
 */
public final class DependencyLocksCommand implements CommandAction {

    /** 하는 일. */
    public enum Mode {
        CHECK, UPDATE
    }

    /** 대상을 적지 않았을 때 {@link Alias}가 넘기는 인자. 사용자가 적는 인자와 겹치지 않는 문자열이다. */
    static final String BOTH = "<both>";

    static final String BACKEND = "backend";

    static final String FRONTEND = "frontend";

    static final String ACCEPT_CHANGED = "--accept-changed-checksums";

    static final String CHECK_USAGE = """
            사용법: ./kasl-repo check dependency-locks [backend | frontend] [--force] [--keep]
              ./kasl-repo check dependency-locks            백엔드 뒤에 프론트
              ./kasl-repo check dependency-locks backend    빈 Gradle 캐시로 의존성 검증 파일에 빠진 항목·달라진 체크섬이 없는지(몇 분. 입력이 마지막 통과 때와 같으면 바로 끝납니다)
              ./kasl-repo check dependency-locks frontend   package-lock.json이 package.json과 맞는지(임시 폴더에서 npm install --package-lock-only로 다시 써 비교합니다)
              --force   백엔드: 입력이 마지막 통과 때와 같아도 다시 확인합니다
              --keep    백엔드: 복사본과 임시 Gradle 캐시를 지우지 않고 남깁니다(build/check-verification-metadata)""";

    static final String UPDATE_USAGE = """
            사용법: ./kasl-repo update dependency-locks [backend | frontend] [--accept-changed-checksums]
              ./kasl-repo update dependency-locks            백엔드 뒤에 프론트
              ./kasl-repo update dependency-locks backend    Gradle 잠금 파일(의존성 그래프만 느슨한 검증으로 풉니다) → 빈 Gradle 캐시로 의존성 검증 파일 → 엄격한 검증으로 모든 설정의 파일 받기(몇 분)
              ./kasl-repo update dependency-locks frontend   frontend/에서 npm install로 package-lock.json을 다시 씁니다
              --accept-changed-checksums   백엔드: 이미 적힌 산출물의 체크섬이 달라졌어도 검증 파일을 바꿉니다(이유를 확인한 뒤에만)""";

    /** 백엔드 갱신이 끝난 뒤 할 일. */
    static final String AFTER_BACKEND = "다음: git diff로 잠금 파일·검증 파일의 새 항목이 바꾼 의존성과 맞는지 보고, 새 항목의 sha256을 출처와 대조한 뒤 함께 커밋하세요"
            + "(docs/dev-setup/daily-work.md \"의존성을 바꿀 때\")";

    /**
     * 이 명령이 띄우는 하위 프로세스(Gradle, npm)에서 빼는 환경 변수: 출판 서명 키와 그 암호. {@code gradle/kasl-publishing.gradle.kts}는 키가 있을 때만
     * signing 플러그인을 붙인다. 그러면 Kotlin Gradle 플러그인이 쓰지도 않는 Bouncy Castle 구성을 더해, 검증 파일에 필요 없는 항목이 들어가고 키가 없는 PC와 결과가 달라진다.
     */
    static final List<String> SIGNING_ENV = List.of("KASL_SIGNING_KEY", "KASL_SIGNING_PASSWORD");

    /** 잠금 파일을 쓰고 확인하는 init 스크립트. 사용자의 빌드 파일을 고치지 않고 모든 프로젝트와 포함 빌드에 작업 둘을 더한다. */
    static final String INIT_SCRIPT = """
            // ./kasl-repo update dependency-locks backend가 잠시 쓰는 init 스크립트. 끝나면 지운다.
            // kaslResolveLockGraph: 풀 수 있는 설정의 의존성 그래프만 푼다(--write-locks와 함께. 파일은 받지 않는다)
            // kaslResolveLockFiles: 풀 수 있는 설정의 파일까지 받는다(엄격한 의존성 검증과 함께)
            allprojects {
                def graph = tasks.register("kaslResolveLockGraph") {
                    notCompatibleWithConfigurationCache("설정을 실행할 때 풉니다")
                    doLast {
                        project.configurations.findAll { it.canBeResolved }.each { it.incoming.resolutionResult.allComponents }
                    }
                }
                def files = tasks.register("kaslResolveLockFiles") {
                    notCompatibleWithConfigurationCache("설정을 실행할 때 풉니다")
                    doLast {
                        project.configurations.findAll { it.canBeResolved }.each { it.incoming.files.files }
                    }
                }
                if (project == rootProject) {
                    graph.configure { dependsOn(gradle.includedBuilds.collect { it.task(":kaslResolveLockGraph") }) }
                    files.configure { dependsOn(gradle.includedBuilds.collect { it.task(":kaslResolveLockFiles") }) }
                }
            }
            """;

    /** init 스크립트를 두는 곳(끝나면 폴더째 지운다). */
    static final String INIT_SCRIPT_DIR = "build/update-dependency-locks";

    /** 프론트 검사의 임시 폴더(끝나면 지운다). */
    static final String FRONTEND_WORK = "build/check-dependency-locks-frontend";

    /** 프론트 잠금 파일을 다시 쓰는 명령(설치·스크립트·감사 없이, 캐시를 먼저 쓴다). */
    static final List<String> LOCK_ONLY = List.of("install", "--package-lock-only", "--ignore-scripts", "--no-audit",
            "--no-fund", "--prefer-offline");

    /** 레지스트리에 닿지 못한 npm 오류 코드(이것이면 잠금 파일이 맞는지 알 수 없다). */
    static final Set<String> NETWORK_CODES = Set.of("ENOTFOUND", "EAI_AGAIN", "ECONNREFUSED", "ECONNRESET", "ETIMEDOUT",
            "ESOCKETTIMEDOUT", "ERR_SOCKET_TIMEOUT", "ENETUNREACH", "EHOSTUNREACH", "ENOTCACHED", "EPROTO", "E500",
            "E502", "E503", "E504", "E429", "UNABLE_TO_GET_ISSUER_CERT_LOCALLY", "SELF_SIGNED_CERT_IN_CHAIN",
            "CERT_HAS_EXPIRED");

    private static final Pattern NPM_ERROR_CODE = Pattern.compile("(?m)^npm (?:error|ERR!) code (\\S+)");

    private static final ObjectMapper JSON = new ObjectMapper();

    /** 차이를 보일 때의 최대 줄 수. */
    private static final int MAX_DIFF_LINES = 20;

    /** 한 단계를 돌리고 종료 코드를 받는다. 테스트는 가짜를 넣어 명령줄을 비교한다. */
    @FunctionalInterface
    public interface Steps {

        /**
         * 명령 하나를 돌린다.
         *
         * @param command
         *            명령
         * @param dir
         *            작업 폴더
         */
        int run(List<String> command, Path dir);
    }

    /** 의존성 검증 파일 검사·갱신({@link VerificationMetadata#run}). 테스트는 가짜를 넣는다. */
    @FunctionalInterface
    public interface Verification {

        int run(Path root, PrintStream out, boolean write, boolean force, boolean keep, boolean acceptChanged)
                throws IOException;
    }

    /** npm 명령을 돌리고 종료 코드와 출력(표준 출력과 오류)을 받는다. 테스트는 가짜를 넣는다. */
    @FunctionalInterface
    public interface Npm {

        NpmResult run(List<String> command, Path dir);
    }

    /** npm의 종료 코드와 출력. */
    public record NpmResult(int exitCode, String output) {
    }

    private record Options(boolean force, boolean keep, boolean acceptChanged) {
    }

    private final Mode mode;

    private final Steps steps;

    private final Verification verification;

    private final Npm npm;

    private final boolean windows;

    public DependencyLocksCommand(Mode mode) {
        this(mode, DependencyLocksCommand::system, VerificationMetadata::run, DependencyLocksCommand::systemNpm,
                Os.isWindows());
    }

    DependencyLocksCommand(Mode mode, Steps steps, Verification verification, Npm npm, boolean windows) {
        this.mode = mode;
        this.steps = steps;
        this.verification = verification;
        this.npm = npm;
        this.windows = windows;
    }

    /** 등록할 경로: {@code update dependency-locks…}(빌드와 테스트 구역). */
    public static List<Command> updateCommands() {
        Set<Workspace.Kind> kasl = EnumSet.of(Workspace.Kind.KASL);
        DependencyLocksCommand update = new DependencyLocksCommand(Mode.UPDATE);
        return List.of(
                new Alias("update dependency-locks", update, List.of(BOTH),
                        "의존성을 바꾼 뒤 잠금 파일을 다시 씁니다(백엔드: Gradle 잠금 파일과 검증 파일, 프론트: package-lock.json)",
                        UPDATE_USAGE, Section.BUILD_TEST, kasl),
                new Alias("update dependency-locks backend", update, List.of(BACKEND),
                        "Gradle 잠금 파일과 의존성 검증 파일(빈 Gradle 캐시)을 다시 쓰고 엄격한 검증으로 확인합니다", UPDATE_USAGE,
                        Section.BUILD_TEST, kasl),
                new Alias("update dependency-locks frontend", update, List.of(FRONTEND),
                        "frontend/의 package-lock.json을 다시 씁니다(npm install)", UPDATE_USAGE, Section.BUILD_TEST, kasl));
    }

    /** 등록할 경로: {@code check dependency-locks…}(검사 구역). */
    public static List<Command> checkCommands() {
        Set<Workspace.Kind> kasl = EnumSet.of(Workspace.Kind.KASL);
        DependencyLocksCommand check = new DependencyLocksCommand(Mode.CHECK);
        return List.of(new Alias("check dependency-locks", check, List.of(BOTH), "잠금 파일이 의존성과 맞는지 확인합니다(백엔드 뒤에 프론트)",
                CHECK_USAGE, Section.CHECK, kasl),
                new Alias("check dependency-locks backend", check, List.of(BACKEND),
                        "빈 Gradle 캐시로 빌드해 의존성 검증 파일에 빠진 항목이 없는지 확인합니다", CHECK_USAGE, Section.CHECK,
                        kasl),
                new Alias("check dependency-locks frontend", check, List.of(FRONTEND),
                        "package-lock.json이 package.json과 맞는지 확인합니다(설치하지 않습니다)", CHECK_USAGE, Section.CHECK, kasl));
    }

    @Override
    public int run(Context context, List<String> args) throws IOException {
        String target = args.isEmpty() ? BOTH : args.getFirst();
        List<String> rest = args.isEmpty() ? List.of() : args.subList(1, args.size());
        Options options = parse(target, rest);
        Path root = context.root();
        return switch (target) {
            case BACKEND -> backend(context, root, options);
            case FRONTEND -> frontend(context, root);
            case BOTH -> {
                int code = backend(context, root, options);
                yield code != Exit.OK ? code : frontend(context, root);
            }
            default -> throw DevToolException.usage("모르는 대상: " + target + " (backend 또는 frontend)\n" + usage());
        };
    }

    private Options parse(String target, List<String> rest) {
        boolean force = false;
        boolean keep = false;
        boolean acceptChanged = false;
        for (String arg : rest) {
            boolean known = mode == Mode.CHECK
                    ? arg.equals("--force") || arg.equals("--keep")
                    : arg.equals(ACCEPT_CHANGED) && !target.equals(FRONTEND);
            if (!known) {
                throw DevToolException.usage("모르는 인자: " + arg + "\n" + usage());
            }
            force |= arg.equals("--force");
            keep |= arg.equals("--keep");
            acceptChanged |= arg.equals(ACCEPT_CHANGED);
        }
        return new Options(force, keep, acceptChanged);
    }

    private String usage() {
        return mode == Mode.CHECK ? CHECK_USAGE : UPDATE_USAGE;
    }

    private int backend(Context context, Path root, Options options) throws IOException {
        PrintStream out = context.out();
        if (mode == Mode.CHECK) {
            out.println("== 백엔드: 의존성 검증 파일(빈 Gradle 캐시)");
            out.flush();
            return verification.run(root, out, false, options.force(), options.keep(), false);
        }
        Path initDir = root.resolve(INIT_SCRIPT_DIR);
        Path init = initDir.resolve("resolve-locks.init.gradle");
        FileOps.deleteRecursively(initDir);
        Files.createDirectories(initDir);
        Files.writeString(init, INIT_SCRIPT, StandardCharsets.UTF_8);
        try {
            out.println("== 백엔드 ①: Gradle 잠금 파일(느슨한 검증, 의존성 그래프만 풉니다)");
            int code = step(context, gradle(root, init, "lenient", "--write-locks", "kaslResolveLockGraph"), root);
            if (code != Exit.OK) {
                out.println("잠금 파일을 쓰지 못했습니다. 위 기록에서 실패한 곳을 고친 뒤 다시 실행하세요");
                return code;
            }
            out.println("== 백엔드 ②: 의존성 검증 파일을 빈 Gradle 캐시로 다시 만듭니다");
            out.flush();
            code = verification.run(root, out, true, true, false, options.acceptChanged());
            if (code != Exit.OK) {
                return code;
            }
            out.println(GuideText.fold("== 백엔드 ③: 엄격한 검증으로 모든 설정의 파일을 받습니다(잠금 파일과 검증 파일 확인)"));
            code = step(context, gradle(root, init, "strict", "kaslResolveLockFiles"), root);
            if (code != Exit.OK) {
                out.println(GuideText.fold("엄격한 검증이 실패했습니다: 이 PC의 Gradle 캐시에 든 산출물이 검증 파일과 다르거나 잠금 파일이 의존성과 맞지 않습니다"
                        + "(보고서: build/reports/dependency-verification/). 원인을 확인하기 전에는 커밋하지 마세요"));
                return code;
            }
            out.println(AFTER_BACKEND);
            return Exit.OK;
        } finally {
            FileOps.deleteRecursively(initDir);
        }
    }

    private List<String> gradle(Path root, Path init, String verificationMode, String... tasks) {
        List<String> command = new ArrayList<>(List.of(root.resolve(windows ? "gradlew.bat" : "gradlew")
                .toString(), "--no-configuration-cache", "--dependency-verification", verificationMode, "--init-script",
                init.toString()));
        command.addAll(List.of(tasks));
        return command;
    }

    private int frontend(Context context, Path root) throws IOException {
        Path dir = root.resolve("frontend");
        if (mode == Mode.UPDATE) {
            return step(context, List.of(Tools.npm(), "install"), dir);
        }
        return checkFrontend(context.out(), dir, root.resolve(FRONTEND_WORK));
    }

    /** 프론트 잠금 파일 검사. 임시 폴더 {@code work}는 언제나 지운다. */
    int checkFrontend(PrintStream out, Path dir, Path work) throws IOException {
        out.println(GuideText
                .fold("== 프론트: package-lock.json이 package.json과 맞는지(임시 폴더에서 npm install --package-lock-only)"));
        out.flush();
        Path lock = dir.resolve("package-lock.json");
        if (!Files.isRegularFile(lock)) {
            out.println(GuideText
                    .fold("frontend/package-lock.json이 없습니다. 만들기: ./kasl-repo update dependency-locks frontend"));
            return Exit.FAIL;
        }
        FileOps.deleteRecursively(work);
        try {
            copyManifests(dir, work);
            List<String> command = new ArrayList<>(List.of(Tools.npm()));
            command.addAll(LOCK_ONLY);
            NpmResult result = npm.run(command, work);
            if (result.exitCode() != Exit.OK) {
                tailTo(out, result.output());
                Matcher matcher = NPM_ERROR_CODE.matcher(result.output());
                String code = matcher.find() ? matcher.group(1) : "";
                if (NETWORK_CODES.contains(code)) {
                    out.println(GuideText.fold(
                            "frontend/package-lock.json이 package.json과 맞는지 확인하지 못했습니다: npm이 레지스트리에 닿지 못했습니다(" + code
                                    + "). 네트워크를 확인한 뒤 다시 실행하세요"));
                    return Exit.ENVIRONMENT;
                }
                out.println(GuideText.fold(
                        "frontend/package-lock.json이 package.json과 맞는지 확인하지 못했습니다: npm이 package.json의 의존성을 풀지 못했습니다"
                                + (code.isEmpty() ? "" : "(" + code + ")") + ". 위 npm 출력의 원인을 고치세요"));
                return Exit.FAIL;
            }
            List<String> differences = differences(read(lock), read(work.resolve("package-lock.json")));
            if (differences.isEmpty()) {
                out.println("frontend/package-lock.json이 package.json과 맞습니다");
                return Exit.OK;
            }
            out.println(GuideText.fold(String.format(
                    "frontend/package-lock.json이 package.json과 맞지 않습니다(다시 쓰면 달라지는 곳 %d개):", differences.size())));
            differences.stream()
                    .limit(MAX_DIFF_LINES)
                    .forEach(line -> out.println("  " + line));
            if (differences.size() > MAX_DIFF_LINES) {
                out.printf("  … 외 %d개%n", differences.size() - MAX_DIFF_LINES);
            }
            out.println("고치기: ./kasl-repo update dependency-locks frontend");
            return Exit.FAIL;
        } finally {
            FileOps.deleteRecursively(work);
        }
    }

    /** package.json, package-lock.json, .npmrc와 워크스페이스의 package.json을 같은 상대 경로로 복사한다. */
    static void copyManifests(Path dir, Path work) throws IOException {
        Files.createDirectories(work);
        for (String name : List.of("package.json", "package-lock.json", ".npmrc")) {
            if (Files.isRegularFile(dir.resolve(name))) {
                Files.copy(dir.resolve(name), work.resolve(name));
            }
        }
        JsonNode workspaces = read(dir.resolve("package.json")).path("workspaces");
        if (workspaces.isMissingNode()) {
            return;
        }
        if (!workspaces.isArray()) {
            throw DevToolException.fail("frontend/package.json의 workspaces는 경로의 배열만 읽습니다");
        }
        for (JsonNode entry : workspaces) {
            String pattern = entry.asString();
            List<Path> packages = new ArrayList<>();
            if (pattern.endsWith("/*") && !pattern.substring(0, pattern.length() - 2)
                    .contains("*")) {
                Path parent = dir.resolve(pattern.substring(0, pattern.length() - 2));
                if (Files.isDirectory(parent)) {
                    try (Stream<Path> children = Files.list(parent)) {
                        children.sorted()
                                .forEach(packages::add);
                    }
                }
            } else if (!pattern.contains("*")) {
                packages.add(dir.resolve(pattern));
            } else {
                throw DevToolException
                        .fail("frontend/package.json의 workspaces에서 읽지 못하는 모양: " + pattern + "(경로나 폴더/*만)");
            }
            for (Path pkg : packages) {
                Path manifest = pkg.resolve("package.json");
                if (Files.isRegularFile(manifest)) {
                    Path target = work.resolve(dir.relativize(manifest));
                    Files.createDirectories(target.getParent());
                    Files.copy(manifest, target);
                }
            }
        }
    }

    /**
     * 두 잠금 파일의 차이를 사람이 읽을 줄로 만든다. {@code packages}의 항목마다 더해짐(+), 빠짐(-), 바뀜(~, 버전이 다르면 버전을 함께)을 적고, 그 밖의 필드가 다르면 필드 이름을
     * 적는다.
     */
    static List<String> differences(JsonNode before, JsonNode after) {
        List<String> lines = new ArrayList<>();
        JsonNode beforePackages = before.path("packages");
        JsonNode afterPackages = after.path("packages");
        Set<String> keys = new TreeSet<>();
        keys.addAll(beforePackages.propertyNames());
        keys.addAll(afterPackages.propertyNames());
        for (String key : keys) {
            String name = key.isEmpty() ? "(루트 package.json)" : key;
            JsonNode a = beforePackages.get(key);
            JsonNode b = afterPackages.get(key);
            if (a == null && b != null) {
                lines.add("+ " + name + " " + b.path("version")
                        .asString(""));
            } else if (a != null && b == null) {
                lines.add("- " + name + " " + a.path("version")
                        .asString(""));
            } else if (a != null && !a.equals(b)) {
                String from = a.path("version")
                        .asString("");
                String to = b.path("version")
                        .asString("");
                lines.add("~ " + name + (from.equals(to) ? " (의존성 선언이나 메타데이터)" : " " + from + " → " + to));
            }
        }
        Set<String> fields = new TreeSet<>();
        fields.addAll(before.propertyNames());
        fields.addAll(after.propertyNames());
        for (String field : fields) {
            if (!field.equals("packages") && !before.path(field)
                    .equals(after.path(field))) {
                lines.add("~ " + field);
            }
        }
        return lines;
    }

    private static JsonNode read(Path file) {
        try {
            return JSON.readTree(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | JacksonException e) {
            throw DevToolException.fail(file + "을 JSON으로 읽지 못했습니다: " + e.getMessage());
        }
    }

    private static void tailTo(PrintStream out, String output) {
        List<String> lines = output.lines()
                .toList();
        lines.subList(Math.max(0, lines.size() - 30), lines.size())
                .forEach(out::println);
    }

    private int step(Context context, List<String> command, Path dir) {
        context.out()
                .println("== " + String.join(" ", command));
        context.out()
                .flush();
        return steps.run(command, dir);
    }

    /** {@link #SIGNING_ENV}를 물려주지 않게 한다. */
    static Proc withoutSigningKey(Proc proc) {
        SIGNING_ENV.forEach(proc::envRemove);
        return proc;
    }

    private static int system(List<String> command, Path dir) {
        return withoutSigningKey(Proc.of(command))
                .dir(dir)
                .run()
                .exitCode();
    }

    private static NpmResult systemNpm(List<String> command, Path dir) {
        ProcResult result = Proc.of(command)
                .dir(dir)
                .capture()
                .mergeStderr()
                .run();
        return new NpmResult(result.exitCode(), result.stdout());
    }

    /** 테스트용: 이 클래스가 쓰는 JSON 읽기. */
    static JsonNode json(String text) {
        return JSON.readTree(text);
    }
}
