package dev.isaacwell.kasl.infra.site;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Alias;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.CommandAction;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.SiteCode;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.core.YamlKeys;
import dev.isaacwell.kasl.infra.servers.ServersConf;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 사이트의 권장 인프라 설정 검사. 사이트 저장소에서 실행한다.
 *
 * <pre>
 *   ./kasl ops check site-conf [--server-conf 파일]     deploy/site.conf의 값과 역할별 스위치의 조합, 서버 파일(deploy/servers/)을 본다
 * </pre>
 *
 * {@code deploy/site.conf}는 새 사이트 생성기가 답한 값으로 만든다. 배포 템플릿(Quadlet·Caddy 등)은 사이트에 두지 않는다: 서버 도구
 * 번들({@code /opt/kasl/deploy})에 있고 KASL 버전을 따른다.
 *
 * <p>
 * 서버의 {@code kasl-render}가 거부할 값(모르는 이름·값, 맞지 않는 조합)을 배포 전에 알리고, {@code external}로 바꾼 역할마다 KASL이 보증하지 않는 것을 알린다. 종료 코드:
 * 0 문제 없음, 1 문제가 있다, 2 사용법. {@code --server-conf}를 주면 서버에 올릴 {@code server.conf}의 자체 장비 주소({@code EDGE_LISTEN}·
 * {@code EDGE_TRUSTED})도 본다: 없음·전체 대역은 문제, 지나치게 넓은 대역은 경고다. 그 파일의 다른 값은 서버에서만 본다.
 *
 * <p>
 * 사이트와의 일치: {@code MODULES}가 백엔드 의존성의 선택 모듈과 다르면 실패한다. 의존성은 사이트 Gradle 플러그인이 {@code installKaslDev}(실행 스크립트
 * {@code ./kasl}이 늘 먼저 부른다)에서 쓴 {@value #MODULES_FILE}로 읽는다. 앞단의 업로드 한도({@code UPLOAD_MAX_MIB})가 앱의 요청
 * 한도({@code application.yaml}의 {@code spring.servlet.multipart.max-request-size}, 없으면 코어 기본값)보다 작아도 실패한다. 방문자 접속 로그를
 * 지우는 날수({@code ACCESS_LOG_KEEP_DAYS})가 앱 설정({@code kasl.legal.access-log-keep-days})과 다르면 실패한다. 외부 PostgreSQL이면 DBA의
 * 백업 날수({@code DB_BACKUP_KEEP_DAYS})도 앱 설정({@code kasl.legal.backup-retention-days})과 대조한다.
 */
public final class InfraCommand implements CommandAction {

    static final String CHECK_USAGE = "사용법: ./kasl ops check site-conf [--server-conf 파일]";

    /** 사이트 Gradle 플러그인({@code writeKaslModules})이 쓰는 선택 모듈 목록의 자리(사이트 루트에 대해). 한 줄에 공백으로 나눈 이름, {@code #}은 주석. */
    public static final String MODULES_FILE = "build/kasl-dev/share/kasl-modules.txt";

    /** 등록할 경로. 사이트 저장소에서만 쓴다. */
    public static List<Command> commands() {
        InfraCommand infra = new InfraCommand();
        Set<Workspace.Kind> site = EnumSet.of(Workspace.Kind.SITE);
        return List.of(
                new Alias("ops check site-conf", infra, List.of("check"), "deploy/site.conf의 값과 역할 스위치의 조합을 검사합니다",
                        CHECK_USAGE, Section.OPS, site));
    }

    @Override
    public int run(Context context, List<String> args) {
        if (args.isEmpty()) {
            throw DevToolException.usage(CHECK_USAGE);
        }
        Path root = context.workspace()
                .root();
        String action = args.getFirst();
        List<String> rest = args.subList(1, args.size());
        if (!action.equals("check")) {
            throw DevToolException.usage(CHECK_USAGE);
        }
        if (rest.isEmpty()) {
            return check(root, context.out());
        }
        if (rest.size() != 2 || !rest.getFirst()
                .equals("--server-conf")) {
            throw DevToolException.usage(CHECK_USAGE);
        }
        return check(root, Path.of(rest.get(1)), context.out());
    }

    /**
     * {@code deploy/site.conf}를 본다.
     *
     * @return 종료 코드(문제가 있으면 1)
     */
    public static int check(Path root, PrintStream out) {
        return check(root, null, out);
    }

    /**
     * {@code deploy/site.conf}를 보고, {@code serverConf}를 주면 그 파일의 자체 장비 주소({@code EDGE_LISTEN}·{@code EDGE_TRUSTED})도
     * 본다.
     *
     * @return 종료 코드(문제가 있으면 1)
     */
    public static int check(Path root, @Nullable Path serverConf, PrintStream out) {
        Path conf = root.resolve(SiteConf.PATH);
        if (!Files.isRegularFile(conf)) {
            throw DevToolException.fail(SiteConf.missingSiteConf());
        }
        List<String> problems = new ArrayList<>();
        Map<String, String> values;
        try {
            values = SiteConf.parse(Files.readString(conf, StandardCharsets.UTF_8), problems);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Map<String, String> yaml = applicationYaml(root);
        String maxRequestSize = yaml.get(SiteConf.APP_MAX_REQUEST_SIZE_KEY);
        SiteConf.Result result = SiteConf.check(values, SiteCode.read(root), backendModules(root),
                maxRequestSize == null || maxRequestSize.isBlank()
                        ? SiteConf.APP_MAX_REQUEST_SIZE_DEFAULT
                        : maxRequestSize.strip());
        problems.addAll(result.problems());
        checkDomain(values, yaml, "SITE_DOMAIN", "kasl.site.base-url", problems);
        checkDomain(values, yaml, "MEDIA_DOMAIN", "kasl.media.base-url", problems);
        List<String> notices = new ArrayList<>(result.notices());
        ApiCallerNames.checkApp(values, yaml, problems);
        SiteConf.checkAccessLog(values, SiteConf.appAccessLogDays(yaml), problems, notices);
        SiteConf.checkDbBackup(values, SiteConf.appBackupDays(yaml), problems, notices);
        if (serverConf != null) {
            if (!Files.isRegularFile(serverConf)) {
                throw DevToolException.fail("--server-conf 파일이 없습니다: " + serverConf);
            }
            SiteConf.Result server;
            try {
                server = SiteConf.checkServerConf(values,
                        SiteConf.parse(Files.readString(serverConf, StandardCharsets.UTF_8), problems));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            problems.addAll(server.problems());
            notices.addAll(server.notices());
        } else if (Role.EXTERNAL.equals(values.get(Role.EDGE.key())) && !Role.EXTERNAL.equals(values.get(Role.PROXY
                .key()))) {
            notices.add("EDGE=external: 서버의 server.conf에 EDGE_LISTEN과 EDGE_TRUSTED(자체 장비의 주소, 필수)를 기재하고 같은 값을"
                    + " 서버 파일(deploy/servers/<별칭>.conf)의 EDGE_LISTEN·EDGE_TRUSTED에 기재하세요(ops install server-tools가 server-setup에 넘깁니다)."
                    + " 서버에 복사하기 전에 ./kasl ops check site-conf --server-conf <파일>로 확인할 수 있습니다");
        }
        if (serverConf == null && Role.EXTERNAL.equals(values.get(Role.PROXY.key()))) {
            notices.add("PROXY=external: 서버의 server.conf에 PROXY_LISTEN과 PROXY_TRUSTED(자체 프록시의 주소, 필수)를 기재하고 같은 값을"
                    + " 서버 파일(deploy/servers/<별칭>.conf)의 EDGE_LISTEN·EDGE_TRUSTED에 기재하세요(ops install server-tools가 server-setup에 넘깁니다). 게이트 컨테이너(<사이트>-gate)가 그 포트를 받아 그 밖의 출발지를 차단합니다."
                    + " 서버에 복사하기 전에 ./kasl ops check site-conf --server-conf <파일>로 확인할 수 있습니다");
        }
        if (Role.DIRECT.equals(values.get(Role.EDGE.key()))) {
            notices.add(
                    "EDGE=direct: ops install server-tools가 server-setup에 --edge-direct를 넘깁니다(80·443을 열고 서비스 사용자가 그 포트를 열 수 있게 합니다)."
                            + " 캐시 퍼지는 서버가 없음(none)으로 정합니다: application.yaml의 kasl.cache-purge.provider는 사용되지 않습니다");
        }
        notices.forEach(notice -> out.println("[알림] " + notice));
        problems.forEach(problem -> out.println("[문제] " + problem));
        out.println(problems.isEmpty() ? SiteConf.PATH + ": 문제 없음" : SiteConf.PATH + ": 문제 " + problems.size() + "건");
        boolean serversOk = checkServers(root, values, out);
        return problems.isEmpty() && serversOk ? Exit.OK : Exit.FAIL;
    }

    /**
     * 서버 파일({@code deploy/servers/<별칭>.conf})을 모두 본다. 서버 파일은 {@code site.conf}의 역할 스위치와 함께 봐야 뜻이
     * 있다({@code EDGE=external}인데 자체 장비의 주소가 없는 것 등). 하나도 없으면 문제가 아니라 알림이다(개발만 하는 사람).
     *
     * @return 문제가 없으면 true
     */
    private static boolean checkServers(Path root, Map<String, String> values, PrintStream out) {
        Map<String, ServersConf.Checked> servers = ServersConf.checkAll(root, values);
        if (servers.isEmpty()) {
            out.println(new GuideText().line("[알림] 등록된 서버가 없습니다(" + ServersConf.DIR + "/, 각자의 PC에만 둡니다).")
                    .item("새 서버", "./kasl ops add server <별칭>")
                    .item("이미 설치된 서버", "./kasl ops add server --from-server <자기 계정>@<주소>"));
            return true;
        }
        boolean ok = true;
        for (Map.Entry<String, ServersConf.Checked> entry : servers.entrySet()) {
            String alias = entry.getKey();
            ServersConf.Checked checked = entry.getValue();
            checked.notices()
                    .forEach(notice -> out.println("[알림] " + alias + ": " + notice));
            checked.problems()
                    .forEach(problem -> out.println("[문제] " + alias + ": " + problem));
            out.println(ServersConf.display(alias) + (checked.problems()
                    .isEmpty()
                            ? ": 문제 없음"
                            : ": 문제 " + checked.problems()
                                    .size() + "건"));
            ok &= checked.problems()
                    .isEmpty();
        }
        return ok;
    }

    /**
     * {@code site.conf}의 도메인이 앱이 아는 주소({@code application.yaml}의 base-url)의 호스트와 같은지. 다르면 앞단은 한 도메인으로 받고 앱은 다른 도메인으로
     * 링크·서명 주소를 만든다. base-url을 적지 않았거나 https가 아니면 여기서는 보지 않는다(앱이 시작할 때 거부한다).
     */
    private static void checkDomain(Map<String, String> values, Map<String, String> yaml, String key, String yamlKey,
            List<String> problems) {
        String url = yaml.get(yamlKey);
        String domain = values.get(key);
        if (url == null || domain == null || domain.isEmpty() || !url.strip()
                .startsWith("https://")) {
            return;
        }
        String host = host(url.strip());
        if (!host.equals(domain)) {
            problems.add(
                    key + "(" + domain + ")이 application.yaml의 " + yamlKey + " 호스트(" + host + ")와 다릅니다. 둘을 같게 수정하세요");
        }
    }

    /**
     * 백엔드 의존성의 선택 모듈({@value #MODULES_FILE}, 이름 차례). 파일이 없으면(실행 스크립트를 거치지 않고 불렀을 때) 멈춘다: 비어 있다고 보면 모듈의 비밀 값이 빠진 채 넘어간다.
     */
    static SortedSet<String> backendModules(Path root) {
        Path file = root.resolve(MODULES_FILE);
        if (!Files.isRegularFile(file)) {
            throw DevToolException
                    .fail(MODULES_FILE
                            + "가 없습니다: 사이트 프로젝트 폴더에서 ./kasl로 실행하세요(실행 스크립트가 Gradle로 백엔드 의존성의 선택 모듈 목록을 만듭니다)");
        }
        SortedSet<String> modules = new TreeSet<>();
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String content = line.strip();
                if (content.isEmpty() || content.startsWith("#")) {
                    continue;
                }
                for (String module : content.split("\\s+", -1)) {
                    if (!SiteConf.MODULES.contains(module)) {
                        throw DevToolException.fail(MODULES_FILE + "에 알 수 없는 모듈이 있습니다: " + module
                                + " (이 도구보다 새 플러그인이 작성한 목록이면 KASL 버전을 맞추세요)");
                    }
                    modules.add(module);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return modules;
    }

    private static Map<String, String> applicationYaml(Path root) {
        Path file = root.resolve(SiteCode.APPLICATION_YAML);
        if (!Files.isReadable(file)) {
            throw DevToolException.fail(SiteCode.APPLICATION_YAML + "가 없습니다. 사이트 프로젝트 폴더에서 실행하세요");
        }
        try {
            return YamlKeys.scalars(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** {@code https://example.org/} → {@code example.org}. https가 아니면 거부한다. */
    static String host(String url) {
        if (!url.startsWith("https://") || url.length() == "https://".length()) {
            throw DevToolException.fail("주소는 https://로 시작해야 합니다: " + url);
        }
        String rest = url.substring("https://".length());
        int slash = rest.indexOf('/');
        return slash < 0 ? rest : rest.substring(0, slash);
    }
}
