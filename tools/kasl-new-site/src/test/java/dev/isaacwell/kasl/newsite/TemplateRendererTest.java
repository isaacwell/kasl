package dev.isaacwell.kasl.newsite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TemplateRendererTest {

    @Nested
    @DisplayName("render 테스트")
    class RenderTest {

        @Test
        @DisplayName("{{이름}}을 값으로 바꾸고 나머지는 그대로 둔다")
        void render_knownNames_replaced() {
            // When
            String result = TemplateRenderer.render("a.tmpl", "code={{site_code}}\nname: {{site_name}} {}\n",
                    Map.of("site_code", "church", "site_name", "교회"));

            // Then
            assertThat(result).isEqualTo("code=church\nname: 교회 {}\n");
        }

        @Test
        @DisplayName("값 안의 {{는 다시 보지 않는다")
        void render_valueWithBraces_notRescanned() {
            // When
            String result = TemplateRenderer.render("a.tmpl", "{{a}}", Map.of("a", "{{b}}"));

            // Then
            assertThat(result).isEqualTo("{{b}}");
        }

        @Test
        @DisplayName("모르는 이름은 줄 번호와 함께 실패한다")
        void render_unknownName_fails() {
            // When, Then
            assertThatThrownBy(() -> TemplateRenderer.render("x/a.tmpl", "ok\n{{nope}}\n", Map.of()))
                    .isInstanceOf(TemplateException.class)
                    .hasMessageContaining("x/a.tmpl")
                    .hasMessageContaining("{{nope}}")
                    .hasMessageContaining("줄 2");
        }

        @Test
        @DisplayName("Jinja 모양({{ 이름 }}, 필터)이나 짝 없는 {{가 남으면 실패한다")
        void render_leftoverBraces_fails() {
            // When, Then
            assertThatThrownBy(() -> TemplateRenderer.render("a.tmpl", "{{ site_code }}", Map.of("site_code", "x")))
                    .isInstanceOf(TemplateException.class)
                    .hasMessageContaining("남았습니다");
            assertThatThrownBy(() -> TemplateRenderer.render("a.tmpl", "{{site_code}} {{", Map.of("site_code", "x")))
                    .isInstanceOf(TemplateException.class);
            assertThatThrownBy(() -> TemplateRenderer.render("a.tmpl", "{{x | upper}}", Map.of("x", "x")))
                    .isInstanceOf(TemplateException.class);
        }
    }

    @Nested
    @DisplayName("renderPath 테스트")
    class RenderPathTest {

        @Test
        @DisplayName("__package__ 세그먼트는 패키지 폴더로, 접미어 .tmpl은 뗀다")
        void renderPath_packageAndSuffix_replaced() {
            // When, Then
            assertThat(TemplateRenderer.renderPath("backend/src/main/java/__package__/App.java.tmpl", "kr.or.church"))
                    .isEqualTo("backend/src/main/java/kr/or/church/App.java");
            assertThat(TemplateRenderer.renderPath("a/x__package__/b.txt", "kr.or")).isEqualTo("a/x__package__/b.txt");
        }
    }
}
