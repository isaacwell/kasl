package dev.isaacwell.kasl.infra.servers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.Workspace;

/** 서버를 바꾸기 전의 확인: 운영 서버는 별칭 입력, --yes 불가, 터미널만. 그 밖은 [y/N]. */
class ProductionConfirmTest {

    private static ServersConf.Server createServer(boolean production) {
        return ServersConf.server("prod", Map.of("PRODUCTION", production ? "yes" : "no", "SIZE", "standard",
                "PROVIDER", "lightsail", "WG_ADDRESS", "10.88.3.1", "SSH_USER", "kim"));
    }

    private static Context createContext(ByteArrayOutputStream out) {
        PrintStream stream = new PrintStream(out, true, StandardCharsets.UTF_8);
        Path root = Path.of("/site");
        return new Context(new Workspace(root, Workspace.Kind.SITE), root, Map.of(), stream, stream, new Cleanups());
    }

    private static ByteArrayInputStream createInput(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    @Nested
    @DisplayName("confirm 테스트")
    class ConfirmTest {

        @Test
        @DisplayName("운영 서버는 사이트·별칭·도메인을 보이고 별칭을 그대로 입력하면 진행한다")
        void confirm_productionAlias_passes() {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            ProductionConfirm.confirm(createContext(out), createServer(true), "demo", "www.example.org", "배포합니다.",
                    false,
                    createInput("prod\n"), true);

            // Then
            assertThat(out.toString(StandardCharsets.UTF_8).replace(System.lineSeparator(), "\n")).isEqualTo(
                    """

                            운영 서버에 배포합니다.
                              사이트   demo
                              서버     prod
                              도메인   www.example.org

                            계속하려면 서버 별칭(prod)을 입력하세요: \
                            """);
        }

        @Test
        @DisplayName("운영 서버에 y나 다른 별칭을 입력하면 그만둔다")
        void confirm_productionWrongAnswer_stops() {
            // When, Then
            assertThatThrownBy(() -> ProductionConfirm.confirm(createContext(new ByteArrayOutputStream()),
                    createServer(true), "demo", "d", "배포합니다.", false, createInput("y\n"), true))
                    .hasMessage("오류: 별칭이 다릅니다. 그만둡니다");
        }

        @Test
        @DisplayName("운영 서버에는 --yes를 받지 않고, 표준 입력이 터미널이 아니면 멈춘다(끄는 설정이 없다)")
        void confirm_productionYesOrNoTerminal_stops() {
            // When, Then
            assertThatThrownBy(() -> ProductionConfirm.confirm(createContext(new ByteArrayOutputStream()),
                    createServer(true), "demo", "d", "배포합니다.", true, createInput(""), true))
                    .hasMessageStartingWith("오류: 운영 서버(prod)에는 --yes를 사용할 수 없습니다");
            assertThatThrownBy(() -> ProductionConfirm.confirm(createContext(new ByteArrayOutputStream()),
                    createServer(true), "demo", "d", "배포합니다.", false, createInput("prod\n"), false))
                    .hasMessageStartingWith("오류: 운영 서버(prod)는 터미널에서 별칭을 입력해 확인해야 합니다");
        }

        @Test
        @DisplayName("운영 서버가 아니면 --yes로 묻지 않고, 아니면 [y/N]의 y로 진행한다")
        void confirm_notProduction_yesOrY() {
            // When, Then
            ProductionConfirm.confirm(createContext(new ByteArrayOutputStream()), createServer(false), "demo", "d",
                    "배포합니다.", true, createInput(""), false);
            ProductionConfirm.confirm(createContext(new ByteArrayOutputStream()), createServer(false), "demo", "d",
                    "배포합니다.", false, createInput("y\n"), false);
            assertThatThrownBy(() -> ProductionConfirm.confirm(createContext(new ByteArrayOutputStream()),
                    createServer(false), "demo", "d", "배포합니다.", false, createInput("n\n"), false))
                    .hasMessage("오류: 그만둡니다");
        }
    }
}
