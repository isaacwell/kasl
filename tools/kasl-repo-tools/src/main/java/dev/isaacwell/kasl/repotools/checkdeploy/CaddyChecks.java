package dev.isaacwell.kasl.repotools.checkdeploy;

import static dev.isaacwell.kasl.repotools.checkdeploy.Checker.SITE;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.repotools.linuxcheck.BoxIo;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxPath;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.HostLocks;
import dev.isaacwell.kasl.devtools.core.RunId;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Sink;

/**
 * ⑥ Caddy 설정과 호스트 방화벽, 아웃바운드 프록시의 검사.
 *
 * <ul>
 * <li>⑥ Caddy 설정: validate, 업로드 경로와 한도
 * <li>⑥-2 점검 모드와 확인 링크, 앱에 닿는 출발지, 정적 파일의 압축: Caddy를 두 네트워크에 실제로 띄워 본다
 * <li>⑥-3 호스트 방화벽(nftables)의 문법
 * <li>⑥-4 자체 장비의 출발지: EDGE=external의 Caddyfile을 띄워 믿는 출발지와 그 밖의 출발지로 요청해 본다
 * <li>⑥-5 앞단 장비 없이: EDGE=direct의 Caddyfile을 소켓 둘로 띄워 80번의 넘기기, 방문자 IP 덮어쓰기, 점검 모드, 본문 한도를 본다
 * <li>⑥-6 자체 프록시의 출발지: PROXY=external의 게이트 컨테이너를 띄워 믿는 출발지와 그 밖의 출발지로 요청해 본다
 * <li>⑥-7 비상 설정: 소켓 둘로 띄워 80번의 넘기기와 방문자 IP가 TCP 연결의 주소인지 본다
 * <li>⑥-8 아웃바운드 프록시({@link OutboundLab})
 * </ul>
 *
 * <p>
 * ⑥-4~⑥-7의 소켓 활성화와 요청은 이 PC의 OS와 무관하게 리눅스 검사 이미지의 컨테이너 안에서 한다({@link #startSocketCaddy}). Caddy 이미지를 받지 못하면 띄워 보는 검사는
 * 건너뛴 검사로 적는다.
 */
final class CaddyChecks {

    static final String LAB_PREFIX = "kasl-dev-chk";
    /** ⑥을 한 번에 하나만 돌리는 PC 전체 잠금의 이름({@code HostLocks}). */
    static final String LAB_LOCK = "check-deploy-caddy-lab";

    private final List<Cleanups.Registration> labCleanups = new ArrayList<>();
    private static final List<String> CONFIGS = List.of("Caddyfile", "Caddyfile.emergency");
    private static final String UPLOAD_PATHS = "/api/admin/files/* /api/member/uploads/* "
            + "/api/admin/legal-requests/with-files /api/admin/legal-requests/*/files";

    /**
     * 파일을 올리는 API가 모두 큰 본문 허용 경로에 들어 있는지 ({@code docs/environment/roles/proxy.md}의 "본문 크기"). 빠지면 그 API의 요청이 2MB에서 잘린다.
     * 올리기 컨트롤러를 더하면 이 목록과 {@link #UPLOAD_PATHS}, Caddy 템플릿, 문서의 표를 함께 고친다.
     */
    static final List<String> UPLOAD_CONTROLLERS = List.of(
            "backend/kasl-core/src/main/java/dev/isaacwell/kasl/files/internal/AdminFileController.java",
            "backend/kasl-core/src/main/java/dev/isaacwell/kasl/files/internal/AdminImageController.java",
            "backend/kasl-member/src/main/java/dev/isaacwell/kasl/member/internal/MemberUploadController.java",
            "backend/kasl-moderation/src/main/java/dev/isaacwell/kasl/moderation/internal/LegalRequestController.java");

    /** ⑥-4에서 앱을 대신하는 Caddy: 받은 방문자 IP 헤더를 그대로 돌려준다(앞단 Caddy가 넘겼는지 본다). */
    private static final String EDGE_APP_CADDYFILE = """
            {
            	auto_https off
            	admin off
            }
            :8080 {
            	respond "app ok ip={header.X-Real-IP}" 200
            }
            """;
    private static final String EDGE_LAB = LAB_PREFIX + "-edgesrc";

    /** ⑥-5에서 앱을 대신하는 Caddy: 받은 방문자 IP 헤더들을 그대로 돌려준다(앞단 Caddy가 지우고 덮어썼는지 본다). */
    private static final String DIRECT_APP_CADDYFILE = """
            {
            	auto_https off
            	admin off
            }
            :8080 {
            	respond "app ok kasl=[{header.%s}] cf=[{header.CF-Connecting-IP}] real=[{header.X-Real-IP}] xff=[{header.X-Forwarded-For}] fwd=[{header.Forwarded}]" 200
            }
            """
            .formatted(RoleChecks.DIRECT_CLIENT_IP_HEADER);
    private static final String DIRECT_LAB = LAB_PREFIX + "-direct";
    private static final String EMERGENCY_LAB = LAB_PREFIX + "-emerg";

    /** 검사용 Caddy 컨테이너 안에서 80·443을 대신하는 소켓({@link #startSocketCaddy}). 컨테이너마다 네트워크 이름공간이 따로라 고정 번호다. */
    private static final int LAB_HTTP = 10080;
    private static final int LAB_HTTPS = 10443;
    /** 검사용 Caddy 컨테이너에 Caddy 이미지를 마운트하는 경로. */
    private static final String LAB_CADDY_ROOT = "/opt/caddy";
    /** 검사용 Caddy 컨테이너 안의 3MB 요청 본문 파일. */
    private static final String LAB_BIG = "/lab/big";

    /** 검사용 점검 안내 파일(maint가 쓰는 /srv/maint/notice.html)의 내용. 응답 본문이 이 파일인지 본다. */
    private static final String NOTICE_MARK = "lab maintenance notice";

    /** 장애 안내(down.html)의 제목. 점검 안내와 다른 문구인지 본다. */
    private static final String DOWN_HEADING = "<h1>지금은 사이트를 이용할 수 없습니다</h1>";

    /** maint의 끝 예정 시각 넘김 스크립트 줄. Caddy 템플릿의 CSP 해시와 비교한다. */
    private static final Pattern OVERRUN_SCRIPT = Pattern.compile("^overrun_script=\"(.*)\"$");

    /** {@code server-setup --edge-direct}가 넣는 규칙(그 스크립트와 같은 글자인지 ⑥-3이 본다). */
    static final String DIRECT_EDGE_RULE = "tcp dport { 80, 443 } accept";

    private static final Pattern CADDY_DIGEST = Pattern.compile("^IMAGE_CADDY=.*@(sha256:[0-9a-f]*)$");
    private static final Pattern MULTIPART = Pattern.compile("MULTIPART_FORM_DATA_VALUE|multipart/form-data");

    /** 압축되는 정적 파일의 견본: 경로와 응답의 종류. 앱을 대신하는 Caddy가 이 종류로 답한다. */
    private static final Map<String, String> COMPRESSED = Map.of("/assets/lab.js", "text/javascript;charset=UTF-8",
            "/assets/lab.css", "text/css;charset=UTF-8", "/lab.svg", "image/svg+xml", "/assets/lab.txt",
            "text/plain;charset=UTF-8");
    /**
     * 압축하면 안 되는 응답의 견본: 화면(HTML), API의 응답(정적 파일처럼 보이는 주소 포함), 정적 파일의 주소로 나가는 HTML과 JSON, 이미 압축된 글꼴. 로그인한 사람의 응답을 압축하면
     * 응답의 크기로 비밀 값을 알아낼 수 있다(BREACH).
     */
    private static final Map<String, String> NOT_COMPRESSED = Map.of("/lab-page", "text/html;charset=UTF-8",
            "/lab-page.js", "text/html;charset=UTF-8", "/lab-data.js", "application/json", "/api/member/me",
            "application/json", "/api/member/lab.txt", "text/plain;charset=UTF-8", "/assets/lab.woff2", "font/woff2");

    /** 앱을 대신하는 Caddy의 설정. 신뢰 프록시(검사용 대역의 Caddy 주소)가 아닌 출발지는 403이고, /app-rejects는 앱이 확인 쿠키를 거절한 응답이다. */
    private static final String LAB_APP_CADDYFILE = """
            {
            	admin off
            	auto_https off
            }
            :8080 {
            	@untrusted not remote_ip 10.91.3.10
            	handle @untrusted {
            		respond "app forbidden from={remote_host}" 403
            	}
            	handle /app-rejects {
            		header X-Kasl-State maintenance
            		respond "app maintenance" 503
            	}
            %s
            	respond "app ok from={remote_host}" 200
            }
            """
            .formatted(sampleResponses());

    /** 전역 로그의 검사({@link #globalLogChecks})에서 주소의 쿼리와 방문자 IP로 보내는 값. 로그에 남으면 안 된다. */
    private static final String LOG_QUERY = "lab-visitor-query";
    private static final String LOG_VISITOR_IP = "203.0.113.9";
    /** Caddy가 응답을 넘기는 도중 앱과의 연결이 끊겼을 때 남기는 경고. */
    private static final String INCOMPLETE = "aborting with incomplete response";
    /** 응답하는 도중 연결을 끊는 앱: 본문 길이를 크게 알리고 일부만 보낸 뒤 닫는다. 요청을 다 읽고 닫아야 Caddy가 응답의 앞부분을 확실히 받는다. */
    private static final String BREAKING_APP = """
            if [ "$1" = answer ]; then
            	while IFS= read -r line && [ "${#line}" -gt 1 ]; do :; done
            	printf 'HTTP/1.1 200 OK\\r\\nContent-Type: text/plain\\r\\nContent-Length: 100000\\r\\n\\r\\npartial'
            else
            	exec nc -lk -p 8080 -e sh "$0" answer
            fi
            """;

    private final Checker c;
    private final Path root;
    private final BoxPath work;
    private final BoxPath caddyDir;
    private @Nullable String caddyImage;

    /** 압축을 보는 견본 응답들. 본문은 Caddy가 압축하는 최소 크기(512바이트)보다 크게 둔다. */
    private static String sampleResponses() {
        StringBuilder text = new StringBuilder();
        Stream.of(COMPRESSED, NOT_COMPRESSED)
                .flatMap(samples -> samples.entrySet()
                        .stream())
                .sorted(Map.Entry.comparingByKey())
                .forEach(sample -> text.append("""
                        	handle %s {
                        		header Content-Type "%s"
                        		respond "%s" 200
                        	}
                        """.formatted(sample.getKey(), sample.getValue(), "app sample ".repeat(200))));
        return text.toString()
                .stripTrailing();
    }

    CaddyChecks(Checker checker) {
        this.c = checker;
        this.root = checker.root();
        this.work = checker.work();
        this.caddyDir = work.resolve("out/caddy");
    }

    /**
     * ⑥ 전체를 PC 전체 잠금({@value #LAB_LOCK}) 안에서 돈다. 실험의 네트워크는 고정 서브넷(10.91.x.0/24, 컨테이너 주소와 믿는 출발지가 그 안에 있다)과 고정
     * 이름({@value #LAB_PREFIX}-…)을 쓴다. 다른 작업 트리의 {@code check deploy}와 동시에 띄우면 네트워크 만들기가 실패하거나 남의 실험을 지운다. 잠금은 프로세스가 죽으면
     * 풀린다.
     */
    void run() {
        HostLocks.run(LAB_LOCK, () -> {
            try {
                runLocked();
            } finally {
                // 실험마다 끝에서 스스로 내린다. 종료 때의 정리(중단 신호용)는 잠금을 놓기 전에 지운다: 남겨 두면 이 프로세스가 끝날 때 잠금 밖에서 돌아
                // 그때 잠금을 쥔 다른 check deploy의 같은 이름 실험을 지운다
                labCleanups.forEach(Cleanups.Registration::close);
                labCleanups.clear();
            }
        });
    }

    private void runLocked() {
        c.step("⑥ Caddy 설정");
        caddyImage = caddyImage(root.resolve("infra/server/deploy/images.env"));
        if (c.linux()) {
            validate();
            uploadMatchers();
            compressRules();
        }
        uploadControllers();
        if (c.linux()) {
            uploadLimits();
        }
        c.step("⑥-2 점검 모드와 확인 링크, 앱에 닿는 출발지, 정적 파일의 압축");
        if (c.linux()) {
            maintenanceStatic();
        }
        if (Checker.contains(root.resolve("infra/server/host/etc/nftables.conf.in"), "OPERATOR_PORT")) {
            c.fail("nftables.conf.in에 운영자 포트가 남아 있습니다");
        }
        if (c.linux()) {
            maintenanceLab();
        }
        nftables();
        c.step("⑥-4 자체 장비의 출발지 (EDGE=external): 믿는 출발지만 앱에 닿습니다");
        if (c.linux()) {
            sourceLab("자체 장비의 출발지 검사를 Caddy로 실행해 보기", "Caddyfile", "EDGE_TRUSTED", RoleChecks.EDGE_LOOPBACK_OUT,
                    String.valueOf(RoleChecks.SINGLE_OUTS.get("EDGE")));
        } else {
            c.skipLinuxOnly("자체 장비의 출발지 검사를 Caddy로 실행해 보기");
        }
        c.step("⑥-5 앞단 장비 없이 (EDGE=direct): 80번은 넘기기만, 방문자 IP는 TCP 연결의 주소, 그 밖은 기본 구성과 같게");
        if (c.linux()) {
            directLab();
        } else {
            c.skipLinuxOnly("앞단 장비 없는 구성을 Caddy로 실행해 보기");
        }
        c.step("⑥-6 자체 프록시의 출발지 (PROXY=external): 게이트 컨테이너가 믿는 출발지만 앱에 넘깁니다");
        if (c.linux()) {
            sourceLab("자체 프록시의 출발지 검사를 게이트 컨테이너로 실행해 보기", "Caddyfile.gate", "PROXY_TRUSTED",
                    RoleChecks.PROXY_LOOPBACK_OUT, String.valueOf(RoleChecks.SINGLE_OUTS.get("PROXY")));
        } else {
            c.skipLinuxOnly("자체 프록시의 출발지 검사를 게이트 컨테이너로 실행해 보기");
        }
        c.step("⑥-7 비상 설정: 80·443을 소켓으로 넘겨받고 방문자 IP는 TCP 연결의 주소");
        if (c.linux()) {
            emergencyLab();
        } else {
            c.skipLinuxOnly("비상 설정을 Caddy로 실행해 보기");
        }
        c.step("⑥-8 아웃바운드 프록시: 허용한 이름·고정 포트만 잇고, 확인은 원래 이름으로");
        if (c.linux()) {
            new OutboundLab(c, caddyImage, labCleanups).run();
        } else {
            c.skipLinuxOnly("아웃바운드 프록시를 HAProxy로 실행해 보기");
        }
        c.step("⑥-9 무중단 배포의 전환: 표시 파일의 이름을 변경하는 동안 실패하는 요청이 없는지");
        if (c.linux()) {
            new BlueGreenChecks(c).lab(caddyImage, labCleanups);
            new SiteExtensionChecks(c).lab(caddyImage, labCleanups);
        } else {
            c.skipLinuxOnly("무중단 배포의 전환을 Caddy로 실행해 보기");
        }
    }

    private void socketPairLabDown(String name) {
        c.podman("rm", "--force", "--ignore", "--time", "0", name + "-caddy", name + "-app")
                .quiet()
                .run();
        c.podman("network", "rm", "--force", name + "-proxy")
                .quiet()
                .run();
    }

    /**
     * 인증서를 직접 받는 Caddyfile(EDGE=direct, 비상 설정)을 운영과 같은 방식으로 띄운다. systemd가 80·443을 대신하는 소켓 둘을 열어 Caddy에 fd 3·4로
     * 넘긴다({@link #startSocketCaddy}).
     *
     * <p>
     * 채운 파일에서 바꾸는 것은 한 줄뿐이다: 인증서를 공개 인증 기관이 아니라 Caddy의 내부 인증 기관에서 받게 한다({@code local_certs}). 이 검사는 밖으로 요청을 보내지 않는다. 실제
     * 인증서 발급(ACME)은 검증용 서버에서 확인한다.
     *
     * @return 띄우지 못했으면 건너뛴 검사나 실패로 적고 false
     */
    private boolean socketPairLab(String check, String name, String subnet, BoxPath lab, BoxPath rendered,
            String config) {
        String missing = caddyMissing();
        if (missing != null) {
            c.skip(check, missing + ". 채운 글자만 봤습니다");
            return false;
        }
        labCleanups.add(c.context()
                .cleanups()
                .register(check + ": 검사용 컨테이너와 네트워크 지우기", () -> socketPairLabDown(name)));
        String image = String.valueOf(caddyImage);
        c.delete(lab);
        c.mkdirs(lab.resolve("app"), lab.resolve("caddy"), lab.resolve("maint"));
        c.write(lab.resolve("app/Caddyfile"), DIRECT_APP_CADDYFILE);
        String caddyfile = c.read(rendered.resolve(config));
        String globalOpen = "\n{\n";
        if (caddyfile.indexOf(globalOpen) < 0 || caddyfile.indexOf(globalOpen) != caddyfile.lastIndexOf(globalOpen)) {
            c.fail(config + "에서 전역 블록을 찾지 못했습니다(검사용 내부 인증 기관을 넣을 자리)");
            return false;
        }
        c.write(lab.resolve("caddy/" + config), caddyfile.replace(globalOpen, "\n{\n\tlocal_certs\n"));
        c.copy(rendered.resolve("maintenance.html"), lab.resolve("caddy/maintenance.html"));
        c.copy(rendered.resolve("down.html"), lab.resolve("caddy/down.html"));
        c.write(lab.resolve("big"), "0".repeat(3_000_000));
        socketPairLabDown(name);
        Path podmanErr = hostLog(lab, "podman.err");
        boolean started = c.podman("network", "create", "--internal", "--subnet", subnet, name + "-proxy")
                .stdout(Sink.discard())
                .stderr(Sink.file(podmanErr))
                .run()
                .ok()
                && labRun(podmanErr, "--name", name + "-app", "--network", name + "-proxy:alias=" + SITE + "-app",
                        mount(lab.resolve("app"), "/etc/caddy", true), image, "caddy", "run", "--config",
                        "/etc/caddy/Caddyfile", "--adapter", "caddyfile")
                && startSocketCaddy(podmanErr, name + "-caddy", name + "-proxy", lab.resolve("caddy"),
                        lab.resolve("maint"), lab, config, LAB_HTTP, LAB_HTTPS);
        if (!started) {
            c.catLocal(podmanErr);
            c.skip(check, "검사용 네트워크나 컨테이너를 만들지 못했습니다");
            socketPairLabDown(name);
            return false;
        }
        return true;
    }

    /**
     * Caddy 전역 로그(journald로 간다)에 방문자의 개인정보가 남지 않는지. journald의 기록에는 접속 로그의 보관 기간({@code ACCESS_LOG_KEEP_DAYS})이 적용되지
     * 않으므로, 접속 로그처럼 주소의 쿼리·IP·헤더를 남기지 않아야 한다. 요청의 내용이 전역 로그로 갈 수 있는 두 경우를 만든다:
     *
     * <ul>
     * <li>앱이 응답하는 도중 연결이 끊김: 어느 구성이든 reverse_proxy가 요청과 함께 경고를 남긴다. 원인을 찾을 {@code upstream}은 남아야 한다
     * <li>앱이 멈춤: 지금은 모든 구성에 {@code handle_errors}가 있어 502가 남지 않지만, 그 블록이 없어지면 Caddy가 502를 요청과 함께 남긴다
     * </ul>
     *
     * 앱을 대신하는 컨테이너를 바꾸고 지우므로 그 실험의 마지막에 부른다.
     *
     * @param lab
     *            실험 폴더({@code app}이 앱을 대신하는 컨테이너에 붙는다)
     * @param name
     *            실험 이름. 컨테이너는 {@code <이름>-app}·{@code <이름>-caddy}, 네트워크는 {@code <이름>-proxy}다
     * @param label
     *            결과에 적는 구성의 이름
     * @param request
     *            경로를 받아 Caddy에 요청 하나를 보낸다. 방문자 IP 헤더는 {@link #LOG_VISITOR_IP}로 보낸다
     */
    private void globalLogChecks(BoxPath lab, String name, String label, Consumer<String> request) {
        String app = name + "-app";
        String path = "/lab-log?q=" + LOG_QUERY;
        c.write(lab.resolve("app/breaking-app.sh"), BREAKING_APP);
        c.podman("rm", "--force", "--ignore", "--time", "0", app)
                .quiet()
                .run();
        Path podmanErr = hostLog(lab, "podman.err");
        if (!labRun(podmanErr, "--name", app, "--network", name + "-proxy:alias=" + SITE + "-app",
                mount(lab.resolve("app"), "/etc/caddy", true), String.valueOf(caddyImage), "sh",
                "/etc/caddy/breaking-app.sh")) {
            c.catLocal(podmanErr);
            c.fail(label + ": 응답하는 도중 연결을 끊는 앱을 실행하지 못했습니다");
            return;
        }
        String log = "";
        for (int tries = 0; tries < 20 && !log.contains(INCOMPLETE); tries++) {
            if (tries > 0) {
                sleep(Duration.ofMillis(500));
            }
            request.accept(path);
            log = containerLog(name + "-caddy");
        }
        c.podman("rm", "--force", "--ignore", "--time", "0", app)
                .quiet()
                .run();
        request.accept(path);
        log = containerLog(name + "-caddy");
        String problem = globalLogProblem(log);
        if (problem == null) {
            c.say(label + "의 전역 로그: 앱의 응답이 끊기거나 앱이 멈춰도 주소의 쿼리, 방문자 IP, 헤더가 남지 않습니다");
        } else {
            c.fail(label + "의 전역 로그: " + problem);
        }
    }

    /** 전역 로그에 잘못된 것이 있으면 그 설명, 없으면 null. */
    static @Nullable String globalLogProblem(String log) {
        List<String> requests = log.lines()
                .filter(line -> line.contains("\"request\":"))
                .toList();
        if (requests.stream()
                .noneMatch(line -> line.contains(INCOMPLETE) && line.contains("\"upstream\":"))) {
            return "앱의 응답이 끊긴 경고가 없거나 원인을 찾을 upstream이 없습니다";
        }
        for (String forbidden : List.of(LOG_QUERY, LOG_VISITOR_IP, "\"remote_ip\"", "\"remote_port\"", "\"client_ip\"",
                "\"headers\"", "\"tls\"")) {
            for (String line : requests) {
                if (line.contains(forbidden)) {
                    return "남기면 안 되는 것(" + forbidden + ")이 있습니다: " + line;
                }
            }
        }
        return null;
    }

    private String containerLog(String container) {
        return c.podman("logs", container)
                .capture()
                .mergeStderr()
                .run()
                .stdout();
    }

    /** EDGE=direct로 채운 Caddyfile을 소켓 둘로 띄워 본다 ({@link #socketPairLab}). */
    private void directLab() {
        BoxPath lab = work.resolve("direct-lab");
        if (!socketPairLab("앞단 장비 없는 구성을 Caddy로 실행해 보기", DIRECT_LAB, "10.91.6.0/24", lab,
                work.resolve(RoleChecks.EDGE_DIRECT_OUT + "/caddy"), "Caddyfile")) {
            return;
        }
        try {
            directChecks(lab, DIRECT_LAB + "-caddy", LAB_HTTP, LAB_HTTPS);
            c.delete(lab.resolve("maint/on"));
            globalLogChecks(lab, DIRECT_LAB, "EDGE=direct",
                    path -> directHttps(DIRECT_LAB + "-caddy", siteConf().getOrDefault("SITE_DOMAIN", ""), LAB_HTTPS,
                            path, "--header", RoleChecks.DIRECT_CLIENT_IP_HEADER + ": " + LOG_VISITOR_IP));
        } finally {
            saveLog(DIRECT_LAB + "-caddy", hostLog(lab, "caddy.err"));
            socketPairLabDown(DIRECT_LAB);
        }
    }

    /**
     * 비상 설정(②의 {@code out}의 {@code Caddyfile.emergency})을 소켓 둘로 띄워 본다. 80번은 HTTPS로 넘기기만 한다. 443번은 방문자가 지어 보낸
     * {@code CF-Connecting-IP}를 TCP 연결의 주소(이 PC의 루프백)로 덮어써 앱에 넘기며, 접속 로그의 방문자 IP도 그 주소다. PublishPort로 열면 이 주소가 네트워크의
     * 게이트웨이로 보인다.
     */
    private void emergencyLab() {
        BoxPath lab = work.resolve("emergency-lab");
        if (!socketPairLab("비상 설정을 Caddy로 실행해 보기", EMERGENCY_LAB, "10.91.7.0/24", lab, caddyDir,
                "Caddyfile.emergency")) {
            return;
        }
        try {
            emergencyChecks(EMERGENCY_LAB + "-caddy", LAB_HTTP, LAB_HTTPS);
            globalLogChecks(lab, EMERGENCY_LAB, "비상 설정",
                    path -> directHttps(EMERGENCY_LAB + "-caddy", siteConf().getOrDefault("SITE_DOMAIN", ""), LAB_HTTPS,
                            path, "--header", "CF-Connecting-IP: " + LOG_VISITOR_IP));
        } finally {
            saveLog(EMERGENCY_LAB + "-caddy", hostLog(lab, "caddy.err"));
            socketPairLabDown(EMERGENCY_LAB);
        }
    }

    private void emergencyChecks(String box, int http, int https) {
        String site = siteConf().getOrDefault("SITE_DOMAIN", "");
        // 첫 연결이 컨테이너를 띄운다. 소켓이 열리기 전이거나 Caddy가 뜨는 중이면 다시 해 본다
        String plain = "";
        for (int tries = 0; tries < 20 && !plain.contains("HTTP/1.1"); tries++) {
            if (tries > 0) {
                sleep(Duration.ofMillis(500));
            }
            plain = directGet(box, "--header", "Host: " + site, "http://127.0.0.1:" + http + "/board/notice?page=2");
        }
        if (plain.contains("HTTP/1.1 308") && plain.contains("Location: https://" + site + "/board/notice?page=2")
                && !plain.contains("app ok")) {
            c.say("80번: HTTPS로 넘기기만 합니다(308, 앱에 닿지 않습니다)");
        } else {
            c.fail("비상 설정의 80번이 같은 주소의 HTTPS로 넘기지 않았습니다: " + (plain.isEmpty() ? "응답 없음" : plain));
        }
        String forged = "";
        for (int tries = 0; tries < 20 && !forged.contains("HTTP/2"); tries++) {
            if (tries > 0) {
                sleep(Duration.ofMillis(500));
            }
            forged = directHttps(box, site, https, "/", "--header", "CF-Connecting-IP: 203.0.113.9");
        }
        if (forged.contains("HTTP/2 200") && forged.contains("cf=[127.0.0.1]")) {
            c.say("443번: TLS를 끝내고 앱에 넘깁니다. 방문자 IP 헤더는 지어낸 값이 아니라 TCP 연결의 실제 주소입니다");
        } else {
            c.fail("비상 설정인데 앱이 받은 방문자 IP 헤더가 TCP 연결의 주소가 아니거나 앱에 닿지 않았습니다: "
                    + (forged.isEmpty() ? "응답 없음" : forged));
        }
        String log = c.podman("exec", EMERGENCY_LAB + "-caddy", "cat", "/var/log/caddy/access.log")
                .capture()
                .mergeStderr()
                .run()
                .stdout();
        if (log.contains("\"visitor_ip\":\"127.0.0.1\"") && !log.contains("203.0.113.9")) {
            c.say("접속 로그: 방문자 IP는 TCP 연결의 주소입니다(지어낸 헤더 값이 남지 않습니다)");
        } else {
            c.fail("비상 설정의 접속 로그에 TCP 연결의 주소가 없거나 지어낸 헤더 값이 남았습니다");
        }
    }

    private void directChecks(BoxPath lab, String box, int http, int https) {
        Map<String, String> conf = siteConf();
        String site = conf.getOrDefault("SITE_DOMAIN", "");
        String media = conf.getOrDefault("MEDIA_DOMAIN", "");
        // 첫 연결이 컨테이너를 띄운다. 소켓이 열리기 전이거나 Caddy가 뜨는 중이면 다시 해 본다
        String plain = "";
        for (int tries = 0; tries < 20 && !plain.contains("HTTP/1.1"); tries++) {
            if (tries > 0) {
                sleep(Duration.ofMillis(500));
            }
            plain = directGet(box, "--header", "Host: " + site, "http://127.0.0.1:" + http + "/board/notice?page=2");
        }
        if (plain.contains("HTTP/1.1 308") && plain.contains("Location: https://" + site + "/board/notice?page=2")
                && !plain.contains("app ok")) {
            c.say("80번: HTTPS로 넘기기만 합니다(308, 앱에 닿지 않습니다)");
        } else {
            c.fail("EDGE=direct의 80번이 같은 주소의 HTTPS로 넘기지 않았습니다: " + (plain.isEmpty() ? "응답 없음" : plain));
        }
        // 방문자가 방문자 IP 헤더를 지어 보내도 앱에는 Caddy가 본 TCP 연결의 주소(이 PC의 루프백)만 간다
        String forged = "";
        for (int tries = 0; tries < 20 && !forged.contains("HTTP/2"); tries++) {
            if (tries > 0) {
                sleep(Duration.ofMillis(500));
            }
            forged = directHttps(box, site, https, "/", "--header", "CF-Connecting-IP: 203.0.113.9", "--header",
                    RoleChecks.DIRECT_CLIENT_IP_HEADER + ": 203.0.113.9", "--header", "X-Real-IP: 203.0.113.9",
                    "--header", "X-Forwarded-For: 203.0.113.9", "--header", "Forwarded: for=203.0.113.9");
        }
        if (forged.contains("HTTP/2 200")
                && forged.contains("app ok kasl=[127.0.0.1] cf=[] real=[] xff=[127.0.0.1] fwd=[]")) {
            c.say("443번: TLS를 끝내고(HTTP/2) 앱에 넘깁니다. 지어낸 방문자 IP 헤더는 지우고 TCP 연결의 주소로 덮어씁니다");
        } else {
            c.fail("EDGE=direct인데 방문자가 지어낸 방문자 IP 헤더가 앱에 닿았거나 앱에 닿지 않았습니다: "
                    + (forged.isEmpty() ? "응답 없음" : forged));
        }
        if (forged.toLowerCase(Locale.ROOT)
                .contains(" server:")) {
            c.fail("EDGE=direct의 응답에 Server 헤더가 남아 있습니다");
        }
        String mediaResponse = directHttps(box, media, https, "/");
        if (!mediaResponse.contains("HTTP/2 200")) {
            c.fail("EDGE=direct인데 media 도메인이 앱에 닿지 않았습니다: " + mediaResponse);
        }
        // 본문 한도: 기본 구성과 같다(올리는 경로만 크게)
        String small = directHttps(box, site, https, "/api/public/x", "--data-binary", "@" + LAB_BIG);
        String upload = directHttps(box, site, https, "/api/admin/files/x", "--data-binary", "@" + LAB_BIG);
        // 기관 요청 서류: 가운데 와일드카드(/*/files)가 그 경로만 받고 같은 요청의 다른 경로(actions)는 받지 않는다
        String legalCreate = directHttps(box, site, https, "/api/admin/legal-requests/with-files", "--data-binary",
                "@" + LAB_BIG);
        String legalFiles = directHttps(box, site, https, "/api/admin/legal-requests/7/files", "--data-binary",
                "@" + LAB_BIG);
        String legalOther = directHttps(box, site, https, "/api/admin/legal-requests/7/actions", "--data-binary",
                "@" + LAB_BIG);
        if (small.contains("HTTP/2 413") && upload.contains("HTTP/2 200") && legalCreate.contains("HTTP/2 200")
                && legalFiles.contains("HTTP/2 200") && legalOther.contains("HTTP/2 413")) {
            c.say("본문 한도: 업로드 경로 밖의 3MB는 413, 업로드 경로(기관 요청 서류 포함)는 통과(기본 구성과 같습니다)");
        } else {
            c.fail("EDGE=direct의 본문 한도가 기본 구성과 다릅니다: " + small + " / " + upload + " / " + legalCreate + " / "
                    + legalFiles + " / " + legalOther);
        }
        // 점검 모드: 기본 구성과 같은 안내(503, 보안 헤더, maint가 쓴 안내 파일)와 media 통과
        c.write(lab.resolve("maint/notice.html"), NOTICE_MARK);
        c.touch(lab.resolve("maint/on"));
        String maintenance = directHttps(box, site, https, "/").toLowerCase(Locale.ROOT);
        String mediaInMaintenance = directHttps(box, media, https, "/");
        if (maintenance.contains("http/2 503") && maintenance.contains("x-kasl-state: maintenance")
                && maintenance.contains(NOTICE_MARK)
                && maintenance.contains("strict-transport-security: max-age=31536000")
                && maintenance.contains("content-security-policy: default-src 'none'")
                && maintenance.contains("x-content-type-options: nosniff") && !maintenance.contains("app ok")
                && mediaInMaintenance.contains("HTTP/2 200")) {
            c.say("점검 모드: 안내(503, X-Kasl-State, HSTS·CSP·nosniff)를 내고 media는 넘깁니다(기본 구성과 같습니다)");
        } else {
            c.fail("EDGE=direct의 점검 모드가 기본 구성과 다릅니다: " + maintenance + " / " + mediaInMaintenance);
        }
        String log = c.podman("exec", DIRECT_LAB + "-caddy", "cat", "/var/log/caddy/access.log")
                .capture()
                .mergeStderr()
                .run()
                .stdout();
        if (log.contains("\"visitor_ip\":\"127.0.0.1\"") && !log.contains("203.0.113.9")) {
            c.say("접속 로그: 방문자 IP는 TCP 연결의 주소입니다(지어낸 헤더 값이 남지 않습니다)");
        } else {
            c.fail("EDGE=direct의 접속 로그에 TCP 연결의 주소가 없거나 지어낸 헤더 값이 남았습니다");
        }
    }

    /** 검사용 Caddy 컨테이너 안의 curl로 요청 하나를 보내고 상태 줄·헤더·본문을 한 줄로 받는다(출발지는 그 컨테이너의 루프백). */
    private String directGet(String box, String... args) {
        List<String> command = new ArrayList<>(List.of("exec", box, "curl", "--silent", "--include",
                "--max-time", "10"));
        command.addAll(List.of(args));
        return c.podman(command)
                .capture()
                .mergeStderr()
                .run()
                .stdout()
                .replace("\r", "")
                .replace('\n', ' ');
    }

    /** 검사용 내부 인증 기관의 인증서라 검증을 끄고({@code --insecure}), 도메인을 루프백의 포트로 푼다. */
    private String directHttps(String box, String domain, int port, String path, String... args) {
        List<String> all = new ArrayList<>(List.of("--insecure", "--resolve", domain + ":" + port + ":127.0.0.1"));
        all.addAll(List.of(args));
        all.add("https://" + domain + ":" + port + path);
        return directGet(box, all.toArray(String[]::new));
    }

    private void edgeLabDown() {
        c.podman("rm", "--force", "--ignore", "--time", "0", EDGE_LAB + "-caddy", EDGE_LAB + "-app")
                .quiet()
                .run();
        c.podman("network", "rm", "--force", EDGE_LAB + "-proxy")
                .quiet()
                .run();
    }

    /**
     * 출발지를 보는 Caddyfile(EDGE=external의 앞단, PROXY=external의 게이트 컨테이너)을 운영과 같은 방식으로 띄운다. systemd가 소켓을 열어 Caddy에 fd 3으로
     * 넘긴다({@link #startSocketCaddy}. 운영에서는 {@code <사이트>-caddy.socket}·{@code <사이트>-gate.socket}).
     *
     * <p>
     * 요청은 둘 다 그 컨테이너의 루프백에서 보내고, 믿는 출발지의 설정만 바꾼다. 루프백을 믿는 구성은 방문자 IP 헤더가 앱에 닿는다. 자체 장비만 믿는 구성은 루프백이 그 밖의 출발지이므로 403이고
     * 앱에 닿지 않는다. PublishPort로 열면 컨테이너가 보는 출발지가 네트워크의 게이트웨이라 이 둘을 구분할 수 없다.
     *
     * @param check
     *            검사 이름
     * @param config
     *            띄울 설정 파일({@code Caddyfile}, {@code Caddyfile.gate})
     * @param key
     *            믿는 출발지를 적는 {@code server.conf}의 이름
     * @param trustedOut
     *            루프백을 믿게 채운 결과 폴더
     * @param untrustedOut
     *            자체 장비만 믿게 채운 결과 폴더
     */
    private void sourceLab(String check, String config, String key, String trustedOut, String untrustedOut) {
        String missing = caddyMissing();
        if (missing != null) {
            c.skip(check, missing + ". 채운 글자만 봤습니다");
            return;
        }
        labCleanups.add(c.context()
                .cleanups()
                .register("출발지 검사용 컨테이너와 네트워크 지우기", this::edgeLabDown));
        String image = String.valueOf(caddyImage);
        // 검사마다 폴더를 따로 둔다(실패를 살필 때 어느 검사의 것인지 알 수 있게)
        BoxPath lab = work.resolve("edge-source-lab-" + key.toLowerCase(Locale.ROOT)
                .replace('_', '-'));
        c.delete(lab);
        c.mkdirs(lab.resolve("app"), lab.resolve("maint"));
        c.write(lab.resolve("app/Caddyfile"), EDGE_APP_CADDYFILE);
        edgeLabDown();
        Path podmanErr = hostLog(lab, "podman.err");
        boolean started = c.podman("network", "create", "--internal", "--subnet", "10.91.5.0/24",
                EDGE_LAB + "-proxy")
                .stdout(Sink.discard())
                .stderr(Sink.file(podmanErr))
                .run()
                .ok()
                && labRun(podmanErr, "--name", EDGE_LAB + "-app", "--network",
                        EDGE_LAB + "-proxy:alias=" + SITE + "-app", mount(lab.resolve("app"), "/etc/caddy", true),
                        image, "caddy", "run", "--config", "/etc/caddy/Caddyfile", "--adapter", "caddyfile");
        if (!started) {
            c.catLocal(podmanErr);
            c.skip(check, "검사용 네트워크나 컨테이너를 만들지 못했습니다");
            edgeLabDown();
            return;
        }
        String trusted = edgeRequest(lab, trustedOut, config);
        if (trusted.contains("HTTP/1.1 200") && trusted.contains("app ok ip=203.0.113.9")) {
            c.say("믿는 출발지(" + key + " 안): 앱에 닿고 방문자 IP 헤더가 넘어갑니다");
        } else {
            c.fail(key + " 안의 출발지인데 앱에 닿지 않거나 방문자 IP 헤더가 넘어가지 않았습니다: "
                    + (trusted.isEmpty() ? "응답 없음" : trusted));
        }
        String untrusted = edgeRequest(lab, untrustedOut, config);
        if (untrusted.contains("HTTP/1.1 403") && !untrusted.contains("app ok")) {
            c.say("그 밖의 출발지(" + key + " 밖): 403이고 앱에 닿지 않습니다(방문자 IP 헤더를 지어낼 수 없습니다)");
        } else {
            c.fail(key + " 밖의 출발지가 403으로 막히지 않았습니다: " + (untrusted.isEmpty() ? "응답 없음" : untrusted));
        }
        sourceLogChecks(lab, trustedOut, config, key);
        edgeLabDown();
    }

    /** 믿는 출발지의 설정을 다시 띄워 전역 로그를 본다. */
    private void sourceLogChecks(BoxPath lab, String out, String config, String key) {
        String box = EDGE_LAB + "-caddy";
        Path errors = hostLog(lab, out + "." + config + ".log.err");
        if (!startSocketCaddy(errors, box, EDGE_LAB + "-proxy", work.resolve(out + "/caddy"), lab.resolve("maint"), lab,
                config, LAB_HTTP)) {
            c.catLocal(errors);
            c.fail(config + "의 전역 로그를 볼 Caddy를 실행하지 못했습니다");
            return;
        }
        globalLogChecks(lab, EDGE_LAB, key + "(" + config + ")",
                path -> directGet(box, "--header", "Host: " + siteConf().getOrDefault("SITE_DOMAIN", ""), "--header",
                        "X-Real-IP: " + LOG_VISITOR_IP, "http://127.0.0.1:" + LAB_HTTP + path));
        saveLog(box, errors);
    }

    /** {@code out}의 설정 파일을 소켓 활성화로 띄우고, 루프백에서 방문자 IP 헤더를 지어 넣은 요청 하나의 응답을 한 줄로 받는다. */
    private String edgeRequest(BoxPath lab, String out, String config) {
        String box = EDGE_LAB + "-caddy";
        c.podman("rm", "--force", "--ignore", "--time", "0", box)
                .quiet()
                .run();
        Path errors = hostLog(lab, out + "." + config + ".err");
        if (!startSocketCaddy(errors, box, EDGE_LAB + "-proxy", work.resolve(out + "/caddy"), lab.resolve("maint"), lab,
                config, LAB_HTTP)) {
            c.catLocal(errors);
            return "";
        }
        String response = "";
        try {
            // 소켓이 열리기 전이거나 Caddy가 뜨는 중이면 다시 해 본다
            for (int tries = 0; tries < 20 && !response.contains("HTTP/1.1"); tries++) {
                if (tries > 0) {
                    sleep(Duration.ofMillis(500));
                }
                response = directGet(box, "--header", "Host: " + siteConf().getOrDefault("SITE_DOMAIN", ""),
                        "--header", "X-Real-IP: 203.0.113.9", "http://127.0.0.1:" + LAB_HTTP + "/");
            }
        } finally {
            saveLog(box, errors);
            c.podman("rm", "--force", "--ignore", "--time", "0", box)
                    .quiet()
                    .run();
        }
        return response;
    }

    /**
     * 검사용 Caddy를 소켓 활성화로 띄운다. 컨테이너는 리눅스 검사 이미지({@code systemd-socket-activate}와 {@code curl}이 있다)다. 그 안에서
     * {@code systemd-socket-activate}가 루프백의 소켓({@code ports}, 80·443을 대신한다)을 열어 운영과 같은 Caddy 이미지의 {@code caddy}에 fd
     * 3(·4)로 넘긴다.
     *
     * <ul>
     * <li>Caddy 이미지는 컨테이너에 마운트해({@code --mount type=image}) 그 안의 바이너리를 그대로 쓴다.
     * <li>요청은 같은 컨테이너의 curl이 루프백에서 보내므로 Caddy가 보는 출발지는 TCP 연결의 실제 주소(127.0.0.1)다.
     * <li>운영에서는 호스트의 systemd가 소켓을 열어 Caddy 컨테이너에 넘기지만, 검사는 모든 OS에서(리눅스 호스트도) 이 컨테이너 안에서 한다: macOS·Windows는 호스트의 소켓을
     * podman machine의 컨테이너에 넘길 수 없다.
     * <li>컨테이너는 앱을 대신하는 컨테이너가 있는 검사용 네트워크에 붙인다(Caddy가 {@code <사이트>-app}을 찾는다). 컨테이너마다 네트워크 이름공간이 따로라 소켓 번호는 고정이다.
     * </ul>
     *
     * @param config
     *            {@code configDir}({@code /etc/caddy})의 설정 파일
     * @param mount
     *            {@code /lab}에 읽기 전용으로 붙일 폴더(요청 본문 파일)
     */
    private boolean startSocketCaddy(Path errors, String name, String network, BoxPath configDir, BoxPath maint,
            BoxPath mount,
            String config, int... ports) {
        List<String> command = new ArrayList<>(List.of("run", "--detach", "--name", name, "--network",
                network, "--security-opt", "label=disable", "--mount",
                "type=image,source=" + caddyImage + ",destination=" + LAB_CADDY_ROOT, "--tmpfs",
                "/run/caddy:rw,mode=1777", "--tmpfs", "/var/log/caddy:rw,mode=1777", "--tmpfs", "/data:rw,mode=1777",
                "--tmpfs", "/config:rw,mode=1777", "--env", "XDG_DATA_HOME=/data", "--env", "XDG_CONFIG_HOME=/config",
                mount(configDir, "/etc/caddy", true), mount(maint, "/srv/maint", true), mount(mount, "/lab", true),
                c.linuxImage(), "systemd-socket-activate"));
        for (int port : ports) {
            command.add("--listen");
            command.add("127.0.0.1:" + port);
        }
        command.addAll(List.of(LAB_CADDY_ROOT + "/usr/bin/caddy", "run", "--config", "/etc/caddy/" + config,
                "--adapter", "caddyfile"));
        return c.podman(command)
                .stdout(Sink.discard())
                .stderr(Sink.append(errors))
                .run()
                .ok();
    }

    /** 검사용 컨테이너의 기록(Caddy의 표준 오류)을 파일로 남긴다(실패를 살필 때 본다). */
    private void saveLog(String container, Path file) {
        c.podman("logs", container)
                .stdout(Sink.append(file))
                .mergeStderr()
                .run();
    }

    /** {@code images.env}의 Caddy 이미지를 다이제스트로({@code docker.io/library/caddy@sha256:…}). 없으면 null. */
    static @Nullable String caddyImage(Path imagesEnv) {
        for (String line : Checker.lines(imagesEnv)) {
            Matcher matcher = CADDY_DIGEST.matcher(line);
            if (matcher.matches()) {
                return "docker.io/library/caddy@" + matcher.group(1);
            }
        }
        return null;
    }

    /** 작업 폴더 안의 폴더를 다른 컨테이너에 마운트하는 {@code --mount=…} 인자(볼륨의 하위 폴더). */
    private String mount(BoxPath folder, String target, boolean readOnly) {
        return "--mount=" + c.mountArgs(folder, target, readOnly)
                .getLast();
    }

    /** 실험의 Podman 오류·Caddy 기록을 둘 이 PC의 파일({@code <작업 폴더>/<실험 폴더 이름>-<이름>}). */
    private Path hostLog(BoxPath lab, String name) {
        return c.hostWork()
                .resolve(lab.name() + "-" + name);
    }

    /** 운영과 같은 Caddy 이미지를 준비한다(없으면 받는다). 준비되면 null, 아니면 건너뛴 이유. */
    private @Nullable String caddyMissing() {
        if (caddyImage == null) {
            return "images.env에 IMAGE_CADDY가 없습니다";
        }
        return c.pullImage(caddyImage);
    }

    private void validate() {
        validate(caddyDir, CONFIGS, "");
        // 앞단 장비 없이(EDGE=direct) 채운 Caddyfile도 본다
        validate(work.resolve(RoleChecks.EDGE_DIRECT_OUT + "/caddy"), List.of("Caddyfile"), "EDGE=direct의 ");
        // 자체 프록시의 연결을 받는 게이트 컨테이너(PROXY=external)의 설정
        validate(work.resolve(RoleChecks.SINGLE_OUTS.get("PROXY") + "/caddy"), List.of("Caddyfile.gate"),
                "PROXY=external의 ");
        // 두 색의 대상을 담은 Caddyfile(무중단 배포)
        validate(work.resolve(BlueGreenChecks.OUT + "/caddy"), CONFIGS, "blue-green의 ");
        validate(work.resolve(SiteExtensionChecks.OUT + "/caddy"), CONFIGS, "추가 호스트의 ");
    }

    private void validate(BoxPath dir, List<String> configs, String label) {
        Path errors = c.hostWork()
                .resolve("caddy.err");
        for (String config : configs) {
            // 이 PC에 깔린 caddy는 쓰지 않는다: 운영과 같은 버전(images.env의 이미지)으로 본다
            String missing = caddyMissing();
            if (missing != null) {
                c.skip("caddy validate " + label + config, missing);
                continue;
            }
            ProcResult result = c
                    .podman("run", "--rm", "--name", "kasl-dev-caddy-validate-" + RunId.current(), "--network",
                            "none", "--security-opt", "label=disable", mount(dir, "/etc/caddy", true),
                            String.valueOf(caddyImage), "caddy", "validate", "--config", "/etc/caddy/" + config,
                            "--adapter", "caddyfile")
                    .stdout(Sink.discard())
                    .stderr(Sink.file(errors))
                    .run();
            if (!result.ok()) {
                c.catLocal(errors);
                c.fail("caddy validate " + label + config);
            }
            c.say(label + config + ": 유효");
        }
    }

    private void uploadMatchers() {
        for (String config : CONFIGS) {
            BoxPath file = caddyDir.resolve(config);
            if (!c.hasLine(file, "\t@upload path " + UPLOAD_PATHS)) {
                c.fail(config + ": @upload 매처가 '" + UPLOAD_PATHS + "'가 아닙니다");
            }
            if (!c.hasLine(file, "\t@not_upload not path " + UPLOAD_PATHS)) {
                c.fail(config + ": @not_upload 매처가 '" + UPLOAD_PATHS + "'가 아닙니다");
            }
        }
    }

    /** 비상 설정의 압축 규칙이 평소 구성과 같은지. 비상 설정은 정적 파일의 응답을 따로 띄워 보지 않는다. */
    private void compressRules() {
        List<String> blocks = CONFIGS.stream()
                .map(config -> {
                    String text = c.read(caddyDir.resolve(config));
                    int start = text.indexOf("\n(compress_static) {");
                    int end = text.indexOf("\n}\n", start);
                    boolean used = text.contains("\timport compress_static\n");
                    return start < 0 || end < 0 || !used
                            ? ""
                            : text.substring(start, end);
                })
                .distinct()
                .toList();
        if (blocks.size() != 1 || blocks.getFirst()
                .isEmpty()) {
            c.fail("정적 파일의 압축(compress_static)이 " + String.join("·", CONFIGS) + "에 같은 내용으로 있지 않거나 쓰이지 않습니다");
        }
    }

    private void uploadControllers() {
        List<String> found = multipartControllers(root);
        if (found.equals(UPLOAD_CONTROLLERS)) {
            c.say("업로드 경로: 업로드 컨트롤러 " + UPLOAD_CONTROLLERS.size() + "개가 큰 본문 허용 경로(" + UPLOAD_PATHS
                    + ")에 대응");
        } else {
            c.say(String.join("\n", found));
            c.fail("멀티파트를 받는 컨트롤러 목록이 달라졌습니다: Caddy의 큰 본문 허용 경로와 check deploy의 목록을 함께 고치세요");
        }
    }

    /**
     * 멀티파트 요청을 받는 컨트롤러(저장소 루트에 대한 경로, 정렬). 모듈({@code kasl-test} 제외)과 데모의 {@code src/main/java}, 사이트 템플릿의
     * {@code .java}·{@code .java.tmpl}에서 {@code MULTIPART_FORM_DATA_VALUE}나 {@code multipart/form-data}가 든 파일을 찾는다.
     */
    static List<String> multipartControllers(Path root) {
        List<Path> starts = new ArrayList<>();
        for (Path module : Checker.list(root.resolve("backend"))) {
            Path java = module.resolve("src/main/java");
            if (Files.isDirectory(java)) {
                starts.add(java);
            }
        }
        starts.add(root.resolve("examples/demo-site/backend/src/main/java"));
        starts.add(root.resolve(Workspace.SITE_TEMPLATE));
        List<String> found = new ArrayList<>();
        for (Path start : starts) {
            if (!Files.isDirectory(start)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(start)) {
                for (Path path : walk.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                        .toList()) {
                    String name = path.getFileName()
                            .toString();
                    String relative = root.relativize(path)
                            .toString()
                            .replace('\\', '/');
                    if ((name.endsWith(".java") || name.endsWith(".java.tmpl")) && !relative.contains("/kasl-test/")
                            && Checker.lines(path)
                                    .stream()
                                    .anyMatch(line -> MULTIPART.matcher(line)
                                            .find())) {
                        found.add(relative);
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        found.sort(null);
        return found;
    }

    /**
     * 앞단의 업로드 한도가 앱의 요청 한도보다 작지 않은지. 앱의 값은 코어 기본값(KaslDefaultsEnvironmentPostProcessor)과 템플릿·데모의 application.yaml에 있는
     * 주석이 아닌 max-request-size 가운데 가장 큰 값이다. 스프링의 MB는 1024의 제곱, Caddy의 MB는 1000의 제곱(MiB가 1024의 제곱)이므로 바이트로 바꿔
     * 비교한다({@link DeployRules#uploadLimits}).
     */
    private void uploadLimits() {
        // 규칙 검사(Java)는 이 PC에서 한다: 채운 Caddyfile을 내려받아 본다
        Path caddies = c.hostWork()
                .resolve("rules/caddy");
        c.download(caddyDir, caddies);
        DeployRules.Result result = DeployRules.uploadLimits(List.of(root.resolve(
                "backend/kasl-core/src/main/java/dev/isaacwell/kasl/autoconfigure/internal/KaslDefaultsEnvironmentPostProcessor.java"),
                root.resolve(Workspace.SITE_TEMPLATE + "/backend/src/main/resources/application.yaml.tmpl"),
                root.resolve("examples/demo-site/backend/src/main/resources/application.yaml")),
                List.of(caddies.resolve("Caddyfile"), caddies.resolve("Caddyfile.emergency")));
        UnitChecks.report(c, result);
        if (result.code() != 0) {
            c.fail("앞단(Caddy)의 업로드 한도가 앱의 요청 한도보다 작거나 읽지 못했습니다: 한쪽을 늘리면 다른 쪽도 늘리세요");
        }
    }

    /** 점검 모드의 설정을 템플릿의 글자로 본다(정적). 운영자만 쓰는 포트(:8081)나 운영자 표시 헤더가 없어야 하고, 점검 중에는 확인 링크와 확인 쿠키(서명)가 있는 요청만 앱으로 넘겨야 한다. */
    private void maintenanceStatic() {
        for (String config : CONFIGS) {
            BoxPath file = caddyDir.resolve(config);
            if (c.grep(file, ":8081|X-Kasl-Operator-Ip|WG_OPERATOR_ADDRESS")) {
                c.fail(config + "에 운영자 리스너나 운영자 표시 헤더가 남아 있습니다");
            }
            if (!c.contains(file, "not path /maintenance-preview /api/public/maintenance-preview")) {
                c.fail(config + ": 점검 중 확인 링크의 경로를 앱으로 넘기지 않습니다");
            }
            if (!c.contains(file, "not header_regexp preview Cookie (^|;\\s*)__Host-KASL-PREVIEW=")) {
                c.fail(config + ": 확인 쿠키가 있는 요청을 앱으로 넘기지 않습니다");
            }
            if (!c.contains(file, "@app_maintenance header X-Kasl-State maintenance")) {
                c.fail(config + ": 앱이 거절한 확인 쿠키를 점검 안내로 바꾸지 않습니다");
            }
            noticeFiles(config, file);
        }
        BoxPath caddyUnit = work.resolve("out/quadlet/" + SITE + "-caddy.container");
        BoxPath appUnit = work.resolve("out/quadlet/" + SITE + "-app.container");
        if (c.grep(caddyUnit, "^PublishPort=")) {
            c.fail(SITE + "-caddy.container가 호스트에 포트를 엽니다 (운영자 리스너는 없앴습니다)");
        }
        if (!c.hasLine(caddyUnit, "Network=" + SITE + "-proxy.network:ip=10.90.3.10")) {
            c.fail(SITE + "-caddy.container: proxy의 고정 주소가 없습니다 (앱의 신뢰 프록시 주소)");
        }
        if (!c.hasLine(appUnit, "Environment=KASL_PROXY_TRUSTEDADDRESSES=10.90.3.10")) {
            c.fail(SITE + "-app.container: 신뢰 프록시 주소가 Caddy의 고정 주소가 아닙니다");
        }
        if (!c.hasLine(appUnit, "Environment=KASL_MAINTENANCE_MARKER=/data/maint/on")) {
            c.fail(SITE + "-app.container: 앱에 점검 표시 파일의 경로를 주지 않습니다");
        }
        if (!c.grep(appUnit, "^Volume=[^:]*/" + SITE + "/maint:/data/maint:ro$")) {
            c.fail(SITE + "-app.container: 점검 표시 폴더를 읽기 전용으로 붙이지 않습니다");
        }
    }

    private void labDown() {
        c.podman("rm", "--force", "--ignore", "--time", "0", LAB_PREFIX + "-caddy", LAB_PREFIX + "-app",
                LAB_PREFIX + "-tunnel")
                .quiet()
                .run();
        c.podman("network", "rm", "--force", LAB_PREFIX + "-edge", LAB_PREFIX + "-proxy")
                .quiet()
                .run();
    }

    /**
     * 점검·장애 안내: 점검은 maint가 쓴 {@code /srv/maint/notice.html}, 장애는 {@code /etc/caddy/down.html}을 낸다. CSP의
     * {@code script-src} 해시는 maint의 끝 예정 시각 넘김 스크립트 하나의 것이고, Retry-After는 600초 고정이다.
     */
    private void noticeFiles(String config, BoxPath file) {
        String text = c.read(file);
        boolean maintenance = text.contains("import notice maintenance /srv/maint/notice.html")
                && !text.matches("(?s).*import notice maintenance\\s*\\n.*");
        boolean down = text.contains("import notice down /etc/caddy/down.html");
        if (!maintenance || !down || !text.contains("respond \"{file.{args[1]}}\" 503")) {
            c.fail(config + ": 점검 안내는 /srv/maint/notice.html, 장애 안내는 /etc/caddy/down.html을 내야 합니다");
        }
        if (!text.contains("Retry-After 600")) {
            c.fail(config + ": Retry-After가 600초가 아닙니다 (일정과 관계없이 고정)");
        }
        String script = null;
        for (String line : Checker.lines(root.resolve("infra/server/tools/maint"))) {
            Matcher matcher = OVERRUN_SCRIPT.matcher(line);
            if (matcher.matches()) {
                script = matcher.group(1);
            }
        }
        if (script == null) {
            c.fail("maint에서 끝 예정 시각 넘김 스크립트(overrun_script=…)를 찾지 못했습니다");
            return;
        }
        String hash = "'sha256-" + sha256Base64(script) + "'";
        if (!text.contains("script-src " + hash)) {
            c.fail(config + ": CSP의 script-src가 maint 스크립트의 해시(" + hash + ")가 아닙니다. 스크립트를 바꿨으면 해시도 바꾸세요");
        }
    }

    private static String sha256Base64(String text) {
        try {
            return Base64.getEncoder()
                    .encodeToString(MessageDigest.getInstance("SHA-256")
                            .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * 채운 Caddyfile을 루트 없는 Podman의 두 네트워크(edge, 인터넷 없는 proxy)에 실제로 띄워 본다. Caddy 이미지가 없으면 받는다.
     *
     * <ul>
     * <li>점검 중 쿠키 없음 → 안내. 확인 쿠키·확인 링크·media → 앱
     * <li>앱이 쿠키를 거절 → Caddy의 안내. 앱이 내려감 → "업데이트 중"(점검) 안내
     * <li>터널(cloudflared)을 대신하는 컨테이너 → 앱 8080: 403. 앱을 대신하는 Caddy는 운영 앱처럼 출발지가 신뢰 프록시(Caddy의 proxy 고정 주소)가 아니면 403으로
     * 답한다
     * </ul>
     */
    private void maintenanceLab() {
        // 중단 신호를 받으면 검사용 컨테이너와 네트워크를 지우고 끝낸다
        labCleanups.add(c.context()
                .cleanups()
                .register("검사용 컨테이너와 네트워크 지우기", this::labDown));
        String missing = caddyMissing();
        if (missing != null) {
            c.skip("점검 모드와 확인 링크를 Caddy로 실행해 보기", missing + ". 템플릿의 글자만 봤습니다");
            return;
        }
        String image = String.valueOf(caddyImage);
        BoxPath lab = work.resolve("maintenance-lab");
        c.delete(lab);
        c.mkdirs(lab.resolve("caddy"), lab.resolve("app"), lab.resolve("maint"));
        labDown();
        c.copy(caddyDir.resolve("Caddyfile"), lab.resolve("caddy/Caddyfile"));
        c.copy(caddyDir.resolve("maintenance.html"), lab.resolve("caddy/maintenance.html"));
        c.copy(caddyDir.resolve("down.html"), lab.resolve("caddy/down.html"));
        c.write(lab.resolve("app/Caddyfile"), LAB_APP_CADDYFILE);
        Path podmanErr = hostLog(lab, "podman.err");
        boolean started = c.podman("network", "create", "--subnet", "10.91.4.0/24", LAB_PREFIX + "-edge")
                .stdout(Sink.discard())
                .stderr(Sink.file(podmanErr))
                .run()
                .ok()
                && c.podman("network", "create", "--internal", "--subnet", "10.91.3.0/24",
                        LAB_PREFIX + "-proxy")
                        .stdout(Sink.discard())
                        .stderr(Sink.append(podmanErr))
                        .run()
                        .ok()
                && labRun(podmanErr, "--name", LAB_PREFIX + "-app", "--network",
                        LAB_PREFIX + "-proxy:alias=" + SITE + "-app",
                        mount(lab.resolve("app"), "/etc/caddy", true), image, "caddy", "run", "--config",
                        "/etc/caddy/Caddyfile", "--adapter", "caddyfile")
                && labRun(podmanErr, "--name", LAB_PREFIX + "-caddy", "--network", LAB_PREFIX + "-proxy:ip=10.91.3.10",
                        "--network", LAB_PREFIX + "-edge", "--tmpfs", "/run/caddy:rw,mode=1777", "--tmpfs",
                        "/var/log/caddy:rw,mode=1777", mount(lab.resolve("caddy"), "/etc/caddy", true),
                        mount(lab.resolve("maint"), "/srv/maint", true), image, "caddy", "run", "--config",
                        "/etc/caddy/Caddyfile",
                        "--adapter", "caddyfile")
                && labRun(podmanErr, "--name", LAB_PREFIX + "-tunnel", "--network", LAB_PREFIX + "-edge", image,
                        "sleep",
                        "300");
        if (started) {
            labChecks(lab);
        } else {
            c.catLocal(podmanErr);
            c.skip("점검 모드와 확인 링크를 Caddy로 실행해 보기", "검사용 네트워크나 컨테이너를 만들지 못했습니다");
        }
        labDown();
    }

    private boolean labRun(Path podmanErr, String... args) {
        List<String> command = new ArrayList<>(List.of("run", "--detach", "--security-opt", "label=disable"));
        command.addAll(List.of(args));
        return c.podman(command)
                .stdout(Sink.discard())
                .stderr(Sink.append(podmanErr))
                .run()
                .ok();
    }

    /** 터널을 대신하는 컨테이너에서 요청 하나를 보내고 상태 줄·헤더·본문을 한 줄로 받는다(이미지의 curl). */
    private String labGet(String... args) {
        return labRequest(null, args);
    }

    /** {@link #labGet}에 본문을 표준 입력으로 보낸다({@code --data-binary @-}). JSON의 큰따옴표를 명령줄에 두면 Windows에서 깨지므로 인자로 넘기지 않는다. */
    private String labRequest(@Nullable String body, String... args) {
        List<String> command = new ArrayList<>(List.of("exec", "--interactive", LAB_PREFIX + "-tunnel", "curl",
                "--silent", "--include", "--max-time", "3"));
        command.addAll(List.of(args));
        if (body != null) {
            command.addAll(List.of("--data-binary", "@-"));
        }
        ProcResult result = c.podman(command)
                .stdin(body == null
                        ? ""
                        : body)
                .capture()
                .mergeStderr()
                .run();
        return result.stdout()
                .replace("\r", "")
                .replace('\n', ' ');
    }

    private String siteGet(String domain, String path, String... args) {
        List<String> all = new ArrayList<>(List.of("--header", "Host: " + domain));
        all.addAll(List.of(args));
        all.add("http://" + LAB_PREFIX + "-caddy:8080" + path);
        return labGet(all.toArray(String[]::new));
    }

    private void labChecks(BoxPath lab) {
        Map<String, String> conf = siteConf();
        String domain = conf.getOrDefault("SITE_DOMAIN", "");
        String media = conf.getOrDefault("MEDIA_DOMAIN", "");
        String normal = "";
        for (int tries = 0; tries < 20; tries++) {
            normal = siteGet(domain, "/");
            if (normal.contains("app ok")) {
                break;
            }
            sleep(Duration.ofMillis(500));
        }
        if (normal.contains("app ok from=10.91.3.10")) {
            c.say("평소: 터널 → Caddy → 앱, 앱에는 Caddy의 proxy 고정 주소(신뢰 프록시)로 닿습니다");
        } else {
            c.fail("평소 요청이 앱에 닿지 않거나 출발지가 Caddy의 고정 주소가 아닙니다: " + (normal.isEmpty() ? "응답 없음" : normal));
        }
        compressChecks(domain);
        // 터널을 대신하는 컨테이너 → 앱 8080. 이 PC의 Podman에서 닿는다면 출발지가 신뢰 프록시가 아니라 403이어야 한다
        String appAddress = c.podman("inspect", LAB_PREFIX + "-app", "--format",
                "{{(index .NetworkSettings.Networks `" + LAB_PREFIX + "-proxy`).IPAddress}}")
                .capture()
                .run()
                .out();
        String direct = labGet("http://" + appAddress + ":8080/");
        if (direct.contains("HTTP/1.1 403") && !direct.contains("app ok")) {
            Matcher from = Pattern.compile(".*app forbidden from=([^ ]*).*")
                    .matcher(direct);
            c.say("cloudflared 자리 → 앱 " + appAddress + ":8080: 닿지만 출발지(" + (from.matches() ? from.group(1) : "")
                    + ")가 신뢰 프록시가 아니라 403입니다");
        } else if (direct.contains("app ok")) {
            c.fail("cloudflared 자리가 앱에 신뢰 프록시의 주소로 닿습니다(출발지 검사로 가를 수 없습니다): " + direct);
        } else {
            c.say("cloudflared 자리 → 앱 " + appAddress + ":8080: 닿지 않습니다");
        }
        BoxPath marker = lab.resolve("maint/on");
        BoxPath markerTmp = lab.resolve("maint/on.tmp");
        // maint on처럼 안내 파일을 표시 파일보다 먼저 쓴다
        c.write(lab.resolve("maint/notice.html"), NOTICE_MARK);
        c.write(markerTmp, "2026-11-29T00:00:00Z lab\n");
        c.move(markerTmp, marker);
        String noCookie = siteGet(domain, "/");
        if (!(noCookie.contains("HTTP/1.1 503") && noCookie.contains("X-Kasl-State: maintenance")
                && noCookie.contains(NOTICE_MARK) && !noCookie.contains("app ok"))) {
            c.fail("점검 중 쿠키 없는 요청이 점검 안내(maint가 쓴 안내 파일)를 받지 않습니다: " + noCookie);
        }
        String lookalike = siteGet(domain, "/", "--header", "Cookie: X__Host-KASL-PREVIEW=1");
        if (!lookalike.contains("X-Kasl-State: maintenance")) {
            c.fail("점검 중 이름이 비슷한 쿠키로 앱에 닿습니다: " + lookalike);
        }
        String withCookie = siteGet(domain, "/", "--header", "Cookie: theme=dark; __Host-KASL-PREVIEW=1.2.sig");
        if (!withCookie.contains("app ok")) {
            c.fail("점검 중 확인 쿠키가 있는 요청이 앱에 닿지 않습니다: " + withCookie);
        }
        String page = siteGet(domain, "/maintenance-preview");
        String exchange = labRequest("{\"token\":\"x\"}", "--header", "Host: " + domain, "--header",
                "Content-Type: application/json",
                "http://" + LAB_PREFIX + "-caddy:8080/api/public/maintenance-preview");
        String mediaGet = labGet("--header", "Host: " + media, "http://" + LAB_PREFIX + "-caddy:8080/2026/11/x/a.jpg");
        if (!(page.contains("app ok") && exchange.contains("app ok") && mediaGet.contains("app ok"))) {
            c.fail("점검 중 확인 링크의 화면·API나 media 도메인이 앱에 닿지 않습니다: " + page + " / " + exchange + " / " + mediaGet);
        }
        String rejected = siteGet(domain, "/app-rejects", "--header", "Cookie: __Host-KASL-PREVIEW=1.2.bad");
        if (!(rejected.contains("HTTP/1.1 503") && rejected.contains("X-Kasl-State: maintenance")
                && !rejected.contains("app maintenance"))) {
            c.fail("앱이 거절한 확인 쿠키의 응답이 점검 안내가 아닙니다: " + rejected);
        }
        c.say("점검 중: 쿠키 없음 → 점검 안내, 확인 쿠키·확인 링크의 화면과 API·media → 앱, 앱이 거절한 쿠키 → 점검 안내");
        c.podman("stop", "--time", "0", LAB_PREFIX + "-app")
                .quiet()
                .run();
        String downPreview = siteGet(domain, "/", "--header", "Cookie: __Host-KASL-PREVIEW=1.2.sig");
        if (!(downPreview.contains("HTTP/1.1 503") && downPreview.contains("X-Kasl-State: maintenance")
                && downPreview.contains(NOTICE_MARK))) {
            c.fail("점검 중 앱이 멈췄을 때 확인 쿠키의 요청이 점검(업데이트 중) 안내를 받지 않습니다: " + downPreview);
        }
        c.delete(marker);
        String downNormal = siteGet(domain, "/");
        if (!(downNormal.contains("X-Kasl-State: down") && downNormal.contains(DOWN_HEADING)
                && !downNormal.contains(NOTICE_MARK))) {
            c.fail("점검이 아닐 때 앱이 멈추면 장애 안내(down.html)가 아닙니다: " + downNormal);
        }
        c.say("앱이 멈춤: 점검 중(확인 쿠키 있음) → 점검 안내(502가 아닙니다), 점검이 아닐 때 → 장애 안내(점검과 다른 문구)");
        globalLogChecks(lab, LAB_PREFIX, "기본 구성",
                path -> siteGet(domain, path, "--header", "CF-Connecting-IP: " + LOG_VISITOR_IP, "--header",
                        "X-Forwarded-For: " + LOG_VISITOR_IP));
    }

    /** 정적 파일만 압축하고, 화면과 API의 응답은 확인 쿠키나 로그인과 관계없이 압축하지 않는지. */
    private void compressChecks(String domain) {
        boolean ok = true;
        for (String encoding : List.of("zstd", "gzip")) {
            for (String path : COMPRESSED.keySet()) {
                String headers = compressGet(domain, path, encoding);
                if (!headers.contains("http/1.1 200") || !headers.contains("content-encoding: " + encoding)
                        || !headers.contains("vary: accept-encoding")) {
                    ok = false;
                    c.fail("정적 파일을 " + encoding + "으로 압축하지 않거나 Vary: Accept-Encoding이 없습니다(" + path + "): " + headers);
                }
            }
            for (String path : NOT_COMPRESSED.keySet()) {
                String headers = compressGet(domain, path, encoding);
                if (!headers.contains("http/1.1 200") || headers.contains("content-encoding:")) {
                    ok = false;
                    c.fail("압축하면 안 되는 응답을 압축했거나 앱에 닿지 않았습니다(" + path + "): " + headers);
                }
            }
        }
        if (ok) {
            c.say("압축: 정적 파일(js, css, svg, txt)만 zstd·gzip으로 압축하고, 화면(HTML)·API·글꼴은 그대로 넘깁니다");
        }
    }

    /** 압축을 받는 브라우저처럼 요청하고 헤더만 소문자로 받는다(압축한 본문은 글자가 아니다). */
    private String compressGet(String domain, String path, String encoding) {
        return siteGet(domain, path, "--header", "Accept-Encoding: " + encoding, "--dump-header", "-", "--output",
                "/dev/null").toLowerCase(Locale.ROOT);
    }

    private Map<String, String> siteConf() {
        Map<String, String> values = new LinkedHashMap<>();
        for (String line : c.lines(work.resolve("site/" + SITE + "/deploy/site.conf"))) {
            int equals = line.indexOf('=');
            if (equals > 0) {
                values.putIfAbsent(line.substring(0, equals), line.substring(equals + 1));
            }
        }
        return values;
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
        }
    }

    /**
     * ⑥-3 호스트 방화벽(nftables.conf.in)의 문법. 견본 값으로 채워 권한 없이 만든 사용자·네트워크 이름공간 안에서 {@code nft --check}로 문법만 본다. 이 PC의 규칙은
     * 건드리지 않는다.
     */
    private void nftables() {
        c.step("⑥-3 호스트 방화벽(nftables.conf.in)의 문법");
        BoxPath conf = work.resolve("nftables.conf");
        try {
            String template = Checker.read(root.resolve("infra/server/host/etc/nftables.conf.in"));
            c.write(conf, fillNftables(template));
            // 앞단 장비 없이 받는 서버의 규칙(server-setup --edge-direct)
            c.write(work.resolve("nftables-direct.conf"), fillNftables(template, DIRECT_EDGE_RULE));
        } catch (IllegalArgumentException | UncheckedIOException e) {
            c.context()
                    .err()
                    .println(e.getMessage());
            c.fail("nftables.conf.in을 채우지 못했습니다");
        }
        if (!Checker.contains(root.resolve("infra/server/server/server-setup"), "edge_rule=\"" + DIRECT_EDGE_RULE
                + "\"")) {
            c.fail("server-setup --edge-direct가 넣는 규칙이 이 검사가 문법을 보는 규칙(" + DIRECT_EDGE_RULE + ")과 다릅니다");
        }
        // 리눅스 검사 컨테이너(Ubuntu LTS의 nft)에서 새 사용자·네트워크 이름공간의 root로 해석만 한다(컨테이너에 NET_ADMIN을 주지 않는다)
        if (!c.linux()) {
            c.skipLinuxOnly("nftables 규칙의 문법");
        } else if (!c.linuxHas("nft") || !c.linuxHas("unshare")) {
            c.skip("nftables 규칙의 문법", "리눅스 검사 컨테이너에 nft 또는 unshare가 없습니다");
        } else if (!c.canUnshare()) {
            c.skip("nftables 규칙의 문법", "리눅스 검사 컨테이너에서 권한 없는 사용자·네트워크 이름공간을 만들 수 없습니다(컨테이너 엔진의 seccomp 설정)");
        } else {
            for (BoxPath file : List.of(conf, work.resolve("nftables-direct.conf"))) {
                BoxPath errors = work.resolve("nft.err");
                ProcResult result = c.linuxProc(BoxIo.NONE.stderrTo(errors), "unshare", "--user", "--map-root-user",
                        "--net", "nft", "--check", "--file", file.toString())
                        .run();
                if (result.ok()) {
                    c.say(file.name() + ": 문법 확인(nft --check)");
                } else {
                    c.cat(errors);
                    c.fail("nftables.conf.in: nft --check (" + file.name() + ")");
                }
            }
        }
    }

    /** {@code @이름@}을 견본 값으로 채운다. 모르는 이름이면 {@link IllegalArgumentException}. */
    static String fillNftables(String template) {
        return fillNftables(template,
                "ip saddr { 192.0.2.10, 192.0.2.16/28 } ip daddr 192.0.2.5 tcp dport 8443 accept");
    }

    static String fillNftables(String template, String edgeRule) {
        // 바깥 연결 제한의 값은 server-setup이 넣는 형식 그대로다. 사용자 이름은 검사 컨테이너에 있는 사용자(root·nobody)로 바꿔 넣는다:
        // nft는 규칙을 읽을 때 이름을 uid로 푼다
        Map<String, String> values = Map.of("WG_PORT", "51820", "SSH_PUBLIC_RULE", "tcp dport 22 accept", "EDGE_RULE",
                edgeRule, "SERVICE_USER", "nobody", "EGRESS_PORTS", "25, 465, 587, 5432, 3310, 6543", "TUNNEL_RULE4",
                "meta skuid \"nobody\" ip daddr { 198.41.192.167, 198.41.200.13 } meta l4proto { tcp, udp } th dport 7844 accept",
                "TUNNEL_RULE6",
                "meta skuid \"nobody\" ip6 daddr { 2606:4700:a0::1-2606:4700:a0::10 } meta l4proto { tcp, udp } th dport 7844 accept",
                "CLAMAV_RULE", "meta skuid \"nobody\" tcp dport { 80, 443 } accept");
        Matcher matcher = Pattern.compile("@([A-Z][A-Z0-9_]*)@")
                .matcher(template);
        StringBuilder filled = new StringBuilder();
        while (matcher.find()) {
            String value = values.get(matcher.group(1));
            if (value == null) {
                throw new IllegalArgumentException("모르는 자리: @" + matcher.group(1) + "@");
            }
            matcher.appendReplacement(filled, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(filled);
        return filled.toString();
    }
}
