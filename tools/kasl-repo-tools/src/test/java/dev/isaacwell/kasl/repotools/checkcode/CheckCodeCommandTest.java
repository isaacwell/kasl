package dev.isaacwell.kasl.repotools.checkcode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.devtools.core.DevToolException;

class CheckCodeCommandTest {

    @Nested
    @DisplayName("strict 테스트")
    class StrictTest {

        @Test
        @DisplayName("인자가 없으면 건너뛴 검사를 실패로 보지 않는다")
        void strict_noArgs_false() {
            // Given
            List<String> args = List.of();

            // When
            boolean strict = CheckCodeCommand.strict(args);

            // Then
            assertThat(strict).isFalse();
        }

        @Test
        @DisplayName("--strict를 주면 건너뛴 검사도 실패로 본다")
        void strict_strictFlag_true() {
            // Given
            List<String> args = List.of("--strict");

            // When
            boolean strict = CheckCodeCommand.strict(args);

            // Then
            assertThat(strict).isTrue();
        }

        @Test
        @DisplayName("모르는 인자는 사용법 오류다")
        void strict_unknownArg_usageError() {
            // Given
            List<String> args = List.of("--require-tools");

            // When / Then
            assertThatThrownBy(() -> CheckCodeCommand.strict(args)).isInstanceOf(DevToolException.class)
                    .hasMessageContaining(CheckCodeCommand.USAGE);
        }
    }
}
