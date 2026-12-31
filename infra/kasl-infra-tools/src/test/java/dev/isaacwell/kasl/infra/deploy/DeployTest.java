package dev.isaacwell.kasl.infra.deploy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.github.luben.zstd.ZstdInputStream;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Pipeline;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.release.ReleaseStore;
import dev.isaacwell.kasl.infra.servers.ServerInfo;
import dev.isaacwell.kasl.infra.servers.ServersConf;

/** 운영자 PC의 deploy: 인자 해석, 서버에 보내는 명령줄, 확인 답 읽기, 이미지 전송. 서버에는 닿지 않는다. */
class DeployTest {

    private static DeployArgs parse(String... args) {
        return DeployArgs.parse(List.of(args), () -> "demo");
    }

    private static ServersConf.Server createServer(boolean production) {
        return ServersConf.server("prod",
                Map.of("PRODUCTION", production ? "yes" : "no", "SIZE", "standard", "PROVIDER",
                        "lightsail", "WG_ADDRESS", "10.88.3.1", "SSH_USER", "kim"));
    }

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("인자가 둘보다 적으면 사용법과 종료 코드 2")
        void parse_tooFewArgs_usage() {
            // When, Then
            assertThatThrownBy(() -> parse("prod")).isInstanceOfSatisfying(DevToolException.class,
                    e -> assertThat(e.exitCode()).isEqualTo(2))
                    .hasMessage("사용법: ./kasl ops deploy <서버 별칭> <이미지> [--maintenance] [--db-image <DB 이미지>]"
                            + " [--concurrent-statement-timeout <시간>] [--yes]");
        }

        @Test
        @DisplayName("선택 인자를 모두 읽는다")
        void parse_allOptions_readsThem() {
            // When
            DeployArgs args = parse("prod", "localhost/demo:1.4.0", "--maintenance", "--db-image",
                    "localhost/demo-db:1.4.0", "--concurrent-statement-timeout", "2h", "--yes");

            // Then
            assertThat(args).isEqualTo(new DeployArgs("prod", "demo", "localhost/demo:1.4.0", true,
                    "localhost/demo-db:1.4.0", "2h", true));
            assertThat(args.dbImageWellFormed()).isTrue();
        }

        @Test
        @DisplayName("모르는 인자, 틀린 시간, 빠진 DB 이미지는 까닭을 알리고 종료 코드 1")
        void parse_badOptions_fail() {
            // When, Then
            assertThatThrownBy(() -> parse("prod", "img", "--force")).hasMessage("오류: 모르는 인자: --force")
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(1));
            assertThatThrownBy(() -> parse("prod", "img", "--concurrent-statement-timeout", "90s"))
                    .hasMessage("오류: --concurrent-statement-timeout은 90m, 2h처럼 분(m)이나 시간(h)의 정수여야 합니다");
            assertThatThrownBy(() -> parse("prod", "img", "--concurrent-statement-timeout", "0m"))
                    .hasMessage("오류: --concurrent-statement-timeout은 90m, 2h처럼 분(m)이나 시간(h)의 정수여야 합니다");
            assertThatThrownBy(() -> parse("prod", "img", "--db-image")).hasMessage(
                    "오류: --db-image에 이미지 이름이 없습니다");
        }

        @Test
        @DisplayName("선택 인자를 다 읽은 뒤에 이미지 이름의 모양을 보고, 사이트 코드(site.conf)는 인자가 모두 맞을 때만 읽는다")
        void parse_badImage_failsBeforeReadingSite() {
            // Given
            Supplier<String> site = () -> {
                throw new AssertionError("인자가 틀렸는데 site.conf를 읽었습니다");
            };

            // When, Then
            assertThatThrownBy(() -> DeployArgs.parse(List.of("prod", "img", "--bogus"), site)).hasMessage(
                    "오류: 모르는 인자: --bogus");
            assertThatThrownBy(() -> DeployArgs.parse(List.of("prod", "img;rm"), site)).hasMessage(
                    "오류: 이미지 이름의 형식이 올바르지 않습니다: img;rm");
        }

        @Test
        @DisplayName("DB 이미지는 localhost/<사이트>-db:<버전> 모양만 받는다")
        void dbImageWellFormed_otherSite_false() {
            // When, Then
            assertThat(parse("prod", "i", "--db-image", "localhost/other-db:1").dbImageWellFormed()).isFalse();
            assertThat(parse("prod", "i", "--db-image", "localhost/demo-db:1 x").dbImageWellFormed()).isFalse();
        }
    }

    @Nested
    @DisplayName("runCommand 테스트")
    class RunCommandTest {

        @Test
        @DisplayName("선택 인자가 없으면 그 자리의 빈칸이 남는다")
        void runCommand_noOptions_keepsEmptySlots() {
            // Given
            DeployArgs args = parse("prod", "localhost/demo:1.4.0");

            // When, Then
            assertThat(args.loadCommand()).isEqualTo("sudo -u kasl -H /opt/kasl/tools/kasl-deploy load demo");
            assertThat(args.runCommand("sha256:abc", null)).isEqualTo(
                    "sudo -u kasl -H /opt/kasl/tools/kasl-deploy run demo localhost/demo:1.4.0 --expect-id sha256:abc   ");
        }

        /** 서버 명령은 kasl 사용자로 /opt/kasl/tools/의 도구만 부르고, env로 환경 변수(KASL_INVOKER 등)를 끼워 넣지 않는다. */
        @Test
        @DisplayName("서버에 보내는 모든 명령줄은 sudo -u kasl -H /opt/kasl/tools/로 시작하고 env 낱말과 KASL_INVOKER가 없다")
        void remoteCommands_allOptions_followSudoRule() {
            // Given
            DeployArgs args = parse("prod", "localhost/demo:1.4.0", "--maintenance", "--db-image",
                    "localhost/demo-db:1.4.0", "--concurrent-statement-timeout", "2h");

            // When
            List<String> remote = List.of(args.loadCommand(), args.runCommand("sha256:i", "sha256:d"),
                    parse("prod", "localhost/demo:1.4.0").runCommand("sha256:i", null),
                    ServerInfo.command("demo"));

            // Then
            assertThat(remote).allSatisfy(line -> {
                // 서버의 셸이 실행했다는 표시(고정된 글자만 찍는다)는 도구를 부르는 것이 아니라 떼고 본다
                assertThat(line.replaceFirst("^echo SHELL=ran; ", "")).startsWith("sudo -u kasl -H /opt/kasl/tools/")
                        .doesNotContain("KASL_INVOKER");
                assertThat(line.split(" ")).doesNotContain("env");
            });
        }

        @Test
        @DisplayName("받은 차례와 상관없이 점검, DB 이미지, 문장 한도의 순서로 붙인다")
        void runCommand_allOptions_bashOrder() {
            // Given
            DeployArgs args = parse("prod", "localhost/demo:1.4.0", "--concurrent-statement-timeout", "90m",
                    "--db-image", "localhost/demo-db:1.4.0", "--maintenance");

            // When, Then
            assertThat(args.runCommand("i1", "d1")).isEqualTo("sudo -u kasl -H /opt/kasl/tools/kasl-deploy run demo"
                    + " localhost/demo:1.4.0 --expect-id i1 --maintenance --db-image localhost/demo-db:1.4.0"
                    + " --expect-db-id d1 --concurrent-statement-timeout 90m");
        }

        @Test
        @DisplayName("SSH가 끊겼을 때의 안내는 다시 배포하기 전에 서버에서 결과를 보는 명령을 준다")
        void disconnected_guide_showsStatusBeforeRedeploy() {
            // When
            List<String> lines = DeployCommand.disconnected(parse("prod", "localhost/demo:1.4.0"), createServer(true),
                    false);

            // Then
            assertThat(lines).containsSubsequence("SSH 연결이 끊겼습니다. 서버는 시작한 배포를 끝까지 계속합니다.",
                    "       ssh kim@10.88.3.1", "       kasl-deploy status demo", "       maint off demo",
                    "     시작하지 못했거나 실패했으면 이 명령을 다시 실행합니다.");
        }

        @Test
        @DisplayName("무중단 배포 중에 SSH가 끊겼으면 점검 모드를 비활성화하라고 안내하지 않는다")
        void disconnected_zeroDowntime_doesNotMentionMaintenance() {
            // When
            List<String> lines = DeployCommand.disconnected(parse("prod", "localhost/demo:1.4.0"), createServer(true),
                    true);

            // Then
            assertThat(lines).contains("       kasl-deploy status demo")
                    .noneMatch(line -> line.contains("maint off"));
        }

        @Test
        @DisplayName("무중단 배포의 서버면 요약에 방식을 표시하고, 규모가 large가 아니거나 방식을 변경한 첫 배포에 --maintenance가 없으면 멈춘다")
        void verifyStrategy_blueGreen_rules() {
            // Given
            String large = "SETUP=present\nSETUP_SIZE=large\nCURRENT_IMAGE=localhost/demo:1.3.0\nDEPLOY_STRATEGY=blue-green\n";
            ServerInfo running = ServerInfo.parse(large + "APP_LAYOUT=blue-green\nACTIVE_COLOR=blue\n");
            ServerInfo changing = ServerInfo.parse(large + "APP_LAYOUT=single\n");
            DeployArgs plain = parse("prod", "localhost/demo:1.4.0");
            DeployArgs maintenance = parse("prod", "localhost/demo:1.4.0", "--maintenance");

            // When, Then
            plain.verifyStrategy(running);
            maintenance.verifyStrategy(changing);
            plain.verifyStrategy(ServerInfo.parse(large.replace("localhost/demo:1.3.0", "") + "APP_LAYOUT=single\n"));
            assertThatThrownBy(() -> plain.verifyStrategy(changing)).hasMessageContaining("--maintenance로 다시 배포하세요");
            assertThatThrownBy(() -> maintenance.verifyStrategy(ServerInfo.parse(large.replace("large", "standard"))))
                    .hasMessageContaining("규모 large");
            assertThat(plain.zeroDowntime(running)).isTrue();
            assertThat(maintenance.zeroDowntime(running)).isFalse();
            assertThat(plain.summary("i", createServer(true), "d", running, ""))
                    .contains("  배포 방식            무중단(지금 요청을 받는 앱: blue). 확인이 통과하면 바로");
            assertThat(maintenance.summary("i", createServer(true), "d", changing, ""))
                    .contains("  배포 방식            점검 모드(배포 방식을 변경한 뒤 첫 배포: blue-green)");
        }

        @Test
        @DisplayName("요약에 서버(별칭, 주소, 운영 여부, 도메인)와 서버의 지금 이미지 → 이번 이미지를 보인다")
        void summary_server_showsServerAndImages() {
            // Given
            ServerInfo info = ServerInfo.parse("""
                    KASL_VERSION=1.4.0
                    SETUP=present
                    CURRENT_IMAGE=localhost/demo:1.3.0
                    SITE_CONF_SHA256=abc
                    """);

            // When
            List<String> lines = parse("prod", "localhost/demo:1.4.0", "--maintenance").summary("sha256:1",
                    createServer(true), "www.example.org", info, "abc");

            // Then
            assertThat(lines.subList(0, 8)).containsExactly("배포할 내용", "  사이트               demo (www.example.org)",
                    "  서버                 prod (kim@10.88.3.1, 운영 서버)", "  지금 배포된 이미지   localhost/demo:1.3.0",
                    "  이번 이미지          localhost/demo:1.4.0", "  이번 이미지의 id     sha256:1", "  DB 이미지            그대로",
                    "  선택한 옵션          --maintenance");
            assertThat(lines).noneMatch(line -> line.startsWith("경고:"));
        }

        @Test
        @DisplayName("이번 버전이 서버의 지금 버전보다 낮거나 서버의 site.conf가 다르면 경고 줄을 더한다(막지는 않는다)")
        void summary_lowerVersionAndSiteConfDiffers_warns() {
            // Given
            ServerInfo info = ServerInfo
                    .parse("SETUP=present\nCURRENT_IMAGE=localhost/demo:1.5.0\nSITE_CONF_SHA256=abc\n");

            // When
            List<String> lines = parse("prod", "localhost/demo:1.4.0").summary("sha256:1", createServer(false), "d",
                    info,
                    "def");

            // Then
            assertThat(lines).anyMatch(line -> line.startsWith("경고: 이번 버전(1.4.0)이 서버의 지금 버전(1.5.0)보다 낮습니다"))
                    .anyMatch(line -> line.startsWith("경고: 서버의 site.conf가 이 저장소의 deploy/site.conf와 다릅니다"))
                    .contains("  사이트               demo (d)", "  서버                 prod (kim@10.88.3.1, 운영 아님)");
        }

        @Test
        @DisplayName("서버에 배포된 이미지가 없으면 첫 배포라고 보인다")
        void summary_firstDeploy_saysSo() {
            // When
            List<String> lines = parse("prod", "localhost/demo:1.4.0").summary("i", createServer(false), "d",
                    ServerInfo.parse("SETUP=present\nCURRENT_IMAGE=\n"), "x");

            // Then
            assertThat(lines).contains("  지금 배포된 이미지   없음(첫 배포)");
        }
    }

    @Nested
    @DisplayName("send 테스트")
    class SendTest {

        @Test
        @DisplayName("보내는 쪽의 출력을 표준 zstd 프레임으로 압축해 받는 쪽에 그대로 넘긴다")
        void send_ok_receiverGetsZstdStream(@TempDir Path dir) throws IOException {
            // Given
            Path received = dir.resolve("received.zst");
            int size = 3_000_000;

            // When
            Pipeline.Result result = ImageTransfer.send(TransferHelper.command("emit", Integer.toString(size), "0"),
                    TransferHelper.command("receive", received.toString(), "0"));

            // Then
            assertThat(result.exitCodes()).containsExactly(0, 0, 0);
            byte[] compressed = Files.readAllBytes(received);
            assertThat(compressed.length).isLessThan(size);
            try (InputStream in = new ZstdInputStream(new ByteArrayInputStream(compressed))) {
                assertThat(in.readAllBytes()).isEqualTo(TransferHelper.payload(size));
            }
        }

        @Test
        @DisplayName("받는 쪽이 실패하면 그 종료 코드가 결과다(pipefail: 0이 아닌 마지막 값)")
        void send_receiverFails_receiverCode() {
            // When
            Pipeline.Result result = ImageTransfer.send(TransferHelper.command("emit", "5000000", "0"),
                    TransferHelper.command("reject", "255"));

            // Then
            assertThat(result.ok()).isFalse();
            assertThat(result.exitCode()).isEqualTo(255);
        }

        @Test
        @DisplayName("보내는 쪽만 실패하면 그 종료 코드가 결과다")
        void send_senderFails_senderCode(@TempDir Path dir) {
            // When
            Pipeline.Result result = ImageTransfer.send(TransferHelper.command("emit", "10", "125"),
                    TransferHelper.command("receive", dir.resolve("r").toString(), "0"));

            // Then
            assertThat(result.exitCodes()).containsExactly(125, 0, 0);
            assertThat(result.exitCode()).isEqualTo(125);
        }
    }

    @Nested
    @DisplayName("ReleaseIds 테스트")
    class ReleaseIdsTest {

        private static final String APP_ID = "a".repeat(64);

        private static final String DB_ID = "d".repeat(64);

        /** 보관소에 release load가 둔 것과 같은 모양의 정상 릴리스 기록을 둔다. 덧붙인 줄이 같은 이름을 덮는다. */
        private static ReleaseStore createStore(Path dir, String... overrides) throws IOException {
            ReleaseStore store = new ReleaseStore(dir.resolve("store"));
            Path release = Files.createDirectories(store.releaseDir("demo", "1.4.0"));
            Map<String, String> values = new LinkedHashMap<>();
            values.put("SITE", "demo");
            values.put("TAG", "v1.4.0");
            values.put("IMAGE", "localhost/demo:1.4.0");
            values.put("IMAGE_ID", APP_ID);
            values.put("DIRTY", "0");
            values.put("SKIP_BUILD", "0");
            values.put("FRONTEND_CLEAN", "1");
            values.put("SKIP_IMAGE_SBOM", "0");
            values.put("SBOM_BACKEND", "b.cdx.json");
            values.put("SBOM_FRONTEND", "f.cdx.json");
            values.put("SBOM_IMAGE", "i.cdx.json");
            values.put("DB_IMAGE", "localhost/demo-db:1.4.0");
            values.put("DB_IMAGE_ID", DB_ID);
            for (String override : overrides) {
                values.put(override.substring(0, override.indexOf('=')), override.substring(override.indexOf('=') + 1));
            }
            List<String> lines = new ArrayList<>();
            values.forEach((key, value) -> lines.add(key + "=" + value));
            Files.write(release.resolve(ReleaseStore.RECORD), lines);
            return store;
        }

        @Test
        @DisplayName("이 PC의 이미지 id가 기록과 같으면 서버에 보낼 id는 기록의 값이다")
        void expected_sameIds_returnsRecordIds(@TempDir Path dir) throws IOException {
            // Given
            ReleaseStore store = createStore(dir);
            DeployArgs args = parse("prod", "localhost/demo:1.4.0", "--db-image", "localhost/demo-db:1.4.0");

            // When
            ReleaseIds ids = ReleaseIds.expected(store, args, "1.4.0", APP_ID, DB_ID);

            // Then
            assertThat(args.runCommand(ids.imageId(), ids.dbImageId())).contains("--expect-id " + APP_ID)
                    .contains("--expect-db-id " + DB_ID);
        }

        @Test
        @DisplayName("이 PC의 이미지 id가 릴리스 기록과 다르면(같은 태그로 다시 빌드함) 보내기 전에 멈춘다")
        void expected_differentImageId_fails(@TempDir Path dir) throws IOException {
            // Given
            ReleaseStore store = createStore(dir);
            DeployArgs args = parse("prod", "localhost/demo:1.4.0");

            // When, Then
            assertThatThrownBy(() -> ReleaseIds.expected(store, args, "1.4.0", "b".repeat(64), null))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(1))
                    .hasMessageStartingWith("오류: 이 PC의 이미지 id가 릴리스 기록과 다릅니다: localhost/demo:1.4.0");
        }

        @Test
        @DisplayName("이 PC의 DB 이미지 id가 기록과 다르면 멈춘다")
        void expected_differentDbImageId_fails(@TempDir Path dir) throws IOException {
            // Given
            ReleaseStore store = createStore(dir);
            DeployArgs args = parse("prod", "localhost/demo:1.4.0", "--db-image", "localhost/demo-db:1.4.0");

            // When, Then
            assertThatThrownBy(() -> ReleaseIds.expected(store, args, "1.4.0", APP_ID, "e".repeat(64)))
                    .hasMessageStartingWith("오류: 이 PC의 DB 이미지 id가 릴리스 기록과 다릅니다: localhost/demo-db:1.4.0");
        }

        @Test
        @DisplayName("DB 이미지를 보내는데 기록에 DB 이미지가 없으면 멈춘다")
        void expected_dbImageNotInRecord_fails(@TempDir Path dir) throws IOException {
            // Given
            ReleaseStore store = createStore(dir, "DB_IMAGE=", "DB_IMAGE_ID=");
            DeployArgs args = parse("prod", "localhost/demo:1.4.0", "--db-image", "localhost/demo-db:1.4.0");

            // When, Then
            assertThatThrownBy(() -> ReleaseIds.expected(store, args, "1.4.0", APP_ID, DB_ID))
                    .hasMessageStartingWith("오류: 릴리스 기록의 DB 이미지(없음)가 서버로 보낼 DB 이미지와 다릅니다");
        }

        @Test
        @DisplayName("보관소에 그 버전의 릴리스 기록이 없으면 release load를 안내하며 멈춘다")
        void expected_noRecord_fails(@TempDir Path dir) {
            // Given
            ReleaseStore store = new ReleaseStore(dir.resolve("store"));
            DeployArgs args = parse("prod", "localhost/demo:1.4.0");

            // When, Then
            assertThatThrownBy(() -> ReleaseIds.expected(store, args, "1.4.0", APP_ID, null))
                    .hasMessageStartingWith("오류: demo 1.4.0의 릴리스 기록이 이 PC의 보관소에 없습니다: ")
                    .hasMessageEndingWith("(그 버전의 릴리스 파일로 ./kasl release load를 먼저 실행하세요)");
        }

        @Test
        @DisplayName("기록이 검사용 릴리스(DIRTY)면 멈춘다")
        void expected_testBuildRecord_fails(@TempDir Path dir) throws IOException {
            // Given
            ReleaseStore store = createStore(dir, "DIRTY=1");
            DeployArgs args = parse("prod", "localhost/demo:1.4.0");

            // When, Then
            assertThatThrownBy(() -> ReleaseIds.expected(store, args, "1.4.0", APP_ID, null))
                    .hasMessageStartingWith("오류: 검사용으로 만든 릴리스의 기록입니다");
        }

        @Test
        @DisplayName("기록의 이미지 이름이 보내려는 이미지와 다르면 멈춘다")
        void expected_differentImageName_fails(@TempDir Path dir) throws IOException {
            // Given
            ReleaseStore store = createStore(dir, "IMAGE=localhost/other:1.4.0");
            DeployArgs args = parse("prod", "localhost/demo:1.4.0");

            // When, Then
            assertThatThrownBy(() -> ReleaseIds.expected(store, args, "1.4.0", APP_ID, null))
                    .hasMessageStartingWith("오류: 릴리스 기록의 이미지(localhost/other:1.4.0)가 서버로 보낼 이미지와 다릅니다");
        }
    }

    @Nested
    @DisplayName("SbomTransfer 테스트")
    class SbomTransferTest {

        private static ReleaseStore createStore(Path dir, String... kinds) throws IOException {
            ReleaseStore store = new ReleaseStore(dir.resolve("store"));
            Path release = Files.createDirectories(store.releaseDir("demo", "1.4.0"));
            List<String> lines = new ArrayList<>();
            for (String kind : kinds) {
                Files.writeString(release.resolve(kind + ".cdx.json"), "{\"components\":[]}");
                String key = "SBOM_" + kind.toUpperCase(Locale.ROOT)
                        .replace('-', '_');
                lines.add(key + "=demo-1.4.0.sbom-" + kind + ".cdx.json");
            }
            Files.write(release.resolve(ReleaseStore.RECORD), lines);
            return store;
        }

        @Test
        @DisplayName("이미지 이름의 태그가 버전이다(다이제스트가 붙어도)")
        void version_image_returnsTag() {
            // When, Then
            assertThat(SbomTransfer.version("localhost/demo:1.4.0")).isEqualTo("1.4.0");
            assertThat(SbomTransfer.version("localhost:5000/demo:1.4.0@sha256:" + "a".repeat(64))).isEqualTo("1.4.0");
            assertThatThrownBy(() -> SbomTransfer.version("localhost:5000/demo")).hasMessage(
                    "오류: 이미지 이름에 버전(태그)이 없습니다: localhost:5000/demo");
        }

        @Test
        @DisplayName("보관소에 백엔드·프론트·이미지 SBOM이 모두 있어야 하고, 빠지면 release load를 안내하며 멈춘다")
        void find_missingKind_fails(@TempDir Path dir) throws IOException {
            // Given
            ReleaseStore store = createStore(dir, "backend", "frontend");

            // When, Then
            assertThatThrownBy(() -> SbomTransfer.find(store, "demo", "1.4.0"))
                    .hasMessageStartingWith("오류: demo 1.4.0의 SBOM(image)이 이 PC의 보관소에 없습니다: ")
                    .hasMessageEndingWith("(그 버전의 릴리스 파일로 ./kasl release load를 먼저 실행하세요)");
        }

        @Test
        @DisplayName("종류마다 서버의 kasl-deploy sbom에 파일을 표준 입력으로 보낸다(DB 이미지도 있으면)")
        void send_allKinds_sendsEachWithServerCommand(@TempDir Path dir) throws IOException {
            // Given
            ReleaseStore store = createStore(dir, "backend", "frontend", "image", "db-image");
            List<String> sent = new ArrayList<>();

            // When
            SbomTransfer.send(SbomTransfer.find(store, "demo", "1.4.0"), "demo", "1.4.0", (command, file) -> {
                sent.add(command + " < " + file.getFileName());
                return new ProcResult("ssh", 0, "", "", false);
            });

            // Then
            assertThat(sent).containsExactly(
                    "sudo -u kasl -H /opt/kasl/tools/kasl-deploy sbom demo 1.4.0 backend < backend.cdx.json",
                    "sudo -u kasl -H /opt/kasl/tools/kasl-deploy sbom demo 1.4.0 frontend < frontend.cdx.json",
                    "sudo -u kasl -H /opt/kasl/tools/kasl-deploy sbom demo 1.4.0 image < image.cdx.json",
                    "sudo -u kasl -H /opt/kasl/tools/kasl-deploy sbom demo 1.4.0 db-image < db-image.cdx.json");
        }
    }
}
