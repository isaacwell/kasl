package dev.isaacwell.kasl.board;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.board.internal.BoardAction;
import dev.isaacwell.kasl.board.internal.BoardAdminController;
import dev.isaacwell.kasl.board.internal.BoardPostAdminController;
import dev.isaacwell.kasl.board.internal.BoardPublicController;
import dev.isaacwell.kasl.board.testapp.BoardTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 게시판의 API 테스트: 설명과 분류 목록 맞추기, 게시판을 추가·삭제하는 API가 없음, 목록, 권한.
 */
@KaslIntegrationTest(classes = BoardTestApplication.class)
class BoardApiTest {

    private static final String BASE = BoardAdminController.BASE;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private BoardService boards;

    @BeforeEach
    void resetSharedTestState() {
        // 테스트마다 빈 DB에서 시작한다(다른 테스트의 게시판과 글이 결과를 흔들지 않게).
        KaslPostgres.shared()
                .database()
                .truncateAll();
        // 앱이 빈 DB로 시작한 것과 같게 설정의 게시판을 만든다
        boards.syncDeclared();
        clock.reset();
    }

    private AdminBrowser createSettingsAdmin() {
        return BoardFixtures.createSettingsAdmin(admins);
    }

    private static List<String> categoryNamesOf(JsonNode board) {
        List<String> names = new ArrayList<>();
        for (JsonNode category : board.get("categories")) {
            names.add(category.get("name")
                    .asString());
        }
        return names;
    }

    private static long categoryIdOf(JsonNode board, int index) {
        return BoardFixtures.idOf(board.get("categories")
                .get(index));
    }

    /** 그 게시판을 고치는 요청: 분류 목록만 바꿔 보낸다. */
    private static Map<String, Object> createUpdateRequest(JsonNode board, List<Map<String, Object>> categories) {
        Map<String, Object> request = BoardFixtures.createBoardRequest(board);
        request.put("categories", categories);
        return request;
    }

    /** 지우는 분류의 글을 이동할 곳. {@code moveTo}가 {@code null}이면 분류 없음이다. */
    private static Map<String, Object> createRemoval(long id, @Nullable Long moveTo) {
        Map<String, Object> removal = new LinkedHashMap<>();
        removal.put("id", id);
        removal.put("moveTo", moveTo);
        return removal;
    }

    private static String fieldOf(AdminBrowser browser, MockHttpServletResponse response) {
        return browser.json(response)
                .at("/errors/0/field")
                .asString();
    }

    @Nested
    @DisplayName("add·delete 테스트")
    class AddOrDeleteTest {

        @Test
        @DisplayName("게시판을 추가하는 API는 없다: 권한이 있어도 405다")
        void post_boards_isNotAllowed() {
            // Given
            AdminBrowser browser = createSettingsAdmin();

            // When
            MockHttpServletResponse response = browser.postJson(BASE, BoardFixtures.json(Map.of("slug", "free")));

            // Then
            assertThat(response.getStatus()).isEqualTo(405);
        }

        @Test
        @DisplayName("게시판을 삭제하는 API는 없다: 글이 없는 게시판이라도 405다")
        void delete_board_isNotAllowed() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            JsonNode board = BoardFixtures.findBoard(browser, "events");

            // When
            MockHttpServletResponse response = browser.delete(BASE + "/" + BoardFixtures.idOf(board));

            // Then
            assertThat(response.getStatus()).isEqualTo(405);
        }

        @Test
        @DisplayName("수정 요청에 주소와 이름을 넣어도 바뀌지 않는다: 설정의 값이다")
        void update_withSlugAndName_keepsDeclaredValues() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            JsonNode board = BoardFixtures.findBoard(browser, "notice");
            Map<String, Object> request = BoardFixtures.createBoardRequest(board);
            request.put("slug", "news");
            request.put("name", "소식");

            // When
            browser.putJson(BASE + "/" + BoardFixtures.idOf(board), BoardFixtures.json(request));

            // Then
            JsonNode after = browser.json(browser.get(BASE + "/" + BoardFixtures.idOf(board)));
            assertThat(List.of(after.get("slug")
                    .asString(),
                    after.get("name")
                            .asString()))
                    .containsExactly("notice", "공지사항");
        }
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateTest {

        @Test
        @DisplayName("분류 목록을 통째로 맞춘다: 이름을 바꾸고, 없는 것은 지우고, 새 것은 더하고, 순서는 목록의 순서다")
        void update_categories_areSyncedToRequest() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            JsonNode board = BoardFixtures.setUpBoard(browser, "notice", "일반", "행사", "채용");
            List<Map<String, Object>> categories = List.of(BoardFixtures.createCategoryRequest(null, "새 분류"),
                    BoardFixtures.createCategoryRequest(categoryIdOf(board, 2), "채용 공고"),
                    BoardFixtures.createCategoryRequest(categoryIdOf(board, 0), "일반"));

            // When
            MockHttpServletResponse response = browser.putJson(BASE + "/" + BoardFixtures.idOf(board),
                    BoardFixtures.json(createUpdateRequest(board, categories)));

            // Then
            JsonNode updated = browser.json(response);
            assertThat(List.of(String.join(",", categoryNamesOf(updated)),
                    Boolean.toString(categoryIdOf(updated, 1) == categoryIdOf(board, 2))))
                    .containsExactly("새 분류,채용 공고,일반", "true");
        }

        @Test
        @DisplayName("같은 이름의 분류를 두 번 보내면 400이다")
        void update_duplicateCategoryNames_isBadRequest() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            JsonNode board = BoardFixtures.findBoard(browser, "notice");

            // When
            MockHttpServletResponse response = browser.putJson(BASE + "/" + BoardFixtures.idOf(board),
                    BoardFixtures.json(BoardFixtures.createBoardRequest(board, "행사", "행사")));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), fieldOf(browser, response)))
                    .containsExactly("400", "categories[1].name");
        }

        @Test
        @DisplayName("대소문자·앞뒤 공백만 다른 분류 이름도 겹친 것으로 보고 400이다")
        void update_duplicateCategoryNamesIgnoringCaseAndSpaces_isBadRequest() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            JsonNode board = BoardFixtures.findBoard(browser, "notice");

            // When
            MockHttpServletResponse response = browser.putJson(BASE + "/" + BoardFixtures.idOf(board),
                    BoardFixtures.json(BoardFixtures.createBoardRequest(board, "News", " news ")));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), fieldOf(browser, response)))
                    .containsExactly("400", "categories[1].name");
        }

        @Test
        @DisplayName("게시판 수정은 감사 로그에 남는다")
        void update_board_isAudited() {
            // Given
            AdminBrowser browser = createSettingsAdmin();

            // When
            JsonNode board = BoardFixtures.setUpBoard(browser, "notice", "일반");

            // Then
            assertThat(auditLog.count(AuditLogQuery.builder()
                    .action(BoardAction.BOARD_UPDATE)
                    .target(BoardFeature.BOARD_TYPE, BoardFixtures.idOf(board))
                    .build())).isEqualTo(1);
        }

        @Test
        @DisplayName("분류만 바꿔도 게시판의 버전이 오른다")
        void update_categoriesOnly_incrementsVersion() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            JsonNode board = BoardFixtures.setUpBoard(browser, "notice", "일반");
            List<Map<String, Object>> categories = List
                    .of(BoardFixtures.createCategoryRequest(categoryIdOf(board, 0), "바꾼 이름"));

            // When
            JsonNode updated = browser.json(browser.putJson(BASE + "/" + BoardFixtures.idOf(board),
                    BoardFixtures.json(createUpdateRequest(board, categories))));

            // Then
            assertThat(updated.get("version")
                    .asLong()).isGreaterThan(board.get("version")
                            .asLong());
        }

        @Test
        @DisplayName("응답의 버전은 저장된 버전과 같아서 그 버전으로 바로 다시 고칠 수 있다")
        void update_withVersionFromPreviousResponse_succeeds() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            JsonNode board = BoardFixtures.setUpBoard(browser, "notice", "일반");
            String path = BASE + "/" + BoardFixtures.idOf(board);
            JsonNode first = browser.json(browser.putJson(path, BoardFixtures.json(createUpdateRequest(board,
                    List.of(BoardFixtures.createCategoryRequest(categoryIdOf(board, 0), "첫 수정"))))));

            // When
            MockHttpServletResponse response = browser.putJson(path, BoardFixtures.json(createUpdateRequest(first,
                    List.of(BoardFixtures.createCategoryRequest(categoryIdOf(first, 0), "둘째 수정")))));

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("다른 사람이 먼저 분류를 고친 게시판을 옛 버전으로 저장하면 409다")
        void update_staleVersionAfterCategoryChange_isConflict() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            JsonNode board = BoardFixtures.setUpBoard(browser, "notice", "일반");
            String path = BASE + "/" + BoardFixtures.idOf(board);
            browser.putJson(path, BoardFixtures.json(createUpdateRequest(board,
                    List.of(BoardFixtures.createCategoryRequest(categoryIdOf(board, 0), "먼저 고친 이름")))));

            // When
            MockHttpServletResponse response = browser.putJson(path, BoardFixtures.json(createUpdateRequest(board,
                    List.of(BoardFixtures.createCategoryRequest(categoryIdOf(board, 0), "늦게 고친 이름")))));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .get("code")
                    .asString())).containsExactly("409", "conflict");
        }

        @Test
        @DisplayName("분류 목록을 보내지 않으면 분류는 그대로다")
        void update_withoutCategories_keepsCategories() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            JsonNode board = BoardFixtures.setUpBoard(browser, "notice", "일반", "행사");
            Map<String, Object> request = BoardFixtures.createBoardRequest(board);
            request.put("description", "새 설명");
            request.remove("categories");

            // When
            JsonNode updated = browser
                    .json(browser.putJson(BASE + "/" + BoardFixtures.idOf(board), BoardFixtures.json(request)));

            // Then
            assertThat(List.of(updated.get("description")
                    .asString(), String.join(",", categoryNamesOf(updated)))).containsExactly("새 설명", "일반,행사");
        }

        @Test
        @DisplayName("분류를 지우며 옮길 곳을 분류 없음으로 고르면 그 분류의 글은 분류 없음이 된다")
        void update_removedCategoryMovedToNone_clearsCategoryOfItsPosts() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            AdminBrowser editor = BoardFixtures.createEditor(admins);
            JsonNode board = BoardFixtures.setUpBoard(browser, "notice", "행사");
            Map<String, Object> postRequest = BoardFixtures.createPostRequest(BoardFixtures.idOf(board), "행사 분류의 글");
            postRequest.put("categoryId", categoryIdOf(board, 0));
            JsonNode post = BoardFixtures.createPost(editor, postRequest);
            Map<String, Object> request = createUpdateRequest(board, List.of());
            request.put("categoryRemovals", List.of(createRemoval(categoryIdOf(board, 0), null)));

            // When
            browser.putJson(BASE + "/" + BoardFixtures.idOf(board), BoardFixtures.json(request));

            // Then
            JsonNode detail = editor.json(editor.get(BoardPostAdminController.BASE + "/" + BoardFixtures.idOf(post)));
            assertThat(detail.get("categoryId")
                    .isNull()).isTrue();
        }

        @Test
        @DisplayName("분류를 지우며 옮길 곳으로 남는 분류를 고르면 그 분류의 글이 그 분류로 옮겨진다")
        void update_removedCategoryMovedToOther_movesItsPosts() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            AdminBrowser editor = BoardFixtures.createEditor(admins);
            JsonNode board = BoardFixtures.setUpBoard(browser, "notice", "행사", "안내");
            Map<String, Object> postRequest = BoardFixtures.createPostRequest(BoardFixtures.idOf(board), "행사 분류의 글");
            postRequest.put("categoryId", categoryIdOf(board, 0));
            JsonNode post = BoardFixtures.createPost(editor, postRequest);
            long kept = categoryIdOf(board, 1);
            Map<String, Object> request = createUpdateRequest(board, List.of(BoardFixtures.createCategoryRequest(kept,
                    "안내")));
            request.put("categoryRemovals", List.of(createRemoval(categoryIdOf(board, 0), kept)));

            // When
            browser.putJson(BASE + "/" + BoardFixtures.idOf(board), BoardFixtures.json(request));

            // Then
            JsonNode detail = editor.json(editor.get(BoardPostAdminController.BASE + "/" + BoardFixtures.idOf(post)));
            assertThat(detail.get("categoryId")
                    .asLong()).isEqualTo(kept);
        }

        @Test
        @DisplayName("글이 있는 분류를 옮길 곳 없이 지우면 400이고 분류와 글은 그대로다")
        void update_removedCategoryWithPostsWithoutMove_isBadRequest() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            AdminBrowser editor = BoardFixtures.createEditor(admins);
            JsonNode board = BoardFixtures.setUpBoard(browser, "notice", "행사");
            Map<String, Object> postRequest = BoardFixtures.createPostRequest(BoardFixtures.idOf(board), "행사 분류의 글");
            postRequest.put("categoryId", categoryIdOf(board, 0));
            BoardFixtures.createPost(editor, postRequest);

            // When
            MockHttpServletResponse response = browser.putJson(BASE + "/" + BoardFixtures.idOf(board),
                    BoardFixtures.json(createUpdateRequest(board, List.of())));

            // Then
            JsonNode after = browser.json(browser.get(BASE + "/" + BoardFixtures.idOf(board)));
            assertThat(List.of(Integer.toString(response.getStatus()), fieldOf(browser, response), String.join(",",
                    categoryNamesOf(after)))).containsExactly("400", "categoryRemovals", "행사");
        }

        @Test
        @DisplayName("글이 없는 분류는 옮길 곳 없이 지울 수 있다")
        void update_removedEmptyCategoryWithoutMove_isRemoved() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            JsonNode board = BoardFixtures.setUpBoard(browser, "notice", "행사");

            // When
            JsonNode updated = browser.json(browser.putJson(BASE + "/" + BoardFixtures.idOf(board), BoardFixtures
                    .json(createUpdateRequest(board, List.of()))));

            // Then
            assertThat(updated.get("categories")
                    .size()).isZero();
        }

        @Test
        @DisplayName("옮길 곳으로 함께 지우는 분류를 고르면 400이고 오류의 필드는 moveTo다")
        void update_moveToRemovedCategory_isBadRequest() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            JsonNode board = BoardFixtures.setUpBoard(browser, "notice", "행사", "안내");
            Map<String, Object> request = createUpdateRequest(board, List.of());
            request.put("categoryRemovals", List.of(createRemoval(categoryIdOf(board, 0), categoryIdOf(board, 1))));

            // When
            MockHttpServletResponse response = browser.putJson(BASE + "/" + BoardFixtures.idOf(board),
                    BoardFixtures.json(request));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), fieldOf(browser, response)))
                    .containsExactly("400", "categoryRemovals[0].moveTo");
        }

        @Test
        @DisplayName("다른 언어의 설명과 분류 이름을 저장하고 관리자 상세에서 그대로 읽는다")
        void update_otherLocaleValues_areStored() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            JsonNode board = BoardFixtures.setUpBoard(browser, "notice", "행사");
            Map<String, Object> category = BoardFixtures.createCategoryRequest(categoryIdOf(board, 0), "행사");
            category.put("names", Map.of("en", " Events "));
            Map<String, Object> request = createUpdateRequest(board, List.of(category));
            request.put("descriptions", Map.of("en", " News from the center. "));

            // When
            browser.putJson(BASE + "/" + BoardFixtures.idOf(board), BoardFixtures.json(request));

            // Then
            JsonNode after = browser.json(browser.get(BASE + "/" + BoardFixtures.idOf(board)));
            assertThat(List.of(after.at("/descriptions/en")
                    .asString(),
                    after.at("/categories/0/names/en")
                            .asString()))
                    .containsExactly("News from the center.", "Events");
        }

        @Test
        @DisplayName("기본 언어가 아니거나 켜지 않은 언어의 값을 보내면 400이다")
        void update_descriptionForDefaultLocale_isBadRequest() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            JsonNode board = BoardFixtures.setUpBoard(browser, "notice");
            Map<String, Object> request = createUpdateRequest(board, List.of());
            request.put("descriptions", Map.of("ko", "공지"));

            // When
            MockHttpServletResponse response = browser.putJson(BASE + "/" + BoardFixtures.idOf(board),
                    BoardFixtures.json(request));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), fieldOf(browser, response)))
                    .containsExactly("400", "descriptions");
        }

        @Test
        @DisplayName("같은 언어 안에서 대소문자·앞뒤 공백만 다른 분류 이름은 겹친 것으로 보고 400이다")
        void update_duplicateOtherLocaleNamesIgnoringCase_isBadRequest() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            JsonNode board = BoardFixtures.setUpBoard(browser, "notice");
            Map<String, Object> first = BoardFixtures.createCategoryRequest(null, "행사");
            first.put("names", Map.of("en", "Events"));
            Map<String, Object> second = BoardFixtures.createCategoryRequest(null, "모임");
            second.put("names", Map.of("en", " events"));

            // When
            MockHttpServletResponse response = browser.putJson(BASE + "/" + BoardFixtures.idOf(board),
                    BoardFixtures.json(createUpdateRequest(board, List.of(first, second))));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), fieldOf(browser, response)))
                    .containsExactly("400", "categories[1].names.en");
        }

        @Test
        @DisplayName("다른 게시판의 분류 id를 보내면 400이다")
        void update_categoryIdOfOtherBoard_isBadRequest() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            JsonNode board = BoardFixtures.setUpBoard(browser, "notice");
            JsonNode other = BoardFixtures.setUpBoard(browser, "events", "모집");
            List<Map<String, Object>> categories = List
                    .of(BoardFixtures.createCategoryRequest(categoryIdOf(other, 0), "남의 분류"));

            // When
            MockHttpServletResponse response = browser.putJson(BASE + "/" + BoardFixtures.idOf(board),
                    BoardFixtures.json(createUpdateRequest(board, categories)));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), fieldOf(browser, response)))
                    .containsExactly("400", "categories[0].id");
        }

        @Test
        @DisplayName("글을 쓰는 권한(board)만 가진 관리자는 게시판을 고칠 수 없다(403)")
        void update_withPostPermissionOnly_isForbidden() {
            // Given
            JsonNode board = BoardFixtures.setUpBoard(createSettingsAdmin(), "notice");
            AdminBrowser editor = BoardFixtures.createEditor(admins);

            // When
            MockHttpServletResponse response = editor.putJson(BASE + "/" + BoardFixtures.idOf(board),
                    BoardFixtures.json(createUpdateRequest(board, List.of())));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("목록은 설정에 적은 순서대로이고 글 수에는 휴지통의 글을 세지 않는다")
        void list_boardsWithPosts_returnsOrderAndPostCountWithoutTrash() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            AdminBrowser editor = BoardFixtures.createEditor(admins);
            JsonNode notice = BoardFixtures.setUpBoard(browser, "notice");
            BoardFixtures.createPost(editor, BoardFixtures.createPostRequest(BoardFixtures.idOf(notice), "남는 글"));
            JsonNode trashed = BoardFixtures.createPost(editor,
                    BoardFixtures.createPostRequest(BoardFixtures.idOf(notice), "휴지통으로 갈 글"));
            editor.delete(BoardPostAdminController.BASE + "/" + BoardFixtures.idOf(trashed));

            // When
            JsonNode boards = browser.json(browser.get(BASE));

            // Then
            List<String> rows = new ArrayList<>();
            for (JsonNode board : boards) {
                rows.add(board.get("slug")
                        .asString() + ":"
                        + board.get("postCount")
                                .asLong());
            }
            assertThat(rows).containsExactly("notice:1", "archive:0", "events:0");
        }

        @Test
        @DisplayName("분류마다 글 수를 주고, 휴지통의 글은 세지 않는다")
        void list_categoriesWithPosts_returnsPostCountWithoutTrash() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            AdminBrowser editor = BoardFixtures.createEditor(admins);
            JsonNode notice = BoardFixtures.setUpBoard(browser, "notice", "행사", "안내");
            Map<String, Object> kept = BoardFixtures.createPostRequest(BoardFixtures.idOf(notice), "남는 글");
            kept.put("categoryId", categoryIdOf(notice, 0));
            BoardFixtures.createPost(editor, kept);
            Map<String, Object> toTrash = BoardFixtures.createPostRequest(BoardFixtures.idOf(notice), "휴지통으로 갈 글");
            toTrash.put("categoryId", categoryIdOf(notice, 0));
            JsonNode trashed = BoardFixtures.createPost(editor, toTrash);
            editor.delete(BoardPostAdminController.BASE + "/" + BoardFixtures.idOf(trashed));

            // When
            JsonNode boards = browser.json(browser.get(BASE));

            // Then
            assertThat(List.of(boards.at("/0/categories/0/postCount")
                    .asLong(),
                    boards.at("/0/categories/1/postCount")
                            .asLong()))
                    .containsExactly(1L, 0L);
        }
    }

    @Nested
    @DisplayName("getPublic 테스트")
    class GetPublicTest {

        @Test
        @DisplayName("공개 API는 게시판의 이름, 설명, 분류 목록을 준다")
        void getPublic_existingBoard_returnsNameDescriptionAndCategories() {
            // Given
            BoardFixtures.setUpBoard(createSettingsAdmin(), "notice", "일반", "행사");
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode board = visitor.json(visitor.get(BoardPublicController.BOARDS + "/notice"));

            // Then
            assertThat(List.of(board.get("name")
                    .asString(),
                    board.get("description")
                            .asString(),
                    String.join(",", categoryNamesOf(board)))).containsExactly("공지사항", "공지사항 게시판입니다.", "일반,행사");
        }

        @Test
        @DisplayName("다른 언어로 부르면 그 언어의 이름을 주고, 그 언어의 값이 없는 설명·분류는 기본 언어의 값과 그 언어를 준다")
        void getPublic_otherLocale_returnsLocalizedOrDefaultWithLocale() {
            // Given
            AdminBrowser browser = createSettingsAdmin();
            JsonNode board = BoardFixtures.setUpBoard(browser, "notice", "행사");
            Map<String, Object> request = createUpdateRequest(board, List.of(BoardFixtures.createCategoryRequest(
                    categoryIdOf(board, 0), "행사")));
            browser.putJson(BASE + "/" + BoardFixtures.idOf(board), BoardFixtures.json(request));
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode found = visitor.json(visitor.get(BoardPublicController.BOARDS + "/notice?locale=en"));

            // Then
            assertThat(List.of(found.get("name")
                    .asString(),
                    found.get("nameLocale")
                            .asString(),
                    found.get("descriptionLocale")
                            .asString(),
                    found.at("/categories/0/name")
                            .asString(),
                    found.at("/categories/0/locale")
                            .asString()))
                    .containsExactly("Notices", "en", "ko", "행사", "ko");
        }

        @Test
        @DisplayName("없는 게시판의 공개 API는 404다")
        void getPublic_unknownSlug_isNotFound() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.get(BoardPublicController.BOARDS + "/no-such-board");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }
}
