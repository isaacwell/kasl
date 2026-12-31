package dev.isaacwell.kasl.repotools.checkdeploy;

import static dev.isaacwell.kasl.repotools.checkdeploy.Checker.SITE;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.infra.site.ExtraHosts;
import dev.isaacwell.kasl.infra.site.SiteCacheVolumes;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxPath;

/**
 * 사이트가 추가하는 쓰기 폴더({@code SITE_CACHE_VOLUMES})와 호스트({@code EXTRA_HOSTS}).
 * <ul>
 * <li>②-12: 지정하지 않으면 유닛과 Caddyfile에 아무것도 추가하지 않는지, 지정하면 앱에만 폴더를 연결하고 추가 컨테이너의 네트워크에 앱을 연결하지 않는지, 알림을 표시하는지, 올바르지 않은 값을
 * 거부하고 서버와 운영자 PC의 판정과 문구가 같은지
 * <li>⑥-10: 채운 Caddyfile을 운영과 같은 Caddy로 실행해, 추가 컨테이너가 방문자 IP 헤더를 지어내 앱에 닿을 수 없는지(403), 선언하지 않은 호스트가 421인지, 점검 모드가 본
 * 사이트에만 적용되는지 확인
 * </ul>
 */
final class SiteExtensionChecks {

    /** 두 값을 지정한 결과 폴더. Quadlet dry-run(④)도 본다. */
    static final String OUT = "out-extensions";

    private static final String HOST = "files.example.kr";
    private static final String NETWORK = "10.90.7.";
    private static final String PREFIX = CaddyChecks.LAB_PREFIX + "-ext";
    private static final String CADDY = PREFIX + "-caddy";
    private static final String VISITOR = "203.0.113.9";
    private static final String FORGED = "198.51.100.77";

    private final Checker c;
    private final BoxPath work;
    private final BoxPath siteConf;
    /** 검사용 추가 컨테이너 네트워크의 대역의 앞 세 자리. Podman이 비어 있는 대역을 배정한다. */
    private String labNetwork = "";

    SiteExtensionChecks(Checker checker) {
        this.c = checker;
        this.work = checker.work();
        this.siteConf = work.resolve("site/" + SITE + "/deploy/site.conf");
    }

    /** ②-12 채운 결과. */
    void render() {
        c.step("②-12 사이트의 산출물 폴더와 추가 호스트 (SITE_CACHE_VOLUMES, EXTRA_HOSTS)");
        String base = c.read(siteConf);
        absent();
        c.setConfValue(siteConf, SiteCacheVolumes.KEY, "reports thumbnails");
        c.setConfValue(siteConf, ExtraHosts.KEY, HOST + "=ext-viewer:8080 docs.example.kr=ext-docs:9000");
        ProcResult result = kaslRender(OUT, "--emergency");
        if (result.ok()) {
            present(result.stderr());
        } else {
            c.fail("kasl-render (SITE_CACHE_VOLUMES, EXTRA_HOSTS): " + result.stderr());
        }
        c.write(siteConf, base);
        rejected(base);
        sameJudgement();
    }

    private void absent() {
        BoxPath out = work.resolve("out");
        boolean clean = !c.exists(out.resolve("quadlet/" + SITE + "-ext.network"));
        for (BoxPath unit : c.list(out.resolve("quadlet"))) {
            clean = clean && !c.grep(unit, "site-cache|-ext\\.network");
        }
        if (clean && !c.grep(out.resolve("caddy/Caddyfile"), "@ext_network|@extra_host_")) {
            c.say("지정하지 않으면 유닛과 Caddyfile에 추가하는 것이 없습니다");
        } else {
            c.fail("SITE_CACHE_VOLUMES·EXTRA_HOSTS를 지정하지 않았는데 결과에 그 설정이 있습니다");
        }
    }

    private void present(String notices) {
        BoxPath quadlet = work.resolve(OUT + "/quadlet");
        BoxPath app = quadlet.resolve(SITE + "-app.container");
        List<String> bad = new ArrayList<>();
        for (String name : List.of("reports", "thumbnails")) {
            if (c.count(app, "^Volume=/.*/" + SITE + "/site-cache/" + name + ":/data/site-cache/" + name
                    + ":rw,noexec,nosuid,nodev$") != 1) {
                bad.add("앱 유닛에 " + name + " 폴더가 연결되지 않음");
            }
        }
        for (BoxPath unit : c.list(quadlet)) {
            if (!unit.equals(app) && c.contains(unit, "/site-cache/")) {
                bad.add(unit.name() + "에도 산출물 폴더가 연결됨");
            }
            // 추가 컨테이너의 네트워크에는 리버스 프록시만 연결한다
            if (!unit.name()
                    .equals(SITE + "-caddy.container") && c.grep(unit, "^Network=.*-ext\\.network")) {
                bad.add(unit.name() + "이 추가 컨테이너의 네트워크에 연결됨");
            }
        }
        BoxPath network = quadlet.resolve(SITE + "-ext.network");
        if (!c.exists(network) || !c.hasLine(network, "Internal=true")
                || !c.hasLine(network, "Subnet=" + NETWORK + "0/24")
                || !c.hasLine(quadlet.resolve(SITE + "-caddy.container"),
                        "Network=" + SITE + "-ext.network:ip=" + NETWORK + "10")) {
            bad.add("추가 컨테이너의 네트워크가 없거나 리버스 프록시의 주소가 고정되지 않음");
        }
        if (c.grep(work.resolve(OUT + "/caddy/Caddyfile.emergency"), "@extra_host_")) {
            bad.add("비상 설정에 추가 호스트가 있음");
        }
        if (!notices.contains(SiteCacheVolumes.NOTICE) || !notices.contains(ExtraHosts.NOTICE)) {
            bad.add("kasl-render가 KASL이 보증하지 않는 것을 알리지 않음: " + notices);
        }
        if (bad.isEmpty()) {
            c.say("산출물 폴더는 앱에만(noexec) 연결하고, 추가 컨테이너의 네트워크에는 리버스 프록시만 고정 주소로 연결하며, 두 값의 알림을 표시합니다");
        } else {
            c.fail("SITE_CACHE_VOLUMES·EXTRA_HOSTS의 결과: " + String.join(", ", bad));
        }
    }

    private void rejected(String base) {
        for (List<String> bad : List.of(List.of(SiteCacheVolumes.KEY, "../uploads", "형식이 올바르지 않습니다"),
                List.of(SiteCacheVolumes.KEY, "uploads", "KASL이 사용하는 폴더"),
                List.of(ExtraHosts.KEY, HOST + "=app", "대상이 올바르지 않습니다"),
                List.of(ExtraHosts.KEY, HOST + "=ext-a:80", "대상이 올바르지 않습니다"))) {
            c.setConfValue(siteConf, bad.get(0), bad.get(1));
            expectRejected(bad.get(0) + "=" + bad.get(1), bad.get(2));
            c.write(siteConf, base);
        }
        c.setConfValue(siteConf, ExtraHosts.KEY, HOST + "=ext-viewer:8080");
        c.setConfValue(siteConf, "EDGE", "direct");
        expectRejected("EDGE=direct에 추가 호스트", "인증서를 발급하지 않습니다");
        c.write(siteConf, base);
    }

    /** 서버(common.sh)와 운영자 PC의 판정과 문구를 비교한다. */
    private void sameJudgement() {
        String longName = "a".repeat(30);
        List<String> volumes = List.of("", " ", "reports", " a  b ", "a b c d", "a b c d e", "a a", "A", "a_b", "-a",
                "a-", "a/b", "..", "a:b", "a,b", "a\tb", "@SITE@", "$HOME", "*", "한글", longName, longName + "a",
                String.join(" ", SiteCacheVolumes.RESERVED.subList(0, 4)), "site-data", "log-preserve", "maint");
        int different = 0;
        for (String value : volumes) {
            different += differs("kasl_site_cache_problem", SiteCacheVolumes.problem(value), value);
        }
        String target = "=ext-viewer:8080";
        String site = "example.kr";
        String media = "media.example.kr";
        List<String> hosts = List.of("", " ", HOST + target, HOST + target + "  b.example.kr=ext-b:1024", HOST, target,
                HOST + "=", HOST + "=app", HOST + "=app:8080", HOST + "=" + SITE + "-db:5432", HOST + "=ext-:8080",
                HOST + "=ext-a", HOST + "=ext-a:", HOST + "=ext-a:1023", HOST + "=ext-a:65535", HOST + "=ext-a:65536",
                HOST + "=ext-a:99999", HOST + "=ext-a:08080", HOST + "=ext-A:8080", HOST + "=ext-a_b:8080",
                HOST + "=ext-a-:8080", HOST + "=ext-a:8080}", HOST + "=10.90.3.10:8080", HOST + "=ext-a:8080=b",
                HOST + "=ext-" + longName + ":8080", HOST + "=ext-" + longName + "a:8080", "Files.example.kr" + target,
                "*.example.kr" + target, "files" + target, "192.0.2.1" + target, HOST + ":443" + target,
                HOST + "," + target, "@SITE_DOMAIN@" + target, site + target, "www." + site + target, media + target,
                HOST + target + " " + HOST + "=ext-b:8080", many(ExtraHosts.MAX), many(ExtraHosts.MAX + 1));
        for (String value : hosts) {
            for (List<String> roles : List.of(List.of("recommended", "recommended"), List.of("external", "external"),
                    List.of("direct", "recommended"))) {
                different += differs("kasl_extra_hosts_problem",
                        ExtraHosts.problem(value, site, media, roles.get(0), roles.get(1)), value, site, media,
                        roles.get(0), roles.get(1));
            }
        }
        if (different == 0) {
            c.say("서버와 운영자 PC의 판정과 문구가 같습니다(SITE_CACHE_VOLUMES " + volumes.size() + "개, EXTRA_HOSTS " + hosts.size()
                    + "개)");
        }
    }

    private static String many(int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> "h" + i + ".example.org=ext-viewer:8080")
                .collect(Collectors.joining(" "));
    }

    private int differs(String function, @Nullable String expected, String... args) {
        List<String> command = new ArrayList<>(List.of("bash", "-c", "source \"$1\"; shift; " + function + " \"$@\"",
                "extensions", c.src("infra/server/lib/common.sh")
                        .toString()));
        command.addAll(Arrays.asList(args));
        ProcResult result = c.proc(command)
                .capture()
                .run();
        String server = result.out()
                .strip();
        if (result.ok() == (expected == null) && server.equals(expected == null ? "" : expected)) {
            return 0;
        }
        c.fail(function + " " + String.join(" | ", args) + ": 서버의 판정(" + server + ")과 운영자 PC의 판정(" + expected
                + ")이 다릅니다");
        return 1;
    }

    private void expectRejected(String what, String message) {
        ProcResult result = kaslRender("out-unknown");
        if (result.ok() || !result.stderr()
                .contains(message)) {
            c.fail(what + ": kasl-render가 이유와 함께 거부하지 않았습니다: " + result.stderr());
        } else {
            c.say(what + ": kasl-render가 거부함");
        }
    }

    private ProcResult kaslRender(String out, String... extra) {
        List<String> command = new ArrayList<>(List.of(c.src("infra/server/tools/kasl-render")
                .toString(), SITE, "--out",
                work.resolve(out)
                        .toString(),
                "--image-app", "localhost/" + SITE + ":0.0.0"));
        command.addAll(List.of(extra));
        c.delete(work.resolve(out));
        return c.proc(command)
                .stdout(Sink.discard())
                .stderr(Sink.capture())
                .run();
    }

    // --- ⑥-10 실제 Caddy ------------------------------------------------------------

    /** ⑥-10. 컨테이너와 네트워크의 이름이 고정되어 있으므로 ⑥의 PC 전체 잠금 안에서 실행한다. */
    void lab(@Nullable String caddyImage, List<Cleanups.Registration> cleanups) {
        String check = "추가 호스트를 Caddy로 실행해 보기";
        BoxPath rendered = work.resolve(OUT + "/caddy");
        if (!c.exists(rendered.resolve("Caddyfile"))) {
            c.skip(check, "②-12의 Caddyfile이 없습니다");
            return;
        }
        String missing = caddyImage == null ? "images.env에 IMAGE_CADDY가 없습니다" : c.pullImage(caddyImage);
        if (missing != null) {
            c.skip(check, missing);
            return;
        }
        String image = String.valueOf(caddyImage);
        cleanups.add(c.context()
                .cleanups()
                .register("추가 호스트 검사용 컨테이너와 네트워크 지우기", this::down));
        BoxPath lab = work.resolve("ext-lab");
        c.delete(lab);
        c.mkdirs(lab.resolve("maint"), lab.resolve("caddy"));
        c.copy(rendered.resolve("down.html"), lab.resolve("caddy/down.html"));
        c.copy(rendered.resolve("maintenance.html"), lab.resolve("maint/notice.html"));
        for (String name : List.of("app", "viewer")) {
            c.mkdirs(lab.resolve(name));
            c.write(lab.resolve(name + "/Caddyfile"), """
                    {
                    	admin off
                    	auto_https off
                    }
                    :8080 {
                    	respond "%s ip={header.CF-Connecting-IP} body={http.request.body}" 200
                    }
                    """.formatted(name));
        }
        Path errors = c.hostWork()
                .resolve("ext-lab-podman.err");
        Checker.delete(errors);
        down();
        boolean started = run(errors, "network", "create", "--internal", PREFIX + "-edge")
                && run(errors, "network", "create", "--internal", PREFIX + "-ext") && assigned()
                && writeCaddyfile(rendered, lab)
                && server(errors, lab, "app", "-edge:alias=" + SITE + "-app", image)
                && server(errors, lab, "viewer", "-ext:alias=" + SITE + "-ext-viewer", image)
                && run(errors, "run", "--detach", "--name", CADDY, "--security-opt", "label=disable", "--network",
                        PREFIX + "-edge", "--network", PREFIX + "-ext:ip=" + labNetwork + "10", "--tmpfs",
                        "/run/caddy:rw,mode=1777", "--tmpfs", "/var/log/caddy:rw,mode=1777",
                        mount(lab.resolve("caddy"), "/etc/caddy"), mount(lab.resolve("maint"), "/srv/maint"), image,
                        "caddy", "run", "--config", "/etc/caddy/Caddyfile", "--adapter", "caddyfile")
                && run(errors, "run", "--detach", "--name", PREFIX + "-client", "--security-opt", "label=disable",
                        "--network", PREFIX + "-edge", image, "sleep", "300");
        if (started) {
            labChecks(lab);
        } else {
            c.catLocal(errors);
            c.skip(check, "검사용 네트워크나 컨테이너를 만들지 못했습니다");
        }
        down();
    }

    /** Podman이 추가 컨테이너의 네트워크에 배정한 대역(/24)을 읽는다. */
    private boolean assigned() {
        String subnet = c.podman("network", "inspect", "--format", "{{range .Subnets}}{{.Subnet}}{{end}}",
                PREFIX + "-ext")
                .capture()
                .run()
                .stdout()
                .strip();
        if (!subnet.endsWith(".0/24")) {
            return false;
        }
        labNetwork = subnet.substring(0, subnet.length() - "0/24".length());
        return true;
    }

    /** 운영의 대역은 이 PC의 다른 네트워크와 겹칠 수 있으므로 배정받은 대역으로 변경한다. */
    private boolean writeCaddyfile(BoxPath rendered, BoxPath lab) {
        c.write(lab.resolve("caddy/Caddyfile"), c.read(rendered.resolve("Caddyfile"))
                .replace(NETWORK, labNetwork));
        return true;
    }

    private void labChecks(BoxPath lab) {
        String domain = c.lines(siteConf)
                .stream()
                .filter(line -> line.startsWith("SITE_DOMAIN="))
                .map(line -> line.substring("SITE_DOMAIN=".length()))
                .findFirst()
                .orElse("");
        List<String> bad = new ArrayList<>();
        String viewer = "viewer ip=" + VISITOR + " body= 200";
        for (int tries = 0; tries < 20 && !request("client", HOST, VISITOR, "").equals(viewer); tries++) {
            sleep();
        }
        expect(bad, "추가 호스트", request("client", HOST, VISITOR, ""), viewer);
        expect(bad, "본 사이트", request("client", domain, VISITOR, ""), "app ip=" + VISITOR + " body= 200");
        expect(bad, "선언하지 않은 호스트", request("client", "other.example.kr", VISITOR, ""), " 421");
        expect(bad, "2MB보다 큰 본문",
                request("client", HOST, VISITOR,
                        "--header 'Expect:' --data-binary @/tmp/big --output /dev/null "),
                " 413");
        // 추가 컨테이너가 방문자 IP를 지어내 본 사이트나 추가 호스트로 보내는 요청
        expect(bad, "추가 컨테이너 → 본 사이트", request("viewer", domain, FORGED, ""), " 403");
        expect(bad, "추가 컨테이너 → 추가 호스트", request("viewer", HOST, FORGED, ""), " 403");
        String log = c.podman("exec", CADDY, "cat", "/var/log/caddy/access.log")
                .capture()
                .run()
                .stdout();
        if (!log.contains(HOST) || !log.contains(VISITOR) || log.contains(FORGED)) {
            bad.add("접속 로그에 추가 호스트의 요청이 없거나 지어낸 방문자 IP가 있음: " + log);
        }
        c.write(lab.resolve("maint/on"), "");
        expect(bad, "점검 모드의 본 사이트", request("client", domain, VISITOR, "--output /dev/null "), " 503");
        expect(bad, "점검 모드의 추가 호스트", request("client", HOST, VISITOR, ""), viewer);
        c.delete(lab.resolve("maint/on"));
        c.podman("stop", "--time", "0", PREFIX + "-viewer")
                .quiet()
                .run();
        expect(bad, "추가 컨테이너가 중지됨", request("client", HOST, VISITOR, "--output /dev/null "), " 503");
        expect(bad, "추가 컨테이너가 중지된 때의 본 사이트", request("client", domain, VISITOR, ""),
                "app ip=" + VISITOR + " body= 200");
        if (bad.isEmpty()) {
            c.say("추가 호스트: 전달과 본문 한도 2MB, 선언하지 않은 호스트 421, 추가 컨테이너에서 온 요청 403(지어낸 방문자 IP가 앱과 접속 로그에 남지 않음), 점검 모드는 본 사이트에만 적용");
        } else {
            c.fail("추가 호스트의 Caddy 실험: " + String.join(" / ", bad));
        }
    }

    private static void expect(List<String> bad, String what, String actual, String expected) {
        if (!actual.equals(expected)) {
            bad.add(what + ": 기대 '" + expected + "', 실제 '" + actual + "'");
        }
    }

    /** 컨테이너에서 Caddy의 8080으로 요청해 "본문 상태 코드"를 받는다. */
    private String request(String from, String host, String ip, String options) {
        String address = from.equals("viewer") ? labNetwork + "10" : CADDY;
        return c.podman("exec", PREFIX + "-" + from, "sh", "-c",
                "[ -e /tmp/big ] || truncate -s 3000000 /tmp/big; curl --silent --max-time 10 --header 'Host: " + host
                        + "' --header 'CF-Connecting-IP: " + ip + "' " + options + "--write-out ' %{http_code}' http://"
                        + address + ":8080/")
                .capture()
                .run()
                .stdout()
                .stripTrailing();
    }

    private boolean server(Path errors, BoxPath lab, String name, String network, String image) {
        return run(errors, "run", "--detach", "--name", PREFIX + "-" + name, "--security-opt", "label=disable",
                "--network", PREFIX + network, mount(lab.resolve(name), "/etc/caddy"), image, "caddy", "run",
                "--config", "/etc/caddy/Caddyfile", "--adapter", "caddyfile");
    }

    private String mount(BoxPath folder, String target) {
        return "--mount=" + c.mountArgs(folder, target, true)
                .getLast();
    }

    private boolean run(Path errors, String... args) {
        return c.podman(args)
                .stdout(Sink.discard())
                .stderr(Sink.append(errors))
                .run()
                .ok();
    }

    private void down() {
        c.podman("rm", "--force", "--ignore", "--time", "0", PREFIX + "-client", CADDY, PREFIX + "-app",
                PREFIX + "-viewer")
                .quiet()
                .run();
        c.podman("network", "rm", "--force", PREFIX + "-edge", PREFIX + "-ext")
                .quiet()
                .run();
    }

    private static void sleep() {
        try {
            Thread.sleep(Duration.ofMillis(500));
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
        }
    }
}
