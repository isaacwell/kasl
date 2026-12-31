package dev.isaacwell.kasl.repotools.checkdeploy;

import static dev.isaacwell.kasl.repotools.checkdeploy.Checker.SITE;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import dev.isaacwell.kasl.repotools.linuxcheck.BoxFs;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxPath;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.infra.site.EdgeTrusted;
import dev.isaacwell.kasl.infra.site.Role;
import dev.isaacwell.kasl.devtools.core.Sink;

/**
 * ②-4 역할별 스위치의 조합: 기본, 역할을 하나씩 external, 모두 external, 잘못된 조합(거부). 채운 결과 폴더는 Quadlet dry-run(④)에도 들어간다.
 *
 * <ul>
 * <li>external마다 유닛·타이머가 빠지거나 바뀌는지, KASL이 보증하지 않는 것과 역할 문서를 알리는지
 * <li>EDGE=external: 자체 장비의 주소({@code EDGE_TRUSTED})가 필수이고(없음·전체 대역·틀린 형식은 거부, 넓은 대역은 경고), 호스트 포트를 PublishPort가 아니라 소켓
 * 유닛이 열며, 채운 Caddyfile이 그 밖의 출발지를 403으로 막는지
 * <li>EDGE=direct: 앞단 장비 없이 Caddy가 80·443을 넘겨받아 인증서를 직접 받고, 방문자 IP를 TCP 연결의 주소로 덮어쓰는지. 그 밖(점검 모드·업로드 한도·안내 응답)은 기본 구성과
 * 글자까지 같은지
 * <li>PROXY=external: 앱이 호스트 포트를 열지 않고 게이트 컨테이너({@code <사이트>-gate})가 소켓 유닛으로 받아 {@code PROXY_TRUSTED} 밖의 출발지를 막는지
 * <li>비상 설정: PublishPort 대신 소켓 유닛으로 80·443을 받는지
 * </ul>
 */
final class RoleChecks {

    /** 역할 하나씩 external로 채운 결과 폴더(역할 → 폴더). */
    static final Map<String, String> SINGLE_OUTS = singleOuts();
    /** 모든 역할을 external로 채운 결과 폴더. */
    static final String ALL_EXTERNAL_OUT = "out-roles-external";
    /** Quadlet dry-run에 넣는 폴더. */
    static final List<String> OUTS = outs();

    private static final String IMAGE_APP = "localhost/" + SITE + ":0.0.0";
    /** 자체 장비의 주소를 루프백으로 채운 결과 폴더: ⑥-4가 이 PC에서 띄워 "믿는 출발지"로 요청해 본다. */
    static final String EDGE_LOOPBACK_OUT = "out-role-edge-loopback";
    /** 앞단 장비 없이(EDGE=direct) 채운 결과 폴더: ⑥-5가 이 PC에서 띄워 본다. */
    static final String EDGE_DIRECT_OUT = "out-role-edge-direct";
    /** EDGE=direct에서 앞단 프록시가 TCP 연결의 주소를 담는 헤더({@code common.sh}의 {@code KASL_DIRECT_CLIENT_IP_HEADER}). */
    static final String DIRECT_CLIENT_IP_HEADER = "X-Kasl-Client-Ip";

    private static final String EDGE_LISTEN = "192.0.2.5:8443";
    private static final String EDGE_TRUSTED = "192.0.2.10,192.0.2.16/28";
    private static final String PROXY_LISTEN = "192.0.2.5:8080";
    private static final String PROXY_TRUSTED = "192.0.2.10,192.0.2.16/28";
    /** 자체 프록시의 주소를 루프백으로 채운 결과 폴더(PROXY=external): ⑥-6이 이 PC에서 띄워 "믿는 출발지"로 요청해 본다. */
    static final String PROXY_LOOPBACK_OUT = "out-role-proxy-loopback";

    private final Checker c;
    private final BoxPath work;
    private final BoxPath siteConf;
    private final BoxPath serverConf;

    RoleChecks(Checker checker) {
        this.c = checker;
        this.work = checker.work();
        this.siteConf = work.resolve("site/" + SITE + "/deploy/site.conf");
        this.serverConf = work.resolve("site/" + SITE + "/server.conf");
    }

    private static Map<String, String> singleOuts() {
        Map<String, String> outs = new LinkedHashMap<>();
        for (String role : List.of("EDGE", "PROXY", "MALWARE_SCAN", "BACKUP", "AUDIT_UPLOAD", "KR_IP")) {
            outs.put(role, "out-role-" + role.toLowerCase(Locale.ROOT)
                    .replace('_', '-'));
        }
        return outs;
    }

    private static List<String> outs() {
        List<String> outs = new ArrayList<>(singleOuts().values());
        outs.add(ALL_EXTERNAL_OUT);
        outs.add(EDGE_LOOPBACK_OUT);
        outs.add(EDGE_DIRECT_OUT);
        outs.add(PROXY_LOOPBACK_OUT);
        return List.copyOf(outs);
    }

    void run() {
        c.step("②-4 역할별 스위치: 기본, 하나씩 external, 모두 external, 앞단 장비 없이(EDGE=direct), 잘못된 조합");
        String siteBase = c.read(siteConf);
        String serverBase = c.read(serverConf);
        defaults();
        single(siteBase, serverBase);
        allExternal(siteBase, serverBase);
        direct(siteBase, serverBase);
        rejected(siteBase, serverBase);
        edgeTrusted(siteBase, serverBase);
        accessLogPreserve();
        c.write(siteConf, siteBase);
        c.write(serverConf, serverBase);
    }

    /** 앱에 주는 접속 로그 보전 요청 파일 경로. */
    static final String ACCESS_LOG_REQUEST_ENV = "Environment=KASL_RETENTION_ACCESSLOGREQUESTFILE=/data/log-preserve/access-log.json";

    /**
     * 접속 로그 보전의 앱과 타이머가 함께 있는지. 앱 유닛에 요청 파일 경로나 그 폴더가 있으면 보전 타이머({@code log-preserve.timer})도 있어야 하고, 그 반대도 같다. 경로만 있으면
     * 보류 화면이 "접속 로그" 종류를 받는데 아무도 옮겨 적지 않는다. 타이머만 있으면 요청 파일이 없어 늘 실패한다. 서버가 지우는 접속 로그 날수도 같은 조건에서만 앱에 넘긴다.
     *
     * @param fs
     *            결과 폴더가 있는 파일(컨테이너 안, 테스트는 이 PC의 폴더)
     * @param out
     *            kasl-render가 채운 결과 폴더
     * @return 문제의 설명(없으면 빈 목록)
     */
    static List<String> accessLogPreserveProblems(BoxFs fs, BoxPath out) {
        BoxPath app = out.resolve("quadlet/" + SITE + "-app.container");
        List<String> appLines = fs.kind(app, true) == BoxFs.Kind.FILE
                ? Texts.lines(new String(fs.readBytes(app), StandardCharsets.UTF_8))
                : List.of();
        boolean env = appLines.contains(ACCESS_LOG_REQUEST_ENV);
        boolean anyEnv = !Checker.matchingLines(appLines, "^Environment=KASL_RETENTION_ACCESSLOGREQUESTFILE=")
                .isEmpty();
        boolean volume = !Checker.matchingLines(appLines, "^Volume=.*/log-preserve/requests:/data/log-preserve:rw$")
                .isEmpty();
        boolean timer = fs.kind(out.resolve("systemd-user/" + SITE + "-log-preserve.timer"), true) != BoxFs.Kind.NONE;
        List<String> problems = new ArrayList<>();
        if (anyEnv && !env) {
            problems.add("앱의 접속 로그 보전 요청 파일 경로가 /data/log-preserve/access-log.json이 아닙니다");
        }
        if (anyEnv != timer) {
            problems.add(timer
                    ? "접속 로그 보전 타이머가 있는데 앱에 요청 파일 경로가 없습니다(보전 요청이 늘 실패합니다)"
                    : "앱에 접속 로그 보전 요청 파일 경로가 있는데 보전 타이머가 없습니다(보류 화면이 받은 보전을 아무도 지키지 않습니다)");
        }
        if (volume != anyEnv) {
            problems.add("앱의 접속 로그 보전 폴더와 요청 파일 경로가 함께 있지 않습니다");
        }
        // 앞단이 Caddy일 때만 서버가 지우는 날수를 앱에 넘긴다. 보전과 같은 조건이다
        if (!Checker.matchingLines(appLines, "^Environment=KASL_LEGAL_DEPLOYEDACCESSLOGKEEPDAYS=[1-9][0-9]*$")
                .isEmpty() != anyEnv) {
            problems.add(anyEnv
                    ? "앞단이 Caddy인데 앱에 서버가 지우는 접속 로그 날수(KASL_LEGAL_DEPLOYEDACCESSLOGKEEPDAYS)가 없습니다"
                    : "앞단이 Caddy가 아닌데 앱에 서버가 지우는 접속 로그 날수가 있습니다");
        }
        return problems;
    }

    /** 채운 모든 결과 폴더에서 접속 로그 보전의 앱과 타이머가 함께 있는지. */
    private void accessLogPreserve() {
        List<String> outs = new ArrayList<>(List.of("out", "out-large"));
        outs.addAll(OUTS);
        // 앞 단계가 채운 다른 결과 폴더(회원·AI 모듈, 외부 DB)도 있으면 본다
        for (String other : List.of("out-member", "out-ai", RenderChecks.EXTERNAL_OUT, RenderChecks.EXTERNAL_DBA_OUT)) {
            if (c.exists(work.resolve(other + "/quadlet/" + SITE + "-app.container"))) {
                outs.add(other);
            }
        }
        int bad = 0;
        for (String out : outs) {
            if (!c.exists(work.resolve(out + "/quadlet/" + SITE + "-app.container"))) {
                c.fail(out + ": 앱 유닛이 없어 접속 로그 보전을 보지 못했습니다");
                bad++;
                continue;
            }
            for (String problem : accessLogPreserveProblems(c.fs(), work.resolve(out))) {
                c.fail(out + ": " + problem);
                bad++;
            }
        }
        if (bad == 0) {
            c.say("접속 로그 보전: 결과 폴더 " + outs.size() + "개 모두 앱의 요청 파일 경로와 보전 타이머가 함께 있거나 함께 없음");
        }
    }

    /** 기본(모두 recommended)으로 채운 결과(②의 {@code out}). */
    private void defaults() {
        BoxPath quadlet = work.resolve("out/quadlet");
        expectPresent("기본", quadlet, "tunnel.container", "caddy.container", "edge.network", "backup.container",
                "backup-dump.container", "audit-upload.container");
        expectPresent("기본", work.resolve("out/systemd-user"), "backup.timer", "audit-upload.timer",
                "log-preserve.timer", "log-preserve.service");
        BoxPath app = quadlet.resolve(SITE + "-app.container");
        expectLines("기본", app, "Environment=KASL_PROXY_TRUSTEDADDRESSES=10.90.3.10",
                "Volume=/run/clamav:/run/clamav:ro", "Environment=KASL_FILES_CLAMD_SOCKET=/run/clamav/clamd.ctl",
                "Environment=KASL_CACHEPURGE_PROVIDER=cloudflare",
                ACCESS_LOG_REQUEST_ENV);
        if (c.grep(app, "^PublishPort=") || c.grep(quadlet.resolve(SITE + "-caddy.container"),
                "^PublishPort=")) {
            c.fail("기본 구성인데 호스트 포트를 엽니다");
        }
        if (c.grep(app, "^Environment=KASL_STATUS_EXTERNALROLES=")) {
            c.fail("기본 구성인데 앱에 자체 구성으로 바꾼 역할을 알립니다");
        }
        expectAbsent("기본", work.resolve("out/systemd-user"), "caddy.socket", "gate.socket");
        expectAbsent("기본", quadlet, "gate.container");
        emergency(quadlet);
        if (c.grep(work.resolve("out/caddy/Caddyfile"), "^\\s*(@untrusted_source|bind fd/)")) {
            c.fail("기본 구성인데 앞단이 출발지를 보거나 넘겨받은 소켓에서 듣습니다(EDGE=external의 것입니다)");
        }
        c.say("기본: 터널·앞단·백업·감사 반출 유닛과 타이머, 앱의 clamd 소켓과 Cloudflare 캐시 퍼지");
    }

    /**
     * 비상 설정(②의 {@code out}은 {@code --emergency}로 채웠다): 호스트의 80·443을 PublishPort가 아니라 소켓 유닛이 열어 fd 3·4로 넘긴다(방문자의 주소가
     * 가려지지 않게). {@code --emergency} 없이 채운 폴더에는 비상용 유닛이 없다.
     */
    private void emergency(BoxPath quadlet) {
        BoxPath unit = quadlet.resolve(SITE + "-caddy-emergency.container");
        expectPresent("비상 설정", quadlet, "caddy-emergency.container");
        expectPresent("비상 설정", work.resolve("out/systemd-user"), "caddy-emergency.socket");
        expectLines("비상 설정", unit, "Requires=" + SITE + "-caddy-emergency.socket",
                "After=" + SITE + "-caddy-emergency.socket");
        if (c.grep(unit, "^(PublishPort|AddCapability)=")) {
            c.fail("비상용 리버스 프록시 유닛이 PublishPort로 포트를 열거나 capability를 더합니다(방문자의 주소가 가려집니다)");
        }
        List<String> listens = c.matching(work.resolve("out/systemd-user/" + SITE + "-caddy-emergency.socket"),
                "^ListenStream=");
        if (!listens.equals(List.of("ListenStream=80", "ListenStream=443"))) {
            c.fail("비상용 소켓 유닛은 80, 443을 이 차례로 열어야 합니다(fd 3, fd 4): " + listens);
        }
        BoxPath caddyfile = work.resolve("out/caddy/Caddyfile.emergency");
        String site = confValue("SITE_DOMAIN");
        expectLines("비상 설정", caddyfile, "\tbind fd/4 {", "\tbind fd/3 {", "\tredir https://{host}{uri} 308",
                "\t\theader_up CF-Connecting-IP {remote_host}", "\tlog_append visitor_ip {remote_host}",
                "http://" + site + ", http://www." + site + ", http://" + confValue("MEDIA_DOMAIN") + " {");
        if (c.count(caddyfile, "^\\s*reverse_proxy ") != 1) {
            c.fail("비상용 Caddyfile에 reverse_proxy가 하나가 아닙니다(80번은 HTTPS로 넘기기만 합니다)");
        }
        expectAbsent("--emergency 없이", work.resolve("out-large/quadlet"), "caddy-emergency.container");
        expectAbsent("--emergency 없이", work.resolve("out-large/systemd-user"), "caddy-emergency.socket");
        c.say("비상 설정: 소켓 유닛이 80·443을 열어 넘김(PublishPort 없음), 방문자 IP는 TCP 연결의 주소, --emergency 없이는 만들지 않음");
    }

    /** 역할을 하나씩 external로. */
    private void single(String siteBase, String serverBase) {
        for (Map.Entry<String, String> entry : SINGLE_OUTS.entrySet()) {
            String role = entry.getKey();
            String out = entry.getValue();
            c.write(siteConf, siteBase);
            c.write(serverConf, serverBase);
            c.setConfValue(siteConf, role, "external");
            switch (role) {
                case "EDGE" -> edgeExternal(serverBase, true);
                case "PROXY" -> {
                    edgeExternal(serverBase, false);
                    c.append(serverConf,
                            "PROXY_LISTEN=" + PROXY_LISTEN + "\nPROXY_TRUSTED=" + PROXY_TRUSTED + "\n");
                }
                case "MALWARE_SCAN" -> c.append(serverConf, "CLAMD_HOST=clamd.example.org\n");
                default -> {
                }
            }
            String notices = render(out, role);
            if (!notices.contains("알림: " + role + "=external") || !notices.contains(
                    "docs/environment/roles/" + role.toLowerCase(Locale.ROOT)
                            .replace('_', '-') + ".md")) {
                c.fail(role + "=external인데 KASL이 보증하지 않는 것과 역할 문서를 알리지 않았습니다");
            }
            switch (role) {
                case "EDGE" -> checkEdge(out);
                case "PROXY" -> checkProxy(out, notices);
                case "MALWARE_SCAN" -> checkMalwareScan(out);
                case "BACKUP" -> checkBackup(out);
                case "AUDIT_UPLOAD" -> checkAuditUpload(out);
                default -> c.say("KR_IP=external: 유닛은 그대로(갱신 타이머는 호스트의 server-setup --external kr-ip), 알림");
            }
        }
        // 자체 clamd 주소 없이(사이트의 MalwareScanner 빈): 앱에 clamd 설정이 없다
        c.write(siteConf, siteBase);
        c.write(serverConf, serverBase);
        c.setConfValue(siteConf, "MALWARE_SCAN", "external");
        render("out-unknown", "MALWARE_SCAN(빈)");
        if (c.grep(work.resolve("out-unknown/quadlet/" + SITE + "-app.container"), "KASL_FILES_CLAMD_")) {
            c.fail("MALWARE_SCAN=external이고 CLAMD_HOST가 없는데 앱에 clamd 설정이 있습니다");
        } else {
            c.say("MALWARE_SCAN=external, CLAMD_HOST 없음: 앱에 clamd 설정 없음(사이트의 MalwareScanner 빈)");
        }
    }

    private void edgeExternal(String serverBase, boolean listen) {
        c.setConfValue(siteConf, "EDGE", "external");
        c.setConfValue(siteConf, "EDGE_CLIENT_IP_HEADER", "X-Real-IP");
        c.write(serverConf, serverBase + (listen
                ? "EDGE_LISTEN=" + EDGE_LISTEN + "\nEDGE_TRUSTED=" + EDGE_TRUSTED + "\n"
                : ""));
    }

    private void checkEdge(String out) {
        BoxPath quadlet = work.resolve(out + "/quadlet");
        expectAbsent(out, quadlet, "tunnel.container");
        expectPresent(out, quadlet, "caddy.container", "edge.network");
        // 호스트 포트는 소켓 유닛이 열어 넘긴다: PublishPort를 거치면 Caddy가 출발지를 보지 못한다
        BoxPath caddyUnit = quadlet.resolve(SITE + "-caddy.container");
        expectLines(out, caddyUnit, "Requires=" + SITE + "-caddy.socket", "After=" + SITE + "-caddy.socket");
        if (c.grep(caddyUnit, "^PublishPort=")) {
            c.fail("EDGE=external인데 Caddy 유닛이 PublishPort로 포트를 엽니다(출발지가 가려집니다)");
        }
        BoxPath socket = work.resolve(out + "/systemd-user/" + SITE + "-caddy.socket");
        expectPresent(out, work.resolve(out + "/systemd-user"), "caddy.socket");
        expectLines(out, socket, "ListenStream=" + EDGE_LISTEN);
        BoxPath caddyfile = work.resolve(out + "/caddy/Caddyfile");
        expectLines(out, caddyfile, "\tbind fd/3 {",
                "\t@untrusted_source not remote_ip " + EDGE_TRUSTED.replace(',', ' '),
                "\thandle @untrusted_source {", "\t\trequest_header -X-Real-IP", "\t\trespond 403");
        List<String> lines = c.lines(caddyfile);
        if (lines.indexOf("\thandle @untrusted_source {") > lines.indexOf("\thandle @unknown_host {")
                || lines.indexOf("\thandle @untrusted_source {") > lines.indexOf("\timport maintenance")) {
            c.fail("EDGE=external인데 출발지 검사가 다른 처리보다 뒤에 있습니다(믿지 않는 출발지가 먼저 걸러져야 합니다)");
        }
        BoxPath app = quadlet.resolve(SITE + "-app.container");
        expectLines(out, app, "Environment=KASL_PROXY_CLIENTIPHEADER=X-Real-IP",
                "Environment=KASL_PROXY_TRUSTEDADDRESSES=10.90.3.10");
        if (c.grep(app, "KASL_CACHEPURGE_PROVIDER|cloudflare\\.api-token")) {
            c.fail("EDGE=external인데 앱 유닛이 Cloudflare 캐시 퍼지를 정합니다(사이트의 application.yaml이 정합니다)");
        }
        if (!c.contains(work.resolve(out + "/caddy/Caddyfile"), "{header.X-Real-IP}")) {
            c.fail("EDGE=external인데 앞단의 접속 로그가 사이트가 정한 방문자 IP 헤더를 쓰지 않습니다");
        }
        c.say("EDGE=external: 터널 없음, Caddy가 소켓 유닛이 연 " + EDGE_LISTEN + "에서 받고 출발지가 " + EDGE_TRUSTED
                + " 밖이면 403, 앱·로그의 방문자 IP 헤더, 캐시 퍼지는 사이트가 정함");
    }

    private void checkProxy(String out, String notices) {
        BoxPath quadlet = work.resolve(out + "/quadlet");
        expectAbsent(out, quadlet, "tunnel.container", "caddy.container", "edge.network");
        // 접속 로그는 자체 프록시에 있다: 이 서버에서 옮겨 적을 것이 없다
        expectAbsent(out, work.resolve(out + "/systemd-user"), "caddy.socket", "log-preserve.timer",
                "log-preserve.service");
        // 자체 프록시가 닿는 포트는 앱의 PublishPort가 아니라 소켓 유닛이 열어 게이트 컨테이너에 넘긴다: 앱은 넘겨받은 소켓에서 듣지 못하고,
        // PublishPort를 거치면 출발지가 가려진다
        expectPresent(out, quadlet, "gate.container");
        expectPresent(out, work.resolve(out + "/systemd-user"), "gate.socket");
        BoxPath gate = quadlet.resolve(SITE + "-gate.container");
        expectLines(out, gate, "Requires=" + SITE + "-gate.socket", "After=" + SITE + "-gate.socket",
                "Network=" + SITE + "-proxy.network:ip=10.90.3.10",
                "Exec=caddy run --config /etc/caddy/Caddyfile.gate --adapter caddyfile");
        if (c.count(gate, "^Network=") != 1) {
            c.fail("PROXY=external의 게이트 컨테이너는 proxy 네트워크에만 붙습니다(바깥으로 나갈 일이 없습니다)");
        }
        expectLines(out, work.resolve(out + "/systemd-user/" + SITE + "-gate.socket"), "ListenStream=" + PROXY_LISTEN);
        BoxPath app = quadlet.resolve(SITE + "-app.container");
        expectLines(out, app, "Environment=KASL_PROXY_TRUSTEDADDRESSES=10.90.3.10");
        // 앱에도 요청 파일 경로를 주지 않는다: 주면 보류 화면이 "접속 로그" 종류를 받는데 지킬 타이머가 없다
        if (c.grep(app, "KASL_RETENTION_ACCESSLOGREQUESTFILE|/log-preserve")) {
            c.fail("PROXY=external인데 앱에 접속 로그 보전 요청 파일이나 그 폴더를 줍니다(보전 타이머가 없습니다)");
        }
        if (c.grep(app, "^PublishPort=") || c.grep(gate, "^PublishPort=")) {
            c.fail("PROXY=external인데 앱이나 게이트 컨테이너가 PublishPort로 포트를 엽니다(출발지가 가려집니다)");
        }
        if (c.exists(work.resolve(out + "/caddy/Caddyfile")) || c.exists(work.resolve(out
                + "/caddy/Caddyfile.emergency")) || c.exists(work.resolve(out + "/caddy/maintenance.html"))
                || c.exists(work.resolve(out + "/caddy/down.html"))) {
            c.fail("PROXY=external인데 Caddy 설정을 채웠습니다");
        }
        BoxPath gateFile = work.resolve(out + "/caddy/Caddyfile.gate");
        expectLines(out, gateFile, "\tbind fd/3 {",
                "\t@untrusted_source not remote_ip " + PROXY_TRUSTED.replace(',', ' '), "\thandle @untrusted_source {",
                "\t\trespond 403", "\t\treverse_proxy " + SITE + "-app:8080 {");
        // 게이트 컨테이너는 출발지 검사와 넘기기만 한다: 점검 모드·본문 한도·접속 로그·요청 헤더 고치기는 자체 프록시의 일이다
        if (c.grep(gateFile, "^\\s*(request_body|log_append|header_up|request_header|import|file) ")) {
            c.fail("PROXY=external의 게이트 컨테이너 설정에 출발지 검사와 넘기기 밖의 처리가 있습니다");
        }
        List<String> lines = c.lines(gateFile);
        if (lines.indexOf("\thandle @untrusted_source {") > lines.indexOf("\thandle {")) {
            c.fail("PROXY=external인데 출발지 검사가 앱으로 넘기기보다 뒤에 있습니다");
        }
        if (!notices.contains("PROXY=external (확인 전")) {
            c.fail("PROXY=external의 알림에 '확인 전'이 없습니다");
        }
        c.say("PROXY=external(확인 전): 앞단·터널 없음, 게이트 컨테이너가 소켓 유닛이 연 " + PROXY_LISTEN + "에서 받고 출발지가 " + PROXY_TRUSTED
                + " 밖이면 403, 앱은 호스트 포트를 열지 않고 게이트 컨테이너의 고정 주소만 믿음, 접속 로그 보전 없음(앱에도 요청 파일 경로 없음)");
    }

    private void checkMalwareScan(String out) {
        BoxPath app = work.resolve(out + "/quadlet/" + SITE + "-app.container");
        // 자체 clamd에는 아웃바운드 프록시가 같은 포트로 잇는다
        expectLines(out, app, "Environment=KASL_FILES_CLAMD_HOST=10.90.6.10",
                "Environment=KASL_FILES_CLAMD_PORT=3310");
        if (!c.grep(work.resolve(out + "/outbound/haproxy.cfg"), "^\\tserver dest clamd\\.example\\.org:3310 ")) {
            c.fail(out + ": 아웃바운드 프록시가 3310을 자체 clamd로 잇지 않습니다");
        }
        if (c.grep(app, "/run/clamav")) {
            c.fail("MALWARE_SCAN=external인데 앱에 호스트 clamd 소켓을 붙입니다");
        }
        c.say("MALWARE_SCAN=external: 호스트 clamd 소켓 없음, 자체 clamd(TCP)는 아웃바운드 프록시로");
    }

    private void checkBackup(String out) {
        BoxPath quadlet = work.resolve(out + "/quadlet");
        expectAbsent(out, quadlet, "backup.container", "backup-dump.container");
        expectAbsent(out, work.resolve(out + "/systemd-user"), "backup.timer");
        expectPresent(out, quadlet, "predeploy-dump.container");
        expectLines(out, quadlet.resolve(SITE + "-app.container"), "Environment=KASL_STATUS_EXTERNALROLES=backup");
        c.say("BACKUP=external: 매일 덤프·restic 백업 유닛과 타이머 없음, 배포 직전 덤프는 남음(DB_DUMP=kasl)");
    }

    private void checkAuditUpload(String out) {
        expectAbsent(out, work.resolve(out + "/quadlet"), "audit-upload.container");
        expectAbsent(out, work.resolve(out + "/systemd-user"), "audit-upload.timer");
        expectLines(out, work.resolve(out + "/quadlet/" + SITE + "-app.container"),
                "Environment=KASL_STATUS_EXTERNALROLES=audit-upload");
        c.say("AUDIT_UPLOAD=external: 감사 반출 유닛과 타이머 없음, 앱은 audit-upload 결과 없음을 알리지 않음");
    }

    /** 모든 역할을 external로(외부 진입·앞단 프록시 포함). */
    private void allExternal(String siteBase, String serverBase) {
        c.write(siteConf, siteBase);
        for (String role : SINGLE_OUTS.keySet()) {
            c.setConfValue(siteConf, role, "external");
        }
        c.setConfValue(siteConf, "EDGE_CLIENT_IP_HEADER", "X-Real-IP");
        c.write(serverConf,
                serverBase + "PROXY_LISTEN=" + PROXY_LISTEN + "\nPROXY_TRUSTED=" + PROXY_TRUSTED + "\n");
        String notices = render(ALL_EXTERNAL_OUT, "모두 external");
        BoxPath quadlet = work.resolve(ALL_EXTERNAL_OUT + "/quadlet");
        expectAbsent(ALL_EXTERNAL_OUT, quadlet, "tunnel.container", "caddy.container", "edge.network",
                "backup.container", "backup-dump.container", "audit-upload.container");
        expectAbsent(ALL_EXTERNAL_OUT, work.resolve(ALL_EXTERNAL_OUT + "/systemd-user"), "backup.timer",
                "audit-upload.timer");
        expectPresent(ALL_EXTERNAL_OUT, quadlet, "app.container", "migrate.container", "db.container",
                "imaging.container", "predeploy-dump.container", "gate.container");
        expectLines(ALL_EXTERNAL_OUT, quadlet.resolve(SITE + "-app.container"),
                "Environment=KASL_STATUS_EXTERNALROLES=edge,proxy,malware-scan,backup,audit-upload,kr-ip");
        long count = notices.lines()
                .filter(line -> line.startsWith("알림: "))
                .count();
        if (count != SINGLE_OUTS.size()) {
            c.fail("모두 external인데 알림이 역할마다 하나가 아닙니다(" + count + "줄)");
        }
        c.say("모두 external: 앱·DB·imaging·스키마 변경·배포 직전 덤프와 자체 프록시가 닿는 문만 남고 역할마다 알림 " + count + "줄");
    }

    /**
     * 앞단 장비 없이 (EDGE=direct). 터널과 캐시 퍼지가 없고, 소켓 유닛이 80·443을 열어 Caddy에 넘기며, 인증서 폴더가 있고, 방문자 IP는 TCP 연결의 주소이며, 앞단 보호가 없다고
     * 알린다. 접속 로그·안내 응답·업로드 한도·점검 모드·오류 처리의 공통 부분은 기본 구성과 글자까지 같아야 한다.
     */
    private void direct(String siteBase, String serverBase) {
        String out = EDGE_DIRECT_OUT;
        c.write(siteConf, siteBase);
        c.write(serverConf, serverBase);
        c.setConfValue(siteConf, "EDGE", "direct");
        String notices = render(out, "EDGE(direct)");
        if (!notices.contains("알림: " + Role.DIRECT_NOTICE + "\n") || !Role.DIRECT_NOTICE.contains(
                "CDN·웹 방화벽 보호 없음: 서비스 거부 공격 흡수·웹 방화벽·CDN 캐시가 없습니다")) {
            c.fail("EDGE=direct인데 CDN·웹 방화벽 보호가 없다는 것을 운영자 PC(Role.DIRECT_NOTICE)와 같은 문구로 알리지 않았습니다");
        }
        if (notices.contains("=external")) {
            c.fail("EDGE=direct인데 자체 구성으로 바꾼 역할의 알림이 나왔습니다");
        }
        if (!Checker.hasLine(c.root()
                .resolve("infra/server/lib/common.sh"), "KASL_DIRECT_CLIENT_IP_HEADER=" + DIRECT_CLIENT_IP_HEADER)) {
            c.fail("EDGE=direct의 방문자 IP 헤더 이름이 common.sh와 다릅니다");
        }
        BoxPath quadlet = work.resolve(out + "/quadlet");
        expectAbsent(out, quadlet, "tunnel.container", "caddy-emergency.container");
        expectPresent(out, quadlet, "caddy.container", "edge.network");
        BoxPath caddyUnit = quadlet.resolve(SITE + "-caddy.container");
        expectLines(out, caddyUnit, "Requires=" + SITE + "-caddy.socket", "After=" + SITE + "-caddy.socket",
                "Environment=XDG_DATA_HOME=/data");
        if (c.grep(caddyUnit, "^PublishPort=")) {
            c.fail("EDGE=direct인데 Caddy 유닛이 PublishPort로 포트를 엽니다(방문자의 주소가 가려집니다)");
        }
        if (c.count(caddyUnit, "^Volume=.*/caddy-data:/data:rw$") != 1) {
            c.fail("EDGE=direct인데 인증서를 남길 폴더(caddy-data)를 Caddy에 붙이지 않았습니다");
        }
        expectPresent(out, work.resolve(out + "/systemd-user"), "caddy.socket");
        BoxPath socket = work.resolve(out + "/systemd-user/" + SITE + "-caddy.socket");
        List<String> listens = c.matching(socket, "^ListenStream=");
        if (!listens.equals(List.of("ListenStream=80", "ListenStream=443"))) {
            c.fail("EDGE=direct의 소켓 유닛은 80, 443을 이 차례로 열어야 합니다(fd 3, fd 4): " + listens);
        }
        BoxPath caddyfile = work.resolve(out + "/caddy/Caddyfile");
        String site = confValue("SITE_DOMAIN");
        String media = confValue("MEDIA_DOMAIN");
        expectLines(out, caddyfile, site + ", www." + site + ", " + media + " {", "\tbind fd/4 {",
                "\timport access_log {remote_host}",
                "\t\theader_up " + DIRECT_CLIENT_IP_HEADER + " {remote_host}", "\t\theader_up -CF-Connecting-IP",
                "\t\theader_up -X-Real-IP", "\t\theader_up -Forwarded",
                "http://" + site + ", http://www." + site + ", http://" + media + " {", "\tbind fd/3 {",
                "\tredir https://{host}{uri} 308");
        if (c.grep(caddyfile, "^\\s*(auto_https off|@untrusted_source|import access_log \\{header\\.)")) {
            c.fail("EDGE=direct인데 앞단이 자동 HTTPS를 끄거나, 출발지를 가리거나, 접속 로그의 방문자 IP를 헤더에서 읽습니다");
        }
        // 80번 블록은 넘기기만 한다: 앱에 닿는 reverse_proxy는 443 블록이 사용하는 app_proxy의 하나뿐이다
        if (c.count(caddyfile, "^\\s*reverse_proxy ") != 1) {
            c.fail("EDGE=direct의 Caddyfile에 reverse_proxy가 하나가 아닙니다(80번은 HTTPS로 넘기기만 합니다)");
        }
        String shared = sharedSnippets(caddyfile);
        if (shared.isEmpty() || !shared.equals(sharedSnippets(work.resolve("out/caddy/Caddyfile")))) {
            c.fail("EDGE=direct의 접속 로그·안내 응답(보안 헤더)·업로드 한도·오류 처리·점검 모드 공통 부분이 기본 구성과 다릅니다");
        }
        BoxPath app = quadlet.resolve(SITE + "-app.container");
        expectLines(out, app, "Environment=KASL_PROXY_CLIENTIPHEADER=" + DIRECT_CLIENT_IP_HEADER,
                "Environment=KASL_PROXY_TRUSTEDADDRESSES=10.90.3.10", "Environment=KASL_CACHEPURGE_PROVIDER=none");
        if (c.grep(app, "cloudflare\\.api-token") || c.grep(app, "^PublishPort=")) {
            c.fail("EDGE=direct인데 앱 유닛에 Cloudflare 캐시 퍼지 토큰이나 호스트 포트가 있습니다");
        }
        c.say("EDGE=direct: 터널 없음, Caddy가 소켓 유닛이 연 80·443을 넘겨받아 인증서를 직접 받음, 방문자 IP는 TCP 연결의 주소("
                + DIRECT_CLIENT_IP_HEADER + "), 캐시 퍼지 없음, 그 밖의 공통 부분은 기본 구성과 같음, CDN·웹 방화벽 보호 없음 알림");
    }

    private String confValue(String name) {
        for (String line : c.lines(siteConf)) {
            if (line.startsWith(name + "=")) {
                return line.substring(name.length() + 1);
            }
        }
        return "";
    }

    /** Caddyfile의 공통 부분: 접속 로그부터 앱으로 넘기는 부분 앞까지((access_log)·(notice)·(body_limits)·(errors)·(maintenance)). */
    private String sharedSnippets(BoxPath caddyfile) {
        String text = c.read(caddyfile);
        int from = text.indexOf("(access_log) {");
        int to = text.indexOf("# 앱으로 넘기는 부분");
        return from < 0 || to < from ? "" : text.substring(from, to);
    }

    /** 잘못된 값과 조합은 kasl-render가 거부한다. */
    private void rejected(String siteBase, String serverBase) {
        expectRejected(siteBase, serverBase, Map.of("EDGE", "cloudflare"), "", List.of(), "모르는 EDGE 값");
        expectRejected(siteBase, serverBase, Map.of("PROXY", "external"), "PROXY_LISTEN=" + PROXY_LISTEN
                + "\nPROXY_TRUSTED=" + PROXY_TRUSTED + "\n", List.of(), "EDGE=recommended에 PROXY=external");
        String edgeServer = "EDGE_LISTEN=" + EDGE_LISTEN + "\nEDGE_TRUSTED=" + EDGE_TRUSTED + "\n";
        Map<String, String> edgeSite = Map.of("EDGE", "external", "EDGE_CLIENT_IP_HEADER", "X-Real-IP");
        expectRejected(siteBase, serverBase, Map.of("EDGE", "external"), edgeServer,
                List.of(), "EDGE=external에 EDGE_CLIENT_IP_HEADER 없음");
        expectRejected(siteBase, serverBase, edgeSite, "EDGE_TRUSTED=" + EDGE_TRUSTED + "\n",
                List.of(), "EDGE=external에 EDGE_LISTEN 없음");
        expectRejected(siteBase, serverBase, Map.of(), "EDGE_LISTEN=" + EDGE_LISTEN + "\n", List.of(),
                "EDGE=recommended에 EDGE_LISTEN");
        // 자체 장비의 주소: 꼭 있어야 하고, 전체 대역과 틀린 형식은 받지 않는다
        expectRejected(siteBase, serverBase, edgeSite, "EDGE_LISTEN=" + EDGE_LISTEN + "\n", List.of(),
                "EDGE=external에 EDGE_TRUSTED 없음");
        for (String trusted : List.of("0.0.0.0/0", "::/0", "10.0.0.0/7", "192.0.2.300", "192.0.2.5/24",
                "192.0.2.10, 192.0.2.11", "192.0.2.10,", "edge.example.org")) {
            expectRejected(siteBase, serverBase, edgeSite, "EDGE_LISTEN=" + EDGE_LISTEN + "\nEDGE_TRUSTED=" + trusted
                    + "\n", List.of(), "EDGE_TRUSTED가 틀림(" + trusted + ")");
        }
        expectRejected(siteBase, serverBase, Map.of(), "EDGE_TRUSTED=" + EDGE_TRUSTED + "\n", List.of(),
                "EDGE=recommended에 EDGE_TRUSTED");
        expectRejected(siteBase, serverBase, Map.of("EDGE", "external", "EDGE_CLIENT_IP_HEADER", "X-Real-IP", "PROXY",
                "external"),
                "PROXY_LISTEN=" + PROXY_LISTEN + "\nPROXY_TRUSTED=" + PROXY_TRUSTED + "\nEDGE_TRUSTED=" + EDGE_TRUSTED
                        + "\n",
                List.of(), "PROXY=external에 EDGE_TRUSTED");
        expectRejected(siteBase, serverBase, Map.of("EDGE", "external", "EDGE_CLIENT_IP_HEADER", "X-Real-IP", "PROXY",
                "external"), "PROXY_LISTEN=" + PROXY_LISTEN + "\n", List.of(), "PROXY=external에 PROXY_TRUSTED 없음");
        // 자체 프록시의 주소: 게이트 컨테이너의 출발지 검사와 방화벽 규칙에 들어간다. EDGE_TRUSTED와 같은 규칙으로 거른다
        for (String trusted : List.of("0.0.0.0/0", "10.0.0.0/7", "192.0.2.300", "192.0.2.5/24", "192.0.2.10 192.0.2.11",
                "proxy.example.org")) {
            expectRejected(siteBase, serverBase, Map.of("EDGE", "external", "EDGE_CLIENT_IP_HEADER", "X-Real-IP",
                    "PROXY", "external"), "PROXY_LISTEN=" + PROXY_LISTEN + "\nPROXY_TRUSTED=" + trusted + "\n",
                    List.of(), "PROXY_TRUSTED가 틀림(" + trusted + ")");
        }
        expectRejected(siteBase, serverBase, Map.of(), "CLAMD_HOST=clamd.example.org\n", List.of(),
                "MALWARE_SCAN=recommended에 CLAMD_HOST");
        expectRejected(siteBase + "EGDE=external\n", serverBase, Map.of(), "", List.of(), "site.conf의 모르는 이름(EGDE)");
        // 도메인은 Caddy 설정과 유닛에 그대로 들어간다: 형식이 틀리면 채우지 않는다
        for (String domain : List.of("Church.example.org", "a.example.org b.example.org", "a.example.org;",
                "a.example.org{", "localhost", "")) {
            expectRejected(siteBase, serverBase, Map.of("SITE_DOMAIN", domain), "", List.of(),
                    "SITE_DOMAIN의 모양이 틀림(" + domain + ")");
        }
        expectRejected(siteBase, serverBase, Map.of("MEDIA_DOMAIN", "media.example.org/x"), "", List.of(),
                "MEDIA_DOMAIN의 모양이 틀림");
        expectRejected(siteBase, serverBase, edgeSite, edgeServer, List.of("--emergency"),
                "EDGE=external에 --emergency");
        // 앞단 장비 없이: 앞단 장비의 값과 자체 프록시, 비상 설정과 함께 쓰지 않는다. direct는 EDGE만의 값이다
        expectRejected(siteBase, serverBase, Map.of("EDGE", "direct", "EDGE_CLIENT_IP_HEADER", "X-Real-IP"), "",
                List.of(), "EDGE=direct에 EDGE_CLIENT_IP_HEADER");
        expectRejected(siteBase, serverBase, Map.of("EDGE", "direct"), edgeServer, List.of(),
                "EDGE=direct에 EDGE_LISTEN·EDGE_TRUSTED");
        expectRejected(siteBase, serverBase, Map.of("EDGE", "direct", "PROXY", "external"), "PROXY_LISTEN="
                + PROXY_LISTEN + "\nPROXY_TRUSTED=" + PROXY_TRUSTED + "\n", List.of(), "EDGE=direct에 PROXY=external");
        expectRejected(siteBase, serverBase, Map.of("EDGE", "direct"), "", List.of("--emergency"),
                "EDGE=direct에 --emergency");
        expectRejected(siteBase, serverBase, Map.of("BACKUP", "direct"), "", List.of(), "EDGE가 아닌 역할에 direct");
    }

    /**
     * 자체 장비의 주소. 넓은 대역(/16보다 넓다)은 받되 경고한다. 서버({@code common.sh})와 운영자 PC({@link EdgeTrusted})가 같은 값에 같은 판정을 내는지 본다. 끝으로
     * 루프백을 믿는 구성을 채워 둔다(⑥-4가 띄워 본다).
     */
    private void edgeTrusted(String siteBase, String serverBase) {
        Path common = c.root()
                .resolve("infra/server/lib/common.sh");
        if (!Checker.hasLine(common, "KASL_EDGE_TRUSTED_MIN_PREFIX=" + EdgeTrusted.MIN_PREFIX)
                || !Checker.hasLine(common, "KASL_EDGE_TRUSTED_WARN_PREFIX=" + EdgeTrusted.WARN_PREFIX)
                || !Checker.hasLine(common, "KASL_EDGE_TRUSTED_MAX_ENTRIES=" + EdgeTrusted.MAX_ENTRIES)) {
            c.fail("EDGE_TRUSTED의 기준(거부·경고하는 대역의 길이, 개수)이 common.sh와 kasl-infra-tools의 EdgeTrusted에서 다릅니다");
        }
        for (String value : List.of("192.0.2.10", "192.0.2.10,192.0.2.16/28", "10.0.0.0/8", "172.16.0.0/15,192.0.2.1",
                "172.16.0.0/16", "192.0.2.10/32", "0.0.0.0/0", "0.0.0.0", "10.0.0.0/7", "::/0", "192.0.2.300",
                "192.0.2.5/24", "192.0.2.1/33", "192.0.2.10,", ",192.0.2.10", "192.0.2.10 192.0.2.11", "")) {
            ProcResult result = c.proc("bash", "-c",
                    "source \"$1\"; if kasl_edge_trusted_problem \"$2\" >/dev/null; then echo ok;"
                            + " kasl_edge_trusted_wide \"$2\"; else echo problem; fi",
                    "edge-trusted", c.src("infra/server/lib/common.sh")
                            .toString(),
                    value)
                    .capture()
                    .run();
            String java = EdgeTrusted.problem(value) != null
                    ? "problem"
                    : String.join("\n", "ok", String.join("\n", EdgeTrusted.wide(value)))
                            .strip();
            if (!result.out()
                    .strip()
                    .equals(java)) {
                c.fail("EDGE_TRUSTED=" + value + "의 판정이 서버(common.sh: " + result.out()
                        .strip()
                        .replace('\n', ' ') + ")와 운영자 PC(EdgeTrusted: " + java.replace('\n', ' ') + ")에서 다릅니다");
            }
        }
        c.say("EDGE_TRUSTED: 서버와 운영자 PC의 판정이 같습니다(거부: 없음·전체 대역·/8보다 넓음·IPv6·틀린 모양, 경고: /16보다 넓음)");
        c.write(siteConf, siteBase);
        c.setConfValue(siteConf, "EDGE", "external");
        c.setConfValue(siteConf, "EDGE_CLIENT_IP_HEADER", "X-Real-IP");
        c.write(serverConf, serverBase + "EDGE_LISTEN=" + EDGE_LISTEN + "\nEDGE_TRUSTED=127.0.0.1\n");
        render(EDGE_LOOPBACK_OUT, "EDGE(루프백을 믿음)");
        // 자체 프록시의 주소를 루프백으로(PROXY=external): ⑥-6이 띄워 본다
        c.setConfValue(siteConf, "PROXY", "external");
        c.write(serverConf, serverBase + "PROXY_LISTEN=" + PROXY_LISTEN + "\nPROXY_TRUSTED=127.0.0.1\n");
        render(PROXY_LOOPBACK_OUT, "PROXY(루프백을 믿음)");
    }

    private void expectRejected(String siteBase, String serverBase, Map<String, String> site, String server,
            List<String> extra, String what) {
        c.write(siteConf, siteBase);
        for (Map.Entry<String, String> entry : site.entrySet()) {
            c.setConfValue(siteConf, entry.getKey(), entry.getValue());
        }
        c.write(serverConf, serverBase + server);
        List<String> command = command("out-unknown");
        command.addAll(extra);
        ProcResult result = c.proc(command)
                .stdout(Sink.discard())
                .stderr(Sink.capture())
                .run();
        if (result.ok()) {
            c.fail(what + "인데 kasl-render가 성공했습니다");
        } else {
            c.say(what + ": kasl-render가 거부함");
        }
    }

    private List<String> command(String out) {
        return new ArrayList<>(List.of(c.src("infra/server/tools/kasl-render").toString(), SITE, "--out",
                work.resolve(out)
                        .toString(),
                "--image-app", IMAGE_APP));
    }

    /** kasl-render로 채운다. 실패하면 알린다. 표준 오류(알림)를 돌려준다. */
    private String render(String out, String what) {
        c.delete(work.resolve(out));
        ProcResult result = c.proc(command(out))
                .stdout(Sink.discard())
                .stderr(Sink.capture())
                .run();
        if (!result.ok()) {
            c.context()
                    .err()
                    .print(result.stderr());
            c.fail("kasl-render (" + what + "=external)");
        }
        return result.stderr();
    }

    private void expectPresent(String what, BoxPath dir, String... names) {
        for (String name : names) {
            if (!c.exists(dir.resolve(SITE + "-" + name))) {
                c.fail(what + ": 있어야 할 유닛이 없습니다: " + SITE + "-" + name);
            }
        }
    }

    private void expectAbsent(String what, BoxPath dir, String... names) {
        for (String name : names) {
            if (c.exists(dir.resolve(SITE + "-" + name))) {
                c.fail(what + ": 만들지 않아야 할 유닛이 있습니다: " + SITE + "-" + name);
            }
        }
    }

    private void expectLines(String what, BoxPath unit, String... lines) {
        for (String line : lines) {
            if (c.countLine(unit, line) != 1) {
                c.fail(what + ": " + unit.name() + "에 줄이 한 번 있어야 합니다: " + line);
            }
        }
    }
}
