package dev.isaacwell.kasl.infra.servers;

import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Confirm;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.infra.site.SiteConf;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 서버 파일({@code deploy/servers/<별칭>.conf})을 만든다. 서버 파일은 저장소에 넣지 않고 각자의 PC에 두므로(.gitignore), 처음 서버를 준비하는 사람은 묻고 답해 만들고,
 * 이미 설치된 서버를 쓰는 팀원은 서버가 기록한 값을 받아 만든다.
 *
 * <pre>
 *   ./kasl ops add server &lt;별칭&gt;                                묻고 답해 만든다(질문마다 이유를 보인다)
 *   ./kasl ops add server &lt;별칭&gt; --set 이름=값 … [--yes]            주어진 값으로 만든다. --yes면 묻지 않는다(검사·스크립트)
 *   ./kasl ops add server [&lt;별칭&gt;] --from-server &lt;자기 계정&gt;@&lt;주소&gt; [--ssh-port &lt;포트&gt;] [--yes]
 *                                                              서버의 기록(/etc/kasl/setup.conf)을 받아 만든다
 * </pre>
 *
 * <ul>
 * <li>이미 파일이 있으면 묻고 답해 만들지 않는다(값은 파일을 직접 고친다). {@code --from-server}만 바뀌는 줄을 보이고 확인 뒤 덮어쓴다.
 * <li>{@code --from-server}: 별칭은 서버의 기록({@code NAME})에서 받는다. 별칭을 함께 줬는데 다르면 멈춘다. 서버의 사이트가 이 저장소의 사이트와 다르면 만들지 않는다. 서버
 * 도구의 기록이 없는 서버는 묻고 답해 만들라고 안내한다. 접속 전에 호스트 키 지문을 대조하라고 알린다(가짜 서버를 가려내는 것은 호스트 키뿐이다).
 * <li>{@code ops prepare server}로 시작 스크립트를 만든 서버면 그때 답한 서버 번호·계정·포트를 이어 쓴다: 질문의 기본값이 되고, {@code --yes}면 빠진 값을 채운다.
 * <li>자체 장비(EDGE_LISTEN·EDGE_TRUSTED)는 {@code site.conf}가 {@code EDGE=external}·{@code PROXY=external}일 때만 묻는다. 바깥 연결
 * 포트·터널 주소는 묻지 않는다(파일의 주석이 설명한다).
 * <li>종료 코드: 0 만듦(또는 이미 같음), 1 오류, 2 사용법.
 * </ul>
 */
public final class AddServerCommand implements Command {

    static final String USAGE = "사용법: ./kasl ops add server <별칭> [--set 이름=값 …] [--yes]\n"
            + "       ./kasl ops add server [<별칭>] --from-server <자기 계정>@<주소> [--ssh-port <포트>] [--yes]";

    private static final Pattern FROM = Pattern
            .compile("([a-z_][a-z0-9_-]{0,31})@([A-Za-z0-9_][A-Za-z0-9._:\\[\\]-]{0,252})");

    @Override
    public String name() {
        return "ops add server";
    }

    @Override
    public String summary() {
        return "서버 파일(deploy/servers/<별칭>.conf)을 만듭니다(묻고 답하거나 서버의 기록을 받아)";
    }

    @Override
    public String usage() {
        return USAGE;
    }

    @Override
    public Section section() {
        return Section.OPS;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.SITE);
    }

    /**
     * @param alias
     *            별칭(없으면 null: {@code --from-server}만)
     * @param set
     *            {@code --set}으로 준 값
     * @param from
     *            {@code --from-server}의 대상(없으면 null)
     * @param sshPort
     *            {@code --ssh-port}(기본 22)
     * @param yes
     *            {@code --yes}
     */
    record Args(@Nullable String alias, Map<String, String> set, @Nullable String from, int sshPort, boolean yes) {

        static Args parse(List<String> args) {
            String alias = null;
            Map<String, String> set = new LinkedHashMap<>();
            String from = null;
            String port = null;
            boolean yes = false;
            for (int i = 0; i < args.size(); i++) {
                String arg = args.get(i);
                switch (arg) {
                    case "--set" -> {
                        String pair = value(args, ++i, arg);
                        int eq = pair.indexOf('=');
                        String key = eq > 0 ? pair.substring(0, eq) : "";
                        if (!ServersConf.KEYS.contains(key)) {
                            throw die(
                                    "--set의 이름을 모릅니다: " + pair + " (사용할 수 있는 이름: " + String.join(", ", ServersConf.KEYS)
                                            + ")");
                        }
                        set.put(key, pair.substring(eq + 1));
                    }
                    case "--from-server" -> from = value(args, ++i, arg);
                    case "--ssh-port" -> port = value(args, ++i, arg);
                    case "--yes" -> yes = true;
                    default -> {
                        if (arg.startsWith("-") || alias != null) {
                            throw new DevToolException(Exit.USAGE, "모르는 인자: " + arg + "\n" + USAGE);
                        }
                        alias = arg;
                    }
                }
            }
            if (from == null && port != null) {
                throw new DevToolException(Exit.USAGE, "--ssh-port는 --from-server와 함께 사용합니다\n" + USAGE);
            }
            if (from != null && !set.isEmpty()) {
                throw new DevToolException(Exit.USAGE, "--from-server는 서버의 기록을 받으므로 --set과 함께 사용할 수 없습니다\n" + USAGE);
            }
            if (alias == null && from == null) {
                throw DevToolException.usage(USAGE);
            }
            if (alias != null && !ServersConf.ALIAS.matcher(alias)
                    .matches()) {
                throw die("별칭은 영문 소문자로 시작하고 소문자·숫자·-로 20자까지입니다(예: prod, dev, staging-2): " + alias
                        + (alias.contains("@") || alias.contains(".")
                                ? ". 서버의 주소라면 --from-server " + ServersConf.sshAddress(alias)
                                : ""));
            }
            if (port != null && !ServersConf.validPort(port)) {
                throw die("--ssh-port는 1~65535의 포트 번호여야 합니다: " + port);
            }
            return new Args(alias, Map.copyOf(set), from, port == null ? 22 : Integer.parseInt(port), yes);
        }

        private static String value(List<String> args, int index, String option) {
            String value = index < args.size() ? args.get(index) : "";
            if (value.isEmpty()) {
                throw die(option + "에 값이 없습니다");
            }
            return value;
        }
    }

    @Override
    public int run(Context context, List<String> rawArgs) {
        Args args = Args.parse(rawArgs);
        if (args.from() != null && !Tools.has("ssh")) {
            throw die("ssh 명령이 없습니다");
        }
        Function<List<String>, ProcResult> remote = command -> Proc.of(command)
                .capture()
                .run();
        return run(context, args, new FileInputStream(FileDescriptor.in), Confirm.isTerminal(), remote,
                Path.of(System.getProperty("user.home")), Os.current());
    }

    static int run(Context context, Args args, InputStream stdin, boolean terminal,
            Function<List<String>, ProcResult> remote, Path home, Os os) {
        Path root = context.root();
        Map<String, String> site = SiteConf.load(root);
        if (args.from() != null) {
            return fromServer(context, args, site, stdin, terminal, remote, home, os);
        }
        String alias = args.alias();
        if (alias == null) {
            throw DevToolException.usage(USAGE);
        }
        Path file = ServersConf.file(root, alias);
        if (Files.exists(file)) {
            throw die(ServersConf.display(alias) + "가 이미 있습니다. 값은 그 파일을 직접 수정하고 ./kasl ops check site-conf로 확인하세요"
                    + " (서버의 기록을 다시 받으려면 ./kasl ops add server --from-server <자기 계정>@<주소>)");
        }
        Map<String, String> values = new LinkedHashMap<>(args.set());
        PrintStream out = context.out();
        Map<String, String> prepared = prepared(root, alias);
        if (args.yes()) {
            prepared.forEach(values::putIfAbsent);
        } else {
            ask(out, stdin, alias, values, site, StartScript.otherNumbers(root, site, alias), prepared);
        }
        String port = prepared.get("WG_PORT");
        if (port != null && values.putIfAbsent("WG_PORT", port) == null) {
            out.println("[알림] WG_PORT는 시작 스크립트(" + StartScript.display(alias) + ")의 값(" + port + ")으로 기록합니다");
        }
        // 이 PC에 시작 스크립트가 없으면 서버의 포트를 알 수 없다. 조용히 기본값으로 두지 않는다
        if (!values.containsKey("WG_PORT") && !Files.isRegularFile(StartScript.file(root, alias))) {
            out.println(GuideText.fold("[알림] WireGuard 포트는 기본값 " + ServersConf.DEFAULT_WG_PORT
                    + "으로 봅니다. 서버를 만들 때 시작 스크립트의 WG_PORT를 변경했으면 " + ServersConf.display(alias)
                    + "에 WG_PORT=<포트>를 입력하세요."));
        }
        ServersConf.Checked checked = ServersConf.checkValues(values, site);
        if (!checked.problems()
                .isEmpty()) {
            throw die("서버 파일을 만들지 않았습니다. 값에 문제가 있습니다:\n  [문제] " + String.join("\n  [문제] ", checked.problems()));
        }
        ServersConf.write(root, alias, values);
        checked.notices()
                .forEach(notice -> out.println("[알림] " + notice));
        out.println(new GuideText().line("서버 파일을 만들었습니다.")
                .blank()
                .item("서버 파일", ServersConf.display(alias))
                .blank()
                .line("이어서 할 일")
                .item("서버 도구 설치", "./kasl ops install server-tools " + alias)
                .blank()
                .line("이미 서버 도구를 설치한 서버라면")
                .text("이 파일을 삭제하고 서버의 기록을 받는 편이 서버와 어긋나지 않습니다.")
                .command("./kasl ops add server --from-server <자기 계정>@<주소>"));
        return Exit.OK;
    }

    /** {@code ops prepare server}로 만든 시작 스크립트에서 이어 쓰는 값(서버 파일의 이름으로). 없으면 빈 목록. 포트는 기본값과 다를 때만 넣는다. */
    private static Map<String, String> prepared(Path root, String alias) {
        Map<String, String> script = StartScript.read(root, alias);
        Map<String, String> values = new LinkedHashMap<>();
        String number = script.get(StartScript.NUMBER);
        if (number != null) {
            values.put("WG_ADDRESS", "10.88." + number + ".1");
        }
        String operator = script.get(StartScript.OPERATOR);
        if (operator != null) {
            values.put("SSH_USER", operator);
        }
        String port = script.get(StartScript.PORT);
        if (port != null && !port.equals(Integer.toString(ServersConf.DEFAULT_WG_PORT))) {
            values.put("WG_PORT", port);
        }
        return values;
    }

    /** 질문 하나. */
    private record Question(String key, String prompt, String why, String later, String fallback) {
    }

    /** 빠진 값을 묻는다. 답이 틀리면 까닭을 보이고 다시 묻는다. */
    static void ask(PrintStream out, InputStream stdin, String alias, Map<String, String> values,
            Map<String, String> site, Map<Integer, String> others, Map<String, String> prepared) {
        List<Question> questions = new ArrayList<>();
        questions.add(new Question("PRODUCTION", "이 서버는 운영 서버인가요? (yes/no)",
                "운영 서버면 배포·서버 도구 설치 때 별칭을 직접 입력해 확인하고, 확인 없이 진행(--yes)을 받지 않습니다.",
                "이 파일의 PRODUCTION을 수정한 뒤 ./kasl ops install server-tools " + alias + "로 서버에도 기록합니다.", ""));
        questions.add(new Question("WG_ADDRESS", "서버의 WireGuard 주소를 입력하세요 (예: 10.88.3.1)",
                "22번 포트를 닫은 뒤 SSH는 WireGuard로만 닿습니다. 이 PC가 여러 서버에 함께 연결하므로 서버마다 다른 번호(10.88.<서버 번호>.1)를"
                        + " 사용합니다. 서버를 만들 때 입력한 시작 스크립트의 SERVER_NUMBER와 같아야 합니다. " + StartScript.describe(others),
                "번호를 변경하려면 서버의 WireGuard 설정도 함께 변경해야 합니다(운영자 설명서 \"서버 준비\").",
                prepared.getOrDefault("WG_ADDRESS", "")));
        questions.add(new Question("SSH_HOST", "SSH로 닿을 주소를 입력하세요 (비우면 WireGuard 주소)",
                "처음 설정을 마치면 22번을 닫으므로 보통 WireGuard 주소로 닿습니다. ~/.ssh/config의 Host 별칭을 사용해도 됩니다.",
                "이 파일의 SSH_HOST를 수정합니다(서버에는 기록하지 않습니다).", ""));
        questions.add(new Question("SSH_USER", "이 서버에서 사용하는 자기 계정을 입력하세요 (예: kim)",
                "서버의 계정은 운영자마다 따로이고, 접속기록에 이 이름이 남습니다. 서버를 만든 사람이면 시작 스크립트의 FIRST_OPERATOR입니다.",
                "이 파일의 SSH_USER를 수정합니다(서버에는 기록하지 않습니다).", prepared.getOrDefault("SSH_USER", "")));
        questions.add(new Question("SIZE", "서버 규모는? (standard: 메모리 4GB / large: 8GB 이상)",
                "앱·DB의 메모리 상한과 ClamAV 설정이 이 값을 따릅니다. 클라우드에서 선택한 서버의 메모리와 맞아야 합니다.",
                "서버를 키운 뒤 이 파일의 SIZE를 수정하고 ./kasl ops install server-tools " + alias + "를 실행합니다.", ""));
        questions.add(new Question("PROVIDER", "클라우드는? (lightsail / ec2)",
                "ec2면 SSM 에이전트의 sudo 규칙을 비활성화하고 SSH를 WireGuard 주소에서만 받습니다. lightsail은 비상 접속(브라우저 SSH)을 남깁니다.",
                "서버를 이동할 때만 변경됩니다. 수정한 뒤 ./kasl ops install server-tools " + alias + "를 실행합니다.", ""));
        String device = ServersConf.needsEdge(site);
        if (device != null) {
            String name = device.equals("PROXY") ? "자체 프록시" : "자체 외부 접속 장비";
            questions.add(new Question("EDGE_LISTEN", name + "가 닿을 이 서버의 주소:포트를 입력하세요 (예: 192.0.2.5:8443)",
                    "site.conf가 " + device + "=external이라 " + name + "가 이 서버의 그 포트로 연결합니다. 방화벽이 그 포트를 엽니다."
                            + " 서버의 server.conf에 기재하는 " + device + "_LISTEN과 같은 값입니다.",
                    "이 파일과 서버의 server.conf를 함께 수정한 뒤 ./kasl ops install server-tools " + alias + "를 실행합니다.", ""));
            questions.add(new Question("EDGE_TRUSTED", name + "의 주소나 대역을 쉼표로 나눠 입력하세요 (예: 192.0.2.10,192.0.2.16/28)",
                    "이 목록 밖에서 온 연결은 방화벽이 차단합니다. 넓게 입력하면 그 안의 누구나 방문자 IP를 지어낼 수 있으니 장비의 주소만 입력합니다."
                            + " 서버의 server.conf에 기재하는 " + device + "_TRUSTED와 같은 값입니다.",
                    "이 파일과 서버의 server.conf를 함께 수정한 뒤 ./kasl ops install server-tools " + alias + "를 실행합니다.", ""));
        }
        for (Question question : questions) {
            if (values.containsKey(question.key())) {
                continue;
            }
            out.println();
            out.println(question.prompt());
            out.println(GuideText.fold("  왜 묻나요? " + question.why()));
            out.println(GuideText.fold("  나중에 변경할 수 있나요? " + question.later()));
            if (!question.fallback()
                    .isEmpty()) {
                out.println("  시작 스크립트에 입력한 값: " + question.fallback() + " (엔터를 누르면 이 값을 사용합니다)");
            }
            while (true) {
                out.print("> ");
                out.flush();
                String answer = Confirm.readAnswer(stdin);
                if (answer == null) {
                    throw die("입력이 끝났습니다. 서버 파일을 만들지 않았습니다");
                }
                String value = answer.isEmpty() ? question.fallback() : answer;
                String problem = problem(question.key(), value, values, site);
                if (problem == null) {
                    values.put(question.key(), value);
                    break;
                }
                out.println("  " + problem);
            }
        }
    }

    /** 답 하나의 문제(없으면 null). 필수 값이 비었거나 그 이름에 대한 검사 문제. */
    private static @Nullable String problem(String key, String value, Map<String, String> values,
            Map<String, String> site) {
        if (value.isEmpty() && (ServersConf.REQUIRED.contains(key) || key.startsWith("EDGE_"))) {
            return "값을 입력하세요";
        }
        Map<String, String> trial = new LinkedHashMap<>(values);
        trial.put(key, value);
        return ServersConf.checkValues(trial, site)
                .problems()
                .stream()
                .filter(text -> text.contains(key) && !text.startsWith(key + "가 없습니다"))
                .findFirst()
                .orElse(null);
    }

    /** 서버의 기록을 받아 만든다. */
    private static int fromServer(Context context, Args args, Map<String, String> site, InputStream stdin,
            boolean terminal, Function<List<String>, ProcResult> remote, Path home, Os os) {
        String from = args.from();
        if (from == null) {
            throw DevToolException.usage(USAGE);
        }
        Matcher matcher = FROM.matcher(from);
        if (!matcher.matches()) {
            throw die("--from-server는 <자기 계정>@<주소> 모양이어야 합니다(-로 시작하지 않음). 운영자마다 계정이 따로라 자기 계정을 함께 입력합니다: "
                    + from);
        }
        String user = matcher.group(1);
        String host = matcher.group(2);
        String siteCode = ServersConf.get(site, "SITE");
        PrintStream out = context.out();
        out.println(new GuideText().line("서버의 기록을 받습니다: " + user + "@" + host)
                .blank()
                .text("처음 접속하는 서버면 ssh가 호스트 키 지문을 묻습니다.")
                .text("서버를 설치한 사람이 기록해 둔 지문(server-setup이 끝에 출력한 값)과 같을 때만 yes를 입력하세요.")
                .text("이 확인만이 가짜 서버로 비밀 값을 보내는 것을 차단합니다.")
                .blank());
        out.flush();
        ServerInfo info;
        try (SshTarget target = SshTarget.open(host, user, args.sshPort(), os, home, context.err())) {
            info = ServerInfo.from(remote.apply(target.command(ServerInfo.command(siteCode))));
        }
        if (!info.setupPresent()) {
            throw die("이 서버에 서버 도구의 기록(/etc/kasl/setup.conf)이 없습니다(서버 도구를 설치하기 전이거나 사이트 " + siteCode
                    + "의 서버가 아닙니다). 새 서버라면 ./kasl ops add server <별칭>으로 만들고 ./kasl ops install server-tools <별칭>으로 설치하세요");
        }
        String recordedSite = info.setupValue("SITE");
        if (!recordedSite.equals(siteCode)) {
            throw die("이 서버는 사이트 " + recordedSite + "(으)로 설치되었습니다. 이 저장소의 사이트는 " + siteCode + "입니다. 서버 파일을 만들지 않았습니다."
                    + " 주소가 맞는지 확인하세요");
        }
        String alias = info.setupValue("NAME");
        if (!ServersConf.ALIAS.matcher(alias)
                .matches()) {
            throw die("서버의 기록에 별칭(NAME)이 없거나 모양이 틀렸습니다: " + (alias.isEmpty() ? "(없음)" : alias)
                    + ". ./kasl ops add server <별칭>으로 만든 뒤 ./kasl ops install server-tools <별칭>으로 서버에 기록하세요");
        }
        if (args.alias() != null && !args.alias()
                .equals(alias)) {
            throw die("이 서버의 별칭은 " + alias + "입니다(" + args.alias() + "로 불렀습니다). 별칭은 서버의 기록을 따릅니다: 별칭 없이 다시 실행하세요");
        }
        Map<String, String> values = new LinkedHashMap<>();
        values.put("PRODUCTION", info.setupValue("PRODUCTION"));
        String wg = info.setupValue("WG_ADDRESS");
        values.put("SSH_HOST", host.equals(wg) ? "" : host);
        values.put("SSH_USER", user);
        values.put("SSH_PORT", args.sshPort() == 22 ? "" : Integer.toString(args.sshPort()));
        Map<String, String> recorded = info.serverFileValues();
        recorded.remove("PRODUCTION");
        values.putAll(recorded);
        ServersConf.Checked checked = ServersConf.checkValues(values, site);
        if (!checked.problems()
                .isEmpty()) {
            throw die("서버의 기록이 이 저장소의 설정과 맞지 않아 서버 파일을 만들지 않았습니다:\n  [문제] "
                    + String.join("\n  [문제] ", checked.problems())
                    + "\n  site.conf가 변경되었다면 ./kasl ops add server " + alias
                    + "로 묻고 답해 만든 뒤 ./kasl ops install server-tools " + alias
                    + "로 서버에 적용하세요");
        }
        Path root = context.root();
        Path file = ServersConf.file(root, alias);
        if (Files.exists(file)) {
            ServersConf.Checked existing = ServersConf.check(alias, ServersConf.read(file), site);
            List<String> changes = new ArrayList<>();
            for (String key : ServersConf.KEYS) {
                String before = ServersConf.get(existing.values(), key);
                String after = ServersConf.get(values, key);
                if (!before.equals(after)) {
                    changes.add(String.format("  %-13s %s → %s", key, before.isEmpty() ? "(비어 있음)" : before,
                            after.isEmpty() ? "(비어 있음)" : after));
                }
            }
            if (changes.isEmpty()) {
                out.println(ServersConf.display(alias) + "가 서버의 기록과 같습니다. 변경하지 않았습니다");
                return Exit.OK;
            }
            out.println(ServersConf.display(alias) + "의 다음 값을 서버의 기록으로 변경합니다:");
            changes.forEach(out::println);
            if (!args.yes()) {
                Confirm.ask(context, stdin, terminal, "오류: ");
            }
        }
        ServersConf.write(root, alias, values);
        checked.notices()
                .forEach(notice -> out.println("[알림] " + notice));
        out.println(new GuideText().line("서버의 기록으로 서버 파일을 만들었습니다.")
                .blank()
                .item("서버", alias + " (" + ("yes".equals(values.get("PRODUCTION")) ? "운영 서버" : "운영 아님") + ")")
                .item("서버 파일", ServersConf.display(alias))
                .item("배포하기", "./kasl ops deploy " + alias + " <이미지>"));
        return Exit.OK;
    }

    static DevToolException die(String message) {
        return DevToolException.fail("오류: " + message);
    }
}
