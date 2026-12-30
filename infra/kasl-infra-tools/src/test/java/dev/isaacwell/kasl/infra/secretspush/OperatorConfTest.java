package dev.isaacwell.kasl.infra.secretspush;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.DevToolException;

/** 운영자 PC의 사람별 설정({@code ~/.kasl/operator.conf}): 이름, 슬롯 형식, {@code ~/} 풀기, 여러 낱말의 CLI. */
class OperatorConfTest {

    private static final Path HOME = Path.of("/home/kim");

    private static OperatorConf parse(String text) {
        return OperatorConf.parse(text, "operator.conf", HOME);
    }

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("네 이름을 읽고 ~/를 홈 폴더로 푼다")
        void parse_allKeys_readsThem() {
            // Given
            String text = """
                    # 주석
                    KEEPASS_FILE=~/vaults/site.kdbx
                    KEEPASS_YUBIKEY=2:12345678
                    KEEPASS_KEY_FILE=/keys/site.key
                    KEEPASSXC_CLI=flatpak run --command=keepassxc-cli org.keepassxc.KeePassXC
                    """;

            // When
            OperatorConf conf = parse(text);

            // Then
            assertThat(conf.keepassFile()).isEqualTo(HOME.resolve("vaults/site.kdbx"));
            assertThat(conf.yubikey()).isEqualTo("2:12345678");
            assertThat(conf.keyFile()).isEqualTo(Path.of("/keys/site.key"));
            assertThat(conf.cli()).containsExactly("flatpak", "run", "--command=keepassxc-cli",
                    "org.keepassxc.KeePassXC");
        }

        @Test
        @DisplayName("빈 값은 없는 것으로 본다")
        void parse_emptyValues_null() {
            // When
            OperatorConf conf = parse("KEEPASS_FILE=\nKEEPASS_YUBIKEY=\nKEEPASS_KEY_FILE=\nKEEPASSXC_CLI=\n");

            // Then
            assertThat(conf).isEqualTo(OperatorConf.empty());
        }

        @Test
        @DisplayName("모르는 이름, 틀린 슬롯, 닫히지 않은 따옴표는 모두 모아 알리고 멈춘다")
        void parse_problems_fails() {
            // When, Then
            assertThatThrownBy(() -> parse("KEEPASS_PASSWORD=x\nKEEPASS_YUBIKEY=3\nKEEPASSXC_CLI=\"C:\\a b\n"))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(1))
                    .hasMessageContaining("모르는 이름입니다: KEEPASS_PASSWORD")
                    .hasMessageContaining("KEEPASS_YUBIKEY는 슬롯 번호(1 또는 2)")
                    .hasMessageContaining("큰따옴표가 닫히지 않았습니다");
        }
    }

    @Nested
    @DisplayName("words 테스트")
    class WordsTest {

        @Test
        @DisplayName("큰따옴표로 묶은 부분은 빈칸이 있어도 한 낱말이고 역빗금은 그대로 둔다")
        void words_quoted_oneWord() {
            // When, Then
            assertThat(OperatorConf.words("\"C:\\Program Files\\KeePassXC\\keepassxc-cli.exe\"")).containsExactly(
                    "C:\\Program Files\\KeePassXC\\keepassxc-cli.exe");
            assertThat(OperatorConf.words("  a   b\tc ")).containsExactly("a", "b", "c");
        }
    }

    @Nested
    @DisplayName("load 테스트")
    class LoadTest {

        @Test
        @DisplayName("파일이 없으면 빈 설정이다")
        void load_missing_empty(@TempDir Path dir) {
            // When, Then
            assertThat(OperatorConf.load(dir.resolve("operator.conf"))).isEqualTo(OperatorConf.empty());
        }

        @Test
        @DisplayName("파일이 있으면 읽는다")
        void load_present_reads(@TempDir Path dir) throws IOException {
            // Given
            Path file = dir.resolve("operator.conf");
            Files.writeString(file, "KEEPASS_YUBIKEY=1\n", StandardCharsets.UTF_8);

            // When, Then
            assertThat(OperatorConf.load(file)
                    .yubikey()).isEqualTo("1");
        }
    }

    @Nested
    @DisplayName("permissionProblems 테스트")
    @DisabledOnOs(OS.WINDOWS)
    class PermissionProblemsTest {

        @Test
        @DisplayName("내 소유이고 나만 쓸 수 있으면 문제가 없다")
        void permissionProblems_ownPrivate_none(@TempDir Path dir) throws IOException {
            // Given
            Path file = Files.writeString(dir.resolve("operator.conf"), "", StandardCharsets.UTF_8);
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));

            // When, Then
            assertThat(OperatorConf.permissionProblems(file, System.getProperty("user.name"))).isEmpty();
        }

        @Test
        @DisplayName("그룹이 쓸 수 있으면 고치는 명령과 함께 알리고, load는 읽지 않는다")
        void permissionProblems_groupWritable_reported(@TempDir Path dir) throws IOException {
            // Given
            Path file = Files.writeString(dir.resolve("operator.conf"), "KEEPASS_YUBIKEY=1\n",
                    StandardCharsets.UTF_8);
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw--w----"));

            // When
            List<String> problems = OperatorConf.permissionProblems(file, System.getProperty("user.name"));

            // Then
            assertThat(problems).containsExactly(file + "를 그룹이나 다른 사용자가 수정할 수 있습니다(수정 방법: chmod go-w " + file + ")");
            assertThatThrownBy(() -> OperatorConf.load(file)).isInstanceOf(DevToolException.class)
                    .hasMessageContaining("chmod go-w " + file);
        }

        @Test
        @DisplayName("다른 사용자의 소유면 고치는 명령과 함께 알린다")
        void permissionProblems_otherOwner_reported(@TempDir Path dir) throws IOException {
            // Given
            Path file = Files.writeString(dir.resolve("operator.conf"), "", StandardCharsets.UTF_8);
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));

            // When
            List<String> problems = OperatorConf.permissionProblems(file, "someone-else");

            // Then
            assertThat(problems).containsExactly(file + "의 소유자가 " + System.getProperty("user.name")
                    + "입니다(수정 방법: sudo chown someone-else " + file + ")");
        }
    }
}
