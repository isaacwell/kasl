package dev.isaacwell.kasl.repotools.checkpublicapi;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FrontendModules;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.Tools;

/**
 * 목록 파일을 읽고 쓴다.
 *
 * <p>
 * 지금 목록({@value #DIR}의 세 파일)은 커밋하는 생성 파일이다. 처음에는 {@code ./kasl-repo update public-api}가 만들고, 하나라도 있으면 그 뒤로는 빌드가 셋을 모두
 * 다시 만든다(백엔드 빌드의 {@code generatePublicApiList}가 {@code java.txt}와 {@code settings.txt}를, 프론트의 {@code npm run check}가
 * {@code frontend.txt}를). 파일이 하나도 없으면 빌드는 만들지 않는다.
 */
public final class PublicApiFiles {

    /** 지금 목록의 폴더. */
    public static final String DIR = "scripts/public-api";

    static final String JAVA = "java.txt";
    static final String FRONTEND = "frontend.txt";
    static final String SETTINGS = "settings.txt";
    static final List<String> NAMES = List.of(JAVA, FRONTEND, SETTINGS);

    /** 지금 목록을 처음 만들거나 다시 만드는 명령. */
    static final String UPDATE = "./kasl-repo update public-api";

    private static final String LIST_EXPORTS = "frontend/packages/kasl/scripts/list-exports.js";

    /** 명령을 돌리고 종료 코드를 받는다. 테스트는 가짜를 넣는다. */
    @FunctionalInterface
    interface Steps {

        int run(List<String> command, Path dir);
    }

    private PublicApiFiles() {
    }

    /** 지금 목록이 하나라도 있는가. */
    static boolean started(Path root) {
        return NAMES.stream()
                .anyMatch(name -> Files.exists(root.resolve(DIR)
                        .resolve(name)));
    }

    /** 목록 파일의 내용. {@code #} 줄과 빈 줄은 뺀다. */
    static List<String> read(Path file) throws IOException {
        return Files.readAllLines(file, StandardCharsets.UTF_8)
                .stream()
                .filter(line -> !line.isBlank() && !line.startsWith("#"))
                .toList();
    }

    /** 폴더의 세 목록. 없는 파일이 있으면 null. */
    static @Nullable Lists read(Path dir, List<String> missing) throws IOException {
        for (String name : NAMES) {
            if (!Files.isRegularFile(dir.resolve(name))) {
                missing.add(name);
            }
        }
        return missing.isEmpty()
                ? new Lists(read(dir.resolve(JAVA)), read(dir.resolve(FRONTEND)), read(dir.resolve(
                        SETTINGS)))
                : null;
    }

    /** 컴파일된 모듈에서 {@value #JAVA}와 {@value #SETTINGS}를 만든다. */
    static void writeBackend(Path root, Path dir) throws IOException {
        Map<String, Path> classes = new TreeMap<>();
        Map<String, Path> metadata = new TreeMap<>();
        for (String module : modules(root)) {
            Path build = root.resolve("backend")
                    .resolve(module)
                    .resolve("build");
            Path compiled = build.resolve("classes/java/main");
            if (!Files.isDirectory(compiled)) {
                throw DevToolException.fail("컴파일된 클래스가 없습니다: " + compiled);
            }
            classes.put(module, compiled);
            metadata.put(module, build.resolve(
                    "generated/kasl-configuration-metadata/META-INF/spring-configuration-metadata.json"));
        }
        List<String> exposures = PublicApiJava.exposures(classes);
        if (!exposures.isEmpty()) {
            throw DevToolException
                    .fail("사이트용 API에 사이트가 쓸 수 없는 KASL 타입(@ModuleApi, internal)이 나옵니다. 그 타입을 열거나, 드러내는 타입이나 메서드에 "
                            + "@ModuleApi를 붙이세요:\n  " + String.join("\n  ", exposures));
        }
        write(dir.resolve(JAVA), "사이트 코드가 쓸 수 있는 Java 타입과 멤버. 백엔드 빌드가 만드는 생성 파일입니다", PublicApiJava.lines(classes));
        write(dir.resolve(SETTINGS), "kasl.* 설정의 이름과 타입. 백엔드 빌드가 만드는 생성 파일입니다", PublicApiSettings.lines(metadata));
    }

    /** 목록에 드는 모듈: BOM을 뺀 {@code backend/kasl-*}. */
    static List<String> modules(Path root) throws IOException {
        try (Stream<Path> dirs = Files.list(root.resolve("backend"))) {
            return dirs.filter(dir -> Files.isRegularFile(dir.resolve("build.gradle.kts")))
                    .map(dir -> dir.getFileName()
                            .toString())
                    .filter(name -> name.startsWith("kasl-") && !name.equals("kasl-bom"))
                    .sorted()
                    .toList();
        }
    }

    /** 내용이 같으면 쓰지 않는다. 줄 끝은 OS와 관계없이 LF다. */
    private static void write(Path file, String title, List<String> lines) throws IOException {
        String text = "# " + title + ". 직접 고치지 마세요\n" + String.join("\n", lines) + "\n";
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (Files.isRegularFile(file) && Arrays.equals(Files.readAllBytes(file), bytes)) {
            return;
        }
        Files.createDirectories(file.getParent());
        Files.write(file, bytes);
    }

    /**
     * 모듈을 컴파일하고 세 목록을 {@code dir}에 만든다.
     *
     * @return 종료 코드
     */
    static int generate(Context context, Steps steps, Path dir) throws IOException {
        Path root = context.root();
        List<String> gradle = new ArrayList<>(List.of(Tools.gradlew(root)
                .toString(), "--quiet"));
        for (String module : modules(root)) {
            gradle.add(":" + module + ":classes");
        }
        int code = step(context, steps, gradle, root);
        if (code != Exit.OK) {
            return code;
        }
        writeBackend(root, dir);
        code = FrontendModules.ensure(root, root.resolve("frontend"), context.out(), Tools.npm(), steps::run);
        if (code != Exit.OK) {
            return code;
        }
        return step(context, steps, List.of("node", LIST_EXPORTS, "--out", dir.resolve(FRONTEND)
                .toString()), root);
    }

    /** 실제로 명령을 돌린다. */
    static int system(List<String> command, Path dir) {
        return Proc.of(command)
                .dir(dir)
                .run()
                .exitCode();
    }

    private static int step(Context context, Steps steps, List<String> command, Path dir) {
        context.out()
                .println("== " + String.join(" ", command));
        context.out()
                .flush();
        return steps.run(command, dir);
    }

    /**
     * 백엔드 빌드의 {@code generatePublicApiList}가 부른다. 목록이 아직 하나도 없으면 아무것도 하지 않는다.
     *
     * @param args
     *            저장소 루트
     */
    public static void main(String[] args) throws IOException {
        Path root = Path.of(args[0]);
        if (started(root)) {
            writeBackend(root, root.resolve(DIR));
        }
    }
}
