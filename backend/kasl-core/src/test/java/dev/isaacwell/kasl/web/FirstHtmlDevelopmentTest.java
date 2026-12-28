package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import dev.isaacwell.kasl.publishing.PublishStatus;
import dev.isaacwell.kasl.publishing.Publishing;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 프론트 빌드 산출물이 없는 개발 환경의 첫 HTML: 코어의 최소 HTML 템플릿과 제공자의 패턴으로 만든 라우트 표, 색인 제외.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class FirstHtmlDevelopmentTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestArticles articles;

    @Autowired
    private Publishing publishing;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
    }

    private long createPublished(String title) {
        long id = articles.create(title);
        articles.with(id, article -> publishing.change(article, PublishStatus.PUBLISHED));
        return id;
    }

    private MockHttpServletResponse fetch(String path) throws Exception {
        return mockMvc.perform(get(path))
                .andReturn()
                .getResponse();
    }

    @Nested
    @DisplayName("산출물 없는 첫 HTML 테스트")
    class WithoutBundleTest {

        @Test
        @DisplayName("제공자가 맡은 주소는 코어의 최소 HTML 템플릿으로 서버 본문과 초기 데이터를 낸다")
        void page_withoutBundle_usesMinimalTemplate() throws Exception {
            // Given
            long id = createPublished("개발 환경의 글");

            // When
            String html = fetch("/test-articles/" + id).getContentAsString(StandardCharsets.UTF_8);

            // Then
            assertThat(List.of(html.contains("<div id=\"root\"><div data-kasl-ssr><h1>개발 환경의 글</h1>"),
                    html.contains("id=\"kasl-data\""), html.contains("<script type=\"module\""))).containsExactly(true,
                            true, false);
        }

        @Test
        @DisplayName("제공자가 맡지 않은 주소는 404다")
        void page_withoutBundleUnknownPath_isNotFound() throws Exception {
            // Given
            String path = "/about";

            // When
            MockHttpServletResponse response = fetch(path);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("관리자 화면 번들이 없으면 관리자 주소는 404다")
        void admin_withoutBundle_isNotFound() throws Exception {
            // Given
            String path = "/kasl-admin";

            // When
            MockHttpServletResponse response = fetch(path);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("색인 제외 테스트")
    class IndexingOffTest {

        @Test
        @DisplayName("운영 환경이 아니면 첫 HTML에 noindex를 메타와 헤더로 낸다")
        void page_nonProduction_isNoindex() throws Exception {
            // Given
            long id = createPublished("색인되면 안 되는 글");

            // When
            MockHttpServletResponse response = fetch("/test-articles/" + id);

            // Then
            assertThat(List.of(String.valueOf(response.getHeader("X-Robots-Tag")),
                    String.valueOf(response.getContentAsString(StandardCharsets.UTF_8)
                            .contains("<meta name=\"robots\" content=\"noindex\" />"))))
                    .containsExactly("noindex", "true");
        }

        @Test
        @DisplayName("운영 환경이 아니면 robots.txt가 모두 막는다")
        void robots_nonProduction_disallowsEverything() throws Exception {
            // Given
            String path = "/robots.txt";

            // When
            String text = fetch(path).getContentAsString(StandardCharsets.UTF_8);

            // Then
            assertThat(text).isEqualTo("User-agent: *\nDisallow: /\n");
        }
    }
}
