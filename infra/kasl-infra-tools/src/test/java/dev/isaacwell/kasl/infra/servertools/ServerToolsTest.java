package dev.isaacwell.kasl.infra.servertools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.infra.servers.ServersConf;
import dev.isaacwell.kasl.infra.servers.SshTarget;

/** 운영자 PC의 ops install server-tools: 인자, server-setup 인자 만들기, 서버의 기록과 비교, 번들 보내기. 가짜 ssh만 쓰고 서버에는 닿지 않는다. */
class ServerToolsTest {

    private static final SshTarget SSH = SshTarget.direct("10.88.3.1", "kim", 22);

    private static final String SSH_PREFIX = "ssh -p 22 -l kim 10.88.3.1 ";

    /** 생성기가 만든 site.conf의 값(역할은 모두 권장 구성). */
    private static Map<String, String> createSite(String... overrides) {
        Map<String, String> site = new HashMap<>(Map.of("SITE", "demo", "SITE_DOMAIN", "www.example.org"));
        for (String override : overrides) {
            site.put(override.substring(0, override.indexOf('=')), override.substring(override.indexOf('=') + 1));
        }
        return site;
    }

    private static ServersConf.Server createServer(boolean production, String... overrides) {
        Map<String, String> values = new HashMap<>(Map.of("PRODUCTION", production ? "yes" : "no", "SIZE", "standard",
                "PROVIDER", "lightsail", "WG_ADDRESS", "10.88.3.1", "SSH_USER", "kim"));
        for (String override : overrides) {
            values.put(override.substring(0, override.indexOf('=')), override.substring(override.indexOf('=') + 1));
        }
        return ServersConf.server("prod", values);
    }

    /** 서버 파일·site.conf로 만들면 서버가 남길 기록과 같은 setup.conf. */
    private static String createSetupConf(String... overrides) {
        Map<String, String> record = new LinkedHashMap<>();
        record.put("SITE", "demo");
        record.putAll(SetupArgs.expectedRecord(createSite(), createServer(false)));
        for (String override : overrides) {
            record.put(override.substring(0, override.indexOf('=')), override.substring(override.indexOf('=') + 1));
        }
        StringBuilder text = new StringBuilder("# server-setup이 작성한다\n");
        record.forEach((key, value) -> text.append(key)
                .append('=')
                .append(value)
                .append('\n'));
        return text.toString();
    }

    /** ustar 머리(이름, 권한, 크기, 종류)와 내용을 블록 단위로 쓴다. 읽는 쪽은 이름과 크기만 본다. */
    private static void writeEntry(OutputStream out, String name, byte[] content) throws IOException {
        byte[] header = new byte[512];
        byte[] nameBytes = name.getBytes(StandardCharsets.UTF_8);
        System.arraycopy(nameBytes, 0, header, 0, nameBytes.length);
        byte[] size = String.format("%011o", content.length)
                .getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(size, 0, header, 124, size.length);
        header[156] = '0';
        out.write(header);
        out.write(content);
        out.write(new byte[(512 - content.length % 512) % 512]);
    }

    /** 흉내 번들: 폴더 앞 항목 하나와 share/VERSION. */
    private static Path createBundle(Path file, @Nullable String version) throws IOException {
        Files.createDirectories(file.getParent());
        try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(file))) {
            writeEntry(out, "kasl-infra-server/tools/kasl-deploy", "#!/usr/bin/env bash\n".repeat(40)
                    .getBytes(StandardCharsets.UTF_8));
            if (version != null) {
                writeEntry(out, BundleVersion.ENTRY, version.getBytes(StandardCharsets.UTF_8));
            }
            out.write(new byte[1024]);
        }
        return file;
    }

    private static Context createContext(Path root, Workspace.Kind kind, ByteArrayOutputStream out) {
        PrintStream stream = new PrintStream(out, true, StandardCharsets.UTF_8);
        return new Context(new Workspace(root, kind), root, Map.of(), stream, stream, new Cleanups());
    }

    /** 부른 명령을 적고 정해진 결과를 돌려주는 가짜 ssh. */
    private static final class FakeSsh implements ServerToolsCommand.Remote {

        final List<String> calls = new ArrayList<>();
        private final String setupConf;
        private String os = "OS_ID=ubuntu\nOS_VERSION_ID=\"26.04\"\n";
        private final int readCode;
        private final int sendCode;
        private final int interactiveCode;

        FakeSsh(String setupConf, int readCode, int sendCode, int interactiveCode) {
            this.setupConf = setupConf;
            this.readCode = readCode;
            this.sendCode = sendCode;
            this.interactiveCode = interactiveCode;
        }

        static FakeSsh firstInstall() {
            return new FakeSsh("SETUP=missing\n", 0, 0, 0);
        }

        FakeSsh withOs(String output) {
            this.os = output;
            return this;
        }

        @Override
        public ProcResult capture(List<String> command) {
            calls.add(String.join(" ", command));
            return new ProcResult("ssh", readCode, setupConf + os, "", false);
        }

        @Override
        public int send(List<String> command, Path stdinFile) {
            calls.add(String.join(" ", command) + " < " + stdinFile.getFileName());
            return sendCode;
        }

        @Override
        public int interactive(List<String> command) {
            calls.add(String.join(" ", command));
            return interactiveCode;
        }
    }

    private static int run(Path root, Workspace.Kind kind, ByteArrayOutputStream out, InstallArgs args,
            ServersConf.Server server, String stdin, boolean terminal, FakeSsh ssh, String... siteOverrides) {
        return ServerToolsCommand.run(createContext(root, kind, out), args, createSite(siteOverrides), server,
                new ByteArrayInputStream(stdin.getBytes(StandardCharsets.UTF_8)), terminal, ssh, SSH);
    }

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("별칭과 이 명령의 선택 인자(--yes, --bundle)만 받는다")
        void parse_options_readsThem() {
            // When
            InstallArgs args = InstallArgs.parse(List.of("prod", "--yes", "--bundle", "b.tar.gz"));

            // Then
            assertThat(args).isEqualTo(new InstallArgs("prod", true, "b.tar.gz"));
        }

        @Test
        @DisplayName("별칭이 없으면 사용법과 종료 코드 2")
        void parse_noAlias_usage() {
            // When, Then
            assertThatThrownBy(() -> InstallArgs.parse(List.of())).isInstanceOfSatisfying(DevToolException.class,
                    e -> assertThat(e.exitCode()).isEqualTo(2))
                    .hasMessage(InstallArgs.USAGE);
        }

        @Test
        @DisplayName("server-setup의 인자를 직접 주면 서버 파일을 고치라고 안내하며 사용법(2)으로 멈춘다")
        void parse_setupArgs_usageWithHint() {
            // When, Then
            assertThatThrownBy(() -> InstallArgs.parse(List.of("prod", "--size", "large")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(2))
                    .hasMessageStartingWith("모르는 인자: --size (server-setup의 인자는 서버 파일 deploy/servers/<별칭>.conf와");
            assertThatThrownBy(() -> InstallArgs.parse(List.of("prod", "--bundle"))).hasMessage(
                    "오류: --bundle에 번들 파일이 없습니다");
        }
    }

    @Nested
    @DisplayName("SetupArgs 테스트")
    class SetupArgsTest {

        @Test
        @DisplayName("권장 구성: 서버 파일의 값과 site.conf의 SITE로 만들고, 자체 장비·바깥 포트·터널 주소는 끈다/기본값으로 둔다")
        void of_recommended_buildsArgs() {
            // When
            List<String> args = SetupArgs.of(createSite(), createServer(true));

            // Then
            assertThat(String.join(" ", args)).isEqualTo("--site demo --name prod --production yes --size standard"
                    + " --provider lightsail --wg-address 10.88.3.1 --wg-port 51820 --edge-off --egress-port-off"
                    + " --tunnel-addr-default");
        }

        @Test
        @DisplayName("자체 구성으로 바꾼 역할(site.conf)과 서버 파일의 바깥 포트·터널 주소를 인자로 옮긴다")
        void of_externalRoles_addsArgs() {
            // When
            List<String> direct = SetupArgs.of(createSite("MALWARE_SCAN=external", "KR_IP=external", "EDGE=direct"),
                    createServer(false, "EGRESS_PORTS=6432 2525", "TUNNEL_ADDR=198.41.192.0/24", "WG_PORT=51821"));
            List<String> listen = SetupArgs.of(createSite("EDGE=external"),
                    createServer(false, "EDGE_LISTEN=192.0.2.5:8443", "EDGE_TRUSTED=192.0.2.10"));

            // Then
            assertThat(String.join(" ", direct)).endsWith("--wg-port 51821 --external malware-scan --external kr-ip"
                    + " --edge-direct --egress-port 6432 --egress-port 2525 --tunnel-addr 198.41.192.0/24");
            assertThat(String.join(" ", listen)).contains(
                    "--edge-listen 192.0.2.5:8443 --edge-trusted 192.0.2.10 --egress-port-off");
        }

        @Test
        @DisplayName("서버가 남길 기록: 표준 포트는 바깥 포트에서 빠지고, 자체 장비 값은 listen일 때만 남는다")
        void expectedRecord_values_matchServerSetup() {
            // When
            Map<String, String> record = SetupArgs.expectedRecord(createSite("KR_IP=external"),
                    createServer(true, "EGRESS_PORTS=443 6432 5432 6432"));

            // Then
            assertThat(record).containsEntry("NAME", "prod")
                    .containsEntry("PRODUCTION", "yes")
                    .containsEntry("EXTERNAL", "kr-ip")
                    .containsEntry("EDGE_MODE", "off")
                    .containsEntry("EDGE_LISTEN", "")
                    .containsEntry("EGRESS_EXTRA_PORTS", "6432")
                    .containsEntry("WG_PORT", "51820");
        }

        @Test
        @DisplayName("셸의 특수 문자가 든 값은 server-setup에 넘기지 않는다(서버에서 다른 명령이 될 수 없다)")
        void of_unsafeValue_fails() {
            // Given
            ServersConf.Server server = new ServersConf.Server("prod", false, "10.88.3.1", "kim", 22, "standard",
                    "lightsail", "10.88.3.1", 51820, "", "", List.of(), "a;reboot");

            // When, Then
            assertThatThrownBy(() -> SetupArgs.of(createSite(), server)).hasMessage(
                    "오류: server-setup에 넘길 수 없는 값입니다(영문자, 숫자, ._:/=@+,- 만 됩니다): a;reboot");
        }
    }

    @Nested
    @DisplayName("read 테스트")
    class ReadTest {

        @Test
        @DisplayName("번들의 share/VERSION을 읽고, 없거나 번들이 아니면 null")
        void read_bundle_returnsVersionText(@TempDir Path dir) throws IOException {
            // Given
            Path bundle = createBundle(dir.resolve("a.tar.gz"), "KASL_VERSION=1.4.0\nCOMMIT=abc\n");
            Path without = createBundle(dir.resolve("b.tar.gz"), null);
            Path text = Files.writeString(dir.resolve("c.tar.gz"), "not a bundle");

            // When, Then
            assertThat(BundleVersion.read(bundle)).isEqualTo("KASL_VERSION=1.4.0\nCOMMIT=abc\n");
            assertThat(BundleVersion.read(without)).isNull();
            assertThat(BundleVersion.read(text)).isNull();
        }
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("처음 설치: 서버의 기록을 읽고, 번들을 보내 풀고, ssh -t로 만든 인자의 server-setup을 부르며 그 종료 코드로 끝난다")
        void run_firstInstall_readsSendsThenRunsSetup(@TempDir Path root) throws IOException {
            // Given
            createBundle(root.resolve(ServerToolsCommand.SITE_BUNDLE), "KASL_VERSION=1.4.0\nCOMMIT=abc\n");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            FakeSsh ssh = new FakeSsh("SETUP=missing\n", 0, 0, 7);

            // When
            int code = run(root, Workspace.Kind.SITE, out, new InstallArgs("prod", false, null), createServer(false),
                    "y\n",
                    false, ssh);

            // Then
            assertThat(code).isEqualTo(7);
            assertThat(ssh.calls).containsExactly(
                    SSH_PREFIX + "echo SHELL=ran; cat /etc/kasl/setup.conf 2>/dev/null || echo SETUP=missing"
                            + "; grep -E '^(ID|VERSION_ID)=' /etc/os-release | sed 's/^/OS_/'",
                    SSH_PREFIX + "rm -rf kasl-infra-server && tar -xzf - < kasl-infra-server.tar.gz",
                    "ssh -t -p 22 -l kim 10.88.3.1 sudo kasl-infra-server/server/server-setup --site demo --name prod"
                            + " --production no --size standard --provider lightsail --wg-address 10.88.3.1 --wg-port 51820"
                            + " --edge-off --egress-port-off --tunnel-addr-default");
            assertThat(out.toString(StandardCharsets.UTF_8).replace(System.lineSeparator(), "\n")).contains(
                    "  번들의 버전      KASL_VERSION=1.4.0, COMMIT=abc\n",
                    "  서버             prod (kim@10.88.3.1, 운영 아님)\n",
                    "  도메인           www.example.org\n", "처음 설치합니다");
        }

        @Test
        @DisplayName("확인에 y가 아니면 기록만 읽고 서버에 아무것도 보내지 않는다")
        void run_declined_sendsNothing(@TempDir Path root) throws IOException {
            // Given
            createBundle(root.resolve(ServerToolsCommand.SITE_BUNDLE), "KASL_VERSION=1.4.0\n");
            FakeSsh ssh = FakeSsh.firstInstall();

            // When, Then
            assertThatThrownBy(() -> run(root, Workspace.Kind.SITE, new ByteArrayOutputStream(),
                    new InstallArgs("prod", false, null), createServer(false), "n\n", false, ssh))
                    .hasMessage("오류: 그만둡니다");
            assertThat(ssh.calls).hasSize(1);
        }

        @Test
        @DisplayName("지원하지 않는 운영체제면 기록만 읽고, 현재 버전과 필요한 버전과 할 일을 알리며 멈춘다")
        void run_unsupportedOs_sendsNothing(@TempDir Path root) throws IOException {
            // Given
            createBundle(root.resolve(ServerToolsCommand.SITE_BUNDLE), "KASL_VERSION=1.4.0\n");
            FakeSsh noble = FakeSsh.firstInstall()
                    .withOs("OS_VERSION_ID=\"24.04\"\nOS_ID=ubuntu\n");
            FakeSsh debian = FakeSsh.firstInstall()
                    .withOs("OS_VERSION_ID=\"13\"\nOS_ID=debian\n");
            FakeSsh unknown = FakeSsh.firstInstall()
                    .withOs("");
            InstallArgs args = new InstallArgs("prod", true, null);

            // When, Then
            assertThatThrownBy(() -> run(root, Workspace.Kind.SITE, new ByteArrayOutputStream(), args,
                    createServer(false), "", false, noble)).hasMessageContainingAll(
                            "현재 버전: ubuntu 24.04, 필요한 버전: ubuntu 26.04", "서버를 변경하지 않았습니다", "do-release-upgrade");
            assertThatThrownBy(() -> run(root, Workspace.Kind.SITE, new ByteArrayOutputStream(), args,
                    createServer(false), "", false, debian))
                    .hasMessageContainingAll("현재 버전: debian 13,", "서버를 새로 만들어");
            assertThatThrownBy(() -> run(root, Workspace.Kind.SITE, new ByteArrayOutputStream(), args,
                    createServer(false), "", false, unknown)).hasMessageContaining("현재 버전: 알 수 없음,");
            assertThat(noble.calls).hasSize(1);
            assertThat(debian.calls).hasSize(1);
            assertThat(unknown.calls).hasSize(1);
        }

        @Test
        @DisplayName("운영 서버: --yes를 받지 않고, 터미널이 아니면 멈추고, 별칭을 입력하면 진행한다")
        void run_production_requiresAlias(@TempDir Path root) throws IOException {
            // Given
            createBundle(root.resolve(ServerToolsCommand.SITE_BUNDLE), "KASL_VERSION=1.4.0\n");
            String same = createSetupConf("PRODUCTION=yes");
            FakeSsh refused = new FakeSsh(same, 0, 0, 0);
            FakeSsh noTerminal = new FakeSsh(same, 0, 0, 0);
            FakeSsh typed = new FakeSsh(same, 0, 0, 0);
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When, Then
            assertThatThrownBy(() -> run(root, Workspace.Kind.SITE, new ByteArrayOutputStream(),
                    new InstallArgs("prod", true, null), createServer(true), "", false, refused))
                    .hasMessage("오류: 운영 서버(prod)에는 --yes를 사용할 수 없습니다. 터미널에서 별칭을 입력해 확인하세요");
            assertThatThrownBy(() -> run(root, Workspace.Kind.SITE, new ByteArrayOutputStream(),
                    new InstallArgs("prod", false, null), createServer(true), "prod\n", false, noTerminal))
                    .hasMessageStartingWith("오류: 운영 서버(prod)는 터미널에서 별칭을 입력해 확인해야 합니다");
            assertThat(run(root, Workspace.Kind.SITE, out, new InstallArgs("prod", false, null), createServer(true),
                    "prod\n", true, typed)).isZero();
            assertThat(refused.calls).hasSize(1);
            assertThat(noTerminal.calls).hasSize(1);
            assertThat(typed.calls).hasSize(3);
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("서버의 기록과 같습니다",
                    "운영 서버에 서버 도구를 설치합니다.\n  사이트   demo\n  서버     prod\n  도메인   www.example.org\n",
                    "계속하려면 서버 별칭(prod)을 입력하세요: ");
        }

        @Test
        @DisplayName("운영 서버에 다른 별칭을 입력하면 그만둔다")
        void run_productionWrongAlias_stops(@TempDir Path root) throws IOException {
            // Given
            createBundle(root.resolve(ServerToolsCommand.SITE_BUNDLE), "KASL_VERSION=1.4.0\n");
            FakeSsh ssh = new FakeSsh(createSetupConf("PRODUCTION=yes"), 0, 0, 0);

            // When, Then
            assertThatThrownBy(() -> run(root, Workspace.Kind.SITE, new ByteArrayOutputStream(),
                    new InstallArgs("prod", false, null), createServer(true), "y\n", true, ssh))
                    .hasMessage("오류: 별칭이 다릅니다. 그만둡니다");
            assertThat(ssh.calls).hasSize(1);
        }

        @Test
        @DisplayName("서버의 기록과 다르면 표로 보이고, 바꿀 이름을 모두 입력해야 진행하며, --yes는 받지 않는다")
        void run_recordDiffers_choosesDirection(@TempDir Path root) throws IOException {
            // Given
            createBundle(root.resolve(ServerToolsCommand.SITE_BUNDLE), "KASL_VERSION=1.4.0\n");
            String differs = createSetupConf("SIZE=large", "EDGE_MODE=direct");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            FakeSsh accepted = new FakeSsh(differs, 0, 0, 0);
            FakeSsh partial = new FakeSsh(differs, 0, 0, 0);
            FakeSsh withYes = new FakeSsh(differs, 0, 0, 0);

            // When
            int code = run(root, Workspace.Kind.SITE, out, new InstallArgs("prod", false, null), createServer(false),
                    "EDGE_MODE SIZE\n", false, accepted);

            // Then
            assertThat(code).isZero();
            assertThat(accepted.calls).hasSize(3);
            assertThat(out.toString(StandardCharsets.UTF_8)).contains(
                    "서버의 기록과 이 PC의 서버 파일(deploy/servers/prod.conf)이 다릅니다:",
                    "SIZE               서버 large / 이 파일 standard", "EDGE_MODE          서버 direct / 이 파일 off",
                    "./kasl ops add server --from-server kim@10.88.3.1", "변경할 이름을 모두 입력하세요.\n    SIZE EDGE_MODE\n");
            assertThatThrownBy(() -> run(root, Workspace.Kind.SITE, new ByteArrayOutputStream(),
                    new InstallArgs("prod", false, null), createServer(false), "SIZE\n", false, partial))
                    .hasMessageEndingWith("과 같지 않습니다. 그만둡니다");
            assertThatThrownBy(() -> run(root, Workspace.Kind.SITE, new ByteArrayOutputStream(),
                    new InstallArgs("prod", true, null), createServer(false), "", false, withYes))
                    .hasMessageStartingWith("오류: 서버의 기록과 다른 값이 있어 --yes로 진행하지 않습니다");
            assertThat(partial.calls).hasSize(1);
            assertThat(withYes.calls).hasSize(1);
        }

        @Test
        @DisplayName("서버의 기록이 운영 서버면 PC의 파일이 운영 아님이어도 서버에 기록된 별칭을 입력해야 하고, 별칭이 다르면 표 위에 따로 알린다")
        void run_recordedProduction_requiresRecordedAlias(@TempDir Path root) throws IOException {
            // Given
            createBundle(root.resolve(ServerToolsCommand.SITE_BUNDLE), "KASL_VERSION=1.4.0\n");
            String record = createSetupConf("PRODUCTION=yes", "NAME=live");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            FakeSsh typed = new FakeSsh(record, 0, 0, 0);
            FakeSsh wrong = new FakeSsh(record, 0, 0, 0);
            FakeSsh withYes = new FakeSsh(record, 0, 0, 0);

            // When
            int code = run(root, Workspace.Kind.SITE, out, new InstallArgs("prod", false, null), createServer(false),
                    "NAME PRODUCTION\nlive\n", true, typed);

            // Then
            assertThat(code).isZero();
            assertThat(typed.calls).hasSize(3);
            String text = out.toString(StandardCharsets.UTF_8);
            assertThat(text).contains("주의: 이 서버는 다른 별칭으로 설치된 서버입니다. 주소가 맞는지 확인하세요.\n",
                    "  서버에 기록된 별칭   live\n", "  이번에 부른 별칭     prod\n",
                    "운영 서버에 서버 도구를 설치합니다.\n  사이트   demo\n  서버     live\n  도메인   www.example.org\n",
                    "계속하려면 서버 별칭(live)을 입력하세요: ");
            assertThat(text.indexOf("주의: 이 서버는 live")).isLessThan(text.indexOf("서버의 기록과 이 PC의 서버 파일"));
            assertThatThrownBy(() -> run(root, Workspace.Kind.SITE, new ByteArrayOutputStream(),
                    new InstallArgs("prod", false, null), createServer(false), "NAME PRODUCTION\nprod\n", true, wrong))
                    .hasMessage("오류: 별칭이 다릅니다. 그만둡니다");
            assertThatThrownBy(() -> run(root, Workspace.Kind.SITE, new ByteArrayOutputStream(),
                    new InstallArgs("prod", true, null), createServer(false), "", true, withYes))
                    .hasMessageStartingWith("오류: 서버의 기록과 다른 값이 있어 --yes로 진행하지 않습니다");
            assertThat(wrong.calls).hasSize(1);
        }

        @Test
        @DisplayName("서버의 기록이 운영 서버면 값이 같아도 --yes를 받지 않는다")
        void run_recordedProductionSameValues_refusesYes(@TempDir Path root) throws IOException {
            // Given
            createBundle(root.resolve(ServerToolsCommand.SITE_BUNDLE), "KASL_VERSION=1.4.0\n");
            FakeSsh ssh = new FakeSsh(createSetupConf("PRODUCTION=yes"), 0, 0, 0);

            // When, Then
            assertThatThrownBy(() -> run(root, Workspace.Kind.SITE, new ByteArrayOutputStream(),
                    new InstallArgs("prod", true, null), createServer(true), "", true, ssh))
                    .hasMessageStartingWith("오류: 운영 서버(prod)에는 --yes를 사용할 수 없습니다");
        }

        @Test
        @DisplayName("다른 사이트로 설치된 서버면 번들을 보내기 전에 멈춘다")
        void run_otherSite_stops(@TempDir Path root) throws IOException {
            // Given
            createBundle(root.resolve(ServerToolsCommand.SITE_BUNDLE), "KASL_VERSION=1.4.0\n");
            FakeSsh ssh = new FakeSsh(createSetupConf("SITE=other"), 0, 0, 0);

            // When, Then
            assertThatThrownBy(() -> run(root, Workspace.Kind.SITE, new ByteArrayOutputStream(),
                    new InstallArgs("prod", true, null), createServer(false), "", false, ssh))
                    .hasMessage("오류: 이 서버(kim@10.88.3.1)는 사이트 other(으)로 설치되었습니다. 이 저장소의 사이트는 demo입니다."
                            + " deploy/servers/prod.conf의 SSH_HOST가 맞는지 확인하세요");
            assertThat(ssh.calls).hasSize(1);
        }

        @Test
        @DisplayName("기록을 읽는 접속이 실패하면(255) 그 종료 코드로 멈춘다")
        void run_readFails_exit255(@TempDir Path root) throws IOException {
            // Given
            createBundle(root.resolve(ServerToolsCommand.SITE_BUNDLE), "KASL_VERSION=1.4.0\n");
            FakeSsh ssh = new FakeSsh("", 255, 0, 0);

            // When, Then
            assertThatThrownBy(() -> run(root, Workspace.Kind.SITE, new ByteArrayOutputStream(),
                    new InstallArgs("prod", true, null), createServer(false), "", false, ssh))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(255));
        }

        @Test
        @DisplayName("번들 보내기가 실패하면 server-setup을 부르지 않고 ssh의 종료 코드로 멈춘다")
        void run_sendFails_stopsBeforeSetup(@TempDir Path root) throws IOException {
            // Given
            createBundle(root.resolve(ServerToolsCommand.SITE_BUNDLE), "KASL_VERSION=1.4.0\n");
            FakeSsh ssh = new FakeSsh("SETUP=missing\n", 0, 255, 0);

            // When, Then
            assertThatThrownBy(() -> run(root, Workspace.Kind.SITE, new ByteArrayOutputStream(),
                    new InstallArgs("prod", true, null), createServer(false), "", false, ssh))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(255));
            assertThat(ssh.calls).hasSize(2);
        }

        @Test
        @DisplayName("번들이 없으면 어디서 받는지 알리고 서버에 닿기 전에 멈춘다")
        void run_noBundle_failsWithHint(@TempDir Path root) {
            // Given
            FakeSsh ssh = FakeSsh.firstInstall();

            // When, Then
            assertThatThrownBy(() -> run(root, Workspace.Kind.SITE, new ByteArrayOutputStream(),
                    new InstallArgs("prod", true, null), createServer(false), "", false, ssh))
                    .hasMessage("오류: 서버 도구 번들이 없습니다: " + root.resolve("build/kasl-dev/share/kasl-infra-server.tar.gz")
                            + " (./kasl이 Gradle의 installKaslDev로 kaslVersion과 같은 버전을 받아 둡니다. 실행 스크립트(./kasl)로 실행하세요)");
            assertThat(ssh.calls).isEmpty();
        }

        @Test
        @DisplayName("--bundle로 준 파일을 작업 폴더에 대해 풀어 쓴다")
        void run_bundleOption_usesGivenFile(@TempDir Path root) throws IOException {
            // Given
            createBundle(root.resolve("other/my-tools.tar.gz"), "KASL_VERSION=1.4.0\n");
            FakeSsh ssh = FakeSsh.firstInstall();

            // When
            int code = run(root, Workspace.Kind.SITE, new ByteArrayOutputStream(),
                    new InstallArgs("prod", true, "other/my-tools.tar.gz"), createServer(false), "", false, ssh);

            // Then
            assertThat(code).isZero();
            assertThat(ssh.calls.get(1)).endsWith("< my-tools.tar.gz");
        }
    }
}
