package dev.isaacwell.kasl.board;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.board.internal.BoardAdminController;
import dev.isaacwell.kasl.board.internal.BoardPostAdminController;
import dev.isaacwell.kasl.board.internal.BoardPublicController;
import dev.isaacwell.kasl.board.testapp.BoardTestApplication;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.publishing.PublicContentSearch;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.web.internal.Sitemap;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 사이트 설정에서 빠진 게시판의 글: 지우지 않고, 방문자에게는 어디로도 보이지 않으며, 관리자가 보고 옮기거나 지울 수 있고, 설정에 다시 적으면 돌아온다.
 */
@KaslIntegrationTest(classes = BoardTestApplication.class)
class BoardClosedTest {

    /** 설정에 없는 주소 이름. */
    private static final String CLOSED = "closed";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private BoardService boards;

    @Autowired
    private PublicContentSearch search;

    @Autowired
    private Sitemap sitemap;

    @Autowired
    private StoredFiles files;

    @Autowired
    private TestFiles testFiles;

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        sitemap.invalidate();
        boards.syncDeclared();
    }

    /** 행사 게시판에 첨부가 있는 공개 글을 하나 만든다. */
    private JsonNode createPublishedPost(String title) {
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        JsonNode board = BoardFixtures.findBoard(BoardFixtures.createSettingsAdmin(admins), "events");
        Map<String, Object> request = BoardFixtures.createPostRequest(BoardFixtures.idOf(board), title);
        request.put("attachmentFileIds", List.of(testFiles.uploadDocumentAs(editor.admin()
                .id())
                .id()));
        return BoardFixtures.createPublishedPost(editor, request);
    }

    /** 행사 게시판을 설정에서 뺀 앱이 시작한 것과 같게 한다. */
    private void closeBoard() {
        BoardFixtures.renameBoardRow("events", CLOSED);
        boards.syncDeclared();
        sitemap.invalidate();
    }

    private int visit(String path) {
        return admins.newBrowser()
                .get(path)
                .getStatus();
    }

    private String visibilityOf(JsonNode post) {
        return files.links(Owner.of(BoardFeature.POST_TYPE, BoardFixtures.idOf(post)))
                .getFirst()
                .file()
                .visibility()
                .name();
    }

    private static Map<String, Object> createMoveRequest(JsonNode post, long boardId) {
        Map<String, Object> request = BoardFixtures.createPostRequest(boardId, post.get("title")
                .asString());
        List<String> attachments = new ArrayList<>();
        for (JsonNode attachment : post.get("attachments")) {
            attachments.add(attachment.get("fileId")
                    .asString());
        }
        request.put("attachmentFileIds", attachments);
        request.put("version", post.get("version")
                .asLong());
        return request;
    }

    @Nested
    @DisplayName("공개 화면 테스트")
    class PublicTest {

        @Test
        @DisplayName("목록·상세의 API와 첫 HTML이 모두 404다")
        void publicPaths_closedBoard_areNotFound() {
            // Given
            long id = BoardFixtures.idOf(createPublishedPost("남은 글"));
            closeBoard();

            // When
            List<Integer> statuses = List.of(visit(BoardPublicController.BOARDS + "/" + CLOSED), visit(
                    BoardPublicController.POSTS + "?board=" + CLOSED), visit(BoardPublicController.POSTS + "/" + id),
                    visit("/boards/" + CLOSED), visit("/boards/" + CLOSED + "/" + id));

            // Then
            assertThat(statuses).containsOnly(404);
        }

        @Test
        @DisplayName("모든 게시판의 목록, sitemap, 공개 검색에 나오지 않는다")
        void publicLists_closedBoard_omitItsPosts() {
            // Given
            createPublishedPost("남은 글");
            closeBoard();
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode items = visitor.json(visitor.get(BoardPublicController.POSTS))
                    .get("items");
            String xml = BoardFixtures.textOf(visitor.get("/sitemap.xml"));
            int hits = search.search(Locale.KOREAN, "남은", 10)
                    .size();

            // Then
            assertThat(List.of(Integer.toString(items.size()), Boolean.toString(xml.contains("/boards/" + CLOSED)),
                    Integer.toString(hits))).containsExactly("0", "false", "0");
        }

        @Test
        @DisplayName("공개 글의 파일이 비공개가 되고, 설정에 다시 적으면 글도 파일도 다시 공개된다")
        void files_closedThenDeclaredAgain_followBoard() {
            // Given
            JsonNode post = createPublishedPost("남은 글");
            String before = visibilityOf(post);
            closeBoard();
            String closed = visibilityOf(post);
            BoardFixtures.renameBoardRow("events", "replaced");
            BoardFixtures.renameBoardRow(CLOSED, "events");

            // When
            boards.syncDeclared();

            // Then
            assertThat(List.of(before, closed, visibilityOf(post), Integer.toString(visit("/boards/events/"
                    + BoardFixtures.idOf(post))))).containsExactly("PUBLIC", "PRIVATE", "PUBLIC", "200");
        }
    }

    @Nested
    @DisplayName("관리자 화면 테스트")
    class AdminTest {

        @Test
        @DisplayName("글이 남은 게시판은 관리자 목록의 끝에 닫힌 것으로 나온다. 휴지통에만 남아도 나온다")
        void list_closedBoardWithTrashedPostOnly_isShownAsClosed() {
            // Given
            JsonNode post = createPublishedPost("휴지통의 글");
            BoardFixtures.createEditor(admins)
                    .delete(BoardPostAdminController.BASE + "/" + BoardFixtures.idOf(post));
            closeBoard();
            AdminBrowser browser = BoardFixtures.createSettingsAdmin(admins);

            // When
            JsonNode list = browser.json(browser.get(BoardAdminController.BASE));

            // Then
            List<String> rows = new ArrayList<>();
            for (JsonNode board : list) {
                rows.add(board.get("slug")
                        .asString() + ":"
                        + board.get("open")
                                .asBoolean());
            }
            assertThat(rows).containsExactly("notice:true", "archive:true", "events:true", CLOSED + ":false");
        }

        @Test
        @DisplayName("글이 하나도 없는 게시판은 관리자 목록에 나오지 않는다")
        void list_closedBoardWithoutPosts_isOmitted() {
            // Given
            closeBoard();
            AdminBrowser browser = BoardFixtures.createSettingsAdmin(admins);

            // When
            JsonNode list = browser.json(browser.get(BoardAdminController.BASE));

            // Then
            assertThat(list.size()).isEqualTo(3);
        }

        @Test
        @DisplayName("닫힌 게시판에는 새 글을 넣을 수 없고 있던 글을 공개할 수 없다(400)")
        void createAndPublish_closedBoard_areRejected() {
            // Given
            AdminBrowser editor = BoardFixtures.createEditor(admins);
            long boardId = BoardFixtures.idOf(BoardFixtures.findBoard(BoardFixtures.createSettingsAdmin(admins),
                    "events"));
            JsonNode draft = BoardFixtures.createPost(editor, BoardFixtures.createPostRequest(boardId, "임시 글"));
            closeBoard();

            // When
            MockHttpServletResponse created = editor.postJson(BoardPostAdminController.BASE,
                    BoardFixtures.json(BoardFixtures.createPostRequest(boardId, "새 글")));
            MockHttpServletResponse published = editor.postJson(BoardPostAdminController.BASE + "/"
                    + BoardFixtures.idOf(draft) + "/status",
                    BoardFixtures.json(Map.of("status", "PUBLISHED", "version",
                            draft.get("version")
                                    .asLong())));

            // Then
            assertThat(List.of(created.getStatus(), published.getStatus())).containsExactly(400, 400);
        }

        @Test
        @DisplayName("있던 글은 그 자리에서 고칠 수 있고, 설정에 있는 게시판으로 옮기면 글과 파일이 다시 공개된다")
        void update_movedToOpenBoard_isPublicAgain() {
            // Given
            AdminBrowser editor = BoardFixtures.createEditor(admins);
            JsonNode post = createPublishedPost("옮길 글");
            closeBoard();
            String path = BoardPostAdminController.BASE + "/" + BoardFixtures.idOf(post);
            MockHttpServletResponse edited = editor.putJson(path, BoardFixtures.json(createMoveRequest(post, post.get(
                    "boardId")
                    .asLong())));
            long noticeId = BoardFixtures.idOf(BoardFixtures.findBoard(BoardFixtures.createSettingsAdmin(admins),
                    "notice"));

            // When
            editor.putJson(path, BoardFixtures.json(createMoveRequest(editor.json(edited), noticeId)));

            // Then
            assertThat(List.of(Integer.toString(edited.getStatus()), visibilityOf(post), Integer.toString(visit(
                    "/boards/notice/" + BoardFixtures.idOf(post))))).containsExactly("200", "PUBLIC", "200");
        }
    }
}
