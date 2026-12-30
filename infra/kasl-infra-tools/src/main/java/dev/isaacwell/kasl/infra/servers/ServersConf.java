package dev.isaacwell.kasl.infra.servers;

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
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.infra.site.EdgeTrusted;
import dev.isaacwell.kasl.infra.site.Role;
import dev.isaacwell.kasl.infra.site.SiteConf;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 서버 파일 {@code deploy/servers/<별칭>.conf}: 운영자 PC가 서버 하나를 별칭으로 부를 때 쓰는 접속 정보와 서버별 설정. 형식은 {@code site.conf}와 같다(한 줄에
 * {@code 이름=값}, 따옴표·셸 문법 없음, 모르는 이름 거부). 운영자 PC에만 있고(기본은 {@code .gitignore}) 서버에 복사하지 않는다. 서버에 필요한 값은
 * {@code ops install server-tools}가 {@code server-setup}의 인자로 넘기고, 서버가 {@code /etc/kasl/setup.conf}에 스스로 남긴다.
 *
 * <p>
 * 원본 규칙: 설치 때 넘기는 값(규모, 클라우드, WireGuard, 자체 장비, 바깥 연결)은 이 파일이 원본이고, 그 밖에는 서버의 기록이 원본이다. 다른 운영자가 서버를 바꿨으면
 * {@code ops add server --from-server}로 서버의 기록을 받는다. {@code ops install server-tools}는 둘이 다르면 방향을 고르게 한다.
 *
 * <p>
 * 비밀 값(비밀번호, 키, 토큰)과 사람마다 다른 값(보관소 파일, YubiKey 슬롯)은 적지 않는다. 비밀 값은 KeePassXC, SSH 키는 각자의 {@code ~/.ssh}, 보관소 설정은
 * {@code ~/.kasl/operator.conf}에 둔다.
 */
public final class ServersConf {

    /** 사이트 루트에 대한 서버 파일의 폴더. */
    public static final String DIR = "deploy/servers";

    /**
     * 별칭의 모양: 셸·경로에 안전하고 짧다({@code prod}, {@code dev}, {@code staging-2}). 서버의 {@code server-setup --name}과 같은 규칙이다.
     */
    public static final Pattern ALIAS = Pattern.compile("[a-z][a-z0-9-]{0,19}");

    /** 이름의 차례(파일을 쓸 때도 이 차례다). */
    public static final List<String> KEYS = List.of("PRODUCTION", "SSH_HOST", "SSH_USER", "SSH_PORT", "SIZE",
            "PROVIDER",
            "WG_ADDRESS", "WG_PORT", "EDGE_LISTEN", "EDGE_TRUSTED", "EGRESS_PORTS", "TUNNEL_ADDR");

    /** 꼭 있어야 하는 이름. */
    public static final List<String> REQUIRED = List.of("PRODUCTION", "SSH_USER", "SIZE", "PROVIDER",
            "WG_ADDRESS");

    /** 클라우드. */
    public static final List<String> PROVIDERS = List.of("lightsail", "ec2");

    /** WireGuard 포트의 기본값. */
    public static final int DEFAULT_WG_PORT = 51820;

    private static final Pattern WG_ADDRESS = Pattern.compile("10\\.88\\.([0-9]{1,3})\\.1");
    private static final Pattern SSH_HOST = Pattern.compile("[A-Za-z0-9_][A-Za-z0-9._:\\[\\]-]{0,252}");
    private static final Pattern SSH_USER = Pattern.compile("[a-z_][a-z0-9_-]{0,31}");
    private static final Pattern PORT = Pattern.compile("[1-9][0-9]{0,4}");
    private static final Pattern LISTEN = Pattern.compile("([0-9]{1,3}\\.){3}[0-9]{1,3}:([1-9][0-9]{0,4})");
    private static final Pattern TUNNEL_ADDR = Pattern.compile("[0-9A-Fa-f.:/,-]{1,2000}");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private ServersConf() {
    }

    /**
     * 검사한 서버 하나.
     *
     * @param alias
     *            별칭(파일 이름)
     * @param production
     *            운영 서버인가({@code PRODUCTION=yes})
     * @param sshHost
     *            SSH로 닿는 주소({@code SSH_HOST}, 비었으면 {@code WG_ADDRESS})
     * @param sshUser
     *            SSH 사용자({@code SSH_USER}). 이 PC를 쓰는 운영자의 서버 계정이라 기본값이 없다
     * @param sshPort
     *            SSH 포트({@code SSH_PORT}, 기본 22)
     * @param size
     *            서버 규모({@code standard}|{@code large})
     * @param provider
     *            클라우드({@code lightsail}|{@code ec2})
     * @param wgAddress
     *            서버의 WireGuard 주소({@code 10.88.<서버 번호>.1})
     * @param wgPort
     *            WireGuard 포트
     * @param edgeListen
     *            자체 장비가 닿을 이 서버의 주소:포트({@code site.conf}의 {@code EDGE=external}·{@code PROXY=external}일 때만, 아니면 빈 글자)
     * @param edgeTrusted
     *            자체 장비의 주소 목록(같은 조건)
     * @param egressPorts
     *            바깥으로 더 열 포트
     * @param tunnelAddr
     *            Cloudflare 터널 주소(비면 서버의 기본 목록)
     */
    public record Server(String alias, boolean production, String sshHost, String sshUser, int sshPort, String size,
            String provider, String wgAddress, int wgPort, String edgeListen, String edgeTrusted,
            List<String> egressPorts,
            String tunnelAddr) {

        /** 화면에 보이는 접속 대상({@code kim@10.88.3.1}, 22번이 아니면 {@code :포트}). */
        public String display() {
            return sshUser + "@" + sshHost + (sshPort == 22 ? "" : ":" + sshPort);
        }

        /** 화면에 보이는 성격. */
        public String kind() {
            return production ? "운영 서버" : "운영 아님";
        }
    }

    /**
     * 한 파일의 검사 결과.
     *
     * @param values
     *            읽은 값
     * @param problems
     *            고칠 것
     * @param notices
     *            알림(지나치게 넓은 대역 등)
     */
    public record Checked(Map<String, String> values, List<String> problems, List<String> notices) {
    }

    /** 사이트 루트의 서버 파일 폴더. */
    public static Path dir(Path root) {
        return root.resolve(DIR);
    }

    /** 별칭의 서버 파일. */
    public static Path file(Path root, String alias) {
        return dir(root).resolve(alias + ".conf");
    }

    /** 화면에 보이는 서버 파일의 자리({@code deploy/servers/prod.conf}). */
    public static String display(String alias) {
        return DIR + "/" + alias + ".conf";
    }

    /** 등록된 별칭(파일 이름 차례). 폴더가 없으면 빈 목록. 별칭 규칙에 맞지 않는 파일 이름도 넣는다(검사가 알린다). */
    public static List<String> aliases(Path root) {
        Path dir = dir(root);
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(Files::isRegularFile)
                    .map(file -> file.getFileName()
                            .toString())
                    .filter(name -> name.endsWith(".conf"))
                    .map(name -> name.substring(0, name.length() - ".conf".length()))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * 서버 파일의 글을 읽고 본다.
     *
     * @param site
     *            {@code site.conf}의 값(자체 장비 값이 필요한지 본다)
     */
    public static Checked check(String alias, String text, Map<String, String> site) {
        List<String> problems = new ArrayList<>();
        if (!ALIAS.matcher(alias)
                .matches()) {
            problems.add("파일 이름이 별칭의 모양이 아닙니다(영문 소문자로 시작, 소문자·숫자·-, 20자까지): " + alias + ".conf");
        }
        Map<String, String> values = SiteConf.parse(text, problems);
        Checked checked = checkValues(values, site);
        problems.addAll(checked.problems());
        return new Checked(values, List.copyOf(problems), checked.notices());
    }

    /**
     * 값을 본다(파일을 쓰기 전, {@code ops add server}가 답마다).
     *
     * @param site
     *            {@code site.conf}의 값
     */
    public static Checked checkValues(Map<String, String> values, Map<String, String> site) {
        List<String> problems = new ArrayList<>();
        List<String> notices = new ArrayList<>();
        for (String key : values.keySet()) {
            if (!KEYS.contains(key)) {
                problems.add("알 수 없는 이름입니다: " + key + (key.equals("SECRETS_GROUP")
                        ? " (비밀 값의 그룹은 <사이트>/<별칭>이고, 다르게 지정하려면 ./kasl ops push secrets의 --group을 사용합니다)"
                        : ""));
            }
        }
        for (String key : REQUIRED) {
            if (get(values, key).isEmpty()) {
                problems.add(key + "가 없습니다(" + meaning(key) + ")");
            }
        }
        oneOf(values, "PRODUCTION", List.of("yes", "no"), problems);
        oneOf(values, "SIZE", SiteConf.SIZES, problems);
        oneOf(values, "PROVIDER", PROVIDERS, problems);
        String wg = get(values, "WG_ADDRESS");
        if (!wg.isEmpty() && wgNumber(wg) == null) {
            problems.add("WG_ADDRESS는 10.88.<서버 번호>.1이어야 합니다(서버 번호는 0~255): " + wg);
        }
        String host = get(values, "SSH_HOST");
        if (!host.isEmpty() && !SSH_HOST.matcher(host)
                .matches()) {
            problems.add("SSH_HOST는 호스트 이름이나 IP 주소, ~/.ssh/config의 Host 별칭이어야 합니다(-로 시작하지 않음, 사용자는 SSH_USER에): "
                    + host);
        }
        String user = get(values, "SSH_USER");
        if (!user.isEmpty() && !SSH_USER.matcher(user)
                .matches()) {
            problems.add("SSH_USER는 리눅스 사용자 이름이어야 합니다: " + user);
        }
        port(values, "SSH_PORT", problems);
        port(values, "WG_PORT", problems);
        for (String egress : words(get(values, "EGRESS_PORTS"))) {
            if (!validPort(egress)) {
                problems.add("EGRESS_PORTS에는 1~65535의 포트 번호를 공백으로 나눠 기재합니다: " + egress);
            }
        }
        String tunnel = get(values, "TUNNEL_ADDR");
        if (!tunnel.isEmpty() && !TUNNEL_ADDR.matcher(tunnel)
                .matches()) {
            problems.add("TUNNEL_ADDR에는 IPv4·IPv6 주소, 대역(CIDR)이나 범위를 쉼표로 나눠 기재합니다(공백 없이): " + tunnel);
        }
        checkEdge(values, site, problems, notices);
        return new Checked(values, List.copyOf(problems), List.copyOf(notices));
    }

    /** {@code site.conf}의 외부 진입 스위치에 맞는지: 자체 장비를 쓸 때만 {@code EDGE_LISTEN}·{@code EDGE_TRUSTED}가 있어야 한다. */
    private static void checkEdge(Map<String, String> values, Map<String, String> site, List<String> problems,
            List<String> notices) {
        String listen = get(values, "EDGE_LISTEN");
        String trusted = get(values, "EDGE_TRUSTED");
        String device = needsEdge(site);
        if (device == null) {
            if (!listen.isEmpty() || !trusted.isEmpty()) {
                problems.add("site.conf의 EDGE가 external이 아니라(" + shown(get(site, "EDGE"))
                        + ") EDGE_LISTEN·EDGE_TRUSTED를 두지 않습니다. 자체 장비를 사용하지 않으면 두 줄을 비우세요");
            }
            return;
        }
        Matcher matcher = LISTEN.matcher(listen);
        if (!matcher.matches() || Integer.parseInt(matcher.group(2)) > 65535
                || Integer.parseInt(matcher.group(2)) < 1024) {
            problems.add("site.conf가 " + device + "=external이라 EDGE_LISTEN(" + deviceName(device)
                    + "가 닿을 이 서버의 주소:포트, 포트는 1024 이상. 예: 192.0.2.5:8443)이 필요합니다: " + shown(listen));
        }
        if (trusted.isEmpty()) {
            problems.add("site.conf가 " + device + "=external이라 EDGE_TRUSTED(" + deviceName(device)
                    + "의 주소나 대역, 쉼표로 나눔. 그 밖의 출발지는 방화벽이 차단합니다)가 필요합니다: 없음");
            return;
        }
        String problem = EdgeTrusted.problem(trusted);
        if (problem != null) {
            problems.add("EDGE_TRUSTED가 올바르지 않습니다: " + problem);
            return;
        }
        for (String wide : EdgeTrusted.wide(trusted)) {
            notices.add("경고: EDGE_TRUSTED의 " + wide + " 는 /" + EdgeTrusted.WARN_PREFIX
                    + "보다 넓습니다: 그 대역의 어느 주소든 방문자 IP 헤더를 지어낼 수 있습니다. "
                    + deviceName(device) + "의 주소만 남기세요");
        }
    }

    /**
     * 자체 장비의 값이 필요한 스위치({@code EDGE} 또는 {@code PROXY}). 필요 없으면 null. {@code PROXY=external}이면 서버의 {@code server.conf}에는
     * {@code PROXY_LISTEN}·{@code PROXY_TRUSTED}로 적는 값이다(server-setup에는 같은 {@code --edge-*} 인자로 넘긴다).
     */
    public static @Nullable String needsEdge(Map<String, String> site) {
        if (Role.EXTERNAL.equals(site.get(Role.PROXY.key()))) {
            return Role.PROXY.key();
        }
        if (Role.EXTERNAL.equals(site.get(Role.EDGE.key()))) {
            return Role.EDGE.key();
        }
        return null;
    }

    private static String deviceName(String device) {
        return device.equals(Role.PROXY.key()) ? "자체 프록시" : "자체 외부 접속 장비";
    }

    /**
     * 검사를 지난 값으로 서버를 만든다.
     *
     * @throws IllegalStateException
     *             검사를 지나지 않은 값
     */
    public static Server server(String alias, Map<String, String> values) {
        String wg = get(values, "WG_ADDRESS");
        String host = get(values, "SSH_HOST");
        String user = get(values, "SSH_USER");
        String sshPort = get(values, "SSH_PORT");
        String wgPort = get(values, "WG_PORT");
        return new Server(alias, get(values, "PRODUCTION").equals("yes"), host.isEmpty() ? wg : host,
                user, sshPort.isEmpty() ? 22 : Integer.parseInt(sshPort),
                get(values, "SIZE"), get(values, "PROVIDER"), wg,
                wgPort.isEmpty() ? DEFAULT_WG_PORT : Integer.parseInt(wgPort), get(values, "EDGE_LISTEN"),
                get(values, "EDGE_TRUSTED"), words(get(values, "EGRESS_PORTS")), get(values, "TUNNEL_ADDR"));
    }

    /**
     * 운영 명령이 부른 별칭의 서버. SSH에 닿기 전에 그 파일만 본다.
     *
     * @throws DevToolException
     *             별칭의 모양이 아니거나 등록된 서버가 없거나 별칭이 없거나 파일에 문제가 있으면 다음 할 일을 적은 {@code 오류: …}(1)
     */
    public static Server require(Path root, String alias, Map<String, String> site) {
        if (!ALIAS.matcher(alias)
                .matches()) {
            throw DevToolException.fail("오류: 서버 별칭의 형식이 아닙니다: " + alias + ". 서버는 별칭(예: prod)으로 부릅니다."
                    + (alias.contains("@") || alias.contains(".")
                            ? " 이 주소의 서버를 등록하려면: ./kasl ops add server --from-server " + sshAddress(alias)
                            : " 별칭은 영문 소문자로 시작하고 소문자·숫자·-로 20자까지입니다"));
        }
        List<String> aliases = aliases(root);
        if (aliases.isEmpty()) {
            throw DevToolException.fail(noServers());
        }
        if (!aliases.contains(alias)) {
            List<String> similar = similar(alias, aliases);
            throw DevToolException.fail("오류: 서버 별칭 \"" + alias + "\"가 없습니다. 등록된 별칭: " + String.join(", ", aliases)
                    + (similar.isEmpty() ? "" : "\n  비슷한 별칭: " + String.join(", ", similar))
                    + "\n  새 서버라면 ./kasl ops add server " + alias + "로 만드세요.");
        }
        Checked checked = check(alias, read(file(root, alias)), site);
        if (!checked.problems()
                .isEmpty()) {
            throw DevToolException.fail("오류: " + display(alias) + "에 문제가 있습니다:\n  [문제] "
                    + String.join("\n  [문제] ", checked.problems()) + "\n  수정한 뒤 ./kasl ops check site-conf로 확인하세요.");
        }
        return server(alias, checked.values());
    }

    /** 안내에 넣는 {@code --from-server}의 대상. 계정 없이 주소만 받았으면 계정 자리를 보인다. */
    static String sshAddress(String address) {
        return address.contains("@") ? address : "<자기 계정>@" + address;
    }

    /** 등록된 서버가 하나도 없을 때의 안내. */
    public static String noServers() {
        return new GuideText().line("오류: 등록된 서버가 없습니다(" + DIR + "/).")
                .text("서버 정보는 저장소에 추가하지 않고 각자의 PC에 둡니다(.gitignore).")
                .blank()
                .text("다음 가운데 하나로 만드세요. 별칭은 prod처럼 정합니다.")
                .item("이미 설치된 서버", "./kasl ops add server --from-server <자기 계정>@<서버 주소>")
                .item("새 서버", "./kasl ops add server <별칭>")
                .blank()
                .text("서버 주소는 운영 문서의 서버 목록에 있습니다.")
                .toString();
    }

    /**
     * 모든 서버 파일을 본다({@code ops check site-conf}). 파일마다의 문제에 더해 여러 파일에 걸친 규칙을 본다: 같은 {@code WG_ADDRESS}는 문제(이 PC가 두 서버에
     * 함께 연결할 수 없다), 운영 서버가 둘 이상이면 알림.
     *
     * @return 별칭(파일 이름 차례) → 결과. 여러 파일에 걸친 문제는 해당 파일 모두에 붙인다
     */
    public static Map<String, Checked> checkAll(Path root, Map<String, String> site) {
        Map<String, Checked> results = new LinkedHashMap<>();
        for (String alias : aliases(root)) {
            results.put(alias, check(alias, read(file(root, alias)), site));
        }
        Map<String, List<String>> byWg = new TreeMap<>();
        List<String> production = new ArrayList<>();
        results.forEach((alias, checked) -> {
            String wg = get(checked.values(), "WG_ADDRESS");
            if (!wg.isEmpty()) {
                byWg.computeIfAbsent(wg, key -> new ArrayList<>())
                        .add(alias);
            }
            if (get(checked.values(), "PRODUCTION").equals("yes")) {
                production.add(alias);
            }
        });
        Map<String, Checked> merged = new LinkedHashMap<>(results);
        byWg.forEach((wg, owners) -> {
            if (owners.size() > 1) {
                for (String alias : owners) {
                    Checked checked = merged.get(alias);
                    List<String> problems = new ArrayList<>(Objects.requireNonNull(checked)
                            .problems());
                    problems.add(
                            "WG_ADDRESS(" + wg + ")가 다른 서버(" + String.join(", ", owners) + ")와 같습니다. 이 PC가 여러 서버에 함께"
                                    + " 연결하므로 서버마다 번호(10.88.<서버 번호>.1)가 달라야 합니다");
                    merged.put(alias, new Checked(checked.values(), List.copyOf(problems), checked.notices()));
                }
            }
        });
        if (production.size() > 1) {
            String alias = production.getFirst();
            Checked checked = Objects.requireNonNull(merged.get(alias));
            List<String> notices = new ArrayList<>(checked.notices());
            notices.add("운영 서버(PRODUCTION=yes)가 " + production.size() + "대입니다: " + String.join(", ", production)
                    + ". 맞는지 확인하세요(개발 서버는 PRODUCTION=no)");
            merged.put(alias, new Checked(checked.values(), checked.problems(), List.copyOf(notices)));
        }
        return merged;
    }

    /** 편집 거리 2 이하의 별칭(자동으로 고쳐 실행하지 않고 보여만 준다). */
    public static List<String> similar(String alias, List<String> aliases) {
        return aliases.stream()
                .filter(candidate -> distance(alias, candidate) <= 2)
                .toList();
    }

    /** 두 글의 편집 거리(Levenshtein). */
    static int distance(String a, String b) {
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[b.length()];
    }

    /** {@code 10.88.<번호>.1}의 번호. 모양이 아니면 null. */
    public static @Nullable Integer wgNumber(String address) {
        Matcher matcher = WG_ADDRESS.matcher(address);
        if (!matcher.matches()) {
            return null;
        }
        int number = Integer.parseInt(matcher.group(1));
        return number > 255 ? null : number;
    }

    /**
     * 서버 파일의 글. 이름마다 뜻과 바꾸는 법을 주석으로 단다.
     *
     * @param values
     *            적을 값(없는 이름은 빈 값으로 적는다)
     */
    public static String render(String alias, Map<String, String> values) {
        StringBuilder text = new StringBuilder();
        List<String> header = List.of(
                "# 서버 \"<별칭>\"의 접속 정보와 서버별 설정. ./kasl ops add server가 만들었다. 수정한 뒤 ./kasl ops check site-conf로 본다.",
                "# 비밀번호·키는 기재하지 않는다: 비밀 값은 KeePassXC, SSH 키는 각자의 ~/.ssh에 둔다.",
                "# 설치 때 서버에 넘기는 값(규모, 클라우드, WireGuard, 자체 장비, 바깥 연결)은 이 파일이 원본이다.",
                "#   수정한 뒤 ./kasl ops install server-tools <별칭>로 서버에 적용한다. 다른 사람이 서버를 변경했으면 서버의 기록을 받는다:",
                "#   ./kasl ops add server --from-server <자기 계정>@<주소>",
                "# 이 폴더(deploy/servers/)는 .gitignore에 있다. 저장소에 추가하려면 .gitignore에서 deploy/servers/ 줄을 삭제한다(자체 장비의 주소가 저장소에 남는다).",
                "# 형식: 한 줄에 이름=값. 따옴표와 셸 문법을 사용하지 않는다. 모르는 이름은 거부한다.");
        for (String line : header) {
            text.append(line.replace("<별칭>", alias))
                    .append('\n');
        }
        for (String key : KEYS) {
            text.append('\n');
            for (String comment : comments(key)) {
                text.append(comment)
                        .append('\n');
            }
            text.append(key)
                    .append('=')
                    .append(values.getOrDefault(key, ""))
                    .append('\n');
        }
        return text.toString();
    }

    private static List<String> comments(String key) {
        return switch (key) {
            case "PRODUCTION" -> List.of("# 운영 서버인가: yes | no. yes면 배포와 서버 도구 설치 때 별칭을 직접 입력해 확인하고 --yes를 받지 않는다",
                    "# 서버도 이 값을 기록하고, 명령이 서버에 닿을 때마다 둘을 대조한다");
            case "SSH_HOST" -> List.of("# SSH 접속. 비우면 WG_ADDRESS(처음 설정을 마치면 22번을 닫으므로 WireGuard 주소로만 닿는다)",
                    "# ~/.ssh/config의 Host 별칭도 된다");
            case "SSH_USER" -> List.of("# 이 서버에서 사용하는 자기 계정. 운영자마다 다르므로 다른 사람의 파일을 그대로 사용하지 않는다",
                    "# 계정은 root 작업 운영자가 서버에서 추가한다: sudo server-operators add <계정>");
            case "SSH_PORT" -> List.of("# 비우면 22");
            case "SIZE" -> List.of("# 서버 규모: standard(4GB) | large(8GB 이상). 앱·DB의 메모리 상한과 ClamAV 설정이 이 값을 따른다");
            case "PROVIDER" -> List.of("# 클라우드: lightsail | ec2. ec2면 SSM 에이전트의 sudo 규칙을 비활성화한다");
            case "WG_ADDRESS" ->
                List.of("# WireGuard: 서버 주소는 10.88.<서버 번호>.1(서버를 만들 때 입력한 시작 스크립트의 SERVER_NUMBER와 같다)",
                        "# 이 PC가 여러 서버에 함께 연결하므로 서버마다 번호가 달라야 한다");
            case "WG_PORT" -> List.of("# 비우면 51820");
            case "EDGE_LISTEN" -> List.of("# (site.conf의 EDGE=external 또는 PROXY=external일 때만) 자체 장비가 닿을 이 서버의 주소:포트",
                    "# 서버의 server.conf에 기재하는 EDGE_LISTEN(PROXY=external이면 PROXY_LISTEN)과 같은 값");
            case "EDGE_TRUSTED" ->
                List.of("# (같은 때만) 자체 장비의 주소나 대역(쉼표로 나눔). server.conf의 EDGE_TRUSTED(PROXY_TRUSTED)와 같은 값");
            case "EGRESS_PORTS" ->
                List.of("# 바깥으로 더 열 포트(공백으로 나눔. 443과 표준 포트는 늘 열려 있다). 외부 DB·메일 서버가 다른 포트를 사용하는 경우에만");
            case "TUNNEL_ADDR" -> List.of("# Cloudflare 터널이 닿는 주소를 변경하는 경우에만(쉼표로 나눔). 비우면 기본 목록");
            default -> List.of();
        };
    }

    /** 파일을 쓴다(폴더를 만든다). */
    public static void write(Path root, String alias, Map<String, String> values) {
        Path file = file(root, alias);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, render(alias, values), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String read(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 이름의 뜻(빠졌다고 알릴 때). */
    static String meaning(String key) {
        return switch (key) {
            case "PRODUCTION" -> "운영 서버인가: yes 또는 no";
            case "SIZE" -> "서버 규모: standard 또는 large";
            case "SSH_USER" -> "이 서버에서 사용하는 자기 계정";
            case "PROVIDER" -> "클라우드: lightsail 또는 ec2";
            case "WG_ADDRESS" -> "서버의 WireGuard 주소 10.88.<서버 번호>.1";
            default -> key;
        };
    }

    private static void oneOf(Map<String, String> values, String key, List<String> allowed, List<String> problems) {
        String value = get(values, key);
        if (!value.isEmpty() && !allowed.contains(value)) {
            problems.add(key + "에는 " + String.join(" 또는 ", allowed) + "만 사용할 수 있습니다: " + value);
        }
    }

    private static void port(Map<String, String> values, String key, List<String> problems) {
        String value = get(values, key);
        if (!value.isEmpty() && !validPort(value)) {
            problems.add(key + "는 1~65535의 포트 번호여야 합니다: " + value);
        }
    }

    static boolean validPort(String value) {
        return PORT.matcher(value)
                .matches() && Integer.parseInt(value) <= 65535;
    }

    /** 공백으로 나눈 낱말. */
    static List<String> words(String value) {
        return value.isBlank()
                ? List.of()
                : List.of(SPACES.split(value.strip()));
    }

    static String get(Map<String, String> values, String key) {
        return Objects.requireNonNullElse(values.get(key), "");
    }

    private static String shown(String value) {
        return value.isEmpty() ? "(없음)" : value;
    }
}
