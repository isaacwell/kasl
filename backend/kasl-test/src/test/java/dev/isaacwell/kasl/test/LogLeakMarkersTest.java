package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LogLeakMarkersTest {

    @Nested
    @DisplayName("register 테스트")
    class RegisterTest {

        @Test
        @DisplayName("너무 짧은 값은 조용히 빼지 않고 거부하며, 메시지에 값을 찍지 않는다")
        void register_tooShortValue_throwsWithoutValue() {
            // Given
            String value = "zq7-x";

            // When, Then
            assertThatThrownBy(() -> LogLeakMarkers.register(value)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("길이 5")
                    .hasMessageNotContaining(value);
        }

        @Test
        @DisplayName("줄바꿈이 든 값은 거부한다")
        void register_valueWithNewline_throws() {
            // Given
            String value = "first-line-0001\nsecond-line-0002";

            // When, Then
            assertThatThrownBy(() -> LogLeakMarkers.register(value)).isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("한글이나 빈칸이 든 값도 길이만 맞으면 받고, null은 건너뛴다")
        void register_koreanOrSpacedValueAndNull_accepted() {
            // Given
            String korean = "누출검사시험성명";
            String spaced = "quiet marker 9 lamps";

            // When, Then
            assertThatCode(() -> LogLeakMarkers.register(korean, null, spaced)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("!로 시작하는 값은 '찾을 값'의 종류 표시(+)를 붙여 적어, '일부러 내보낸 값'(! 줄)으로 읽히지 않는다")
        void register_valueStartingWithBang_writtenAsMarkerLine(@TempDir Path dir) throws IOException {
            // Given
            Path file = dir.resolve("markers.txt");
            String previous = System.getProperty(LogLeakMarkers.FILE_PROPERTY);
            System.setProperty(LogLeakMarkers.FILE_PROPERTY, file.toString());

            // When
            try {
                LogLeakMarkers.register("!bang-marker-selftest-0199");
                LogLeakMarkers.allowPrinted("printed-marker-selftest-0199");
            } finally {
                if (previous == null) {
                    System.clearProperty(LogLeakMarkers.FILE_PROPERTY);
                } else {
                    System.setProperty(LogLeakMarkers.FILE_PROPERTY, previous);
                }
            }

            // Then
            assertThat(Files.readAllLines(file)).containsExactly("+!bang-marker-selftest-0199",
                    "!printed-marker-selftest-0199");
        }
    }
}
