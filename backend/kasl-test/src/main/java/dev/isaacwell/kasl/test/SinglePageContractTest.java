package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.files.MediaUrls;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.web.internal.Sitemap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 단일 페이지형 기능(언어마다 레코드 하나를 고치는 기능)의 계약 테스트 ({@code docs/recipes/page.md}).
 *
 * <p>
 * 검사하는 것: 저장 전에는 공개 API가 404, 저장하면 바로 공개, 본문 이미지가 방문자에게 제공됨, 설명 요청 이미지의 저장 거부(저장하면 바로 공개되므로), 동시 수정 409, 감사 기록, 언어판이 서로
 * 섞이지 않음, 메뉴 권한, 저장한 본문이 허용 목록을 지키는지.
 *
 * <p>
 * 이 계약이 전제하는 API 모양(단일 페이지형 기능의 표준): {@code GET <adminPath>?locale=…}(아직 저장한 적이 없으면 {@code version}이 {@code null}),
 * {@code PUT <adminPath>}(요청에 {@code locale}과 {@code version}), {@code GET <publicPath>?locale=…}. 응답에는 {@code title}이
 * 있다.
 */
public abstract class SinglePageContractTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Sitemap sitemap;

    @Autowired
    private FakeImageProcessor imaging;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private MediaUrls mediaUrls;

    @Autowired
    private KaslLocales locales;

    /** 콘텐츠 종류({@code ContentType}의 이름). */
    protected abstract String contentType();

    /** 관리자 API의 주소. */
    protected abstract String adminPath();

    /** 공개 API의 주소. */
    protected abstract String publicPath();

    /** 공개 화면의 주소(언어 접두어 제외, 예: {@code /greeting}). 기능의 {@code PublicPageProvider}가 맡는다. */
    protected abstract String pagePath();

    /** 견본을 이 기능의 저장 요청 모양으로 옮긴다({@code version}은 계약 테스트가 더한다). */
    protected abstract Map<String, Object> request(ContentSample sample);

    /** 저장의 감사 기록 종류. */
    protected abstract AuditActionType updateAction();

    /** 이 기능의 관리자 메뉴 키. 기본은 콘텐츠 종류와 같은 이름이다. */
    protected String menu() {
        return contentType();
    }

    /** 관리자 응답에서 본문의 저장본이 든 자리(JSON 포인터). */
    protected String storedBodyPointer() {
        return "/body/html";
    }

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        imaging.reset();
        sitemap.invalidate();
    }

    private ContractSupport support() {
        return new ContractSupport(admins, auditLog, mediaUrls);
    }

    private AdminBrowser editor() {
        return support().loginWith(menu(), "VIEW", "UPDATE");
    }

    private MockHttpServletResponse save(AdminBrowser browser, ContentSample sample, @Nullable Long version) {
        return browser.putJson(adminPath(),
                ContractSupport.json(ContractSupport.withVersion(request(sample), version)));
    }

    private JsonNode saveFirst(AdminBrowser browser, ContentSample sample) {
        return ContractSupport.expect(browser, save(browser, sample, null), 200);
    }

    @Test
    @DisplayName("아직 저장한 적이 없는 페이지는 공개 API에서 404다")
    void publicPage_neverSaved_isNotFound() {
        // Given
        String path = publicPath();

        // When
        int status = support().visit(path)
                .getStatus();

        // Then
        assertThat(status).isEqualTo(404);
    }

    @Test
    @DisplayName("저장하면 바로 공개 API에 나온다")
    void save_page_isPublicImmediately() {
        // Given
        AdminBrowser browser = editor();
        ContentSample sample = ContentSample.korean();

        // When
        saveFirst(browser, sample);

        // Then
        assertThat(support().visitJson(publicPath())
                .get("title")
                .asString()).isEqualTo(sample.title());
    }

    @Test
    @DisplayName("아직 저장한 적이 없는 페이지의 관리자 조회는 버전이 null이다")
    void adminGet_neverSaved_hasNullVersion() {
        // Given
        AdminBrowser browser = editor();

        // When
        JsonNode view = ContractSupport.expect(browser, browser.get(adminPath()), 200);

        // Then
        assertThat(view.get("version")
                .isNull()).isTrue();
    }

    @Test
    @DisplayName("다른 사람이 먼저 고친 페이지를 옛 버전으로 저장하면 409다")
    void save_staleVersion_isConflict() {
        // Given
        AdminBrowser browser = editor();
        JsonNode first = saveFirst(browser, ContentSample.korean());
        long staleVersion = first.get("version")
                .asLong();
        ContractSupport.expect(browser, save(browser, ContentSample.titled("먼저 고친 제목"), staleVersion), 200);

        // When
        MockHttpServletResponse response = save(browser, ContentSample.titled("늦게 고친 제목"), staleVersion);

        // Then
        assertThat(response.getStatus()).isEqualTo(409);
    }

    @Test
    @DisplayName("내용이 그대로인 저장도 버전을 올린다: 이미지 설명처럼 다른 테이블에 저장한 값만 바뀌어도 늦게 저장한 사람이 409를 받는다")
    void save_sameContent_raisesVersion() {
        // Given
        AdminBrowser browser = editor();
        ContentSample sample = ContentSample.korean();
        long version = saveFirst(browser, sample).get("version")
                .asLong();

        // When
        JsonNode saved = ContractSupport.expect(browser, save(browser, sample, version), 200);

        // Then
        assertThat(saved.get("version")
                .asLong()).isGreaterThan(version);
    }

    @Test
    @DisplayName("다른 사람이 이미지 설명만 고친 페이지를 옛 버전으로 저장하면 409다")
    void save_imageAltChangedByOther_isConflict() {
        // Given
        AdminBrowser browser = editor();
        StoredFile file = testFiles.uploadImage("약도.jpg", TestImages.jpeg(1200, 800), "content", null, browser.admin()
                .id());
        ContentSample sample = ContentSample.korean()
                .withImage(file.id(), "DESCRIBED", "본관 약도");
        long staleVersion = saveFirst(browser, sample).get("version")
                .asLong();
        ContractSupport.expect(browser, save(browser, sample.withImage(file.id(), "DESCRIBED", "본관과 별관 약도"),
                staleVersion), 200);

        // When
        MockHttpServletResponse response = save(browser, sample.retitled("늦게 고친 제목"), staleVersion);

        // Then
        assertThat(response.getStatus()).isEqualTo(409);
    }

    @Test
    @DisplayName("이미 있는 페이지를 처음 저장하는 것처럼(버전 없이) 보내면 409다")
    void save_withoutVersionWhenExists_isConflict() {
        // Given
        AdminBrowser browser = editor();
        saveFirst(browser, ContentSample.korean());

        // When
        MockHttpServletResponse response = save(browser, ContentSample.titled("덮어쓰려는 제목"), null);

        // Then
        assertThat(response.getStatus()).isEqualTo(409);
    }

    @Test
    @DisplayName("본문의 이미지는 저장하면 방문자에게 제공된다")
    void save_bodyImage_isServedToVisitors() {
        // Given
        AdminBrowser browser = editor();
        StoredFile file = testFiles.uploadImage("약도.jpg", TestImages.jpeg(1200, 800), "content", null, browser.admin()
                .id());

        // When
        saveFirst(browser, ContentSample.korean()
                .withImage(file.id(), "DESCRIBED", "본관 약도"));

        // Then
        assertThat(support().mediaStatus(file)).isEqualTo(200);
    }

    @Test
    @DisplayName("설명 요청 이미지가 든 본문은 저장할 수 없다(저장하면 바로 공개되므로, 409 description-required와 이미지 수)")
    void save_bodyWithRequestedImage_isRejected() {
        // Given
        AdminBrowser browser = editor();
        StoredFile file = testFiles.uploadImage("약도.jpg", TestImages.jpeg(1200, 800), "content", null, browser.admin()
                .id());

        // When
        MockHttpServletResponse response = save(browser, ContentSample.korean()
                .withImage(file.id(), "REQUESTED", null), null);

        // Then
        JsonNode problem = browser.json(response);
        assertThat(List.of(Integer.toString(response.getStatus()), problem.path("code")
                .asString(),
                problem.path("imageCount")
                        .asString()))
                .containsExactly("409", "description-required", "1");
    }

    @Test
    @DisplayName("저장한 본문은 허용 목록을 지킨다(스크립트, style, 이벤트 속성이 남지 않는다)")
    void save_bodyWithForbiddenMarkup_isStoredSanitized() {
        // Given
        AdminBrowser browser = editor();
        ContentSample sample = ContentSample.korean()
                .withBody("<p style=\"color:red\" onclick=\"x()\">글</p><script>alert(1)</script>");

        // When
        JsonNode saved = saveFirst(browser, sample);

        // Then
        assertThat(saved.at(storedBodyPointer())
                .asString()).isEqualTo("<p>글</p>");
    }

    @Test
    @DisplayName("저장은 감사 로그에 남는다")
    void save_page_isAudited() {
        // Given
        AdminBrowser browser = editor();

        // When
        saveFirst(browser, ContentSample.korean());

        // Then
        assertThat(auditLog.count(AuditLogQuery.builder()
                .action(updateAction())
                .build())).isEqualTo(1);
    }

    @Test
    @DisplayName("언어판은 서로 섞이지 않는다")
    void save_otherLocale_doesNotChangeDefaultLocale() {
        // Given
        assumeTrue(locales.locales()
                .size() > 1, "언어를 둘 이상 켠 사이트에서만 검사합니다");
        Locale other = locales.locales()
                .stream()
                .filter(locale -> !locale.equals(locales.defaultLocale()))
                .findFirst()
                .orElseThrow();
        AdminBrowser browser = editor();
        ContentSample korean = ContentSample.korean();
        ContentSample translated = ContentSample.titled("Translated page")
                .inLocale(other.toLanguageTag());
        saveFirst(browser, korean);

        // When
        saveFirst(browser, translated);

        // Then
        assertThat(List.of(support().visitJson(publicPath())
                .get("title")
                .asString(),
                support().visitJson(publicPath() + "?locale=" + other.toLanguageTag())
                        .get("title")
                        .asString()))
                .containsExactly(korean.title(), translated.title());
    }

    @Test
    @DisplayName("조회 권한만 가진 관리자는 저장할 수 없다(403)")
    void save_withViewPermissionOnly_isForbidden() {
        // Given
        AdminBrowser viewer = support().loginWith(menu(), "VIEW");

        // When
        MockHttpServletResponse response = save(viewer, ContentSample.korean(), null);

        // Then
        assertThat(response.getStatus()).isEqualTo(403);
    }

    // ---- 첫 HTML, sitemap ----

    @Test
    @DisplayName("아직 저장한 적이 없는 페이지의 화면 주소는 404 상태 코드다")
    void firstHtml_neverSaved_isNotFound() {
        // Given
        String path = pagePath();

        // When
        int status = support().visit(path)
                .getStatus();

        // Then
        assertThat(status).isEqualTo(404);
    }

    @Test
    @DisplayName("저장한 페이지의 첫 HTML에는 제목과 본문이 들어 있다")
    void firstHtml_savedPage_hasTitleAndBody() {
        // Given
        AdminBrowser browser = editor();
        ContentSample sample = ContentSample.korean()
                .withBody("<p>첫 HTML에 실릴 본문 문단</p>");
        saveFirst(browser, sample);

        // When
        String html = support().visitHtml(pagePath());

        // Then
        assertThat(html).contains("<h1>" + sample.title() + "</h1>", "<p>첫 HTML에 실릴 본문 문단</p>");
    }

    @Test
    @DisplayName("제목의 태그 글자는 첫 HTML에서 글자로만 나간다")
    void firstHtml_markupInTitle_isEscaped() {
        // Given
        AdminBrowser browser = editor();
        saveFirst(browser, ContentSample.titled("</script><script>window.__kasl=1</script>"));

        // When
        String html = support().visitHtml(pagePath());

        // Then
        assertThat(html).doesNotContain("<script>window.__kasl")
                .contains("&lt;/script&gt;&lt;script&gt;window.__kasl=1");
    }

    @Test
    @DisplayName("첫 HTML의 초기 데이터는 공개 API의 응답과 같다")
    void firstHtml_initialData_equalsPublicApiResponse() {
        // Given
        AdminBrowser browser = editor();
        saveFirst(browser, ContentSample.korean());
        JsonNode apiResponse = support().visitJson(publicPath());

        // When
        JsonNode initialData = ContractSupport.initialData(support().visitHtml(pagePath()), publicPath());

        // Then
        assertThat(initialData).isEqualTo(apiResponse);
    }

    @Test
    @DisplayName("저장한 페이지의 주소는 sitemap에 들어간다")
    void sitemap_savedPage_isListed() {
        // Given
        AdminBrowser browser = editor();
        saveFirst(browser, ContentSample.korean());
        sitemap.invalidate();

        // When
        String xml = support().sitemap();

        // Then
        assertThat(ContractSupport.sitemapLists(xml, pagePath())).isTrue();
    }

    @Test
    @DisplayName("아직 저장한 적이 없는 페이지의 주소는 sitemap에 들어가지 않는다")
    void sitemap_neverSaved_isNotListed() {
        // Given
        String path = pagePath();

        // When
        String xml = support().sitemap();

        // Then
        assertThat(ContractSupport.sitemapLists(xml, path)).isFalse();
    }
}
