package dev.isaacwell.kasl.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 처리방침 본문을 항목(제목(h2))으로 나누기.
 */
class PolicySectionsTest {

    private static final String BODY = "<p>머리말입니다.</p><h2>첫 항목</h2><p>하나</p><h2>둘째 &amp; 항목</h2><p>둘</p>";

    @Nested
    @DisplayName("split 테스트")
    class SplitTest {

        @Test
        @DisplayName("머리말과 제목마다의 항목으로 나누고, 제목은 글자 참조를 푼 글자다")
        void split_body_returnsPreambleAndSections() {
            // When
            List<PolicySections.Section> sections = PolicySections.split(BODY);

            // Then
            assertThat(sections).extracting(PolicySections.Section::heading)
                    .containsExactly("", "첫 항목", "둘째 & 항목");
            assertThat(sections.get(1)
                    .html()).isEqualTo("<h2>첫 항목</h2><p>하나</p>");
            assertThat(sections.get(2)
                    .end()).isEqualTo(BODY.length());
        }

        @Test
        @DisplayName("첫 제목 앞에 글자가 없으면 머리말을 넣지 않는다")
        void split_noPreamble_startsWithHeading() {
            // When
            List<PolicySections.Section> sections = PolicySections.split("<h2>하나</h2><p>a</p>");

            // Then
            assertThat(sections).extracting(PolicySections.Section::heading)
                    .containsExactly("하나");
        }
    }

    @Nested
    @DisplayName("withNumberOf 테스트")
    class WithNumberOfTest {

        @ParameterizedTest(name = "{0} → {1}")
        @CsvSource({"3. 접근 권한의 관리, 5. 접근 권한의 관리", "제18조(비회원이 쓴 댓글), 제19조(비회원이 쓴 댓글)"})
        @DisplayName("번호만 바꾸고 번호 뒤의 공백은 템플릿대로 둔다")
        void withNumberOf_renumbered_keepsSpacing(String template, String heading) {
            // Given
            PolicySections.Section section = PolicySections.find("<h2>" + template + "</h2><p>본문</p>", template)
                    .orElseThrow();

            // When
            String html = PolicySections.withNumberOf(section, heading);

            // Then
            assertThat(html).isEqualTo("<h2>" + heading + "</h2><p>본문</p>");
        }
    }

    @Nested
    @DisplayName("replace·hash 테스트")
    class ReplaceTest {

        @Test
        @DisplayName("그 항목만 바꾸고 다른 항목은 그대로 둔다")
        void replace_section_keepsOthers() {
            // Given
            PolicySections.Section target = PolicySections.find(BODY, "첫 항목")
                    .orElseThrow();

            // When
            String replaced = PolicySections.replace(BODY, target, "<h2>첫 항목</h2><p>새 글</p>");

            // Then
            assertThat(replaced).isEqualTo(
                    "<p>머리말입니다.</p><h2>첫 항목</h2><p>새 글</p><h2>둘째 &amp; 항목</h2><p>둘</p>");
        }

        @Test
        @DisplayName("요약값은 태그와 공백의 차이를 무시하고 글자가 다르면 달라진다")
        void hash_ignoresMarkupButNotText() {
            // Then
            assertThat(PolicySections.hash("<h2>제목</h2><p>가 나</p>"))
                    .isEqualTo(PolicySections.hash("<h2>제목</h2>\n<p>가&nbsp;  나</p>"));
            assertThat(PolicySections.hash("<h2>제목</h2><p>가 나</p>"))
                    .isNotEqualTo(PolicySections.hash("<h2>제목</h2><p>가 다</p>"));
        }
    }
}
