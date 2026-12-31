package dev.isaacwell.kasl.html;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 본문 저장본의 발췌.
 */
class BodyExcerptTest {

    @Nested
    @DisplayName("of 테스트")
    class OfTest {

        @Test
        @DisplayName("태그를 제거하고 문단 사이를 한 칸으로 띄우며 변환된 글자를 되돌린다")
        void of_paragraphs_isPlainText() {
            // Given
            String html = "<h2>행사 안내</h2><p>A &amp; B는 <strong>1 &lt; 2</strong></p>\n<ul><li>하나</li><li>둘</li></ul>";

            // When
            String excerpt = BodyExcerpt.of(html, 200);

            // Then
            assertThat(excerpt).isEqualTo("행사 안내 A & B는 1 < 2 하나 둘");
        }

        @ParameterizedTest
        @DisplayName("길면 줄임표까지 넣어 최대 길이를 넘지 않는다")
        @CsvSource({"6, 가나다라마바", "5, 가나다라…", "2, 가…", "1, …"})
        void of_longText_fitsMaxLength(int maxLength, String expected) {
            // Given & When
            String excerpt = BodyExcerpt.of("<p>가나다라마바</p>", maxLength);

            // Then
            assertThat(excerpt).isEqualTo(expected);
        }

        @Test
        @DisplayName("여러 문자로 된 이모지의 중간에서 자르지 않는다")
        void of_emojiAtLimit_isNotSplit() {
            // Given
            String family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67";

            // When
            String excerpt = BodyExcerpt.of("<p>가족" + family + "사진</p>", 6);

            // Then
            assertThat(excerpt).isEqualTo("가족…");
        }

        @Test
        @DisplayName("첫 글자도 들어가지 않으면 줄임표만 남는다")
        void of_firstCharacterTooLong_isEllipsis() {
            // Given & When
            String excerpt = BodyExcerpt.of("<p>\uD83D\uDE00\uD83D\uDE00</p>", 2);

            // Then
            assertThat(excerpt).isEqualTo("…");
        }

        @Test
        @DisplayName("동영상의 제목과 대본은 포함하지 않는다")
        void of_video_isExcluded() {
            // Given
            String html = "<p>앞</p><div data-kasl-video=\"youtube:abc\"><p>대본</p></div><p>뒤</p>";

            // When
            String excerpt = BodyExcerpt.of(html, 100);

            // Then
            assertThat(excerpt).isEqualTo("앞 뒤");
        }

        @Test
        @DisplayName("이미지만 있는 본문은 빈 문자열이다")
        void of_imageOnly_isEmpty() {
            // Given & When
            String excerpt = BodyExcerpt.of("<p><img data-kasl-file=\"a\" alt=\"전경\"></p>", 100);

            // Then
            assertThat(excerpt).isEmpty();
        }

        @Test
        @DisplayName("최대 길이가 1보다 작으면 거부한다")
        void of_zeroLength_isRejected() {
            // Given & When & Then
            assertThatThrownBy(() -> BodyExcerpt.of("<p>글</p>", 0)).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
