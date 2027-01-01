package dev.isaacwell.kasl.devtools.release;

import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Os;

/**
 * 릴리스 기록 파일({@code <이미지 파일>.release}, 이름=값)과 그것으로 하는 확인: 체크섬(verify), 검사용 릴리스 거부(load). 확장({@link ReleaseExtension})이
 * 더한 줄과 파일도 이 기록으로 읽는다.
 *
 * @param archive
 *            앱 이미지 파일
 * @param display
 *            알림에 쓰는 앱 이미지 파일의 이름(받은 인자 그대로)
 */
public record ReleaseRecord(Path archive, String display) {

    /** sha256(16진수 64자리). */
    public static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");

    static final Pattern IMAGE = Pattern.compile("[A-Za-z0-9./_:-]+");

    static final Pattern JAR = Pattern.compile("[a-z][a-z0-9]{0,30}-[A-Za-z0-9._-]+\\.jar");

    public Path recordFile() {
        return archive.resolveSibling(archive.getFileName() + ".release");
    }

    public String recordDisplay() {
        return display + ".release";
    }

    /** 기록의 값. 같은 이름의 줄이 여럿이면 첫 줄의 값이고, 없으면 빈 문자열이다. */
    public String value(String key) {
        String value = EnvFile.readIfExists(recordFile())
                .get(key);
        return value == null ? "" : value;
    }

    /**
     * 기록에 이름이 적힌 곁 파일(앱 이미지 파일과 같은 폴더). 이름이 {@code pattern}에 맞지 않으면(없거나 폴더가 섞이면) 멈춘다.
     *
     * @param key
     *            파일 이름을 적은 기록의 이름(예: {@code DB_ARCHIVE})
     * @param what
     *            알림에 쓰는 파일의 이름(예: {@code DB 이미지 파일})
     */
    public ReleaseRecord sibling(String key, Pattern pattern, String what) {
        String name = value(key);
        if (!pattern.matcher(name)
                .matches()) {
            throw die("기록 파일에 " + what + "의 이름이 없거나 모양이 틀렸습니다: " + recordDisplay());
        }
        return new ReleaseRecord(archive.resolveSibling(name), dirname(display) + "/" + name);
    }

    /**
     * 앱 이미지 파일, SBOM, 실행 jar(이 폴더에 있을 때만)가 기록 파일의 체크섬과 같은지 본다. 확장의 파일은 {@link ReleaseExtension#verify}가 본다.
     */
    void verify(PrintStream out) {
        if (!Files.isReadable(archive)) {
            throw die("이미지 파일이 없습니다: " + display);
        }
        if (!Files.isReadable(recordFile())) {
            throw die("기록 파일이 없습니다: " + recordDisplay() + " (이미지 파일과 함께 복사하세요)");
        }
        checkSum(archive, display, value("ARCHIVE_SHA256"), out);
        // 실행 jar는 컨테이너 없이 배포할 때 쓴다. 이미지만 옮긴 곳에서는 없어도 된다
        if (!value("JAR").isEmpty()) {
            ReleaseRecord jar = sibling("JAR", JAR, "실행 jar");
            if (Files.exists(jar.archive())) {
                checkSum(jar.archive(), jar.display(), value("JAR_SHA256"), out);
            }
        }
        // SBOM은 기록과 함께 옮긴다: 적혀 있으면 있어야 한다
        sboms().forEach((kind, sbom) -> {
            String key = Sboms.KEY_PREFIX + kind.toUpperCase(Locale.ROOT)
                    .replace('-', '_');
            checkSum(sbom.archive(), sbom.display(), value(key + "_SHA256"), out);
        });
    }

    /**
     * 기록 줄 이름이 SBOM 파일 줄이면 그 종류({@code SBOM_DB_IMAGE} → {@code db-image}), 아니면 null. 체크섬 줄({@code _SHA256})은 아니다.
     */
    public static @Nullable String sbomKind(String key) {
        if (!key.startsWith(Sboms.KEY_PREFIX) || key.endsWith("_SHA256")) {
            return null;
        }
        String kind = key.substring(Sboms.KEY_PREFIX.length());
        return Sboms.KIND.matcher(kind)
                .matches() ? Sboms.kindName(kind) : null;
    }

    /**
     * 기록에 적힌 SBOM 파일(종류 → 곁 파일, 기록의 차례). 값이 빈 줄(만들지 않은 SBOM)은 뺀다. 이름의 모양이 틀리면 멈춘다.
     */
    public Map<String, ReleaseRecord> sboms() {
        Map<String, ReleaseRecord> found = new LinkedHashMap<>();
        EnvFile.readIfExists(recordFile())
                .asMap()
                .forEach((key, value) -> {
                    String kind = sbomKind(key);
                    if (kind != null && !value.isEmpty()) {
                        found.put(kind, sibling(key, Sboms.FILE, "SBOM(" + kind + ")"));
                    }
                });
        return found;
    }

    /** 파일이 기록의 체크섬과 같은지 보고 {@code 체크섬 확인: <이름>}을 찍는다. 없거나 다르면 멈춘다. */
    public static void checkSum(Path file, String display, String expected, PrintStream out) {
        if (!Files.isReadable(file)) {
            throw die("파일이 없습니다: " + display + " (기록 파일과 함께 복사하세요)");
        }
        if (!SHA256.matcher(expected)
                .matches()) {
            throw die("기록 파일에 체크섬이 없습니다: " + display);
        }
        if (!FileOps.sha256(file)
                .equals(expected)) {
            throw die("파일의 체크섬이 기록과 다릅니다(복사하는 중에 손상되었거나 다른 파일입니다): " + display);
        }
        out.println("체크섬 확인: " + display);
        out.flush();
    }

    /**
     * 프레임워크가 보는 검사용 릴리스의 조건: 태그·작업 트리 확인이나 빌드를 건너뛴 릴리스, 프론트를 새로 설치하지 않은 릴리스, SBOM(백엔드·프론트·이미지) 가운데 빠진 것이 있는 릴리스. 기록에 그
     * 줄이 없어도 검사용으로 본다.
     */
    boolean testBuild() {
        return testBuild(EnvFile.readIfExists(recordFile())
                .asMap());
    }

    /**
     * 기록의 값(이름 → 값)으로 본 검사용 릴리스의 조건({@link #testBuild()}와 같다). 보관소에 둔 기록({@link ReleaseStore#record})을 배포 전에 다시 볼 때 쓴다.
     */
    public static boolean testBuild(Map<String, String> values) {
        return !values.getOrDefault("DIRTY", "").equals("0") || !values.getOrDefault("SKIP_BUILD", "").equals("0")
                || !values.getOrDefault("FRONTEND_CLEAN", "").equals("1")
                || !values.getOrDefault("SKIP_IMAGE_SBOM", "").equals("0")
                || values.getOrDefault("SBOM_BACKEND", "").isEmpty()
                || values.getOrDefault("SBOM_FRONTEND", "").isEmpty()
                || values.getOrDefault("SBOM_IMAGE", "").isEmpty();
    }

    /** {@code 오류: <알림>}을 찍고 종료 코드 1로 멈추는 예외를 만든다. */
    public static DevToolException die(String message) {
        return DevToolException.fail("오류: " + message);
    }

    /**
     * 경로 문자열의 부모. 셸의 {@code dirname}과 같은 결과다. {@code Path}로 바꾸지 않는 것은 알림에 사용자가 준 표기를 그대로 쓰려는 것이다. Windows에서는 {@code \}도
     * 구분자로 본다.
     */
    static String dirname(String path) {
        String text = path;
        while (text.length() > 1 && isSeparator(text.charAt(text.length() - 1))) {
            text = text.substring(0, text.length() - 1);
        }
        int last = -1;
        for (int i = text.length() - 1; i >= 0; i--) {
            if (isSeparator(text.charAt(i))) {
                last = i;
                break;
            }
        }
        if (last < 0) {
            return ".";
        }
        String parent = text.substring(0, last);
        while (parent.length() > 1 && isSeparator(parent.charAt(parent.length() - 1))) {
            parent = parent.substring(0, parent.length() - 1);
        }
        return parent.isEmpty() ? text.substring(0, 1) : parent;
    }

    private static boolean isSeparator(char c) {
        return c == '/' || (c == '\\' && Os.isWindows());
    }
}
