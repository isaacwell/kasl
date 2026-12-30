package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * 설치된 {@code node_modules}가 지금의 {@code package-lock.json}과 맞는가. 맞지 않으면 다시 설치해야 한다: 패키지가 늘어난 변경을 받은 뒤 그대로 빌드하면 그 패키지를 찾지
 * 못하고, 버전만 바뀌었으면 오류 없이 옛 버전으로 빌드된다.
 *
 * <p>
 * 이 파일 하나를 Gradle 플러그인({@code frontendInstall})이 빌드 때 그대로 복사해 컴파일한다(backend/gradle-plugin/build.gradle.kts
 * {@code devtoolsSource}). 규칙과 표시 파일을 두 곳에 따로 적지 않기 위해서다. 그래서 JDK 밖의 것에 기대지 않고, JSON은 부르는 쪽이 준 함수로 읽는다.
 *
 * <p>
 * 판단하는 차례:
 * <ol>
 * <li>KASL의 명령이 설치하고 남긴 표시({@value #MARKER})가 있고 그때와 같으면 맞다. 표시에는 {@code package-lock.json}의 해시와, npm이 설치할 때마다 다시 쓰는
 * {@code node_modules/.package-lock.json}의 해시를 함께 적는다: 그 뒤에 사람이 npm으로 다른 것을 설치했으면 표시를 믿지 않는다.
 * <li>표시가 없거나 옛것이면 npm이 적은 설치 목록({@code node_modules/.package-lock.json})을 {@code package-lock.json}과 비교한다. 사람이
 * {@code npm ci}나 {@code npm install}을 직접 했거나 표시를 남기지 않던 버전으로 설치한 폴더를 다시 설치하지 않기 위해서다.
 * </ol>
 * 잠금 파일이 없으면 비교할 것이 없어, 폴더가 있으면 맞는 것으로 본다.
 */
public final class InstalledModules {

    /** 설치 뒤에 남기는 표시. {@code npm ci}가 폴더를 비울 때 함께 지워진다. */
    static final String MARKER = "node_modules/.kasl-installed";

    private static final String LOCK = "package-lock.json";

    /** npm(7부터)이 설치를 마칠 때 쓰는, 실제로 설치한 패키지의 목록. */
    private static final String NPM_INSTALLED = "node_modules/.package-lock.json";

    /** 패키지가 같은지 보는 항목. 나머지(license, engines 등)는 설치 결과를 바꾸지 않는다. */
    private static final List<String> IDENTITY = List.of("version", "resolved", "integrity", "link");

    private InstalledModules() {
    }

    /** 설치 상태. */
    public enum State {
        /** {@code node_modules}가 없다. */
        MISSING,
        /** 있지만 {@code package-lock.json}과 다르다. */
        STALE,
        /** 맞다. */
        CURRENT
    }

    /**
     * 설치 상태를 본다. 파일을 쓰지 않는다.
     *
     * @param frontend
     *            {@code package.json}이 있는 폴더
     * @param json
     *            JSON 글을 {@code Map}으로 읽는 함수
     */
    public static State state(Path frontend, Function<String, ? extends Object> json) {
        if (!Files.isDirectory(frontend.resolve("node_modules"))) {
            return State.MISSING;
        }
        if (!Files.isRegularFile(frontend.resolve(LOCK)) || marker(frontend).equals(read(frontend.resolve(MARKER)))) {
            return State.CURRENT;
        }
        return matches(packages(frontend.resolve(LOCK), json), packages(frontend.resolve(NPM_INSTALLED), json))
                ? State.CURRENT
                : State.STALE;
    }

    /** 설치하기 전에 부른다: 설치가 도중에 실패하면 옛 표시가 남아 맞는 것으로 보이지 않게 지운다. */
    public static void beforeInstall(Path frontend) {
        try {
            Files.deleteIfExists(frontend.resolve(MARKER));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 설치를 마친 뒤에 부른다: 무엇을 설치했는지 표시를 남긴다. */
    public static void afterInstall(Path frontend) {
        // 의존성이 하나도 없으면 npm이 폴더를 만들지 않는다
        if (!Files.isDirectory(frontend.resolve("node_modules"))) {
            return;
        }
        try {
            Files.writeString(frontend.resolve(MARKER), marker(frontend));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String marker(Path frontend) {
        return LOCK + " " + sha256(frontend.resolve(LOCK)) + "\n" + NPM_INSTALLED + " " + sha256(frontend.resolve(
                NPM_INSTALLED)) + "\n";
    }

    /**
     * 잠금 파일의 패키지가 모두 그대로 설치되어 있고, 잠금 파일에 없는 것이 설치되어 있지 않은가. 이 PC의 OS에 맞지 않는 선택 의존성({@code optional})은 설치되지 않으므로 없어도 된다.
     */
    private static boolean matches(Map<?, ?> lock, Map<?, ?> installed) {
        for (Map.Entry<?, ?> entry : lock.entrySet()) {
            // node_modules 밖의 항목은 프로젝트 자신과 작업 공간 패키지다. 설치하지 않고, 그 의존성은 따로 항목이 있다
            if (!isInstallPath(entry.getKey()) || !(entry.getValue() instanceof Map<?, ?> wanted)) {
                continue;
            }
            if (installed.get(entry.getKey()) instanceof Map<?, ?> found) {
                if (!IDENTITY.stream()
                        .allMatch(field -> Objects.equals(wanted.get(field), found.get(field)))) {
                    return false;
                }
            } else if (!Boolean.TRUE.equals(wanted.get("optional")) && !Boolean.TRUE.equals(wanted.get(
                    "devOptional"))) {
                return false;
            }
        }
        return installed.keySet()
                .stream()
                .allMatch(path -> !isInstallPath(path) || lock.containsKey(path));
    }

    private static boolean isInstallPath(Object path) {
        return path.toString()
                .contains("node_modules/");
    }

    /** {@code packages} 항목. 파일이 없거나 읽지 못하면 비어 있다(설치 목록이 비면 맞지 않는 것이 된다). */
    private static Map<?, ?> packages(Path file, Function<String, ? extends Object> json) {
        String text = read(file);
        if (text.isEmpty()) {
            return Map.of();
        }
        try {
            return json.apply(text) instanceof Map<?, ?> root && root.get("packages") instanceof Map<?, ?> packages
                    ? packages
                    : Map.of();
        } catch (RuntimeException e) {
            // 망가진 파일: 다시 설치하면 npm이 고치거나 까닭을 알린다
            return Map.of();
        }
    }

    private static String read(Path file) {
        try {
            return Files.isRegularFile(file) ? Files.readString(file) : "";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String sha256(Path file) {
        try {
            byte[] bytes = Files.isRegularFile(file) ? Files.readAllBytes(file) : new byte[0];
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(bytes));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
