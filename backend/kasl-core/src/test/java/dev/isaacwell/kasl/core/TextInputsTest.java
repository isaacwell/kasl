package dev.isaacwell.kasl.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.core.internal.NulRejectingStringDeserializer;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

/**
 * 방문자 글의 제어 문자 검사, 꾸민 글자를 걷어 낸 비교, JSON 읽기의 U+0000 거부.
 */
class TextInputsTest {

    private record Body(String text, List<String> tags) {
    }

    private static JsonMapper createMapper() {
        return JsonMapper.builder()
                .addModule(new SimpleModule().addDeserializer(String.class, NulRejectingStringDeserializer.INSTANCE))
                .build();
    }

    @Nested
    @DisplayName("isSingleLine 테스트")
    class IsSingleLineTest {

        @Test
        @DisplayName("한 줄 칸은 탭·줄바꿈·ESC·C1 제어 문자를 받지 않고 보통 글자는 받는다")
        void isSingleLine_controlCharacters_areRejected() {
            // Given
            List<String> texts = List.of("김가상 ①", "a\tb", "a\nb", "a\u001bb", "a\u009bb", "a\u007fb");

            // When
            List<Boolean> results = texts.stream()
                    .map(TextInputs::isSingleLine)
                    .toList();

            // Then
            assertThat(results).containsExactly(true, false, false, false, false, false);
        }
    }

    @Nested
    @DisplayName("isMultiline 테스트")
    class IsMultilineTest {

        @Test
        @DisplayName("여러 줄 칸은 탭과 줄바꿈만 받는다")
        void isMultiline_onlyTabAndNewlines_areAccepted() {
            // Given
            List<String> texts = List.of("a\tb\r\nc\nd", "a\u0000b", "a\u001bb", "a\u0085b");

            // When
            List<Boolean> results = texts.stream()
                    .map(TextInputs::isMultiline)
                    .toList();

            // Then
            assertThat(results).containsExactly(true, false, false, false);
        }
    }

    @Nested
    @DisplayName("matchKey 테스트")
    class MatchKeyTest {

        @ParameterizedTest
        @CsvSource({"Ｓｐａｍ,spam", "도 박 사이트,도박사이트", "운.영.자,운영자", "A\u200BD\u00ADMIN,admin"})
        @DisplayName("전각·띄어쓰기·구두점·폭 없는 글자를 걷어 내고 소문자로 맞춘다")
        void matchKey_disguisedText_isNormalized(String raw, String expected) {
            // Given, When
            String key = TextInputs.matchKey(raw);

            // Then
            assertThat(key).isEqualTo(expected);
        }
    }

    @Nested
    @DisplayName("JSON 읽기 테스트")
    class DeserializeTest {

        @Test
        @DisplayName("레코드의 글자 칸에 U+0000이 있으면 읽기가 실패한다")
        void readValue_recordFieldWithNul_fails() {
            // Given
            String json = "{\"text\":\"a\\u0000b\",\"tags\":[]}";

            // When & Then
            assertThatThrownBy(() -> createMapper().readValue(json, Body.class)).isInstanceOf(JacksonException.class);
        }

        @Test
        @DisplayName("목록 안과 Map의 값으로 읽는 글자에 U+0000이 있어도 읽기가 실패한다")
        void readValue_nestedNul_fails() {
            // Given
            List<String> jsons = List.of("{\"text\":\"a\",\"tags\":[\"x\\u0000\"]}",
                    "{\"values\":{\"m\":\"x\\u0000\"}}");

            // When
            long failed = jsons.stream()
                    .filter(json -> {
                        try {
                            if (json.contains("tags")) {
                                createMapper().readValue(json, Body.class);
                            } else {
                                createMapper().readValue(json, Map.class);
                            }
                            return false;
                        } catch (JacksonException e) {
                            return true;
                        }
                    })
                    .count();

            // Then
            assertThat(failed).isEqualTo(2);
        }

        @Test
        @DisplayName("U+0000이 없는 값은 기본 규칙대로 읽는다")
        void readValue_withoutNul_readsAsUsual() {
            // Given
            String json = "{\"text\":\"줄\\n바꿈\",\"tags\":[\"a\"]}";

            // When
            Body body = createMapper().readValue(json, Body.class);

            // Then
            assertThat(body).isEqualTo(new Body("줄\n바꿈", List.of("a")));
        }
    }
}
