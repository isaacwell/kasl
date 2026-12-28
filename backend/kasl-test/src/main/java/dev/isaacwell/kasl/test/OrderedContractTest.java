package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.files.MediaUrls;
import dev.isaacwell.kasl.publishing.ContentAuditAction;
import dev.isaacwell.kasl.web.internal.Sitemap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 정렬 목록형 기능(관리자가 순서를 직접 정하는 기능)의 계약 테스트 ({@code docs/recipes/ordered.md}).
 *
 * <p>
 * 검사하는 것: 새 항목이 목록 끝에 붙음, 순서 바꾸기가 공개 목록에 반영됨, 항목이 빠진 순서 요청의 거부, 동시 수정 409, 감사 기록, 휴지통(공개 목록에서 사라짐, 복구하면 돌아옴), 메뉴 권한.
 *
 * <p>
 * 이 계약이 전제하는 API 모양(정렬 목록형 기능의 표준): {@code GET <publicPath>}는 순서대로 놓인 배열, {@code POST <adminPath>} → 201,
 * {@code PUT <adminPath>/{id}}(요청에 {@code version}), {@code PUT <adminPath>/order}({@code { ids }}),
 * {@code DELETE <adminPath>/{id}} → 204(휴지통). 응답에는 {@code id}와 {@code version}이 있다.
 */
public abstract class OrderedContractTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Sitemap sitemap;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private MediaUrls mediaUrls;

    /** 콘텐츠 종류({@code ContentType}의 이름). */
    protected abstract String contentType();

    /** 관리자 API의 주소. */
    protected abstract String adminPath();

    /** 공개 API의 주소. */
    protected abstract String publicPath();

    /** 공개 화면의 주소(언어 접두어 제외, 예: {@code /staff}). 기능의 {@code PublicPageProvider}가 맡는다. */
    protected abstract String pagePath();

    /** 이 이름의 항목을 만드는 등록·수정 요청({@code version}은 계약 테스트가 더한다). */
    protected abstract Map<String, Object> request(String name);

    /** 등록의 감사 기록 종류. */
    protected abstract AuditActionType createAction();

    /** 이 기능의 관리자 메뉴 키. 기본은 콘텐츠 종류와 같은 이름이다. */
    protected String menu() {
        return contentType();
    }

    /** 휴지통을 쓰는 기능인지. 쓰지 않으면 휴지통 검사를 건너뛴다. */
    protected boolean usesTrash() {
        return true;
    }

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        sitemap.invalidate();
    }

    private ContractSupport support() {
        return new ContractSupport(admins, auditLog, mediaUrls);
    }

    private AdminBrowser editor() {
        return support().loginWith(menu(), "VIEW", "CREATE", "UPDATE", "DELETE");
    }

    private JsonNode create(AdminBrowser browser, String name) {
        return ContractSupport.expect(browser, browser.postJson(adminPath(), ContractSupport.json(request(name))), 201);
    }

    private static long id(JsonNode item) {
        return item.get("id")
                .asLong();
    }

    private List<Long> publicOrder() {
        return ContractSupport.ids(support().visitJson(publicPath()));
    }

    private MockHttpServletResponse reorder(AdminBrowser browser, List<Long> ids) {
        return browser.putJson(adminPath() + "/order", ContractSupport.json(Map.of("ids", ids)));
    }

    @Test
    @DisplayName("새 항목은 공개 목록의 맨 끝에 붙는다")
    void create_items_areAppendedInOrder() {
        // Given
        AdminBrowser browser = editor();

        // When
        long first = id(create(browser, "첫째"));
        long second = id(create(browser, "둘째"));

        // Then
        assertThat(publicOrder()).containsExactly(first, second);
    }

    @Test
    @DisplayName("순서를 바꾸면 공개 목록의 순서가 바뀐다")
    void reorder_newOrder_isReflectedInPublicList() {
        // Given
        AdminBrowser browser = editor();
        long first = id(create(browser, "첫째"));
        long second = id(create(browser, "둘째"));
        long third = id(create(browser, "셋째"));

        // When
        reorder(browser, List.of(third, first, second));

        // Then
        assertThat(publicOrder()).containsExactly(third, first, second);
    }

    @Test
    @DisplayName("항목이 빠진 순서 요청은 거부한다(400)")
    void reorder_missingItem_isRejected() {
        // Given
        AdminBrowser browser = editor();
        long first = id(create(browser, "첫째"));
        create(browser, "둘째");

        // When
        MockHttpServletResponse response = reorder(browser, List.of(first));

        // Then
        assertThat(response.getStatus()).isEqualTo(400);
    }

    @Test
    @DisplayName("다른 사람이 먼저 고친 항목을 옛 버전으로 저장하면 409다")
    void update_staleVersion_isConflict() {
        // Given
        AdminBrowser browser = editor();
        JsonNode item = create(browser, "처음 이름");
        long staleVersion = item.get("version")
                .asLong();
        String path = adminPath() + "/" + id(item);
        ContractSupport.expect(browser, browser.putJson(path,
                ContractSupport.json(ContractSupport.withVersion(request("먼저 고친 이름"), staleVersion))), 200);

        // When
        MockHttpServletResponse response = browser.putJson(path,
                ContractSupport.json(ContractSupport.withVersion(request("늦게 고친 이름"), staleVersion)));

        // Then
        assertThat(response.getStatus()).isEqualTo(409);
    }

    @Test
    @DisplayName("내용이 그대로인 저장도 버전을 올린다: 이미지처럼 다른 테이블에 저장한 값만 바뀌어도 늦게 저장한 사람이 409를 받는다")
    void update_sameContent_raisesVersion() {
        // Given
        AdminBrowser browser = editor();
        JsonNode item = create(browser, "그대로인 이름");
        long version = item.get("version")
                .asLong();

        // When
        JsonNode saved = ContractSupport.expect(browser, browser.putJson(adminPath() + "/" + id(item),
                ContractSupport.json(ContractSupport.withVersion(request("그대로인 이름"), version))), 200);

        // Then
        assertThat(saved.get("version")
                .asLong()).isGreaterThan(version);
    }

    @Test
    @DisplayName("등록은 감사 로그에 남는다")
    void create_item_isAudited() {
        // Given
        AdminBrowser browser = editor();

        // When
        JsonNode item = create(browser, "기록할 항목");

        // Then
        assertThat(support().auditCount(createAction(), contentType(), id(item))).isEqualTo(1);
    }

    @Test
    @DisplayName("삭제한 항목은 공개 목록에서 사라지고 휴지통에 들어간다")
    void delete_item_disappearsAndGoesToTrash() {
        // Given
        assumeTrue(usesTrash(), "휴지통을 쓰는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        long kept = id(create(browser, "남을 항목"));
        long removed = id(create(browser, "지울 항목"));

        // When
        browser.delete(adminPath() + "/" + removed);

        // Then
        assertThat(List.of(publicOrder().equals(List.of(kept)), support().inTrash(contentType(), removed),
                support().auditCount(ContentAuditAction.TRASH, contentType(), removed) == 1))
                .containsExactly(true, true, true);
    }

    @Test
    @DisplayName("휴지통에서 복구한 항목은 공개 목록에 돌아온다")
    void restore_item_isBackInPublicList() {
        // Given
        assumeTrue(usesTrash(), "휴지통을 쓰는 기능에서만 검사합니다");
        AdminBrowser browser = editor();
        long item = id(create(browser, "지웠습니다 살릴 항목"));
        browser.delete(adminPath() + "/" + item);

        // When
        browser.post("/api/admin/trash/" + contentType() + "/" + item + "/restore");

        // Then
        assertThat(publicOrder()).containsExactly(item);
    }

    @Test
    @DisplayName("조회 권한만 가진 관리자는 순서를 바꿀 수 없다(403)")
    void reorder_withViewPermissionOnly_isForbidden() {
        // Given
        AdminBrowser browser = editor();
        long item = id(create(browser, "항목"));
        AdminBrowser viewer = support().loginWith(menu(), "VIEW");

        // When
        MockHttpServletResponse response = reorder(viewer, List.of(item));

        // Then
        assertThat(response.getStatus()).isEqualTo(403);
    }

    // ---- 첫 HTML, sitemap ----

    @Test
    @DisplayName("공개 화면의 첫 HTML에는 항목의 이름이 들어 있다")
    void firstHtml_items_areRendered() {
        // Given
        AdminBrowser browser = editor();
        create(browser, "첫 HTML에 나올 항목");

        // When
        String html = support().visitHtml(pagePath());

        // Then
        assertThat(html).contains("data-kasl-ssr", "첫 HTML에 나올 항목");
    }

    @Test
    @DisplayName("삭제한 항목은 첫 HTML에서 사라진다")
    void firstHtml_deletedItem_isNotRendered() {
        // Given
        AdminBrowser browser = editor();
        long deleted = id(create(browser, "지울 항목"));
        browser.delete(adminPath() + "/" + deleted);

        // When
        String html = support().visitHtml(pagePath());

        // Then
        assertThat(html).doesNotContain("지울 항목");
    }

    @Test
    @DisplayName("항목 이름의 태그 글자는 첫 HTML에서 글자로만 나간다")
    void firstHtml_markupInName_isEscaped() {
        // Given
        AdminBrowser browser = editor();
        create(browser, "<script>window.__kasl=1</script>");

        // When
        String html = support().visitHtml(pagePath());

        // Then
        assertThat(html).doesNotContain("<script>window.__kasl")
                .contains("&lt;script&gt;window.__kasl=1&lt;/script&gt;");
    }

    @Test
    @DisplayName("첫 HTML의 초기 데이터는 공개 API의 응답과 같다")
    void firstHtml_initialData_equalsPublicApiResponse() {
        // Given
        AdminBrowser browser = editor();
        create(browser, "첫째");
        create(browser, "둘째");
        JsonNode apiResponse = support().visitJson(publicPath());

        // When
        JsonNode initialData = ContractSupport.initialData(support().visitHtml(pagePath()), publicPath());

        // Then
        assertThat(initialData).isEqualTo(apiResponse);
    }

    @Test
    @DisplayName("공개 화면의 주소는 sitemap에 들어간다")
    void sitemap_page_isListed() {
        // Given
        String path = pagePath();

        // When
        String xml = support().sitemap();

        // Then
        assertThat(ContractSupport.sitemapLists(xml, path)).isTrue();
    }
}
