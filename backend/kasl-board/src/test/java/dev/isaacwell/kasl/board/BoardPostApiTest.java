package dev.isaacwell.kasl.board;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.board.internal.BoardAction;
import dev.isaacwell.kasl.board.internal.BoardPostAdminController;
import dev.isaacwell.kasl.board.internal.BoardPublicController;
import dev.isaacwell.kasl.board.internal.BoardPublicPages;
import dev.isaacwell.kasl.board.testapp.BoardTestApplication;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.ContentSample;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.PublishableContractTest;
import dev.isaacwell.kasl.test.TestFiles;
import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/**
 * 게시글의 API 테스트. 표준 동작(공개 상태에 따른 노출, 파일, 감사 기록, 휴지통, 미리보기, 권한, 첫 HTML, sitemap)은 계약 테스트가 검사한다. 아래에는 게시판 고유의 규칙만 둔다: 상단
 * 고정, 분류, 게시판끼리의 구분, 본문 검색, 첨부.
 *
 * <p>
 * 계약 테스트가 테스트마다 DB를 비우므로 테스트 게시판은 요청을 만들 때 확인해 만든다.
 */
@KaslIntegrationTest(classes = BoardTestApplication.class)
class BoardPostApiTest extends PublishableContractTest {

    private static final String SLUG = "notice";

    private static final String POSTS = BoardPublicController.POSTS;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private BoardService boards;

    private @Nullable AdminBrowser settingsAdmin;

    @BeforeEach
    void createDeclaredBoards() {
        // 앱이 빈 DB로 시작한 것과 같게 설정의 게시판을 만든다(DB를 비우는 것은 계약 테스트가 먼저 한다)
        boards.syncDeclared();
    }

    // ---- 계약 테스트에 알려 주는 값 ----

    @Override
    protected String contentType() {
        return BoardFeature.POST_TYPE;
    }

    @Override
    protected String menu() {
        return BoardFeature.MENU;
    }

    @Override
    protected String adminPath() {
        return BoardPostAdminController.BASE;
    }

    @Override
    protected String publicPath() {
        return POSTS;
    }

    @Override
    protected String pagePath() {
        return BoardPublicPages.listPath(SLUG);
    }

    @Override
    protected Map<String, Object> request(ContentSample sample) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("boardId", boardIdOf(SLUG));
        request.put("title", sample.title());
        request.put("body", sample.body());
        request.put("locale", sample.locale());
        return request;
    }

    @Override
    protected AuditActionType createAction() {
        return BoardAction.POST_CREATE;
    }

    @Override
    protected AuditActionType updateAction() {
        return BoardAction.POST_UPDATE;
    }

    // ---- 팩토리 ----

    private AdminBrowser createSettingsAdmin() {
        AdminBrowser browser = settingsAdmin;
        if (browser == null) {
            browser = BoardFixtures.createSettingsAdmin(admins);
            settingsAdmin = browser;
        }
        return browser;
    }

    /** 설정에 있는 게시판의 id. */
    private long boardIdOf(String slug) {
        return BoardFixtures.idOf(BoardFixtures.findBoard(createSettingsAdmin(), slug));
    }

    private JsonNode setUpBoard(String slug, String... categoryNames) {
        return BoardFixtures.setUpBoard(createSettingsAdmin(), slug, categoryNames);
    }

    private static long categoryIdOf(JsonNode board, int index) {
        return BoardFixtures.idOf(board.get("categories")
                .get(index));
    }

    private JsonNode visitJson(String path) {
        AdminBrowser visitor = admins.newBrowser();
        MockHttpServletResponse response = visitor.get(path);
        assertThat(response.getStatus()).as("공개 API의 상태 코드")
                .isEqualTo(200);
        return visitor.json(response);
    }

    // ---- 상단 고정 ----

    @Test
    @DisplayName("상단 고정한 글은 더 먼저 게시했어도 공개 목록의 맨 앞에 온다")
    void publicList_pinnedPost_comesBeforeNewerPosts() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        long boardId = boardIdOf(SLUG);
        Map<String, Object> pinnedRequest = BoardFixtures.createPostRequest(boardId, "고정한 오래된 글");
        pinnedRequest.put("pinned", true);
        JsonNode pinned = BoardFixtures.createPublishedPost(editor, pinnedRequest);
        clock.advance(Duration.ofMinutes(10));
        JsonNode newer = BoardFixtures.createPublishedPost(editor,
                BoardFixtures.createPostRequest(boardId, "고정하지 않은 새 글"));

        // When
        JsonNode page = visitJson(POSTS + "?board=" + SLUG);

        // Then
        assertThat(BoardFixtures.idsOf(page.get("items"))).containsExactly(BoardFixtures.idOf(pinned),
                BoardFixtures.idOf(newer));
    }

    @Test
    @DisplayName("고정하지 않은 글끼리는 게시 시각의 내림차순이다")
    void publicList_unpinnedPosts_areNewestFirst() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        long boardId = boardIdOf(SLUG);
        JsonNode older = BoardFixtures.createPublishedPost(editor, BoardFixtures.createPostRequest(boardId, "먼저 낸 글"));
        clock.advance(Duration.ofMinutes(10));
        JsonNode newer = BoardFixtures.createPublishedPost(editor, BoardFixtures.createPostRequest(boardId, "나중에 낸 글"));

        // When
        JsonNode page = visitJson(POSTS + "?board=" + SLUG);

        // Then
        assertThat(BoardFixtures.idsOf(page.get("items"))).containsExactly(BoardFixtures.idOf(newer),
                BoardFixtures.idOf(older));
    }

    // ---- 게시판, 분류 ----

    @Test
    @DisplayName("공개 목록은 고른 게시판의 글만 준다(다른 게시판의 글이 섞이지 않는다)")
    void publicList_boardFilter_excludesOtherBoards() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        JsonNode inNotice = BoardFixtures.createPublishedPost(editor,
                BoardFixtures.createPostRequest(boardIdOf(SLUG), "공지 게시판의 글"));
        BoardFixtures.createPublishedPost(editor,
                BoardFixtures.createPostRequest(boardIdOf("archive"), "자료실의 글"));

        // When
        JsonNode page = visitJson(POSTS + "?board=" + SLUG);

        // Then
        assertThat(BoardFixtures.idsOf(page.get("items"))).containsExactly(BoardFixtures.idOf(inNotice));
    }

    @Test
    @DisplayName("게시판을 고르지 않으면 모든 게시판의 공개 글이 나온다")
    void publicList_withoutBoard_returnsPostsOfAllBoards() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        JsonNode inNotice = BoardFixtures.createPublishedPost(editor,
                BoardFixtures.createPostRequest(boardIdOf(SLUG), "공지 게시판의 글"));
        JsonNode inArchive = BoardFixtures.createPublishedPost(editor,
                BoardFixtures.createPostRequest(boardIdOf("archive"), "자료실의 글"));

        // When
        JsonNode page = visitJson(POSTS);

        // Then
        assertThat(BoardFixtures.idsOf(page.get("items"))).containsExactlyInAnyOrder(BoardFixtures.idOf(inNotice),
                BoardFixtures.idOf(inArchive));
    }

    @Test
    @DisplayName("없는 게시판의 공개 목록은 404다")
    void publicList_unknownBoard_isNotFound() {
        // Given
        AdminBrowser visitor = admins.newBrowser();

        // When
        MockHttpServletResponse response = visitor.get(POSTS + "?board=no-such-board");

        // Then
        assertThat(response.getStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("분류를 고르면 그 분류의 글만 나온다")
    void publicList_categoryFilter_returnsOnlyThatCategory() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        JsonNode board = setUpBoard("events", "행사", "모집");
        Map<String, Object> eventRequest = BoardFixtures.createPostRequest(BoardFixtures.idOf(board), "행사 분류의 글");
        eventRequest.put("categoryId", categoryIdOf(board, 0));
        JsonNode event = BoardFixtures.createPublishedPost(editor, eventRequest);
        Map<String, Object> recruitRequest = BoardFixtures.createPostRequest(BoardFixtures.idOf(board), "모집 분류의 글");
        recruitRequest.put("categoryId", categoryIdOf(board, 1));
        BoardFixtures.createPublishedPost(editor, recruitRequest);

        // When
        JsonNode page = visitJson(POSTS + "?board=events&category=" + categoryIdOf(board, 0));

        // Then
        assertThat(BoardFixtures.idsOf(page.get("items"))).containsExactly(BoardFixtures.idOf(event));
    }

    @Test
    @DisplayName("공개 목록의 줄에는 게시판의 주소 이름과 분류가 있다")
    void publicList_postWithCategory_carriesBoardSlugAndCategory() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        JsonNode board = setUpBoard("events", "행사");
        Map<String, Object> request = BoardFixtures.createPostRequest(BoardFixtures.idOf(board), "행사 분류의 글");
        request.put("categoryId", categoryIdOf(board, 0));
        BoardFixtures.createPublishedPost(editor, request);

        // When
        JsonNode item = visitJson(POSTS + "?board=events").get("items")
                .get(0);

        // Then
        assertThat(List.of(item.get("boardSlug")
                .asString(),
                item.at("/category/name")
                        .asString()))
                .containsExactly("events", "행사");
    }

    @Test
    @DisplayName("분류가 없는 글의 분류는 생략되지 않고 null이다")
    void publicDetail_postWithoutCategory_hasNullCategory() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        JsonNode post = BoardFixtures.createPublishedPost(editor,
                BoardFixtures.createPostRequest(boardIdOf(SLUG), "분류 없는 글"));

        // When
        JsonNode detail = visitJson(POSTS + "/" + BoardFixtures.idOf(post));

        // Then
        assertThat(List.of(detail.has("category"), detail.get("category")
                .isNull())).containsExactly(true, true);
    }

    @Test
    @DisplayName("공개 상세에는 게시판의 주소 이름과 이름이 있다")
    void publicDetail_post_carriesBoard() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        JsonNode post = BoardFixtures.createPublishedPost(editor,
                BoardFixtures.createPostRequest(boardIdOf(SLUG), "게시판 정보가 실리는 글"));

        // When
        JsonNode detail = visitJson(POSTS + "/" + BoardFixtures.idOf(post));

        // Then
        assertThat(List.of(detail.at("/board/slug")
                .asString(),
                detail.at("/board/name")
                        .asString()))
                .containsExactly(SLUG, "공지사항");
    }

    @Test
    @DisplayName("다른 게시판의 분류를 지정하면 400이고 오류의 필드는 categoryId다")
    void create_categoryOfOtherBoard_isBadRequest() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        JsonNode other = setUpBoard("events", "행사");
        Map<String, Object> request = BoardFixtures.createPostRequest(boardIdOf(SLUG), "분류가 틀린 글");
        request.put("categoryId", categoryIdOf(other, 0));

        // When
        MockHttpServletResponse response = editor.postJson(BoardPostAdminController.BASE,
                BoardFixtures.json(request));

        // Then
        assertThat(List.of(Integer.toString(response.getStatus()), editor.json(response)
                .at("/errors/0/field")
                .asString())).containsExactly("400", "categoryId");
    }

    @Test
    @DisplayName("없는 게시판에 글을 쓰면 400이고 오류의 필드는 boardId다")
    void create_unknownBoard_isBadRequest() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        Map<String, Object> request = BoardFixtures.createPostRequest(999_999L, "게시판이 없는 글");

        // When
        MockHttpServletResponse response = editor.postJson(BoardPostAdminController.BASE,
                BoardFixtures.json(request));

        // Then
        assertThat(List.of(Integer.toString(response.getStatus()), editor.json(response)
                .at("/errors/0/field")
                .asString())).containsExactly("400", "boardId");
    }

    @Test
    @DisplayName("수정 요청의 게시판이 다르면 글이 그 게시판으로 옮겨진다")
    void update_otherBoard_movesPost() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        JsonNode post = BoardFixtures.createPublishedPost(editor,
                BoardFixtures.createPostRequest(boardIdOf(SLUG), "옮길 글"));
        Map<String, Object> request = BoardFixtures.createPostRequest(boardIdOf("archive"), "옮길 글");
        request.put("version", post.get("version")
                .asLong());

        // When
        editor.putJson(BoardPostAdminController.BASE + "/" + BoardFixtures.idOf(post), BoardFixtures.json(request));

        // Then
        assertThat(List.of(BoardFixtures.idsOf(visitJson(POSTS + "?board=" + SLUG).get("items")),
                BoardFixtures.idsOf(visitJson(POSTS + "?board=archive").get("items"))))
                .containsExactly(List.of(), List.of(BoardFixtures.idOf(post)));
    }

    @Test
    @DisplayName("관리자 목록은 boardId로 그 게시판의 글만 거른다(임시 글 포함)")
    void adminList_boardIdFilter_returnsOnlyThatBoard() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        long noticeId = boardIdOf(SLUG);
        JsonNode draft = BoardFixtures.createPost(editor, BoardFixtures.createPostRequest(noticeId, "공지의 임시 글"));
        BoardFixtures.createPost(editor, BoardFixtures.createPostRequest(boardIdOf("archive"), "자료실의 임시 글"));

        // When
        JsonNode page = editor.json(editor.get(BoardPostAdminController.BASE + "?boardId=" + noticeId));

        // Then
        assertThat(BoardFixtures.idsOf(page.get("items"))).containsExactly(BoardFixtures.idOf(draft));
    }

    @Test
    @DisplayName("관리자 목록은 locale로 그 언어의 글만 거른다")
    void adminList_localeFilter_returnsOnlyThatLocale() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        long noticeId = boardIdOf(SLUG);
        BoardFixtures.createPost(editor, BoardFixtures.createPostRequest(noticeId, "한국어 임시 글"));
        Map<String, Object> english = BoardFixtures.createPostRequest(noticeId, "English draft");
        english.put("locale", "en");
        JsonNode draft = BoardFixtures.createPost(editor, english);

        // When
        JsonNode page = editor.json(editor.get(BoardPostAdminController.BASE + "?boardId=" + noticeId
                + "&locale=en"));

        // Then
        assertThat(BoardFixtures.idsOf(page.get("items"))).containsExactly(BoardFixtures.idOf(draft));
    }

    // ---- 검색 ----

    @Test
    @DisplayName("공개 목록의 검색어에 U+0000이 있으면 DB 오류(500)가 아니라 400이다")
    void publicList_searchWithNul_badRequest() {
        // Given
        AdminBrowser visitor = admins.newBrowser();

        // When
        MockHttpServletResponse response = visitor
                .perform(MockMvcRequestBuilders.get(URI.create(POSTS + "?board=" + SLUG + "&q=%00")));

        // Then
        assertThat(response.getStatus()).isEqualTo(400);
    }

    @Test
    @DisplayName("공개 목록의 검색은 본문의 글자도 찾는다")
    void publicList_searchByBodyText_findsPost() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        Map<String, Object> request = BoardFixtures.createPostRequest(boardIdOf(SLUG), "제목에는 없는 낱말");
        request.put("body", Map.of("html", "<p>올해 <strong>장학금</strong> 신청을 받습니다.</p>", "images", List.of()));
        JsonNode post = BoardFixtures.createPublishedPost(editor, request);

        // When
        JsonNode page = visitJson(POSTS + "?board=" + SLUG + "&q=장학금");

        // Then
        assertThat(BoardFixtures.idsOf(page.get("items"))).containsExactly(BoardFixtures.idOf(post));
    }

    @ParameterizedTest
    @ValueSource(strings = {"R%26D", "%EC%97%B0%EA%B5%AC%20%EC%A7%80%EC%9B%90", "3%3C5", "%26lt;"})
    @DisplayName("공개 목록의 검색은 본문의 &, <, 줄바꿈 없는 공백이 든 말도 찾는다")
    void publicList_searchByEscapedText_findsPost(String query) {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        Map<String, Object> request = BoardFixtures.createPostRequest(boardIdOf(SLUG), "제목에는 없는 낱말");
        request.put("body", Map.of("html", "<p>R&amp;D 연구&nbsp;지원, 3&lt;5, 글자 &amp;lt;</p>", "images", List.of()));
        JsonNode post = BoardFixtures.createPublishedPost(editor, request);

        // When
        AdminBrowser visitor = admins.newBrowser();
        JsonNode page = visitor.json(visitor
                .perform(MockMvcRequestBuilders.get(URI.create(POSTS + "?board=" + SLUG + "&q=" + query))));

        // Then
        assertThat(BoardFixtures.idsOf(page.get("items"))).containsExactly(BoardFixtures.idOf(post));
    }

    @Test
    @DisplayName("공개 목록의 검색어 nbsp는 본문의 줄바꿈 없는 공백에 걸리지 않는다")
    void publicList_searchByEntityName_doesNotMatch() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        Map<String, Object> request = BoardFixtures.createPostRequest(boardIdOf(SLUG), "공백이 있는 글");
        request.put("body", Map.of("html", "<p>연구&nbsp;지원</p>", "images", List.of()));
        BoardFixtures.createPublishedPost(editor, request);

        // When
        JsonNode page = visitJson(POSTS + "?board=" + SLUG + "&q=nbsp");

        // Then
        assertThat(page.get("items")).isEmpty();
    }

    @Test
    @DisplayName("공개 목록의 검색은 본문의 태그 이름을 글자로 보지 않는다")
    void publicList_searchByTagName_doesNotMatchMarkup() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        Map<String, Object> request = BoardFixtures.createPostRequest(boardIdOf(SLUG), "굵은 글씨가 있는 글");
        request.put("body", Map.of("html", "<p>올해 <strong>장학금</strong> 신청을 받습니다.</p>", "images", List.of()));
        BoardFixtures.createPublishedPost(editor, request);

        // When
        JsonNode page = visitJson(POSTS + "?board=" + SLUG + "&q=strong");

        // Then
        assertThat(page.get("items")).isEmpty();
    }

    @Test
    @DisplayName("본문 검색은 공개 글만 찾는다(임시·예약·숨김·휴지통·다른 언어·설정에 없는 게시판의 글은 나오지 않는다)")
    void publicList_searchByBodyText_findsOnlyOpenPosts() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        Map<String, Object> request = BoardFixtures.createPostRequest(boardIdOf(SLUG), "공개 글");
        request.put("body", Map.of("html", "<p>장학금 안내</p>", "images", List.of()));
        JsonNode open = BoardFixtures.createPublishedPost(editor, request);
        int copies = JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource())
                .sql("""
                        WITH closed AS (
                            INSERT INTO kasl.board (created_at, updated_at, version, slug, description)
                            VALUES (now(), now(), 0, 'not-declared', '') RETURNING id
                        )
                        INSERT INTO kasl.board_post (created_at, updated_at, version, status, published_at, scheduled_at,
                                                     locale, deleted_at, board_id, title, body, html_sanitizer_version,
                                                     pinned)
                        SELECT p.created_at, p.updated_at, 0, c.status, p.published_at,
                               CASE WHEN c.status = 'SCHEDULED' THEN now() + interval '1 day' END, c.locale,
                               CASE WHEN c.trashed THEN now() END,
                               CASE WHEN c.declared THEN p.board_id ELSE closed.id END, p.title, p.body,
                               p.html_sanitizer_version, false
                          FROM kasl.board_post p, closed,
                               (VALUES ('DRAFT', 'ko', false, true), ('SCHEDULED', 'ko', false, true),
                                       ('HIDDEN', 'ko', false, true), ('PUBLISHED', 'ko', true, true),
                                       ('PUBLISHED', 'en', false, true), ('PUBLISHED', 'ko', false, false))
                                   AS c(status, locale, trashed, declared)
                         WHERE p.id = :id
                        """)
                .param("id", BoardFixtures.idOf(open))
                .update();
        assertThat(copies).isEqualTo(6);

        // When
        JsonNode inBoard = visitJson(POSTS + "?board=" + SLUG + "&q=장학금");
        JsonNode inAll = visitJson(POSTS + "?q=장학금");

        // Then
        assertThat(BoardFixtures.idsOf(inBoard.get("items"))).containsExactly(BoardFixtures.idOf(open));
        assertThat(BoardFixtures.idsOf(inAll.get("items"))).containsExactly(BoardFixtures.idOf(open));
    }

    // ---- 첨부 ----

    @Test
    @DisplayName("공개한 글의 첨부 문서는 공개 상세에 이름과 주소로 나온다")
    void publicDetail_postWithAttachment_listsDocument() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        StoredFile file = testFiles.uploadDocumentAs(editor.admin()
                .id());
        Map<String, Object> request = BoardFixtures.createPostRequest(boardIdOf(SLUG), "첨부가 있는 글");
        request.put("attachmentFileIds", List.of(file.id()));
        JsonNode post = BoardFixtures.createPublishedPost(editor, request);

        // When
        JsonNode attachments = visitJson(POSTS + "/" + BoardFixtures.idOf(post)).get("attachments");

        // Then
        assertThat(List.of(Integer.toString(attachments.size()), attachments.at("/0/name")
                .asString(),
                Boolean.toString(attachments.at("/0/url")
                        .asString()
                        .isEmpty())))
                .containsExactly("1", file.originalName(), "false");
    }

    @Test
    @DisplayName("다른 관리자가 첨부만 고친 글을 옛 버전으로 저장하면 409다")
    void update_attachmentChangedByOther_isConflict() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        StoredFile file = testFiles.uploadDocumentAs(editor.admin()
                .id());
        Map<String, Object> request = BoardFixtures.createPostRequest(boardIdOf(SLUG), "첨부를 더할 글");
        JsonNode post = editor.json(editor.postJson(BoardPostAdminController.BASE, BoardFixtures.json(request)));
        String path = BoardPostAdminController.BASE + "/" + BoardFixtures.idOf(post);
        request.put("version", post.get("version")
                .asLong());
        Map<String, Object> attached = new LinkedHashMap<>(request);
        attached.put("attachmentFileIds", List.of(file.id()));
        int first = editor.putJson(path, BoardFixtures.json(attached))
                .getStatus();
        request.put("title", "늦게 고친 제목");

        // When
        int second = editor.putJson(path, BoardFixtures.json(request))
                .getStatus();

        // Then
        assertThat(List.of(first, second)).containsExactly(200, 409);
    }

    @Test
    @DisplayName("다른 관리자가 올린 임시 파일은 첨부로 붙일 수 없다(400)")
    void create_attachmentUploadedByOtherAdmin_isRejected() {
        // Given
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        AdminBrowser other = BoardFixtures.createEditor(admins);
        StoredFile file = testFiles.uploadDocumentAs(other.admin()
                .id());
        Map<String, Object> request = BoardFixtures.createPostRequest(boardIdOf(SLUG), "남의 파일을 붙이는 글");
        request.put("attachmentFileIds", List.of(file.id()));

        // When
        MockHttpServletResponse response = editor.postJson(BoardPostAdminController.BASE,
                BoardFixtures.json(request));

        // Then
        assertThat(response.getStatus()).isEqualTo(400);
    }

    // ---- 권한 ----

    @Test
    @DisplayName("게시판 설정 권한만 가진 관리자는 글을 쓸 수 없다(403)")
    void create_withSettingsPermissionOnly_isForbidden() {
        // Given
        long boardId = boardIdOf(SLUG);
        AdminBrowser settingsOnly = BoardFixtures.createSettingsAdmin(admins);

        // When
        MockHttpServletResponse response = settingsOnly.postJson(BoardPostAdminController.BASE,
                BoardFixtures.json(BoardFixtures.createPostRequest(boardId, "권한 없이 쓰는 글")));

        // Then
        assertThat(response.getStatus()).isEqualTo(403);
    }

    // ---- 글을 쓰는 화면의 게시판 목록 ----

    @Test
    @DisplayName("글의 조회 권한만 가진 관리자도 글을 쓸 게시판과 분류의 목록을 받는다")
    void boards_withPostViewPermissionOnly_listsBoardsWithCategories() {
        // Given
        JsonNode board = setUpBoard("events", "행사", "모집");
        AdminBrowser viewer = admins.loginWith("board:VIEW");

        // When
        MockHttpServletResponse response = viewer.get(BoardPostAdminController.BASE + "/boards");

        // Then
        JsonNode found = viewer.json(response)
                .get(2);
        assertThat(List.of(Integer.toString(response.getStatus()), found.get("id")
                .asString(),
                found.get("slug")
                        .asString(),
                found.at("/categories/0/id")
                        .asString() + ":"
                        + found.at("/categories/0/name")
                                .asString()))
                .containsExactly("200", Long.toString(BoardFixtures.idOf(board)), "events",
                        board.at("/categories/0/id")
                                .asString() + ":행사");
    }

    @Test
    @DisplayName("게시판 설정 권한만 가진 관리자는 글을 쓰는 화면의 게시판 목록을 받지 못한다(403)")
    void boards_withSettingsPermissionOnly_isForbidden() {
        // Given
        AdminBrowser settingsOnly = BoardFixtures.createSettingsAdmin(admins);

        // When
        MockHttpServletResponse response = settingsOnly.get(BoardPostAdminController.BASE + "/boards");

        // Then
        assertThat(response.getStatus()).isEqualTo(403);
    }
}
