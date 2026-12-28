package dev.isaacwell.kasl.devtools.core;

import java.util.Locale;

/**
 * 지금 도는 OS. OS에 따라 갈라지는 곳은 이것으로 고른다.
 */
public enum Os {
    LINUX, MAC, WINDOWS, OTHER;

    private static final Os CURRENT = detect(System.getProperty("os.name", ""));

    public static Os current() {
        return CURRENT;
    }

    /** {@code os.name} 값으로 OS를 고른다. 테스트가 쓴다. */
    static Os detect(String osName) {
        String name = osName.toLowerCase(Locale.ROOT);
        if (name.startsWith("windows")) {
            return WINDOWS;
        }
        if (name.startsWith("mac") || name.startsWith("darwin")) {
            return MAC;
        }
        if (name.startsWith("linux")) {
            return LINUX;
        }
        return OTHER;
    }

    public static boolean isWindows() {
        return CURRENT == WINDOWS;
    }

    public static boolean isMac() {
        return CURRENT == MAC;
    }

    public static boolean isLinux() {
        return CURRENT == LINUX;
    }

    /**
     * 컨테이너 이미지의 CPU 종류 이름으로 본 이 PC의 CPU({@code podman run --arch}에 준다: {@code arm64}, {@code amd64}). macOS·Windows의
     * podman machine은 이 PC와 같은 CPU로 돈다.
     */
    public static String containerArch() {
        return containerArch(System.getProperty("os.arch", ""));
    }

    /** {@code os.arch} 값으로 고른다. 테스트가 쓴다. */
    static String containerArch(String osArch) {
        return switch (osArch) {
            case "aarch64", "arm64" -> "arm64";
            case "amd64", "x86_64" -> "amd64";
            default -> osArch;
        };
    }

    /** POSIX 파일 권한(chmod)과 실행 비트를 쓸 수 있는 OS인가. */
    public static boolean isPosix() {
        return CURRENT != WINDOWS;
    }

    /** 사람이 읽는 이름(건너뛴 검사의 이유에 쓴다). */
    public String displayName() {
        return switch (this) {
            case LINUX -> "Linux";
            case MAC -> "macOS";
            case WINDOWS -> "Windows";
            case OTHER -> System.getProperty("os.name", "알 수 없는 OS");
        };
    }
}
