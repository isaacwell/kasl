package dev.isaacwell.kasl.devtools.site.conditions;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.site.SiteFixture;

/** 앱은 띄우지 않는다: 개발용 DB가 없으면 백엔드를 건너뛰고, 프론트 보고만 읽는다. */
class ConditionsCommandTest {

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("둘 다 없으면 까닭을 알리고 1이다")
        void run_nothing_fails(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir);
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = new ConditionsCommand().run(SiteFixture.createContext(root, out), List.of("--no-build"));

            // Then
            assertThat(code).isEqualTo(1);
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("개발용 DB가 없습니다(./kasl start --no-app",
                    "프론트의 보고가 아직 없습니다");
        }

        @Test
        @DisplayName("프론트 보고만 있으면 그 항목을 JSON 줄로 찍고 0이다")
        void run_frontendOnly_prints(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir);
            Files.createDirectories(root.resolve("frontend/build"));
            Files.writeString(root.resolve(ConditionsCommand.FRONTEND_REPORT), """
                    [ { "kind": "slot", "name": "layout", "source": "site", "where": "src/ui/SiteLayout.tsx" },
                      { "kind": "route", "name": "/about", "source": "kasl", "where": "@isaacwell/kasl/site-ui" } ]
                    """);
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = new ConditionsCommand().run(SiteFixture.createContext(root, out), List.of("--no-build"));

            // Then
            assertThat(code).isZero();
            assertThat(out.toString(StandardCharsets.UTF_8)).contains(
                    "{\"kind\":\"slot\",\"name\":\"layout\",\"source\":\"site\",\"where\":\"src/ui/SiteLayout.tsx\"}",
                    "{\"kind\":\"route\",\"name\":\"/about\"");
        }
    }

    @Nested
    @DisplayName("reportLines 테스트")
    class ReportLinesTest {

        @Test
        @DisplayName("로그가 섞인 출력에서 {\"kind\": 로 시작하는 JSON 줄만 고른다")
        void reportLines_filtersLogs() {
            // When
            List<String> lines = ConditionsCommand.reportLines("""
                    2026-12-02 INFO 시작
                    {"kind":"module","name":"kasl-board","source":"site","where":"build.gradle.kts"}
                    {"level":"INFO"}
                    {"kind": broken
                      {"kind":"bean","name":"x","source":"kasl","where":"core"}
                    """);

            // Then
            assertThat(lines).containsExactly(
                    "{\"kind\":\"module\",\"name\":\"kasl-board\",\"source\":\"site\",\"where\":\"build.gradle.kts\"}",
                    "{\"kind\":\"bean\",\"name\":\"x\",\"source\":\"kasl\",\"where\":\"core\"}");
        }
    }
}
