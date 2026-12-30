package org.example.demo.board;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.board.BoardService;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.example.demo.DemoApplication;
import org.example.demo.DemoFirstHtml;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 선택 모듈 {@code kasl-board}를 데모 사이트에 넣은 결과: 의존성만 넣으면 스키마, 관리자 메뉴, 관리자·공개 API, 첫 HTML이 사이트의 것과 함께 돈다. 게시판의 규칙 자체는 모듈의
 * 테스트가 검사한다. 주소는 모듈의 공개 약속을 글자로 적는다(사이트 코드는 모듈의 내부 패키지를 쓰지 않는다).
 */
@KaslIntegrationTest(classes = DemoApplication.class)
class DemoBoardTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private static final String POSTS = "/api/admin/board-posts";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private BoardService boards;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        // 게시판은 설정에 있고 앱이 시작할 때 테이블에 맞춘다. 비운 테이블에 다시 맞춘다
        boards.syncDeclared();
    }

    /** 설정에 적은 게시판에 공개한 글 하나를 관리자 API로 만든다. */
    private long createPublishedPost(String slug, String title) {
        AdminBrowser editor = admins.loginWith("board:VIEW", "board:CREATE", "board:UPDATE");
        Map<String, Object> post = new LinkedHashMap<>();
        post.put("boardId", boardIdOf(editor, slug));
        post.put("title", title);
        post.put("body", Map.of("html", "<p>본문입니다.</p>", "images", List.of()));
        MockHttpServletResponse saved = editor.postJson(POSTS, JSON.writeValueAsString(post));
        assertThat(saved.getStatus()).as("게시글 등록 응답")
                .isEqualTo(201);
        JsonNode draft = editor.json(saved);
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("status", "PUBLISHED");
        status.put("publishAt", null);
        status.put("version", draft.get("version")
                .asLong());
        long id = draft.get("id")
                .asLong();
        MockHttpServletResponse published = editor.postJson(POSTS + "/" + id + "/status",
                JSON.writeValueAsString(status));
        assertThat(published.getStatus()).as("게시글 공개 응답")
                .isEqualTo(200);
        return id;
    }

    /** 글을 쓰는 사람이 고르는 게시판 목록에서 찾는다. */
    private static long boardIdOf(AdminBrowser editor, String slug) {
        return editor.json(editor.get(POSTS + "/boards"))
                .valueStream()
                .filter(board -> slug.equals(board.get("slug")
                        .asString()))
                .findFirst()
                .orElseThrow()
                .get("id")
                .asLong();
    }

    private static String html(AdminBrowser visitor, String path) throws Exception {
        MockHttpServletResponse response = visitor.get(path);
        assertThat(response.getStatus()).as(path)
                .isEqualTo(200);
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    @Nested
    @DisplayName("게시판 모듈을 넣은 데모 테스트")
    class BoardModuleTest {

        @Test
        @DisplayName("최고관리자의 메뉴에 사이트의 메뉴와 함께 게시판 메뉴 둘이 나온다")
        void me_superAdmin_listsBoardMenusBesideSiteMenus() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode menus = browser.json(browser.get("/api/admin/auth/me"))
                    .get("menus");

            // Then
            assertThat(menus.valueStream()
                    .map(menu -> menu.get("key")
                            .asString()))
                    .contains("board", "board-settings", "example-post", "form-contact");
        }

        @Test
        @DisplayName("설정에 적은 게시판의 공개 글이 게시판의 첫 HTML에 링크로 나온다")
        void page_boardList_linksPublishedPost() throws Exception {
            // Given
            long id = createPublishedPost("notice", "설명회 안내");

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .get("/boards/notice");

            // Then
            assertThat(response.getStatus() + " " + response.getContentAsString(StandardCharsets.UTF_8)
                    .contains("<a href=\"/boards/notice/" + id + "\">설명회 안내</a>")).isEqualTo("200 true");
        }

        @Test
        @DisplayName("게시글의 주소는 글의 제목과 본문이 든 첫 HTML을 낸다")
        void page_boardPost_hasTitleAndBody() throws Exception {
            // Given
            long id = createPublishedPost("notice", "설명회 안내");

            // When
            String html = admins.newBrowser()
                    .get("/boards/notice/" + id)
                    .getContentAsString(StandardCharsets.UTF_8);

            // Then
            assertThat(html).contains("<h1>설명회 안내</h1>", "<p>본문입니다.</p>");
        }

        @Test
        @DisplayName("첫 화면의 초기 데이터에 공지사항의 최근 글이 공개 API의 응답과 같게 들어간다")
        void page_home_carriesRecentNoticesAsInitialData() throws Exception {
            // Given
            createPublishedPost("press", "새 교육 과정 개설");
            for (int number = 1; number <= 6; number++) {
                createPublishedPost("notice", "공지 " + number);
                clock.advance(Duration.ofMinutes(1));
            }
            String url = "/api/public/board-posts?board=notice&page=1&size=5";
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode initial = DemoFirstHtml.initialData(html(visitor, "/"), url);

            // Then
            assertThat(initial).isNotNull()
                    .isEqualTo(visitor.json(visitor.get(url)));
            assertThat(initial.get("items")
                    .valueStream()
                    .map(post -> post.get("title")
                            .asString()))
                    .containsExactly("공지 6", "공지 5", "공지 4", "공지 3", "공지 2");
        }

        @Test
        @DisplayName("게시판이 여럿이면 글이 저마다의 목록과 사이트맵 주소에만 나온다")
        void page_severalBoards_keepsPostsApart() throws Exception {
            // Given
            long notice = createPublishedPost("notice", "설명회 안내");
            long press = createPublishedPost("press", "새 교육 과정 개설");
            long library = createPublishedPost("library", "신청서 서식");
            AdminBrowser visitor = admins.newBrowser();

            // When
            String noticePage = html(visitor, "/boards/notice");
            String pressPage = html(visitor, "/boards/press");
            String libraryPage = html(visitor, "/boards/library");
            String sitemap = html(visitor, "/sitemap.xml");

            // Then
            assertThat(noticePage).contains("<h1>공지사항</h1>", "설명회 안내")
                    .doesNotContain("새 교육 과정 개설", "신청서 서식");
            assertThat(pressPage).contains("<h1>보도자료</h1>", "새 교육 과정 개설")
                    .doesNotContain("설명회 안내", "신청서 서식");
            assertThat(libraryPage).contains("<h1>자료실</h1>", "신청서 서식")
                    .doesNotContain("설명회 안내", "새 교육 과정 개설");
            assertThat(sitemap).contains("/boards/notice</loc>", "/boards/press</loc>", "/boards/library</loc>",
                    "/boards/notice/" + notice + "</loc>", "/boards/press/" + press + "</loc>",
                    "/boards/library/" + library + "</loc>")
                    .doesNotContain("/boards/notice/" + press + "</loc>");
        }

        @Test
        @DisplayName("분류와 설명은 고친 게시판에만 있고, 관리자 글 목록은 고른 게시판의 글만 준다")
        void admin_severalBoards_keepsCategoriesAndPostsApart() {
            // Given
            createPublishedPost("notice", "설명회 안내");
            createPublishedPost("library", "신청서 서식");
            AdminBrowser admin = admins.loginAsSuperAdmin();
            JsonNode library = admin.json(admin.get("/api/admin/boards"))
                    .valueStream()
                    .filter(board -> "library".equals(board.get("slug")
                            .asString()))
                    .findFirst()
                    .orElseThrow();
            Map<String, Object> request = Map.of("description", "서식과 자료를 내려받을 수 있습니다.", "categories",
                    List.of(Map.of("name", "서식")), "version", library.get("version")
                            .asLong());

            // When
            MockHttpServletResponse saved = admin.putJson("/api/admin/boards/" + library.get("id")
                    .asLong(), JSON.writeValueAsString(request));
            JsonNode choices = admin.json(admin.get(POSTS + "/boards"));
            JsonNode posts = admin.json(admin.get(POSTS + "?boardId=" + library.get("id")
                    .asLong()));

            // Then
            assertThat(saved.getStatus()).isEqualTo(200);
            assertThat(choices.valueStream()
                    .map(board -> board.get("slug")
                            .asString() + " "
                            + board.get("categories")
                                    .size()))
                    .containsExactly("notice 0", "press 0", "library 1");
            assertThat(posts.get("items")
                    .valueStream()
                    .map(post -> post.get("title")
                            .asString()))
                    .containsExactly("신청서 서식");
        }

        @Test
        @DisplayName("없는 게시판의 주소는 404다")
        void page_unknownBoard_isNotFound() {
            // Given
            String path = "/boards/no-such-board";

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .get(path);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }
}
