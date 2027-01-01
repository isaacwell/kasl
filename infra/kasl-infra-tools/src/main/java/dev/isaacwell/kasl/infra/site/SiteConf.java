package dev.isaacwell.kasl.infra.site;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;

/**
 * 사이트의 권장 인프라 설정({@code deploy/site.conf}): 값과 조합을 본다. 파일은 새 사이트 생성기가 만든다(템플릿 원본은 KASL 저장소의
 * {@code tools/kasl-new-site/src/main/site-template/deploy/site.conf.tmpl}). 서버의 {@code kasl-render}({@code common.sh}의
 * {@code kasl_role_settings}·{@code kasl_db_settings})가 같은 규칙으로 다시 본다. 서버마다 다른 값({@code server.conf})은 서버에만 있어 여기서는 보지
 * 않는다. 다만 외부 진입을 자체 장비로 바꾼 사이트의 {@code EDGE_LISTEN}·{@code EDGE_TRUSTED}는 서버에 올리기 전에 볼 수 있다({@link #checkServerConf},
 * {@code ops check site-conf --server-conf}).
 */
public final class SiteConf {

    /** 사이트 루트에 대한 자리. */
    public static final String PATH = "deploy/site.conf";

    /** 서버 규모. */
    public static final List<String> SIZES = List.of("standard", "large");

    private static final Pattern SITE_CODE = Pattern.compile("^[a-z][a-z0-9]{0,30}$");
    private static final Pattern DOMAIN = Pattern
            .compile("^(?=.{1,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}$");
    private static final Pattern HEADER = Pattern.compile("^[A-Za-z][A-Za-z0-9-]{0,63}$");
    private static final Pattern LISTEN = Pattern.compile("^([0-9]{1,3}\\.){3}[0-9]{1,3}:([1-9][0-9]{0,4})$");
    /** DB 역할 이름의 접두어. 앱의 {@code DbRoles}와 서버의 {@code common.sh}({@code kasl_db_settings})와 같은 규칙이다. */
    private static final Pattern ROLE_PREFIX = Pattern.compile("^([a-z][a-z0-9_]{0,38}_)?$");
    /** 선택 모듈의 이름(백엔드 의존성 {@code kasl-<이름>}). */
    public static final Set<String> MODULES = Set.of("board", "moderation", "member", "comment", "ai",
            "commerce");
    private static final Set<String> AI_KEYS = Set.of("admin", "visitor", "member");

    /** 배포 방식의 이름. */
    public static final String DEPLOY_STRATEGY_KEY = "DEPLOY_STRATEGY";

    /** 무중단 배포({@code DEPLOY_STRATEGY=blue-green}). */
    public static final String BLUE_GREEN = "blue-green";

    /** 규모가 맞지 않는 서버에서 배포를 거부하는 문구(서버의 {@code common.sh}와 같다). */
    public static final String BLUE_GREEN_NEEDS_LARGE = "DEPLOY_STRATEGY=blue-green은 메모리 8GB 이상(규모 large)의 서버에서만 사용할 수 있습니다."
            + " 앱 둘을 함께 실행할 메모리가 필요합니다";

    /** {@code DEPLOY_STRATEGY=blue-green}일 때 알리는 한 줄. */
    public static final String BLUE_GREEN_NOTICE = BLUE_GREEN_NEEDS_LARGE
            + ". 이 방식은 컨테이너 환경에서 검증했고 실제 서버에서는 확인하지 않았습니다: 운영 서버에 적용하기 전에 검증용 서버에서 확인하세요";

    /** 외부 PostgreSQL({@code DB_MODE=external})에서 DBA의 백업이 남는 최대 날수의 이름. 그 밖의 사이트는 적지 않는다. */
    public static final String DB_BACKUP_KEY = "DB_BACKUP_KEEP_DAYS";

    /**
     * {@code site.conf}에 둘 수 있는 이름(템플릿에 있는 것과, 외부 PostgreSQL일 때만 적는 {@link #DB_BACKUP_KEY}). 모르는 이름은 오타로 보고 거부한다(스위치를
     * 잘못 적으면 조용히 권장 인프라로 돈다).
     */
    public static final Set<String> KEYS = Set.of("SITE", "SITE_DOMAIN", "MEDIA_DOMAIN", DEPLOY_STRATEGY_KEY,
            "PREVIOUS_MASTER_KEYS", "MODULES", "MEMBER_PREVIOUS_PEPPERS", "MEMBER_IDENTITY", "AI_PROVIDER", "AI_KEYS",
            ApiCallerNames.KEY, ApiCallerNames.ROTATING_KEY, InboundCallerNames.KEY,
            InboundCallerNames.ROTATING_KEY, SiteSecrets.KEY, SiteCacheVolumes.KEY,
            ExtraHosts.KEY, "BACKUP_STRATEGY", "DB_MODE",
            "DB_DUMP", "DB_ROLE_PREFIX", DB_BACKUP_KEY,
            "EDGE", "EDGE_CLIENT_IP_HEADER", "PROXY", "MALWARE_SCAN", "BACKUP", "AUDIT_UPLOAD", "KR_IP",
            "UPLOAD_MAX_MIB", "OUTBOUND_EXTRA", "ACCESS_LOG_KEEP_DAYS");

    /**
     * 질문 4(부가통신사업자)가 예일 때의 방문자 접속 로그 보관 날수: 통신비밀보호법 시행령 제41조 ② 2호의 3개월을 채우는 93일. 앱의
     * {@code ComplianceDefaults.VISITOR_ACCESS_LOG_KEEP_DAYS}와 같다.
     */
    public static final int ACCESS_LOG_LEGAL_DAYS = 93;

    /** 방문자 접속 로그 보관 날수의 상한. 앱의 {@code RetentionChoices.MAX_DAYS}와 서버의 {@code common.sh}와 같다. */
    public static final int ACCESS_LOG_MAX_DAYS = 3650;

    /** 앱 설정의 운영 주체의 법적 성격 질문 4. */
    public static final String APP_TELECOM_KEY = "kasl.legal.telecom-business";

    /** 앱 설정의 방문자 접속 로그 보관 날수. */
    public static final String APP_ACCESS_LOG_KEY = "kasl.legal.access-log-keep-days";

    /**
     * 권장 인프라의 파일 백업이 남는 최대 날수. 앱의 {@code ComplianceDefaults.BACKUP_RETENTION_MAX_DAYS}, 서버의 {@code common.sh}와 같다 (KASL
     * 저장소의 {@code check deploy}가 셋을 비교한다).
     */
    public static final int FILE_BACKUP_DAYS = 60;

    /** 백업 보관 날수의 상한. 앱의 {@code RetentionChoices.MAX_BACKUP_DAYS}와 서버의 {@code common.sh}와 같다. */
    public static final int BACKUP_MAX_DAYS = 3650;

    /** 앱 설정의 백업 보관 날수(처리방침의 파기 항목에 적힌다). */
    public static final String APP_BACKUP_KEY = "kasl.legal.backup-retention-days";

    private static final Pattern DAYS = Pattern.compile("^[1-9][0-9]{0,3}$");

    /** 백업 날수: 0은 백업이 없다는 뜻이다. */
    private static final Pattern BACKUP_DAYS = Pattern.compile("^(0|[1-9][0-9]{0,3})$");

    /** {@code OUTBOUND_EXTRA}(사이트 기능이 더 쓰는 443 목적지 이름)의 최대 개수. 서버의 {@code common.sh}와 같다. */
    public static final int OUTBOUND_EXTRA_MAX = 32;

    /** 앞단(Caddy)의 업로드 한도(MiB)를 적지 않았을 때의 값. 앱의 요청 한도 기본값(27MB = 27MiB)에 맞춘 것이다. */
    public static final int UPLOAD_MAX_MIB_DEFAULT = 27;

    /**
     * 앞단의 업로드 한도의 상한(MiB). 업로드 요청은 앱 컨테이너의 임시 폴더(Tmpfs {@code /tmp}, 128MB)에 쓰이고, 파일 하나는 clamd의
     * {@code StreamMaxLength}(30MB)를 넘을 수 없다. 서버의 {@code common.sh}({@code kasl_upload_settings})와 같은 값이다.
     */
    public static final int UPLOAD_MAX_MIB_LIMIT = 100;

    /**
     * 앱의 요청 한도({@code spring.servlet.multipart.max-request-size})의 코어 기본값. 사이트의 {@code application.yaml}에 없으면 이 값이다
     * (코어의 {@code KaslDefaultsEnvironmentPostProcessor}. KASL 저장소의 {@code check deploy}가 같은지 본다).
     */
    public static final String APP_MAX_REQUEST_SIZE_DEFAULT = "27MB";

    /** 앱의 요청 한도의 설정 이름. */
    public static final String APP_MAX_REQUEST_SIZE_KEY = "spring.servlet.multipart.max-request-size";

    private static final long MIB = 1024L * 1024;
    private static final Pattern UPLOAD_MAX_MIB = Pattern.compile("^[1-9][0-9]{0,2}$");
    private static final Pattern DATA_SIZE = Pattern.compile("^([+-]?[0-9]{1,18})(B|KB|MB|GB|TB)?$");
    private static final Map<String, Long> DATA_UNITS = Map.of("B", 1L, "KB", 1024L, "MB", MIB, "GB", 1024 * MIB,
            "TB", 1024 * 1024 * MIB);

    private SiteConf() {
    }

    /**
     * 검사 결과.
     *
     * @param problems
     *            고칠 것(있으면 서버의 {@code kasl-render}도 거부한다)
     * @param notices
     *            {@code external}로 바꾼 역할마다 KASL이 보증하지 않는 것, {@code EDGE=direct}의 앞단 보호 없음
     */
    public record Result(List<String> problems, List<String> notices) {

        public boolean ok() {
            return problems.isEmpty();
        }
    }

    /**
     * 운영 명령이 쓰는 사이트의 값(사이트 코드, 도메인, 역할 스위치)을 읽는다. 값의 조합은 보지 않는다({@code ops check site-conf}가 본다. 서버의
     * {@code kasl-render}도 다시 본다).
     *
     * @throws DevToolException
     *             파일이 없거나({@link #missingSiteConf()}) 읽을 수 없는 줄이 있거나 {@code SITE}가 사이트 코드가 아니면 {@code 오류: …}(1)
     */
    public static Map<String, String> load(Path root) {
        Path conf = root.resolve(PATH);
        if (!Files.isRegularFile(conf)) {
            throw DevToolException.fail("오류: " + missingSiteConf());
        }
        List<String> problems = new ArrayList<>();
        Map<String, String> values;
        try {
            values = parse(Files.readString(conf, StandardCharsets.UTF_8), problems);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (!SITE_CODE.matcher(get(values, "SITE"))
                .matches()) {
            problems.add("SITE가 사이트 코드가 아닙니다: " + shown(get(values, "SITE")));
        }
        if (!problems.isEmpty()) {
            throw DevToolException.fail("오류: " + PATH + "에 문제가 있습니다:\n  [문제] " + String.join("\n  [문제] ", problems)
                    + "\n  수정한 뒤 ./kasl ops check site-conf로 확인하세요");
        }
        return values;
    }

    /** {@code deploy/site.conf}가 없을 때의 안내(사이트 Gradle 플러그인의 빌드 검사와 같은 뜻). */
    public static String missingSiteConf() {
        return PATH + "가 없습니다. 권장 인프라(kaslInfra=recommended)를 사용하는 사이트는 이 파일이 늘 있어야 합니다.\n"
                + "  삭제했다면: git restore " + PATH + "\n"
                + "  kaslInfra를 none에서 recommended로 변경했다면: 같은 버전의 새 사이트 생성기로 같은 사이트 코드·도메인의 사이트를 만들어"
                + " 그 deploy/ 폴더를 복사하세요(사이트 가이드 \"새 사이트 만들기\")";
    }

    /** {@code 이름=값} 줄을 읽는다(주석과 빈 줄은 건너뛴다). 모양이 틀린 줄은 {@code problems}에 더한다. */
    public static Map<String, String> parse(String text, List<String> problems) {
        Map<String, String> values = new LinkedHashMap<>();
        int number = 0;
        for (String raw : text.split("\n", -1)) {
            number++;
            String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
            if (line.isBlank() || line.strip()
                    .startsWith("#")) {
                continue;
            }
            int eq = line.indexOf('=');
            String key = eq > 0 ? line.substring(0, eq) : "";
            if (!key.matches("[A-Z][A-Z0-9_]*")) {
                // 줄의 내용은 내지 않는다: 비밀 값을 잘못 붙여 넣은 줄일 수 있다
                problems.add(number + "번째 줄을 읽을 수 없습니다(이름=값 형식이어야 합니다)");
                continue;
            }
            if (values.containsKey(key)) {
                problems.add("같은 이름이 두 번 있습니다: " + key);
            }
            values.put(key, line.substring(eq + 1));
        }
        return values;
    }

    /**
     * 값과 조합을 본다.
     *
     * @param values
     *            {@code site.conf}의 값
     * @param siteCode
     *            {@code application.yaml}의 {@code kasl.site.code}(모르면 null)
     */
    public static Result check(Map<String, String> values, @Nullable String siteCode) {
        return check(values, siteCode, null, null);
    }

    /**
     * 값과 조합, 사이트의 백엔드·앱 설정과의 일치를 본다.
     *
     * @param values
     *            {@code site.conf}의 값
     * @param siteCode
     *            {@code application.yaml}의 {@code kasl.site.code}(모르면 null)
     * @param backendModules
     *            백엔드 의존성에 든 선택 모듈({@code board} 등. 보지 않으면 null)
     * @param appMaxRequestSize
     *            앱의 요청 한도({@code application.yaml}의 {@code spring.servlet.multipart.max-request-size}, 없으면 코어 기본값. 보지
     *            않으면 null)
     */
    public static Result check(Map<String, String> values, @Nullable String siteCode,
            @Nullable Set<String> backendModules, @Nullable String appMaxRequestSize) {
        List<String> problems = new ArrayList<>();
        List<String> notices = new ArrayList<>();
        for (String key : values.keySet()) {
            if (!KEYS.contains(key)) {
                problems.add(
                        "알 수 없는 이름: " + key
                                + " (오타가 아닌지 확인하세요. 사용할 수 있는 이름은 사이트를 만들 때 생성기가 작성한 이 파일의 주석에 있습니다. 서버 규모(SERVER_SIZE)는 서버마다 deploy/servers/<별칭>.conf의 SIZE에 기재합니다)");
            }
        }
        String site = get(values, "SITE");
        if (!SITE_CODE.matcher(site)
                .matches()) {
            problems.add("SITE의 형식이 올바르지 않습니다(영문 소문자로 시작, 소문자·숫자 31자 이하): " + shown(site));
        } else if (siteCode != null && !siteCode.equals(site)) {
            problems.add("SITE(" + site + ")가 application.yaml의 kasl.site.code(" + siteCode + ")와 다릅니다");
        }
        for (String key : List.of("SITE_DOMAIN", "MEDIA_DOMAIN")) {
            if (!DOMAIN.matcher(get(values, key))
                    .matches()) {
                problems.add(key + "의 형식이 올바르지 않습니다(소문자 도메인이어야 합니다): " + shown(get(values, key)));
            }
        }
        if (!get(values, "SITE_DOMAIN").isEmpty() && get(values, "SITE_DOMAIN").equals(get(values, "MEDIA_DOMAIN"))) {
            problems.add("MEDIA_DOMAIN은 SITE_DOMAIN과 다른 호스트여야 합니다");
        }
        checkDeployStrategy(values, problems, notices);
        oneOf(values, "BACKUP_STRATEGY", List.of("daily"), "pitr은 아직 구현하지 않았습니다", problems);
        requireKeyLabels(values, "PREVIOUS_MASTER_KEYS", problems);
        for (String module : words(get(values, "MODULES"))) {
            if (!MODULES.contains(module)) {
                problems.add(
                        "MODULES에 알 수 없는 모듈이 있습니다: " + module
                                + " (사용할 수 있는 것: board moderation member comment ai commerce)");
            }
        }
        requireKeyLabels(values, "MEMBER_PREVIOUS_PEPPERS", problems);
        String identity = get(values, "MEMBER_IDENTITY");
        if (!Set.of("", "yes", "no")
                .contains(identity)) {
            problems.add("MEMBER_IDENTITY는 yes 또는 no여야 합니다(본인인증 업체를 연동하지 않았으면 비우세요): " + identity);
        } else if (identity.equals("yes") && !words(get(values, "MODULES")).contains("member")) {
            problems.add("MEMBER_IDENTITY=yes는 회원 모듈을 활성화한 사이트에서만 사용합니다(MODULES에 member가 없습니다)");
        }
        String provider = get(values, "AI_PROVIDER");
        if (!provider.isEmpty() && !provider.equals("anthropic") && !provider.equals("openai")) {
            problems.add("AI_PROVIDER는 anthropic 또는 openai여야 합니다(AI를 사용하지 않으면 비우세요): " + provider);
        }
        for (String key : words(get(values, "AI_KEYS"))) {
            if (!AI_KEYS.contains(key)) {
                problems.add("AI_KEYS는 admin, visitor, member를 공백으로 나눠 기재하세요: " + key);
            }
        }
        String apiCallers = ApiCallerNames.problem(get(values, ApiCallerNames.KEY),
                get(values, ApiCallerNames.ROTATING_KEY));
        if (apiCallers != null) {
            problems.add(apiCallers);
        }
        String inboundCallers = InboundCallerNames.problem(get(values, InboundCallerNames.KEY),
                get(values, InboundCallerNames.ROTATING_KEY));
        if (inboundCallers != null) {
            problems.add(inboundCallers);
        }
        String siteSecrets = SiteSecrets.problem(get(values, SiteSecrets.KEY));
        if (siteSecrets != null) {
            problems.add(siteSecrets);
        }
        checkExtensions(values, problems, notices);
        // 바깥 연결의 허용 목록에 더할 이름: 소문자 도메인만. 와일드카드·IP·포트·주소는 받지 않는다(서버의 kasl-render와 같은 규칙)
        List<String> extra = words(get(values, "OUTBOUND_EXTRA"));
        for (String name : extra) {
            if (!DOMAIN.matcher(name)
                    .matches()) {
                problems.add("OUTBOUND_EXTRA에는 443으로 나갈 이름(소문자 도메인)만 공백으로 나눠 기재하세요(와일드카드·IP·포트·*는 받지 않습니다): "
                        + shown(name));
            }
        }
        if (extra.size() > OUTBOUND_EXTRA_MAX) {
            problems.add("OUTBOUND_EXTRA는 " + OUTBOUND_EXTRA_MAX + "개까지 기재할 수 있습니다");
        }
        if (backendModules != null) {
            checkModules(values, backendModules, problems);
        }
        checkDb(values, problems);
        checkRoles(values, problems, notices);
        checkUpload(values, appMaxRequestSize, problems, notices);
        return new Result(List.copyOf(problems), List.copyOf(notices));
    }

    /**
     * 서버에 올릴 {@code server.conf}의 자체 장비 주소({@code EDGE_LISTEN}·{@code EDGE_TRUSTED})를 {@code site.conf}의 스위치와 비교한다. 서버의
     * {@code kasl_role_settings}와 같은 규칙이고, 지나치게 넓은 대역은 알림(경고)으로 낸다. {@code server.conf}의 다른 값은 서버에서만 본다.
     *
     * @param values
     *            {@code site.conf}의 값
     * @param server
     *            {@code server.conf}의 값
     */
    public static Result checkServerConf(Map<String, String> values, Map<String, String> server) {
        List<String> problems = new ArrayList<>();
        List<String> notices = new ArrayList<>();
        String listen = get(server, "EDGE_LISTEN");
        String trusted = get(server, "EDGE_TRUSTED");
        boolean edgeExternal = external(values, Role.EDGE);
        if (edgeExternal && !external(values, Role.PROXY)) {
            Matcher matcher = LISTEN.matcher(listen);
            if (!matcher.matches() || Integer.parseInt(matcher.group(2)) > 65535) {
                problems.add(
                        "EDGE=external에는 server.conf의 EDGE_LISTEN(리버스 프록시가 받을 이 서버의 주소:포트, 예: 192.0.2.5:8443)이 필요합니다: "
                                + shown(listen));
            }
            String problem = trusted.isEmpty() ? null : EdgeTrusted.problem(trusted);
            if (trusted.isEmpty()) {
                problems.add("EDGE=external에는 server.conf의 EDGE_TRUSTED(자체 외부 접속 장비의 주소나 대역, 쉼표로 나눔."
                        + " 그 밖의 출발지는 방화벽과 리버스 프록시가 차단합니다)가 필요합니다: 없음");
            } else if (problem != null) {
                problems.add("EDGE_TRUSTED가 올바르지 않습니다: " + problem);
            } else {
                for (String wide : EdgeTrusted.wide(trusted)) {
                    notices.add("경고: EDGE_TRUSTED의 " + wide + " 는 /" + EdgeTrusted.WARN_PREFIX
                            + "보다 넓습니다: 그 대역의 어느 주소든 방문자 IP 헤더를 지어낼 수 있습니다. 자체 장비의 주소만 남기세요");
                }
            }
        } else if (edgeExternal) {
            if (!listen.isEmpty() || !trusted.isEmpty()) {
                problems.add("PROXY=external이면 EDGE_LISTEN·EDGE_TRUSTED를 두지 않습니다(리버스 프록시가 없습니다)."
                        + " 자체 프록시가 닿을 주소는 PROXY_LISTEN, 믿을 자체 프록시는 PROXY_TRUSTED에 기재합니다");
            }
            checkProxyServerConf(server, problems, notices);
        } else if (direct(values)) {
            if (!listen.isEmpty() || !trusted.isEmpty()) {
                problems.add("EDGE=direct에는 server.conf의 EDGE_LISTEN·EDGE_TRUSTED를 두지 않습니다"
                        + "(CDN·웹 방화벽 장비가 없습니다. 80·443은 server-setup --edge-direct가 엽니다)");
            }
        } else if (!listen.isEmpty() || !trusted.isEmpty()) {
            problems.add(
                    "EDGE=recommended인데 server.conf에 EDGE_LISTEN·EDGE_TRUSTED가 있습니다(CDN·웹 방화벽을 변경했으면 site.conf의 EDGE=external)");
        }
        return new Result(List.copyOf(problems), List.copyOf(notices));
    }

    /**
     * {@code PROXY=external}의 {@code PROXY_LISTEN}·{@code PROXY_TRUSTED}: 게이트 컨테이너가 소켓 유닛으로 받아 출발지를 본다. 값의 규칙은
     * {@code EDGE_TRUSTED}와 같다(서버의 {@code common.sh}와 같은 판정).
     */
    private static void checkProxyServerConf(Map<String, String> server, List<String> problems,
            List<String> notices) {
        String listen = get(server, "PROXY_LISTEN");
        String trusted = get(server, "PROXY_TRUSTED");
        Matcher matcher = LISTEN.matcher(listen);
        if (!matcher.matches() || Integer.parseInt(matcher.group(2)) > 65535) {
            problems.add(
                    "PROXY=external에는 server.conf의 PROXY_LISTEN(자체 프록시가 닿을 이 서버의 주소:포트, 예: 192.0.2.5:8080)이 필요합니다: "
                            + shown(listen));
        }
        if (trusted.isEmpty()) {
            problems.add("PROXY=external에는 server.conf의 PROXY_TRUSTED(자체 프록시의 주소나 대역, 쉼표로 나눔."
                    + " 그 밖의 출발지는 방화벽과 게이트 컨테이너가 차단합니다)가 필요합니다: 없음");
            return;
        }
        String problem = EdgeTrusted.problem(trusted);
        if (problem != null) {
            problems.add("PROXY_TRUSTED가 올바르지 않습니다: " + problem);
            return;
        }
        for (String wide : EdgeTrusted.wide(trusted)) {
            notices.add("경고: PROXY_TRUSTED의 " + wide + " 는 /" + EdgeTrusted.WARN_PREFIX
                    + "보다 넓습니다: 그 대역의 어느 주소든 방문자 IP 헤더를 지어낼 수 있습니다. 자체 프록시의 주소만 남기세요");
        }
    }

    /** {@code MODULES}가 백엔드 의존성의 선택 모듈과 같은지. 차례는 보지 않는다. */
    private static void checkModules(Map<String, String> values, Set<String> backendModules, List<String> problems) {
        Set<String> written = new TreeSet<>(words(get(values, "MODULES")));
        Set<String> backend = new TreeSet<>(backendModules);
        if (written.equals(backend)) {
            return;
        }
        problems.add("MODULES(" + shown(String.join(" ", written)) + ")가 백엔드 의존성의 선택 모듈("
                + shown(String.join(" ", backend)) + ")과 다릅니다. MODULES=" + String.join(" ", backend)
                + "로 수정하세요(빠뜨리면 운영에서 그 모듈의 비밀 값이 앱에 연결되지 않습니다)");
    }

    /**
     * 앞단의 업로드 한도({@code UPLOAD_MAX_MIB})의 모양과, 앱의 요청 한도보다 작지 않은지. 앞단이 권장 인프라의 Caddy가 아니면 그 값은 쓰이지 않으므로 자체 장비에 둘 한도를
     * 알린다.
     */
    private static void checkUpload(Map<String, String> values, @Nullable String appMaxRequestSize,
            List<String> problems, List<String> notices) {
        Integer proxyMib = uploadMaxMib(values, problems);
        if (appMaxRequestSize == null) {
            return;
        }
        Long app = dataSize(appMaxRequestSize);
        String appShown = APP_MAX_REQUEST_SIZE_KEY + "=" + appMaxRequestSize;
        if (app == null || app <= 0) {
            problems.add("앱의 요청 한도를 리버스 프록시 한도와 비교할 수 없습니다(" + appShown
                    + "). 정수와 단위(B, KB, MB, GB)로 기재한 양수여야 합니다");
            return;
        }
        if (Role.EXTERNAL.equals(values.get(Role.PROXY.key()))) {
            notices.add("리버스 프록시가 자체 구성입니다(PROXY=external): 파일을 업로드하는 경로의 본문 한도를 앱의 요청 한도(" + appShown + ", "
                    + app + "바이트) 이상으로 두세요. UPLOAD_MAX_MIB는 사용되지 않습니다 (KASL 문서 docs/environment/roles/proxy.md)");
            return;
        }
        if (proxyMib == null) {
            return;
        }
        long proxy = proxyMib * MIB;
        if (proxy < app) {
            long needed = (app + MIB - 1) / MIB;
            problems.add("UPLOAD_MAX_MIB(" + proxyMib + "MiB, " + proxy + "바이트)가 앱의 요청 한도(" + appShown + ", " + app
                    + "바이트)보다 작습니다: 큰 파일이 리버스 프록시에서 잘립니다. UPLOAD_MAX_MIB=" + needed + " 이상으로 늘리거나 앱의 한도를 줄이세요");
        }
        if (Role.EXTERNAL.equals(values.get(Role.EDGE.key()))) {
            notices.add("외부 진입 장비가 자체 구성입니다(EDGE=external): 그 장비도 파일을 업로드하는 경로의 본문을 " + proxyMib
                    + "MiB까지 통과시켜야 합니다 (KASL 문서 docs/environment/roles/edge.md)");
        }
    }

    /**
     * 앱이 처리방침에 적는 방문자 접속 로그 보관 날수: 질문 4가 {@code yes}면 93, 아니면 {@code kasl.legal.access-log-keep-days}.
     *
     * @param yaml
     *            사이트의 {@code application.yaml}(점으로 이은 키와 값)
     * @return 날수. 질문 4가 yes가 아닌데 값이 없거나 틀렸으면 null
     */
    public static @Nullable Integer appAccessLogDays(Map<String, String> yaml) {
        String telecom = yaml.get(APP_TELECOM_KEY);
        if (telecom != null && telecom.strip()
                .equals("yes")) {
            return ACCESS_LOG_LEGAL_DAYS;
        }
        String days = yaml.get(APP_ACCESS_LOG_KEY);
        if (days == null || !DAYS.matcher(days.strip())
                .matches()) {
            return null;
        }
        int value = Integer.parseInt(days.strip());
        return value <= ACCESS_LOG_MAX_DAYS ? value : null;
    }

    /**
     * {@code ACCESS_LOG_KEEP_DAYS}(앞단이 방문자 접속 로그를 지우는 날수)가 앱의 값과 같은지. 다르면 처리방침의 기간과 실제 삭제가 어긋난다. 앞단이 권장 인프라의 Caddy가
     * 아니면(PROXY=external) 자체 프록시가 지우므로 같은 날수로 지우는지 운영 주체가 확인한다고 알린다.
     *
     * @param values
     *            {@code site.conf}의 값
     * @param appDays
     *            앱의 값({@link #appAccessLogDays}). 읽지 못했으면 null
     */
    public static void checkAccessLog(Map<String, String> values, @Nullable Integer appDays, List<String> problems,
            List<String> notices) {
        String written = get(values, "ACCESS_LOG_KEEP_DAYS");
        if (written.isEmpty()) {
            problems.add("ACCESS_LOG_KEEP_DAYS가 없습니다: 방문자 접속 로그를 삭제하는 날수를 application.yaml의 " + APP_ACCESS_LOG_KEY
                    + "와 같게 기재하세요(질문 4가 yes면 " + ACCESS_LOG_LEGAL_DAYS + ")");
            return;
        }
        if (!DAYS.matcher(written)
                .matches() || Integer.parseInt(written) > ACCESS_LOG_MAX_DAYS) {
            problems.add("ACCESS_LOG_KEEP_DAYS는 1~" + ACCESS_LOG_MAX_DAYS + "의 정수(날)여야 합니다: " + shown(written));
            return;
        }
        if (appDays == null) {
            problems.add("application.yaml의 " + APP_ACCESS_LOG_KEY + "를 읽을 수 없습니다(" + APP_TELECOM_KEY
                    + "가 yes가 아니면 1~" + ACCESS_LOG_MAX_DAYS + "의 날수를 기재해야 합니다)");
            return;
        }
        if (Integer.parseInt(written) != appDays) {
            problems.add("ACCESS_LOG_KEEP_DAYS(" + written + ")가 앱의 방문자 접속 로그 보관 날수(" + appDays
                    + "일, 처리방침에 기재되는 값)와 다릅니다. ACCESS_LOG_KEEP_DAYS=" + appDays + "로 수정하세요");
        }
        if ("external".equals(get(values, "PROXY"))) {
            notices.add("PROXY=external: 방문자 접속 로그는 자체 프록시가 남기고 삭제합니다. " + appDays + "일 뒤 삭제하는지 운영 주체가 확인해야 합니다");
        }
    }

    /**
     * 앱이 처리방침에 적는 백업 보관 날수({@link #APP_BACKUP_KEY}).
     *
     * @param yaml
     *            사이트의 {@code application.yaml}(점으로 이은 키와 값)
     * @return 날수. 없거나 0~{@value #BACKUP_MAX_DAYS}의 정수가 아니면 null
     */
    public static @Nullable Integer appBackupDays(Map<String, String> yaml) {
        return backupDays(yaml.getOrDefault(APP_BACKUP_KEY, "")
                .strip());
    }

    private static @Nullable Integer backupDays(String value) {
        if (!BACKUP_DAYS.matcher(value)
                .matches()) {
            return null;
        }
        int days = Integer.parseInt(value);
        return days <= BACKUP_MAX_DAYS ? days : null;
    }

    /** 감사 저장소가 자체 구성일 때의 알림. 다시 적용 기록의 보관 날수는 {@code kasl-render}가 앱에 넣는 값과 같다. */
    private static String ownStoreNotice(int replayDays) {
        return "AUDIT_UPLOAD=external: 다시 적용 기록(replay/)은 " + replayDays
                + "일 동안 삭제할 수 없게 두고 그 뒤 삭제하는지 운영 주체가 확인하세요(처리방침에 그 날수가 기재됩니다). 감사 로그·서버 접속기록·작업 결과는 3년 뒤 삭제해야 합니다";
    }

    /**
     * 외부 PostgreSQL이면 {@code DB_BACKUP_KEEP_DAYS}(DBA의 백업이 남는 최대 날수)가 있고, 그 값과 파일 백업의 날수 가운데 큰 값이 앱의 값과 같은지. 다르면 처리방침의
     * 파기 항목이 실제와 어긋난다. {@code BACKUP=external}이면 파일 백업의 날수를 KASL이 모르므로 DBA의 날수보다 짧지 않은지만 보고 나머지는 운영 주체가 확인한다고 알린다. DBA의
     * 날수가 60일보다 길면 감사 저장소의 기본 규칙(다시 적용 기록 60일)이 짧으므로 그 사이트의 잠금 규칙을 더하라고 알린다. 저장소의 규칙은 서버도 이 명령도 볼 수 없다.
     * {@code AUDIT_UPLOAD=external}이면 자체 저장소가 같은 날수 뒤에 지우는지 확인하라고 알린다: 처리방침에 그 날수가 적힌다.
     *
     * @param values
     *            {@code site.conf}의 값
     * @param appDays
     *            앱의 값({@link #appBackupDays}). 읽지 못했으면 null
     */
    public static void checkDbBackup(Map<String, String> values, @Nullable Integer appDays, List<String> problems,
            List<String> notices) {
        String written = get(values, DB_BACKUP_KEY);
        boolean ownStore = Role.EXTERNAL.equals(get(values, "AUDIT_UPLOAD"));
        if (!Role.EXTERNAL.equals(get(values, "DB_MODE"))) {
            if (!written.isEmpty()) {
                problems.add(DB_BACKUP_KEY + "는 DB_MODE=external일 때만 기재합니다: 줄을 삭제하세요");
            }
            if (ownStore) {
                notices.add(ownStoreNotice(FILE_BACKUP_DAYS));
            }
            return;
        }
        if (written.isEmpty()) {
            problems.add(DB_BACKUP_KEY + "가 없습니다: 삭제한 데이터가 DBA의 백업에서 사라지기까지의 최대 날수를 DBA에게 받아 기재하세요"
                    + "(처리방침의 파기 항목에 기재되는 날수와 대조합니다. DBA의 백업이 없으면 0)");
            return;
        }
        Integer dbDays = backupDays(written);
        if (dbDays == null) {
            problems.add(DB_BACKUP_KEY + "는 0~" + BACKUP_MAX_DAYS + "의 정수(날)여야 합니다: " + shown(written));
            return;
        }
        if (ownStore) {
            notices.add(ownStoreNotice(Math.max(FILE_BACKUP_DAYS, dbDays)));
        } else if (dbDays > FILE_BACKUP_DAYS) {
            notices.add(
                    "다시 적용 기록의 서버 밖 사본은 기본 " + FILE_BACKUP_DAYS + "일 뒤 삭제됩니다. 감사 저장소에 replay/<사이트>/의 잠금 규칙을 " + dbDays
                            + "일로 추가하세요. 없으면 서버를 잃은 뒤 " + FILE_BACKUP_DAYS
                            + "일보다 오래된 백업으로 DB를 되돌렸을 때 삭제한 개인정보가 되살아납니다");
        }
        if (appDays == null) {
            problems.add("application.yaml의 " + APP_BACKUP_KEY + "를 읽을 수 없습니다(0~" + BACKUP_MAX_DAYS
                    + "의 날수를 기재해야 합니다)");
            return;
        }
        if (Role.EXTERNAL.equals(get(values, "BACKUP"))) {
            if (appDays < dbDays) {
                problems.add(DB_BACKUP_KEY + "(" + dbDays + ")가 application.yaml의 " + APP_BACKUP_KEY + "(" + appDays
                        + ", 처리방침에 기재되는 값)보다 깁니다. 운영 주체의 파일 백업 날수와 비교해 큰 값으로 수정하고 처리방침과 이용약관의 새 버전을 시행하세요");
            }
            notices.add("BACKUP=external: 업로드 파일의 백업이 남는 날수는 운영 주체가 압니다. " + APP_BACKUP_KEY + "(" + appDays
                    + ")가 그 날수와 " + DB_BACKUP_KEY + "(" + dbDays + ") 가운데 큰 값인지 운영 주체가 확인해야 합니다");
            return;
        }
        int expected = Math.max(FILE_BACKUP_DAYS, dbDays);
        if (appDays != expected) {
            problems.add(DB_BACKUP_KEY + "(" + dbDays + ")와 파일 백업 " + FILE_BACKUP_DAYS + "일 가운데 큰 값은 " + expected
                    + "인데 application.yaml의 " + APP_BACKUP_KEY + "는 " + appDays
                    + "입니다. 처리방침에 기재된 기간과 실제 백업이 어긋납니다: application.yaml을 " + expected
                    + "로 수정하고 처리방침과 이용약관의 새 버전을 시행하세요");
        }
    }

    /** {@code UPLOAD_MAX_MIB}(비면 기본값). 모양이 틀리면 문제를 더하고 null. */
    private static @Nullable Integer uploadMaxMib(Map<String, String> values, List<String> problems) {
        String value = get(values, "UPLOAD_MAX_MIB");
        if (value.isEmpty()) {
            return UPLOAD_MAX_MIB_DEFAULT;
        }
        if (UPLOAD_MAX_MIB.matcher(value)
                .matches()) {
            int mib = Integer.parseInt(value);
            if (mib <= UPLOAD_MAX_MIB_LIMIT) {
                return mib;
            }
        }
        problems.add("UPLOAD_MAX_MIB는 1~" + UPLOAD_MAX_MIB_LIMIT + " 사이의 정수(MiB)여야 합니다: " + value);
        return null;
    }

    /**
     * 스프링의 크기 값({@code DataSize}: 정수와 단위 B·KB·MB·GB·TB, 단위는 1024의 거듭제곱, 단위가 없으면 바이트)을 바이트로 바꾼다. 읽지 못하면 null.
     */
    static @Nullable Long dataSize(String value) {
        Matcher matcher = DATA_SIZE.matcher(value.strip());
        if (!matcher.matches()) {
            return null;
        }
        long unit = Objects.requireNonNull(DATA_UNITS.get(Objects.requireNonNullElse(matcher.group(2), "B")));
        try {
            return Math.multiplyExact(Long.parseLong(matcher.group(1)), unit);
        } catch (ArithmeticException e) {
            return null;
        }
    }

    /** 배포 방식의 값과 조합(서버의 {@code common.sh}의 {@code kasl_deploy_settings}와 같은 규칙과 문구). 서버 규모는 서버의 값이라 여기서는 알리기만 한다. */
    private static void checkDeployStrategy(Map<String, String> values, List<String> problems, List<String> notices) {
        String strategy = get(values, DEPLOY_STRATEGY_KEY);
        if (!strategy.equals("single") && !strategy.equals(BLUE_GREEN)) {
            problems.add("DEPLOY_STRATEGY는 single 또는 blue-green이어야 합니다: " + shown(strategy));
        } else if (strategy.equals(BLUE_GREEN)) {
            if (external(values, Role.PROXY)) {
                problems.add(
                        "DEPLOY_STRATEGY=blue-green은 PROXY=recommended일 때만 사용할 수 있습니다(권장 인프라의 리버스 프록시가 두 앱 사이를 전환합니다)");
            }
            notices.add(BLUE_GREEN_NOTICE);
        }
    }

    /** 사이트가 추가하는 쓰기 폴더와 호스트. 지정했으면 KASL이 보증하지 않는 것을 알린다. */
    private static void checkExtensions(Map<String, String> values, List<String> problems, List<String> notices) {
        String volumes = get(values, SiteCacheVolumes.KEY);
        String volumeProblem = SiteCacheVolumes.problem(volumes);
        if (volumeProblem != null) {
            problems.add(volumeProblem);
        } else if (!words(volumes).isEmpty()) {
            notices.add(SiteCacheVolumes.NOTICE);
        }
        String hosts = get(values, ExtraHosts.KEY);
        String hostProblem = ExtraHosts.problem(hosts, get(values, "SITE_DOMAIN"), get(values, "MEDIA_DOMAIN"),
                getOr(values, Role.EDGE.key(), Role.RECOMMENDED), getOr(values, Role.PROXY.key(), Role.RECOMMENDED));
        if (hostProblem != null) {
            problems.add(hostProblem);
        } else if (!words(hosts).isEmpty()) {
            notices.add(ExtraHosts.NOTICE);
        }
    }

    /** 소문자 도메인인지. */
    static boolean isDomain(String value) {
        return DOMAIN.matcher(value)
                .matches();
    }

    private static void checkDb(Map<String, String> values, List<String> problems) {
        String mode = getOr(values, "DB_MODE", "container");
        String dump = getOr(values, "DB_DUMP", "kasl");
        if (!mode.equals("container") && !mode.equals("external")) {
            problems.add("DB_MODE는 container 또는 external이어야 합니다: " + mode);
        }
        if (!dump.equals("kasl") && !dump.equals("dba")) {
            problems.add("DB_DUMP는 kasl 또는 dba여야 합니다: " + dump);
        } else if (mode.equals("container") && dump.equals("dba")) {
            problems.add("DB_MODE=container에서는 DB_DUMP=kasl만 사용할 수 있습니다");
        }
        String prefix = getOr(values, "DB_ROLE_PREFIX", "");
        if (!ROLE_PREFIX.matcher(prefix)
                .matches()) {
            problems.add("DB_ROLE_PREFIX는 비우거나, 소문자로 시작해 밑줄(_)로 끝나는 40자 이하의 소문자·숫자·밑줄이어야 합니다(예: demo_): "
                    + prefix);
        }
    }

    private static void checkRoles(Map<String, String> values, List<String> problems, List<String> notices) {
        boolean known = true;
        for (Role role : Role.values()) {
            String value = getOr(values, role.key(), Role.RECOMMENDED);
            if (!role.allowed()
                    .contains(value)) {
                problems.add(role.key() + (role == Role.EDGE
                        ? "는 recommended, external 또는 direct여야 합니다: "
                        : "는 recommended 또는 external이어야 합니다: ") + value);
                known = false;
            }
        }
        if (!known) {
            return;
        }
        boolean edgeExternal = external(values, Role.EDGE);
        if (external(values, Role.PROXY) && !edgeExternal) {
            problems.add("PROXY=external은 EDGE=external일 때만 사용할 수 있습니다(Cloudflare 터널은 권장 인프라의 리버스 프록시를 전제로 합니다)");
        }
        String header = get(values, "EDGE_CLIENT_IP_HEADER");
        if (direct(values)) {
            if (!header.isEmpty()) {
                problems.add("EDGE=direct에는 EDGE_CLIENT_IP_HEADER를 두지 않습니다"
                        + "(CDN·웹 방화벽 장비가 없습니다. 방문자 IP는 헤더가 아니라 TCP 연결의 주소입니다)");
            }
            notices.add(Role.DIRECT_NOTICE);
        } else if (edgeExternal && !HEADER.matcher(header)
                .matches()) {
            problems.add(
                    "EDGE=external에는 EDGE_CLIENT_IP_HEADER(CDN·웹 방화벽 장비가 방문자 IP를 추가하는 헤더 이름)가 필요합니다: " + shown(header));
        } else if (!edgeExternal && !header.isEmpty()) {
            problems.add(
                    "EDGE=recommended인데 EDGE_CLIENT_IP_HEADER가 있습니다(권장 인프라는 CF-Connecting-IP를 사용합니다. CDN·웹 방화벽을 변경했으면 EDGE=external)");
        }
        for (Role role : Role.values()) {
            if (external(values, role)) {
                notices.add(role.notice());
            }
        }
    }

    private static boolean external(Map<String, String> values, Role role) {
        return Role.EXTERNAL.equals(values.get(role.key()));
    }

    private static boolean direct(Map<String, String> values) {
        return Role.DIRECT.equals(values.get(Role.EDGE.key()));
    }

    /** 예전 키의 라벨(소문자와 숫자, 공백으로 나눔). 서버의 common.sh(kasl_key_labels)와 같은 규칙이다. */
    private static void requireKeyLabels(Map<String, String> values, String name, List<String> problems) {
        List<String> labels = words(get(values, name));
        if (!get(values, name).matches("[a-z0-9 ]*")) {
            problems.add(name + "에는 예전 키의 라벨(소문자와 숫자. 예: 변경한 날짜 20261224)을 공백으로 나눠 기재하세요");
        } else if (Set.copyOf(labels)
                .size() != labels.size()) {
            problems.add(name + "에 같은 라벨이 두 번 있습니다");
        }
    }

    private static void oneOf(Map<String, String> values, String key, List<String> allowed, @Nullable String reason,
            List<String> problems) {
        String value = get(values, key);
        if (!allowed.contains(value)) {
            problems.add(key + "에는 " + String.join(" 또는 ", allowed) + "만 사용할 수 있습니다"
                    + (reason == null ? "" : "(" + reason + ")")
                    + ": " + shown(value));
        }
    }

    private static String get(Map<String, String> values, String key) {
        return Objects.requireNonNullElse(values.get(key), "");
    }

    private static String getOr(Map<String, String> values, String key, String fallback) {
        String value = get(values, key);
        return value.isEmpty() ? fallback : value;
    }

    static List<String> words(String value) {
        return value.isBlank()
                ? List.of()
                : List.of(value.strip()
                        .split("\\s+"));
    }

    private static String shown(String value) {
        return value.isEmpty() ? "(없음)" : value;
    }
}
