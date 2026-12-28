package dev.isaacwell.kasl.infra.secretspush;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Os;

/** {@code keepassxc-cli}를 찾는 차례와 보관소를 여는 선택. 실제 도구는 부르지 않는다. */
class KeePassCliTest {

    @Nested
    @DisplayName("find 테스트")
    class FindTest {

        @Test
        @DisplayName("설정의 KEEPASSXC_CLI가 PATH보다 앞선다")
        void find_configured_wins() {
            // When
            List<String> command = KeePassCli.find(List.of("flatpak", "run"), Os.LINUX,
                    name -> Optional.of(Path.of("/usr/bin/" + name)), path -> true);

            // Then
            assertThat(command).containsExactly("flatpak", "run");
        }

        @Test
        @DisplayName("PATH에 있으면 이름으로 부른다")
        void find_onPath_name() {
            // When
            List<String> command = KeePassCli.find(List.of(), Os.MAC, name -> Optional.of(Path.of("/opt/" + name)),
                    path -> true);

            // Then
            assertThat(command).containsExactly("keepassxc-cli");
        }

        @Test
        @DisplayName("macOS에서 PATH에 없으면 /Applications/KeePassXC.app의 CLI를 쓴다")
        void find_macApp_used() {
            // When
            List<String> command = KeePassCli.find(List.of(), Os.MAC, name -> Optional.empty(), path -> true);

            // Then
            assertThat(command).containsExactly("/Applications/KeePassXC.app/Contents/MacOS/keepassxc-cli");
        }

        @Test
        @DisplayName("리눅스에서는 macOS 자리를 보지 않고, 찾지 못하면 KEEPASSXC_CLI를 안내하고 멈춘다")
        void find_none_fails() {
            // When, Then
            assertThatThrownBy(() -> KeePassCli.find(List.of(), Os.LINUX, name -> Optional.empty(), path -> true))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(1))
                    .hasMessageContaining("KEEPASSXC_CLI");
        }
    }

    @Nested
    @DisplayName("show 테스트")
    class ShowTest {

        @Test
        @DisplayName("YubiKey 슬롯과 키 파일을 보관소 파일 앞에 인자로 넘긴다")
        void show_unlockOptions_beforeDatabase() {
            // Given
            KeePassCli cli = new KeePassCli(List.of("/Applications/KeePassXC.app/Contents/MacOS/keepassxc-cli"),
                    Path.of("/v/site.kdbx"), "2:123", Path.of("/k/site.key"));

            // When, Then
            assertThat(cli.show("demo/prod/a.b")).containsExactly(
                    "/Applications/KeePassXC.app/Contents/MacOS/keepassxc-cli", "show", "--show-protected",
                    "--attributes", "Password", "--key-file", Path.of("/k/site.key")
                            .toString(),
                    "--yubikey", "2:123", Path.of("/v/site.kdbx")
                            .toString(),
                    "demo/prod/a.b");
        }

        @Test
        @DisplayName("보관소를 열지 못했을 때의 안내에 슬롯·키 파일·터치가 있다")
        void failureHint_mentionsOptions() {
            // When
            List<String> hint = KeePassCli.failureHint(1);

            // Then
            assertThat(String.join("\n", hint)).contains("--yubikey 2", "KEEPASS_KEY_FILE", "터치");
        }
    }

    @Nested
    @DisplayName("export 테스트")
    class ExportTest {

        @Test
        @DisplayName("보관소 전체를 CSV로 내고, 여는 선택은 보관소 파일 앞에, 여러 단어의 KEEPASSXC_CLI는 앞에 그대로 둔다")
        void export_unlockOptions_csv() {
            // Given
            KeePassCli cli = new KeePassCli(
                    List.of("flatpak", "run", "--command=keepassxc-cli", "org.keepassxc.KeePassXC"),
                    Path.of("/v/site.kdbx"), "2", null);

            // When, Then
            assertThat(cli.export()).containsExactly("flatpak", "run", "--command=keepassxc-cli",
                    "org.keepassxc.KeePassXC", "export", "--format", "csv", "--yubikey", "2", Path.of("/v/site.kdbx")
                            .toString());
            assertThat(cli.version()).containsExactly("flatpak", "run", "--command=keepassxc-cli",
                    "org.keepassxc.KeePassXC", "--version");
        }
    }

    @Nested
    @DisplayName("requireVersion 테스트")
    class RequireVersionTest {

        @Test
        @DisplayName("2.7.4 이상이면 지나가고, 낮거나 읽지 못하면 올리라고 안내하며 멈춘다")
        void requireVersion_lowOrUnknown_fails() {
            // When, Then
            KeePassCli.requireVersion("2.7.4\n");
            KeePassCli.requireVersion("2.7.10\n");
            assertThatThrownBy(() -> KeePassCli.requireVersion("2.6.6\n"))
                    .hasMessage("오류: keepassxc-cli 2.7.4 이상이 필요합니다(지금 2.6.6). 보관소를 한 번에 읽는 CSV 내보내기의 모양을 이 버전부터 확인했습니다."
                            + " KeePassXC를 업데이트하세요");
            assertThatThrownBy(() -> KeePassCli.requireVersion(""))
                    .hasMessageContaining("(지금 버전을 알 수 없음)");
        }
    }
}
