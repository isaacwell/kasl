package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.publishing.PublishStatus;
import dev.isaacwell.kasl.publishing.Publishing;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.web.internal.Sitemap;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

/**
 * 옛 주소의 301 응답: 없는 주소가 될 때만 규칙을 따르는지(살아 있는 페이지가 먼저), 쿼리와 언어 접두어, 캐시 헤더, 규칙 삭제의 반영. 사이트 설정 API로 바꾼 AI 크롤러 설정이
 * robots.txt에 바로 반영되는지도 여기서 본다(색인을 켠 앱이어야 robots.txt에 AI 크롤러 줄이 나온다).
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = {
        "kasl.frontend.manifest=classpath:fixtures/first-html/kasl-manifest.json", "kasl.i18n.locales=ko,en",
        "kasl.admin.path=/mgr-test01", "kasl.seo.indexing=true"})
class RedirectPageTest {

    private static final AtomicInteger TEST_COUNTER = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private Redirects redirects;

    @Autowired
    private TestArticles articles;

    @Autowired
    private Publishing publishing;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private Sitemap sitemap;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        // DB를 직접 비웠으므로 앞선 테스트가 설정 캐시에 남긴 값이 보이지 않게, 테스트마다 캐시 유효 시간보다 뒤의 시각에서 시작한다.
        clock.set(MutableClock.INITIAL.plus(Duration.ofHours(TEST_COUNTER.incrementAndGet())));
        sitemap.invalidate();
        redirects.invalidate();
    }

    private RedirectRule createRule(String oldPath, String newPath) {
        return redirects.add(new RedirectRequest(oldPath, newPath, false, null));
    }

    private long createPublished(Locale locale, String title) {
        long id = articles.create(locale, title);
        articles.with(id, article -> publishing.change(article, PublishStatus.PUBLISHED));
        return id;
    }

    private MockHttpServletResponse visit(String path) throws Exception {
        return mockMvc.perform(get(path))
                .andReturn()
                .getResponse();
    }

    private static String statusAndLocation(MockHttpServletResponse response) {
        return response.getStatus() + " " + response.getHeader("Location");
    }

    @Nested
    @DisplayName("handleRequest 테스트")
    class HandleRequestTest {

        @Test
        @DisplayName("라우트에 없는 주소에 규칙이 있으면 새 주소로 301이다")
        void handleRequest_unknownPathWithRule_redirectsPermanently() throws Exception {
            // Given
            createRule("/old-about", "/about");

            // When
            MockHttpServletResponse response = visit("/old-about");

            // Then
            assertThat(statusAndLocation(response)).isEqualTo("301 /about");
        }

        @Test
        @DisplayName("301 응답은 브라우저가 매번 다시 묻게 no-cache로 나간다")
        void handleRequest_redirect_isNotCachedPermanently() throws Exception {
            // Given
            createRule("/old-about", "/about");

            // When
            MockHttpServletResponse response = visit("/old-about");

            // Then
            assertThat(response.getHeader("Cache-Control")).isEqualTo("no-cache");
        }

        @Test
        @DisplayName("규칙이 없는 없는 주소는 그대로 404다")
        void handleRequest_unknownPathWithoutRule_isNotFound() throws Exception {
            // Given
            createRule("/old-about", "/about");

            // When
            MockHttpServletResponse response = visit("/old-other");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("요청의 쿼리는 새 주소에 붙이지 않는다")
        void handleRequest_withQuery_dropsQuery() throws Exception {
            // Given
            createRule("/old-about", "/about");

            // When
            MockHttpServletResponse response = visit("/old-about?page=2&utm_source=mail");

            // Then
            assertThat(statusAndLocation(response)).isEqualTo("301 /about");
        }

        @Test
        @DisplayName("살아 있는 페이지의 주소는 규칙이 있어도 보내지 않는다")
        void handleRequest_livePageWithRule_servesPage() throws Exception {
            // Given
            long id = createPublished(Locale.KOREAN, "공개 글");
            createRule("/test-articles/" + id, "/about");

            // When
            MockHttpServletResponse response = visit("/test-articles/" + id);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("데이터 페이지가 없음을 돌려준 주소는 규칙을 따른다")
        void handleRequest_missingDataPageWithRule_redirects() throws Exception {
            // Given
            long id = createPublished(Locale.KOREAN, "옮겨 간 글");
            createRule("/test-articles/987654", "/test-articles/" + id);

            // When
            MockHttpServletResponse response = visit("/test-articles/987654");

            // Then
            assertThat(statusAndLocation(response)).isEqualTo("301 /test-articles/" + id);
        }

        @Test
        @DisplayName("다른 언어 버전의 옛 주소는 언어 접두어를 다시 붙여 보낸다")
        void handleRequest_localizedOldPath_keepsLanguagePrefix() throws Exception {
            // Given
            createRule("/old-about", "/about");

            // When
            MockHttpServletResponse response = visit("/en/old-about");

            // Then
            assertThat(statusAndLocation(response)).isEqualTo("301 /en/about");
        }

        @Test
        @DisplayName("새 경로가 스스로 언어 접두어로 시작하면 그대로 보낸다")
        void handleRequest_targetWithOwnLanguagePrefix_isNotPrefixedAgain() throws Exception {
            // Given
            createRule("/english", "/en/about");

            // When
            MockHttpServletResponse response = visit("/en/english");

            // Then
            assertThat(statusAndLocation(response)).isEqualTo("301 /en/about");
        }

        @Test
        @DisplayName("한글 주소로 보낼 때 Location은 인코딩해서 나간다")
        void handleRequest_koreanTarget_encodesLocation() throws Exception {
            // Given
            createRule("/intro", "/소개");

            // When
            MockHttpServletResponse response = visit("/intro");

            // Then
            assertThat(response.getHeader("Location")).isEqualTo("/%EC%86%8C%EA%B0%9C");
        }

        @Test
        @DisplayName("규칙을 지우면 다음 요청부터 404다")
        void handleRequest_afterRuleRemoved_isNotFound() throws Exception {
            // Given
            RedirectRule rule = createRule("/old-about", "/about");
            visit("/old-about");
            redirects.remove(rule.id());

            // When
            MockHttpServletResponse response = visit("/old-about");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("관리자가 AI 크롤러를 허용으로 바꾸면 robots.txt에서 막는 줄이 바로 빠진다")
        void handleRequest_aiCrawlersAllowedByApi_updatesRobots() throws Exception {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            browser.putJson("/api/admin/settings/kasl.seo.ai-crawlers",
                    "{\"value\":\"ALLOW\",\"reason\":\"고객사 요청\"}");

            // When
            String text = visit("/robots.txt").getContentAsString(StandardCharsets.UTF_8);

            // Then
            assertThat(text).doesNotContain("GPTBot");
        }
    }

    @Nested
    @DisplayName("add 테스트")
    class AddTest {

        @Test
        @DisplayName("옛 경로에 언어 접두어를 넣으면 거부한다(규칙 하나가 모든 언어 버전에 적용된다)")
        void add_oldPathWithLanguagePrefix_isRejected() {
            // Given
            RedirectRequest request = new RedirectRequest("/en/old-about", "/about", false, null);

            // When
            Throwable thrown = catchThrowable(() -> redirects.add(request));

            // Then
            assertThat(thrown).isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("설정한 관리자 주소는 옛 경로로 쓸 수 없다")
        void add_configuredAdminPath_isRejected() {
            // Given
            RedirectRequest request = new RedirectRequest("/mgr-test01/old", "/about", false, null);

            // When
            Throwable thrown = catchThrowable(() -> redirects.add(request));

            // Then
            assertThat(thrown).isInstanceOf(InvalidInputException.class);
        }
    }

    @Nested
    @DisplayName("살아 있는 주소와 없는 주소 테스트")
    class LivePathTest {

        private JsonNode addByApi(AdminBrowser admin, String oldPath, String newPath, boolean prefix) {
            return admin.json(admin.postJson("/api/admin/redirects", "{\"oldPath\":\"" + oldPath + "\",\"newPath\":\""
                    + newPath + "\",\"prefix\":" + prefix + ",\"note\":null}"));
        }

        @Test
        @DisplayName("지금 쓰는 고정 주소를 옛 경로로 넣으면 저장하되 응답과 목록이 알린다")
        void add_liveOldPath_isFlagged() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            JsonNode live = addByApi(admin, "/about", "/history", false);
            JsonNode gone = addByApi(admin, "/old-about", "/history", false);
            JsonNode items = admin.json(admin.get("/api/admin/redirects"))
                    .get("items");

            // Then
            assertThat(List.of(live.get("oldPathLive")
                    .asBoolean(),
                    gone.get("oldPathLive")
                            .asBoolean(),
                    items.get(0)
                            .get("oldPathLive")
                            .asBoolean(),
                    items.get(1)
                            .get("oldPathLive")
                            .asBoolean()))
                    .containsExactly(true, false, false, true);
        }

        @Test
        @DisplayName("한 언어에만 있는 고정 주소도 지금 쓰는 주소다")
        void add_oldPathLiveInOneLocale_isFlagged() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            JsonNode rule = addByApi(admin, "/history", "/about", false);

            // Then
            assertThat(rule.get("oldPathLive")
                    .asBoolean()).isTrue();
        }

        @Test
        @DisplayName("새 경로가 사이트에 없는 주소이면 저장하되 알린다. 글 주소의 모양에 맞으면 알리지 않는다")
        void add_unknownNewPath_isFlagged() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            JsonNode typo = addByApi(admin, "/old-a", "/abuot", false);
            JsonNode article = addByApi(admin, "/old-b", "/test-articles/12", false);
            JsonNode english = addByApi(admin, "/old-c", "/en/about", false);

            // Then
            assertThat(List.of(typo.get("newPathKnown")
                    .asBoolean(),
                    article.get("newPathKnown")
                            .asBoolean(),
                    english.get("newPathKnown")
                            .asBoolean()))
                    .containsExactly(false, true, true);
        }

        @Test
        @DisplayName("새 경로가 지금 쓰는 고정 주소이면, 그 주소에 걸린 규칙이 있어도 그 주소로 보낸다")
        void add_newPathLiveWithRule_isNotShortened() throws Exception {
            // Given
            createRule("/about", "/history");

            // When
            RedirectRule rule = createRule("/old-about", "/about");

            // Then
            assertThat(rule.newPath() + " | " + statusAndLocation(visit("/old-about")))
                    .isEqualTo("/about | 301 /about");
        }

        @Test
        @DisplayName("지금 쓰는 고정 주소를 옛 경로로 넣어도, 그 주소를 가리키던 규칙은 그대로 둔다")
        void add_liveOldPath_keepsRulesPointingAtIt() throws Exception {
            // Given
            createRule("/old-about", "/about");

            // When
            createRule("/about", "/history");

            // Then
            assertThat(statusAndLocation(visit("/old-about"))).isEqualTo("301 /about");
        }

        @Test
        @DisplayName("접두 규칙의 옛 경로가 지금 쓰는 고정 주소이면, 그 주소로 가던 규칙은 두고 그 아래로 가던 규칙만 고친다")
        void add_livePrefixOldPath_retargetsOnlyBelow() throws Exception {
            // Given
            createRule("/old-list", "/test-articles");
            createRule("/old-post", "/test-articles/999");

            // When
            redirects.add(new RedirectRequest("/test-articles", "/news", true, null));

            // Then
            assertThat(List.of(statusAndLocation(visit("/old-list")), statusAndLocation(visit("/old-post"))))
                    .containsExactly("301 /test-articles", "301 /news/999");
        }

        @Test
        @DisplayName("지금 쓰는 주소를 거치더라도 돌고 도는 규칙은 거부한다")
        void add_cycleThroughLivePath_isRejected() {
            // Given
            createRule("/about", "/history");

            // When
            Throwable thrown = catchThrowable(() -> createRule("/history", "/about"));

            // Then
            assertThat(thrown).isInstanceOf(InvalidInputException.class);
        }
    }
}
