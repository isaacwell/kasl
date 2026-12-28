package dev.isaacwell.kasl.devtools.site.swizzle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.site.SiteFixture;

/** 가짜 {@code @isaacwell/kasl} 패키지(swizzle.json)로 꺼내기를 테스트한다. */
class SwizzleCommandTest {

    private static Path createPackage(Path root) throws IOException {
        Path pkg = root.resolve("frontend/node_modules/@isaacwell/kasl");
        Files.createDirectories(pkg.resolve("src/site-ui"));
        Files.writeString(pkg.resolve("package.json"), "{\"name\":\"@isaacwell/kasl\",\"version\":\"1.4.0\"}");
        Files.writeString(pkg.resolve("src/site-ui/SiteLayout.tsx"), "export function SiteLayout() {}\r\n");
        Files.writeString(pkg.resolve("src/site-ui/SiteLayout.wrap.tsx"),
                "export { SiteLayout } from '@isaacwell/kasl';\n");
        Files.writeString(pkg.resolve("src/site-ui/tokens.css"), ":root {}\n");
        Files.writeString(pkg.resolve("swizzle.json"),
                """
                        [
                          { "id": "layout", "source": "src/site-ui/SiteLayout.tsx", "target": "frontend/src/ui/SiteLayout.tsx",
                            "modes": ["wrap", "copy"], "wrapTemplate": "src/site-ui/SiteLayout.wrap.tsx" },
                          { "id": "tokens", "source": "src/site-ui/tokens.css", "target": "frontend/src/ui/tokens.css", "modes": ["copy"] },
                          { "id": "evil", "source": "../../../../etc/passwd", "target": "frontend/x.ts", "modes": ["copy"] },
                          { "id": "outside", "source": "src/site-ui/tokens.css", "target": "backend/x.css", "modes": ["copy"] }
                        ]
                        """);
        return root;
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("--copy는 원본을, --wrap은 wrapTemplate을 대상 자리에 머리말과 함께 둔다")
        void run_ejectAndWrap_writeWithHeader(@TempDir Path dir) throws Exception {
            // Given
            Path root = createPackage(dir);
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int copy = new SwizzleCommand().run(SiteFixture.createContext(root, out), List.of("tokens", "--copy"));
            int wrap = new SwizzleCommand().run(SiteFixture.createContext(root, out), List.of("layout", "--wrap"));

            // Then
            assertThat(copy).isZero();
            assertThat(wrap).isZero();
            assertThat(Files.readString(root.resolve("frontend/src/ui/tokens.css")))
                    .isEqualTo("/* kasl-swizzled tokens copy from 1.4.0 */\n:root {}\n");
            String layout = Files.readString(root.resolve("frontend/src/ui/SiteLayout.tsx"));
            assertThat(layout).isEqualTo(
                    "// kasl-swizzled layout wrap from 1.4.0\nexport { SiteLayout } from '@isaacwell/kasl';\n");
            assertThat(SwizzleHeader.parse(layout)).isEqualTo(new SwizzleHeader("layout", "wrap", "1.4.0"));
        }

        @Test
        @DisplayName("인자가 없으면 목록을 보인다")
        void run_noArgs_lists(@TempDir Path dir) throws Exception {
            // Given
            Path root = createPackage(dir);
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = new SwizzleCommand().run(SiteFixture.createContext(root, out), List.of());

            // Then
            assertThat(code).isZero();
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("KASL 1.4.0", "layout  --wrap|--copy",
                    "tokens  --copy");
        }

        @Test
        @DisplayName("없는 부품, 허락하지 않은 방식, 이미 있는 대상, 패키지·frontend 밖 경로는 멈춘다")
        void run_invalid_fails(@TempDir Path dir) throws Exception {
            // Given
            Path root = createPackage(dir);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            new SwizzleCommand().run(SiteFixture.createContext(root, out), List.of("layout", "--copy"));

            // When, Then
            for (List<String> args : List.of(List.of("nope", "--copy"), List.of("tokens", "--wrap"),
                    List.of("layout", "--copy"), List.of("evil", "--copy"), List.of("outside", "--copy"))) {
                assertThatThrownBy(() -> new SwizzleCommand().run(SiteFixture.createContext(root, out), args))
                        .as(args.toString())
                        .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(1));
            }
            assertThatThrownBy(() -> new SwizzleCommand().run(SiteFixture.createContext(root, out), List.of("layout")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(2));
        }

        @Test
        @DisplayName("패키지가 없으면 ./kasl build로 설치하라고 멈춘다")
        void run_noPackage_fails(@TempDir Path dir) {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When, Then
            assertThatThrownBy(() -> new SwizzleCommand().run(SiteFixture.createContext(dir, out), List.of()))
                    .isInstanceOf(DevToolException.class)
                    .hasMessageContaining("./kasl build")
                    .hasMessageNotContaining("npm ci");
        }
    }
}
