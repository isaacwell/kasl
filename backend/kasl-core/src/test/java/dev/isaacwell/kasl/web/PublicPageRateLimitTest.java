package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import dev.isaacwell.kasl.security.internal.ApiCallers;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * 데이터가 있는 공개 페이지의 첫 HTML에 거는 횟수 제한: 무엇을 세고 무엇을 세지 않는지, 공개 API의 몫과 어떻게 나뉘는지, 429 화면이 스크립트 없이 읽히는지.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = {
        "kasl.frontend.manifest=classpath:fixtures/first-html/kasl-manifest.json", "kasl.i18n.locales=ko,en",
        "kasl.admin.path=/mgr-test01", "kasl.seo.indexing=true",
        "kasl.security.rate-limit.callers.partner.secret=" + PublicPageRateLimitTest.CALLER_SECRET,
        "kasl.security.rate-limit.callers.partner.limit=1000"})
class PublicPageRateLimitTest {

    static final String CALLER_SECRET = "page-limit-caller-0123456789-abcdef";

    /** 기본값: 공개 페이지는 1분에 300번, 검색은 1분에 30번. */
    private static final int PAGE_LIMIT = 300;

    private static final int SEARCH_LIMIT = 30;

    private static final String LIST = "/test-articles";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        clock.reset();
    }

    private MockHttpServletResponse perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request)
                .andReturn()
                .getResponse();
    }

    private MockHttpServletResponse visit(String path) throws Exception {
        return perform(get(path));
    }

    private MockHttpServletResponse search(String path) throws Exception {
        return perform(get(path).queryParam("q", "안내"));
    }

    private void useUpPages(String path) throws Exception {
        for (int count = 0; count < PAGE_LIMIT; count++) {
            assertThat(visit(path).getStatus()).as("한도 안의 상태 코드")
                    .isEqualTo(200);
        }
    }

    private void useUpSearches(String path) throws Exception {
        for (int count = 0; count < SEARCH_LIMIT; count++) {
            assertThat(search(path).getStatus()).as("한도 안의 상태 코드")
                    .isEqualTo(200);
        }
    }

    @Nested
    @DisplayName("세는 범위 테스트")
    class CountingTest {

        @Test
        @DisplayName("데이터가 있는 페이지는 1분에 300번을 넘으면 429이고, 창이 끝나면 다시 열린다")
        void page_overPageLimit_isLimitedUntilWindowEnds() throws Exception {
            // Given
            useUpPages(LIST);

            // When
            int limited = visit(LIST).getStatus();
            clock.advance(Duration.ofSeconds(61));
            int afterWindow = visit(LIST).getStatus();

            // Then
            assertThat(List.of(limited, afterWindow)).containsExactly(429, 200);
        }

        @Test
        @DisplayName("페이지의 몫은 공개 API의 몫과 다르다: 페이지가 한도를 넘어도 공개 API는 된다")
        void page_overPageLimit_leavesPublicApiOpen() throws Exception {
            // Given
            useUpPages(LIST);
            visit(LIST);

            // When
            MockHttpServletResponse response = visit("/api/public/test/notes");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("등록한 서버 호출자의 비밀 값을 보내도 첫 HTML의 한도는 방문자와 같다: 별도 한도는 공개 API에만 적용된다")
        void page_registeredCaller_isCountedAsVisitor() throws Exception {
            // Given
            useUpPages(LIST);

            // When
            MockHttpServletResponse page = perform(get(LIST).header(ApiCallers.HEADER, CALLER_SECRET));

            // Then
            assertThat(page.getStatus()).isEqualTo(429);
        }

        @Test
        @DisplayName("한 방문자가 한도를 넘어도 다른 IP의 방문자는 막히지 않는다")
        void page_otherVisitor_isNotLimited() throws Exception {
            // Given
            useUpPages(LIST);
            visit(LIST);

            // When
            MockHttpServletResponse response = perform(get(LIST).with(request -> {
                request.setRemoteAddr("198.51.100.77");
                return request;
            }));

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @ParameterizedTest
        @ValueSource(strings = {"/about", "/assets/index-abc123.js", "/robots.txt", "/sitemap.xml", "/mgr-test01"})
        @DisplayName("미리 만든 페이지, 정적 파일, robots.txt, sitemap.xml, 관리자 화면의 HTML은 세지 않는다")
        void page_uncountedPath_isServedAfterLimit(String path) throws Exception {
            // Given
            useUpPages(LIST);
            visit(LIST);

            // When
            MockHttpServletResponse response = visit(path);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("없는 주소는 한도를 넘은 뒤에도 404다")
        void page_unknownPath_isNotFoundAfterLimit() throws Exception {
            // Given
            useUpPages(LIST);
            visit(LIST);

            // When
            MockHttpServletResponse response = visit("/no-such-page");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("검색어가 있는 페이지는 1분에 30번을 넘으면 429이고, 검색어 없는 페이지는 계속 된다")
        void page_overSearchLimit_limitsSearchOnly() throws Exception {
            // Given
            useUpSearches(LIST);

            // When
            List<Integer> statuses = List.of(search(LIST).getStatus(), visit(LIST).getStatus());

            // Then
            assertThat(statuses).containsExactly(429, 200);
        }

        @Test
        @DisplayName("페이지의 검색과 공개 API의 검색은 한 몫이다: API로 다 쓰면 페이지 검색도 429다")
        void page_searchLimitUsedByApi_isLimited() throws Exception {
            // Given
            useUpSearches("/api/public/test/notes");

            // When
            MockHttpServletResponse response = search(LIST);

            // Then
            assertThat(response.getStatus()).isEqualTo(429);
        }

        @ParameterizedTest
        @ValueSource(strings = {LIST, "/api/public/test/notes"})
        @DisplayName("빈 검색어를 앞에 덧붙여 두 번 보내도 검색으로 센다")
        void page_repeatedSearchParameter_isCountedAsSearch(String path) throws Exception {
            // Given
            useUpSearches(LIST);

            // When
            MockHttpServletResponse response = perform(get(path).queryParam("q", "", "안내"));

            // Then
            assertThat(response.getStatus()).isEqualTo(429);
        }
    }

    @Nested
    @DisplayName("429 화면 테스트")
    class LimitedPageTest {

        @Test
        @DisplayName("다시 올 때를 알리고, 캐시와 검색 결과에 남지 않게 한다")
        void limited_headers_tellWhenToRetryAndForbidCaching() throws Exception {
            // Given
            useUpSearches(LIST);
            clock.advance(Duration.ofSeconds(20));

            // When
            MockHttpServletResponse response = search(LIST);

            // Then
            assertThat(List.of(String.valueOf(response.getHeader("Retry-After")), String.valueOf(response.getHeader(
                    "Cache-Control")), String.valueOf(response.getHeader("X-Robots-Tag")), String.valueOf(
                            response
                                    .getContentType())))
                    .containsExactly("40", "no-store", "noindex", "text/html;charset=UTF-8");
        }

        @Test
        @DisplayName("스크립트 없이 읽힌다: 언어, 제목, 본문 영역이 있고 화면을 띄우는 스크립트가 없다")
        void limited_html_isReadableWithoutScript() throws Exception {
            // Given
            useUpSearches(LIST);

            // When
            String html = search(LIST).getContentAsString(StandardCharsets.UTF_8);

            // Then
            assertThat(html).contains("<html lang=\"ko\">", "<title>요청이 많습니다</title>",
                    "<main><h1>요청이 많습니다</h1><p>짧은 시간에 요청이 많아 잠시 이용을 제한했습니다. 60초 뒤에 다시 시도해 주세요.</p></main>")
                    .doesNotContain("<script");
        }

        @Test
        @DisplayName("다른 언어의 주소에는 그 언어로 답한다")
        void limited_otherLocale_usesThatLanguage() throws Exception {
            // Given
            useUpSearches(LIST);

            // When
            String html = search("/en" + LIST).getContentAsString(StandardCharsets.UTF_8);

            // Then
            assertThat(html).contains("<html lang=\"en\">", "<title>Too many requests</title>",
                    "Please try again in 60 seconds.");
        }
    }
}
