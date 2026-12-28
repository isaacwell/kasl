package dev.isaacwell.kasl.html;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * 본문 출력본의 JSON과 글자 표현.
 */
class RenderedHtmlTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    record Holder(@Nullable RenderedHtml html) {
    }

    @Nested
    @DisplayName("value 테스트")
    class ValueTest {

        @Test
        @DisplayName("JSON으로는 그 글자 그대로인 문자열 하나다")
        void value_serialized_isPlainString() {
            // Given
            Holder holder = new Holder(RenderedHtml.ofSanitized("<p class='a'>글</p>"));

            // When
            String json = JSON.writeValueAsString(holder);

            // Then
            assertThat(json).isEqualTo("{\"html\":\"<p class='a'>글</p>\"}");
        }

        @Test
        @DisplayName("요청의 문자열로는 만들 수 없다: 읽기가 실패한다")
        void value_deserializedFromString_fails() {
            // Given
            String json = "{\"html\":\"<script>alert(1)</script>\"}";

            // When, Then
            assertThatThrownBy(() -> JSON.readValue(json, Holder.class)).isInstanceOf(JacksonException.class);
        }

        @Test
        @DisplayName("요청의 객체로도 만들 수 없다: 읽기가 실패한다")
        void value_deserializedFromObject_fails() {
            // Given
            String json = "{\"html\":{\"value\":\"<script>alert(1)</script>\"}}";

            // When, Then
            assertThatThrownBy(() -> JSON.readValue(json, Holder.class)).isInstanceOf(JacksonException.class);
        }
    }

    @Nested
    @DisplayName("toString 테스트")
    class ToStringTest {

        @Test
        @DisplayName("본문 대신 길이만 낸다")
        void toString_content_isNotShown() {
            // Given
            RenderedHtml html = RenderedHtml.ofSanitized("<p>비밀</p>");

            // When
            String text = html.toString();

            // Then
            assertThat(text).isEqualTo("RenderedHtml[9]");
        }
    }
}
