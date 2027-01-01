package dev.isaacwell.kasl.infra.servertools;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import dev.isaacwell.kasl.infra.servers.ServersConf;
import dev.isaacwell.kasl.infra.site.Role;

/**
 * {@code server-setup}의 인자를 서버 파일과 {@code site.conf}로 만든다. 사람이 설명서에서 인자를 옮겨 적지 않는다. 같은 사실을 두 곳에 적지 않도록 사이트의 성질(역할 스위치)은
 * {@code site.conf}에서, 서버의 성질(규모, 클라우드, WireGuard, 자체 장비의 주소)은 서버 파일에서 끌어낸다.
 *
 * <ul>
 * <li>{@code --site}: {@code site.conf}의 {@code SITE}. {@code --name}·{@code --production}: 별칭과 {@code PRODUCTION}
 * <li>{@code --size}, {@code --provider}, {@code --wg-address}, {@code --wg-port}: 서버 파일
 * <li>{@code --external malware-scan|kr-ip}: {@code site.conf}의 {@code MALWARE_SCAN=external}, {@code KR_IP=external}
 * <li>{@code --edge-direct}({@code EDGE=direct}) |
 * {@code --edge-listen}·{@code --edge-trusted}({@code EDGE=external}·{@code PROXY=external}, 값은 서버 파일) |
 * {@code --edge-off}(그 밖)
 * <li>{@code --egress-port …} | {@code --egress-port-off}: 서버 파일의 {@code EGRESS_PORTS}(비면 off)
 * <li>{@code --tunnel-addr} | {@code --tunnel-addr-default}: 서버 파일의 {@code TUNNEL_ADDR}(비면 기본값)
 * </ul>
 *
 * {@code EDGE=recommended}면 늘 {@code --edge-off}를 준다: Cloudflare 장애 때 서버에서 손으로 연 비상 설정({@code --edge-direct})은 다시 설치하면
 * 닫힌다. 비상 절차는 끝나면 닫는 것이 맞고, 확인 전의 비교가 "서버의 지금 값 → 이번 값"을 보인다.
 */
final class SetupArgs {

    /**
     * 서버의 셸에 그대로 넘기는 낱말의 모양. 따옴표·빈칸·셸의 특수 문자를 받지 않아 서버에서 다른 명령이 될 수 없다. 쉼표는 주소 목록에 쓴다(중괄호 없이는 펼쳐지지 않는다).
     */
    private static final Pattern WORD = Pattern.compile("[A-Za-z0-9._:/=@+,-]+");

    /** 서버가 늘 열어 두는 바깥 포트(443과 {@code common.sh}의 {@code KASL_EGRESS_STANDARD_PORTS}). 서버의 기록에는 빠진다. */
    private static final Set<String> STANDARD_PORTS = Set.of("443", "25", "465", "587", "5432", "3310");

    private SetupArgs() {
    }

    /**
     * {@code server-setup}의 인자.
     *
     * @param site
     *            {@code site.conf}의 값
     */
    static List<String> of(Map<String, String> site, ServersConf.Server server) {
        List<String> args = new ArrayList<>(List.of("--site", site.getOrDefault("SITE", ""), "--name", server.alias(),
                "--production", server.production() ? "yes" : "no", "--size", server.size(), "--provider",
                server.provider(), "--wg-address", server.wgAddress(), "--wg-port", Integer.toString(server.wgPort())));
        if (Role.EXTERNAL.equals(site.get(Role.MALWARE_SCAN.key()))) {
            args.addAll(List.of("--external", "malware-scan"));
        }
        if (Role.EXTERNAL.equals(site.get(Role.KR_IP.key()))) {
            args.addAll(List.of("--external", "kr-ip"));
        }
        switch (edgeMode(site)) {
            case "direct" -> args.add("--edge-direct");
            case "listen" ->
                args.addAll(List.of("--edge-listen", server.edgeListen(), "--edge-trusted", server.edgeTrusted()));
            default -> args.add("--edge-off");
        }
        if (server.egressPorts()
                .isEmpty()) {
            args.add("--egress-port-off");
        } else {
            for (String port : server.egressPorts()) {
                args.addAll(List.of("--egress-port", port));
            }
        }
        if (server.tunnelAddr()
                .isEmpty()) {
            args.add("--tunnel-addr-default");
        } else {
            args.addAll(List.of("--tunnel-addr", server.tunnelAddr()));
        }
        for (String arg : args) {
            if (!WORD.matcher(arg)
                    .matches()) {
                throw InstallArgs.die("server-setup에 넘길 수 없는 값입니다(영문자, 숫자, ._:/=@+,- 만 됩니다): " + arg);
            }
        }
        return List.copyOf(args);
    }

    /** 이 인자로 설치하면 서버가 {@code /etc/kasl/setup.conf}에 남길 값(서버의 지금 기록과 비교한다). */
    static Map<String, String> expectedRecord(Map<String, String> site, ServersConf.Server server) {
        Map<String, String> record = new LinkedHashMap<>();
        record.put("NAME", server.alias());
        record.put("PRODUCTION", server.production() ? "yes" : "no");
        record.put("SIZE", server.size());
        record.put("PROVIDER", server.provider());
        record.put("WG_ADDRESS", server.wgAddress());
        record.put("WG_PORT", Integer.toString(server.wgPort()));
        List<String> external = new ArrayList<>();
        if (Role.EXTERNAL.equals(site.get(Role.MALWARE_SCAN.key()))) {
            external.add("malware-scan");
        }
        if (Role.EXTERNAL.equals(site.get(Role.KR_IP.key()))) {
            external.add("kr-ip");
        }
        record.put("EXTERNAL", String.join(" ", external));
        String mode = edgeMode(site);
        record.put("EDGE_MODE", mode);
        record.put("EDGE_LISTEN", mode.equals("listen") ? server.edgeListen() : "");
        record.put("EDGE_TRUSTED", mode.equals("listen") ? server.edgeTrusted() : "");
        List<String> extra = new ArrayList<>();
        for (String port : server.egressPorts()) {
            if (!STANDARD_PORTS.contains(port) && !extra.contains(port)) {
                extra.add(port);
            }
        }
        record.put("EGRESS_EXTRA_PORTS", String.join(" ", extra));
        record.put("TUNNEL_ADDR", server.tunnelAddr());
        return record;
    }

    /** 외부 진입: {@code direct}(EDGE=direct), {@code listen}(자체 장비), {@code off}(Cloudflare 터널). */
    static String edgeMode(Map<String, String> site) {
        if (Role.DIRECT.equals(site.get(Role.EDGE.key()))) {
            return "direct";
        }
        return ServersConf.needsEdge(site) != null ? "listen" : "off";
    }
}
