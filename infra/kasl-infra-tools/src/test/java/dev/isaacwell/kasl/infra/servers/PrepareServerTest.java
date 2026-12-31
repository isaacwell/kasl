package dev.isaacwell.kasl.infra.servers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Workspace;

/** ops prepare server: 시작 스크립트의 값 검사, 채우기, 서버 쪽 규칙과의 일치, ops add server로 이어 쓰기. 키는 모두 지어낸 값이다. */
class PrepareServerTest {

    private static final String SSH_KEY = sshKey(32);
    private static final String WG_KEY = wgKey(1, 0);

    /** 모양만 맞는 보안 키의 공개 키. */
    private static String sshKey(int length) {
        byte[] type = "sk-ssh-ed25519@openssh.com".getBytes(StandardCharsets.US_ASCII);
        byte[] application = "ssh:".getBytes(StandardCharsets.US_ASCII);
        ByteBuffer data = ByteBuffer.allocate(12 + type.length + length + application.length);
        data.putInt(type.length)
                .put(type)
                .putInt(length)
                .put(new byte[length])
                .putInt(application.length)
                .put(application);
        return "sk-ssh-ed25519@openssh.com " + Base64.getEncoder()
                .encodeToString(data.array());
    }

    /** 모양만 맞는 일반 키의 공개 키(OTP와 함께 쓴다). */
    private static String plainKey(int length) {
        byte[] type = "ssh-ed25519".getBytes(StandardCharsets.US_ASCII);
        ByteBuffer data = ByteBuffer.allocate(8 + type.length + length);
        data.putInt(type.length)
                .put(type)
                .putInt(length)
                .put(new byte[length]);
        return "ssh-ed25519 " + Base64.getEncoder()
                .encodeToString(data.array());
    }

    private static String wgKey(int first, int last) {
        byte[] key = new byte[32];
        key[0] = (byte) first;
        key[31] = (byte) last;
        return Base64.getEncoder()
                .encodeToString(key);
    }

    private static String original() throws IOException {
        try (InputStream in = PrepareServerTest.class.getResourceAsStream("user-data.sh")) {
            return new String(Objects.requireNonNull(in)
                    .readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static Path createSite(Path root) throws IOException {
        Path conf = root.resolve("deploy/site.conf");
        Files.createDirectories(conf.getParent());
        Files.writeString(conf, "SITE=demo\nSITE_DOMAIN=www.example.org\n");
        createBundle(root, original());
        return root;
    }

    private static void createBundle(Path root, String script) throws IOException {
        Path bundle = root.resolve("build/kasl-dev/share/kasl-infra-server.tar.gz");
        Files.createDirectories(bundle.getParent());
        byte[] content = script.getBytes(StandardCharsets.UTF_8);
        byte[] header = new byte[512];
        byte[] name = StartScript.ENTRY.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(name, 0, header, 0, name.length);
        byte[] size = String.format("%011o", content.length)
                .getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(size, 0, header, 124, size.length);
        header[156] = '0';
        try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(bundle))) {
            out.write(header);
            out.write(content);
            out.write(new byte[(512 - content.length % 512) % 512 + 1024]);
        }
    }

    private static Context createContext(Path root, ByteArrayOutputStream out) {
        PrintStream stream = new PrintStream(out, true, StandardCharsets.UTF_8);
        return new Context(new Workspace(root, Workspace.Kind.SITE), root, Map.of(), stream, stream, new Cleanups());
    }

    private static int run(Path root, ByteArrayOutputStream out, List<String> args, String input) {
        return PrepareServerCommand.run(createContext(root, out), PrepareServerCommand.Args.parse(args),
                new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)));
    }

    private static List<String> createArgs(String alias, String number, String wgKey, String... more) {
        List<String> args = new ArrayList<>(List.of(alias, "--set", "FIRST_OPERATOR=kim", "--set",
                "FIRST_OPERATOR_SSH_KEY=" + SSH_KEY, "--set", "FIRST_OPERATOR_WG_KEY=" + wgKey, "--set",
                "SERVER_NUMBER=" + number, "--yes"));
        args.addAll(List.of(more));
        return args;
    }

    @Nested
    @DisplayName("서버 쪽 규칙과의 일치 테스트")
    class ServerRulesTest {

        @Test
        @DisplayName("형식의 규칙과 예약된 이름은 시작 스크립트가 서버에서 보는 것과 같다")
        void rules_original_same() throws IOException {
            // When
            String script = original();

            // Then
            assertThat(script).contains("\"$FIRST_OPERATOR\" =~ " + StartScript.OPERATOR_FORMAT + " ]]",
                    "\"$FIRST_OPERATOR_WG_KEY\" =~ " + StartScript.WG_KEY_FORMAT + " ]]",
                    "\"$SERVER_NUMBER\" =~ " + StartScript.NUMBER_FORMAT + " ]]",
                    "[[ \" " + StartScript.RESERVED + " \" ==",
                    "\"$WG_PORT\" =~ ^[1-9][0-9]{0,4}$ ]] || ((WG_PORT > 65535))",
                    "key_pattern='^(sk-ssh-ed25519@openssh\\.com|ssh-ed25519) [A-Za-z0-9+/]+=*( [^[:cntrl:]]*)?$'",
                    "\nWG_PORT=\"" + ServersConf.DEFAULT_WG_PORT + "\"\n");
        }

        @Test
        @DisplayName("채울 값은 이름 다섯뿐이다: 스크립트에 값이 늘면 이 명령도 함께 고친다")
        void keys_original_same() throws IOException {
            // Given
            String script = original();

            // When
            String values = script.substring(script.indexOf("# --- 서버를 만들기 전에 채운다"),
                    script.indexOf("# 값의 형식부터 본다"));

            // Then
            assertThat(values.lines()
                    .filter(line -> !line.startsWith("#") && line.contains("="))
                    .map(line -> line.substring(0, line.indexOf('='))))
                    .containsExactlyElementsOf(StartScript.KEYS);
        }
    }

    @Nested
    @DisplayName("problem 테스트")
    class ProblemTest {

        @ParameterizedTest
        @ValueSource(strings = {"", "k", "Kim", "1kim", "kim_lee", "admin", "root", "ubuntu", "mail", "staff",
                "kim\"; reboot; \""})
        @DisplayName("계정 이름이 형식에 맞지 않거나 서버에 이미 있는 이름이면 거부한다")
        void problem_operator_rejects(String value) {
            // When, Then
            assertThat(StartScript.problem(StartScript.OPERATOR, value)).startsWith("FIRST_OPERATOR");
        }

        @Test
        @DisplayName("SSH 공개 키는 온전한 보안 키와 일반 ed25519 키만 받고, 거부할 때 받은 값을 보이지 않는다")
        void problem_sshKey_onlyEd25519() {
            // When, Then
            assertThat(StartScript.problem(StartScript.SSH_KEY, SSH_KEY)).isNull();
            assertThat(StartScript.problem(StartScript.SSH_KEY, SSH_KEY + " kim@pc")).isNull();
            assertThat(StartScript.problem(StartScript.SSH_KEY, SSH_KEY.substring(0, SSH_KEY.length() - 4)))
                    .contains("줄이 잘리지 않았는지");
            assertThat(StartScript.problem(StartScript.SSH_KEY, sshKey(31))).contains("줄이 잘리지 않았는지");
            assertThat(StartScript.problem(StartScript.SSH_KEY, plainKey(32))).isNull();
            assertThat(StartScript.problem(StartScript.SSH_KEY, plainKey(31))).contains("줄이 잘리지 않았는지");
            assertThat(StartScript.problem(StartScript.SSH_KEY, "ssh-rsa AAAAexample"))
                    .contains("ssh-keygen -t ed25519-sk")
                    .doesNotContain("AAAAexample");
            assertThat(StartScript.problem(StartScript.SSH_KEY, "-----BEGIN OPENSSH " + "PRIVATE KEY-----"))
                    .contains("개인 키를 입력했습니다");
        }

        @Test
        @DisplayName("WireGuard 키는 44자, 번호는 0~255, 포트는 1~65535다")
        void problem_others_formats() {
            // When, Then
            assertThat(StartScript.problem(StartScript.WG_KEY, WG_KEY)).isNull();
            assertThat(StartScript.problem(StartScript.WG_KEY, WG_KEY.substring(1))).contains("44자");
            assertThat(StartScript.problem(StartScript.NUMBER, "0")).isNull();
            assertThat(StartScript.problem(StartScript.NUMBER, "255")).isNull();
            assertThat(StartScript.problem(StartScript.NUMBER, "256")).isNotNull();
            assertThat(StartScript.problem(StartScript.NUMBER, "03")).isNotNull();
            assertThat(StartScript.problem(StartScript.PORT, "65535")).isNull();
            assertThat(StartScript.problem(StartScript.PORT, "65536")).isNotNull();
        }
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("묻고 답해 만든다: 틀린 답은 까닭을 보이고 다시 묻고, 값 줄 말고는 원본 그대로다")
        void run_interactive_fillsOriginal(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = run(root, out, List.of("prod"),
                    "admin\nkim\n\n" + SSH_KEY + " kim's \"$(pc)\"\n" + WG_KEY + "\n300\n3\n");

            // Then
            assertThat(code).isZero();
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("  왜 묻나요? ", "  나중에 변경할 수 있나요? ",
                    "  FIRST_OPERATOR에 여러 사람이 함께 사용하는 이름", "  SERVER_NUMBER는 0~255여야 합니다: 300",
                    "deploy/servers/prod.user-data.sh", "./kasl ops add server prod");
            assertThat(Files.readString(root.resolve("deploy/servers/prod.user-data.sh"))).isEqualTo(original()
                    .replace("\nFIRST_OPERATOR=\"\"\n", "\nFIRST_OPERATOR=\"kim\"\n")
                    .replace("\nFIRST_OPERATOR_SSH_KEY=\"\"\n", "\nFIRST_OPERATOR_SSH_KEY=\"" + SSH_KEY + "\"\n")
                    .replace("\nFIRST_OPERATOR_WG_KEY=\"\"\n", "\nFIRST_OPERATOR_WG_KEY=\"" + WG_KEY + "\"\n")
                    .replace("\nSERVER_NUMBER=\"\"\n", "\nSERVER_NUMBER=\"3\"\n"));
        }

        @Test
        @DisplayName("접속 방식을 otp로 선택하면 일반 키만 받고, 키의 종류로 방식을 전한다")
        void run_otp_acceptsPlainKeyOnly(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = run(root, out, List.of("prod"), "kim\nyubikey\notp\n" + SSH_KEY + "\n" + plainKey(32) + "\n"
                    + WG_KEY + "\n3\n");

            // Then
            assertThat(code).isZero();
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("  security-key 또는 otp를 입력하세요",
                    "선택한 접속 방식(otp)의 키가 아닙니다", "휴대폰에 인증 앱을 설치해 두세요");
            assertThat(StartScript.read(root, "prod")).containsEntry(StartScript.SSH_KEY, plainKey(32));
        }

        @Test
        @DisplayName("이 PC의 다른 서버가 쓰는 번호는 거부한다: 서버 파일과 아직 서버 파일이 없는 시작 스크립트를 함께 본다")
        void run_usedNumber_refuses(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);
            ServersConf.write(root, "dev", Map.of("PRODUCTION", "no", "SSH_USER", "kim", "SIZE", "standard",
                    "PROVIDER", "lightsail", "WG_ADDRESS", "10.88.4.1"));
            run(root, new ByteArrayOutputStream(), createArgs("staging", "5", WG_KEY), "");

            // When, Then
            assertThatThrownBy(() -> run(root, new ByteArrayOutputStream(), createArgs("prod", "4", WG_KEY), ""))
                    .hasMessageContaining("이 PC에 등록된 서버 dev의 번호입니다");
            assertThatThrownBy(() -> run(root, new ByteArrayOutputStream(), createArgs("prod", "5", WG_KEY), ""))
                    .hasMessageContaining("이 PC에 등록된 서버 staging의 번호입니다");
            assertThat(StartScript.file(root, "prod")).doesNotExist();
        }

        @Test
        @DisplayName("WireGuard 개인 키로 보이는 값은 확인한 뒤에만 받고, 키를 화면에 보이지 않는다")
        void run_privateLookingKey_confirms(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);
            String suspicious = wgKey(8, 0x40);
            List<String> asking = new ArrayList<>(createArgs("prod", "3", suspicious));
            asking.remove("--yes");
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When, Then
            assertThatThrownBy(() -> run(root, out, asking, "\n")).hasMessageContaining("개인 키였다면 그 키는 버리고");
            assertThatThrownBy(() -> run(root, out, createArgs("prod", "3", suspicious), ""))
                    .hasMessageContaining("--wg-key-checked")
                    .hasMessageNotContaining(suspicious);
            assertThat(StartScript.file(root, "prod")).doesNotExist();
            assertThat(out.toString(StandardCharsets.UTF_8)).doesNotContain(suspicious);
            assertThat(run(root, out, asking, "yes\n")).isZero();
            assertThat(run(root, out, createArgs("next", "4", suspicious, "--wg-key-checked"), "")).isZero();
        }

        @Test
        @DisplayName("이미 만든 시작 스크립트는 덮어쓰지 않고, 번들이 없으면 묻기 전에 알린다")
        void run_existingOrNoBundle_refuses(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);
            run(root, new ByteArrayOutputStream(), createArgs("prod", "3", WG_KEY), "");

            // When, Then
            assertThatThrownBy(() -> run(root, new ByteArrayOutputStream(), List.of("prod"), ""))
                    .hasMessageStartingWith("오류: deploy/servers/prod.user-data.sh가 이미 있습니다");
            Files.delete(root.resolve("build/kasl-dev/share/kasl-infra-server.tar.gz"));
            assertThatThrownBy(() -> run(root, new ByteArrayOutputStream(), List.of("dev"), ""))
                    .hasMessageStartingWith("오류: 서버 도구 번들이 없습니다");
        }

        @Test
        @DisplayName("별칭이 없으면 사용법 오류(2)이고, 모르는 이름의 --set은 값을 보이지 않고 거부한다")
        void parse_invalid_fails() {
            // When, Then
            assertThatThrownBy(() -> PrepareServerCommand.Args.parse(List.of()))
                    .isInstanceOfSatisfying(DevToolException.class,
                            e -> assertThat(e.exitCode()).isEqualTo(Exit.USAGE));
            assertThatThrownBy(() -> PrepareServerCommand.Args.parse(List.of("prod", "--set", "WG_KEY=abc")))
                    .hasMessageStartingWith("오류: --set의 이름을 모릅니다: WG_KEY (")
                    .hasMessageNotContaining("abc");
        }
    }

    @Nested
    @DisplayName("ops add server로 이어 쓰기 테스트")
    class ContinueTest {

        private static int add(Path root, ByteArrayOutputStream out, List<String> args, String input) {
            return AddServerCommand.run(createContext(root, out), AddServerCommand.Args.parse(args),
                    new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)), true, command -> {
                        throw new AssertionError("ssh를 호출하지 않아야 하는데 호출했습니다");
                    }, root, Os.WINDOWS);
        }

        @Test
        @DisplayName("답한 서버 번호·계정이 기본값이 되고, 바꾼 포트도 서버 파일에 적는다")
        void add_afterPrepare_usesAnswers(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);
            run(root, new ByteArrayOutputStream(), createArgs("prod", "3", WG_KEY, "--set", "WG_PORT=51999"), "");
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = add(root, out, List.of("prod"), "yes\n\n\n\nstandard\nlightsail\n");

            // Then
            assertThat(code).isZero();
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("시작 스크립트에 입력한 값: 10.88.3.1",
                    "시작 스크립트에 입력한 값: kim",
                    "[알림] WG_PORT는 시작 스크립트(deploy/servers/prod.user-data.sh)의 값(51999)으로 기록합니다");
            assertThat(ServersConf.require(root, "prod", Map.of("SITE", "demo")))
                    .extracting(ServersConf.Server::wgAddress, ServersConf.Server::sshUser, ServersConf.Server::wgPort)
                    .containsExactly("10.88.3.1", "kim", 51999);
        }

        @Test
        @DisplayName("--yes면 빠진 값을 채우고, --set으로 준 값이 앞선다")
        void add_yes_fillsMissing(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);
            run(root, new ByteArrayOutputStream(), createArgs("prod", "3", WG_KEY), "");

            // When
            int code = add(root, new ByteArrayOutputStream(), List.of("prod", "--set", "PRODUCTION=yes", "--set",
                    "SIZE=large", "--set", "PROVIDER=ec2", "--set", "SSH_USER=lee", "--yes"), "");

            // Then
            assertThat(code).isZero();
            assertThat(ServersConf.require(root, "prod", Map.of("SITE", "demo")))
                    .extracting(ServersConf.Server::wgAddress, ServersConf.Server::sshUser, ServersConf.Server::wgPort)
                    .containsExactly("10.88.3.1", "lee", 51820);
        }
    }
}
