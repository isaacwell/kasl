package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 저장본 검사({@link HtmlAllowlist})가 규칙을 벗어난 것을 실제로 잡는지 본다. 이 검사가 아무것도 잡지 못하면 그것에 기대는 정화기 테스트와 계약 테스트가 헛돈다.
 */
class HtmlAllowlistTest {

    @Nested
    @DisplayName("violations 테스트")
    class ViolationsTest {

        @Test
        @DisplayName("허용 목록만 쓴 저장본에는 위반이 없다")
        void violations_allowlistedHtml_isEmpty() {
            // Given
            String html = "<h2>제목</h2><p lang=\"en\">Hello <strong>bold</strong> "
                    + "<a href=\"https://a.example\" target=\"_blank\" rel=\"noopener noreferrer\">link</a></p>"
                    + "<table><caption><span data-kasl-table-title=\"\">표</span></caption><tbody>"
                    + "<tr><th colspan=\"2\"><p>칸</p></th></tr></tbody></table><img data-kasl-file=\"abc\">";

            // When
            List<String> violations = HtmlAllowlist.violations(html);

            // Then
            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("허용하지 않는 태그를 잡는다")
        void violations_forbiddenTag_isReported() {
            // Given
            String html = "<p>글</p><iframe src=\"https://evil.example\"></iframe>";

            // When
            List<String> violations = HtmlAllowlist.violations(html);

            // Then
            assertThat(violations).contains("tag <iframe>");
        }

        @Test
        @DisplayName("style과 이벤트 속성을 잡는다")
        void violations_forbiddenAttributes_areReported() {
            // Given
            String html = "<p style=\"color:red\" onclick=\"x()\">글</p>";

            // When
            List<String> violations = HtmlAllowlist.violations(html);

            // Then
            assertThat(violations).contains("attribute <p style>", "attribute <p onclick>");
        }

        @Test
        @DisplayName("스크립트 주소의 링크를 잡는다")
        void violations_javascriptHref_isReported() {
            // Given
            String html = "<p><a href=\"javascript:alert(1)\">글</a></p>";

            // When
            List<String> violations = HtmlAllowlist.violations(html);

            // Then
            assertThat(violations).hasSize(1)
                    .first()
                    .asString()
                    .startsWith("value <a href=");
        }

        @Test
        @DisplayName("파일 id 없는 이미지와 주소 속성을 잡는다")
        void violations_imageWithSrc_isReported() {
            // Given
            String html = "<img src=\"https://other.example/a.png\">";

            // When
            List<String> violations = HtmlAllowlist.violations(html);

            // Then
            assertThat(violations).contains("attribute <img src>", "img without file id");
        }

        @Test
        @DisplayName("문단 밖의 글자 꾸밈과 제목 없는 표를 잡는다")
        void violations_structureRules_areReported() {
            // Given
            String html = "<strong>밖</strong><table><tbody><tr><td><p>칸</p></td></tr></tbody></table>";

            // When
            List<String> violations = HtmlAllowlist.violations(html);

            // Then
            assertThat(violations).contains("inline <strong> outside a text block", "table without title",
                    "table without th");
        }
    }
}
