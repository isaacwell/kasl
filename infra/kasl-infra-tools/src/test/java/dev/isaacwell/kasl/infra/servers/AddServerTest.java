package dev.isaacwell.kasl.infra.servers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Workspace;

/** ops add server: 인자, 묻고 답해 만들기(질문마다 이유), --set·--yes, 서버의 기록 받기(--from-server). 가짜 ssh만 쓴다. */
class AddServerTest {

    private static final String RECORD = """
            KASL_VERSION=1.4.0
            SETUP=present
            SETUP_SITE=demo
            SETUP_NAME=prod
            SETUP_PRODUCTION=yes
            SETUP_SIZE=standard
            SETUP_PROVIDER=lightsail
            SETUP_WG_ADDRESS=10.88.3.1
            SETUP_WG_PORT=51820
            SETUP_EDGE_MODE=off
            """;

    private static Path createSite(Path root, String extra) throws IOException {
        Path conf = root.resolve("deploy/site.conf");
        Files.createDirectories(conf.getParent());
        Files.writeString(conf, "SITE=demo\nSITE_DOMAIN=www.example.org\n" + extra);
        return root;
    }

    private static Context createContext(Path root, ByteArrayOutputStream out) {
        PrintStream stream = new PrintStream(out, true, StandardCharsets.UTF_8);
        return new Context(new Workspace(root, Workspace.Kind.SITE), root, Map.of(), stream, stream, new Cleanups());
    }

    private static InputStream createInput(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    /** 부른 명령을 적고 정해진 출력을 돌려주는 가짜 ssh. */
    private static Function<List<String>, ProcResult> createRemote(List<List<String>> calls, int code, String output) {
        return command -> {
            calls.add(command);
            return new ProcResult(String.join(" ", command), code, output, "", false);
        };
    }

    private static int run(Path root, ByteArrayOutputStream out, List<String> args, String input,
            Function<List<String>, ProcResult> remote) {
        return AddServerCommand.run(createContext(root, out), AddServerCommand.Args.parse(args), createInput(input),
                true,
                remote, root, Os.WINDOWS);
    }

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("별칭도 --from-server도 없거나 모르는 인자면 사용법 오류(2)다")
        void parse_missingOrUnknown_usage() {
            // When, Then
            assertThatThrownBy(() -> AddServerCommand.Args.parse(List.of()))
                    .isInstanceOfSatisfying(DevToolException.class,
                            e -> assertThat(e.exitCode()).isEqualTo(Exit.USAGE));
            assertThatThrownBy(() -> AddServerCommand.Args.parse(List.of("prod", "--force")))
                    .isInstanceOfSatisfying(DevToolException.class,
                            e -> assertThat(e.exitCode()).isEqualTo(Exit.USAGE));
            assertThatThrownBy(() -> AddServerCommand.Args.parse(List.of("prod", "--ssh-port", "2222")))
                    .hasMessageStartingWith("--ssh-port는 --from-server와 함께 사용합니다");
        }

        @Test
        @DisplayName("별칭 자리에 주소를 주면 --from-server를 쓰라고 안내한다")
        void parse_addressAsAlias_hintsFromServer() {
            // When, Then
            assertThatThrownBy(() -> AddServerCommand.Args.parse(List.of("kim@10.88.3.1")))
                    .hasMessageEndingWith(". 서버의 주소라면 --from-server kim@10.88.3.1");
            assertThatThrownBy(() -> AddServerCommand.Args.parse(List.of("10.88.3.1")))
                    .hasMessageEndingWith(". 서버의 주소라면 --from-server <자기 계정>@10.88.3.1");
        }

        @Test
        @DisplayName("--set은 서버 파일의 이름만 받는다")
        void parse_setUnknownKey_fails() {
            // When, Then
            assertThat(AddServerCommand.Args.parse(List.of("dev", "--set", "SIZE=large", "--yes")))
                    .isEqualTo(new AddServerCommand.Args("dev", Map.of("SIZE", "large"), null, 22, true));
            assertThatThrownBy(() -> AddServerCommand.Args.parse(List.of("dev", "--set", "SITE=demo")))
                    .hasMessageStartingWith("오류: --set의 이름을 모릅니다: SITE=demo");
        }
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("묻고 답해 만든다: 질문마다 이유와 바꾸는 법을 보이고, 틀린 답은 까닭을 보이고 다시 묻는다")
        void run_interactive_asksWithReasons(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, "");
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = run(root, out, List.of("prod"), "yes\nabc\n10.88.3.1\n\nkim\nstandard\nlightsail\n",
                    command -> {
                        throw new AssertionError("ssh를 호출하지 않아야 하는데 호출했습니다");
                    });

            // Then
            String text = out.toString(StandardCharsets.UTF_8);
            assertThat(code).isZero();
            assertThat(text).contains("이 서버는 운영 서버인가요? (yes/no)", "  왜 묻나요? 운영 서버면 배포·서버 도구 설치 때 별칭을 직접 입력해 확인하고",
                    "  나중에 변경할 수 있나요? ", "이 PC에 등록된 다른 서버가 없습니다.",
                    "  서버 도구 설치   ./kasl ops install server-tools prod\n",
                    // 이 PC에 시작 스크립트가 없어 포트를 알 수 없다
                    "[알림] WireGuard 포트는 기본값 51820")
                    .doesNotContain("EDGE_LISTEN", "자체 장비");
            assertThat(ServersConf.require(root, "prod", Map.of("SITE", "demo")))
                    .extracting(ServersConf.Server::production, ServersConf.Server::wgAddress,
                            ServersConf.Server::sshHost)
                    .containsExactly(true, "10.88.3.1", "10.88.3.1");
        }

        @Test
        @DisplayName("site.conf가 EDGE=external이면 자체 장비의 주소·대역도 이유와 함께 묻는다")
        void run_edgeExternal_asksEdge(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, "EDGE=external\n");
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = run(root, out,
                    List.of("prod", "--set", "PRODUCTION=no", "--set", "WG_ADDRESS=10.88.3.1", "--set", "SSH_HOST=",
                            "--set", "SSH_USER=kim",
                            "--set", "SIZE=standard", "--set", "PROVIDER=ec2"),
                    "192.0.2.5:8443\n192.0.2.10\n", command -> {
                        throw new AssertionError("ssh를 호출하지 않아야 하는데 호출했습니다");
                    });

            // Then
            assertThat(code).isZero();
            assertThat(out.toString(StandardCharsets.UTF_8))
                    .contains("자체 외부 접속 장비가 닿을 이 서버의 주소:포트를 입력하세요", "site.conf가 EDGE=external이라")
                    .doesNotContain("운영 서버인가요?");
            assertThat(Files.readString(ServersConf.file(root, "prod"))).contains("\nEDGE_LISTEN=192.0.2.5:8443\n",
                    "\nEDGE_TRUSTED=192.0.2.10\n");
        }

        @Test
        @DisplayName("--yes면 묻지 않고, 빠진 값이 있으면 만들지 않는다")
        void run_yesWithMissing_fails(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, "");

            // When, Then
            assertThatThrownBy(() -> run(root, new ByteArrayOutputStream(),
                    List.of("dev", "--set", "PRODUCTION=no", "--yes"), "", command -> {
                        throw new AssertionError("ssh를 호출하지 않아야 하는데 호출했습니다");
                    })).hasMessageStartingWith("오류: 서버 파일을 만들지 않았습니다. 값에 문제가 있습니다:");
            assertThat(ServersConf.file(root, "dev")).doesNotExist();
        }

        @Test
        @DisplayName("파일이 이미 있으면 묻고 답해 만들지 않고 파일을 직접 고치라고 안내한다")
        void run_existing_refuses(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, "");
            ServersConf.write(root, "dev",
                    Map.of("PRODUCTION", "no", "SSH_USER", "kim", "SIZE", "standard", "PROVIDER", "lightsail",
                            "WG_ADDRESS", "10.88.4.1"));

            // When, Then
            assertThatThrownBy(() -> run(root, new ByteArrayOutputStream(), List.of("dev"), "", command -> {
                throw new AssertionError("ssh를 호출하지 않아야 하는데 호출했습니다");
            })).hasMessageStartingWith("오류: deploy/servers/dev.conf가 이미 있습니다. 값은 그 파일을 직접 수정하고");
        }
    }

    @Nested
    @DisplayName("fromServer 테스트")
    class FromServerTest {

        @Test
        @DisplayName("서버의 기록을 받아 별칭(NAME)으로 만들고, 호스트 키 지문을 대조하라고 먼저 알린다")
        void fromServer_record_writesFile(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, "");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            List<List<String>> calls = new ArrayList<>();

            // When
            int code = run(root, out, List.of("--from-server", "kim@10.88.3.1"), "", createRemote(calls, 0, RECORD));

            // Then
            assertThat(code).isZero();
            assertThat(calls).containsExactly(List.of("ssh", "-p", "22", "-l", "kim", "10.88.3.1",
                    "echo SHELL=ran; sudo -u kasl -H /opt/kasl/tools/kasl-deploy info demo"));
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("호스트 키 지문",
                    "서버의 기록으로 서버 파일을 만들었습니다.\n", "  서버        prod (운영 서버)\n",
                    "  서버 파일   deploy/servers/prod.conf\n");
            assertThat(ServersConf.require(root, "prod", Map.of("SITE", "demo")))
                    .isEqualTo(new ServersConf.Server("prod", true, "10.88.3.1", "kim", 22, "standard", "lightsail",
                            "10.88.3.1", 51820, "", "", List.of(), ""));
        }

        @Test
        @DisplayName("다른 사이트의 서버, 기록이 없는 서버, 다른 별칭으로 부른 서버는 만들지 않는다")
        void fromServer_mismatch_refuses(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, "");

            // When, Then
            assertThatThrownBy(
                    () -> run(root, new ByteArrayOutputStream(), List.of("--from-server", "kim@10.88.3.1"), "",
                            createRemote(new ArrayList<>(), 0, RECORD.replace("SETUP_SITE=demo", "SETUP_SITE=other"))))
                    .hasMessageStartingWith("오류: 이 서버는 사이트 other(으)로 설치되었습니다");
            assertThatThrownBy(
                    () -> run(root, new ByteArrayOutputStream(), List.of("--from-server", "kim@10.88.3.1"), "",
                            createRemote(new ArrayList<>(), 0, "KASL_VERSION=1.4.0\nSETUP=missing\n")))
                    .hasMessageStartingWith("오류: 이 서버에 서버 도구의 기록(/etc/kasl/setup.conf)이 없습니다");
            assertThatThrownBy(() -> run(root, new ByteArrayOutputStream(),
                    List.of("dev", "--from-server", "kim@10.88.3.1"), "", createRemote(new ArrayList<>(), 0, RECORD)))
                    .hasMessageStartingWith("오류: 이 서버의 별칭은 prod입니다(dev로 불렀습니다)");
            assertThat(root.resolve("deploy/servers")).doesNotExist();
        }

        @Test
        @DisplayName("자기 계정 없이 주소만 주면 서버에 접속하지 않고 계정을 적으라고 안내한다")
        void fromServer_withoutAccount_refuses(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, "");

            // When, Then
            assertThatThrownBy(() -> run(root, new ByteArrayOutputStream(), List.of("--from-server", "10.88.3.1"), "",
                    command -> {
                        throw new AssertionError("ssh를 호출하지 않아야 하는데 호출했습니다");
                    })).hasMessageStartingWith("오류: --from-server는 <자기 계정>@<주소> 모양이어야 합니다");
        }

        @Test
        @DisplayName("ssh가 접속하지 못하면(255) 그 종료 코드로 멈춘다")
        void fromServer_sshFailed_stops(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, "");

            // When, Then
            assertThatThrownBy(
                    () -> run(root, new ByteArrayOutputStream(), List.of("--from-server", "kim@10.88.3.1"), "",
                            createRemote(new ArrayList<>(), 255, "")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(255));
        }

        @Test
        @DisplayName("파일이 이미 있으면 바뀌는 줄을 보이고 확인 뒤 덮어쓴다")
        void fromServer_existingDiffers_showsChanges(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, "");
            ServersConf.write(root, "prod",
                    Map.of("PRODUCTION", "yes", "SSH_USER", "kim", "SIZE", "large", "PROVIDER", "lightsail",
                            "WG_ADDRESS", "10.88.3.1"));
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = run(root, out, List.of("--from-server", "kim@10.88.3.1"), "y\n",
                    createRemote(new ArrayList<>(), 0,
                            RECORD));

            // Then
            assertThat(code).isZero();
            assertThat(out.toString(StandardCharsets.UTF_8))
                    .contains("deploy/servers/prod.conf의 다음 값을 서버의 기록으로 변경합니다:", "  SIZE          large → standard");
            assertThat(Files.readString(ServersConf.file(root, "prod"))).contains("\nSIZE=standard\n");
        }
    }
}
