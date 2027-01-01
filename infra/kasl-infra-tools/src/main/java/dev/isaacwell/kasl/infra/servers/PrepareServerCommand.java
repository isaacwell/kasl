package dev.isaacwell.kasl.infra.servers;

import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Confirm;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.infra.servertools.ServerBundle;
import dev.isaacwell.kasl.infra.site.SiteConf;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 새 서버를 만들 때 클라우드에 넣는 시작 스크립트를 만든다. 값을 묻고 서버와 같은 규칙으로 검사한 뒤, 같은 버전의 서버 도구 번들에 든 원본을 채운다({@link StartScript}).
 *
 * <pre>
 *   ./kasl ops prepare server &lt;별칭&gt;                            묻고 답해 만든다
 *   ./kasl ops prepare server &lt;별칭&gt; --set 이름=값 … [--yes]        주어진 값으로 만든다. --yes면 묻지 않는다
 * </pre>
 *
 * <ul>
 * <li>비밀 값은 묻지 않고 파일에도 적지 않는다. WireGuard 개인 키로 보이는 값은 확인을 받고, {@code --yes}면 {@code --wg-key-checked}가 있어야 받는다.
 * <li>접속 방식(보안 키, 일반 키와 OTP)을 먼저 묻고 그 방식의 키만 받는다. 스크립트에는 키만 적는다(키의 종류가 방식이다). {@code --set}으로 키를 주면 묻지 않는다.
 * <li>포트는 묻지 않는다. 바꿀 때만 {@code --set WG_PORT=…}를 준다.
 * <li>종료 코드: 0 만듦, 1 오류, 2 사용법.
 * </ul>
 */
public final class PrepareServerCommand implements Command {

    static final String USAGE = "사용법: ./kasl ops prepare server <별칭> [--set 이름=값 …] [--yes [--wg-key-checked]]";

    @Override
    public String name() {
        return "ops prepare server";
    }

    @Override
    public String summary() {
        return "새 서버를 만들 때 클라우드에 입력할 시작 스크립트를 만듭니다";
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
     *            서버 별칭
     * @param set
     *            {@code --set}으로 준 값
     * @param yes
     *            {@code --yes}
     * @param wgKeyChecked
     *            {@code --wg-key-checked}: 개인 키로 보이는 값이 공개 키인 것을 사람이 확인했다
     */
    record Args(String alias, Map<String, String> set, boolean yes, boolean wgKeyChecked) {

        static Args parse(List<String> args) {
            String alias = null;
            Map<String, String> set = new LinkedHashMap<>();
            boolean yes = false;
            boolean checked = false;
            for (int i = 0; i < args.size(); i++) {
                String arg = args.get(i);
                switch (arg) {
                    case "--set" -> {
                        i++;
                        String pair = i < args.size() ? args.get(i) : "";
                        int eq = pair.indexOf('=');
                        String key = eq > 0 ? pair.substring(0, eq) : "";
                        if (!StartScript.KEYS.contains(key)) {
                            throw AddServerCommand.die("--set의 이름을 모릅니다: " + (key.isEmpty() ? "(없음)" : key)
                                    + " (사용할 수 있는 이름: " + String.join(", ", StartScript.KEYS) + ")");
                        }
                        set.put(key, pair.substring(eq + 1)
                                .strip());
                    }
                    case "--yes" -> yes = true;
                    case "--wg-key-checked" -> checked = true;
                    default -> {
                        if (arg.startsWith("-") || alias != null) {
                            throw new DevToolException(Exit.USAGE, "모르는 인자: " + arg + "\n" + USAGE);
                        }
                        alias = arg;
                    }
                }
            }
            if (alias == null) {
                throw DevToolException.usage(USAGE);
            }
            if (!ServersConf.ALIAS.matcher(alias)
                    .matches()) {
                throw AddServerCommand.die("별칭은 영문 소문자로 시작하고 소문자·숫자·-로 20자까지입니다(예: prod, dev, staging-2): " + alias);
            }
            return new Args(alias, Map.copyOf(set), yes, checked);
        }
    }

    @Override
    public int run(Context context, List<String> args) {
        return run(context, Args.parse(args), new FileInputStream(FileDescriptor.in));
    }

    static int run(Context context, Args args, InputStream stdin) {
        Path root = context.root();
        Map<String, String> site = SiteConf.load(root);
        String alias = args.alias();
        Path file = StartScript.file(root, alias);
        if (Files.exists(file)) {
            throw AddServerCommand.die(StartScript.display(alias) + "가 이미 있습니다. 값을 변경해 다시 만들려면 그 파일을 삭제하고 다시 실행하세요");
        }
        // 질문에 답한 뒤에야 번들이 없다고 알리지 않게 먼저 읽는다
        String original = ServerBundle.require(context.workspace(), StartScript.ENTRY);
        Map<Integer, String> others = StartScript.otherNumbers(root, site, alias);
        Map<String, String> values = new LinkedHashMap<>(args.set());
        PrintStream out = context.out();
        boolean keyChecked = args.wgKeyChecked();
        if (!args.yes()) {
            for (Question question : questions(others)) {
                if (question.key()
                        .equals(StartScript.SSH_KEY) && !values.containsKey(StartScript.SSH_KEY)) {
                    StartScript.Login login = askLogin(out, stdin);
                    values.put(StartScript.SSH_KEY, askKey(out, stdin, login, others));
                }
                if (!values.containsKey(question.key())) {
                    values.put(question.key(), ask(out, stdin, question, others));
                }
            }
        }
        values.putIfAbsent(StartScript.PORT, Integer.toString(ServersConf.DEFAULT_WG_PORT));
        List<String> problems = new ArrayList<>();
        for (String key : StartScript.KEYS) {
            String problem = problem(key, ServersConf.get(values, key), others);
            if (problem != null) {
                problems.add(problem);
            }
        }
        if (!problems.isEmpty()) {
            throw AddServerCommand.die(
                    "시작 스크립트를 만들지 않았습니다. 값에 문제가 있습니다:\n  [문제] " + String.join("\n  [문제] ", problems));
        }
        if (!keyChecked && StartScript.looksLikePrivateKey(ServersConf.get(values, StartScript.WG_KEY))) {
            confirmPublicKey(out, stdin, args.yes());
        }
        write(file, StartScript.fill(original, values));
        out.println(done(alias, values));
        return Exit.OK;
    }

    private static GuideText done(String alias, Map<String, String> values) {
        String port = ServersConf.get(values, StartScript.PORT);
        String number = ServersConf.get(values, StartScript.NUMBER);
        boolean otp = StartScript.Login.of(ServersConf.get(values, StartScript.SSH_KEY)) == StartScript.Login.OTP;
        return new GuideText().line("시작 스크립트를 만들었습니다.")
                .blank()
                .item("시작 스크립트", StartScript.display(alias))
                .item("서버 주소", "10.88." + number + ".1 (WireGuard)")
                .item("이 PC의 주소", "10.88." + number + ".2 (WireGuard)")
                .item("허용할 포트", "UDP " + port + " (클라우드의 방화벽)")
                .blank()
                .line("이어서 할 일")
                .text("1. 클라우드에서 Ubuntu 26.04(x86_64) 서버를 만들 때 이 파일의 내용을 모두 시작 스크립트(user data)에 입력합니다."
                        + " 26.04를 선택할 수 없으면 24.04로 만들고 서버 도구를 설치하기 전에 26.04로 업그레이드합니다.")
                .text("2. 서버의 WireGuard 공개 키를 이 PC에 등록하고 접속되는지 확인합니다."
                        + (otp
                                ? " OTP는 서버 도구를 처음 설치할 때 등록합니다. 휴대폰에 인증 앱을 설치해 두세요."
                                : "")
                        + " 이 PC에 SSH 키가 여러 개여서 Too many authentication failures가 표시되면 ~/.ssh/config에 다음을 추가합니다.")
                .command("Host 10.88." + number + ".1")
                .command("    IdentityFile ~/.ssh/" + (otp ? "id_ed25519" : "id_ed25519_sk"))
                .command("    IdentitiesOnly yes")
                .text("3. 서버 파일을 만듭니다. 여기서 답한 서버 번호, 계정, 포트를 이어서 사용합니다.")
                .command("./kasl ops add server " + alias);
    }

    /** 질문 하나. */
    private record Question(String key, String prompt, String why, String later) {
    }

    private static List<Question> questions(Map<Integer, String> others) {
        return List.of(
                new Question(StartScript.OPERATOR, "이 서버에서 사용할 자기 계정 이름을 입력하세요 (예: kim)",
                        "서버를 만드는 사람이 첫 운영자가 되고 root 작업까지 하는 권한을 받습니다. 접속기록에 이 이름이 남으므로 admin처럼 여러 사람이 함께 사용하는"
                                + " 이름은 받지 않습니다. 실제 이름은 여기에 입력하지 않습니다.",
                        "서버에서 새 계정을 추가하고 이 계정을 제외합니다(sudo server-operators)."),
                sshKeyQuestion(StartScript.Login.SECURITY_KEY),
                new Question(StartScript.WG_KEY, "이 PC의 WireGuard 공개 키를 입력하세요 (44자)",
                        "SSH는 WireGuard로 연결한 PC에서만 접속할 수 있습니다. WireGuard 앱의 \"공개 키\" 항목에 표시되는 값이나 wg pubkey가 출력한 값입니다."
                                + " wg genkey가 만든 값과 설정 파일의 PrivateKey는 개인 키이므로 입력하지 않습니다.",
                        "서버에서 sudo server-operators key add로 새 키를 추가하고 옛 키를 제외합니다."),
                new Question(StartScript.NUMBER, "서버 번호를 입력하세요 (0~255)",
                        "WireGuard 주소 10.88.<서버 번호>.1에 사용합니다. 이 PC가 여러 서버에 함께 연결하므로 서버마다 달라야 합니다. 운영 문서의 서버 목록에서 비어"
                                + " 있는 번호를 선택하세요. " + StartScript.describe(others),
                        "번호를 변경하려면 서버의 WireGuard 설정도 함께 변경해야 합니다(운영자 설명서 \"서버 준비\")."));
    }

    private static Question sshKeyQuestion(StartScript.Login login) {
        boolean otp = login == StartScript.Login.OTP;
        return new Question(StartScript.SSH_KEY, "자기 SSH 공개 키를 한 줄로 붙여 넣으세요 (" + login.keyType() + " AAAA…)",
                "이 키를 등록한 PC에서만 서버에 접속할 수 있습니다. 이름이 .pub로 끝나는 파일의 내용입니다(예: ~/.ssh/"
                        + (otp ? "id_ed25519.pub" : "id_ed25519_sk.pub") + "). 개인 키는 입력하지 않습니다.",
                "서버에서 sudo server-operators key add로 새 키를 추가하고 옛 키를 제외합니다.");
    }

    /** 접속 방식을 묻는다. 그냥 엔터면 보안 키다. */
    private static StartScript.Login askLogin(PrintStream out, InputStream stdin) {
        out.println();
        out.println("서버의 접속 방식을 입력하세요 (security-key / otp. 그냥 엔터를 누르면 security-key)");
        out.println("  security-key(권장): 하드웨어 보안 키로 만든 SSH 키만 사용합니다. 키를 복사할 수 없습니다.");
        out.println("  otp: 일반 SSH 키와 휴대폰 인증 앱의 번호를 함께 사용합니다. 보안 키 제품이 없어도 됩니다.");
        out.println(GuideText.fold("  왜 묻나요? 개인정보를 처리하는 서버에 외부에서 접속할 때는 안전한 인증수단이 필요합니다(「개인정보의 안전성 확보조치 기준」 제6조 제2항)."
                + " OTP는 서버 도구를 처음 설치할 때 등록하고, 여기에는 비밀 값을 입력하지 않습니다."));
        out.println(GuideText.fold("  나중에 변경할 수 있나요? 서버에서 sudo server-operators change <계정> --login으로 변경합니다."));
        while (true) {
            String answer = answer(out, stdin);
            if (answer.isEmpty()) {
                return StartScript.Login.SECURITY_KEY;
            }
            for (StartScript.Login login : StartScript.Login.values()) {
                if (login.id()
                        .equals(answer)) {
                    return login;
                }
            }
            out.println("  security-key 또는 otp를 입력하세요");
        }
    }

    /** 고른 접속 방식의 키를 받을 때까지 묻는다. */
    private static String askKey(PrintStream out, InputStream stdin, StartScript.Login login,
            Map<Integer, String> others) {
        while (true) {
            String key = ask(out, stdin, sshKeyQuestion(login), others);
            if (StartScript.Login.of(key) == login) {
                return key;
            }
            out.println("  선택한 접속 방식(" + login.id() + ")의 키가 아닙니다. " + login.keyType() + "로 시작하는 공개 키를 입력하세요");
        }
    }

    /** 답이 틀리면 까닭을 보이고 다시 묻는다. */
    private static String ask(PrintStream out, InputStream stdin, Question question, Map<Integer, String> others) {
        out.println();
        out.println(question.prompt());
        out.println(GuideText.fold("  왜 묻나요? " + question.why()));
        out.println(GuideText.fold("  나중에 변경할 수 있나요? " + question.later()));
        while (true) {
            String answer = answer(out, stdin);
            String problem = answer.isEmpty() ? "값을 입력하세요" : problem(question.key(), answer, others);
            if (problem == null) {
                return answer;
            }
            out.println("  " + problem);
        }
    }

    private static String answer(PrintStream out, InputStream stdin) {
        out.print("> ");
        out.flush();
        String answer = Confirm.readAnswer(stdin);
        if (answer == null) {
            throw AddServerCommand.die("입력이 끝났습니다. 시작 스크립트를 만들지 않았습니다");
        }
        return answer.strip();
    }

    private static @Nullable String problem(String key, String value, Map<Integer, String> others) {
        String problem = StartScript.problem(key, value);
        if (problem == null && key.equals(StartScript.NUMBER) && others.containsKey(Integer.valueOf(value))) {
            return "SERVER_NUMBER " + value + "은(는) 이 PC에 등록된 서버 " + others.get(Integer.valueOf(value))
                    + "의 번호입니다. 다른 번호를 선택하세요";
        }
        return problem;
    }

    private static void confirmPublicKey(PrintStream out, InputStream stdin, boolean yes) {
        String warning = "입력한 WireGuard 키가 개인 키일 수 있습니다. 개인 키가 갖는 모양이고, 공개 키는 16개 가운데 하나쯤만 이런 모양입니다.";
        if (yes) {
            throw AddServerCommand.die(warning + " 시작 스크립트를 만들지 않았습니다.\n"
                    + "  WireGuard 앱의 \"공개 키\"나 wg pubkey의 출력과 같은지 확인하고, 같으면 --wg-key-checked를 추가해 다시 실행하세요.\n"
                    + "  개인 키였다면 그 키는 버리고 새로 만드세요.");
        }
        out.println();
        out.println(new GuideText().line("입력한 WireGuard 키가 개인 키일 수 있습니다.")
                .text("개인 키가 갖는 모양이고, 공개 키는 16개 가운데 하나쯤만 이런 모양입니다.")
                .text("WireGuard 앱의 \"공개 키\"나 wg pubkey의 출력과 같은지 확인하세요.")
                .text("확인했고 공개 키가 맞으면 yes를, 아니면 엔터를 입력하세요."));
        if (!answer(out, stdin).equals("yes")) {
            throw AddServerCommand.die("시작 스크립트를 만들지 않았습니다. 개인 키였다면 그 키는 버리고 새로 만든 뒤 다시 실행하세요");
        }
    }

    /** 줄바꿈은 원본의 LF 그대로다(Windows에서도 서버의 bash가 읽는다). */
    private static void write(Path file, String text) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, text, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
