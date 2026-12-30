package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.files.FileQuarantine;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.MediaUrls;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.ContentAuditAction;
import dev.isaacwell.kasl.publishing.internal.ScheduledPublisher;
import dev.isaacwell.kasl.tags.TagAuditAction;
import dev.isaacwell.kasl.tags.Tags;
import dev.isaacwell.kasl.trash.TrashOperations;
import dev.isaacwell.kasl.web.internal.Sitemap;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 게시물형 기능(공개 상태가 있는 기능)의 계약 테스트. 기능의 테스트가 상속해 주소와 요청 모양만 알려 주면 표준 동작이 자동으로 검사된다 ({@code docs/recipes/README.md} "테스트").
 *
 * <pre>
 * &#64;KaslIntegrationTest(classes = SiteApplication.class)
 * class NoticeApiTest extends PublishableContractTest {
 *     // contentType(), adminPath(), publicPath(), request(sample), createAction(), updateAction()
 * }
 * </pre>
 *
 * <p>
 * 검사하는 것: 임시·예약·숨김 글이 공개 API에 나오지 않음, 그 글의 이미지가 방문자에게 404, 예약 시각 뒤의 공개, 설명 요청 이미지가 있는 글의 공개 거부, 동시 수정 409(이미지 설명·태그처럼
 * 다른 테이블에 저장한 값만 바뀐 때 포함), 등록·수정·공개·휴지통의 감사 기록, 휴지통(공개 API에서 사라짐, 파일 비공개, 복구, 보관 기간 뒤 삭제), 미리보기 API의 권한과 응답 모양, 메뉴 권한,
 * 언어별 목록, 저장한 본문이 허용 목록을 지키는지, 첫 HTML(공개 글은 제목·본문·og·초기 데이터, 공개가 아닌 글은 404 상태 코드, 이스케이프)과 sitemap(공개 글만), 격리된 파일이 새지
 * 않는지. 피드를 켠 기능({@link #hasRssFeed()})은 RSS에 공개 글만, 그 언어의 글만, 요약만 실리는지, 태그를 켠 기능({@link #hasTags()})은 공개 글의 태그만 공개 목록과
 * 태그별 목록에 나오는지, 정규화, 감사 기록, 영구 삭제 때 함께 지워지는지.
 *
 * <p>
 * 이 계약이 전제하는 API 모양(게시물형 기능의 표준):
 * <ul>
 * <li>{@code POST <adminPath>} → 201, {@code PUT <adminPath>/{id}}(요청에 {@code version}), {@code GET <adminPath>/{id}},
 * {@code DELETE <adminPath>/{id}} → 204(휴지통), {@code POST <adminPath>/{id}/status}({@code PublishStatusRequest}),
 * {@code GET <adminPath>/{id}/preview}. 응답에는 {@code id}, {@code version}, {@code status}가 있다.
 * <li>{@code GET <publicPath>}({@code PageResponse}, 쿼리 {@code q}·{@code locale}), {@code GET <publicPath>/{id}}.
 * <li>공개 화면의 주소는 목록 {@code <pagePath>}와 상세 {@code <pagePath>/{id}}이고 기능의 {@code PublicPageProvider}가 맡는다. 상세의 초기 데이터는
 * {@code GET <publicPath>/{id}}의 응답이다.
 * <li>RSS를 켠 기능: 피드는 {@code <pagePath>/rss.xml}이다({@code RssFeedProvider}).
 * <li>태그를 켠 기능: 요청과 관리자·공개 상세에 {@code tags}(글자 배열), 공개 태그 목록 {@code GET <publicPath>/tags}({@code [{name, count}]}),
 * 태그별 목록 {@code GET <publicPath>/tags/{tag}}({@code {tag, posts}}, 공개 글에 붙은 적이 없는 태그는 404), 공개 화면
 * {@code <pagePath>/tags}와 {@code <pagePath>/tags/{tag}}.
 * </ul>
 * 로그인을 우회하지 않는다. 테스트용 인증기로 실제 로그인한 관리자가 API를 부른다. 시간은 {@link MutableClock}으로 옮긴다.
 */
public abstract class PublishableContractTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private MutableClock clock;

    @Autowired
    private FakeImageProcessor imaging;

    @Autowired
    private ScheduledPublisher scheduledPublisher;

    @Autowired
    private TrashOperations trash;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private MediaUrls mediaUrls;

    @Autowired
    private KaslLocales locales;

    @Autowired
    private Sitemap sitemap;

    @Autowired
    private FileQuarantine quarantine;

    @Autowired
    private Tags tags;

    /** 콘텐츠 종류({@code ContentType}의 이름). 감사 기록의 대상 종류이기도 하다. */
    protected abstract String contentType();

    /** 관리자 API의 주소(예: {@code /api/admin/notices}). */
    protected abstract String adminPath();

    /** 공개 API의 주소(예: {@code /api/public/notices}). */
    protected abstract String publicPath();

    /**
     * 공개 화면의 목록 주소(언어 접두어 제외, 예: {@code /notices}). 기능의 {@code PublicPageProvider}가 맡는 주소이고, 상세는
     * {@code <pagePath>/{id}}다.
     */
    protected abstract String pagePath();

    /**
     * 견본 글을 이 기능의 등록·수정 요청 모양으로 옮긴다({@code version}은 계약 테스트가 더한다). 기능의 필수 필드는 여기서 채운다.
     */
    protected abstract Map<String, Object> request(ContentSample sample);

    /** 등록의 감사 기록 종류. */
    protected abstract AuditActionType createAction();

    /** 수정의 감사 기록 종류. */
    protected abstract AuditActionType updateAction();

    /** 이 기능의 관리자 메뉴 키. 기본은 콘텐츠 종류와 같은 이름이다. */
    protected String menu() {
        return contentType();
    }

    /** 에디터 본문이 있는 기능인지. 없으면 본문과 본문 이미지의 검사를 건너뛴다. */
    protected boolean hasBody() {
        return true;
    }

    /** RSS 피드를 켠 기능인지({@code RssFeedProvider}). 켜면 피드의 검사를 한다. */
    protected boolean hasRssFeed() {
        return false;
    }

    /** 태그를 쓰는 기능인지. 켜면 태그의 검사를 한다. */
    protected boolean hasTags() {
        return false;
    }

    /** 관리자 상세 응답에서 본문의 저장본이 든 자리(JSON 포인터). */
    protected String storedBodyPointer() {
        return "/body/html";
    }

    @BeforeEach
    void resetSharedTestState() {
        // 테스트마다 빈 DB에서 시작한다(다른 테스트의 글, 횟수 제한의 누적이 결과를 흔들지 않게).
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        imaging.reset();
        // sitemap은 만든 결과를 메모리에 둔다. DB를 비운 것은 공개 상태 알림으로 전해지지 않는다.
        sitemap.invalidate();
    }

    // ---- 도우미 ----

    private ContractSupport support() {
        return new ContractSupport(admins, auditLog, mediaUrls);
    }

    private AdminBrowser editor() {
        return support().loginWith(menu(), "VIEW", "CREATE", "UPDATE", "DELETE");
    }

    private JsonNode create(AdminBrowser browser, ContentSample sample) {
        return ContractSupport.expect(browser, browser.postJson(adminPath(), ContractSupport.json(request(sample))),
                201);
    }

    private MockHttpServletResponse changeStatus(AdminBrowser browser, JsonNode post, String status,
            @Nullable Instant publishAt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", status);
        body.put("publishAt", publishAt == null ? null : publishAt.toString());
        body.put("version", post.get("version")
                .asLong());
        return browser.postJson(adminPath() + "/" + id(post) + "/status", ContractSupport.json(body));
    }

    private JsonNode createTagged(AdminBrowser browser, ContentSample sample, List<String> tagNames) {
        Map<String, Object> request = new LinkedHashMap<>(request(sample));
        request.put("tags", tagNames);
        return ContractSupport.expect(browser, browser.postJson(adminPath(), ContractSupport.json(request)), 201);
    }

    private String feed() {
        return support().visitHtml(pagePath() + "/rss.xml");
    }

    private static List<String> tagNamesOf(JsonNode node) {
        return node.path("tags")
                .valueStream()
                .map(JsonNode::asString)
                .toList();
    }

    private List<String> publicTagNames() {
        return support().visitJson(publicPath() + "/tags")
                .valueStream()
                .map(tag -> tag.get("name")
                        .asString())
                .toList();
    }

    private JsonNode publish(AdminBrowser browser, JsonNode post) {
        return ContractSupport.expect(browser, changeStatus(browser, post, "PUBLISHED", null), 200);
    }

    private JsonNode createPublished(AdminBrowser browser, ContentSample sample) {
        return publish(browser, create(browser, sample));
    }

    /** {@code post}를 읽은 화면이 보내는 수정 요청. */
    private MockHttpServletResponse update(AdminBrowser browser, JsonNode post, Map<String, Object> request) {
        return browser.putJson(adminPath() + "/" + id(post), ContractSupport.json(ContractSupport.withVersion(request,
                post.get("version")
                        .asLong())));
    }

    private static long id(JsonNode post) {
        return post.get("id")
                .asLong();
    }

    private int publicStatus(long id) {
        return support().visit(publicPath() + "/" + id)
                .getStatus();
    }

    private String pageOf(long id) {
        return pagePath() + "/" + id;
    }

    private int pageStatus(long id) {
        return support().visit(pageOf(id))
                .getStatus();
    }

    private StoredFile uploadImage(AdminBrowser browser) {
        return testFiles.uploadImage("행사.jpg", TestImages.jpeg(1200, 800), "content", null, browser.admin()
                .id());
    }

    /** 설명이 있는 이미지가 본문에 든 임시 글과 그 파일. */
    private PostWithImage createWithImage(AdminBrowser browser) {
        StoredFile file = uploadImage(browser);
        JsonNode post = create(browser, ContentSample.korean()
                .withImage(file.id(), "DESCRIBED", "행사장 전경"));
        return new PostWithImage(post, file);
    }

    private record PostWithImage(JsonNode post, StoredFile file) {
    }

    // ---- 공개 상태에 따른 노출 ----

    @Test
    @DisplayName("임시 글은 공개 API에 나오지 않는다(404)")
    void publicDetail_draftPost_isNotFound() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = create(browser, ContentSample.korean());

        // When
        int status = publicStatus(id(post));

        // Then
        assertThat(status).isEqualTo(404);
    }

    @Test
    @DisplayName("공개한 글은 공개 API에 나온다")
    void publicDetail_publishedPost_isFound() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = createPublished(browser, ContentSample.korean());

        // When
        int status = publicStatus(id(post));

        // Then
        assertThat(status).isEqualTo(200);
    }

    @Test
    @DisplayName("숨긴 글은 공개 API에서 사라진다(404)")
    void publicDetail_hiddenPost_isNotFound() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = createPublished(browser, ContentSample.korean());
        ContractSupport.expect(browser, changeStatus(browser, post, "HIDDEN", null), 200);

        // When
        int status = publicStatus(id(post));

        // Then
        assertThat(status).isEqualTo(404);
    }

    @Test
    @DisplayName("공개 목록은 쪽 모양(items, page, size, totalItems, totalPages)이고 제목 검색으로 공개 글을 찾는다")
    void publicList_searchByTitle_findsPublishedPostInPageShape() {
        // Given
        AdminBrowser browser = editor();
        ContentSample sample = ContentSample.titled("검색되는 글");
        JsonNode post = createPublished(browser, sample);

        // When
        JsonNode page = support().visitJson(publicPath() + "?q=" + sample.title());

        // Then
        assertThat(List.of(ContractSupport.fieldNames(page)
                .containsAll(List.of("items", "page", "size", "totalItems", "totalPages")),
                ContractSupport.ids(page.get("items"))
                        .equals(List.of(id(post)))))
                .containsExactly(true, true);
    }

    @Test
    @DisplayName("임시 글은 공개 목록에 나오지 않는다")
    void publicList_draftPost_isNotListed() {
        // Given
        AdminBrowser browser = editor();
        ContentSample sample = ContentSample.titled("아직 임시인 글");
        create(browser, sample);

        // When
        JsonNode page = support().visitJson(publicPath() + "?q=" + sample.title());

        // Then
        assertThat(page.get("items")).isEmpty();
    }

    @Test
    @DisplayName("다른 언어의 글은 공개 목록에 섞이지 않는다")
    void publicList_otherLocale_isNotMixed() {
        // Given
        assumeTrue(locales.locales()
                .size() > 1, "언어를 둘 이상 켠 사이트에서만 검사합니다");
        Locale other = locales.locales()
                .stream()
                .filter(locale -> !locale.equals(locales.defaultLocale()))
                .findFirst()
                .orElseThrow();
        AdminBrowser browser = editor();
        ContentSample sample = ContentSample.titled("Translated post")
                .inLocale(other.toLanguageTag());
        JsonNode post = createPublished(browser, sample);
        String query = "?q=" + sample.title();

        // When
        JsonNode inDefault = support().visitJson(publicPath() + query);
        JsonNode inOther = support().visitJson(publicPath() + query + "&locale=" + other.toLanguageTag());

        // Then
        assertThat(List.of(ContractSupport.ids(inDefault.get("items")), ContractSupport.ids(inOther.get("items"))))
                .containsExactly(List.of(), List.of(id(post)));
    }

    // ---- 예약 공개 ----

    @Test
    @DisplayName("예약한 글은 예약 시각 전에는 공개 API에 나오지 않는다")
    void publicDetail_scheduledPostBeforeTime_isNotFound() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = create(browser, ContentSample.korean());
        ContractSupport.expect(browser, changeStatus(browser, post, "SCHEDULED", clock.instant()
                .plus(Duration.ofHours(2))), 200);
        clock.advance(Duration.ofHours(1));
        scheduledPublisher.publishDue();

        // When
        int status = publicStatus(id(post));

        // Then
        assertThat(status).isEqualTo(404);
    }

    @Test
    @DisplayName("예약한 글은 예약 시각이 되면 공개 API에 나온다")
    void publicDetail_scheduledPostAtTime_isFound() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = create(browser, ContentSample.korean());
        ContractSupport.expect(browser, changeStatus(browser, post, "SCHEDULED", clock.instant()
                .plus(Duration.ofHours(2))), 200);
        clock.advance(Duration.ofHours(2));
        scheduledPublisher.publishDue();

        // When
        int status = publicStatus(id(post));

        // Then
        assertThat(status).isEqualTo(200);
    }

    // ---- 파일 ----

    @Test
    @DisplayName("임시 글의 이미지는 방문자에게 404다")
    void media_imageOfDraftPost_isNotServed() {
        // Given
        assumeTrue(hasBody(), "본문이 있는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        PostWithImage created = createWithImage(browser);

        // When
        int status = support().mediaStatus(created.file());

        // Then
        assertThat(status).isEqualTo(404);
    }

    @Test
    @DisplayName("공개한 글의 이미지는 방문자에게 제공된다")
    void media_imageOfPublishedPost_isServed() {
        // Given
        assumeTrue(hasBody(), "본문이 있는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        PostWithImage created = createWithImage(browser);
        publish(browser, created.post());

        // When
        int status = support().mediaStatus(created.file());

        // Then
        assertThat(status).isEqualTo(200);
    }

    @Test
    @DisplayName("숨긴 글의 이미지는 방문자에게 404다")
    void media_imageOfHiddenPost_isNotServed() {
        // Given
        assumeTrue(hasBody(), "본문이 있는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        PostWithImage created = createWithImage(browser);
        JsonNode published = publish(browser, created.post());
        ContractSupport.expect(browser, changeStatus(browser, published, "HIDDEN", null), 200);

        // When
        int status = support().mediaStatus(created.file());

        // Then
        assertThat(status).isEqualTo(404);
    }

    @Test
    @DisplayName("예약한 글의 이미지는 예약 시각 전에는 방문자에게 404다")
    void media_imageOfScheduledPost_isNotServedBeforeTime() {
        // Given
        assumeTrue(hasBody(), "본문이 있는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        PostWithImage created = createWithImage(browser);
        ContractSupport.expect(browser, changeStatus(browser, created.post(), "SCHEDULED", clock.instant()
                .plus(Duration.ofHours(2))), 200);

        // When
        int status = support().mediaStatus(created.file());

        // Then
        assertThat(status).isEqualTo(404);
    }

    @Test
    @DisplayName("설명 요청 이미지가 있는 글은 공개할 수 없다(409 description-required와 이미지 수)")
    void changeStatus_postWithRequestedImage_isRejected() {
        // Given
        assumeTrue(hasBody(), "본문이 있는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        StoredFile file = uploadImage(browser);
        JsonNode post = create(browser, ContentSample.korean()
                .withImage(file.id(), "REQUESTED", null));

        // When
        MockHttpServletResponse response = changeStatus(browser, post, "PUBLISHED", null);

        // Then
        JsonNode problem = browser.json(response);
        assertThat(List.of(Integer.toString(response.getStatus()), problem.get("code")
                .asString(),
                problem.path("imageCount")
                        .asString()))
                .containsExactly("409", "description-required", "1");
    }

    @Test
    @DisplayName("공개한 글에 설명 요청 이미지를 넣어 저장하면 다른 충돌과 구분되는 409 description-required와 이미지 수가 온다")
    void update_publishedPostWithRequestedImage_isRejectedAsDescriptionRequired() {
        // Given
        assumeTrue(hasBody(), "본문이 있는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        JsonNode published = createPublished(browser, ContentSample.korean());
        StoredFile file = uploadImage(browser);
        Map<String, Object> request = ContractSupport.withVersion(request(ContentSample.korean()
                .withImage(file.id(), "REQUESTED", null)),
                published.get("version")
                        .asLong());

        // When
        MockHttpServletResponse response = browser.putJson(adminPath() + "/" + id(published),
                ContractSupport.json(request));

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
    void create_bodyWithForbiddenMarkup_isStoredSanitized() {
        // Given
        assumeTrue(hasBody(), "본문이 있는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        ContentSample sample = ContentSample.korean()
                .withBody("<p style=\"color:red\" onclick=\"x()\">글</p><script>alert(1)</script>"
                        + "<p><a href=\"javascript:alert(1)\">링크</a></p>");

        // When
        JsonNode post = create(browser, sample);

        // Then
        String stored = post.at(storedBodyPointer())
                .asString();
        assertThat(stored).isEqualTo("<p>글</p><p>링크</p>")
                .satisfies(html -> assertThat(HtmlAllowlist.violations(html)).isEmpty());
    }

    @Test
    @DisplayName("표 칸 안에 동영상이 든 본문은 저장하지 않고 400과 본문 항목의 오류로 답한다")
    void create_videoInTableCell_isRejected() {
        // Given
        assumeTrue(hasBody(), "본문이 있는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        ContentSample sample = ContentSample.korean()
                .withBody("<table><caption>일정</caption><tbody><tr><th>영상</th><td>"
                        + "<div data-kasl-video=\"youtube\" data-video-id=\"abc\" data-captions=\"true\">대본</div>"
                        + "</td></tr></tbody></table>");

        // When
        MockHttpServletResponse response = browser.postJson(adminPath(), ContractSupport.json(request(sample)));

        // Then
        JsonNode error = browser.json(response)
                .path("errors")
                .path(0);
        // 본문 항목의 이름은 기능마다 다르다(body.html, content.html …): 끝이 .html인지만 본다
        assertThat(List.of(Integer.toString(response.getStatus()), Boolean.toString(error.path("field")
                .asString()
                .endsWith(".html")), error.path("message")
                        .asString()))
                .containsExactly("400", "true", "표의 셀 안에는 동영상을 추가할 수 없습니다.");
    }

    // ---- 동시 수정, 감사 기록 ----

    @Test
    @DisplayName("다른 사람이 먼저 고친 글을 옛 버전으로 저장하면 409다")
    void update_staleVersion_isConflict() {
        // Given
        AdminBrowser browser = editor();
        ContentSample sample = ContentSample.korean();
        JsonNode post = create(browser, sample);
        long staleVersion = post.get("version")
                .asLong();
        String path = adminPath() + "/" + id(post);
        ContractSupport.expect(browser, browser.putJson(path,
                ContractSupport.json(ContractSupport.withVersion(request(sample.retitled("먼저 고친 제목")), staleVersion))),
                200);

        // When
        MockHttpServletResponse response = browser.putJson(path,
                ContractSupport.json(ContractSupport.withVersion(request(sample.retitled("늦게 고친 제목")), staleVersion)));

        // Then
        assertThat(response.getStatus()).isEqualTo(409);
    }

    @Test
    @DisplayName("내용이 그대로인 저장도 버전을 올린다: 태그·첨부처럼 다른 테이블에 저장한 값만 바뀌어도 늦게 저장한 사람이 409를 받는다")
    void update_sameContent_raisesVersion() {
        // Given
        AdminBrowser browser = editor();
        ContentSample sample = ContentSample.korean();
        JsonNode post = create(browser, sample);

        // When
        JsonNode saved = ContractSupport.expect(browser, update(browser, post, request(sample)), 200);

        // Then
        assertThat(saved.get("version")
                .asLong()).isGreaterThan(post.get("version")
                        .asLong());
    }

    @Test
    @DisplayName("다른 사람이 이미지 설명만 고친 글을 옛 버전으로 저장하면 409다")
    void update_imageAltChangedByOther_isConflict() {
        // Given
        assumeTrue(hasBody(), "에디터 본문이 있는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        StoredFile file = uploadImage(browser);
        ContentSample sample = ContentSample.korean()
                .withImage(file.id(), "DESCRIBED", "행사장 전경");
        JsonNode post = create(browser, sample);
        ContractSupport.expect(browser, update(browser, post,
                request(sample.withImage(file.id(), "DESCRIBED", "행사장 정문의 전경"))), 200);

        // When
        MockHttpServletResponse response = update(browser, post, request(sample.retitled("늦게 고친 제목")));

        // Then
        assertThat(response.getStatus()).isEqualTo(409);
    }

    @Test
    @DisplayName("다른 사람이 태그만 고친 글을 옛 버전으로 저장하면 409다")
    void update_tagsChangedByOther_isConflict() {
        // Given
        assumeTrue(hasTags(), "태그를 쓰는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        ContentSample sample = ContentSample.korean();
        JsonNode post = create(browser, sample);
        Map<String, Object> tagged = new LinkedHashMap<>(request(sample));
        tagged.put("tags", List.of("봄 행사"));
        ContractSupport.expect(browser, update(browser, post, tagged), 200);

        // When
        MockHttpServletResponse response = update(browser, post, request(sample.retitled("늦게 고친 제목")));

        // Then
        assertThat(response.getStatus()).isEqualTo(409);
    }

    @Test
    @DisplayName("등록은 감사 로그에 남는다")
    void create_post_isAudited() {
        // Given
        AdminBrowser browser = editor();

        // When
        JsonNode post = create(browser, ContentSample.korean());

        // Then
        assertThat(support().auditCount(createAction(), contentType(), id(post))).isEqualTo(1);
    }

    @Test
    @DisplayName("수정은 감사 로그에 남는다")
    void update_post_isAudited() {
        // Given
        AdminBrowser browser = editor();
        ContentSample sample = ContentSample.korean();
        JsonNode post = create(browser, sample);

        // When
        browser.putJson(adminPath() + "/" + id(post), ContractSupport.json(
                ContractSupport.withVersion(request(sample.retitled("고친 제목")), post.get("version")
                        .asLong())));

        // Then
        assertThat(support().auditCount(updateAction(), contentType(), id(post))).isEqualTo(1);
    }

    @Test
    @DisplayName("공개는 감사 로그에 남는다")
    void changeStatus_publish_isAudited() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = create(browser, ContentSample.korean());

        // When
        publish(browser, post);

        // Then
        assertThat(support().auditCount(ContentAuditAction.PUBLISH, contentType(), id(post))).isEqualTo(1);
    }

    @Test
    @DisplayName("이모지가 든 제목과 아주 긴 제목도 그대로 저장된다")
    void create_unusualTitles_areStoredAsGiven() {
        // Given
        AdminBrowser browser = editor();
        ContentSample emoji = ContentSample.emoji();
        ContentSample veryLong = ContentSample.veryLong();

        // When
        List<String> stored = List.of(create(browser, emoji).get("title")
                .asString(),
                create(browser, veryLong).get("title")
                        .asString());

        // Then
        assertThat(stored).containsExactly(emoji.title(), veryLong.title());
    }

    // ---- 휴지통 ----

    @Test
    @DisplayName("삭제한 글은 공개 API에서 사라진다")
    void delete_publishedPost_disappearsFromPublicApi() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = createPublished(browser, ContentSample.korean());

        // When
        browser.delete(adminPath() + "/" + id(post));

        // Then
        assertThat(publicStatus(id(post))).isEqualTo(404);
    }

    @Test
    @DisplayName("삭제한 글의 이미지는 방문자에게 404다")
    void delete_publishedPost_makesImagesPrivate() {
        // Given
        assumeTrue(hasBody(), "본문이 있는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        PostWithImage created = createWithImage(browser);
        publish(browser, created.post());

        // When
        browser.delete(adminPath() + "/" + id(created.post()));

        // Then
        assertThat(support().mediaStatus(created.file())).isEqualTo(404);
    }

    @Test
    @DisplayName("삭제한 글은 휴지통에 들어가고 감사 로그에 남는다")
    void delete_post_goesToTrashAndIsAudited() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = create(browser, ContentSample.korean());

        // When
        MockHttpServletResponse response = browser.delete(adminPath() + "/" + id(post));

        // Then
        assertThat(List.of(response.getStatus() == 204, support().inTrash(contentType(), id(post)),
                support().auditCount(ContentAuditAction.TRASH, contentType(), id(post)) == 1))
                .containsExactly(true, true, true);
    }

    @Test
    @DisplayName("삭제한 글은 관리자 조회에도 나오지 않는다(404)")
    void delete_post_disappearsFromAdminApi() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = create(browser, ContentSample.korean());

        // When
        browser.delete(adminPath() + "/" + id(post));

        // Then
        assertThat(browser.get(adminPath() + "/" + id(post))
                .getStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("휴지통에서 복구한 글은 돌아오지만 다시 공개되지는 않는다")
    void restore_postTrashedWhilePublished_isBackButNotPublic() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = createPublished(browser, ContentSample.korean());
        browser.delete(adminPath() + "/" + id(post));

        // When
        browser.post("/api/admin/trash/" + contentType() + "/" + id(post) + "/restore");

        // Then
        assertThat(List.of(browser.get(adminPath() + "/" + id(post))
                .getStatus(), publicStatus(id(post)))).containsExactly(200, 404);
    }

    @Test
    @DisplayName("휴지통의 글은 보관 기간이 지나면 영구 삭제된다")
    void purgeExpired_afterRetention_removesPostFromTrash() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = create(browser, ContentSample.korean());
        browser.delete(adminPath() + "/" + id(post));
        clock.advance(trash.retention()
                .plus(Duration.ofDays(1)));

        // When
        trash.purgeExpired();

        // Then
        assertThat(support().inTrash(contentType(), id(post))).isFalse();
    }

    // ---- 미리보기, 권한 ----

    @Test
    @DisplayName("미리보기 API는 임시 글을 공개 상세와 같은 모양으로 준다")
    void preview_draftPost_hasPublicDetailShape() {
        // Given
        AdminBrowser browser = editor();
        JsonNode published = createPublished(browser, ContentSample.korean());
        JsonNode draft = create(browser, ContentSample.korean());
        JsonNode publicDetail = support().visitJson(publicPath() + "/" + id(published));

        // When
        JsonNode preview = ContractSupport.expect(browser, browser.get(adminPath() + "/" + id(draft) + "/preview"),
                200);

        // Then
        assertThat(ContractSupport.fieldNames(preview)).isEqualTo(ContractSupport.fieldNames(publicDetail));
    }

    @Test
    @DisplayName("미리보기 API는 그 메뉴의 조회 권한이 없으면 403이다")
    void preview_withoutViewPermission_isForbidden() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = create(browser, ContentSample.korean());
        AdminBrowser other = support().loginWithoutView(menu(), "CREATE");

        // When
        MockHttpServletResponse response = other.get(adminPath() + "/" + id(post) + "/preview");

        // Then
        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    @DisplayName("조회 권한만 가진 관리자는 등록할 수 없다(403)")
    void create_withViewPermissionOnly_isForbidden() {
        // Given
        AdminBrowser viewer = support().loginWith(menu(), "VIEW");

        // When
        MockHttpServletResponse response = viewer.postJson(adminPath(),
                ContractSupport.json(request(ContentSample.korean())));

        // Then
        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    @DisplayName("수정 권한만 가진 관리자는 삭제할 수 없다(403)")
    void delete_withoutDeletePermission_isForbidden() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = create(browser, ContentSample.korean());
        AdminBrowser updater = support().loginWith(menu(), "VIEW", "UPDATE");

        // When
        MockHttpServletResponse response = updater.delete(adminPath() + "/" + id(post));

        // Then
        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    @DisplayName("로그인하지 않으면 관리자 목록은 401이다")
    void adminList_withoutLogin_isUnauthorized() {
        // Given
        AdminBrowser anonymous = admins.newBrowser();

        // When
        MockHttpServletResponse response = anonymous.get(adminPath());

        // Then
        assertThat(response.getStatus()).isEqualTo(401);
    }

    // ---- 첫 HTML ----

    @Test
    @DisplayName("공개한 글의 첫 HTML에는 제목과 og 메타가 들어 있다")
    void firstHtml_publishedPost_hasTitleAndOpenGraph() {
        // Given
        AdminBrowser browser = editor();
        ContentSample sample = ContentSample.korean();
        JsonNode post = createPublished(browser, sample);

        // When
        String html = support().visitHtml(pageOf(id(post)));

        // Then
        assertThat(html).contains("<h1>" + sample.title() + "</h1>",
                "<meta property=\"og:title\" content=\"" + sample.title() + "\" />", "<link rel=\"canonical\"");
    }

    @Test
    @DisplayName("공개한 글의 첫 HTML에는 본문이 들어 있다")
    void firstHtml_publishedPost_hasBody() {
        // Given
        assumeTrue(hasBody(), "본문이 있는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        JsonNode post = createPublished(browser, ContentSample.korean()
                .withBody("<p>첫 HTML에 실릴 본문 문단</p>"));

        // When
        String html = support().visitHtml(pageOf(id(post)));

        // Then
        assertThat(html).contains("data-kasl-ssr", "<p>첫 HTML에 실릴 본문 문단</p>");
    }

    @Test
    @DisplayName("첫 HTML의 초기 데이터는 공개 API의 응답과 같다")
    void firstHtml_publishedPost_initialDataEqualsPublicApiResponse() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = createPublished(browser, ContentSample.korean());
        String apiUrl = publicPath() + "/" + id(post);
        JsonNode apiResponse = support().visitJson(apiUrl);

        // When
        JsonNode initialData = ContractSupport.initialData(support().visitHtml(pageOf(id(post))), apiUrl);

        // Then
        assertThat(initialData).isEqualTo(apiResponse);
    }

    @Test
    @DisplayName("임시 글의 화면 주소는 404 상태 코드다")
    void firstHtml_draftPost_isNotFound() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = create(browser, ContentSample.korean());

        // When
        int status = pageStatus(id(post));

        // Then
        assertThat(status).isEqualTo(404);
    }

    @Test
    @DisplayName("임시 글의 제목은 그 주소의 404 응답에 들어 있지 않다")
    void firstHtml_draftPost_doesNotLeakTitle() {
        // Given
        AdminBrowser browser = editor();
        ContentSample sample = ContentSample.titled("아직 알리면 안 되는 제목");
        JsonNode post = create(browser, sample);

        // When
        String html = support().visitHtml(pageOf(id(post)));

        // Then
        assertThat(html).doesNotContain(sample.title());
    }

    @Test
    @DisplayName("숨긴 글의 화면 주소는 404 상태 코드다")
    void firstHtml_hiddenPost_isNotFound() {
        // Given
        AdminBrowser browser = editor();
        JsonNode published = createPublished(browser, ContentSample.korean());
        ContractSupport.expect(browser, changeStatus(browser, published, "HIDDEN", null), 200);

        // When
        int status = pageStatus(id(published));

        // Then
        assertThat(status).isEqualTo(404);
    }

    @Test
    @DisplayName("예약한 글의 화면 주소는 예약 시각 전에는 404 상태 코드다")
    void firstHtml_scheduledPostBeforeTime_isNotFound() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = create(browser, ContentSample.korean());
        ContractSupport.expect(browser, changeStatus(browser, post, "SCHEDULED", clock.instant()
                .plus(Duration.ofHours(2))), 200);

        // When
        int status = pageStatus(id(post));

        // Then
        assertThat(status).isEqualTo(404);
    }

    @Test
    @DisplayName("삭제한(휴지통) 글의 화면 주소는 404 상태 코드다")
    void firstHtml_trashedPost_isNotFound() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = createPublished(browser, ContentSample.korean());
        browser.delete(adminPath() + "/" + id(post));

        // When
        int status = pageStatus(id(post));

        // Then
        assertThat(status).isEqualTo(404);
    }

    @Test
    @DisplayName("다른 언어의 주소로는 그 글의 첫 HTML에 닿지 않는다(404)")
    void firstHtml_otherLocalePath_isNotFound() {
        // Given
        assumeTrue(locales.locales()
                .size() > 1, "언어를 둘 이상 켠 사이트에서만 검사합니다");
        Locale other = locales.locales()
                .stream()
                .filter(locale -> !locale.equals(locales.defaultLocale()))
                .findFirst()
                .orElseThrow();
        AdminBrowser browser = editor();
        JsonNode post = createPublished(browser, ContentSample.korean());

        // When
        int status = support().visit(locales.pathPrefix(other) + pageOf(id(post)))
                .getStatus();

        // Then
        assertThat(status).isEqualTo(404);
    }

    @Test
    @DisplayName("제목의 태그 글자는 첫 HTML에서 글자로만 나간다(스크립트로 실행되지 않는다)")
    void firstHtml_markupInTitle_isEscaped() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = createPublished(browser,
                ContentSample.titled("</script><script>window.__kasl=1</script> \" onload=\"x"));

        // When
        String html = support().visitHtml(pageOf(id(post)));

        // Then
        assertThat(html).doesNotContain("<script>window.__kasl", "\" onload=\"x")
                .contains("&lt;/script&gt;&lt;script&gt;window.__kasl=1");
    }

    @Test
    @DisplayName("목록의 첫 HTML에는 공개한 글의 링크만 있다")
    void firstHtml_list_linksOnlyPublishedPosts() {
        // Given
        AdminBrowser browser = editor();
        JsonNode published = createPublished(browser, ContentSample.korean());
        JsonNode draft = create(browser, ContentSample.titled("목록에 나오면 안 되는 임시 글"));

        // When
        String html = support().visitHtml(pagePath());

        // Then
        assertThat(List.of(html.contains("href=\"" + pageOf(id(published)) + "\""),
                html.contains("href=\"" + pageOf(id(draft)) + "\""), html.contains("목록에 나오면 안 되는 임시 글")))
                .containsExactly(true, false, false);
    }

    // ---- sitemap ----

    @Test
    @DisplayName("공개한 글의 주소는 sitemap에 들어간다")
    void sitemap_publishedPost_isListed() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = createPublished(browser, ContentSample.korean());

        // When
        String xml = support().sitemap();

        // Then
        assertThat(ContractSupport.sitemapLists(xml, pageOf(id(post)))).isTrue();
    }

    @Test
    @DisplayName("임시 글, 숨긴 글, 삭제한 글의 주소는 sitemap에 들어가지 않는다")
    void sitemap_nonPublicPosts_areNotListed() {
        // Given
        AdminBrowser browser = editor();
        JsonNode draft = create(browser, ContentSample.korean());
        JsonNode hidden = createPublished(browser, ContentSample.korean());
        ContractSupport.expect(browser, changeStatus(browser, hidden, "HIDDEN", null), 200);
        JsonNode trashed = createPublished(browser, ContentSample.korean());
        browser.delete(adminPath() + "/" + id(trashed));

        // When
        String xml = support().sitemap();

        // Then
        assertThat(List.of(ContractSupport.sitemapLists(xml, pageOf(id(draft))),
                ContractSupport.sitemapLists(xml, pageOf(id(hidden))),
                ContractSupport.sitemapLists(xml, pageOf(id(trashed))))).containsExactly(false, false, false);
    }

    @Test
    @DisplayName("글을 숨기면 이미 만들어 둔 sitemap에서도 바로 빠진다")
    void sitemap_afterHide_dropsThePost() {
        // Given
        AdminBrowser browser = editor();
        JsonNode published = createPublished(browser, ContentSample.korean());
        support().sitemap();
        ContractSupport.expect(browser, changeStatus(browser, published, "HIDDEN", null), 200);

        // When
        String xml = support().sitemap();

        // Then
        assertThat(ContractSupport.sitemapLists(xml, pageOf(id(published)))).isFalse();
    }

    @Test
    @DisplayName("예약한 글은 예약 시각이 되면 sitemap에 들어간다")
    void sitemap_scheduledPostAtTime_isListed() {
        // Given
        AdminBrowser browser = editor();
        JsonNode post = create(browser, ContentSample.korean());
        ContractSupport.expect(browser, changeStatus(browser, post, "SCHEDULED", clock.instant()
                .plus(Duration.ofHours(2))), 200);
        support().sitemap();
        clock.advance(Duration.ofHours(2));
        scheduledPublisher.publishDue();

        // When
        String xml = support().sitemap();

        // Then
        assertThat(ContractSupport.sitemapLists(xml, pageOf(id(post)))).isTrue();
    }

    // ---- 격리된 파일 ----

    @Test
    @DisplayName("격리된 파일은 공개한 글에 붙어 있어도 방문자에게 404다")
    void media_quarantinedImageOfPublishedPost_isNotServed() {
        // Given
        assumeTrue(hasBody(), "본문이 있는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        PostWithImage created = createWithImage(browser);
        publish(browser, created.post());
        quarantine.quarantine(created.file()
                .id(), "Test.Signature");

        // When
        int status = support().mediaStatus(created.file());

        // Then
        assertThat(status).isEqualTo(404);
    }

    @Test
    @DisplayName("격리된 파일의 주소는 첫 HTML과 공개 API에 나오지 않는다")
    void firstHtml_quarantinedImage_isNotReferenced() {
        // Given
        assumeTrue(hasBody(), "본문이 있는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        PostWithImage created = createWithImage(browser);
        publish(browser, created.post());
        String imageUrl = mediaUrls.url(created.file()
                .storageKey());
        quarantine.quarantine(created.file()
                .id(), "Test.Signature");

        // When
        String html = support().visitHtml(pageOf(id(created.post())));
        String api = support().visitJson(publicPath() + "/" + id(created.post()))
                .toString();

        // Then
        assertThat(List.of(html.contains(imageUrl), api.contains(imageUrl))).containsExactly(false, false);
    }

    @Test
    @DisplayName("공개한 글의 본문 이미지는 첫 HTML에 주소와 대체 텍스트로 들어간다")
    void firstHtml_imageOfPublishedPost_isReferencedWithAlt() {
        // Given
        assumeTrue(hasBody(), "본문이 있는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        PostWithImage created = createWithImage(browser);
        publish(browser, created.post());

        // When
        String html = support().visitHtml(pageOf(id(created.post())));

        // Then
        assertThat(html).contains(mediaUrls.url(created.file()
                .storageKey()), "alt=\"행사장 전경\"");
    }

    // ---- RSS ----

    @Test
    @DisplayName("공개한 글은 RSS 피드에 실리고 피드는 application/rss+xml이다")
    void feed_publishedPost_isListedAsRss() {
        // Given
        assumeTrue(hasRssFeed(), "RSS를 켠 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        ContentSample sample = ContentSample.titled("피드에 실릴 글");
        JsonNode post = createPublished(browser, sample);

        // When
        MockHttpServletResponse response = support().visit(pagePath() + "/rss.xml");

        // Then
        String xml = ContractSupport.text(response);
        assertThat(List.of(Objects.requireNonNullElse(response.getContentType(), ""),
                xml.contains("<rss version=\"2.0\""),
                xml.contains("<title>" + sample.title() + "</title>"), xml.contains(pageOf(id(post)) + "</link>")))
                .containsExactly("application/rss+xml;charset=UTF-8", true, true, true);
    }

    @Test
    @DisplayName("RSS 피드는 매번 확인하는 캐시(no-cache)와 ETag로 나간다")
    void feed_response_isRevalidated() {
        // Given
        assumeTrue(hasRssFeed(), "RSS를 켠 기능에서만 검사합니다");

        // When
        MockHttpServletResponse response = support().visit(pagePath() + "/rss.xml");

        // Then
        assertThat(List.of(Objects.requireNonNullElse(response.getHeader("Cache-Control"), ""),
                Boolean.toString(response.getHeader("ETag") != null))).containsExactly("no-cache", "true");
    }

    @Test
    @DisplayName("임시 글, 예약한 글, 숨긴 글, 삭제한 글은 RSS 피드에 실리지 않는다")
    void feed_nonPublicPosts_areNotListed() {
        // Given
        assumeTrue(hasRssFeed(), "RSS를 켠 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        create(browser, ContentSample.titled("피드비공개-임시"));
        JsonNode scheduled = create(browser, ContentSample.titled("피드비공개-예약"));
        ContractSupport.expect(browser, changeStatus(browser, scheduled, "SCHEDULED", clock.instant()
                .plus(Duration.ofHours(2))), 200);
        JsonNode hidden = createPublished(browser, ContentSample.titled("피드비공개-숨김"));
        ContractSupport.expect(browser, changeStatus(browser, hidden, "HIDDEN", null), 200);
        JsonNode trashed = createPublished(browser, ContentSample.titled("피드비공개-삭제"));
        browser.delete(adminPath() + "/" + id(trashed));

        // When
        String xml = feed();

        // Then
        assertThat(xml).doesNotContain("피드비공개");
    }

    @Test
    @DisplayName("다른 언어의 글은 기본 언어의 RSS 피드에 섞이지 않는다")
    void feed_otherLocalePost_isNotMixed() {
        // Given
        assumeTrue(hasRssFeed(), "RSS를 켠 기능에서만 검사합니다");
        assumeTrue(locales.locales()
                .size() > 1, "언어를 둘 이상 켠 사이트에서만 검사합니다");
        Locale other = locales.locales()
                .stream()
                .filter(locale -> !locale.equals(locales.defaultLocale()))
                .findFirst()
                .orElseThrow();
        AdminBrowser browser = editor();
        createPublished(browser, ContentSample.titled("Feed other locale post")
                .inLocale(other.toLanguageTag()));

        // When
        List<Boolean> listed = List.of(feed().contains("Feed other locale post"), support().visitHtml(
                locales.pathPrefix(other) + pagePath() + "/rss.xml")
                .contains("Feed other locale post"));

        // Then
        assertThat(listed).containsExactly(false, true);
    }

    @Test
    @DisplayName("RSS 피드에는 본문 전체가 아니라 앞부분의 요약만 실린다")
    void feed_longBody_isSummarized() {
        // Given
        assumeTrue(hasRssFeed(), "RSS를 켠 기능에서만 검사합니다");
        assumeTrue(hasBody(), "본문이 있는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        createPublished(browser, ContentSample.korean()
                .withBody("<p>" + "앞부분 ".repeat(100) + "본문끝표시</p>"));

        // When
        String xml = feed();

        // Then
        assertThat(List.of(xml.contains("앞부분 앞부분"), xml.contains("본문끝표시"), xml.contains("&lt;p&gt;")))
                .containsExactly(true, false, false);
    }

    @Test
    @DisplayName("목록의 첫 HTML은 RSS 피드를 알린다(link rel=alternate)")
    void firstHtml_list_announcesFeed() {
        // Given
        assumeTrue(hasRssFeed(), "RSS를 켠 기능에서만 검사합니다");

        // When
        String html = support().visitHtml(pagePath());

        // Then
        assertThat(html).contains("<link rel=\"alternate\" type=\"application/rss+xml\"",
                pagePath() + "/rss.xml\" />");
    }

    // ---- 태그 ----

    @Test
    @DisplayName("태그는 정규화해 저장한다: 앞뒤 공백과 #을 떼고 대소문자만 다른 태그는 하나로 합친다")
    void create_tags_areNormalized() {
        // Given
        assumeTrue(hasTags(), "태그를 쓰는 기능에서만 검사합니다");
        AdminBrowser browser = editor();

        // When
        JsonNode post = createTagged(browser, ContentSample.korean(), List.of("  #Contract ", "contract", "second"));

        // Then
        assertThat(tagNamesOf(post)).containsExactly("Contract", "second");
    }

    @Test
    @DisplayName("규칙에 어긋나는 태그(주소를 깨는 글자)는 400과 tags 항목의 오류다")
    void create_invalidTag_isRejected() {
        // Given
        assumeTrue(hasTags(), "태그를 쓰는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        Map<String, Object> request = new LinkedHashMap<>(request(ContentSample.korean()));
        request.put("tags", List.of("a/b"));

        // When
        MockHttpServletResponse response = browser.postJson(adminPath(), ContractSupport.json(request));

        // Then
        JsonNode problem = browser.json(response);
        assertThat(List.of(Integer.toString(response.getStatus()), problem.path("errors")
                .path(0)
                .path("field")
                .asString())).containsExactly("400", "tags");
    }

    @Test
    @DisplayName("태그를 바꾸면 감사 로그에 남는다")
    void update_tags_areAudited() {
        // Given
        assumeTrue(hasTags(), "태그를 쓰는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        ContentSample sample = ContentSample.korean();
        JsonNode post = create(browser, sample);
        Map<String, Object> request = ContractSupport.withVersion(new LinkedHashMap<>(request(sample)), post.get(
                "version")
                .asLong());
        request.put("tags", List.of("audited"));

        // When
        ContractSupport.expect(browser, browser.putJson(adminPath() + "/" + id(post), ContractSupport.json(request)),
                200);

        // Then
        assertThat(support().auditCount(TagAuditAction.CHANGE, contentType(), id(post))).isEqualTo(1);
    }

    @Test
    @DisplayName("공개 태그 목록에는 공개한 글의 태그만 나온다(임시·숨김 글에만 붙은 태그는 새지 않는다)")
    void publicTags_onlyTagsOfPublishedPosts() {
        // Given
        assumeTrue(hasTags(), "태그를 쓰는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        publish(browser, createTagged(browser, ContentSample.korean(), List.of("public-tag")));
        createTagged(browser, ContentSample.korean(), List.of("draft-only-tag"));
        JsonNode hidden = publish(browser, createTagged(browser, ContentSample.korean(), List.of("hidden-only-tag")));
        ContractSupport.expect(browser, changeStatus(browser, hidden, "HIDDEN", null), 200);

        // When
        List<String> names = publicTagNames();

        // Then
        assertThat(names).containsExactly("public-tag");
    }

    @Test
    @DisplayName("태그별 목록에는 그 태그가 붙은 공개 글만 나온다")
    void publicTagPage_listsOnlyPublishedPosts() {
        // Given
        assumeTrue(hasTags(), "태그를 쓰는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        JsonNode published = publish(browser, createTagged(browser, ContentSample.korean(), List.of("shared")));
        createTagged(browser, ContentSample.korean(), List.of("shared"));

        // When
        JsonNode page = support().visitJson(publicPath() + "/tags/SHARED");

        // Then
        assertThat(List.of(page.get("tag")
                .asString(),
                ContractSupport.ids(page.path("posts")
                        .path("items"))
                        .toString()))
                .containsExactly("shared", List.of(id(published))
                        .toString());
    }

    @Test
    @DisplayName("임시 글에만 붙은 태그의 태그별 목록은 404이고 그 화면 주소의 응답에도 태그 이름이 없다")
    void publicTagPage_draftOnlyTag_isNotFound() {
        // Given
        assumeTrue(hasTags(), "태그를 쓰는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        createTagged(browser, ContentSample.korean(), List.of("secret-plan"));

        // When
        int apiStatus = support().visit(publicPath() + "/tags/secret-plan")
                .getStatus();
        MockHttpServletResponse page = support().visit(pagePath() + "/tags/secret-plan");

        // Then
        assertThat(List.of(Integer.toString(apiStatus), Integer.toString(page.getStatus()), Boolean.toString(
                ContractSupport.text(page)
                        .contains("secret-plan"))))
                .containsExactly("404", "404", "false");
    }

    @Test
    @DisplayName("공개 상세에는 글의 태그가 실린다")
    void publicDetail_publishedPost_hasTags() {
        // Given
        assumeTrue(hasTags(), "태그를 쓰는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        JsonNode post = publish(browser, createTagged(browser, ContentSample.korean(), List.of("first", "second")));

        // When
        JsonNode detail = support().visitJson(publicPath() + "/" + id(post));

        // Then
        assertThat(tagNamesOf(detail)).containsExactly("first", "second");
    }

    @Test
    @DisplayName("태그 화면은 sitemap에 넣지 않는다")
    void sitemap_tagPages_areNotListed() {
        // Given
        assumeTrue(hasTags(), "태그를 쓰는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        publish(browser, createTagged(browser, ContentSample.korean(), List.of("mapped")));

        // When
        String xml = support().sitemap();

        // Then
        assertThat(xml).doesNotContain(pagePath() + "/tags");
    }

    @Test
    @DisplayName("휴지통의 글이 영구 삭제되면 그 글의 태그도 지워진다")
    void purgeExpired_taggedPost_removesTags() {
        // Given
        assumeTrue(hasTags(), "태그를 쓰는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        JsonNode post = createTagged(browser, ContentSample.korean(), List.of("purged"));
        browser.delete(adminPath() + "/" + id(post));
        clock.advance(trash.retention()
                .plus(Duration.ofDays(1)));

        // When
        trash.purgeExpired();

        // Then
        assertThat(tags.names(Owner.of(contentType(), id(post)))).isEmpty();
    }
}
