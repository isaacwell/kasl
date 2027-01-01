package dev.isaacwell.kasl.infra.secretspush;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.infra.servers.ServerInfo;
import dev.isaacwell.kasl.infra.servers.ServersConf;
import dev.isaacwell.kasl.infra.servers.SshTarget;

/** 운영자 PC의 ops push secrets: 인자 해석, 서버 목록 읽기, 보관소·서버 명령줄. 서버와 보관소에는 닿지 않는다. */
class SecretsPushTest {

    /** 가짜 KeePass 파일. 명령은 이 PC에서 도므로 인자는 이 OS의 경로 표기다(Windows는 역슬래시). */
    private static final String DEMO_KDBX = Path.of("/v/demo.kdbx")
            .toString();

    private static SecretsPushCommand.Args parse(String... args) {
        return SecretsPushCommand.Args.parse(List.of(args));
    }

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("별칭이 없으면 사용법과 종료 코드 2")
        void parse_noAlias_usage() {
            // When, Then
            assertThatThrownBy(() -> parse("--only", "a.b")).isInstanceOfSatisfying(DevToolException.class,
                    e -> assertThat(e.exitCode()).isEqualTo(2))
                    .hasMessage("사용법: ./kasl ops push secrets <서버 별칭> [--keepass <파일>] [--yubikey <슬롯[:시리얼]>]"
                            + " [--key-file <파일>] [--no-yubikey] [--no-key-file] [--group <그룹>] [--only <이름>]…");
        }

        @Test
        @DisplayName("그룹의 기본은 <사이트>/<별칭>(서버마다 값을 따로), --group이 앞서고, --only는 여러 번 받는다")
        void parse_options_readsThem() {
            // When
            SecretsPushCommand.Args args = parse("prod", "--keepass", "k.kdbx", "--only", "a.b", "--group",
                    "Sites/demo", "--only", "c-d", "--yubikey", "2:123", "--key-file", "k.key");

            // Then
            assertThat(args.group("demo")).isEqualTo("Sites/demo");
            assertThat(args.only()).containsExactly("a.b", "c-d");
            assertThat(args.keepass()).isEqualTo("k.kdbx");
            assertThat(args.yubikey()).isEqualTo("2:123");
            assertThat(args.keyFile()).isEqualTo("k.key");
            assertThat(parse("prod").group("demo")).isEqualTo("demo/prod");
        }

        @Test
        @DisplayName("모르는 인자와 값이 빠진 선택 인자는 종료 코드 1")
        void parse_badOptions_fail() {
            // When, Then
            assertThatThrownBy(() -> parse("t", "--bogus")).hasMessage("오류: 모르는 인자: --bogus")
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(1));
            assertThatThrownBy(() -> parse("t", "--only")).isInstanceOfSatisfying(DevToolException.class,
                    e -> assertThat(e.exitCode()).isEqualTo(1));
        }

        @Test
        @DisplayName("YubiKey 슬롯은 1·2나 슬롯:시리얼만 받는다")
        void parse_badYubikey_fails() {
            // When, Then
            assertThatThrownBy(() -> parse("t", "--yubikey", "3")).hasMessageContaining("--yubikey는 슬롯 번호");
            assertThatThrownBy(() -> parse("t", "--yubikey", "2;rm")).isInstanceOf(DevToolException.class);
        }
    }

    @Nested
    @DisplayName("keePass 테스트")
    class KeePassTest {

        private final Path cwd = Path.of("/work");

        @Test
        @DisplayName("인자가 operator.conf보다 앞선다")
        void keePass_argsAndConf_argsWin() {
            // Given
            OperatorConf conf = new OperatorConf(Path.of("/home/a/conf.kdbx"), "1", Path.of("/home/a/conf.key"),
                    List.of());

            // When
            KeePassCli fromArgs = parse("t", "--keepass", "arg.kdbx", "--yubikey", "2", "--key-file", "arg.key")
                    .keePass(conf, cwd, List.of("keepassxc-cli"));
            KeePassCli fromConf = parse("t").keePass(conf, cwd, List.of("keepassxc-cli"));

            // Then
            assertThat(fromArgs.database()).isEqualTo(Path.of("/work/arg.kdbx"));
            assertThat(fromArgs.yubikey()).isEqualTo("2");
            assertThat(fromArgs.keyFile()).isEqualTo(Path.of("/work/arg.key"));
            assertThat(fromConf.database()).isEqualTo(Path.of("/home/a/conf.kdbx"));
            assertThat(fromConf.yubikey()).isEqualTo("1");
            assertThat(fromConf.keyFile()).isEqualTo(Path.of("/home/a/conf.key"));
        }

        @Test
        @DisplayName("--no-yubikey·--no-key-file은 이번만 설정의 슬롯·키 파일을 쓰지 않고, 같은 것을 주는 인자와 함께 쓸 수 없다")
        void keePass_noOptions_skipConf() {
            // Given
            OperatorConf conf = new OperatorConf(Path.of("/home/a/conf.kdbx"), "1", Path.of("/home/a/conf.key"),
                    List.of());

            // When
            KeePassCli cli = parse("t", "--no-yubikey", "--no-key-file").keePass(conf, cwd, List.of("keepassxc-cli"));

            // Then
            assertThat(cli.yubikey()).isNull();
            assertThat(cli.keyFile()).isNull();
            assertThatThrownBy(() -> parse("t", "--no-yubikey", "--yubikey", "2"))
                    .hasMessage("오류: --yubikey와 --no-yubikey를 함께 사용할 수 없습니다");
            assertThatThrownBy(() -> parse("t", "--key-file", "k", "--no-key-file"))
                    .hasMessage("오류: --key-file과 --no-key-file을 함께 사용할 수 없습니다");
        }

        @Test
        @DisplayName("보관소 파일이 인자에도 설정에도 없으면 operator.conf 견본을 보이고 멈춘다")
        void keePass_noDatabase_showsSample() {
            // When, Then
            assertThatThrownBy(() -> parse("t").keePass(OperatorConf.empty(), cwd, List.of("keepassxc-cli")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(1))
                    .hasMessageContaining("~/.kasl/operator.conf")
                    .hasMessageContaining("KEEPASS_FILE=~/vaults/site.kdbx")
                    .hasMessageContaining("KEEPASS_YUBIKEY=");
        }
    }

    @Nested
    @DisplayName("showCommand 테스트")
    class ShowCommandTest {

        @Test
        @DisplayName("보관소는 Password 칸만 표준 출력으로, 서버는 kasl 사용자로 kasl-secret을 부른다")
        void commands_vaultAndServer_buildsExactCommands() {
            // Given
            SecretsPushCommand.Args args = parse("prod");
            KeePassCli keePass = new KeePassCli(List.of("keepassxc-cli"), Path.of("/v/k.kdbx"), null, null);

            // When, Then
            assertThat(keePass.show("demo/prod/tunnel.token")).containsExactly("keepassxc-cli", "show",
                    "--show-protected", "--attributes", "Password", Path.of("/v/k.kdbx")
                            .toString(),
                    "demo/prod/tunnel.token");
            assertThat(SecretsPushCommand.setCommand("demo", "tunnel.token")).isEqualTo(
                    "sudo -u kasl -H /opt/kasl/tools/kasl-secret set demo tunnel.token");
            assertThat(SecretsPushCommand.listCommand("demo")).isEqualTo(
                    "sudo -u kasl -H /opt/kasl/tools/kasl-secret list demo --site-conf");
            assertThat(args.group("demo")).isEqualTo("demo/prod");
        }
    }

    @Nested
    @DisplayName("listCommand 테스트")
    class ListCommandTest {

        /** 서버 명령은 kasl 사용자로 /opt/kasl/tools/의 도구만 부르고, env로 환경 변수(KASL_INVOKER 등)를 끼워 넣지 않는다. */
        @Test
        @DisplayName("서버에 보내는 모든 명령줄은 sudo -u kasl -H /opt/kasl/tools/로 시작하고 env 낱말과 KASL_INVOKER가 없다")
        void remoteCommands_all_followSudoRule() {
            // Given
            SecretsPushCommand.Args args = parse("prod", "--only", "tunnel.token");

            // When
            List<String> remote = List.of(SecretsPushCommand.listCommand("demo"),
                    SecretsPushCommand.setCommand("demo", args.only()
                            .getFirst()),
                    SecretsPushCommand.setBatchCommand("demo"));

            // Then
            assertThat(remote).allSatisfy(line -> {
                assertThat(line).startsWith("sudo -u kasl -H /opt/kasl/tools/")
                        .doesNotContain("KASL_INVOKER");
                assertThat(line.split(" ")).doesNotContain("env");
            });
        }
    }

    @Nested
    @DisplayName("queryCommand 테스트")
    class QueryCommandTest {

        @Test
        @DisplayName("목록이 필요하면 서버 정보와 목록을 한 접속에서 묻고(둘 다 정해 둔 sudo 규칙 안이다), --only면 서버 정보만 묻는다")
        void queryCommand_listOrNot_joinsInfoAndList() {
            // When, Then
            assertThat(SecretsPushCommand.queryCommand("demo", true)).isEqualTo(
                    "echo SHELL=ran; sudo -u kasl -H /opt/kasl/tools/kasl-deploy info demo </dev/null && sudo -u kasl -H /opt/kasl/tools/kasl-secret list demo --site-conf");
            assertThat(SecretsPushCommand.queryCommand("demo", false)).isEqualTo(
                    "echo SHELL=ran; sudo -u kasl -H /opt/kasl/tools/kasl-deploy info demo");
        }

        @Test
        @DisplayName("한 접속의 출력에서 서버 정보와 없는 이름을 따로 읽는다")
        void queryOutput_infoAndList_parsedSeparately() {
            // Given
            String output = """
                    KASL_VERSION=0.1.0
                    SETUP=present
                    SETUP_SITE=demo
                    SETUP_NAME=prod
                    CURRENT_IMAGE=
                    SITE_CONF_SHA256=
                    있음  a.b  x
                    없음  c.d  y
                    """;

            // When
            ServerInfo info = ServerInfo.parse(output);
            List<String> names = SecretsPushCommand.missingNames(1, output);

            // Then
            assertThat(info.setupValue("NAME")).isEqualTo("prod");
            assertThat(names).containsExactly("c.d");
        }
    }

    @Nested
    @DisplayName("missingNames 테스트")
    class MissingNamesTest {

        @Test
        @DisplayName("kasl-secret list에서 첫 칸이 없음인 줄의 이름만 차례로 뽑는다")
        void missingNames_listOutput_picksMissing() {
            // Given
            String listed = """
                    있음  kasl.db.password    DB 비밀번호
                    없음  tunnel.token    터널 토큰
                      없음\tkasl.mail.password  메일
                    없음
                    """;

            // When
            List<String> names = SecretsPushCommand.missingNames(listed);

            // Then
            assertThat(names).containsExactly("tunnel.token", "kasl.mail.password", "");
        }

        @Test
        @DisplayName("목록 명령이 0·1이 아닌 종료 코드(ssh 접속 실패 255)로 끝나면 넣을 것이 없다고 하지 않고 그 코드로 멈춘다")
        void missingNames_sshFailed_fails() {
            // When, Then
            assertThatThrownBy(() -> SecretsPushCommand.missingNames(255, "")).isInstanceOfSatisfying(
                    DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(255))
                    .hasMessage("오류: 서버의 비밀 값 목록을 읽지 못했습니다(ssh 종료 코드 255). SSH 접속과 서버의 kasl-secret list를 확인하세요");
        }

        @Test
        @DisplayName("종료 코드가 1이어도 있음·없음 줄이 하나도 없으면(sudo 실패 등) 종료 코드 1로 멈춘다")
        void missingNames_noListLines_fails() {
            // When, Then
            assertThatThrownBy(() -> SecretsPushCommand.missingNames(1, "sudo: a password is required\n"))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(1));
        }

        @Test
        @DisplayName("없는 것이 있으면 목록 명령은 1로 끝나고 그 이름을 돌려준다")
        void missingNames_exitOneWithMissing_returnsNames() {
            // When
            List<String> names = SecretsPushCommand.missingNames(1, "있음  a.b  x\n없음  c.d  y\n");

            // Then
            assertThat(names).containsExactly("c.d");
        }

        @Test
        @DisplayName("모두 있으면 목록 명령은 0으로 끝나고 빈 목록이다")
        void missingNames_exitZeroAllPresent_empty() {
            assertThat(SecretsPushCommand.missingNames(0, "있음  a.b  x\n")).isEmpty();
        }

        @Test
        @DisplayName("모두 있거나 출력이 없으면 비어 있다")
        void missingNames_none_empty() {
            // When, Then
            assertThat(SecretsPushCommand.missingNames("")).isEmpty();
            assertThat(SecretsPushCommand.missingNames("있음  a  b\n")).isEmpty();
        }
    }

    @Nested
    @DisplayName("push 테스트")
    class PushTest {

        private static final String INFO = """
                KASL_VERSION=1.4.0
                SHELL=ran
                SETUP=present
                SETUP_SITE=demo
                SETUP_NAME=prod
                SETUP_PRODUCTION=no
                """;

        private static final String HEADER = "\"Group\",\"Title\",\"Username\",\"Password\",\"URL\",\"Notes\",\"TOTP\","
                + "\"Icon\",\"Last Modified\",\"Created\"\n";

        private static String row(String group, String title, String password) {
            return "\"" + group + "\",\"" + title + "\",\"\",\"" + password + "\",\"\",\"\",\"\",\"0\",\"\",\"\"\n";
        }

        private static ServersConf.Server createServer() {
            return ServersConf.server("prod", Map.of("PRODUCTION", "no", "SIZE", "standard", "PROVIDER", "lightsail",
                    "WG_ADDRESS", "10.88.3.1", "SSH_USER", "kim"));
        }

        private static Context createContext(ByteArrayOutputStream out) {
            PrintStream stream = new PrintStream(out, true, StandardCharsets.UTF_8);
            Path root = Path.of("/site");
            return new Context(new Workspace(root, Workspace.Kind.SITE), root, Map.of(), stream, stream,
                    new Cleanups());
        }

        private static KeePassCli createKeePass() {
            return new KeePassCli(List.of("keepassxc-cli"), Path.of(DEMO_KDBX), null, null);
        }

        /** 부른 차례를 적고 정해진 결과를 돌려주는 가짜. 보낸 내용은 테스트에서만 글자로 바꿔 본다. */
        private static final class FakeIo implements SecretsPushCommand.Io {

            final List<String> calls = new ArrayList<>();
            final List<String> sent = new ArrayList<>();
            final List<String> queried = new ArrayList<>();
            private final String listed;
            private final int listCode;
            private final String csv;

            FakeIo(String listed, int listCode, String csv) {
                this.listed = listed;
                this.listCode = listCode;
                this.csv = csv;
            }

            @Override
            public ProcResult capture(List<String> command) {
                calls.add("capture " + String.join(" ", command));
                if (command.contains("--version")) {
                    return new ProcResult("v", 0, "2.7.4\n", "", false);
                }
                return new ProcResult("q", listCode, INFO + listed, "", false);
            }

            @Override
            public ProcResult query(List<String> command, String input) {
                calls.add("query " + String.join(" ", command));
                queried.add(input);
                return new ProcResult("q", listCode, INFO + listed, "", false);
            }

            @Override
            public SecretBytes export(List<String> command) {
                calls.add("export " + String.join(" ", command));
                SecretBytes bytes = new SecretBytes();
                bytes.append(csv.getBytes(StandardCharsets.UTF_8));
                return bytes;
            }

            @Override
            public int send(List<String> command, SecretBytes input) {
                calls.add("send " + String.join(" ", command));
                sent.add(new String(input.copy(), StandardCharsets.UTF_8));
                return 0;
            }

            @Override
            public List<Integer> pipe(List<String> producer, List<String> consumer) {
                calls.add("pipe " + String.join(" ", producer) + " | " + String.join(" ", consumer));
                return List.of(0, 0);
            }

            @Override
            public void guardMemory() {
                calls.add("guard");
            }
        }

        private static int push(FakeIo io, ByteArrayOutputStream out, String... args) {
            return SecretsPushCommand.push(createContext(out), parse(args), Map.of("SITE", "demo", "SITE_DOMAIN", "d"),
                    createServer(), createKeePass(), SshTarget.direct("10.88.3.1", "kim", 22),
                    new ByteArrayInputStream(new byte[0]), false, io);
        }

        @Test
        @DisplayName("서버에 없는 값만 골라 보관소를 한 번 열고(메모리 보호 확인 뒤) 한 접속으로 넣으며, 다른 항목이 지나간 것을 알린다")
        void push_missing_exportOnceSendBatch() {
            // Given
            FakeIo io = new FakeIo("없음  a.one  x\n있음  a.two  y\n없음  a.three  z\n", 1,
                    HEADER + row("Passwords/demo/prod", "a.one", "v1") + row("Passwords/demo/prod", "a.three", "v3")
                            + row("Passwords/other/prod", "a.one", "v-other"));
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = push(io, out, "prod");

            // Then
            assertThat(code).isZero();
            assertThat(io.calls).containsExactly(
                    "query ssh -p 22 -l kim 10.88.3.1 echo SHELL=ran; sudo -u kasl -H /opt/kasl/tools/kasl-deploy info demo"
                            + " </dev/null && sudo -u kasl -H /opt/kasl/tools/kasl-secret list demo --site-conf",
                    "guard", "capture keepassxc-cli --version", "export keepassxc-cli export --format csv " + DEMO_KDBX,
                    "send ssh -p 22 -l kim 10.88.3.1 sudo -u kasl -H /opt/kasl/tools/kasl-secret set-batch demo");
            // 목록은 서버의 site.conf가 아니라 이 PC의 것으로 정한다(처음에는 서버에 없다)
            assertThat(io.queried).containsExactly("SITE=demo\nSITE_DOMAIN=d\n");
            assertThat(io.sent).containsExactly("a.one djE=\na.three djM=\n");
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("그룹 demo/prod 밖의 항목이 1개",
                    "그 가운데 1개는 사이트 demo의 그룹 밖");
        }

        @Test
        @DisplayName("보관소에 없는 항목이 하나라도 있으면 서버에 아무것도 보내지 않는다")
        void push_missingEntry_sendsNothing() {
            // Given
            FakeIo io = new FakeIo("없음  a.one  x\n없음  a.two  y\n", 1, HEADER + row("P/demo/prod", "a.one", "v1"));

            // When, Then
            assertThatThrownBy(() -> push(io, new ByteArrayOutputStream(), "prod"))
                    .hasMessageStartingWith(
                            "오류: 보관소에서 값을 선택하지 못했습니다. 서버에는 아무것도 등록하지 않았습니다:\n  그룹 demo/prod에 없는 항목: a.two");
            assertThat(io.calls).noneMatch(call -> call.startsWith("send"));
        }

        @Test
        @DisplayName("항목 참조는 그 항목만 show로 보관소를 다시 열어 파이프로 넣는다")
        void push_reference_pipedWithShow() {
            // Given
            FakeIo io = new FakeIo("없음  a.one  x\n", 1, HEADER + row("P/demo/prod", "a.one", "{REF:P@I:00}"));

            // When
            int code = push(io, new ByteArrayOutputStream(), "prod");

            // Then
            assertThat(code).isZero();
            assertThat(io.calls).noneMatch(call -> call.startsWith("send"))
                    .contains(
                            "pipe keepassxc-cli show --show-protected --attributes Password " + DEMO_KDBX
                                    + " demo/prod/a.one"
                                    + " | ssh -p 22 -l kim 10.88.3.1 sudo -u kasl -H /opt/kasl/tools/kasl-secret set demo a.one");
        }

        @Test
        @DisplayName("서버에 모두 있으면 보관소를 열지 않는다")
        void push_allPresent_noExport() {
            // Given
            FakeIo io = new FakeIo("있음  a.one  x\n", 0, HEADER);
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = push(io, out, "prod");

            // Then
            assertThat(code).isZero();
            assertThat(io.calls).hasSize(1);
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("서버에 등록할 비밀 값이 없습니다(모두 있습니다)");
        }
    }
}
