package dev.isaacwell.kasl.infra.servers;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.ProcResult;

/**
 * 서버가 알려 주는 자기 정보: 서버 도구 {@code kasl-deploy info <사이트>}의 출력. 서버 도구의 KASL 버전, {@code server-setup}이 남긴 이 서버의
 * 기록({@code /etc/kasl/setup.conf}: 사이트, 별칭, 운영 서버인지, 규모 …), 지금 배포된 이미지, 서버의 {@code site.conf}의 sha256이다.
 *
 * <p>
 * 운영 명령은 서버에 닿으면 먼저 이것으로 사이트·별칭·운영 여부를 대조한다. 주소 오타, 다른 사이트의 저장소에서 실행, 잘못 받은 서버 파일 같은 실수를 사람의 주의력 없이 잡는다. 다만 서버가 스스로 말한
 * 값이라 공격(가짜 서버)은 막지 못한다: 그것은 SSH 호스트 키가 막는다.
 *
 * @param kaslVersion
 *            서버 도구의 KASL 버전({@code KASL_VERSION=}). 출력에 없으면 null
 * @param setupPresent
 *            서버에 {@code /etc/kasl/setup.conf}가 있는가
 * @param setup
 *            그 기록의 값({@code SETUP_} 뒤의 이름 → 값)
 * @param currentImage
 *            지금 배포된 앱 이미지(없으면 빈 글자)
 * @param siteConfSha256
 *            서버의 {@code deploy/site.conf}의 sha256(없으면 빈 글자)
 * @param deployment
 *            배포 방식과 앱 유닛의 현재 상태. 무중단 배포를 사용하지 않는 서버는 알리지 않는다({@link Deployment#SINGLE})
 */
public record ServerInfo(@Nullable String kaslVersion, boolean setupPresent, Map<String, String> setup,
        String currentImage, String siteConfSha256, Deployment deployment) {

    /**
     * 무중단 배포의 상태.
     *
     * @param strategy
     *            서버의 {@code site.conf}의 배포 방식({@code DEPLOY_STRATEGY})
     * @param layout
     *            앱 유닛의 현재 상태({@code APP_LAYOUT}). 배포 방식을 변경한 뒤 첫 배포를 하기 전에는 {@code strategy}와 다르다
     * @param activeColor
     *            방문자의 요청을 받는 색({@code ACTIVE_COLOR}, 없으면 빈 글자)
     */
    public record Deployment(String strategy, String layout, String activeColor) {

        /** 점검 모드에서 앱을 교체하는 기본 방식. */
        public static final Deployment SINGLE = new Deployment("single", "single", "");

        /** 배포 방식을 변경한 뒤 아직 배포하지 않았는가. */
        public boolean changing() {
            return !strategy.equals(layout);
        }
    }

    /** ssh가 접속하지 못했을 때의 종료 코드. */
    public static final int SSH_FAILED = 255;

    /** 서버의 배포 도구(kasl 사용자로 /opt/kasl/tools/의 도구만 부른다). */
    public static final String REMOTE = "sudo -u kasl -H /opt/kasl/tools/kasl-deploy";

    /** 서버의 셸이 명령을 실행했다는 표시. 이 줄이 없는데 접속은 되었으면 sshd가 명령을 실행하지 않은 것이다. */
    static final String SHELL_MARK = "SHELL=ran";
    private static final String MARK_COMMAND = "echo " + SHELL_MARK + "; ";

    /** 서버 정보를 묻는 서버 명령. */
    public static String command(String site) {
        return MARK_COMMAND + REMOTE + " info " + site;
    }

    /** 출력을 읽는다. 모르는 줄은 건너뛴다(같은 접속에서 다른 명령의 출력이 이어져도 된다). */
    public static ServerInfo parse(String output) {
        String version = null;
        boolean present = false;
        Map<String, String> setup = new LinkedHashMap<>();
        String image = "";
        String sha = "";
        String strategy = Deployment.SINGLE.strategy();
        String layout = Deployment.SINGLE.layout();
        String color = "";
        for (String raw : output.split("\n", -1)) {
            String line = raw.strip();
            int eq = line.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String key = line.substring(0, eq);
            String value = line.substring(eq + 1);
            switch (key) {
                case "KASL_VERSION" -> version = value.isEmpty() ? null : value;
                case "SETUP" -> present = value.equals("present");
                case "CURRENT_IMAGE" -> image = value;
                case "SITE_CONF_SHA256" -> sha = value;
                case "DEPLOY_STRATEGY" -> strategy = value;
                case "APP_LAYOUT" -> layout = value;
                case "ACTIVE_COLOR" -> color = value;
                default -> {
                    if (key.startsWith("SETUP_")) {
                        setup.put(key.substring("SETUP_".length()), value);
                    }
                }
            }
        }
        return new ServerInfo(version, present, Map.copyOf(setup), image, sha,
                new Deployment(strategy, layout, color));
    }

    /** {@code /etc/kasl/setup.conf}를 바로 읽는 서버 명령(서버 도구를 설치하기 전에도 된다. 0644 파일이라 sudo가 필요 없다). */
    public static final String SETUP_CONF_COMMAND = MARK_COMMAND
            + "cat /etc/kasl/setup.conf 2>/dev/null || echo SETUP=missing";

    /** {@link #SETUP_CONF_COMMAND}의 출력을 읽는다. 서버 도구의 버전과 배포 정보는 없다. */
    public static ServerInfo parseSetupConf(String output) {
        Map<String, String> setup = new LinkedHashMap<>();
        boolean missing = false;
        for (String raw : output.split("\n", -1)) {
            String line = raw.strip();
            int eq = line.indexOf('=');
            if (line.startsWith("#") || eq <= 0 || line.equals(SHELL_MARK)
                    || line.startsWith(ServerOs.PREFIX)) {
                continue;
            }
            String key = line.substring(0, eq);
            if (line.equals("SETUP=missing")) {
                missing = true;
            } else if (key.matches("[A-Z][A-Z0-9_]{0,40}")) {
                setup.put(key, line.substring(eq + 1));
            }
        }
        return new ServerInfo(null, !missing && !setup.isEmpty(), Map.copyOf(setup), "", "", Deployment.SINGLE);
    }

    /**
     * 서버에 묻는다.
     *
     * @param result
     *            {@code ssh … kasl-deploy info <사이트>}의 결과
     * @throws DevToolException
     *             {@link #requireConnected}와 같다
     */
    public static ServerInfo from(ProcResult result) {
        requireConnected(result);
        return parse(result.ok() ? result.out() : "");
    }

    /**
     * 서버가 명령을 실행했는지 본다. 임시 비밀번호를 바꾸지 않은 계정이면 sshd가 터미널 없는 명령을 실행하지 않고 종료 코드 1로 끊는다.
     *
     * @param result
     *            {@link #command} 또는 {@link #SETUP_CONF_COMMAND}로 시작하는 명령의 결과
     * @throws DevToolException
     *             ssh가 접속하지 못했으면 그 종료 코드(255), 접속했는데 명령을 실행하지 않았으면 1
     */
    public static void requireConnected(ProcResult result) {
        if (result.exitCode() == SSH_FAILED) {
            // ssh가 이미 까닭을 찍었다
            throw new DevToolException(SSH_FAILED, "오류: 서버에 접속하지 못했습니다(ssh 종료 코드 255)");
        }
        if (!result.ok() && result.lines()
                .stream()
                .noneMatch(line -> line.strip()
                        .equals(SHELL_MARK))) {
            throw DevToolException.fail("오류: 서버에 접속했지만 서버가 명령을 실행하지 않았습니다(ssh 종료 코드 " + result.exitCode()
                    + "). 임시 비밀번호를 아직 변경하지 않은 계정이면 새 비밀번호를 정하기 전에는 명령을 사용할 수 없습니다."
                    + " 터미널에서 ssh <자기 계정>@<주소>로 접속해 새 비밀번호를 정한 뒤 다시 실행하세요");
        }
    }

    /** 기록의 값(없으면 빈 글자). */
    public String setupValue(String key) {
        return Objects.requireNonNullElse(setup.get(key), "");
    }

    /**
     * 서버 도구의 버전이 {@code expected}와 같은지 본다. 버전을 알 수 없는 서버도 다른 버전으로 보고 멈춘다. 건너뛰는 선택지는 두지 않는다.
     *
     * @throws DevToolException
     *             다르거나 알 수 없으면 서버 도구를 먼저 올리라는 {@code 오류: …}(1)
     */
    public void verifyVersion(String expected, String alias) {
        if (kaslVersion == null) {
            throw DevToolException.fail("오류: 서버 도구의 버전을 알 수 없습니다(버전을 알리기 전의 서버 도구입니다). 배포하는 버전은 " + expected
                    + "입니다. " + installHint(alias));
        }
        if (!kaslVersion.equals(expected)) {
            throw DevToolException
                    .fail("오류: 서버 도구의 버전(" + kaslVersion + ")이 배포하는 KASL 버전(" + expected + ")과 다릅니다. "
                            + installHint(alias));
        }
    }

    /**
     * 서버의 기록이 이 저장소의 사이트와 서버 파일에 맞는지 본다: 사이트, 별칭, 운영 서버인지.
     *
     * @param site
     *            이 저장소의 사이트 코드({@code site.conf}의 {@code SITE})
     * @throws DevToolException
     *             기록이 없거나 다르면 까닭과 다음 할 일을 적은 {@code 오류: …}(1)
     */
    public void verifyIdentity(String site, ServersConf.Server server) {
        String where = "이 서버(" + server.display() + ")";
        if (!setupPresent) {
            throw DevToolException.fail("오류: " + where
                    + "에 서버 도구의 기록(/etc/kasl/setup.conf)이 없습니다. 서버 도구를 먼저 설치하세요: ./kasl ops install server-tools "
                    + server.alias());
        }
        String recordedSite = setupValue("SITE");
        if (!recordedSite.equals(site)) {
            throw DevToolException
                    .fail("오류: " + where + "는 사이트 " + shown(recordedSite) + "(으)로 설치되었습니다. 이 저장소의 사이트는 " + site
                            + "입니다. " + ServersConf.display(server.alias()) + "의 SSH_HOST가 맞는지 확인하세요");
        }
        String recordedName = setupValue("NAME");
        if (!recordedName.equals(server.alias())) {
            throw DevToolException.fail("오류: " + where + "는 " + shown(recordedName) + "(으)로 설치되었습니다(별칭 "
                    + server.alias()
                    + "로 불렀습니다). 서버 파일의 주소가 변경되었거나 다른 서버의 값을 받았습니다.\n"
                    + "  서버의 기록을 다시 받으려면: ./kasl ops add server --from-server " + server.display() + "\n"
                    + "  서버의 이름을 " + server.alias() + "로 변경하려면: ./kasl ops install server-tools " + server.alias());
        }
        String recordedProduction = setupValue("PRODUCTION");
        String expected = server.production() ? "yes" : "no";
        if (!recordedProduction.equals(expected)) {
            throw DevToolException.fail("오류: " + where + "의 기록은 PRODUCTION=" + shown(recordedProduction) + "인데 "
                    + ServersConf.display(server.alias()) + "는 PRODUCTION=" + expected
                    + "입니다. 운영 서버인지가 다르면 확인 방법이 달라지므로 중단합니다.\n"
                    + "  서버의 기록이 맞다면: ./kasl ops add server --from-server " + server.display() + "로 서버 파일을 다시 받으세요\n"
                    + "  서버 파일이 맞다면: ./kasl ops install server-tools " + server.alias() + "로 서버에 기록하세요");
        }
    }

    /** 서버 도구를 올리는 명령. */
    static String installHint(String alias) {
        return "서버 도구를 먼저 설치하세요: ./kasl ops install server-tools " + alias;
    }

    /** 기록에서 서버 파일의 값으로 옮길 수 있는 것(서버 파일의 이름 → 값). {@code ops add server --from-server}가 쓴다. */
    public Map<String, String> serverFileValues() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("PRODUCTION", setupValue("PRODUCTION"));
        values.put("SIZE", setupValue("SIZE"));
        values.put("PROVIDER", setupValue("PROVIDER"));
        values.put("WG_ADDRESS", setupValue("WG_ADDRESS"));
        String wgPort = setupValue("WG_PORT");
        values.put("WG_PORT", wgPort.equals(Integer.toString(ServersConf.DEFAULT_WG_PORT)) ? "" : wgPort);
        boolean listen = setupValue("EDGE_MODE").equals("listen");
        values.put("EDGE_LISTEN", listen ? setupValue("EDGE_LISTEN") : "");
        values.put("EDGE_TRUSTED", listen ? setupValue("EDGE_TRUSTED") : "");
        values.put("EGRESS_PORTS", setupValue("EGRESS_EXTRA_PORTS"));
        values.put("TUNNEL_ADDR", setupValue("TUNNEL_ADDR"));
        return values;
    }

    /** 설치할 때 비교하는 이름(서버 파일과 site.conf에서 만든 값과 서버의 기록). */
    public static final List<String> COMPARED = List.of("NAME", "PRODUCTION", "SIZE", "PROVIDER", "WG_ADDRESS",
            "WG_PORT",
            "EXTERNAL", "EDGE_MODE", "EDGE_LISTEN", "EDGE_TRUSTED", "EGRESS_EXTRA_PORTS", "TUNNEL_ADDR");

    private static String shown(String value) {
        return value.isEmpty() ? "(없음)" : value;
    }
}
