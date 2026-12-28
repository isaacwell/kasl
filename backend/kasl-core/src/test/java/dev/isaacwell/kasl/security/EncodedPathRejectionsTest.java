package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.security.internal.EncodedPathRejections;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 인코딩한 경로 거부의 기록에 남기는 경로의 모양: 길이 상한, 화면을 속이는 글자의 바꿔 적기.
 */
class EncodedPathRejectionsTest {

    @Nested
    @DisplayName("printable 테스트")
    class PrintableTest {

        @Test
        @DisplayName("보통 경로와 퍼센트 인코딩, 한글은 그대로 둔다")
        void printable_plainPath_unchanged() {
            // Given
            String path = "/%61pi/public/한글/%7E";

            // When
            String printed = EncodedPathRejections.printable(path);

            // Then
            assertThat(printed).isEqualTo(path);
        }

        @Test
        @DisplayName("제어 문자, DEL, C1, 줄·문단 구분, 폭 없는 문자, 방향 문자와 역빗금은 \\u와 16진수로 바꿔 적는다")
        void printable_deceptiveCharacters_escaped() {
            // Given
            String path = "/a\nb\u001b[31m\u007f\u009b\u2028\u200b\u202e\\x";

            // When
            String printed = EncodedPathRejections.printable(path);

            // Then
            assertThat(printed).isEqualTo(
                    "/a\\u000ab\\u001b[31m\\u007f\\u009b\\u2028\\u200b\\u202e\\u005cx");
        }

        @Test
        @DisplayName("상한보다 긴 경로는 상한에서 자르고 원래 길이를 적는다")
        void printable_longPath_truncated() {
            // Given
            String path = "/" + "a".repeat(EncodedPathRejections.MAX_PATH_LENGTH + 50);

            // When
            String printed = EncodedPathRejections.printable(path);

            // Then
            assertThat(printed).isEqualTo("/" + "a".repeat(EncodedPathRejections.MAX_PATH_LENGTH - 1) + "…("
                    + (EncodedPathRejections.MAX_PATH_LENGTH + 51) + "자에서 자름)");
        }
    }
}
