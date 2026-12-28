package dev.isaacwell.kasl.repotools.checkos;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.isaacwell.kasl.devtools.core.Os;

/**
 * {@code check os}가 통과하면 찍는 결과 한 줄. 유지보수자가 이 줄을 그대로 {@value #RECORDS}에 더하고, {@code release freeze}가 읽는다. 로그를 붙여넣기로만 옮길
 * 수 있는 PC도 있어 한 줄로 둔다. 형식을 바꾸면 이미 쌓인 기록 파일을 읽지 못한다.
 *
 * <pre>
 *   kasl-os-check version=0.1.0 os=windows arch=amd64 commit=&lt;커밋 해시 40글자&gt; date=2026-12-22
 * </pre>
 *
 * <ul>
 * <li>{@code os}: {@code windows}, {@code macos}, {@code linux}
 * <li>{@code arch}: 컨테이너 이미지의 CPU 이름({@code amd64}, {@code arm64})
 * <li>{@code commit}: {@code git rev-parse HEAD}. 추적하는 파일에 커밋하지 않은 변경이 있으면 뒤에 {@value #DIRTY}, git으로 알 수 없으면
 * {@value #UNKNOWN}. 둘 다 릴리스 조건으로 치지 않는다
 * </ul>
 *
 * @param version
 *            KASL 버전({@code gradle.properties}의 {@code version})
 * @param os
 *            OS 이름
 * @param arch
 *            CPU 이름
 * @param commit
 *            확인한 커밋
 * @param date
 *            확인한 날({@code yyyy-MM-dd})
 */
public record OsCheckLine(String version, String os, String arch, String commit, String date) {

    /** 결과 줄을 모아 두는 저장소의 파일. */
    public static final String RECORDS = "scripts/os-checked.txt";

    /** 줄의 접두어. */
    public static final String PREFIX = "kasl-os-check";

    /** 커밋하지 않은 변경이 있었을 때 커밋 뒤에 붙는 글. */
    public static final String DIRTY = "-dirty";

    /** 커밋을 알 수 없을 때. */
    public static final String UNKNOWN = "unknown";

    /** Windows. */
    public static final String WINDOWS = "windows";

    /** macOS. */
    public static final String MACOS = "macos";

    private static final Pattern LINE = Pattern.compile("^" + PREFIX
            + " version=(\\S+) os=(windows|macos|linux) arch=(\\S+) commit=(\\S+) date=([0-9]{4}-[0-9]{2}-[0-9]{2})$");

    private static final Pattern FULL_COMMIT = Pattern.compile("^[0-9a-f]{40}$");

    /** 이 OS의 이름. 확인 대상 OS가 아니면 그 이름을 소문자로. */
    public static String osName(Os os) {
        return switch (os) {
            case WINDOWS -> WINDOWS;
            case MAC -> MACOS;
            case LINUX -> "linux";
            case OTHER -> System.getProperty("os.name", "other")
                    .toLowerCase(Locale.ROOT)
                    .replaceAll("\\s+", "-");
        };
    }

    /** 한 줄로. */
    public String format() {
        return PREFIX + " version=" + version + " os=" + os + " arch=" + arch + " commit=" + commit + " date=" + date;
    }

    /** 결과 줄을 읽는다. 형식이 다르면 비어 있다. */
    public static Optional<OsCheckLine> parse(String line) {
        Matcher matcher = LINE.matcher(line.strip());
        if (!matcher.matches()) {
            return Optional.empty();
        }
        return Optional.of(new OsCheckLine(matcher.group(1), matcher.group(2), matcher.group(3), matcher.group(4),
                matcher.group(5)));
    }

    /** 커밋한 트리를 확인한 줄인가(커밋 해시 40글자. 커밋하지 않은 변경·알 수 없는 커밋은 아니다). */
    public boolean committed() {
        return committed(commit);
    }

    /** 커밋 해시 40글자인가. */
    public static boolean committed(String commit) {
        return FULL_COMMIT.matcher(commit)
                .matches();
    }
}
