package dev.isaacwell.kasl.devtools.core;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

/**
 * 외부 도구 찾기({@code command -v}).
 *
 * <pre>{@code
 * Tools.require("podman"); // 없으면 "도구가 없습니다: podman"으로 멈춘다
 * Optional<Path> squawk = Tools.find("squawk"); // 없으면 건너뛴 검사로 적는다
 * if (squawk.isEmpty()) {
 *     Skips.report(out, "스키마 변경 SQL 린트", "squawk가 설치돼 있지 않습니다");
 * }
 * Path gradlew = Tools.gradlew(root); // gradlew 또는 gradlew.bat
 * String npm = Tools.npm(); // npm 또는 npm.cmd
 * }</pre>
 *
 * Windows에서는 {@code PATHEXT}({@code .COM;.EXE;.BAT;.CMD}…)의 확장자를 붙여 찾는다.
 */
public final class Tools {

    private Tools() {
    }

    /** {@code PATH}에서 도구를 찾는다. */
    public static Optional<Path> find(String name) {
        return find(name, System.getenv(), Os.current());
    }

    /** 환경과 OS를 주고 찾는다. 테스트가 쓴다. */
    static Optional<Path> find(String name, Map<String, String> env, Os os) {
        String path = env.get("PATH");
        if (path == null && os == Os.WINDOWS) {
            path = env.get("Path");
        }
        if (path == null || path.isEmpty()) {
            return Optional.empty();
        }
        List<String> suffixes = suffixes(name, env, os);
        String separator = os == Os.WINDOWS ? ";" : File.pathSeparator;
        for (String entry : path.split(separator, -1)) {
            if (entry.isEmpty()) {
                continue;
            }
            for (String suffix : suffixes) {
                Path candidate = Path.of(entry, name + suffix);
                if (Files.isRegularFile(candidate) && (os == Os.WINDOWS || Files.isExecutable(candidate))) {
                    return Optional.of(candidate);
                }
            }
        }
        return Optional.empty();
    }

    private static List<String> suffixes(String name, Map<String, String> env, Os os) {
        List<String> result = new ArrayList<>();
        if (os != Os.WINDOWS) {
            result.add("");
            return result;
        }
        if (name.contains(".")) {
            result.add("");
        }
        String pathext = env.getOrDefault("PATHEXT", ".COM;.EXE;.BAT;.CMD");
        for (String ext : pathext.split(";", -1)) {
            if (!ext.isEmpty()) {
                result.add(ext.toLowerCase(Locale.ROOT));
            }
        }
        return result;
    }

    /**
     * 명령의 첫 낱말을 실행할 수 있는 경로로 바꾼다. Windows에서 경로가 아닌 이름은 {@code PATHEXT}까지 붙여 찾는다({@code npm} → {@code C:\…\npm.cmd}). 다른
     * OS나 찾지 못한 경우는 그대로 둔다({@link ProcessBuilder}가 {@code PATH}에서 찾는다).
     */
    public static List<String> resolveCommand(List<String> command) {
        String first = command.getFirst();
        if (!Os.isWindows() || first.contains("/") || first.contains("\\")) {
            return command;
        }
        Optional<Path> found = find(first);
        if (found.isEmpty()) {
            return command;
        }
        List<String> resolved = new ArrayList<>(command);
        resolved.set(0, found.get()
                .toString());
        return resolved;
    }

    /** 도구가 있는가. */
    public static boolean has(String name) {
        return find(name).isPresent();
    }

    /**
     * 꼭 있어야 하는 도구. 없으면 {@code 도구가 없습니다: <이름>}으로 끝낸다.
     *
     * @param hint
     *            이름 뒤 괄호에 붙일 설명(예: 패키지 이름). 없으면 null
     */
    public static Path require(String name, @Nullable String hint) {
        return find(name).orElseThrow(
                () -> DevToolException.fail("도구가 없습니다: " + name + (hint == null ? "" : " (" + hint + ")")));
    }

    public static Path require(String name) {
        return require(name, null);
    }

    /** 저장소의 Gradle 래퍼. Windows는 {@code gradlew.bat}. */
    public static Path gradlew(Path root) {
        return root.resolve(Os.isWindows() ? "gradlew.bat" : "gradlew");
    }

    /** {@code npm} 명령 이름. Windows는 {@code npm.cmd}. */
    public static String npm() {
        return Os.isWindows() ? "npm.cmd" : "npm";
    }

    /** {@code npx} 명령 이름. Windows는 {@code npx.cmd}. */
    public static String npx() {
        return Os.isWindows() ? "npx.cmd" : "npx";
    }
}
