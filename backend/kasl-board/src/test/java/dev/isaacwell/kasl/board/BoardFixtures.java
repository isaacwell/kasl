package dev.isaacwell.kasl.board;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.board.internal.BoardAdminController;
import dev.isaacwell.kasl.board.internal.BoardPostAdminController;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslPostgres;
import java.nio.charset.StandardCharsets;
import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 게시판 테스트가 함께 쓰는 팩토리: 실제 관리자 API로 게시판의 설명·분류와 글을 만든다(로그인을 우회하지 않는다).
 */
final class BoardFixtures {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private static final Pattern INITIAL_DATA = Pattern
            .compile("<script type=\"application/json\" id=\"kasl-data\">(.*?)</script>", Pattern.DOTALL);

    private BoardFixtures() {
    }

    static String json(Map<String, ?> value) {
        return JSON.writeValueAsString(value);
    }

    /** 게시판 설정 메뉴의 모든 동작을 가진 관리자. */
    static AdminBrowser createSettingsAdmin(AdminTestClient admins) {
        return admins.loginWith("board-settings:VIEW", "board-settings:UPDATE");
    }

    /** 게시판 메뉴(글)의 모든 동작을 가진 관리자. */
    static AdminBrowser createEditor(AdminTestClient admins) {
        return admins.loginWith("board:VIEW", "board:CREATE", "board:UPDATE", "board:DELETE");
    }

    /** 게시판 수정 요청의 본문: 설명은 "이름 게시판입니다."이고, 분류는 이름만 준다(모두 새 분류). */
    static Map<String, Object> createBoardRequest(JsonNode board, String... categoryNames) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("description", board.get("name")
                .asString() + " 게시판입니다.");
        List<Map<String, Object>> categories = new ArrayList<>();
        for (String categoryName : categoryNames) {
            categories.add(createCategoryRequest(null, categoryName));
        }
        request.put("categories", categories);
        request.put("version", board.get("version")
                .asLong());
        return request;
    }

    static Map<String, Object> createCategoryRequest(@Nullable Long id, String name) {
        Map<String, Object> category = new LinkedHashMap<>();
        category.put("id", id);
        category.put("name", name);
        return category;
    }

    /** 테스트 앱의 설정({@code kasl.board.boards})에 있는 게시판을 관리자 목록에서 찾는다. */
    static JsonNode findBoard(AdminBrowser settingsAdmin, String slug) {
        for (JsonNode board : settingsAdmin.json(settingsAdmin.get(BoardAdminController.BASE))) {
            if (slug.equals(board.get("slug")
                    .asString())) {
                return board;
            }
        }
        throw new IllegalStateException("테스트 앱의 설정에 없는 게시판입니다: " + slug);
    }

    /** 설정에 있는 게시판에 설명과 분류를 넣는다(200을 확인한다). */
    static JsonNode setUpBoard(AdminBrowser settingsAdmin, String slug, String... categoryNames) {
        JsonNode board = findBoard(settingsAdmin, slug);
        MockHttpServletResponse response = settingsAdmin.putJson(BoardAdminController.BASE + "/" + idOf(board),
                json(createBoardRequest(board, categoryNames)));
        assertThat(response.getStatus()).as("게시판 수정의 상태 코드")
                .isEqualTo(200);
        return settingsAdmin.json(response);
    }

    /**
     * 게시판 행의 주소 이름을 DB에서 바꾼다: 그 게시판이 지금 설정에 없는 이름으로 남아 있던 상태를 만든다. 뒤이어 {@code syncDeclared}를 부르면 앱이 그 상태에서 시작한 것과 같다.
     */
    static void renameBoardRow(String from, String to) {
        int renamed = JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource())
                .sql("UPDATE kasl.board SET slug = :to WHERE slug = :from")
                .param("from", from)
                .param("to", to)
                .update();
        assertThat(renamed).as("주소 이름을 바꾼 게시판 행의 수")
                .isEqualTo(1);
    }

    /** 게시글 등록·수정 요청의 본문. */
    static Map<String, Object> createPostRequest(long boardId, String title) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("html", "<p>본문입니다.</p>");
        body.put("images", List.of());
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("boardId", boardId);
        request.put("title", title);
        request.put("body", body);
        return request;
    }

    /** 임시 글을 만든다(201을 확인한다). */
    static JsonNode createPost(AdminBrowser editor, Map<String, Object> request) {
        MockHttpServletResponse response = editor.postJson(BoardPostAdminController.BASE, json(request));
        assertThat(response.getStatus()).as("게시글 등록의 상태 코드")
                .isEqualTo(201);
        return editor.json(response);
    }

    /** 글을 공개한다(200을 확인한다). */
    static JsonNode publish(AdminBrowser editor, JsonNode post) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("status", "PUBLISHED");
        request.put("publishAt", null);
        request.put("version", post.get("version")
                .asLong());
        MockHttpServletResponse response = editor.postJson(BoardPostAdminController.BASE + "/" + post.get("id")
                .asLong() + "/status", json(request));
        assertThat(response.getStatus()).as("게시글 공개의 상태 코드")
                .isEqualTo(200);
        return editor.json(response);
    }

    /** 공개한 글을 만든다. */
    static JsonNode createPublishedPost(AdminBrowser editor, Map<String, Object> request) {
        return publish(editor, createPost(editor, request));
    }

    static long idOf(JsonNode node) {
        return node.get("id")
                .asLong();
    }

    static List<Long> idsOf(JsonNode items) {
        List<Long> ids = new ArrayList<>();
        for (JsonNode item : items) {
            ids.add(idOf(item));
        }
        return ids;
    }

    /** 응답 본문의 글자(UTF-8). */
    static String textOf(MockHttpServletResponse response) {
        try {
            return response.getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 첫 HTML의 초기 데이터에서 그 API 주소의 응답을 꺼낸다. 없으면 {@code null}. */
    static @Nullable JsonNode initialData(String html, String apiUrl) {
        Matcher matcher = INITIAL_DATA.matcher(html);
        if (!matcher.find()) {
            return null;
        }
        for (JsonNode query : JSON.readTree(matcher.group(1))
                .path("queries")) {
            if (apiUrl.equals(query.path("url")
                    .asString(""))) {
                return query.get("data");
            }
        }
        return null;
    }
}
