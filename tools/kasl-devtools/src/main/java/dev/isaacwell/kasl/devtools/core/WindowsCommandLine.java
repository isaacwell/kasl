package dev.isaacwell.kasl.devtools.core;

import java.util.List;

/**
 * 하위 프로세스의 인자가 Windows의 명령줄을 지나도 그대로 닿는지 띄우기 전에 검사한다.
 *
 * <p>
 * Windows에서 {@link ProcessBuilder}는 인자 목록을 명령줄 한 줄로 합치고, 받는 프로그램(podman·java 등)이 그 줄을 다시 나눈다. JDK는 기본으로 빈칸이 든 인자를 큰따옴표로
 * 감싸기만 하고 <b>안의 큰따옴표를 이스케이프하지 않는다</b>. JDK 25 {@code java/lang/ProcessImpl.java}(windows)의 {@code createCommandLine}이
 * 안의 {@code "} 앞에 {@code \}를 넣는 것은 {@code VERIFICATION_WIN32_SAFE}일 때뿐이고,
 * 기본({@code jdk.lang.Process.allowAmbiguousCommands}가 {@code false}가 아닐 때)은 {@code VERIFICATION_LEGACY}다.
 *
 * <p>
 * 받는 쪽은 그 {@code "}를 따옴표의 시작·끝으로 읽어 인자를 여러 개로 쪼개고 따옴표를 없앤다. 예를 들어 {@code podman exec … bash -c <여러 줄 스크립트>}는 스크립트가
 * {@code ${line#* - }}의 빈칸에서 잘려 "unexpected EOF while looking for matching (닫는 중괄호)"로 깨진다.
 *
 * <p>
 * 큰따옴표가 없는 인자는 빈칸·줄바꿈·역슬래시가 있어도 그대로 닿는다(끝의 역슬래시는 JDK가 두 배로 만든다). 그래서 <b>큰따옴표</b>만 막는다. Windows에서만 드러날 잘못을 리눅스의 빌드·검사에서
 * 잡도록 리눅스·macOS에서도 같은 검사를 한다. 큰따옴표가 든 셸 스크립트는 인자({@code bash -c})가 아니라 표준 입력({@code bash -s},
 * {@link Podman#execScript})으로 넘긴다. JSON 같은 데이터도 표준 입력이나 파일로 넘긴다.
 */
public final class WindowsCommandLine {

    private WindowsCommandLine() {
    }

    /** 명령의 낱말에 큰따옴표가 있으면 {@link IllegalArgumentException}. 프로세스를 띄우는 모든 곳({@code new ProcessBuilder})이 띄우기 전에 부른다. */
    public static void requirePortable(List<String> command) {
        for (String arg : command) {
            if (arg.indexOf('"') >= 0) {
                throw new IllegalArgumentException("하위 프로세스의 인자에 큰따옴표가 있습니다. Windows에서는 Java가 이스케이프하지 않아 인자가 쪼개집니다"
                        + "(셸 스크립트는 bash -s의 표준 입력으로, 데이터는 표준 입력이나 파일로 넘깁니다): " + abbreviate(arg));
            }
        }
    }

    private static String abbreviate(String arg) {
        String oneLine = arg.replace("\n", "\\n");
        return oneLine.length() <= 200 ? oneLine : oneLine.substring(0, 200) + "…";
    }
}
