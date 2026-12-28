package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import dev.isaacwell.kasl.publishing.PublishStatus;
import dev.isaacwell.kasl.publishing.Publishing;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.trash.Trash;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import dev.isaacwell.kasl.web.internal.Sitemap;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

/**
 * sitemap.xml과 robots.txt: 공개 글만 들어가는지, 언어별 주소와 대체 주소, 공개 상태가 바뀔 때의 갱신, AI 크롤러 설정.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = {
        "kasl.frontend.manifest=classpath:fixtures/first-html/kasl-manifest.json", "kasl.i18n.locales=ko,en",
        "kasl.admin.path=/mgr-test01", "kasl.seo.indexing=true"})
class SitemapRobotsTest {

    private static final String BASE = "https://www.example.org";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestArticles articles;

    @Autowired
    private Publishing publishing;

    @Autowired
    private Trash trash;

    @Autowired
    private Settings settings;

    @Autowired
    private Sitemap sitemap;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        clock.reset();
        sitemap.invalidate();
        // 설정 저장소는 값을 잠깐 메모리에 둔다. 저장했다가 지워, 앞 테스트의 값이 남지 않은 "저장된 값 없음"에서 시작한다.
        settings.set(SiteSettings.AI_CRAWLERS, AiCrawlerPolicy.BLOCK, SettingChange.because("시험 준비"));
        settings.reset(SiteSettings.AI_CRAWLERS, null, SettingChange.because("시험 준비"));
    }

    private long createPublished(Locale locale, String title) {
        long id = articles.create(locale, title);
        articles.with(id, article -> publishing.change(article, PublishStatus.PUBLISHED));
        return id;
    }

    private String fetchText(String path) throws Exception {
        return mockMvc.perform(get(path))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }

    private static String loc(String path) {
        return "<loc>" + BASE + path + "</loc>";
    }

    @Nested
    @DisplayName("sitemap.xml 테스트")
    class SitemapXmlTest {

        @Test
        @DisplayName("공개 글의 주소가 수정 시각과 함께 들어간다")
        void sitemap_publishedArticle_isListedWithLastmod() throws Exception {
            // Given
            long id = createPublished(Locale.KOREAN, "공개한 글");

            // When
            String xml = fetchText("/sitemap.xml");

            // Then
            assertThat(xml).containsPattern("<url><loc>" + BASE + "/test-articles/" + id
                    + "</loc><lastmod>[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9:]+Z</lastmod>");
        }

        @Test
        @DisplayName("임시 글, 숨긴 글, 휴지통 글은 들어가지 않는다")
        void sitemap_nonPublicArticles_areExcluded() throws Exception {
            // Given
            long draft = articles.create("임시 글");
            long hidden = createPublished(Locale.KOREAN, "숨길 글");
            articles.with(hidden, article -> publishing.change(article, PublishStatus.HIDDEN));
            long trashed = createPublished(Locale.KOREAN, "지울 글");
            articles.with(trashed, article -> trash.moveToTrash(article));

            // When
            String xml = fetchText("/sitemap.xml");

            // Then
            assertThat(xml).doesNotContain(loc("/test-articles/" + draft), loc("/test-articles/" + hidden),
                    loc("/test-articles/" + trashed));
        }

        @Test
        @DisplayName("자리 값이 없는 주소(고정 페이지, 목록)는 켠 언어마다 들어간다")
        void sitemap_fixedRoutes_areListedPerLocale() throws Exception {
            // Given
            String path = "/sitemap.xml";

            // When
            String xml = fetchText(path);

            // Then
            assertThat(xml).contains(loc("/"), loc("/about"), loc("/test-articles"), loc("/en"), loc("/en/about"),
                    loc("/en/test-articles"));
        }

        @Test
        @DisplayName("한 언어로만 제공하는 페이지는 그 언어의 주소만 대체 주소 없이 들어간다")
        void sitemap_singleLocaleRoute_isListedOnlyInThatLocale() throws Exception {
            // Given
            String path = "/sitemap.xml";

            // When
            String xml = fetchText(path);

            // Then
            assertThat(xml).contains("<url>" + loc("/history") + "</url>")
                    .doesNotContain(BASE + "/en/history");
        }

        @Test
        @DisplayName("검색에서 빼는 고정 페이지(noindex)는 들어가지 않는다")
        void sitemap_noindexRoute_isExcluded() throws Exception {
            // Given
            String path = "/sitemap.xml";

            // When
            String xml = fetchText(path);

            // Then
            assertThat(xml).contains(loc("/about"))
                    .doesNotContain("/link-only");
        }

        @Test
        @DisplayName("고정 주소에는 다른 언어 버전이 hreflang 대체 주소로 붙는다")
        void sitemap_fixedRoute_hasAlternates() throws Exception {
            // Given
            String path = "/sitemap.xml";

            // When
            String xml = fetchText(path);

            // Then
            assertThat(xml).contains("<url>" + loc("/about") + "<xhtml:link rel=\"alternate\" hreflang=\"ko\" href=\""
                    + BASE + "/about\"/><xhtml:link rel=\"alternate\" hreflang=\"en\" href=\"" + BASE
                    + "/en/about\"/></url>");
        }

        @Test
        @DisplayName("같은 번역 묶음의 글끼리 대체 주소로 묶인다")
        void sitemap_translationGroup_linksAlternates() throws Exception {
            // Given
            long korean = createPublished(Locale.KOREAN, "설명회");
            long english = createPublished(Locale.ENGLISH, "Briefing");
            UUID group = UUID.randomUUID();
            articles.with(korean, article -> article.joinTranslationGroup(group));
            articles.with(english, article -> article.joinTranslationGroup(group));

            // When
            String xml = fetchText("/sitemap.xml");

            // Then
            assertThat(xml).containsPattern(
                    "<url><loc>" + BASE + "/en/test-articles/" + english + "</loc><lastmod>[^<]+</lastmod>"
                            + "<xhtml:link rel=\"alternate\" hreflang=\"ko\" href=\"" + BASE + "/test-articles/"
                            + korean + "\"/>");
        }

        @Test
        @DisplayName("글을 공개하면 만들어 둔 sitemap을 버리고 다시 만든다")
        void sitemap_afterPublish_isRebuilt() throws Exception {
            // Given
            fetchText("/sitemap.xml");
            long id = createPublished(Locale.KOREAN, "방금 공개한 글");

            // When
            String xml = fetchText("/sitemap.xml");

            // Then
            assertThat(xml).contains(loc("/test-articles/" + id));
        }

        @Test
        @DisplayName("글을 숨기면 다음 sitemap에서 바로 빠진다")
        void sitemap_afterHide_dropsTheArticle() throws Exception {
            // Given
            long id = createPublished(Locale.KOREAN, "숨길 글");
            fetchText("/sitemap.xml");
            articles.with(id, article -> publishing.change(article, PublishStatus.HIDDEN));

            // When
            String xml = fetchText("/sitemap.xml");

            // Then
            assertThat(xml).doesNotContain(loc("/test-articles/" + id));
        }

        @Test
        @DisplayName("공개 상태 알림 없이 바뀐 것은 유효 시간 안에는 반영되지 않는다")
        void sitemap_changeWithoutEvent_staysCachedWithinTtl() throws Exception {
            // Given
            long id = createPublished(Locale.KOREAN, "공개한 글");
            fetchText("/sitemap.xml");
            TestArticles.db()
                    .sql("UPDATE site.test_article SET status = 'HIDDEN' WHERE id = :id")
                    .param("id", id)
                    .update();
            clock.advance(Duration.ofMinutes(9));

            // When
            String xml = fetchText("/sitemap.xml");

            // Then
            assertThat(xml).contains(loc("/test-articles/" + id));
        }

        @Test
        @DisplayName("유효 시간이 지나면 다시 만든다")
        void sitemap_afterTtl_isRebuilt() throws Exception {
            // Given
            long id = createPublished(Locale.KOREAN, "공개한 글");
            fetchText("/sitemap.xml");
            TestArticles.db()
                    .sql("UPDATE site.test_article SET status = 'HIDDEN' WHERE id = :id")
                    .param("id", id)
                    .update();
            clock.advance(Duration.ofMinutes(11));

            // When
            String xml = fetchText("/sitemap.xml");

            // Then
            assertThat(xml).doesNotContain(loc("/test-articles/" + id));
        }

        @Test
        @DisplayName("응답은 XML이고 매번 확인하게 내보낸다")
        void sitemap_response_isXmlAndNoCache() throws Exception {
            // Given
            String path = "/sitemap.xml";

            // When
            MockHttpServletResponse response = mockMvc.perform(get(path))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(response.getContentType()),
                    String.valueOf(response.getHeader("Cache-Control"))))
                    .containsExactly("200", "application/xml;charset=UTF-8", "no-cache");
        }

        @Test
        @DisplayName("관리자 주소는 sitemap에 들어가지 않는다")
        void sitemap_adminPath_isNotListed() throws Exception {
            // Given
            String path = "/sitemap.xml";

            // When
            String xml = fetchText(path);

            // Then
            assertThat(xml).doesNotContain("mgr-test01");
        }
    }

    @Nested
    @DisplayName("robots.txt 테스트")
    class RobotsTxtTest {

        @Test
        @DisplayName("API를 빼고 sitemap 주소를 적는다")
        void robots_default_disallowsApiAndListsSitemap() throws Exception {
            // Given
            String path = "/robots.txt";

            // When
            String text = fetchText(path);

            // Then
            assertThat(text).startsWith("User-agent: *\nDisallow: /api/\n")
                    .endsWith("Sitemap: " + BASE + "/sitemap.xml\n");
        }

        @Test
        @DisplayName("관리자 주소는 적지 않는다")
        void robots_adminPath_isNotRevealed() throws Exception {
            // Given
            String path = "/robots.txt";

            // When
            String text = fetchText(path);

            // Then
            assertThat(text).doesNotContain("mgr-test01", "admin");
        }

        @Test
        @DisplayName("기본은 알려진 AI 크롤러를 모두 막는다")
        void robots_default_blocksAiCrawlers() throws Exception {
            // Given
            String path = "/robots.txt";

            // When
            String text = fetchText(path);

            // Then
            assertThat(text).contains("User-agent: GPTBot\n", "User-agent: ClaudeBot\n", "User-agent: CCBot\n",
                    "User-agent: Google-Extended\n", "User-agent: Applebot-Extended\n", "User-agent: Bytespider\n",
                    "User-agent: PerplexityBot\n", "User-agent: meta-externalagent\n",
                    "User-agent: meta-webindexer\n", "User-agent: MistralAI-Training\n",
                    "User-agent: DuckAssistBot\n", "Disallow: /\n");
        }

        @Test
        @DisplayName("관리자가 허용으로 바꾸면 AI 크롤러를 막는 줄이 바로 빠진다")
        void robots_allowedBySetting_dropsAiCrawlerRules() throws Exception {
            // Given
            settings.set(SiteSettings.AI_CRAWLERS, AiCrawlerPolicy.ALLOW, SettingChange.because("고객사 요청"));

            // When
            String text = fetchText("/robots.txt");

            // Then
            assertThat(text).doesNotContain("GPTBot", "Disallow: /\n");
        }

        @Test
        @DisplayName("응답은 글자 파일이다")
        void robots_response_isPlainText() throws Exception {
            // Given
            String path = "/robots.txt";

            // When
            MockHttpServletResponse response = mockMvc.perform(get(path))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus() + " " + response.getContentType())
                    .isEqualTo("200 text/plain;charset=UTF-8");
        }
    }
}
