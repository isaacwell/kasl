package dev.isaacwell.kasl.infra.servers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.DevToolException;

/** 서버 파일(deploy/servers/<별칭>.conf): 키·형식·필수·스위치 조합·WG 주소 중복·별칭 규칙·비슷한 별칭·쓰기 뒤 다시 읽기. */
class ServersConfTest {

    private static final Map<String, String> SITE = Map.of("SITE", "demo");

    private static final String MINIMAL = """
            PRODUCTION=yes
            SIZE=standard
            PROVIDER=lightsail
            WG_ADDRESS=10.88.3.1
            SSH_USER=kim
            """;

    private static void writeServer(Path root, String alias, String text) throws IOException {
        Files.createDirectories(ServersConf.dir(root));
        Files.writeString(ServersConf.file(root, alias), text);
    }

    @Nested
    @DisplayName("check 테스트")
    class CheckTest {

        @Test
        @DisplayName("필수 다섯만 있어도 되고, SSH 주소는 WireGuard 주소, 포트는 22·51820이 기본이다")
        void check_minimal_defaults() {
            // When
            ServersConf.Checked checked = ServersConf.check("prod", MINIMAL, SITE);
            ServersConf.Server server = ServersConf.server("prod", checked.values());

            // Then
            assertThat(checked.problems()).isEmpty();
            assertThat(server.display()).isEqualTo("kim@10.88.3.1");
            assertThat(server.production()).isTrue();
            assertThat(server.wgPort()).isEqualTo(51820);
            assertThat(server.egressPorts()).isEmpty();
        }

        @Test
        @DisplayName("빠진 필수 값, 모르는 이름(SECRETS_GROUP은 --group 안내), 틀린 값마다 문제가 하나씩 나온다")
        void check_badValues_problems() {
            // Given
            String text = """
                    PRODUCTION=maybe
                    SIZE=huge
                    WG_ADDRESS=10.88.300.1
                    SSH_HOST=-oProxyCommand=x
                    SSH_USER=Root
                    SSH_PORT=70000
                    EGRESS_PORTS=6432 0
                    TUNNEL_ADDR=a b
                    SECRETS_GROUP=x
                    """;

            // When
            List<String> problems = ServersConf.check("prod", text, SITE)
                    .problems();

            // Then
            assertThat(problems).containsExactlyInAnyOrder(
                    "알 수 없는 이름입니다: SECRETS_GROUP (비밀 값의 그룹은 <사이트>/<별칭>이고, 다르게 지정하려면 ./kasl ops push secrets의 --group을 사용합니다)",
                    "PROVIDER가 없습니다(클라우드: lightsail 또는 ec2)", "PRODUCTION에는 yes 또는 no만 사용할 수 있습니다: maybe",
                    "SIZE에는 standard 또는 large만 사용할 수 있습니다: huge",
                    "WG_ADDRESS는 10.88.<서버 번호>.1이어야 합니다(서버 번호는 0~255): 10.88.300.1",
                    "SSH_HOST는 호스트 이름이나 IP 주소, ~/.ssh/config의 Host 별칭이어야 합니다(-로 시작하지 않음, 사용자는 SSH_USER에): -oProxyCommand=x",
                    "SSH_USER는 리눅스 사용자 이름이어야 합니다: Root", "SSH_PORT는 1~65535의 포트 번호여야 합니다: 70000",
                    "EGRESS_PORTS에는 1~65535의 포트 번호를 공백으로 나눠 기재합니다: 0",
                    "TUNNEL_ADDR에는 IPv4·IPv6 주소, 대역(CIDR)이나 범위를 쉼표로 나눠 기재합니다(공백 없이): a b");
        }

        @Test
        @DisplayName("자체 장비 값은 site.conf가 EDGE=external·PROXY=external일 때만 있어야 하고 그때는 둘 다 필요하다")
        void check_edgeValues_followSiteSwitch() {
            // Given
            String withEdge = MINIMAL + "EDGE_LISTEN=192.0.2.5:8443\nEDGE_TRUSTED=192.0.2.10\n";
            Map<String, String> external = Map.of("SITE", "demo", "EDGE", "external");

            // When, Then
            assertThat(ServersConf.check("prod", withEdge, SITE)
                    .problems()).singleElement()
                    .asString()
                    .startsWith("site.conf의 EDGE가 external이 아니라((없음)) EDGE_LISTEN·EDGE_TRUSTED를 두지 않습니다");
            assertThat(ServersConf.check("prod", withEdge, external)
                    .problems()).isEmpty();
            assertThat(ServersConf.check("prod", MINIMAL, external)
                    .problems()).hasSize(2)
                    .anyMatch(problem -> problem.startsWith("site.conf가 EDGE=external이라 EDGE_LISTEN("))
                    .anyMatch(problem -> problem.startsWith("site.conf가 EDGE=external이라 EDGE_TRUSTED("));
            assertThat(
                    ServersConf.check("prod", MINIMAL + "EDGE_LISTEN=192.0.2.5:80\nEDGE_TRUSTED=0.0.0.0/0\n", external)
                            .problems())
                    .hasSize(2);
            assertThat(ServersConf
                    .check("prod", MINIMAL + "EDGE_LISTEN=192.0.2.5:8443\nEDGE_TRUSTED=10.0.0.0/12\n", external)
                    .notices()).singleElement()
                    .asString()
                    .startsWith("경고: EDGE_TRUSTED의 10.0.0.0/12 는 /16보다 넓습니다");
        }

        @Test
        @DisplayName("SSH_USER(자기 계정)가 없으면 문제다: 여러 사람이 함께 쓰는 기본 계정이 없다")
        void check_missingSshUser_problem() {
            // When, Then
            assertThat(ServersConf.check("prod", MINIMAL.replace("SSH_USER=kim", "SSH_USER="), SITE)
                    .problems()).containsExactly("SSH_USER가 없습니다(이 서버에서 사용하는 자기 계정)");
        }

        @Test
        @DisplayName("파일 이름이 별칭의 모양이 아니면 문제다")
        void check_badAlias_problem() {
            // When, Then
            assertThat(ServersConf.check("Prod_1", MINIMAL, SITE)
                    .problems()).singleElement()
                    .asString()
                    .startsWith("파일 이름이 별칭의 모양이 아닙니다");
        }
    }

    @Nested
    @DisplayName("checkAll 테스트")
    class CheckAllTest {

        @Test
        @DisplayName("두 서버의 WireGuard 주소가 같으면 두 파일 모두 문제, 운영 서버가 둘이면 알림")
        void checkAll_duplicateWgAndTwoProduction_reported(@TempDir Path root) throws IOException {
            // Given
            writeServer(root, "prod", MINIMAL);
            writeServer(root, "prod2", MINIMAL);
            writeServer(root, "dev", MINIMAL.replace("PRODUCTION=yes", "PRODUCTION=no")
                    .replace("10.88.3.1", "10.88.4.1"));

            // When
            Map<String, ServersConf.Checked> all = ServersConf.checkAll(root, SITE);

            // Then
            assertThat(all.keySet()).containsExactly("dev", "prod", "prod2");
            assertThat(Objects.requireNonNull(all.get("dev"))
                    .problems()).isEmpty();
            assertThat(Objects.requireNonNull(all.get("prod"))
                    .problems()).singleElement()
                    .asString()
                    .startsWith("WG_ADDRESS(10.88.3.1)가 다른 서버(prod, prod2)와 같습니다");
            assertThat(Objects.requireNonNull(all.get("prod2"))
                    .problems()).hasSize(1);
            assertThat(Objects.requireNonNull(all.get("prod"))
                    .notices()).singleElement()
                    .asString()
                    .startsWith("운영 서버(PRODUCTION=yes)가 2대입니다: prod, prod2");
        }
    }

    @Nested
    @DisplayName("require 테스트")
    class RequireTest {

        @Test
        @DisplayName("서버 파일이 하나도 없으면 --from-server와 새로 만드는 법을 안내한다")
        void require_noServers_guides(@TempDir Path root) {
            // When, Then
            assertThatThrownBy(() -> ServersConf.require(root, "prod", SITE))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(1))
                    .hasMessageStartingWith("오류: 등록된 서버가 없습니다(deploy/servers/).")
                    .hasMessageContaining("./kasl ops add server --from-server <자기 계정>@<서버 주소>")
                    .hasMessageContaining("./kasl ops add server <별칭>\n");
        }

        @Test
        @DisplayName("없는 별칭이면 등록된 별칭과 편집 거리 2 이하의 비슷한 별칭을 보인다(자동으로 고치지 않는다)")
        void require_unknownAlias_listsSimilar(@TempDir Path root) throws IOException {
            // Given
            writeServer(root, "prod", MINIMAL);
            writeServer(root, "dev", MINIMAL.replace("10.88.3.1", "10.88.4.1"));

            // When, Then
            assertThatThrownBy(() -> ServersConf.require(root, "prd", SITE)).hasMessage(
                    "오류: 서버 별칭 \"prd\"가 없습니다. 등록된 별칭: dev, prod\n  비슷한 별칭: prod\n"
                            + "  새 서버라면 ./kasl ops add server prd로 만드세요.");
        }

        @Test
        @DisplayName("별칭 자리에 SSH 주소를 주면 별칭으로 부르라고 안내한다")
        void require_sshAddress_guides(@TempDir Path root) {
            // When, Then
            assertThatThrownBy(() -> ServersConf.require(root, "kim@10.88.3.1", SITE)).hasMessage(
                    "오류: 서버 별칭의 형식이 아닙니다: kim@10.88.3.1. 서버는 별칭(예: prod)으로 부릅니다. 이 주소의 서버를 등록하려면:"
                            + " ./kasl ops add server --from-server kim@10.88.3.1");
        }

        @Test
        @DisplayName("그 별칭의 파일에 문제가 있으면 문제와 검사 명령을 보이고 멈춘다")
        void require_badFile_listsProblems(@TempDir Path root) throws IOException {
            // Given
            writeServer(root, "prod", "PRODUCTION=yes\nSSH_USER=kim\nPROVIDER=lightsail\nWG_ADDRESS=10.88.3.1\n");

            // When, Then
            assertThatThrownBy(() -> ServersConf.require(root, "prod", SITE)).hasMessage(
                    "오류: deploy/servers/prod.conf에 문제가 있습니다:\n  [문제] SIZE가 없습니다(서버 규모: standard 또는 large)\n"
                            + "  수정한 뒤 ./kasl ops check site-conf로 확인하세요.");
        }
    }

    @Nested
    @DisplayName("write 테스트")
    class WriteTest {

        @Test
        @DisplayName("쓴 파일을 다시 읽으면 같은 값이고 문제가 없다. 이름마다 주석이 있다")
        void write_values_readBack(@TempDir Path root) throws IOException {
            // Given
            Map<String, String> values = new LinkedHashMap<>();
            values.put("PRODUCTION", "no");
            values.put("SSH_USER", "kim");
            values.put("SIZE", "large");
            values.put("PROVIDER", "ec2");
            values.put("WG_ADDRESS", "10.88.5.1");
            values.put("EGRESS_PORTS", "6432 2525");

            // When
            ServersConf.write(root, "staging-2", values);
            ServersConf.Server server = ServersConf.require(root, "staging-2", SITE);
            String text = Files.readString(ServersConf.file(root, "staging-2"));

            // Then
            assertThat(server)
                    .isEqualTo(new ServersConf.Server("staging-2", false, "10.88.5.1", "kim", 22, "large", "ec2",
                            "10.88.5.1", 51820, "", "", List.of("6432", "2525"), ""));
            assertThat(text).contains("# 운영 서버인가: yes | no", "\nSSH_HOST=\n", "\nTUNNEL_ADDR=\n")
                    .doesNotContain("SECRETS_GROUP");
        }
    }

    @Nested
    @DisplayName("similar 테스트")
    class SimilarTest {

        @Test
        @DisplayName("편집 거리(Levenshtein)가 2 이하인 별칭만 비슷한 별칭으로 고른다")
        void similar_aliases_withinTwoEdits() {
            // When, Then
            assertThat(ServersConf.distance("prd", "prod")).isEqualTo(1);
            assertThat(ServersConf.distance("dev", "prod")).isEqualTo(4);
            assertThat(ServersConf.similar("stage", List.of("stages", "prod", "stag"))).containsExactly("stages",
                    "stag");
        }
    }
}
