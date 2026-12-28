package dev.isaacwell.kasl.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import dev.isaacwell.kasl.html.RenderedHtml;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 공개 처리방침의 자동 목차와 제목 id. 사례 표는 프론트의 가짜 서버와 함께 쓰는 {@code frontend/packages/kasl/test/fixtures/policy-contents.json}이다.
 */
class PolicyContentsTest {

    private static JsonNode root() throws IOException {
        Path file = Path.of(System.getProperty("kasl.contents-cases"));
        return JsonMapper.builder()
                .build()
                .readTree(Files.readString(file, StandardCharsets.UTF_8));
    }

    /** 사례 표의 줄마다 (이름, 사례). */
    static Stream<Arguments> cases() throws IOException {
        List<Arguments> cases = new ArrayList<>();
        for (JsonNode node : root().get("cases")) {
            cases.add(Arguments.of(node.get("name")
                    .asString(), node));
        }
        return cases.stream();
    }

    /** 목차 항목을 사례 표와 같은 형식의 글자로: "id|text|depth". */
    private static List<String> tocOf(Element body) {
        List<String> entries = new ArrayList<>();
        Element nav = body.selectFirst("nav[data-kasl-toc]");
        if (nav == null) {
            return entries;
        }
        for (Element link : nav.select("a")) {
            int depth = link.parents()
                    .stream()
                    .filter(parent -> parent.normalName()
                            .equals("ol"))
                    .toList()
                    .size();
            entries.add(link.attr("href")
                    .substring(1) + "|" + link.text() + "|" + depth);
        }
        return entries;
    }

    @Nested
    @DisplayName("withContents 테스트")
    class WithContentsTest {

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.internal.PolicyContentsTest#cases")
        @DisplayName("사례 표대로 제목에 id를 붙이고 목차를 넣는다")
        void withContents_sharedCases_matchesTable(String name, JsonNode node) throws IOException {
            // Given
            String label = root().get("label")
                    .asString();

            // When
            String html = PolicyContents.withContents(RenderedHtml.ofSanitized(node.get("html")
                    .asString()), label)
                    .value();

            // Then
            Element body = Jsoup.parseBodyFragment(html)
                    .body();
            List<String> expectedToc = new ArrayList<>();
            if (!node.get("toc")
                    .isNull()) {
                for (JsonNode entry : node.get("toc")) {
                    expectedToc.add(entry.get("id")
                            .asString() + "|"
                            + entry.get("text")
                                    .asString()
                            + "|" + entry.get("depth")
                                    .asInt());
                }
            }
            assertThat(tocOf(body)).containsExactlyElementsOf(expectedToc);
            List<String> ids = new ArrayList<>();
            for (Element heading : body.select("h2, h3")) {
                ids.add(heading.hasAttr("id") ? heading.id() : "-");
            }
            List<String> expectedIds = new ArrayList<>();
            for (JsonNode id : node.get("headingIds")) {
                expectedIds.add(id.isNull() ? "-" : id.asString());
            }
            assertThat(ids).containsExactlyElementsOf(expectedIds);
            JsonNode navIndex = node.get("navIndex");
            if (navIndex.isNull()) {
                assertThat(html).isEqualTo(node.get("html")
                        .asString());
            } else {
                Element nav = body.child(navIndex.asInt());
                assertThat(nav.normalName()).isEqualTo("nav");
                assertThat(nav.attr("aria-labelledby")).isEqualTo(PolicyContents.LABEL_ID);
                assertThat(nav.select("details[open] > summary#" + PolicyContents.LABEL_ID)
                        .text()).isEqualTo(label);
            }
        }

        @Test
        @DisplayName("목차를 넣어도 나머지 본문(표, 링크, 서문)은 그대로다")
        void withContents_otherContent_unchanged() {
            // Given
            String html = "<p>서문 <a href=\"/privacy/children\">링크</a></p><h2>하나</h2>"
                    + "<table><caption>표</caption><tbody><tr><th scope=\"row\">가</th><td>나</td></tr></tbody></table>"
                    + "<h2>둘</h2><p>끝&nbsp;</p>";

            // When
            String result = PolicyContents.withContents(RenderedHtml.ofSanitized(html), "목차")
                    .value();

            // Then
            assertThat(result).startsWith("<p>서문 <a href=\"/privacy/children\">링크</a></p><nav ")
                    .contains("<h2 id=\"sec-하나\">하나</h2><table><caption>표</caption>")
                    .endsWith("<h2 id=\"sec-둘\">둘</h2><p>끝&nbsp;</p>");
        }
    }

    @Nested
    @DisplayName("withLeadingText 테스트")
    class WithLeadingTextTest {

        @Test
        @DisplayName("앞에 두는 글자는 이스케이프해 문단으로 넣고 본문은 그대로 둔다")
        void withLeadingText_markupInText_isEscaped() {
            // Given
            RenderedHtml html = RenderedHtml.ofSanitized("<p>본문</p>");

            // When
            RenderedHtml result = PolicyContents.withLeadingText("<b>제2판</b>", html);

            // Then
            assertThat(result.value()).isEqualTo("<p>&lt;b&gt;제2판&lt;/b&gt;</p><p>본문</p>");
        }
    }

    @Nested
    @DisplayName("idOf 테스트")
    class IdOfTest {

        @Test
        @DisplayName("작성지침의 표준 제목은 앞 번호 없이 한글 이름이 된다")
        void idOf_standardHeading_koreanSlug() {
            // When
            String id = PolicyContents.idOf("개인정보의 파기 절차 및 방법에 관한 사항", 3);

            // Then
            assertThat(id).isEqualTo("sec-개인정보의-파기-절차-및-방법에-관한-사항");
        }

        @Test
        @DisplayName("자른 자리에 서로게이트 쌍이 갈리지 않는다(코드 포인트로 센다)")
        void idOf_longEmoji_cutsByCodePoint() {
            // Given: 40글자를 넘는 4바이트 글자
            String heading = "𝐀".repeat(45);

            // When
            String id = PolicyContents.idOf(heading, 1);

            // Then
            String slug = id.substring(PolicyContents.ID_PREFIX.length());
            assertThat(slug.codePointCount(0, slug.length())).isEqualTo(PolicyContents.MAX_SLUG_LENGTH);
        }
    }
}
