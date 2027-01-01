package dev.isaacwell.kasl.infra.servertools;

import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Confirm;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.KaslVersion;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.infra.servers.ProductionConfirm;
import dev.isaacwell.kasl.infra.servers.ServerInfo;
import dev.isaacwell.kasl.infra.servers.ServerOs;
import dev.isaacwell.kasl.infra.servers.ServersConf;
import dev.isaacwell.kasl.infra.servers.SshTarget;
import dev.isaacwell.kasl.infra.site.SiteConf;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 서버 도구 번들을 서버에 올리고 본 설정({@code server-setup})을 실행한다. 사이트가 정한 KASL 버전과 같은 번들을 쓴다: 사이트 Gradle 플러그인의
 * {@code installKaslDev}가 {@code dev.isaacwell.kasl:kasl-infra-server:<kaslVersion>}을 받아 {@code build/kasl-dev/share/}에
 * 둔다.
 *
 * <pre>
 *   ./kasl ops install server-tools &lt;서버 별칭&gt; [--bundle &lt;번들 파일&gt;] [--yes]
 *   예: ./kasl ops install server-tools prod
 * </pre>
 *
 * <ol>
 * <li>서버 파일({@code deploy/servers/<별칭>.conf})과 {@code site.conf}로 {@code server-setup}의 인자를 만든다({@link SetupArgs}). 사람이
 * 인자를 적지 않는다.
 * <li>{@code ssh … cat /etc/kasl/setup.conf}: 서버의 운영체제가 지원하는 버전({@link ServerOs})인지 확인하고, 서버의 지금 기록을 읽어 이번 값과 비교한다. 다른
 * 사이트로 설치된 서버면 멈춘다. 원본 규칙(설치 때 넘기는 값은 이 PC의 서버 파일, 그 밖에는 서버의 기록)에 따라, 다른 값이 있으면 방향을 고르게 한다: 다른 운영자가 서버를 바꿨으면
 * {@code ops add server --from-server}로 서버의 값을 받고, 이 파일의 값으로 서버를 바꾸려면 바꿀 이름을 입력한다. 이때는 {@code --yes}를 받지 않는다.
 * <li>확인: 운영 서버는 별칭 입력({@link ProductionConfirm}), 아니면 {@code [y/N]}.
 * <li>{@code ssh … 'rm -rf kasl-infra-server && tar -xzf -'} &lt; 번들: 접속한 운영자의 홈 폴더에 푼다(scp와 tar를 한 번에)
 * <li>{@code ssh -t … 'sudo kasl-infra-server/server/server-setup <인자…>'}: sudo가 비밀번호를 묻는다. 사람이 답한다
 * </ol>
 *
 * <ul>
 * <li>한 명령 안의 접속(세 번)은 연결 하나를 함께 쓴다(리눅스·macOS, {@link SshTarget}). 보안 키를 한 번 터치한다.
 * <li>{@code --bundle}: 다른 번들을 쓸 때(KASL 저장소에서 막 만든 번들 {@code <KASL 저장소>/build/kasl-infra-server.tar.gz} 등).
 * <li>서버 명령은 kasl 사용자의 도구가 아니라 root의 본 설정이라 {@code sudo -u kasl -H /opt/kasl/tools/} 규칙 밖이다. 비밀번호 없는 sudo 규칙을 쓰지 않고,
 * env나 KASL_INVOKER를 넘기지 않는다. 기록 읽기는 0644 파일이라 sudo가 필요 없다(서버 도구를 설치하기 전에도 된다).
 * <li>종료 코드: 0 성공, 1 오류({@code 오류: …}), 2 사용법. 번들 보내기·server-setup이 실패하면 그 종료 코드(ssh 접속 실패는 255).
 * </ul>
 */
public final class ServerToolsCommand implements Command {

    /** 사이트의 실행 스크립트가 설치한 번들의 자리(루트에 대해). */
    static final String SITE_BUNDLE = "build/kasl-dev/share/kasl-infra-server.tar.gz";

    /** 서버의 기록과 운영체제를 한 번의 접속으로 읽는다. */
    static final String READ_COMMAND = ServerInfo.SETUP_CONF_COMMAND + "; " + ServerOs.COMMAND;

    /** 서버 명령을 부르는 쪽. 테스트가 가짜 ssh로 바꿔 끼운다. 명령줄은 {@link SshTarget}이 만든 것이다. */
    interface Remote {

        /** 표준 출력을 모은다. */
        ProcResult capture(List<String> command);

        /** 파일을 표준 입력으로 보낸다. 종료 코드를 돌려준다. */
        int send(List<String> command, Path stdinFile);

        /** 사람이 답하는 명령. 종료 코드를 돌려준다. */
        int interactive(List<String> command);
    }

    /** 실제 ssh. */
    static final Remote SSH = new Remote() {

        @Override
        public ProcResult capture(List<String> command) {
            return Proc.of(command)
                    .capture()
                    .run();
        }

        @Override
        public int send(List<String> command, Path stdinFile) {
            return Proc.of(command)
                    .stdinFile(stdinFile)
                    .run()
                    .exitCode();
        }

        @Override
        public int interactive(List<String> command) {
            return Proc.of(command)
                    .stdinInherit()
                    .run()
                    .exitCode();
        }
    };

    @Override
    public String name() {
        return "ops install server-tools";
    }

    @Override
    public String summary() {
        return "서버 도구를 서버에 보내고 server-setup을 실행합니다(운영자 PC)";
    }

    @Override
    public String usage() {
        return InstallArgs.USAGE;
    }

    @Override
    public Section section() {
        return Section.OPS;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.SITE);
    }

    @Override
    public int run(Context context, List<String> args) {
        InstallArgs install = InstallArgs.parse(args);
        Path root = context.root();
        Map<String, String> site = SiteConf.load(root);
        ServersConf.Server server = ServersConf.require(root, install.alias(), site);
        if (!Tools.has("ssh")) {
            throw InstallArgs.die("ssh 명령이 없습니다");
        }
        try (SshTarget ssh = SshTarget.open(server, Os.current(), Path.of(System.getProperty("user.home")),
                context.err())) {
            return run(context, install, site, server, new FileInputStream(FileDescriptor.in), Confirm.isTerminal(),
                    SSH,
                    ssh);
        }
    }

    static int run(Context context, InstallArgs install, Map<String, String> site, ServersConf.Server server,
            InputStream stdin, boolean terminal, Remote remote, SshTarget ssh) {
        Path bundle = install.bundlePath(context.cwd(), defaultBundle(context.workspace()));
        if (!Files.isRegularFile(bundle)) {
            throw InstallArgs.die("서버 도구 번들이 없습니다: " + bundle + " (" + bundleHint() + ")");
        }
        String version = BundleVersion.read(bundle);
        if (version == null) {
            throw InstallArgs.die("서버 도구 번들이 아닙니다(" + BundleVersion.ENTRY + "가 없습니다): " + bundle);
        }
        List<String> setupArgs = SetupArgs.of(site, server);
        String siteCode = site.getOrDefault("SITE", "");

        // 서버의 운영체제와 지금 기록: 지원하지 않는 운영체제면 번들을 보내기 전에 멈춘다. 다른 사이트의 서버면 멈추고, 이번 값과 다른 것을 보인다
        ProcResult read = remote.capture(ssh.command(READ_COMMAND));
        ServerInfo.requireConnected(read);
        ServerOs.parse(read.out())
                .requireSupported(server.display());
        ServerInfo recorded = ServerInfo.parseSetupConf(read.out());
        if (recorded.setupPresent() && !recorded.setupValue("SITE")
                .equals(siteCode)) {
            throw InstallArgs.die(
                    "이 서버(" + server.display() + ")는 사이트 " + recorded.setupValue("SITE") + "(으)로 설치되었습니다. 이 저장소의 사이트는 "
                            + siteCode + "입니다. " + ServersConf.display(server.alias()) + "의 SSH_HOST가 맞는지 확인하세요");
        }
        List<String> changes = new ArrayList<>();
        if (recorded.setupPresent()) {
            SetupArgs.expectedRecord(site, server)
                    .forEach((key, value) -> {
                        String now = recorded.setupValue(key);
                        if (!now.equals(value)) {
                            changes.add(key);
                        }
                    });
        }

        PrintStream out = context.out();
        String domain = site.getOrDefault("SITE_DOMAIN", "");
        summary(server, domain, bundle, version, setupArgs).forEach(out::println);
        // 서버의 기록이 다른 별칭이면 주소를 잘못 적었을 수 있다: 표와 따로 먼저 보인다
        String recordedName = recorded.setupValue("NAME");
        if (recorded.setupPresent() && !recordedName.isEmpty() && !recordedName.equals(server.alias())) {
            out.println(new GuideText().blank()
                    .line("주의: 이 서버는 다른 별칭으로 설치된 서버입니다. 주소가 맞는지 확인하세요.")
                    .item("서버에 기록된 별칭", recordedName)
                    .item("이번에 부른 별칭", server.alias())
                    .item("확인할 값", "SSH_HOST (" + ServersConf.display(server.alias()) + ")")
                    .blank());
        }
        // 서버의 기록이 운영 서버면 PC의 파일과 상관없이 운영 서버로 확인한다(입력할 별칭은 서버에 기록된 것)
        boolean recordedProduction = recorded.setupPresent() && recorded.setupValue("PRODUCTION")
                .equals("yes");
        if (!recorded.setupPresent()) {
            out.println("\n서버에 기록이 없습니다. 처음 설치합니다(기록: " + server.kind() + ").");
        } else if (changes.isEmpty()) {
            out.println("\n서버의 기록과 같습니다. 서버 도구만 교체합니다.");
        } else {
            Map<String, String> expected = SetupArgs.expectedRecord(site, server);
            out.println("\n서버의 기록과 이 PC의 서버 파일(" + ServersConf.display(server.alias()) + ")이 다릅니다:");
            for (String key : changes) {
                out.println(String.format("  %-18s 서버 %s / 이 파일 %s", key, shown(recorded.setupValue(key)),
                        shown(String.valueOf(expected.get(key)))));
            }
            out.println(new GuideText().blank()
                    .text("다른 운영자가 서버를 변경했다면 서버의 값을 받으세요.")
                    .command("./kasl ops add server --from-server " + server.display())
                    .text("이 파일의 값으로 서버를 변경하려면 변경할 이름을 모두 입력하세요.")
                    .command(String.join(" ", changes))
                    .blank());
            if (install.yes()) {
                throw InstallArgs.die("서버의 기록과 다른 값이 있어 --yes로 진행하지 않습니다. --yes 없이 실행해 변경할 이름을 입력하세요");
            }
            if (terminal) {
                context.err()
                        .print("변경할 이름: ");
                context.err()
                        .flush();
            }
            String answer = Confirm.readAnswer(stdin);
            if (answer == null) {
                throw DevToolException.fail("");
            }
            Set<String> typed = new TreeSet<>(Arrays.asList(answer.split("[\\s,]+")));
            typed.remove("");
            if (!typed.equals(new TreeSet<>(changes))) {
                throw InstallArgs.die("입력한 이름(" + String.join(" ", typed) + ")이 다른 값의 이름(" + String.join(" ", changes)
                        + ")과 같지 않습니다. 그만둡니다");
            }
        }
        boolean production = server.production() || recordedProduction;
        boolean confirmedByNames = !changes.isEmpty() && !production;
        if (!confirmedByNames) {
            String alias = recordedProduction && !recordedName.isEmpty() ? recordedName : server.alias();
            ProductionConfirm.confirm(context, alias, production, siteCode, domain, "서버 도구를 설치합니다.", install.yes(),
                    stdin, terminal);
        }

        out.println("서버 도구 번들을 서버에 보내 압축을 풉니다…");
        out.flush();
        int sent = remote.send(ssh.command(InstallArgs.EXTRACT), bundle);
        if (sent != Exit.OK) {
            // ssh·tar가 이미 까닭을 찍었다
            throw new DevToolException(sent, "오류: 서버 도구 번들을 보내지 못했습니다(ssh 종료 코드 " + sent + ")");
        }
        out.println("서버에서 server-setup을 실행합니다(sudo 비밀번호를 묻습니다)…");
        out.flush();
        return remote.interactive(ssh.interactive(setupCommand(setupArgs)));
    }

    /** 서버에서 본 설정을 실행하는 명령({@code ssh -t}: sudo가 비밀번호를 묻는다). */
    static String setupCommand(List<String> setupArgs) {
        return "sudo kasl-infra-server/server/server-setup " + String.join(" ", setupArgs);
    }

    /** 확인 전에 찍는 요약. */
    static List<String> summary(ServersConf.Server server, String domain, Path bundle, String versionText,
            List<String> setupArgs) {
        return new GuideText().line("서버 도구를 설치합니다.")
                .blank()
                .item("서버", server.alias() + " (" + server.display() + ", " + server.kind() + ")")
                .item("도메인", domain)
                .item("번들", bundle.toString())
                .item("번들의 버전", String.join(", ", versionText.strip()
                        .split("\n")))
                .item("이 도구의 버전", KaslVersion.current())
                .blank()
                .line("서버에서 실행할 명령")
                .command(InstallArgs.EXTRACT)
                .command(setupCommand(setupArgs))
                .blank()
                .text("server-setup은 서버의 OS 설정을 변경합니다. 같은 값으로 다시 실행해도 결과가 같습니다.")
                .text("root 작업까지 하는 운영자만 실행할 수 있습니다(sudo 비밀번호를 묻습니다). 서비스 작업 운영자라면 그 운영자에게 맡기세요.")
                .text("OTP 방식의 운영자가 처음 설치하면 OTP 등록 화면이 표시됩니다. 휴대폰의 인증 앱을 준비하세요.")
                .blank()
                .toString()
                .lines()
                .toList();
    }

    private static String shown(String value) {
        return value.isEmpty() ? "(비어 있음)" : value;
    }

    static Path defaultBundle(Workspace workspace) {
        return workspace.root()
                .resolve(SITE_BUNDLE);
    }

    static String bundleHint() {
        return "./kasl이 Gradle의 installKaslDev로 kaslVersion과 같은 버전을 받아 둡니다. 실행 스크립트(./kasl)로 실행하세요";
    }
}
