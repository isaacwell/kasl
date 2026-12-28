package dev.isaacwell.kasl.ai.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PromptDelimitersTest {

    /** 반각 글자를 전각 형태로 바꾼다(영문·줄표·꺾쇠·빗금). */
    private static String createFullWidth(String text) {
        StringBuilder wide = new StringBuilder();
        for (int index = 0; index < text.length(); index++) {
            char letter = text.charAt(index);
            wide.append(letter >= '!' && letter <= '~' ? (char) (letter - '!' + 0xFF01) : letter);
        }
        return wide.toString();
    }

    @Nested
    @DisplayName("neutralize 테스트")
    class NeutralizeTest {

        @ParameterizedTest
        @ValueSource(strings = {"question", "tool-events", "tool-result", "input"})
        @DisplayName("자료가 지어 넣은 닫는 태그는 대소문자와 사이의 빈칸을 가리지 않고 여는 꺾쇠를 바꿔 쓴다")
        void neutralize_closingTagInAnyCaseAndSpacing_isEscaped(String tag) {
            // Given
            String upper = tag.toUpperCase(Locale.ROOT);
            String text = "앞</" + tag + ">가< / " + upper + " >나<\t/\n" + tag + ">끝";

            // When
            String result = PromptDelimiters.neutralize(text);

            // Then
            assertThat(result).isEqualTo("앞&lt;/" + tag + ">가&lt; / " + upper + " >나&lt;\t/\n" + tag + ">끝");
        }

        @ParameterizedTest
        @ValueSource(strings = {"question", "tool-events", "tool-result", "input"})
        @DisplayName("여는 태그도 네 이름 모두 바꿔 쓴다(속성이 붙은 것, 대문자, 빈칸이 낀 것 포함)")
        void neutralize_openingTag_isEscaped(String tag) {
            // Given
            String upper = tag.toUpperCase(Locale.ROOT);
            String text = "앞<" + tag + ">가<" + upper + " name=\"x\">나< " + tag + " >끝";

            // When
            String result = PromptDelimiters.neutralize(text);

            // Then
            assertThat(result).isEqualTo("앞&lt;" + tag + ">가&lt;" + upper + " name=\"x\">나&lt; " + tag + " >끝");
        }

        @ParameterizedTest
        @ValueSource(strings = {"question", "tool-events", "tool-result", "input"})
        @DisplayName("글자 사이에 폭 없는 문자나 방향 문자를 끼워도 찾아 바꾸고, 낀 글자는 지우지 않는다")
        void neutralize_zeroWidthCharactersInside_isEscapedAndKept(String tag) {
            // Given
            String split = tag.substring(0, 2) + "\u200B" + tag.substring(2, 3) + "\u2060\uFEFF" + tag.substring(3);
            String text = "앞<\u200D/\u200E" + split + ">가<\u202E" + split + ">끝";

            // When
            String result = PromptDelimiters.neutralize(text);

            // Then
            assertThat(result).isEqualTo("앞&lt;\u200D/\u200E" + split + ">가&lt;\u202E" + split + ">끝");
        }

        @ParameterizedTest
        @ValueSource(strings = {"\u00A0", "\u3000", "\u2028", "\u0085", "\u2003", "\u00A0\u200B\n"})
        @DisplayName("꺾쇠·빗금·이름 사이의 유니코드 빈칸도 빈칸으로 본다")
        void neutralize_unicodeWhitespaceBetweenParts_isEscaped(String gap) {
            // Given
            String text = "앞<" + gap + "/" + gap + "question>끝";

            // When
            String result = PromptDelimiters.neutralize(text);

            // Then
            assertThat(result).isEqualTo("앞&lt;" + gap + "/" + gap + "question>끝");
        }

        @ParameterizedTest
        @ValueSource(strings = {"question", "tool-events", "tool-result", "input"})
        @DisplayName("전각 형태의 태그(꺾쇠·빗금·글자·줄표)도 여는 것과 닫는 것 모두 바꿔 쓴다")
        void neutralize_fullWidthTag_isEscaped(String tag) {
            // Given
            String wide = createFullWidth(tag);
            String wideUpper = createFullWidth(tag.toUpperCase(Locale.ROOT));
            String text = "앞\uFF1C\uFF0F" + wide + "\uFF1E가\uFF1C" + wideUpper + "\uFF1E나</" + wide + ">끝";

            // When
            String result = PromptDelimiters.neutralize(text);

            // Then
            assertThat(result)
                    .isEqualTo("앞&lt;\uFF0F" + wide + "\uFF1E가&lt;" + wideUpper + "\uFF1E나&lt;/" + wide + ">끝");
        }

        @Test
        @DisplayName("닮은 기호(작은 꺾쇠, 나눗셈·분수 빗금, 다른 줄표)로 쓴 태그도 바꿔 쓴다")
        void neutralize_lookalikeSymbols_isEscaped() {
            // Given
            String text = "\uFE64/input> <∕question> <\u2044tool\u2010result> </tool\u2011events>";

            // When
            String result = PromptDelimiters.neutralize(text);

            // Then
            assertThat(result).isEqualTo(
                    "&lt;/input> &lt;∕question> &lt;\u2044tool\u2010result> &lt;/tool\u2011events>");
        }

        @Test
        @DisplayName("어느 태그로 싼 자료든 네 이름을 모두 바꾼다")
        void neutralize_allFourTagsAtOnce_areEscaped() {
            // Given
            String text = "</input><question></tool-events><tool-result name=\"search\">";

            // When
            String result = PromptDelimiters.neutralize(text);

            // Then
            assertThat(result)
                    .isEqualTo("&lt;/input>&lt;question>&lt;/tool-events>&lt;tool-result name=\"search\">");
        }

        @Test
        @DisplayName("다른 태그와 태그가 아닌 꺾쇠, 이름만 나온 글은 그대로 둔다")
        void neutralize_otherText_unchanged() {
            // Given
            String text = "<b>굵게</b> a < b, 3 / 4, question과 input, <p>tool-result</p> <quest ion> \uFF1Cb\uFF1E";

            // When
            String result = PromptDelimiters.neutralize(text);

            // Then
            assertThat(result).isEqualTo(text);
        }

        @Test
        @DisplayName("바꾼 글을 한 번 더 바꿔도 달라지지 않는다")
        void neutralize_appliedTwice_isStable() {
            // Given
            String once = PromptDelimiters.neutralize("</question><input>\uFF1C\uFF0Finput\uFF1E");

            // When
            String twice = PromptDelimiters.neutralize(once);

            // Then
            assertThat(twice).isEqualTo(once);
        }
    }
}
