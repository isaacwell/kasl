package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class RssItemTest {

    @Nested
    @DisplayName("summaryOf 테스트")
    class SummaryOfTest {

        @Test
        @DisplayName("요약은 태그를 지운 평문이고 동영상 대본은 넣지 않는다")
        void summaryOf_html_isPlainText() {
            // Given
            String html = "<p>첫 <strong>문단</strong> &amp; 기호</p>"
                    + "<div data-kasl-video=\"youtube\" data-video-id=\"abc\">대본 글자</div><p>둘째   문단</p>";

            // When
            String summary = RssItem.summaryOf(html);

            // Then
            assertThat(summary).isEqualTo("첫 문단 & 기호 둘째 문단");
        }

        @Test
        @DisplayName("긴 본문은 200자에서 잘라 말줄임표를 붙인다")
        void summaryOf_longBody_isCut() {
            // Given
            String html = "<p>" + "가".repeat(500) + "</p>";

            // When
            String summary = RssItem.summaryOf(html);

            // Then
            assertThat(summary).isEqualTo("가".repeat(RssItem.SUMMARY_LENGTH) + "…");
        }
    }
}
