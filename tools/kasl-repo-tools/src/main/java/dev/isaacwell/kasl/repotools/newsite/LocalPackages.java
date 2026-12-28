package dev.isaacwell.kasl.repotools.newsite;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FrontendModules;
import dev.isaacwell.kasl.devtools.core.HostLocks;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.newsite.text.GuideText;
import dev.isaacwell.kasl.repotools.CheckoutId;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 패키지를 레지스트리에 배포하기 전에 새 사이트가 쓰는 KASL 패키지를 이 저장소에서 만든다: Maven 모듈과 Gradle 플러그인을 폴더 저장소({@value #REPO})에, 코어 프론트 패키지를 npm
 * 패키지 파일({@value #NPM})로. {@code ./kasl-repo build packages}, {@code ./kasl-repo new site}(질문 뒤 쓰기 전),
 * {@code ./kasl-repo test new-site}의 ②·⑤가 같은 코드를 쓴다.
 *
 * <ul>
 * <li>npm: {@code npm --prefix frontend run build -w @isaacwell/kasl} 뒤 {@code npm pack ./frontend/packages/kasl
 * ./frontend/packages/kasl-config --pack-destination build/npm}. 결과에 tgz 둘이 있고 코어의 tgz에
 * {@code package/dist/vite/index.js}가 있는지 본다.
 * <li>Gradle: 루트와 {@code backend/gradle-plugin}에서 {@code publishAllPublicationsToLocalRepository}. 결과에
 * {@code kasl-devtools}· {@code kasl-infra-tools}가 있는지 본다(만든 사이트의 {@code ./kasl}이 받는다).
 * <li>잠금({@link #lockName(Path)}, 작업 트리마다): {@code test new-site}는 기다려 잡고 끝까지 쥐며,
 * {@code build packages}·{@code new site}는 잡지 못하면 바로 멈춘다(한쪽이 쓰는 동안 다른 쪽이 패키지 파일을 다시 만들면 테스트 중인 사이트의 {@code npm ci}가 무결성
 * 오류로 실패한다).
 * <li>명령의 출력은 기록 파일에 남기고, 실패하면 그 파일을 알린다.
 * </ul>
 */
public final class LocalPackages {

    /** 폴더 저장소(저장소 루트 기준). */
    public static final String REPO = "build/repo";

    /** npm 패키지 파일 폴더(저장소 루트 기준). */
    public static final String NPM = "build/npm";

    /** 잡지 못했을 때의 문구. */
    public static final String BUSY = "다른 명령이 build/repo·build/npm을 쓰고 있습니다(./kasl-repo test new-site 등). 끝난 뒤 다시 실행하세요";

    /** 기다릴 때의 문구. */
    public static final String WAITING = "다른 명령이 build/repo·build/npm을 쓰고 있어 기다립니다";

    /** 만든 사이트의 {@code ./kasl}이 폴더 저장소에서 받는 모듈. */
    static final List<String> TOOL_MODULES = List.of("kasl-devtools", "kasl-infra-tools");

    /** 한 명령을 돌려 출력을 기록 파일에 남기고 종료 코드를 받는다. 테스트는 가짜를 넣는다. */
    @FunctionalInterface
    public interface Runner {

        /**
         * 명령을 돌린다.
         *
         * @param command
         *            명령
         * @param dir
         *            작업 폴더
         * @param log
         *            출력(표준 출력과 오류)을 남길 파일
         */
        int run(List<String> command, Path dir, Path log);
    }

    /**
     * 실패.
     *
     * @param message
     *            무엇이 실패했는지(기록 파일 포함)
     * @param log
     *            볼 기록 파일. 없으면 null
     */
    public record Failure(String message, @Nullable Path log) {
    }

    /**
     * 준비 설정.
     *
     * @param root
     *            KASL 저장소 루트
     * @param logs
     *            기록 파일을 둘 폴더
     * @param daemon
     *            Gradle 데몬을 쓰는가({@code test new-site}는 쓰지 않는다)
     * @param skipCoreBuild
     *            코어 프론트 패키지를 다시 빌드하지 않고 지금의 dist를 묶는가({@code KASL_CHECK_SKIP_CORE_BUILD=1})
     */
    public record Settings(Path root, Path logs, boolean daemon, boolean skipCoreBuild) {
    }

    private LocalPackages() {
    }

    /** 작업 트리마다의 잠금 이름. */
    public static String lockName(Path root) {
        return "local-packages-" + CheckoutId.of(root);
    }

    /** 실제로 돌리는 {@link Runner}. */
    public static int system(List<String> command, Path dir, Path log) {
        return Proc.of(command)
                .dir(dir)
                .stdout(Sink.file(log))
                .mergeStderr()
                .run()
                .exitCode();
    }

    /**
     * npm 패키지 파일을 만든다.
     *
     * @return 실패. 통과하면 null
     */
    public static @Nullable Failure npm(Settings settings, PrintStream out, Runner runner) throws IOException {
        Path root = settings.root();
        Path npmDir = root.resolve(NPM);
        Files.createDirectories(settings.logs());
        if (settings.skipCoreBuild()) {
            out.println(GuideText.fold("코어 프론트 패키지를 다시 빌드하지 않고 지금의 dist를 묶습니다 (KASL_CHECK_SKIP_CORE_BUILD=1)"));
        } else {
            out.println("코어 프론트 패키지를 빌드합니다 (npm run build -w @isaacwell/kasl)");
            out.flush();
            Path log = settings.logs()
                    .resolve("core-frontend-build.log");
            if (runner.run(List.of(Tools.npm(), "--prefix", root.resolve("frontend")
                    .toString(), "run", "build", "-w", "@isaacwell/kasl"), root, log) != 0) {
                return new Failure("코어 프론트 패키지 빌드 (기록: " + log + ")", log);
            }
        }
        Files.createDirectories(npmDir);
        out.println("npm 패키지 파일을 묶습니다 (" + NPM + ")");
        out.flush();
        // 묶기만 한다(패키지 폴더에 아무것도 쓰지 않는다)
        Path packLog = settings.logs()
                .resolve("npm-pack.log");
        if (runner.run(List.of(Tools.npm(), "pack", "./frontend/packages/kasl", "./frontend/packages/kasl-config",
                "--pack-destination", npmDir.toString(), "--silent"), root, packLog) != 0) {
            return new Failure("npm pack (기록: " + packLog + ")", packLog);
        }
        String version = npmVersion(root);
        for (String name : List.of("isaacwell-kasl-" + version + ".tgz", "isaacwell-kasl-config-" + version + ".tgz")) {
            Path file = npmDir.resolve(name);
            if (!Files.isRegularFile(file) || Files.size(file) == 0) {
                return new Failure("패키지 파일이 없습니다: " + name, null);
            }
        }
        if (!tarEntries(npmDir.resolve("isaacwell-kasl-" + version + ".tgz")).contains("package/dist/vite/index.js")) {
            return new Failure("패키지 파일에 빌드 결과(dist)가 없습니다. 코어 프론트 패키지를 먼저 빌드하세요", null);
        }
        List<String> names = new ArrayList<>();
        try (Stream<Path> files = Files.list(npmDir)) {
            files.map(file -> file.getFileName()
                    .toString())
                    .filter(name -> name.endsWith(".tgz"))
                    .sorted()
                    .forEach(names::add);
        }
        out.println("패키지 파일: " + String.join(" ", names));
        return null;
    }

    /**
     * KASL 모듈과 Gradle 플러그인을 폴더 저장소에 배포한다.
     *
     * @return 실패. 통과하면 null
     */
    public static @Nullable Failure gradle(Settings settings, PrintStream out, Runner runner) throws IOException {
        Path root = settings.root();
        Files.createDirectories(settings.logs());
        String gradlew = root.resolve(Os.isWindows() ? "gradlew.bat" : "gradlew")
                .toString();
        List<String> options = new ArrayList<>();
        if (!settings.daemon()) {
            options.add("--no-daemon");
        }
        options.add("--quiet");
        options.add("publishAllPublicationsToLocalRepository");
        out.println("KASL 모듈과 Gradle 플러그인을 폴더 저장소에 배포합니다 (" + REPO + ")");
        out.flush();
        Path log = settings.logs()
                .resolve("publish.log");
        List<String> command = new ArrayList<>(List.of(gradlew));
        command.addAll(options);
        if (runner.run(command, root, log) != 0) {
            return new Failure("KASL 모듈 배포 (기록: " + log + ")", log);
        }
        Path pluginLog = settings.logs()
                .resolve("publish-plugin.log");
        if (runner.run(command, root.resolve("backend/gradle-plugin"), pluginLog) != 0) {
            return new Failure("Gradle 플러그인 배포 (기록: " + pluginLog + ")", pluginLog);
        }
        Path group = root.resolve(REPO)
                .resolve("dev/isaacwell/kasl");
        for (String module : TOOL_MODULES) {
            if (!Files.isDirectory(group.resolve(module))) {
                return new Failure("폴더 저장소에 " + module + "가 없습니다(만든 사이트의 ./kasl이 받지 못합니다)", null);
            }
        }
        List<String> modules = new ArrayList<>();
        try (Stream<Path> children = Files.list(group)) {
            children.filter(Files::isDirectory)
                    .map(path -> path.getFileName()
                            .toString())
                    .sorted()
                    .forEach(modules::add);
        }
        out.println("배포한 모듈: " + String.join(" ", modules));
        return null;
    }

    /**
     * 명령({@code build packages}, {@code new site})의 준비: npm 부분은 프론트 의존성이 없으면 먼저 설치하고, 잠금을 기다리지 않고 잡아 고른 부분을 만든다(데몬을
     * 쓴다). 잡지 못하면 {@link #BUSY}를 알리고 실패다.
     *
     * @param gradle
     *            폴더 저장소를 만드는가
     * @param npm
     *            npm 패키지 파일을 만드는가
     * @param installer
     *            {@code npm ci}를 돌린다
     * @return 종료 코드
     */
    public static int prepare(Path root, PrintStream out, PrintStream err, boolean gradle, boolean npm, Runner runner,
            FrontendModules.Installer installer) {
        if (!gradle && !npm) {
            return Exit.OK;
        }
        if (npm) {
            int installed = FrontendModules.ensure(root, root.resolve("frontend"), out, Tools.npm(), installer);
            if (installed != Exit.OK) {
                err.println("프론트 의존성 설치가 실패했습니다: " + String.join(" ", FrontendModules.ciCommand(Tools.npm())));
                return Exit.FAIL;
            }
        }
        Settings settings = new Settings(root, root.resolve("build/local-packages"), true, false);
        Optional<Optional<Failure>> result = HostLocks.tryCall(lockName(root), () -> {
            try {
                Failure failure = npm ? npm(settings, out, runner) : null;
                if (failure == null && gradle) {
                    failure = gradle(settings, out, runner);
                }
                return Optional.ofNullable(failure);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        if (result.isEmpty()) {
            err.println(BUSY);
            return Exit.FAIL;
        }
        Optional<Failure> failure = result.get();
        if (failure.isPresent()) {
            err.println("KASL 패키지 준비가 실패했습니다: " + failure.get()
                    .message());
            if (Os.isWindows()) {
                err.println(GuideText.fold("이미 만든 사이트의 Gradle이나 앱이 build/repo의 jar를 열고 있을 수 있습니다. 그 사이트에서 ./kasl stop과 "
                        + "./gradlew --stop을 실행한 뒤 다시 실행하세요"));
            }
            return Exit.FAIL;
        }
        return Exit.OK;
    }

    /** {@link #prepare}를 실제 명령으로 돌린다. */
    public static int prepare(Path root, PrintStream out, PrintStream err, boolean gradle, boolean npm) {
        return prepare(root, out, err, gradle, npm, LocalPackages::system, (command, dir) -> Proc.of(command)
                .dir(dir)
                .run()
                .exitCode());
    }

    /** 코어 프론트 패키지의 버전({@code frontend/packages/kasl/package.json}). */
    public static String npmVersion(Path root) {
        Path file = root.resolve("frontend/packages/kasl/package.json");
        try {
            JsonNode json = new ObjectMapper().readTree(Files.readString(file));
            return json.path("version")
                    .asString("");
        } catch (IOException e) {
            throw new UncheckedIOException("읽지 못했습니다: " + file, e);
        }
    }

    /** tgz 안의 파일 이름. 읽지 못하면 빈 목록. */
    public static Set<String> tarEntries(Path tgz) {
        Set<String> names = new TreeSet<>();
        if (!Files.isRegularFile(tgz)) {
            return names;
        }
        try (InputStream file = Files.newInputStream(tgz);
                TarArchiveInputStream tar = new TarArchiveInputStream(new GZIPInputStream(file))) {
            TarArchiveEntry entry;
            while ((entry = tar.getNextEntry()) != null) {
                names.add(entry.getName());
            }
        } catch (IOException e) {
            // 읽지 못하면 빈 목록
        }
        return names;
    }
}
