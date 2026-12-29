package dev.isaacwell.kasl.board;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.board.internal.BoardAdminController;
import dev.isaacwell.kasl.board.BoardDtos.BoardPostSitemapItem;
import dev.isaacwell.kasl.board.internal.BoardPostService;
import dev.isaacwell.kasl.board.internal.BoardPublicPages;
import dev.isaacwell.kasl.board.testapp.BoardTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.web.internal.Sitemap;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 게시판의 첫 HTML과 sitemap 테스트: 주소 패턴({@code /boards/:slug}, {@code /boards/:slug/:id}), 초기 데이터의 주소, 주소와 글의 게시판이 다를 때의 404.
 * 글의 공개 상태에 따른 표준 동작은 {@link BoardPostApiTest}의 계약 테스트가 본다.
 */
@KaslIntegrationTest(classes = BoardTestApplication.class, properties = "kasl.seo.indexing=true")
class BoardPublicPagesTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Sitemap sitemap;

    @Autowired
    private BoardService boards;

    @Autowired
    private BoardPostService posts;

    @BeforeEach
    void resetSharedTestState() {
        // 테스트마다 빈 DB에서 시작한다. sitemap은 만든 결과를 메모리에 두므로 함께 비운다.
        KaslPostgres.shared()
                .database()
                .truncateAll();
        // 앱이 빈 DB로 시작한 것과 같게 설정의 게시판을 만든다
        boards.syncDeclared();
        clock.reset();
        sitemap.invalidate();
    }

    private JsonNode setUpBoard(String slug) {
        return BoardFixtures.setUpBoard(BoardFixtures.createSettingsAdmin(admins), slug);
    }

    private JsonNode createPublishedPost(JsonNode board, String title) {
        return BoardFixtures.createPublishedPost(BoardFixtures.createEditor(admins),
                BoardFixtures.createPostRequest(BoardFixtures.idOf(board), title));
    }

    private MockHttpServletResponse visit(String path) {
        return admins.newBrowser()
                .get(path);
    }

    private JsonNode visitJson(String path) {
        AdminBrowser visitor = admins.newBrowser();
        return visitor.json(visitor.get(path));
    }

    @Nested
    @DisplayName("page 테스트")
    class PageTest {

        @Test
        @DisplayName("게시판 목록의 첫 HTML은 게시판 이름을 제목으로 쓴다")
        void page_boardList_usesBoardNameAsTitle() {
            // Given
            setUpBoard("notice");

            // When
            String html = BoardFixtures.textOf(visit("/boards/notice"));

            // Then
            assertThat(html).contains("<h1>공지사항</h1>", "<meta property=\"og:title\" content=\"공지사항\" />");
        }

        @Test
        @DisplayName("게시판 본문 검색의 첫 HTML은 1분에 30번을 넘으면 429이고, 검색 API도 같은 몫이라 함께 막힌다")
        void page_boardSearchOverLimit_isLimitedTogetherWithApi() {
            // Given
            setUpBoard("notice");
            for (int count = 0; count < 30; count++) {
                visit("/boards/notice?q=장학금");
            }

            // When
            List<Integer> statuses = List.of(visit("/boards/notice?q=장학금").getStatus(), visit(
                    "/api/public/board-posts?board=notice&q=장학금").getStatus(), visit("/boards/notice").getStatus());

            // Then
            assertThat(statuses).containsExactly(429, 429, 200);
        }

        @Test
        @DisplayName("다른 언어의 게시판 목록 첫 HTML은 설정에 적은 그 언어의 이름과 관리자가 적은 그 언어의 설명을 제목과 메타 설명으로 쓴다")
        void page_boardListInOtherLocale_usesLocalizedNameAndDescription() {
            // Given
            AdminBrowser settings = BoardFixtures.createSettingsAdmin(admins);
            JsonNode board = BoardFixtures.findBoard(settings, "notice");
            Map<String, Object> request = BoardFixtures.createBoardRequest(board);
            request.remove("categories");
            request.put("descriptions", Map.of("en", "News from the center."));
            settings.putJson(BoardAdminController.BASE + "/" + BoardFixtures.idOf(board), BoardFixtures.json(request));

            // When
            String html = BoardFixtures.textOf(visit("/en/boards/notice"));

            // Then
            assertThat(html).contains("<h1>Notices</h1>", "<meta property=\"og:title\" content=\"Notices\" />",
                    "<meta name=\"description\" content=\"News from the center.\" />");
        }

        @Test
        @DisplayName("다른 언어의 게시판 목록도 설정에 그 언어의 이름이 있으므로 첫 HTML의 <h1>에 다른 언어(lang)를 붙이지 않는다")
        void page_boardListOtherLocale_hasNoHeadingLang() {
            // Given
            setUpBoard("notice");

            // When
            String html = BoardFixtures.textOf(visit("/en/boards/notice"));

            // Then
            assertThat(html).contains("<h1>Notices</h1>")
                    .doesNotContain("<h1 lang=");
        }

        @Test
        @DisplayName("기본 언어의 게시판 목록 첫 HTML의 <h1>에는 lang을 붙이지 않는다")
        void page_boardListDefaultLocale_hasNoHeadingLang() {
            // Given
            setUpBoard("notice");

            // When
            String html = BoardFixtures.textOf(visit("/boards/notice"));

            // Then
            assertThat(html).contains("<h1>공지사항</h1>")
                    .doesNotContain("<h1 lang=");
        }

        @Test
        @DisplayName("게시판 목록의 초기 데이터는 글 목록 API(board, page)의 응답과 같다")
        void page_boardList_initialDataEqualsPostListApiResponse() {
            // Given
            createPublishedPost(setUpBoard("notice"), "첫 글");
            String apiUrl = "/api/public/board-posts?board=notice&page=1";
            JsonNode apiResponse = visitJson(apiUrl);

            // When
            JsonNode initialData = BoardFixtures.initialData(BoardFixtures.textOf(visit("/boards/notice")), apiUrl);

            // Then
            assertThat(initialData).isEqualTo(apiResponse);
        }

        @Test
        @DisplayName("게시판 목록의 초기 데이터에는 게시판 API의 응답도 들어 있다")
        void page_boardList_initialDataHasBoardApiResponse() {
            // Given
            setUpBoard("notice");
            String apiUrl = "/api/public/boards/notice";
            JsonNode apiResponse = visitJson(apiUrl);

            // When
            JsonNode initialData = BoardFixtures.initialData(BoardFixtures.textOf(visit("/boards/notice")), apiUrl);

            // Then
            assertThat(initialData).isEqualTo(apiResponse);
        }

        @Test
        @DisplayName("다른 게시판의 글은 그 게시판 목록의 첫 HTML에 링크로 나오지 않는다")
        void page_boardList_doesNotLinkPostsOfOtherBoards() {
            // Given
            JsonNode inNotice = createPublishedPost(setUpBoard("notice"), "공지의 글");
            JsonNode inArchive = createPublishedPost(setUpBoard("archive"), "자료실의 글");

            // When
            String html = BoardFixtures.textOf(visit("/boards/notice"));

            // Then
            assertThat(List.of(
                    html.contains(
                            "href=\"" + BoardPublicPages.detailPath("notice", BoardFixtures.idOf(inNotice)) + "\""),
                    html.contains("/" + BoardFixtures.idOf(inArchive) + "\""))).containsExactly(true, false);
        }

        @Test
        @DisplayName("게시판 목록의 2쪽부터 제목·og:title·구조화된 데이터에 쪽 번호가 붙는다(주소에 자리 값이 있어도)")
        void page_boardListSecondPage_hasPageNumberInTitles() {
            // Given
            setUpBoard("notice");

            // When
            String html = BoardFixtures.textOf(visit("/boards/notice?page=2"));

            // Then
            assertThat(html).containsPattern("<title>공지사항 2페이지( - [^<]+)?</title>")
                    .contains("<meta property=\"og:title\" content=\"공지사항 2페이지\" />", "\"name\":\"공지사항 2페이지\"");
        }

        @Test
        @DisplayName("게시판 목록의 1쪽 제목에는 쪽 번호가 없다")
        void page_boardListFirstPage_hasNoPageNumber() {
            // Given
            setUpBoard("notice");

            // When
            String html = BoardFixtures.textOf(visit("/boards/notice?page=1"));

            // Then
            assertThat(html).contains("<meta property=\"og:title\" content=\"공지사항\" />")
                    .doesNotContain("공지사항 1페이지");
        }

        @Test
        @DisplayName("상세 주소에 쪽 번호(page)가 붙어 와도 글 제목에는 쪽 번호를 붙이지 않는다")
        void page_detailWithPageQuery_hasNoPageNumber() {
            // Given
            JsonNode post = createPublishedPost(setUpBoard("notice"), "공지의 글");

            // When
            String html = BoardFixtures.textOf(visit(BoardPublicPages.detailPath("notice", BoardFixtures.idOf(post))
                    + "?page=2"));

            // Then
            assertThat(html).contains("<meta property=\"og:title\" content=\"공지의 글\" />")
                    .doesNotContain("공지의 글 2페이지");
        }

        @Test
        @DisplayName("검색어가 있는 목록은 색인하지 않고(noindex, follow) 초기 데이터의 주소에 검색어가 붙는다")
        void page_boardListWithQuery_isNoindexAndCarriesQueryInDataUrl() {
            // Given
            createPublishedPost(setUpBoard("notice"), "장학금 안내");

            // When
            String html = BoardFixtures.textOf(visit("/boards/notice?q=장학금"));

            // Then
            assertThat(List.of(html.contains("noindex, follow"), BoardFixtures.initialData(html,
                    "/api/public/board-posts?board=notice&page=1&q=%EC%9E%A5%ED%95%99%EA%B8%88") != null))
                    .containsExactly(true, true);
        }

        @Test
        @DisplayName("없는 게시판의 목록 주소는 404 상태 코드다")
        void page_unknownBoard_isNotFound() {
            // Given
            setUpBoard("notice");

            // When
            int status = visit("/boards/no-such-board").getStatus();

            // Then
            assertThat(status).isEqualTo(404);
        }

        @Test
        @DisplayName("상세 주소의 게시판이 글의 게시판과 다르면 404 상태 코드다")
        void page_detailUnderOtherBoardSlug_isNotFound() {
            // Given
            JsonNode post = createPublishedPost(setUpBoard("notice"), "공지의 글");
            setUpBoard("archive");

            // When
            int status = visit(BoardPublicPages.detailPath("archive", BoardFixtures.idOf(post))).getStatus();

            // Then
            assertThat(status).isEqualTo(404);
        }

        @Test
        @DisplayName("상세의 첫 HTML에는 게시판 목록으로 가는 경로(BreadcrumbList)가 들어 있다")
        void page_detail_hasBreadcrumbToBoard() {
            // Given
            JsonNode post = createPublishedPost(setUpBoard("notice"), "공지의 글");

            // When
            String html = BoardFixtures.textOf(visit(BoardPublicPages.detailPath("notice", BoardFixtures.idOf(post))));

            // Then
            assertThat(html).contains("BreadcrumbList", "/boards/notice", "공지사항");
        }

        @Test
        @DisplayName("기본 언어가 아닌 글은 그 언어의 주소에서 열리고 초기 데이터의 주소에 locale이 붙는다")
        void page_detailInOtherLocale_isServedUnderLocalePrefixWithLocaleInDataUrl() {
            // Given
            JsonNode board = setUpBoard("notice");
            Map<String, Object> request = BoardFixtures.createPostRequest(BoardFixtures.idOf(board), "English notice");
            request.put("locale", "en");
            JsonNode post = BoardFixtures.createPublishedPost(BoardFixtures.createEditor(admins), request);
            long id = BoardFixtures.idOf(post);

            // When
            MockHttpServletResponse response = visit("/en" + BoardPublicPages.detailPath("notice", id));

            // Then
            assertThat(List.of(response.getStatus() == 200, BoardFixtures.initialData(BoardFixtures.textOf(response),
                    "/api/public/board-posts/" + id + "?locale=en") != null)).containsExactly(true, true);
        }
    }

    @Nested
    @DisplayName("sitemapEntries 테스트")
    class SitemapEntriesTest {

        @Test
        @DisplayName("sitemap에는 게시판 목록의 주소와 공개 글의 주소가 들어간다")
        void sitemapEntries_boardWithPublishedPost_listsBoardAndPost() {
            // Given
            JsonNode post = createPublishedPost(setUpBoard("notice"), "공지의 글");

            // When
            String xml = BoardFixtures.textOf(visit("/sitemap.xml"));

            // Then
            assertThat(xml).contains("/boards/notice</loc>",
                    BoardPublicPages.detailPath("notice", BoardFixtures.idOf(post)) + "</loc>");
        }

        @Test
        @DisplayName("글이 없는 게시판의 목록 주소도 sitemap에 들어간다")
        void sitemapEntries_emptyBoard_listsBoard() {
            // Given
            setUpBoard("archive");

            // When
            String xml = BoardFixtures.textOf(visit("/sitemap.xml"));

            // Then
            assertThat(xml).contains("/boards/archive</loc>");
        }

        @Test
        @DisplayName("sitemap의 글은 그 언어의 공개 글만 최근 것부터 나오고 수정 시각과 번역 묶음이 글의 값과 같다")
        void findPublishedForSitemap_mixedPosts_returnsPublishedPostsNewestFirst() {
            // Given
            JsonNode notice = setUpBoard("notice");
            JsonNode archive = setUpBoard("archive");
            long first = BoardFixtures.idOf(createPublishedPost(notice, "첫 글"));
            long second = BoardFixtures.idOf(createPublishedPost(archive, "둘째 글"));
            long trashed = BoardFixtures.idOf(createPublishedPost(notice, "휴지통의 글"));
            long english = BoardFixtures.idOf(createPublishedPost(notice, "영어 글"));
            long draft = BoardFixtures.idOf(BoardFixtures.createPost(BoardFixtures.createEditor(admins),
                    BoardFixtures.createPostRequest(BoardFixtures.idOf(notice), "임시 글")));
            UUID group = UUID.randomUUID();
            JdbcClient jdbcClient = JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());
            jdbcClient.sql("UPDATE kasl.board_post SET deleted_at = now() WHERE id = ?")
                    .param(trashed)
                    .update();
            jdbcClient.sql("UPDATE kasl.board_post SET locale = 'en' WHERE id = ?")
                    .param(english)
                    .update();
            jdbcClient.sql("UPDATE kasl.board_post SET translation_group_id = ? WHERE id = ?")
                    .param(group)
                    .param(first)
                    .update();
            jdbcClient.sql("UPDATE kasl.board_post SET updated_at = '2026-01-02T03:04:05Z' WHERE id = ?")
                    .param(second)
                    .update();
            Instant firstUpdatedAt = jdbcClient.sql("SELECT updated_at FROM kasl.board_post WHERE id = ?")
                    .param(first)
                    .query(OffsetDateTime.class)
                    .single()
                    .toInstant();

            // When
            List<BoardPostSitemapItem> items = posts.findPublishedForSitemap(Locale.KOREAN);

            // Then
            assertThat(draft).isGreaterThan(second);
            assertThat(items).containsExactly(
                    new BoardPostSitemapItem(second, "archive", Instant.parse("2026-01-02T03:04:05Z"), null),
                    new BoardPostSitemapItem(first, "notice", firstUpdatedAt, group));
        }
    }
}
