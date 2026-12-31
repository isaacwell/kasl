package dev.isaacwell.kasl.infra.servers;

import dev.isaacwell.kasl.devtools.core.DevToolException;

/**
 * 서버의 운영체제. 서버를 변경하는 첫 명령이 번들을 보내기 전에 확인한다. 같은 확인을 서버의 {@code server-setup}도 한다({@code lib/common.sh}의
 * {@code kasl_check_os}).
 *
 * @param id
 *            배포판({@code /etc/os-release}의 {@code ID}. 읽지 못했으면 빈 글자)
 * @param version
 *            버전({@code VERSION_ID}. 읽지 못했으면 빈 글자)
 */
public record ServerOs(String id, String version) {

    /** 지원하는 배포판. */
    public static final String SUPPORTED_ID = "ubuntu";

    /** 지원하는 버전. */
    public static final String SUPPORTED_VERSION = "26.04";

    /** 출력에서 이 정보의 줄을 구분하는 앞부분. 서버의 기록에도 NAME 같은 이름이 있어 섞이지 않게 한다. */
    static final String PREFIX = "OS_";

    /** 운영체제를 알려 주는 서버 명령. */
    public static final String COMMAND = "grep -E '^(ID|VERSION_ID)=' /etc/os-release | sed 's/^/" + PREFIX + "/'";

    /** {@link #COMMAND}의 출력을 읽는다. 다른 명령의 출력이 함께 있어도 된다. */
    public static ServerOs parse(String output) {
        String id = "";
        String version = "";
        for (String raw : output.split("\n", -1)) {
            String line = raw.strip();
            if (line.startsWith(PREFIX + "ID=")) {
                id = unquote(line.substring((PREFIX + "ID=").length()));
            } else if (line.startsWith(PREFIX + "VERSION_ID=")) {
                version = unquote(line.substring((PREFIX + "VERSION_ID=").length()));
            }
        }
        return new ServerOs(id, version);
    }

    private static String unquote(String value) {
        return value.replace("\"", "")
                .replace("'", "");
    }

    /**
     * 지원하는 운영체제인지 확인한다.
     *
     * @param server
     *            안내에 적을 서버
     * @throws DevToolException
     *             지원하지 않으면 1
     */
    public void requireSupported(String server) {
        if (id.equals(SUPPORTED_ID) && version.equals(SUPPORTED_VERSION)) {
            return;
        }
        String now = id.isEmpty() ? "알 수 없음" : (id + " " + version).strip();
        String action = id.equals(SUPPORTED_ID) && version.equals("24.04")
                ? "스냅샷을 만들고 do-release-upgrade로 " + SUPPORTED_VERSION
                        + "으로 업그레이드한 뒤 다시 실행하세요(운영자 설명서 \"서버 준비\"의 \"Ubuntu 26.04로 업그레이드하기\")"
                : "Ubuntu " + SUPPORTED_VERSION + " 서버를 새로 만들어 설치하세요(운영자 설명서 \"서버 준비\")";
        throw DevToolException.fail("오류: 서버(" + server + ")의 운영체제는 지원하지 않습니다. 현재 버전: " + now + ", 필요한 버전: "
                + SUPPORTED_ID + " " + SUPPORTED_VERSION + ". 서버를 변경하지 않았습니다. " + action);
    }
}
