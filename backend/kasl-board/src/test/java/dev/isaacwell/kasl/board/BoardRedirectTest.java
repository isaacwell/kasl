package dev.isaacwell.kasl.board;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.board.internal.BoardPostAdminController;
import dev.isaacwell.kasl.board.testapp.BoardTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.web.Redirects;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 게시판의 주소가 바뀔 때 옛 주소가 새 주소로 301이 되는지: 설정에서 게시판의 주소 이름 변경, 글을 다른 게시판으로 옮기기.
 */
@KaslIntegrationTest(classes = BoardTestApplication.class)
class BoardRedirectTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private Redirects redirects;

    @Autowired
    private MutableClock clock;

    @Autowired
    private BoardService boards;

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        // 앱이 빈 DB로 시작한 것과 같게 설정의 게시판을 만든다
        boards.syncDeclared();
        clock.reset();
        redirects.invalidate();
    }

    private JsonNode findBoard(String slug) {
        return BoardFixtures.findBoard(BoardFixtures.createSettingsAdmin(admins), slug);
    }

    private JsonNode createPublishedPost(JsonNode board, String title) {
        return BoardFixtures.createPublishedPost(BoardFixtures.createEditor(admins),
                BoardFixtures.createPostRequest(BoardFixtures.idOf(board), title));
    }

    /** 자료실이 옛 주소 이름({@code library})으로 있던 DB에서, 새 이름({@code archive})을 적은 앱이 시작한 것과 같게 한다. */
    private void restartWithRenamedBoard() {
        BoardFixtures.renameBoardRow("archive", "library");
        boards.syncDeclared();
        redirects.invalidate();
    }

    /** 글을 다른 게시판으로 옮긴다(200을 확인한다). */
    private void movePost(JsonNode post, JsonNode toBoard) {
        AdminBrowser editor = BoardFixtures.createEditor(admins);
        Map<String, Object> request = BoardFixtures.createPostRequest(BoardFixtures.idOf(toBoard), post.get("title")
                .asString());
        request.put("version", post.get("version")
                .asLong());
        MockHttpServletResponse response = editor.putJson(
                BoardPostAdminController.BASE + "/" + BoardFixtures.idOf(post), BoardFixtures.json(request));
        assertThat(response.getStatus()).as("게시글 수정의 상태 코드")
                .isEqualTo(200);
    }

    private String visit(String path) {
        MockHttpServletResponse response = admins.newBrowser()
                .get(path);
        return response.getStatus() + " " + response.getHeader("Location");
    }

    @Nested
    @DisplayName("syncDeclared 테스트")
    class SyncDeclaredTest {

        @Test
        @DisplayName("설정에 옛 주소 이름을 적은 게시판은 주소가 바뀌고 옛 목록 주소가 새 목록 주소로 301이다")
        void syncDeclared_formerSlug_redirectsOldListPath() {
            // Given
            restartWithRenamedBoard();

            // When
            String result = visit("/boards/library");

            // Then
            assertThat(result).isEqualTo("301 /boards/archive");
        }

        @Test
        @DisplayName("주소가 바뀐 게시판의 글은 새 주소에서 열리고 옛 글 주소는 새 글 주소로 301이다")
        void syncDeclared_formerSlug_keepsPostsAndRedirectsOldDetailPath() {
            // Given
            long postId = BoardFixtures.idOf(createPublishedPost(findBoard("archive"), "첫 자료"));
            restartWithRenamedBoard();

            // When
            String result = visit("/boards/library/" + postId) + ", " + visit("/boards/archive/" + postId);

            // Then
            assertThat(result).isEqualTo("301 /boards/archive/" + postId + ", 200 null");
        }

        @Test
        @DisplayName("새 주소의 게시판이 이미 있으면 옛 주소의 게시판을 바꾸지 않고 리다이렉트도 남기지 않는다")
        void syncDeclared_newSlugExists_keepsOldBoard() {
            // Given
            BoardFixtures.renameBoardRow("events", "library");
            boards.syncDeclared();
            redirects.invalidate();

            // When
            boolean found = redirects.locate("/boards/library")
                    .isPresent();

            // Then
            assertThat(found).isFalse();
        }

        @Test
        @DisplayName("옛 주소의 게시판이 없으면 리다이렉트를 남기지 않는다(처음부터 새 주소로 만든 사이트)")
        void syncDeclared_noFormerBoard_recordsNoRule() {
            // Given
            boards.syncDeclared();

            // When
            boolean found = redirects.locate("/boards/library")
                    .isPresent();

            // Then
            assertThat(found).isFalse();
        }
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateTest {

        @Test
        @DisplayName("글을 다른 게시판으로 옮기면 옛 글 주소가 새 글 주소로 301이다")
        void update_postMovedToAnotherBoard_redirectsOldDetailPath() {
            // Given
            JsonNode notice = findBoard("notice");
            JsonNode archive = findBoard("archive");
            JsonNode post = createPublishedPost(notice, "옮길 글");
            movePost(post, archive);

            // When
            String result = visit("/boards/notice/" + BoardFixtures.idOf(post));

            // Then
            assertThat(result).isEqualTo("301 /boards/archive/" + BoardFixtures.idOf(post));
        }

        @Test
        @DisplayName("옮기지 않은 글의 주소는 그대로 열린다")
        void update_otherPostInSameBoard_isStillServed() {
            // Given
            JsonNode notice = findBoard("notice");
            JsonNode archive = findBoard("archive");
            JsonNode staying = createPublishedPost(notice, "남는 글");
            movePost(createPublishedPost(notice, "옮길 글"), archive);

            // When
            String result = visit("/boards/notice/" + BoardFixtures.idOf(staying));

            // Then
            assertThat(result).isEqualTo("200 null");
        }
    }
}
