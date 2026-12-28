package dev.isaacwell.kasl.repotools.text;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class PyTextTest {

    @Nested
    @DisplayName("splitlines 테스트")
    class SplitlinesTest {

        @Test
        @DisplayName("Python처럼 \\r\\n, \\v, \\f, \\x1c, \\x85, U+2028에서도 나누고 끝의 줄바꿈 뒤에는 빈 줄을 두지 않는다")
        void splitlines_mixedLineBreaks_splitsAtEach() {
            // Given
            String text = "a\r\nb\u000bc\u000cd\u001ce\u0085f g\n\n";

            // When
            List<String> lines = PyText.splitlines(text);

            // Then
            assertThat(lines).containsExactly("a", "b", "c", "d", "e", "f", "g", "");
        }

        @Test
        @DisplayName("빈 글은 줄이 없다")
        void splitlines_empty_returnsNoLines() {
            // When
            List<String> lines = PyText.splitlines("");

            // Then
            assertThat(lines).isEmpty();
        }
    }

    @Nested
    @DisplayName("split·strip 테스트")
    class SplitStripTest {

        @Test
        @DisplayName("빈칸 글자(줄 바꾸지 않는 빈칸 포함)가 이어진 곳에서 나누고 빈 칸은 버린다")
        void split_unicodeSpaces_dropsEmptyFields() {
            // When
            List<String> fields = PyText.split("  a  b\tc  ");

            // Then
            assertThat(fields).containsExactly("a", "b", "c");
        }

        @Test
        @DisplayName("strip은 앞뒤의 유니코드 빈칸을 뗀다")
        void strip_unicodeSpaces_removesBothEnds() {
            // When
            String stripped = PyText.strip("  x y 　");

            // Then
            assertThat(stripped).isEqualTo("x y");
        }
    }

    @Nested
    @DisplayName("CODE_POINT_ORDER 테스트")
    class CodePointOrderTest {

        @Test
        @DisplayName("UTF-16 단위가 아니라 코드 포인트로 비교한다(보충 평면 글자가 U+FF00대보다 뒤)")
        void compare_supplementaryCharacter_sortsAfterBmp() {
            // Given
            List<String> names = new ArrayList<>(List.of("😀", "Ａ", "a"));

            // When
            names.sort(PyText.CODE_POINT_ORDER);

            // Then
            assertThat(names).containsExactly("a", "Ａ", "😀");
        }
    }
}
