package dev.isaacwell.kasl.repotools.checkdeploy;

import static dev.isaacwell.kasl.repotools.checkdeploy.Checker.SITE;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.infra.site.ApiCallerNames;
import dev.isaacwell.kasl.infra.site.InboundCallerNames;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxPath;

/**
 * 무중단 배포({@code DEPLOY_STRATEGY=blue-green})의 유닛과 전환.
 * <ul>
 * <li>②-11: 기본값 {@code single}의 결과에 색 유닛이나 표시 파일의 연결이 섞이지 않는지, 색 유닛 둘과 두 색의 대상을 담은 Caddyfile을 만드는지, 조건에 맞지 않는 규모와 조합을
 * 거부하는지, 색 이미지의 기록이 없으면(첫 배포 전) 운영 중인 유닛을 그대로 만드는지
 * <li>⑥-9: 채운 Caddyfile을 운영과 같은 Caddy로 실행하고 {@code common.sh}의 {@code kasl_slot_switch}로 전환하는 동안 실패하는 요청이 없는지, 이전 앱이 받은
 * 요청이 이전 앱에서 끝나는지, 표시 파일이 없으면 blue인지
 * </ul>
 */
final class BlueGreenChecks {

    /** 색 유닛 둘로 채운 결과 폴더. Quadlet dry-run(④)도 본다. */
    static final String OUT = "out-blue-green";

    private static final String IMAGE_BLUE = "localhost/" + SITE + ":1.0.0";
    private static final String IMAGE_GREEN = "localhost/" + SITE + ":1.1.0";
    private static final String PREFIX = CaddyChecks.LAB_PREFIX + "-slot";
    private static final int SWITCHES = 20;
    /** 진행 중인 응답의 크기. 초당 8MB로 받으므로 전환과 이전 앱의 중지가 받는 도중에 일어난다. */
    private static final long SLOW_BYTES = 40L * 1024 * 1024;

    private final Checker c;
    private final BoxPath work;
    private final BoxPath siteConf;
    private final BoxPath setupConf;
    private final BoxPath slotImages;

    BlueGreenChecks(Checker checker) {
        this.c = checker;
        this.work = checker.work();
        this.siteConf = work.resolve("site/" + SITE + "/deploy/site.conf");
        this.setupConf = work.resolve("etc-kasl/setup.conf");
        this.slotImages = work.resolve("site/" + SITE + "/state/slot-images.env");
    }

    /** ②-11 채운 결과. */
    void render() {
        c.step("②-11 무중단 배포(DEPLOY_STRATEGY=blue-green): 색 유닛, 두 대상의 Caddyfile, 거부하는 규모와 조합");
        single();
        String siteBase = c.read(siteConf);
        String setupBase = c.read(setupConf);
        c.setConfValue(siteConf, "DEPLOY_STRATEGY", "blue-green");
        expectRejected("규모 standard에서 blue-green", "규모 large");
        c.setConfValue(setupConf, "SIZE", "large");
        beforeFirstDeploy();
        c.mkdirs(slotImages.parent());
        c.write(slotImages, "IMAGE_BLUE=" + IMAGE_BLUE + "\nIMAGE_GREEN=" + IMAGE_GREEN + "\n");
        blueGreen();
        callerSecrets();
        rejected();
        c.delete(slotImages);
        c.write(siteConf, siteBase);
        c.write(setupConf, setupBase);
    }

    /** 기본값의 결과(②의 {@code out}): 무중단 배포가 없을 때와 같은 유닛이다. */
    private void single() {
        BoxPath quadlet = work.resolve("out/quadlet");
        expectFiles("single", quadlet, List.of("app.container"), List.of("app-blue.container", "app-green.container"));
        expectFiles("single", work.resolve("out/systemd-user"), List.of(), List.of("app-active.service"));
        BoxPath app = quadlet.resolve(SITE + "-app.container");
        expectLines("single", app, "# " + SITE + "-app.container — 앱 (single 배포)", "ContainerName=" + SITE + "-app",
                "Environment=KASL_INSTANCEID=" + SITE + "-app",
                "Environment=KASL_IMAGING_SOURCEBASEURL=http://" + SITE + "-app:8081", "[Install]",
                "WantedBy=default.target");
        expectLines("single", quadlet.resolve(SITE + "-migrate.container"), "Conflicts=" + SITE + "-app.service");
        expectLines("single", quadlet.resolve(SITE + "-imaging.container"),
                "Environment=IMGPROXY_ALLOWED_SOURCES=http://" + SITE + "-app:8081/src/,http://" + SITE
                        + "-cmd-images:8081/src/");
        for (String config : List.of("Caddyfile", "Caddyfile.emergency")) {
            BoxPath caddyfile = work.resolve("out/caddy/" + config);
            expectLines("single", caddyfile, "\t\timport app_proxy " + SITE + "-app");
            if (c.grep(caddyfile, "slot_green|/srv/slot|X-Kasl-Slot|:8099")) {
                c.fail("single: " + config + "에 무중단 배포의 설정이 있습니다");
            }
        }
        for (String unit : List.of("caddy.container", "caddy-emergency.container")) {
            if (c.contains(quadlet.resolve(SITE + "-" + unit), "/srv/slot")) {
                c.fail("single: " + unit + "가 표시 파일의 폴더를 연결합니다");
            }
        }
        c.say("single: 앱 유닛 하나, 대상 하나, 표시 파일의 연결 없음");
    }

    /** site.conf만 변경하고 아직 배포하지 않았다: 운영 중인 앱의 유닛을 삭제하지 않는다. */
    private void beforeFirstDeploy() {
        ProcResult result = kaslRender("out-unknown");
        if (!result.ok() || !c.exists(work.resolve("out-unknown/quadlet/" + SITE + "-app.container"))
                || c.exists(work.resolve("out-unknown/quadlet/" + SITE + "-app-blue.container"))) {
            c.fail("blue-green으로 변경하고 첫 배포를 하기 전인데 운영 중인 앱 유닛을 그대로 만들지 않습니다: " + result.stderr());
        } else {
            c.say("첫 배포 전: 운영 중인 유닛(" + SITE + "-app)을 그대로 만듭니다");
        }
    }

    private void blueGreen() {
        c.delete(work.resolve(OUT));
        ProcResult result = kaslRender(OUT, "--emergency");
        if (!result.ok()) {
            c.fail("kasl-render (blue-green): " + result.stderr());
            return;
        }
        BoxPath quadlet = work.resolve(OUT + "/quadlet");
        expectFiles("blue-green", quadlet, List.of("app-blue.container", "app-green.container"),
                List.of("app.container"));
        expectFiles("blue-green", work.resolve(OUT + "/systemd-user"), List.of("app-active.service"), List.of());
        for (Map.Entry<String, String> color : Map.of("blue", IMAGE_BLUE, "green", IMAGE_GREEN)
                .entrySet()) {
            String name = SITE + "-app-" + color.getKey();
            BoxPath unit = quadlet.resolve(name + ".container");
            expectLines("blue-green", unit, "ContainerName=" + name, "Image=" + color.getValue(),
                    "Environment=KASL_INSTANCEID=" + name,
                    "Environment=KASL_IMAGING_SOURCEBASEURL=http://" + name + ":8081");
            if (c.hasLine(unit, "[Install]")) {
                c.fail("blue-green: 부팅할 때 " + name + "이 스스로 시작합니다(표시 파일의 색만 시작해야 합니다)");
            }
        }
        if (c.grep(quadlet.resolve(SITE + "-migrate.container"), "^Conflicts=")) {
            c.fail("blue-green: 스키마 변경 유닛이 운영 중인 앱을 중지합니다");
        }
        expectLines("blue-green", quadlet.resolve(SITE + "-imaging.container"),
                "Environment=IMGPROXY_ALLOWED_SOURCES=http://" + SITE + "-app-blue:8081/src/,http://" + SITE
                        + "-app-green:8081/src/,http://" + SITE + "-cmd-images:8081/src/");
        String mount = "^Volume=.*/state/slot:/srv/slot:ro$";
        for (String unit : List.of("caddy.container", "caddy-emergency.container")) {
            if (c.count(quadlet.resolve(SITE + "-" + unit), mount) != 1) {
                c.fail("blue-green: " + unit + "에 표시 파일의 폴더가 읽기 전용으로 연결되지 않았습니다");
            }
        }
        for (String config : List.of("Caddyfile", "Caddyfile.emergency")) {
            BoxPath caddyfile = work.resolve(OUT + "/caddy/" + config);
            // 방문자의 블록과 전환 확인 블록에 하나씩. 파일은 active-green 하나만 확인한다
            if (c.count(caddyfile, "^\\t\\timport app_proxy " + SITE + "-app-green$") != 2
                    || c.count(caddyfile, "^\\t\\timport app_proxy " + SITE + "-app-blue$") != 2
                    || c.count(caddyfile, "^\\t\\ttry_files /active-green$") != 2
                    || c.contains(caddyfile, "active-blue")) {
                c.fail("blue-green: " + config + "의 두 대상이나 표시 파일의 확인이 맞지 않습니다");
            }
            if (!c.hasLine(caddyfile, "\tbind 127.0.0.1")) {
                c.fail("blue-green: " + config + "의 전환 확인 포트를 컨테이너 밖에서도 듣습니다");
            }
        }
        c.say("blue-green: 색 유닛 둘(부팅 때 스스로 시작하지 않음), 두 색의 대상과 표시 파일, 이미지 처리의 허용 출처 두 색");
    }

    /** 호출자의 비밀 값은 색 유닛 둘에 모두 있어야 한다. 한쪽에 없으면 그 색으로 전환한 뒤 외부 서버의 요청을 거부한다. */
    private void callerSecrets() {
        String base = c.read(siteConf);
        for (String key : List.of(ApiCallerNames.KEY, InboundCallerNames.KEY)) {
            c.setConfValue(siteConf, key, "partner");
            c.setConfValue(siteConf, key + "_ROTATING", "partner");
        }
        String out = OUT + "-callers";
        ProcResult result = kaslRender(out);
        c.write(siteConf, base);
        if (!result.ok()) {
            c.fail("kasl-render (blue-green, 호출자의 비밀 값): " + result.stderr());
            return;
        }
        BoxPath quadlet = work.resolve(out + "/quadlet");
        String api = "kasl.security.rate-limit.callers.partner.";
        String inbound = "kasl.inbound.callers.partner.";
        boolean complete = true;
        for (String color : List.of("blue", "green")) {
            BoxPath unit = quadlet.resolve(SITE + "-app-" + color + ".container");
            for (String name : List.of(api + "secret", api + "previous-secret", inbound + "secret",
                    inbound + "previous-secret")) {
                complete &= c.countLine(unit, RenderChecks.secretLine(name)) == 1;
            }
        }
        if (complete && !RenderChecks.otherUnitsMention(c, quadlet, "(rate-limit|inbound)\\.callers\\.")) {
            c.say("blue-green: API_CALLERS·INBOUND_CALLERS의 비밀 값이 두 색의 앱 유닛에만 모두 있습니다");
        } else {
            c.fail("blue-green: API_CALLERS·INBOUND_CALLERS의 비밀 값이 두 색의 앱 유닛에만 하나씩 있지 않습니다");
        }
    }

    private void rejected() {
        String base = c.read(siteConf);
        c.setConfValue(siteConf, "DEPLOY_STRATEGY", "rolling");
        expectRejected("모르는 배포 방식", "single 또는 blue-green");
        c.write(siteConf, base);
        BoxPath serverConf = work.resolve("site/" + SITE + "/server.conf");
        String serverBase = c.read(serverConf);
        c.setConfValue(siteConf, "EDGE", "external");
        c.setConfValue(siteConf, "EDGE_CLIENT_IP_HEADER", "X-Real-IP");
        c.setConfValue(siteConf, "PROXY", "external");
        c.append(serverConf, "PROXY_LISTEN=192.0.2.5:8080\nPROXY_TRUSTED=192.0.2.10\n");
        expectRejected("PROXY=external에 blue-green", "PROXY=recommended일 때만");
        // 색 유닛이 운영 중인데 single과 PROXY=external을 함께 지정하면 게이트 컨테이너의 대상이 없다
        c.setConfValue(siteConf, "DEPLOY_STRATEGY", "single");
        expectRejected("무중단 배포의 앱이 운영 중인데 single + PROXY=external", "먼저 PROXY=recommended인 상태에서");
        c.write(serverConf, serverBase);
        c.write(siteConf, base);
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

    private void expectRejected(String what, String message) {
        ProcResult result = kaslRender("out-unknown");
        if (result.ok() || !result.stderr()
                .contains(message)) {
            c.fail(what + ": kasl-render가 이유와 함께 거부하지 않았습니다: " + result.stderr());
        } else {
            c.say(what + ": kasl-render가 거부함");
        }
    }

    private void expectFiles(String what, BoxPath dir, List<String> present, List<String> absent) {
        for (String name : present) {
            if (!c.exists(dir.resolve(SITE + "-" + name))) {
                c.fail(what + ": 있어야 할 유닛이 없습니다: " + SITE + "-" + name);
            }
        }
        for (String name : absent) {
            if (c.exists(dir.resolve(SITE + "-" + name))) {
                c.fail(what + ": 만들지 않아야 할 유닛이 있습니다: " + SITE + "-" + name);
            }
        }
    }

    private void expectLines(String what, BoxPath file, String... lines) {
        for (String line : lines) {
            if (c.countLine(file, line) != 1) {
                c.fail(what + ": " + file.name() + "에 줄이 한 번 있어야 합니다: " + line);
            }
        }
    }

    // --- ⑥-9 전환 실험 --------------------------------------------------------------

    /** ⑥-9. 컨테이너와 네트워크의 이름이 고정되어 있으므로 ⑥의 PC 전체 잠금 안에서 실행한다. */
    void lab(@Nullable String caddyImage, List<Cleanups.Registration> cleanups) {
        String check = "무중단 배포의 전환을 Caddy로 실행해 보기";
        BoxPath rendered = work.resolve(OUT + "/caddy");
        if (!c.exists(rendered.resolve("Caddyfile"))) {
            c.skip(check, "②-11의 Caddyfile이 없습니다");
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
                .register("전환 검사용 컨테이너와 네트워크 지우기", this::down));
        BoxPath lab = work.resolve("slot-lab");
        c.delete(lab);
        BoxPath slot = lab.resolve("conf/" + SITE + "/state/slot");
        c.mkdirs(slot, lab.resolve("maint"), lab.resolve("caddy"), lab.resolve("files"));
        for (String file : List.of("Caddyfile", "maintenance.html", "down.html")) {
            c.copy(rendered.resolve(file), lab.resolve("caddy/" + file));
        }
        c.linuxProc("truncate", "-s", String.valueOf(SLOW_BYTES), lab.resolve("files/slow")
                .toString())
                .run();
        for (String color : List.of("blue", "green")) {
            c.mkdirs(lab.resolve(color));
            c.write(lab.resolve(color + "/Caddyfile"), """
                    {
                    	admin off
                    	auto_https off
                    }
                    :8080 {
                    	handle /slow {
                    		root /files
                    		file_server
                    	}
                    	handle {
                    		respond "app %s" 200
                    	}
                    }
                    """.formatted(color));
        }
        Path errors = c.hostWork()
                .resolve("slot-lab-podman.err");
        Checker.delete(errors);
        down();
        boolean started = run(errors, "network", "create", "--internal", PREFIX);
        for (String color : List.of("blue", "green")) {
            started = started && run(errors, "run", "--detach", "--name", PREFIX + "-" + color, "--security-opt",
                    "label=disable", "--network", PREFIX + ":alias=" + SITE + "-app-" + color,
                    mount(lab.resolve(color), "/etc/caddy"), mount(lab.resolve("files"), "/files"), image, "caddy",
                    "run", "--config", "/etc/caddy/Caddyfile", "--adapter", "caddyfile");
        }
        started = started
                && run(errors, "run", "--detach", "--name", PREFIX + "-caddy", "--security-opt", "label=disable",
                        "--network", PREFIX, "--tmpfs", "/run/caddy:rw,mode=1777", "--tmpfs",
                        "/var/log/caddy:rw,mode=1777", mount(lab.resolve("caddy"), "/etc/caddy"),
                        mount(lab.resolve("maint"), "/srv/maint"), mount(slot, "/srv/slot"), image, "caddy", "run",
                        "--config", "/etc/caddy/Caddyfile", "--adapter", "caddyfile")
                && run(errors, "run", "--detach", "--name", PREFIX + "-client", "--security-opt", "label=disable",
                        "--network", PREFIX, image, "sleep", "300");
        if (started) {
            labChecks(lab, domain());
        } else {
            c.catLocal(errors);
            c.skip(check, "검사용 네트워크나 컨테이너를 만들지 못했습니다");
        }
        down();
    }

    private void labChecks(BoxPath lab, String domain) {
        String target = "http://" + PREFIX + "-caddy:8080";
        String first = "";
        for (int tries = 0; tries < 20; tries++) {
            first = client("curl --silent --include --max-time 3 --header 'Host: " + domain + "' " + target + "/");
            if (first.contains("app blue")) {
                break;
            }
            sleep(Duration.ofMillis(500));
        }
        if (!first.contains("app blue")) {
            c.fail("표시 파일이 없을 때 blue가 응답하지 않습니다: " + first);
            return;
        }
        if (first.toLowerCase(Locale.ROOT)
                .contains("x-kasl-slot")) {
            c.fail("방문자의 응답에 색(X-Kasl-Slot)이 노출됩니다: " + first);
        }
        if (!client("curl --silent --max-time 3 http://" + PREFIX + "-caddy:8099/").isEmpty()) {
            c.fail("전환 확인 포트(8099)에 다른 컨테이너가 연결할 수 있습니다");
        }
        load(lab, domain, target);
        inProgress(lab, domain, target);
    }

    /** 연결을 유지한 GET·POST를 계속 보내는 동안 전환한다. curl은 끊긴 연결을 다시 맺어 보내므로 연결한 횟수도 센다. */
    private void load(BoxPath lab, String domain, String target) {
        for (int worker = 0; worker < 4; worker++) {
            String body = worker % 2 == 0 ? "" : "--data x=1 ";
            c.podman("exec", "--detach", PREFIX + "-client", "sh", "-c",
                    "while [ ! -e /tmp/stop ]; do echo run; curl --silent --output /dev/null --max-time 60 "
                            + "--write-out '%{http_code} %{num_connects}\\n' " + body + "--header 'Host: " + domain
                            + "' '" + target + "/[1-500]'; done >/tmp/load-" + worker + "; echo end >>/tmp/load-"
                            + worker)
                    .quiet()
                    .run();
        }
        String wrong = "";
        for (int i = 0; i < SWITCHES; i++) {
            String color = i % 2 == 0 ? "green" : "blue";
            wrong += switchTo(lab, color);
            ProcResult probe = c.podman("exec", PREFIX + "-caddy", "wget", "-S", "-q", "-O", "/dev/null", "--header",
                    "Host: " + domain, "http://127.0.0.1:8099/health")
                    .capture()
                    .mergeStderr()
                    .run();
            if (!probe.stdout()
                    .contains("X-Kasl-Slot: " + color)) {
                wrong += " " + color + "로 전환한 뒤 확인 포트의 응답: " + probe.stdout()
                        .strip();
            }
        }
        client("touch /tmp/stop; for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20; do"
                + " [ $(cat /tmp/load-* | grep -c end) = 4 ] && break; sleep 0.5; done");
        long runs = count("run");
        long ok = count("200 [01]");
        long bad = count("[0-9]* [0-9]*") - ok;
        long connects = count("200 1");
        if (!wrong.isEmpty() || bad != 0 || ok < 1000 || connects != runs || count("end") != 4) {
            c.fail("전환 " + SWITCHES + "회 동안 실패하거나 끊긴 요청이 있습니다: 성공 " + ok + ", 실패 " + bad + ", 연결 " + connects
                    + "회(예상 " + runs + "회)" + wrong);
        } else {
            c.say("표시 파일로 전환 " + SWITCHES + "회: GET·POST " + ok + "건 모두 성공, 연결이 끊긴 적 없음, 확인 포트가 새 색을 알림");
        }
    }

    /**
     * 이전 앱이 보내던 응답은 전환한 뒤에도 끝까지 받고, 새 요청은 새 앱이 받는다. 이전 앱은 응답이 끝난 뒤에 중지한다. 앱이 응답을 모두 기록하고 종료해도 방문자가 느리면 커널의 송신 버퍼에 남은
     * 내용이 컨테이너의 네트워크와 함께 사라지므로, 전환 직후에 중지하면 응답이 멈출 수 있다. 배포가 전환한 뒤 기다렸다가 중지하는 이유다.
     */
    private void inProgress(BoxPath lab, String domain, String target) {
        switchTo(lab, "blue");
        c.podman("exec", "--detach", PREFIX + "-client", "sh", "-c",
                "curl --silent --output /tmp/slow-body --limit-rate 8M --max-time 60"
                        + " --write-out '%{http_code} %{size_download} end' --header 'Host: " + domain + "' " + target
                        + "/slow >/tmp/slow")
                .quiet()
                .run();
        String receiving = client(
                "for i in $(seq 1 50); do [ -s /tmp/slow-body ] && echo yes && break; sleep 0.2; done");
        String wrong = switchTo(lab, "green");
        String next = client("curl --silent --max-time 3 --header 'Host: " + domain + "' " + target + "/");
        String before = client("cat /tmp/slow");
        String slow = client(
                "for i in $(seq 1 130); do grep -q end /tmp/slow && break; sleep 0.5; done; cat /tmp/slow");
        c.podman("stop", "--time", "30", PREFIX + "-blue")
                .quiet()
                .run();
        String after = client("curl --silent --max-time 3 --header 'Host: " + domain + "' " + target + "/");
        if (!receiving.equals("yes") || !before.isEmpty()) {
            c.fail("응답을 받는 동안 전환하지 못해 확인하지 못했습니다: 받기 시작 '" + receiving + "', 전환 전에 끝난 응답 '" + before + "'");
        } else if (!wrong.isEmpty() || !next.contains("app green") || !after.contains("app green")) {
            c.fail("전환한 뒤 새 요청이 새 앱에 닿지 않습니다: " + next + " / 이전 앱을 중지한 뒤: " + after + wrong);
        } else if (!slow.equals("200 " + SLOW_BYTES + " end")) {
            c.fail("전환한 뒤 이전 앱의 응답이 끊겼습니다: " + slow);
        } else {
            c.say("진행 중인 응답: 전환해도 이전 앱의 응답을 끝까지 받고, 새 요청은 이전 앱을 중지한 뒤에도 새 앱이 받습니다");
        }
    }

    /** 서버 도구가 사용하는 함수로 전환한다. 실패하면 설명을 돌려준다. */
    private String switchTo(BoxPath lab, String color) {
        ProcResult result = c.proc("bash", "-c",
                "source \"$1\"; export KASL_CONF_ROOT=\"$2\"; kasl_slot_switch \"$3\" \"$4\" && kasl_slot_active \"$3\"",
                "slot", c.src("infra/server/lib/common.sh")
                        .toString(),
                lab.resolve("conf")
                        .toString(),
                SITE, color)
                .capture()
                .run();
        return result.ok() && result.out()
                .strip()
                .equals(color) ? "" : " " + color + "로 전환하지 못함: " + result.out() + result.stderr();
    }

    private long count(String pattern) {
        String found = client("cat /tmp/load-* | grep -c '^" + pattern + "$'");
        return found.matches("[0-9]+") ? Long.parseLong(found) : -1;
    }

    private String domain() {
        for (String line : c.lines(siteConf)) {
            if (line.startsWith("SITE_DOMAIN=")) {
                return line.substring("SITE_DOMAIN=".length());
            }
        }
        return "";
    }

    /** 방문자를 대신하는 컨테이너에서 명령을 실행해 출력을 받는다. */
    private String client(String script) {
        return c.podman("exec", PREFIX + "-client", "sh", "-c", script)
                .capture()
                .run()
                .stdout()
                .strip();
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
        c.podman("rm", "--force", "--ignore", "--time", "0", PREFIX + "-client", PREFIX + "-caddy", PREFIX + "-blue",
                PREFIX + "-green")
                .quiet()
                .run();
        c.podman("network", "rm", "--force", PREFIX)
                .quiet()
                .run();
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
        }
    }
}
