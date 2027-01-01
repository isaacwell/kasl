package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.files.OgImage;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates;
import dev.isaacwell.kasl.publishing.PublishStatus;
import dev.isaacwell.kasl.publishing.Publishing;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestPublicPages;
import dev.isaacwell.kasl.trash.Trash;
import dev.isaacwell.kasl.web.internal.FirstHtml;
import dev.isaacwell.kasl.web.internal.FrontendBundle;
import dev.isaacwell.kasl.web.internal.RouteTable;
import dev.isaacwell.kasl.web.internal.RssFeeds;
import dev.isaacwell.kasl.web.internal.ShareImages;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import dev.isaacwell.kasl.web.internal.Sitemap;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 첫 HTML: 프론트 빌드 산출물(테스트용 HTML 템플릿과 라우트 목록)의 자리 표시를 채워 내보내는 것, 404, 관리자 화면의 HTML 템플릿, 정적 파일, 캐시 헤더, 이스케이프.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = {
        "kasl.frontend.manifest=classpath:fixtures/first-html/kasl-manifest.json", "kasl.i18n.locales=ko,en",
        "kasl.admin.path=/mgr-test01", "kasl.seo.indexing=true"})
class FirstHtmlTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private static final Pattern DATA = Pattern
            .compile("<script type=\"application/json\" id=\"kasl-data\">(.*?)</script>", Pattern.DOTALL);

    private static final Pattern JSON_LD = Pattern.compile("<script type=\"application/ld\\+json\">(.*?)</script>",
            Pattern.DOTALL);

    /** 공격 문자열이 든 제목: 스크립트 태그 닫기, 속성 탈출, 줄 구분 문자, 앰퍼샌드. */
    private static final String ATTACK = "</script><script>window.__xss=1</script> \" onfocus=\"window.__xss=2 "
            + (char) 0x2028 + "줄" + (char) 0x2029 + "끝 & <b>";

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
    private FrontendBundle bundle;

    @Autowired
    private RouteTable routes;

    @Autowired
    private KaslLocales locales;

    @Autowired
    private MessageSource messages;

    @Autowired
    private RssFeeds feeds;

    @Autowired
    private MutableClock clock;

    @Autowired
    private AdminTestClient admins;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        clock.reset();
        sitemap.invalidate();
        // 설정 저장소는 값을 잠깐 메모리에 둔다. 테스트마다 같은 값에서 시작하게 직접 정한다.
        settings.set(SiteSettings.SITE_NAME, "ko", "시험 사이트", SettingChange.withoutReason());
        settings.set(SiteSettings.SITE_NAME, "en", "Test Site", SettingChange.withoutReason());
    }

    private long createPublished(String title) {
        long id = articles.create(title);
        articles.with(id, article -> publishing.change(article, PublishStatus.PUBLISHED));
        return id;
    }

    private long createPublished(Locale locale, String title) {
        long id = articles.create(locale, title);
        articles.with(id, article -> publishing.change(article, PublishStatus.PUBLISHED));
        return id;
    }

    private MockHttpServletResponse fetch(String path) throws Exception {
        return mockMvc.perform(get(path))
                .andReturn()
                .getResponse();
    }

    /** 쿼리를 붙여 첫 HTML을 받는다. 이름과 값을 번갈아 적는다 */
    private String search(String path, String... queryPairs) throws Exception {
        MockHttpServletRequestBuilder request = get(path);
        for (int index = 0; index < queryPairs.length; index += 2) {
            request = request.queryParam(queryPairs[index], queryPairs[index + 1]);
        }
        return mockMvc.perform(request)
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }

    private String html(String path) throws Exception {
        return fetch(path).getContentAsString(StandardCharsets.UTF_8);
    }

    private static JsonNode initialData(String html) {
        Matcher matcher = DATA.matcher(html);
        assertThat(matcher.find()).as("초기 데이터 스크립트")
                .isTrue();
        return JSON.readTree(matcher.group(1));
    }

    private static JsonNode jsonLd(String html, String type) {
        Matcher matcher = JSON_LD.matcher(html);
        while (matcher.find()) {
            JsonNode node = JSON.readTree(matcher.group(1));
            if (type.equals(node.path("@type")
                    .asString(""))) {
                return node;
            }
        }
        throw new AssertionError("JSON-LD가 없습니다: " + type);
    }

    @Nested
    @DisplayName("데이터 페이지 테스트")
    class DataPageTest {

        @Test
        @DisplayName("공개 글의 주소는 200이고 제목이 \"글 제목 - 사이트명\"이다")
        void page_publishedArticle_hasTitleWithSiteName() throws Exception {
            // Given
            long id = createPublished("하반기 설명회");

            // When
            MockHttpServletResponse response = fetch("/test-articles/" + id);

            // Then
            assertThat(response.getStatus() + " " + response.getContentAsString(StandardCharsets.UTF_8)
                    .contains("<title>하반기 설명회 - 시험 사이트</title>")).isEqualTo("200 true");
        }

        @Test
        @DisplayName("공개 주소의 첫 HTML에는 화면이 읽을 사이트 이름 메타가 있다")
        void page_publishedArticle_hasSiteNameMeta() throws Exception {
            // Given
            long id = createPublished("하반기 설명회");

            // When
            String html = html("/test-articles/" + id);

            // Then
            assertThat(html).contains("<meta name=\"kasl-site-name\" content=\"시험 사이트\" />");
        }

        @Test
        @DisplayName("사이트 이름을 정하지 않아도 사이트 이름 메타는 빈 값으로 있다(서버가 채운 HTML임을 화면이 안다)")
        void page_withoutSiteName_hasEmptySiteNameMeta() throws Exception {
            // Given
            long id = createPublished("하반기 설명회");
            TestArticles.db()
                    .sql("DELETE FROM kasl.setting WHERE key = :key")
                    .param("key", SiteSettings.SITE_NAME.name())
                    .update();
            settings.invalidate();

            // When
            String html = html("/test-articles/" + id);

            // Then
            assertThat(html).contains("<meta name=\"kasl-site-name\" content=\"\" />",
                    "<meta name=\"kasl-site-name-en\" content=\"\" />");
        }

        @Test
        @DisplayName("다른 언어의 사이트 이름도 메타로 싣고, 그 언어의 이름을 정하지 않았으면 그 언어의 첫 HTML과 같게 기본 언어의 이름이다")
        void page_otherLocale_hasSameNameAsItsFirstHtml() throws Exception {
            // Given
            String before = html("/about");
            TestArticles.db()
                    .sql("DELETE FROM kasl.setting WHERE key = :key AND locale = 'en'")
                    .param("key", SiteSettings.SITE_NAME.name())
                    .update();
            settings.invalidate();

            // When
            String after = html("/about");
            String english = html("/en/about");

            // Then
            assertThat(before).contains("<meta name=\"kasl-site-name-en\" content=\"Test Site\" />");
            assertThat(after).contains("<meta name=\"kasl-site-name-en\" content=\"시험 사이트\" />");
            assertThat(english).contains("<meta name=\"kasl-site-name\" content=\"시험 사이트\" />");
        }

        @Test
        @DisplayName("서버 본문은 #root 안에 data-kasl-ssr 표시와 함께 제목과 본문 HTML로 들어간다")
        void page_publishedArticle_hasServerBody() throws Exception {
            // Given
            long id = createPublished("하반기 설명회");
            articles.with(id, article -> article.changeBody("<p>본문 문단입니다.</p>", 1));

            // When
            String html = html("/test-articles/" + id);

            // Then
            assertThat(html).containsPattern(
                    "<div id=\"root\"><div data-kasl-ssr><h1>하반기 설명회</h1><time datetime=\"[^\"]+\">[0-9-]+</time>"
                            + "<p>본문 문단입니다.</p></div></div>");
        }

        @Test
        @DisplayName("canonical과 og 메타가 사이트 주소로 만든 절대 주소로 들어간다")
        void page_publishedArticle_hasCanonicalAndOpenGraph() throws Exception {
            // Given
            long id = createPublished("하반기 설명회");

            // When
            String html = html("/test-articles/" + id);

            // Then
            assertThat(html).contains(
                    "<link rel=\"canonical\" href=\"https://www.example.org/test-articles/" + id + "\" />",
                    "<meta property=\"og:type\" content=\"article\" />",
                    "<meta property=\"og:title\" content=\"하반기 설명회\" />",
                    "<meta property=\"og:site_name\" content=\"시험 사이트\" />");
        }

        @Test
        @DisplayName("설명을 주지 않으면 본문의 글자로 설명 메타를 만든다")
        void page_withoutDescription_usesBodyText() throws Exception {
            // Given
            long id = createPublished("하반기 설명회");
            articles.with(id, article -> article.changeBody("<p>첫 문단입니다.</p><p>둘째 문단.</p>", 1));

            // When
            String html = html("/test-articles/" + id);

            // Then
            assertThat(html).contains("<meta name=\"description\" content=\"첫 문단입니다. 둘째 문단.\" />");
        }

        @Test
        @DisplayName("초기 데이터는 공개 API 주소와 그 응답을 kasl-data 스크립트에 담는다")
        void page_publishedArticle_hasInitialData() throws Exception {
            // Given
            long id = createPublished("하반기 설명회");

            // When
            JsonNode query = initialData(html("/test-articles/" + id)).get("queries")
                    .get(0);

            // Then
            assertThat(List.of(query.get("url")
                    .asString(),
                    query.get("data")
                            .get("title")
                            .asString(),
                    String.valueOf(query.get("data")
                            .get("slug")
                            .isNull())))
                    .containsExactly("/api/public/test/articles/" + id, "하반기 설명회", "true");
        }

        @Test
        @DisplayName("게시물형 글에는 Article과 경로(BreadcrumbList)의 JSON-LD가 들어간다")
        void page_article_hasJsonLd() throws Exception {
            // Given
            long id = createPublished("하반기 설명회");

            // When
            String html = html("/test-articles/" + id);

            // Then
            assertThat(List.of(jsonLd(html, "Article").get("headline")
                    .asString(),
                    jsonLd(html, "BreadcrumbList").get("itemListElement")
                            .get(1)
                            .get("name")
                            .asString()))
                    .containsExactly("하반기 설명회", "시험 글");
        }

        @Test
        @DisplayName("다른 언어의 글은 접두어가 붙은 주소에서 그 언어의 lang과 locale이 붙은 API 주소로 나간다")
        void page_otherLocale_usesPrefixAndLocaleQuery() throws Exception {
            // Given
            long id = createPublished(Locale.ENGLISH, "Briefing");

            // When
            String html = html("/en/test-articles/" + id);

            // Then
            assertThat(
                    List.of(html.contains("<html lang=\"en\">"), html.contains("<title>Briefing - Test Site</title>"),
                            initialData(html).get("queries")
                                    .get(0)
                                    .get("url")
                                    .asString()
                                    .equals("/api/public/test/articles/" + id + "?locale=en")))
                    .containsExactly(true, true, true);
        }

        @Test
        @DisplayName("같은 번역 묶음의 공개 글끼리 hreflang과 x-default로 이어진다")
        void page_translationGroup_hasHreflangAlternates() throws Exception {
            // Given
            long korean = createPublished("설명회");
            long english = createPublished(Locale.ENGLISH, "Briefing");
            UUID group = UUID.randomUUID();
            articles.with(korean, article -> article.joinTranslationGroup(group));
            articles.with(english, article -> article.joinTranslationGroup(group));

            // When
            String html = html("/en/test-articles/" + english);

            // Then
            assertThat(html).contains(
                    "<link rel=\"alternate\" hreflang=\"en\" href=\"https://www.example.org/en/test-articles/"
                            + english + "\" />",
                    "<link rel=\"alternate\" hreflang=\"ko\" href=\"https://www.example.org/test-articles/" + korean
                            + "\" />",
                    "<link rel=\"alternate\" hreflang=\"x-default\" href=\"https://www.example.org/test-articles/"
                            + korean + "\" />");
        }

        @Test
        @DisplayName("목록에는 공개 글의 링크만 들어간다")
        void page_list_linksOnlyPublishedArticles() throws Exception {
            // Given
            long published = createPublished("공개한 글");
            long draft = articles.create("임시 글");

            // When
            String html = html("/test-articles");

            // Then
            assertThat(List.of(html.contains("<a href=\"/test-articles/" + published + "\">공개한 글</a>"),
                    html.contains("/test-articles/" + draft + "\""), html.contains("임시 글")))
                    .containsExactly(true, false, false);
        }

        @Test
        @DisplayName("쪽 번호가 다른 목록은 제목과 canonical이 다르다")
        void page_listSecondPage_hasOwnTitleAndCanonical() throws Exception {
            // Given
            createPublished("공개한 글");

            // When
            String html = mockMvc.perform(get("/test-articles").queryParam("page", "2"))
                    .andReturn()
                    .getResponse()
                    .getContentAsString(StandardCharsets.UTF_8);

            // Then
            assertThat(html).contains("<title>시험 글 2페이지 - 시험 사이트</title>",
                    "<link rel=\"canonical\" href=\"https://www.example.org/test-articles?page=2\" />");
        }

        @Test
        @DisplayName("제공자가 색인 제외를 알린 페이지(검색 결과)는 noindex, follow다")
        void page_searchResult_isNoindexFollow() throws Exception {
            // Given
            createPublished("공개한 글");

            // When
            String html = mockMvc.perform(get("/test-articles").queryParam("q", "공개"))
                    .andReturn()
                    .getResponse()
                    .getContentAsString(StandardCharsets.UTF_8);

            // Then
            assertThat(html).contains("<meta name=\"robots\" content=\"noindex, follow\" />");
        }

        @Test
        @DisplayName("라우트가 검색에서 뺀 고정 페이지는 noindex, follow이고 다른 고정 페이지는 색인한다")
        void page_noindexRoute_isNoindexFollow() throws Exception {
            // When
            String linkOnly = mockMvc.perform(get("/link-only"))
                    .andReturn()
                    .getResponse()
                    .getContentAsString(StandardCharsets.UTF_8);
            String about = mockMvc.perform(get("/about"))
                    .andReturn()
                    .getResponse()
                    .getContentAsString(StandardCharsets.UTF_8);

            // Then
            assertThat(linkOnly).contains("<meta name=\"robots\" content=\"noindex, follow\" />");
            assertThat(about).doesNotContain("noindex");
        }

        @Test
        @DisplayName("검색 결과 목록의 제목과 og:title에 검색어가 들어간다")
        void page_searchResult_hasQueryInTitle() throws Exception {
            // When
            String html = search("/test-articles", "q", "공개");

            // Then
            assertThat(html).contains("<title>&#39;공개&#39; 검색 결과 - 시험 글 - 시험 사이트</title>",
                    "<meta property=\"og:title\" content=\"&#39;공개&#39; 검색 결과 - 시험 글\" />");
        }

        @Test
        @DisplayName("검색 결과의 2쪽부터 제목에 쪽 번호가 붙는다")
        void page_searchResultSecondPage_hasPageNumber() throws Exception {
            // When
            String html = search("/test-articles", "q", "공개", "page", "2");

            // Then
            assertThat(html).contains("<title>&#39;공개&#39; 검색 결과 2페이지 - 시험 글 - 시험 사이트</title>");
        }

        @Test
        @DisplayName("영어 페이지의 검색 결과 제목은 영어 문구다")
        void page_searchResultInEnglish_usesEnglishTitle() throws Exception {
            // When
            String html = search("/en/test-articles", "q", "notice");

            // Then
            assertThat(html).contains("<title>Search results for &quot;notice&quot; - ");
        }

        @Test
        @DisplayName("검색어는 공백을 정리하고 30자에서 잘라 제목에 넣는다")
        void page_longSearchQuery_isTrimmedInTitle() throws Exception {
            // Given: 40자. 앞뒤와 사이의 공백은 정리된다
            String query = "  " + "가".repeat(20) + "   " + "나".repeat(19) + " ";

            // When
            String html = mockMvc.perform(get("/test-articles").queryParam("q", query))
                    .andReturn()
                    .getResponse()
                    .getContentAsString(StandardCharsets.UTF_8);

            // Then
            assertThat(html).contains("<title>&#39;" + "가".repeat(20) + " " + "나".repeat(9)
                    + "…&#39; 검색 결과 - 시험 글 - 시험 사이트</title>");
        }

        @Test
        @DisplayName("검색어의 HTML은 이스케이프되어 제목 밖으로 나가지 않는다")
        void page_attackInSearchQuery_isEscaped() throws Exception {
            // When
            String html = mockMvc.perform(get("/test-articles").queryParam("q", "</title><script>x</script>"))
                    .andReturn()
                    .getResponse()
                    .getContentAsString(StandardCharsets.UTF_8);

            // Then
            assertThat(html).doesNotContain("<script>x</script>")
                    .contains("<title>&#39;&lt;/title&gt;&lt;script&gt;x&lt;/script&gt;&#39; 검색 결과");
        }

        @Test
        @DisplayName("공백뿐인 검색어는 검색이 아니다: 제목은 목록의 제목이고 색인한다")
        void page_blankSearchQuery_isPlainList() throws Exception {
            // When
            String html = mockMvc.perform(get("/test-articles").queryParam("q", "   "))
                    .andReturn()
                    .getResponse()
                    .getContentAsString(StandardCharsets.UTF_8);

            // Then
            assertThat(html).contains("<title>시험 글 - 시험 사이트</title>")
                    .doesNotContain("noindex");
        }
    }

    @Nested
    @DisplayName("라우트가 제공하는 언어 테스트")
    class RouteLocalesTest {

        @Test
        @DisplayName("제공하지 않는 언어의 주소는 제공하는 언어의 같은 주소로 302이고 요청한 언어를 쿼리로 넘긴다")
        void page_unsupportedLocale_redirectsWithRequestedLocale() throws Exception {
            // When
            MockHttpServletResponse response = mockMvc.perform(get("/en/history").queryParam("page", "2"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), response.getHeader("Location"),
                    response.getHeader("Cache-Control"))).containsExactly("302", "/history?unavailable=en", "no-cache");
        }

        @Test
        @DisplayName("한 언어로만 제공하는 페이지에는 다른 언어의 hreflang이 없다")
        void page_singleLocaleRoute_hasNoAlternates() throws Exception {
            // When
            String html = html("/history");

            // Then
            assertThat(html).contains("<title>연혁 - 시험 사이트</title>")
                    .doesNotContain("hreflang");
        }

        @Test
        @DisplayName("어느 언어로도 없는 주소는 여전히 404다")
        void page_unknownPathInOtherLocale_isStillNotFound() throws Exception {
            // When
            MockHttpServletResponse response = fetch("/en/history-old");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("고정 페이지 테스트")
    class PrerenderedPageTest {

        @Test
        @DisplayName("고정 페이지는 프리렌더한 HTML에 라우트 목록의 제목과 설명을 넣어 내보낸다")
        void page_prerendered_fillsMetaIntoPrerenderedHtml() throws Exception {
            // Given
            String path = "/about";

            // When
            String html = html(path);

            // Then
            assertThat(html).contains("<title>소개 - 시험 사이트</title>",
                    "<meta name=\"description\" content=\"시험 사이트를 소개합니다\" />",
                    "<div id=\"root\" data-kasl-render=\"prerender\"><main><h1>소개</h1></main></div>");
        }

        @Test
        @DisplayName("고정 주소는 그 라우트가 있는 언어끼리 hreflang으로 이어진다")
        void page_prerendered_hasHreflangForAllLocales() throws Exception {
            // Given
            String path = "/en/about";

            // When
            String html = html(path);

            // Then
            assertThat(html).contains("<html lang=\"en\">",
                    "<link rel=\"alternate\" hreflang=\"ko\" href=\"https://www.example.org/about\" />",
                    "<link rel=\"alternate\" hreflang=\"en\" href=\"https://www.example.org/en/about\" />",
                    "<link rel=\"alternate\" hreflang=\"x-default\" href=\"https://www.example.org/about\" />");
        }

        @Test
        @DisplayName("섞인 페이지(첫 화면)는 프리렌더 HTML에 제공자의 초기 데이터만 더한다")
        void page_mixedHome_addsInitialDataOnly() throws Exception {
            // Given
            createPublished("공개한 글");

            // When
            String html = html("/");

            // Then
            assertThat(List.of(html.contains("data-kasl-render=\"prerender\"><main><h1>첫 화면</h1></main>"),
                    html.contains("data-kasl-ssr"), initialData(html).get("queries")
                            .get(0)
                            .get("url")
                            .asString()
                            .equals("/api/public/test/articles?size=3")))
                    .containsExactly(true, false, true);
        }

        @Test
        @DisplayName("첫 화면에는 단체와 사이트의 JSON-LD가 들어간다")
        void page_home_hasOrganizationJsonLd() throws Exception {
            // Given
            String path = "/";

            // When
            String html = html(path);

            // Then
            assertThat(List.of(jsonLd(html, "Organization").get("name")
                    .asString(),
                    jsonLd(html, "WebSite").get("url")
                            .asString()))
                    .containsExactly("시험 사이트", "https://www.example.org/");
        }

        @Test
        @DisplayName("소유 확인 값을 설정하면 첫 화면에 메타 태그로 들어간다")
        void page_home_hasSiteVerificationMeta() throws Exception {
            // Given
            settings.set(SiteSettings.NAVER_SITE_VERIFICATION, "naver-abc123", SettingChange.withoutReason());

            // When
            String html = html("/");

            // Then
            assertThat(html).contains("<meta name=\"naver-site-verification\" content=\"naver-abc123\" />");
        }
    }

    @Nested
    @DisplayName("없는 주소 테스트")
    class NotFoundTest {

        @Test
        @DisplayName("임시 글의 주소는 404 상태 코드다")
        void page_draftArticle_isNotFound() throws Exception {
            // Given
            long id = articles.create("임시 글");

            // When
            MockHttpServletResponse response = fetch("/test-articles/" + id);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("404 응답에는 임시 글의 제목이 들어 있지 않다")
        void page_draftArticle_doesNotLeakTitle() throws Exception {
            // Given
            long id = articles.create("아직 비공개인 제목");

            // When
            String html = html("/test-articles/" + id);

            // Then
            assertThat(html).doesNotContain("아직 비공개인 제목");
        }

        @Test
        @DisplayName("숨긴 글의 주소는 404다")
        void page_hiddenArticle_isNotFound() throws Exception {
            // Given
            long id = createPublished("숨길 글");
            articles.with(id, article -> publishing.change(article, PublishStatus.HIDDEN));

            // When
            MockHttpServletResponse response = fetch("/test-articles/" + id);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("휴지통으로 옮긴 글의 주소는 404다")
        void page_trashedArticle_isNotFound() throws Exception {
            // Given
            long id = createPublished("지울 글");
            articles.with(id, article -> trash.moveToTrash(article));

            // When
            MockHttpServletResponse response = fetch("/test-articles/" + id);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("다른 언어의 주소로는 그 글에 닿지 않는다(404)")
        void page_otherLocalePath_isNotFound() throws Exception {
            // Given
            long id = createPublished("한국어 글");

            // When
            MockHttpServletResponse response = fetch("/en/test-articles/" + id);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("숫자가 아닌 id는 404다")
        void page_nonNumericId_isNotFound() throws Exception {
            // Given
            String path = "/test-articles/abc";

            // When
            MockHttpServletResponse response = fetch(path);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("라우트 목록에 없는 주소는 404이고 색인되지 않게 표시한다")
        void page_unknownPath_isNotFoundAndNoindex() throws Exception {
            // Given
            String path = "/no-such-page";

            // When
            MockHttpServletResponse response = fetch(path);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(response.getHeader("X-Robots-Tag")),
                    String.valueOf(response.getHeader("Cache-Control")),
                    String.valueOf(response.getContentAsString(StandardCharsets.UTF_8)
                            .contains("<meta name=\"robots\" content=\"noindex\" />"))))
                    .containsExactly("404", "noindex", "no-store", "true");
        }

        @Test
        @DisplayName("404 화면도 같은 HTML 템플릿으로 나가고 제목과 본문이 그 주소의 언어다")
        void page_unknownPathInEnglish_usesEnglishNotFoundPage() throws Exception {
            // Given
            String path = "/en/no-such-page";

            // When
            String html = html(path);

            // Then
            assertThat(html).contains("<html lang=\"en\">", "<title>Page not found - Test Site</title>",
                    "<div data-kasl-ssr><h1>Page not found</h1>", "<a href=\"/en\">");
        }

        @Test
        @DisplayName("메뉴에 있는데 아직 없는 페이지는 404 상태 그대로 화면과 같은 준비 중 문구로 나간다")
        void page_menuPathWithoutRoute_isNotFoundWithPendingText() throws Exception {
            // Given
            String path = "/planned";

            // When
            MockHttpServletResponse response = fetch(path);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(response.getContentAsString(StandardCharsets.UTF_8))
                    .contains("<title>준비 중인 페이지입니다 - 시험 사이트</title>", "<meta name=\"robots\" content=\"noindex\" />",
                            "<div data-kasl-ssr><h1>준비 중인 페이지입니다</h1><p>메뉴에는 있지만 아직 내용이 등록되지 않았습니다.</p>")
                    .doesNotContain("페이지를 찾을 수 없습니다");
        }

        @Test
        @DisplayName("메뉴에 있고 라우트도 있지만 내용이 없는 주소도 준비 중 문구로 나가고, 문구는 그 주소의 언어다")
        void page_menuPathWithoutContentInEnglish_usesEnglishPendingText() throws Exception {
            // Given
            String path = "/en/test-articles/999999";

            // When
            MockHttpServletResponse response = fetch(path);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(response.getContentAsString(StandardCharsets.UTF_8)).contains(
                    "<title>This page is not ready yet - Test Site</title>",
                    "<h1>This page is not ready yet</h1>");
        }

        @Test
        @DisplayName("메뉴에 있는 주소의 아래 주소는 준비 중이 아니라 없는 페이지다")
        void page_belowMenuPath_usesNotFoundText() throws Exception {
            // Given
            String path = "/planned/1";

            // When
            String html = html(path);

            // Then
            assertThat(html).contains("<h1>페이지를 찾을 수 없습니다</h1>")
                    .doesNotContain("준비 중");
        }

        @Test
        @DisplayName("404 HTML 템플릿에도 그 주소의 언어로 된 사이트 이름 메타가 있다")
        void page_unknownPathInEnglish_hasSiteNameMeta() throws Exception {
            // Given
            String path = "/en/no-such-page";

            // When
            String html = html(path);

            // Then
            assertThat(html).contains("<meta name=\"kasl-site-name\" content=\"Test Site\" />",
                    "<meta name=\"kasl-site-name-ko\" content=\"시험 사이트\" />");
        }

        @Test
        @DisplayName("설정한 관리자 주소가 아닌 /admin은 404다")
        void page_commonAdminPath_isNotFound() throws Exception {
            // Given
            String path = "/admin";

            // When
            MockHttpServletResponse response = fetch(path);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("없는 공개 API 주소는 화면이 아니라 problem+json 404다")
        void page_unknownApiPath_isProblemJson() throws Exception {
            // Given
            String path = "/api/public/no-such-api";

            // When
            MockHttpServletResponse response = fetch(path);

            // Then
            assertThat(response.getStatus() + " " + response.getContentType())
                    .isEqualTo("404 application/problem+json;charset=UTF-8");
        }
    }

    @Nested
    @DisplayName("이스케이프 테스트")
    class EscapeTest {

        @Test
        @DisplayName("제목의 스크립트 태그는 어느 자리에서도 태그로 나가지 않는다")
        void page_scriptInTitle_isNeverEmittedAsTag() throws Exception {
            // Given
            long id = createPublished(ATTACK);

            // When
            String html = html("/test-articles/" + id);

            // Then
            assertThat(html).doesNotContain("<script>window.__xss", "</script><script>");
        }

        @Test
        @DisplayName("제목의 따옴표는 메타 태그의 속성을 닫지 못한다")
        void page_quoteInTitle_cannotCloseAttribute() throws Exception {
            // Given
            long id = createPublished(ATTACK);

            // When
            String html = html("/test-articles/" + id);

            // Then
            assertThat(html).doesNotContain("\" onfocus=\"")
                    .contains("&quot; onfocus=&quot;window.__xss=2");
        }

        @Test
        @DisplayName("초기 데이터의 <, >, &와 줄 구분 문자는 유니코드 이스케이프로 나간다")
        void page_attackInInitialData_isUnicodeEscaped() throws Exception {
            // Given
            long id = createPublished(ATTACK);

            // When
            String html = html("/test-articles/" + id);
            Matcher matcher = DATA.matcher(html);

            // Then
            assertThat(matcher.find() ? matcher.group(1) : "")
                    .contains("\\u003c/script\\u003e", "\\u0026", "\\u2028", "\\u2029")
                    .doesNotContain("<", ">", "&", String.valueOf((char) 0x2028), String.valueOf((char) 0x2029));
        }

        @Test
        @DisplayName("이스케이프한 초기 데이터를 읽으면 원래 제목이 그대로 나온다")
        void page_attackInInitialData_roundTripsToOriginalTitle() throws Exception {
            // Given
            long id = createPublished(ATTACK);

            // When
            String title = initialData(html("/test-articles/" + id)).get("queries")
                    .get(0)
                    .get("data")
                    .get("title")
                    .asString();

            // Then
            assertThat(title).isEqualTo(ATTACK);
        }

        @Test
        @DisplayName("JSON-LD의 제목도 스크립트 태그를 닫지 못하게 이스케이프한다")
        void page_attackInJsonLd_isUnicodeEscaped() throws Exception {
            // Given
            long id = createPublished(ATTACK);

            // When
            String headline = jsonLd(html("/test-articles/" + id), "Article").get("headline")
                    .asString();

            // Then
            assertThat(headline).isEqualTo(ATTACK);
        }

        @Test
        @DisplayName("목록의 링크 글자도 이스케이프한다")
        void page_attackInListLink_isEscaped() throws Exception {
            // Given
            long id = createPublished("<img src=x onerror=alert(1)>");

            // When
            String html = html("/test-articles");

            // Then
            assertThat(html).contains("<a href=\"/test-articles/" + id + "\">&lt;img src=x onerror=alert(1)&gt;</a>")
                    .doesNotContain("<img src=x");
        }

        @Test
        @DisplayName("사이트 이름의 태그 글자도 이스케이프한다")
        void page_attackInSiteName_isEscaped() throws Exception {
            // Given
            settings.set(SiteSettings.SITE_NAME, "ko", "</title><script>x</script>", SettingChange.withoutReason());

            // When
            String html = html("/about");

            // Then
            assertThat(html).contains("<title>소개 - &lt;/title&gt;&lt;script&gt;x&lt;/script&gt;</title>");
        }
    }

    @Nested
    @DisplayName("응답 헤더 테스트")
    class HeaderTest {

        @Test
        @DisplayName("첫 HTML은 no-cache와 ETag로 나간다")
        void page_firstHtml_isNoCacheWithEtag() throws Exception {
            // Given
            long id = createPublished("하반기 설명회");

            // When
            MockHttpServletResponse response = fetch("/test-articles/" + id);

            // Then
            assertThat(List.of(String.valueOf(response.getHeader("Cache-Control")),
                    String.valueOf(response.getHeader("ETag") != null))).containsExactly("no-cache", "true");
        }

        @Test
        @DisplayName("받은 ETag로 다시 물으면 본문 없이 304다")
        void page_ifNoneMatch_returnsNotModified() throws Exception {
            // Given
            long id = createPublished("하반기 설명회");
            String etag = String.valueOf(fetch("/test-articles/" + id).getHeader("ETag"));

            // When
            MockHttpServletResponse response = mockMvc
                    .perform(get("/test-articles/" + id).header("If-None-Match", etag))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus() + " " + response.getContentAsByteArray().length).isEqualTo("304 0");
        }

        @Test
        @DisplayName("글이 바뀌면 ETag가 달라진다")
        void page_changedContent_changesEtag() throws Exception {
            // Given
            long id = createPublished("하반기 설명회");
            String before = fetch("/test-articles/" + id).getHeader("ETag");
            articles.with(id, article -> article.changeBody("<p>고친 본문</p>", 1));

            // When
            String after = fetch("/test-articles/" + id).getHeader("ETag");

            // Then
            assertThat(after).isNotEqualTo(before);
        }

        @Test
        @DisplayName("첫 HTML은 세션을 만들지 않고 쿠키를 내리지 않는다")
        void page_firstHtml_setsNoCookie() throws Exception {
            // Given
            long id = createPublished("하반기 설명회");

            // When
            MockHttpServletResponse response = fetch("/test-articles/" + id);

            // Then
            assertThat(response.getHeaders("Set-Cookie")).isEmpty();
        }

        @Test
        @DisplayName("로그인한 관리자가 받아도 첫 HTML은 방문자의 것과 같다")
        void page_requestedByAdmin_isSameAsVisitor() throws Exception {
            // Given
            long id = createPublished("하반기 설명회");
            AdminBrowser browser = admins.loginAsSuperAdmin();
            String visitor = html("/test-articles/" + id);

            // When
            String admin = browser.get("/test-articles/" + id)
                    .getContentAsString(StandardCharsets.UTF_8);

            // Then
            assertThat(admin).isEqualTo(visitor);
        }

        @Test
        @DisplayName("공개 화면의 CSP에는 공개 화면의 인라인 스크립트 해시가 들어 있다")
        void page_firstHtml_hasPublicCspHash() throws Exception {
            // Given
            String path = "/about";

            // When
            String policy = fetch(path).getHeader("Content-Security-Policy");

            // Then
            assertThat(policy).contains("'sha256-47DEQpj8HBSa+/TImW+5JCeuQeRkm5NMpJWZG3hSuFU='");
        }

        @Test
        @DisplayName("HEAD 요청에는 본문이 없다")
        void page_headRequest_hasNoBody() throws Exception {
            // Given
            String path = "/about";

            // When
            MockHttpServletResponse response = mockMvc.perform(head(path))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus() + " " + response.getContentAsByteArray().length).isEqualTo("200 0");
        }

        @Test
        @DisplayName("끝에 빗금이 붙은 주소는 빗금을 뗀 주소로 301 이동한다")
        void page_trailingSlash_redirectsPermanently() throws Exception {
            // Given
            String path = "/about/";

            // When
            MockHttpServletResponse response = mockMvc.perform(get(path).queryParam("page", "2"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus() + " " + response.getHeader("Location")).isEqualTo("301 /about?page=2");
        }
    }

    @Nested
    @DisplayName("정적 파일 테스트")
    class StaticFileTest {

        @Test
        @DisplayName("번들 파일은 오래 캐시하게 내준다")
        void staticFile_hashedAsset_isImmutable() throws Exception {
            // Given
            String path = "/assets/index-abc123.js";

            // When
            MockHttpServletResponse response = fetch(path);

            // Then
            assertThat(
                    List.of(String.valueOf(response.getStatus()), String.valueOf(response.getHeader("Cache-Control")),
                            String.valueOf(response.getContentAsString()
                                    .contains("kasl test bundle"))))
                    .containsExactly("200", "public, max-age=31536000, immutable", "true");
        }

        @Test
        @DisplayName("오픈소스 고지(/assets/licenses.txt)는 이름이 고정이라 매번 확인하게, UTF-8 글로 내준다")
        void staticFile_licenses_isNoCacheUtf8Text() throws Exception {
            // Given
            String path = "/assets/licenses.txt";

            // When
            MockHttpServletResponse response = fetch(path);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()),
                    String.valueOf(response.getHeader("Cache-Control")),
                    String.valueOf(response.getContentType()), response.getContentAsString(StandardCharsets.UTF_8)))
                    .containsExactly("200", "no-cache", "text/plain;charset=UTF-8",
                            "사용한 오픈소스와 라이선스 (화면) — 시험용\n");
        }

        @Test
        @DisplayName("해시가 없는 파일은 매번 확인하게 내준다")
        void staticFile_plainFile_isNoCache() throws Exception {
            // Given
            String path = "/favicon.svg";

            // When
            MockHttpServletResponse response = fetch(path);

            // Then
            assertThat(response.getStatus() + " " + response.getHeader("Cache-Control")).isEqualTo("200 no-cache");
        }

        @Test
        @DisplayName("진입 HTML(템플릿)은 정적 파일로 내주지 않는다")
        void staticFile_template_isNotServed() throws Exception {
            // Given
            String path = "/index.html";

            // When
            MockHttpServletResponse response = fetch(path);

            // Then
            assertThat(response.getStatus() + " " + response.getContentAsString()
                    .contains("<!--kasl:head-->")).isEqualTo("404 false");
        }

        @Test
        @DisplayName("관리자 화면의 HTML 템플릿도 정적 파일로 내주지 않는다")
        void staticFile_adminTemplate_isNotServed() throws Exception {
            // Given
            String path = "/admin.html";

            // When
            MockHttpServletResponse response = fetch(path);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("없는 주소의 표시 테스트")
    class NotFoundMetaTest {

        @Test
        @DisplayName("404로 응답하는 첫 HTML에만 없는 주소라는 메타가 있다")
        void page_notFound_hasMeta() throws Exception {
            // Given
            String meta = "<meta name=\"kasl-not-found\" content=\"true\" />";

            // When
            String missing = html("/none");
            String page = html("/about");

            // Then
            assertThat(missing).contains(meta);
            assertThat(page).doesNotContain("kasl-not-found");
        }
    }

    @Nested
    @DisplayName("이용약관 링크 테스트")
    class TermsLinkTest {

        @Test
        @DisplayName("이용약관을 만들 수 없는 사이트(회원도 신고 대상도 없다)는 푸터에서 이용약관 링크를 빼라고 알리고, 그 주소를 준비 중이라고 하지 않는다")
        void page_termsUnavailable_hasNoTermsMeta() throws Exception {
            // Given
            String meta = "<meta name=\"kasl-no-terms\" content=\"true\" />";

            // When
            String page = html("/about");
            String missing = html("/terms");

            // Then
            assertThat(page).contains(meta);
            assertThat(missing).contains(meta)
                    .doesNotContain("준비 중");
        }

        @Test
        @DisplayName("이용약관을 만들 수 있는 사이트의 첫 HTML에는 그 메타가 없다")
        void page_termsAvailable_hasNoMeta() {
            // Given
            FirstHtml firstHtml = new FirstHtml(bundle, routes, locales, settings, messages, JSON, "", "/mgr-test01",
                    true, List.of(), feeds, null, ShareImages.none(), () -> true, () -> false);

            // When
            String html = firstHtml.notFound(Locale.KOREAN, "/terms");

            // Then
            assertThat(html).contains("준비 중")
                    .doesNotContain("kasl-no-terms");
        }
    }

    @Nested
    @DisplayName("회원 가입 링크 테스트")
    class SignupLinkTest {

        private FirstHtml create(BooleanSupplier signupClosed) {
            return new FirstHtml(bundle, routes, locales, settings, messages, JSON, "", "/mgr-test01", true, List.of(),
                    feeds, null, ShareImages.none(), () -> true, signupClosed);
        }

        @Test
        @DisplayName("방문자의 가입을 받지 않는 사이트의 첫 HTML에는 회원 가입 링크를 빼라는 메타가 있고, 가입을 받으면 없다")
        void publicMeta_signupClosed_hasNoSignupMeta() {
            // Given
            String meta = "<meta name=\"kasl-no-signup\" content=\"true\" />";

            // When
            String closed = create(() -> true).notFound(Locale.KOREAN, "/none");
            String open = create(() -> false).notFound(Locale.KOREAN, "/none");

            // Then
            assertThat(closed).contains(meta);
            assertThat(open).doesNotContain("kasl-no-signup");
        }

        @ParameterizedTest(name = "{0} → {1}")
        @CsvSource({"open, false", "approval, false", "invite, true", "closed, true", ", false"})
        @DisplayName("가입 방식이 닫힘이거나 초대만이면 방문자의 가입을 받지 않는다. 회원 모듈이 없으면 해당하지 않는다")
        void signupClosedToVisitors_byMode(@Nullable String mode, boolean expected) {
            // Given
            Map<String, String> facts = mode == null ? Map.of() : Map.of("member.signup-mode", mode);

            // When
            boolean closed = PolicyTemplates.signupClosedToVisitors(facts);

            // Then
            assertThat(closed).isEqualTo(expected);
        }
    }

    @Nested
    @DisplayName("첫 HTML의 표시 테스트")
    class FlagsTest {

        private String page(String path, PublicPage page) {
            RouteTable.Match match = routes.match(path)
                    .orElseThrow();
            PublicPageRequest request = new PublicPageRequest(match.basePattern(), match.params(), match.locale(),
                    match.locale()
                            .equals(locales.defaultLocale()),
                    Map.of());
            return new FirstHtml(bundle, routes, locales, settings, messages, JSON, "https://example.org",
                    "/mgr-test01", true, List.of(), feeds, null, ShareImages.of(null, locales, bundle), () -> true,
                    () -> false).page(match, request, page);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource({"/about, ko", "/en/about, en", "/test-articles/1, ko"})
        @DisplayName("프리렌더한 페이지와 데이터 페이지 모두 html 요소에 표시를 넣는다")
        void page_withFlags_marksHtmlElement(String path, String lang) {
            // When
            String html = page(path, PublicPage.dataOnly()
                    .withFlag("notice")
                    .withFlag("popup-zone-content"));

            // Then
            assertThat(html)
                    .contains("<html lang=\"" + lang + "\" data-kasl-page-flags=\"notice popup-zone-content\"");
        }

        @Test
        @DisplayName("표시가 없는 페이지와 404에는 속성 자체가 없다")
        void page_withoutFlags_hasNoAttribute() throws Exception {
            // When & Then
            assertThat(page("/about", PublicPage.dataOnly())).doesNotContain("data-kasl-page-flags");
            assertThat(fetch("/no-such-page").getContentAsString(StandardCharsets.UTF_8))
                    .contains("<html lang=\"ko\">");
        }
    }

    @Nested
    @DisplayName("기본 공유 그림 테스트")
    class ShareImageTest {

        private static final Map<String, String> ALT = Map.of("ko", "시험 사이트의 로고", "en", "Test site logo");

        private ShareImages shareImages(String path, Map<String, String> alt) {
            return ShareImages.of(new KaslProperties.ShareImage(path, alt), locales, bundle);
        }

        private String page(ShareImages images, String path, PageMeta meta) {
            RouteTable.Match match = routes.match(path)
                    .orElseThrow();
            PublicPageRequest request = new PublicPageRequest(match.basePattern(), match.params(), match.locale(),
                    match.locale()
                            .equals(locales.defaultLocale()),
                    Map.of());
            return new FirstHtml(bundle, routes, locales, settings, messages, JSON, "https://example.org",
                    "/mgr-test01", true, List.of(), feeds, null, images, () -> true, () -> false)
                    .page(match, request, new PublicPage(meta, null, List.of(), Set.of()));
        }

        @Test
        @DisplayName("자기 이미지가 없는 화면은 사이트의 기본 공유 그림을 파일의 크기, 그 화면의 언어로 적은 대체 텍스트와 함께 낸다")
        void page_withoutOwnImage_usesShareImage() {
            // Given
            ShareImages images = shareImages("/share.png", ALT);

            // When
            String korean = page(images, "/about", PageMeta.ofRoute());
            String english = page(images, "/en/about", PageMeta.ofRoute());

            // Then
            assertThat(korean).contains(
                    "<meta property=\"og:image\" content=\"https://example.org/share.png\" />",
                    "<meta property=\"og:image:width\" content=\"1200\" />",
                    "<meta property=\"og:image:height\" content=\"630\" />",
                    "<meta property=\"og:image:alt\" content=\"시험 사이트의 로고\" />",
                    "<meta name=\"twitter:card\" content=\"summary_large_image\" />");
            assertThat(english).contains("<meta property=\"og:image:alt\" content=\"Test site logo\" />");
        }

        @Test
        @DisplayName("글의 이미지가 있으면 그 이미지와 대체 텍스트를 낸다. 대체 텍스트가 없으면 다른 그림의 글을 대신 내지 않는다")
        void page_withOwnImage_usesOwnImage() {
            // Given
            ShareImages images = shareImages("/share.png", ALT);
            OgImage described = new OgImage("/uploads/a.jpg", 1200, 630, true, "행사장 \"정문\"");
            OgImage plain = new OgImage("/uploads/a.jpg", 1200, 630, true);

            // When
            String withAlt = page(images, "/about", PageMeta.ofRoute()
                    .withImage(described));
            String withoutAlt = page(images, "/about", PageMeta.ofRoute()
                    .withImage(plain));

            // Then
            assertThat(withAlt).contains("content=\"https://example.org/uploads/a.jpg\"",
                    "<meta property=\"og:image:alt\" content=\"행사장 &quot;정문&quot;\" />")
                    .doesNotContain("share.png");
            assertThat(withoutAlt).doesNotContain("og:image:alt", "share.png");
        }

        @Test
        @DisplayName("정하지 않은 사이트의 화면에는 공유 그림이 없다")
        void page_withoutSetting_hasNoImage() {
            // Given
            ShareImages images = ShareImages.of(null, locales, bundle);

            // When
            String html = page(images, "/about", PageMeta.ofRoute());

            // Then
            assertThat(html).contains("<meta name=\"twitter:card\" content=\"summary\" />")
                    .doesNotContain("og:image");
        }

        @Test
        @DisplayName("파일이 없거나 그림이 아니거나, 켠 언어의 대체 텍스트가 빠졌거나, 켜지 않은 언어가 있으면 시작하지 않는다")
        void of_invalidSetting_throws() {
            // Given
            Map<String, String> koreanOnly = Map.of("ko", "시험 사이트의 로고");
            Map<String, String> unknown = Map.of("ko", "로고", "en", "Logo", "ja", "ロゴ");

            // When & Then
            assertThatThrownBy(() -> shareImages("/none.png", ALT)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("/none.png");
            assertThatThrownBy(() -> shareImages("/favicon.svg", ALT)).hasMessageContaining("PNG나 JPEG");
            assertThatThrownBy(() -> shareImages("share.png", ALT)).hasMessageContaining("/로 시작");
            assertThatThrownBy(() -> shareImages("/share.png", koreanOnly)).hasMessageContaining(
                    "kasl.seo.share-image.alt.en");
            assertThatThrownBy(() -> shareImages("/share.png", unknown)).hasMessageContaining("ja");
        }
    }

    @Nested
    @DisplayName("개인정보 요구 화면 테스트")
    class PrivacyRequestPageTest {

        @Test
        @DisplayName("미리 만든 HTML 그대로에 화면이 부르는 공개 API와 같은 주소·같은 값의 초기 데이터를 싣는다")
        void page_privacyRequest_carriesProfile() throws Exception {
            // Given
            String api = "/api/public/privacy-requests/profile";
            JsonNode expected = JSON.readTree(fetch(api).getContentAsString(StandardCharsets.UTF_8));

            // When
            JsonNode korean = initialData(html("/privacy-request"));
            JsonNode english = initialData(html("/en/privacy-request"));

            // Then
            assertThat(korean.at("/queries/0/url")
                    .asString()).isEqualTo(api);
            assertThat(korean.at("/queries/0/data")).isEqualTo(expected);
            assertThat(english.at("/queries/0/url")
                    .asString()).isEqualTo(api + "?locale=en");
        }
    }

    @Nested
    @DisplayName("관리자 화면 테스트")
    class AdminPageTest {

        @Test
        @DisplayName("관리자 주소는 관리자 화면의 HTML 템플릿에 관리자 주소 메타를 넣어 내보낸다")
        void admin_configuredPath_returnsTemplateWithBaseMeta() throws Exception {
            // Given
            String path = "/mgr-test01";

            // When
            MockHttpServletResponse response = fetch(path);

            // Then
            assertThat(response.getStatus() + " " + response.getContentAsString(StandardCharsets.UTF_8)
                    .contains("<meta name=\"kasl-admin-base\" content=\"/mgr-test01\" />")).isEqualTo("200 true");
        }

        @Test
        @DisplayName("관리자 화면의 HTML 템플릿에도 사이트 이름 메타가 있다")
        void admin_configuredPath_hasSiteNameMeta() throws Exception {
            // Given
            String path = "/mgr-test01";

            // When
            String html = fetch(path).getContentAsString(StandardCharsets.UTF_8);

            // Then
            assertThat(html).contains("<meta name=\"kasl-site-name\" content=\"시험 사이트\" />");
        }

        @Test
        @DisplayName("관리자 주소 아래의 어느 주소든 같은 HTML 템플릿이 나간다")
        void admin_subPath_returnsSameTemplate() throws Exception {
            // Given
            String root = html("/mgr-test01");

            // When
            String sub = html("/mgr-test01/accounts/12");

            // Then
            assertThat(sub).isEqualTo(root);
        }

        @Test
        @DisplayName("관리자 화면은 색인하지 않고 캐시하지 않으며 관리자 화면의 CSP 해시를 쓴다")
        void admin_response_isNoindexNoStoreWithAdminCsp() throws Exception {
            // Given
            String path = "/mgr-test01";

            // When
            MockHttpServletResponse response = fetch(path);

            // Then
            assertThat(List.of(String.valueOf(response.getHeader("X-Robots-Tag")),
                    String.valueOf(response.getHeader("Cache-Control")),
                    String.valueOf(String.valueOf(response.getHeader("Content-Security-Policy"))
                            .contains("'sha256-LCa0a2j/xo/5m0U8HTBBNBNCLXBkg7+g+YpeiGJm564='"))))
                    .containsExactly("noindex", "no-store", "true");
        }

        @Test
        @DisplayName("공개 화면의 첫 HTML에는 관리자 주소가 드러나지 않는다")
        void page_publicHtml_doesNotRevealAdminPath() throws Exception {
            // Given
            long id = createPublished("하반기 설명회");

            // When
            String all = html("/") + html("/test-articles") + html("/test-articles/" + id) + html("/no-such-page");

            // Then
            assertThat(all).doesNotContain("mgr-test01");
        }
    }

    @Nested
    @DisplayName("apiUrl 테스트")
    class ApiUrlTest {

        @Test
        @DisplayName("쿼리를 이름 순서로 정렬하고 기본 언어가 아니면 locale을 붙인다")
        void apiUrl_nonDefaultLocale_sortsQueryAndAddsLocale() {
            // Given
            PublicPageRequest request = new PublicPageRequest(TestPublicPages.LIST, Map.of(),
                    Locale.ENGLISH, false, Map.of());

            // When
            String url = request.apiUrl("/api/public/notices", "size", "20", "page", "2", "q", "가 나");

            // Then
            assertThat(url).isEqualTo("/api/public/notices?locale=en&page=2&q=%EA%B0%80+%EB%82%98&size=20");
        }

        @Test
        @DisplayName("주소에 이미 붙은 쿼리도 함께 정렬한다")
        void apiUrl_pathWithQuery_mergesQuery() {
            // Given
            PublicPageRequest request = new PublicPageRequest(TestPublicPages.LIST, Map.of(),
                    Locale.ENGLISH, false, Map.of());

            // When
            String url = request.apiUrl("/api/public/notices?size=5&q=%EA%B0%80+%EB%82%98", "page", "1");

            // Then
            assertThat(url).isEqualTo("/api/public/notices?locale=en&page=1&q=%EA%B0%80+%EB%82%98&size=5");
        }
    }
}
