package dev.isaacwell.kasl.devtools.core.codecheck;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Exit;

/** 검사 단계의 결과: 준비하지 못한 도구를 건너뛴 검사로 적을지 실패로 셀지. */
class CheckStepsTest {

    /** 이 PC에 없고 이미지·PyPI·공식 릴리스도 없어 어느 방식으로도 준비하지 못하는 도구. */
    private static PinnedTool createMissingTool() {
        return new PinnedTool("missing-tool", "kasl-test-no-such-tool-7f3c", List.of("--version"), "1.0.0", null,
                List.of(), null, null, null);
    }

    @Nested
    @DisplayName("launch 테스트")
    class LaunchTest {

        @Test
        @DisplayName("개발 PC에서 --strict가 아니면 준비하지 못한 도구는 건너뛴 검사(77)다")
        void launch_localNotStrict_skipped(@TempDir Path dir) {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            CheckSteps steps = new CheckSteps(new PrintStream(out, true, StandardCharsets.UTF_8),
                    ToolMode.LOCAL_OR_PINNED, false);

            // When
            ToolLaunch launch = steps.launch("검사", createMissingTool(), dir, "/work");

            // Then
            assertThat(launch).isNull();
            assertThat(steps.failed()).isFalse();
            assertThat(steps.exit()).isEqualTo(Exit.SKIPPED);
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("SKIPPED:");
        }

        @Test
        @DisplayName("개발 PC라도 --strict면 준비하지 못한 도구는 실패(1)다")
        void launch_localStrict_fails(@TempDir Path dir) {
            // Given
            CheckSteps steps = new CheckSteps(new PrintStream(new ByteArrayOutputStream(), true,
                    StandardCharsets.UTF_8), ToolMode.LOCAL_OR_PINNED, true);

            // When
            ToolLaunch launch = steps.launch("검사", createMissingTool(), dir, "/work");

            // Then
            assertThat(launch).isNull();
            assertThat(steps.failed()).isTrue();
            assertThat(steps.exit()).isEqualTo(Exit.FAIL);
        }

        @Test
        @DisplayName("CI(CI=true)면 --strict가 없어도 준비하지 못한 도구는 실패(1)다")
        void launch_ciWithoutStrict_fails(@TempDir Path dir) {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ToolMode mode = ToolMode.site(Map.of("CI", "true"));
            CheckSteps steps = new CheckSteps(new PrintStream(out, true, StandardCharsets.UTF_8), mode, false);

            // When
            ToolLaunch launch = steps.launch("검사", createMissingTool(), dir, "/work");

            // Then
            assertThat(mode).isEqualTo(ToolMode.CI);
            assertThat(launch).isNull();
            assertThat(steps.failed()).isTrue();
            assertThat(steps.exit()).isEqualTo(Exit.FAIL);
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("실패: 검사: 도구를 준비하지 못했습니다")
                    .doesNotContain("SKIPPED:");
        }
    }
}
