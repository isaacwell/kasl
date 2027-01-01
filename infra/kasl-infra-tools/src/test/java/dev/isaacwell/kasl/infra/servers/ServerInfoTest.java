package dev.isaacwell.kasl.infra.servers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.ProcResult;

/** 서버가 알려 주는 자기 정보(kasl-deploy info): 읽기, 버전 대조, 신원 대조. */
class ServerInfoTest {

    private static ServersConf.Server createServer(boolean production) {
        return ServersConf.server("prod", Map.of("PRODUCTION", production ? "yes" : "no", "SIZE", "standard",
                "PROVIDER", "lightsail", "WG_ADDRESS", "10.88.3.1", "SSH_USER", "kim"));
    }

    private static ServerInfo createInfo(String site, String name, String production) {
        return ServerInfo.parse("KASL_VERSION=1.4.0\nSETUP=present\nSETUP_SITE=" + site + "\nSETUP_NAME=" + name
                + "\nSETUP_PRODUCTION=" + production + "\n");
    }

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("버전, 기록(SETUP_ 줄), 지금 이미지, site.conf의 sha256을 읽고 모르는 줄은 건너뛴다")
        void parse_output_readsAll() {
            // Given
            String output = """
                    KASL_VERSION=0.1.0
                    COMMIT=abc
                    SETUP=present
                    SETUP_SITE=demo
                    SETUP_EDGE_MODE=listen
                    CURRENT_IMAGE=localhost/demo:1.4.0
                    SITE_CONF_SHA256=ff
                    있음  a.b  x
                    """;

            // When
            ServerInfo info = ServerInfo.parse(output);

            // Then
            assertThat(info).isEqualTo(new ServerInfo("0.1.0", true, Map.of("SITE", "demo", "EDGE_MODE", "listen"),
                    "localhost/demo:1.4.0", "ff", ServerInfo.Deployment.SINGLE));
        }

        @Test
        @DisplayName("무중단 배포의 서버는 배포 방식, 앱 유닛의 상태, 요청을 받는 색을 알린다. 모르는 이름은 무시한다")
        void parse_blueGreen_readsDeployment() {
            // When
            ServerInfo info = ServerInfo.parse(
                    "SETUP=present\nDEPLOY_STRATEGY=blue-green\nAPP_LAYOUT=single\nACTIVE_COLOR=green\nNEXT_VERSION_KEY=x\n");

            // Then
            assertThat(info.deployment()).isEqualTo(new ServerInfo.Deployment("blue-green", "single", "green"));
            assertThat(info.deployment()
                    .changing()).isTrue();
        }

        @Test
        @DisplayName("서버의 setup.conf를 바로 읽은 출력: 없으면 SETUP=missing")
        void parseSetupConf_missingOrPresent() {
            // When, Then
            assertThat(ServerInfo.parseSetupConf("SETUP=missing\n")
                    .setupPresent()).isFalse();
            assertThat(ServerInfo.parseSetupConf("# 주석\nSITE=demo\nNAME=prod\n")
                    .setupValue("NAME")).isEqualTo("prod");
        }

        @Test
        @DisplayName("기록에서 서버 파일의 값을 만든다: 기본 포트는 비우고, 자체 장비 값은 listen일 때만")
        void serverFileValues_record_mapsKeys() {
            // Given
            ServerInfo info = ServerInfo.parse("""
                    SETUP=present
                    SETUP_WG_PORT=51820
                    SETUP_EDGE_MODE=direct
                    SETUP_EDGE_LISTEN=1.2.3.4:8443
                    SETUP_EGRESS_EXTRA_PORTS=6432
                    """);

            // When
            Map<String, String> values = info.serverFileValues();

            // Then
            assertThat(values).containsEntry("WG_PORT", "")
                    .containsEntry("EDGE_LISTEN", "")
                    .containsEntry("EGRESS_PORTS", "6432");
        }
    }

    @Nested
    @DisplayName("from 테스트")
    class FromTest {

        @Test
        @DisplayName("ssh가 접속하지 못하면(255) 그 종료 코드로 멈추고, 그 밖의 실패(info를 모르는 서버 도구 등)는 빈 정보다")
        void from_sshFailedOrOldTools() {
            // When, Then
            assertThatThrownBy(() -> ServerInfo.from(new ProcResult("ssh", 255, "", "", false)))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(255));
            assertThat(ServerInfo.from(new ProcResult("ssh", 2, "SHELL=ran\n사용법", "", false))
                    .setupPresent()).isFalse();
        }

        @Test
        @DisplayName("접속했는데 서버의 셸이 명령을 실행하지 않았으면(임시 비밀번호를 바꾸기 전) 서버 도구 설치가 아니라 새 비밀번호를 정하라고 알린다")
        void from_shellDidNotRun_tellsToSetPassword() {
            // When, Then
            assertThatThrownBy(() -> ServerInfo.from(new ProcResult("ssh", 1, "", "", false)))
                    .isInstanceOf(DevToolException.class)
                    .hasMessageContaining("새 비밀번호를 정한 뒤 다시 실행하세요")
                    .hasMessageNotContaining("설치하세요");
        }
    }

    @Nested
    @DisplayName("verifyVersion 테스트")
    class VerifyVersionTest {

        @Test
        @DisplayName("같은 버전이면 지나가고, 다르거나 모르면 서버 도구를 먼저 설치하라며 종료 코드 1로 멈춘다")
        void verifyVersion_sameDifferentUnknown() {
            // Given
            ServerInfo same = ServerInfo.parse("KASL_VERSION=1.4.0\n");
            ServerInfo older = ServerInfo.parse("KASL_VERSION=1.3.0\n");
            ServerInfo unknown = ServerInfo.parse("COMMIT=abc\n");

            // When, Then
            same.verifyVersion("1.4.0", "prod");
            assertThatThrownBy(() -> older.verifyVersion("1.4.0", "prod"))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(1))
                    .hasMessage("오류: 서버 도구의 버전(1.3.0)이 배포하는 KASL 버전(1.4.0)과 다릅니다. 서버 도구를 먼저 설치하세요:"
                            + " ./kasl ops install server-tools prod");
            assertThatThrownBy(() -> unknown.verifyVersion("1.4.0", "prod"))
                    .hasMessageStartingWith("오류: 서버 도구의 버전을 알 수 없습니다");
        }
    }

    @Nested
    @DisplayName("verifyIdentity 테스트")
    class VerifyIdentityTest {

        @Test
        @DisplayName("사이트·별칭·운영 여부가 모두 같으면 지나간다")
        void verifyIdentity_same_passes() {
            // When, Then
            createInfo("demo", "prod", "yes").verifyIdentity("demo", createServer(true));
        }

        @Test
        @DisplayName("다른 사이트로 설치된 서버면 서버 파일의 SSH_HOST를 확인하라며 멈춘다")
        void verifyIdentity_otherSite_fails() {
            // When, Then
            assertThatThrownBy(() -> createInfo("other", "prod", "yes").verifyIdentity("demo", createServer(true)))
                    .hasMessage("오류: 이 서버(kim@10.88.3.1)는 사이트 other(으)로 설치되었습니다. 이 저장소의 사이트는 demo입니다."
                            + " deploy/servers/prod.conf의 SSH_HOST가 맞는지 확인하세요");
        }

        @Test
        @DisplayName("다른 별칭으로 설치된 서버면 기록을 다시 받거나 이름을 바꾸는 법을 안내하며 멈춘다")
        void verifyIdentity_otherName_fails() {
            // When, Then
            assertThatThrownBy(() -> createInfo("demo", "dev", "yes").verifyIdentity("demo", createServer(true)))
                    .hasMessageStartingWith("오류: 이 서버(kim@10.88.3.1)는 dev(으)로 설치되었습니다(별칭 prod로 불렀습니다).")
                    .hasMessageContaining("./kasl ops add server --from-server kim@10.88.3.1")
                    .hasMessageContaining("./kasl ops install server-tools prod");
        }

        @Test
        @DisplayName("운영 여부가 다르면 멈춘다(운영 서버를 개발 서버로 알고 --yes로 보내는 일을 막는다)")
        void verifyIdentity_productionDiffers_fails() {
            // When, Then
            assertThatThrownBy(() -> createInfo("demo", "prod", "yes").verifyIdentity("demo", createServer(false)))
                    .hasMessageStartingWith(
                            "오류: 이 서버(kim@10.88.3.1)의 기록은 PRODUCTION=yes인데 deploy/servers/prod.conf는 PRODUCTION=no입니다.");
        }

        @Test
        @DisplayName("기록이 없으면(서버 도구 설치 전 등) 서버 도구를 먼저 설치하라며 멈춘다")
        void verifyIdentity_noRecord_fails() {
            // When, Then
            assertThatThrownBy(() -> ServerInfo.parse("")
                    .verifyIdentity("demo", createServer(false)))
                    .hasMessageEndingWith("서버 도구를 먼저 설치하세요: ./kasl ops install server-tools prod");
        }
    }
}
