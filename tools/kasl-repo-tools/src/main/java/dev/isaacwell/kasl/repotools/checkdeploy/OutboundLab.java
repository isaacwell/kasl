package dev.isaacwell.kasl.repotools.checkdeploy;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.repotools.linuxcheck.BoxPath;
import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Sink;

/**
 * ⑥-8 아웃바운드 프록시. kasl-render가 채운 설정({@code out-outbound/outbound/haproxy.cfg}, ②-7이 만든다)으로 HAProxy를 운영과 같은 격리(읽기 전용,
 * capability 없음, 사용자 99, 낮은 포트는 sysctl로)로 띄우고, 인터넷 없이 가짜 목적지(Caddy의 내부 CA로 TLS)를 두어 본다:
 * <ul>
 * <li>허용한 이름(SNI) → 목적지에 닿고 클라이언트가 원래 이름으로 인증서를 확인한다
 * <li>목록 밖 이름, SNI 없는 TLS, 평문 → 끊긴다
 * <li>고정 포트 → 목적지 하나로 이어지고, {@code curl --connect-to}로 연결할 곳만 아웃바운드 프록시로 바꿔도 TLS 확인은 원래 이름으로 한다(다른 이름이면 실패)
 * <li>인터넷 없는 outbound 네트워크의 컨테이너는 바깥 이름(목적지의 이름 포함)을 풀지 못하고, AddHost로 준 이름만 안다
 * </ul>
 * 네트워크는 고정 서브넷(10.91.15.0/24, 10.91.16.0/24)이라 ⑥의 PC 전체 잠금 안에서 돈다.
 */
final class OutboundLab {

    private static final String PREFIX = CaddyChecks.LAB_PREFIX + "-ob";
    private static final String GATE_IP = "10.91.16.10";
    private static final Pattern OUTBOUND_IMAGE = Pattern
            .compile("^IMAGE_OUTBOUND=([^:@]*)(?::[^@]*)?@(sha256:[0-9a-f]+)$");
    /** 가짜 목적지(Caddy, 내부 CA): 허용할 이름, 목록 밖 이름, 고정 포트(6465). */
    private static final String DEST_CADDYFILE = """
            {
            	admin off
            	skip_install_trust
            	local_certs
            }
            https://api.kasl-check.test:443 {
            	tls internal
            	respond "dest api"
            }
            https://evil.kasl-check.test:443 {
            	tls internal
            	respond "dest evil"
            }
            https://smtp.kasl-check.test:6465 {
            	tls internal
            	respond "dest smtp"
            }
            """;
    private static final String ROOT_CA = "/pki/caddy/pki/authorities/local/root.crt";

    private final Checker c;
    private final Path root;
    private final BoxPath work;
    private final @Nullable String caddyImage;
    private final List<Cleanups.Registration> cleanups;

    OutboundLab(Checker checker, @Nullable String caddyImage, List<Cleanups.Registration> cleanups) {
        this.c = checker;
        this.root = checker.root();
        this.work = checker.work();
        this.caddyImage = caddyImage;
        this.cleanups = cleanups;
    }

    /** images.env의 아웃바운드 프록시 이미지(다이제스트로). 없으면 null. */
    static @Nullable String gateImage(Path imagesEnv) {
        for (String line : Checker.lines(imagesEnv)) {
            Matcher matcher = OUTBOUND_IMAGE.matcher(line);
            if (matcher.matches()) {
                return matcher.group(1) + "@" + matcher.group(2);
            }
        }
        return null;
    }

    void run() {
        String check = "아웃바운드 프록시를 HAProxy로 실행해 보기";
        String gateImage = gateImage(root.resolve("infra/server/deploy/images.env"));
        if (gateImage == null) {
            c.fail("images.env에 IMAGE_OUTBOUND(다이제스트로 고정한 HAProxy)가 없습니다");
            return;
        }
        BoxPath config = work.resolve(RenderChecks.OUTBOUND_OUT + "/outbound/haproxy.cfg");
        if (!c.exists(config)) {
            c.skip(check, "②-7의 아웃바운드 프록시 설정이 없습니다");
            return;
        }
        // 운영과 같은 이미지(images.env)를 쓰고, 없으면 받는다
        String missing = caddyImage == null ? "images.env에 IMAGE_CADDY가 없습니다" : c.pullImage(caddyImage);
        if (missing == null) {
            missing = c.pullImage(gateImage);
        }
        if (missing != null) {
            c.skip(check, missing);
            return;
        }
        cleanups.add(c.context()
                .cleanups()
                .register("바깥 연결 검사용 컨테이너와 네트워크 지우기", this::down));
        BoxPath lab = work.resolve("outbound-lab");
        c.delete(lab);
        c.mkdirs(lab.resolve("dest"), lab.resolve("pki"), lab.resolve("gate"));
        c.write(lab.resolve("dest/Caddyfile"), DEST_CADDYFILE);
        c.copy(config, lab.resolve("gate/haproxy.cfg"));
        c.chmod(lab.resolve("gate/haproxy.cfg"), "644");
        c.chmod(lab.resolve("gate"), "755");
        Path err = c.hostWork()
                .resolve("outbound-lab-podman.err");
        Checker.delete(err);
        down();
        String image = String.valueOf(caddyImage);
        boolean started = run(err, "network", "create", "--internal", "--subnet", "10.91.16.0/24", PREFIX + "-outbound")
                && run(err, "network", "create", "--subnet", "10.91.15.0/24", PREFIX + "-egress")
                && run(err, "run", "--detach", "--name", PREFIX + "-dest", "--security-opt", "label=disable",
                        "--network",
                        PREFIX + "-egress:alias=api.kasl-check.test,alias=evil.kasl-check.test,alias=smtp.kasl-check.test",
                        mount(lab.resolve("dest"), "/etc/caddy", true), mount(lab.resolve("pki"), "/data", false),
                        image, "caddy", "run", "--config", "/etc/caddy/Caddyfile", "--adapter", "caddyfile")
                // 운영 유닛(outbound.container.in)과 같은 격리
                && run(err, "run", "--detach", "--name", PREFIX + "-gate", "--security-opt", "label=disable",
                        "--network", PREFIX + "-outbound:ip=" + GATE_IP, "--network", PREFIX + "-egress", "--user",
                        "99:99", "--read-only", "--cap-drop", "all", "--security-opt", "no-new-privileges", "--sysctl",
                        "net.ipv4.ip_unprivileged_port_start=0", mount(lab.resolve("gate"), "/usr/local/etc/haproxy",
                                true),
                        gateImage, "haproxy", "-f",
                        "/usr/local/etc/haproxy/haproxy.cfg")
                // 앱을 대신하는 컨테이너: 인터넷 없는 outbound에만 붙고, 허용한 이름만 AddHost로 안다. 목록 밖 이름도 아웃바운드 프록시로 가게 해 끊는지 본다
                && run(err, "run", "--detach", "--name", PREFIX + "-app", "--security-opt", "label=disable",
                        "--network", PREFIX + "-outbound", "--add-host", "api.kasl-check.test:" + GATE_IP,
                        "--add-host", "evil.kasl-check.test:" + GATE_IP, mount(lab.resolve("pki"), "/pki", true), image,
                        "sleep", "300");
        if (started) {
            checks();
        } else {
            c.catLocal(err);
            c.skip(check, "검사용 네트워크나 컨테이너를 만들지 못했습니다");
        }
        down();
    }

    private void checks() {
        String allowed = "";
        for (int tries = 0; tries < 20; tries++) {
            allowed = app("curl", "--silent", "--show-error", "--max-time", "5", "--cacert", ROOT_CA,
                    "https://api.kasl-check.test/");
            if (allowed.contains("dest api")) {
                break;
            }
            sleep(Duration.ofMillis(500));
        }
        if (allowed.contains("dest api")) {
            c.say("허용한 이름(SNI): 아웃바운드 프록시를 지나 목적지에 닿고 원래 이름으로 인증서를 확인합니다");
        } else {
            c.catLocal(c.hostWork()
                    .resolve("outbound-lab-podman.err"));
            c.podman("logs", PREFIX + "-gate")
                    .run();
            c.fail("허용한 이름이 아웃바운드 프록시를 지나지 못합니다: " + allowed);
            return;
        }
        String evil = app("curl", "--silent", "--show-error", "--max-time", "5", "--cacert", ROOT_CA,
                "https://evil.kasl-check.test/");
        String noSni = app("curl", "--silent", "--show-error", "--max-time", "5", "--insecure", "https://" + GATE_IP
                + "/");
        String plain = app("curl", "--silent", "--show-error", "--max-time", "8", "http://" + GATE_IP + ":443/");
        if (evil.contains("dest evil") || noSni.contains("dest") || plain.contains("dest")) {
            c.fail("아웃바운드 프록시가 목록 밖 이름·SNI 없는 TLS·평문을 잇습니다: " + evil + " / " + noSni + " / " + plain);
        } else {
            c.say("목록 밖 이름, SNI 없는 TLS, 443의 평문: 아웃바운드 프록시가 끊습니다");
        }
        String fixed = app("curl", "--silent", "--show-error", "--max-time", "5", "--cacert", ROOT_CA, "--connect-to",
                "smtp.kasl-check.test:6465:" + GATE_IP + ":6465", "https://smtp.kasl-check.test:6465/");
        String wrongName = app("curl", "--silent", "--show-error", "--max-time", "5", "--cacert", ROOT_CA,
                "--connect-to", "other.kasl-check.test:6465:" + GATE_IP + ":6465",
                "https://other.kasl-check.test:6465/");
        if (fixed.contains("dest smtp") && !wrongName.contains("dest smtp")) {
            c.say("고정 포트(6465): 목적지 하나로 잇고, curl --connect-to로 주소만 바꿔도 TLS 확인은 원래 이름으로 합니다(다른 이름이면 실패)");
        } else {
            c.fail("고정 포트의 중계나 원래 이름의 확인이 틀렸습니다: " + fixed + " / " + wrongName);
        }
        String unknown = app("getent", "hosts", "smtp.kasl-check.test");
        String internet = app("getent", "hosts", "example.com");
        if (unknown.isBlank() && internet.isBlank()) {
            c.say("outbound 네트워크의 앱 자리: 바깥 이름을 풀지 못합니다(AddHost로 준 이름만 압니다)");
        } else {
            c.fail("인터넷 없는 outbound 네트워크에서 바깥 이름이 풀립니다: " + unknown + " / " + internet);
        }
        ProcResult logs = c.podman("logs", PREFIX + "-gate")
                .capture()
                .mergeStderr()
                .run();
        // 연결 기록 줄(dest=)만 본다. 아웃바운드 프록시가 이름을 푼 기록에는 DNS 서버 주소가 남는다
        List<String> connections = logs.stdout()
                .lines()
                .filter(line -> line.contains(" dest="))
                .toList();
        if (connections.stream()
                .anyMatch(line -> line.contains("dest=api.kasl-check.test sni=api.kasl-check.test"))
                && connections.stream()
                        .noneMatch(line -> line.matches(".*\\b10\\.91\\.16\\.\\d+.*"))) {
            c.say("아웃바운드 프록시 로그: 목적지 이름·SNI·바이트만 남고 출발지 주소는 없습니다");
        } else {
            c.fail("아웃바운드 프록시 로그의 모양이 다릅니다(목적지 이름이 없거나 출발지 주소가 남습니다): " + logs.stdout());
        }
    }

    /** 앱을 대신하는 컨테이너에서 명령 하나를 돌려 출력(표준 오류 포함)을 한 줄로 받는다. */
    private String app(String... command) {
        List<String> all = new ArrayList<>(List.of("exec", PREFIX + "-app"));
        all.addAll(List.of(command));
        return c.podman(all)
                .capture()
                .mergeStderr()
                .run()
                .stdout()
                .replace("\r", "")
                .replace('\n', ' ')
                .strip();
    }

    /** 작업 폴더 안의 폴더를 마운트하는 {@code --mount} 값(볼륨의 하위 폴더). */
    private String mount(BoxPath folder, String target, boolean readOnly) {
        return "--mount=" + c.mountArgs(folder, target, readOnly)
                .getLast();
    }

    private boolean run(Path err, String... args) {
        return c.podman(args)
                .stdout(Sink.discard())
                .stderr(Sink.append(err))
                .run()
                .ok();
    }

    private void down() {
        c.podman("rm", "--force", "--ignore", "--time", "0", PREFIX + "-app", PREFIX + "-gate", PREFIX + "-dest")
                .quiet()
                .run();
        c.podman("network", "rm", "--force", PREFIX + "-outbound", PREFIX + "-egress")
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
