package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.files.MediaUrls;
import dev.isaacwell.kasl.publishing.ContentTypes;
import dev.isaacwell.kasl.trash.TrashOperations;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 댓글을 받는 기능의 계약 테스트 ({@code docs/recipes/post.md} "댓글"). 댓글 모듈({@code kasl-comment})을 쓰는 사이트의 기능 테스트가 상속해 게시물형 기능의 주소와
 * 요청 모양을 알려 주면, 그 기능의 {@code CommentTarget}이 공개 글만 돌려주는지 자동으로 검사한다.
 *
 * <pre>
 * &#64;KaslIntegrationTest(classes = SiteApplication.class)
 * class NoticeCommentTest extends CommentTargetContractTest {
 *     // contentType(), adminPath(), request(sample)
 * }
 * </pre>
 *
 * <p>
 * 검사하는 것: 공개 글의 댓글 목록·쓰기는 되고 임시 글은 404, 휴지통으로 간 글은 404이고 복구해 다시 공개하면 돌아옴, 영구 삭제하면 댓글 묶음이 남지 않음(코어의
 * {@code ContentPurgedEvent}), 댓글 대상의 종류가 콘텐츠 종류({@code ContentType})와 같음. 비회원 댓글을 켜고 본다(회원 모듈이 없는 사이트도 같다). 신고는 신고 모듈
 * ({@code kasl-moderation})이 따로 본다. 로그인을 우회하지 않는다.
 *
 * <p>
 * 이 계약이 전제하는 API 모양은 {@link PublishableContractTest}와 같다: {@code POST <adminPath>} → 201,
 * {@code POST <adminPath>/{id}/status}, {@code DELETE <adminPath>/{id}}(휴지통). 응답에는 {@code id}, {@code version}이 있다.
 */
public abstract class CommentTargetContractTest {

    private static final String COMMENTS = "/api/public/comments";

    private static final String SETTINGS = "/api/admin/comment-settings";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private MediaUrls mediaUrls;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TrashOperations trash;

    @Autowired
    private ContentTypes contentTypes;

    /** 콘텐츠 종류({@code ContentType}과 {@code CommentTarget}의 종류). */
    protected abstract String contentType();

    /** 관리자 API의 주소(예: {@code /api/admin/notices}). */
    protected abstract String adminPath();

    /** 견본 글을 이 기능의 등록 요청 모양으로 옮긴다. 기능의 필수 필드는 여기서 채운다. */
    protected abstract Map<String, Object> request(ContentSample sample);

    /** 이 기능의 관리자 메뉴 키. 기본은 콘텐츠 종류와 같은 이름이다. */
    protected String menu() {
        return contentType();
    }

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    // ---- 도우미 ----

    private AdminBrowser editor() {
        return admins.loginWith(menu() + ":VIEW", menu() + ":CREATE", menu() + ":UPDATE", menu() + ":DELETE",
                "comment-settings:VIEW", "comment-settings:UPDATE");
    }

    private static long id(JsonNode post) {
        return post.get("id")
                .asLong();
    }

    private JsonNode create(AdminBrowser browser) {
        return ContractSupport.expect(browser, browser.postJson(adminPath(), ContractSupport.json(request(
                ContentSample.korean()))), 201);
    }

    private JsonNode publish(AdminBrowser browser, JsonNode post) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "PUBLISHED");
        body.put("publishAt", null);
        body.put("version", post.get("version")
                .asLong());
        return ContractSupport.expect(browser, browser.postJson(adminPath() + "/" + id(post) + "/status",
                ContractSupport.json(body)), 200);
    }

    /**
     * 이 기능 전체에 비회원 댓글을 켜고(바로 공개) 필요한 문서를 시행한다. 관리자 화면과 같은 순서다: 설정 목록에서 이 기능의 전체 줄을 찾아 바꾼다.
     */
    private void allowGuests(AdminBrowser browser) {
        JsonNode settings = ContractSupport.expect(browser, browser.get(SETTINGS), 200);
        JsonNode row = null;
        for (JsonNode candidate : settings) {
            if (contentType().equals(candidate.path("type")
                    .asString()) && "*".equals(
                            candidate.path("scope")
                                    .asString())) {
                row = candidate;
            }
        }
        assertThat(row).as("댓글 설정 목록에 이 기능(%s)의 전체 줄이 있어야 합니다", contentType())
                .isNotNull();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", contentType());
        body.put("scope", "*");
        body.put("audience", "GUESTS");
        body.put("memberReview", "IMMEDIATE");
        body.put("guestReview", "IMMEDIATE");
        ContractSupport.expect(browser, browser.putJson(SETTINGS, ContractSupport.json(body)), 200);
        // 처리방침과 이용약관을 시행해야 비회원 댓글을 받는다. 댓글을 켠 뒤에 시행한다: 회원 모듈이 있는 사이트에서 끈 채 시행한 약관과, 모든 사이트에서 끈 채
        // 시행한 처리방침은 비회원 댓글을 다루지 않는다
        admins.enforceRequiredDocuments();
    }

    private int listStatus(long id) {
        return new ContractSupport(admins, auditLog, mediaUrls).visit(COMMENTS + "?type=" + contentType() + "&id="
                + id)
                .getStatus();
    }

    private MockHttpServletResponse writeAsGuest(long id) {
        AdminBrowser visitor = admins.newBrowser()
                .remoteAddress("198.51.100.20");
        MockHttpServletResponse tokenResponse = visitor.get(COMMENTS + "/form-token?type=" + contentType() + "&id="
                + id);
        if (tokenResponse.getStatus() != 200) {
            return tokenResponse;
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", contentType());
        body.put("id", id);
        body.put("nickname", "방문자");
        body.put("password", "계약시험비밀번호입니다1234");
        body.put("body", "계약 시험의 댓글");
        body.put("token", visitor.json(tokenResponse)
                .get("token")
                .asString());
        return visitor.postJson(COMMENTS, ContractSupport.json(body));
    }

    private static int threadCount(String type, long id) {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource())
                .sql("SELECT count(*) FROM kasl.comment_thread WHERE owner_type = :type AND owner_id = :id")
                .param("type", type)
                .param("id", id)
                .query(Integer.class)
                .single();
    }

    // ---- 계약 ----

    @Test
    @DisplayName("댓글 대상의 종류는 콘텐츠 종류(ContentType)와 같고 관리자 댓글 설정에 나온다")
    void target_type_matchesContentTypeAndIsListed() {
        // Given
        AdminBrowser browser = editor();

        // When
        JsonNode settings = ContractSupport.expect(browser, browser.get(SETTINGS), 200);

        // Then
        assertThat(contentTypes.find(contentType())).isPresent();
        assertThat(settings.valueStream()
                .map(row -> row.get("type")
                        .asString())
                .toList()).contains(contentType());
    }

    @Test
    @DisplayName("공개 글의 댓글은 목록과 쓰기가 되고 임시 글은 404다")
    void lookup_publishedAndDraft_onlyPublishedIsOpen() {
        // Given
        AdminBrowser browser = editor();
        allowGuests(browser);
        long draft = id(create(browser));
        long published = id(publish(browser, create(browser)));

        // When
        int draftList = listStatus(draft);
        int draftWrite = writeAsGuest(draft).getStatus();
        int publishedList = listStatus(published);
        int publishedWrite = writeAsGuest(published).getStatus();

        // Then
        assertThat(draftList + " " + draftWrite + " " + publishedList + " " + publishedWrite).isEqualTo(
                "404 404 200 201");
    }

    @Test
    @DisplayName("휴지통으로 간 글의 댓글은 404이고 복구해 다시 공개하면 돌아온다")
    void lookup_trashedThenRestored_returnsAfterPublish() {
        // Given
        AdminBrowser browser = editor();
        allowGuests(browser);
        JsonNode post = publish(browser, create(browser));
        writeAsGuest(id(post));
        browser.delete(adminPath() + "/" + id(post));
        int trashed = listStatus(id(post));
        AdminBrowser superAdmin = admins.loginAsSuperAdmin();
        superAdmin.post("/api/admin/trash/" + contentType() + "/" + id(post) + "/restore");
        JsonNode restored = ContractSupport.expect(browser, browser.get(adminPath() + "/" + id(post)), 200);

        // When
        publish(browser, restored);

        // Then
        assertThat(trashed + " " + listStatus(id(post))).isEqualTo("404 200");
    }

    @Test
    @DisplayName("글을 영구 삭제하면 그 글의 댓글 묶음이 남지 않는다(ContentPurgedEvent)")
    void purge_trashedPost_leavesNoCommentThread() {
        // Given
        AdminBrowser browser = editor();
        allowGuests(browser);
        JsonNode post = publish(browser, create(browser));
        writeAsGuest(id(post));
        int before = threadCount(contentType(), id(post));
        browser.delete(adminPath() + "/" + id(post));

        // When
        trash.purge(contentType(), id(post));

        // Then
        assertThat(before + " " + threadCount(contentType(), id(post))).isEqualTo("1 0");
    }
}
