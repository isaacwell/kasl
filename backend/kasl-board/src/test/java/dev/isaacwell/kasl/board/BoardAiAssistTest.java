package dev.isaacwell.kasl.board;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.board.aitestapp.BoardAiTestApplication.InMemoryMarks;
import dev.isaacwell.kasl.board.aitestapp.BoardAiTestApplication;
import dev.isaacwell.kasl.board.internal.BoardPostAdminController;
import dev.isaacwell.kasl.board.internal.BoardPublicController;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.internal.StorageKeys;
import dev.isaacwell.kasl.publishing.AiAssistKind;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 글 저장과 AI 도움 기록의 연결, 번역 만들기. {@code kasl-ai} 없이 코어의 {@code AiAssistMarks}를 메모리로 구현한 앱에서 게시판이 저장 요청의 {@code aiAssist}를
 * 약속대로 다루는지 본다.
 */
@KaslIntegrationTest(classes = BoardAiTestApplication.class)
class BoardAiAssistTest {

    private static final String OVERVIEW = "/api/admin/translations/board-post/";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private InMemoryMarks marks;

    @Autowired
    private BoardService boards;

    private long boardId;

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        // 앱이 빈 DB로 시작한 것과 같게 설정의 게시판을 만든다
        boards.syncDeclared();
        clock.reset();
        marks.reset();
        boardId = BoardFixtures
                .idOf(BoardFixtures.setUpBoard(BoardFixtures.createSettingsAdmin(admins), "notice", "일반"));
    }

    private static Map<String, Object> request(long boardId, String title, @Nullable String aiAssist) {
        Map<String, Object> request = BoardFixtures.createPostRequest(boardId, title);
        request.put("aiAssist", aiAssist);
        return request;
    }

    @Nested
    @DisplayName("aiAssist 테스트")
    class AiAssistTest {

        @Test
        @DisplayName("WRITING으로 저장하면 기록되고 관리자 상세와 목록에 값이 나온다")
        void create_withWriting_isMarkedAndShown() {
            // Given
            AdminBrowser editor = BoardFixtures.createEditor(admins);

            // When
            JsonNode created = BoardFixtures.createPost(editor, request(boardId, "AI 도움 글", "WRITING"));

            // Then
            JsonNode list = editor.json(editor.get(BoardPostAdminController.BASE));
            assertThat(List.of(created.get("aiAssist")
                    .asString(),
                    list.get("items")
                            .get(0)
                            .get("aiAssist")
                            .asString(),
                    marks.find(Owner.of(BoardFeature.POST_TYPE, BoardFixtures.idOf(created)))
                            .map(AiAssistKind::name)
                            .orElse("none")))
                    .containsExactly("WRITING", "WRITING", "WRITING");
        }

        @Test
        @DisplayName("필드를 보내지 않으면 기록을 그대로 두고, NONE이면 작성 보조 기록만 지운다")
        void update_nullKeepsAndNoneClears() {
            // Given
            AdminBrowser editor = BoardFixtures.createEditor(admins);
            JsonNode created = BoardFixtures.createPost(editor, request(boardId, "AI 도움 글", "WRITING"));
            long id = BoardFixtures.idOf(created);

            // When
            Map<String, Object> keep = request(boardId, "고친 제목", null);
            keep.put("version", created.get("version")
                    .asLong());
            JsonNode kept = editor.json(editor.putJson(BoardPostAdminController.BASE + "/" + id, BoardFixtures.json(
                    keep)));
            Map<String, Object> none = request(boardId, "다시 쓴 제목", "NONE");
            none.put("version", kept.get("version")
                    .asLong());
            JsonNode cleared = editor.json(editor.putJson(BoardPostAdminController.BASE + "/" + id, BoardFixtures
                    .json(none)));

            // Then
            assertThat(List.of(kept.get("aiAssist")
                    .asString(),
                    cleared.get("aiAssist")
                            .toString()))
                    .containsExactly("WRITING", "null");
        }

        @Test
        @DisplayName("AI 번역으로 기록된 글은 NONE으로 저장해도 AI 번역 기록이 남는다")
        void update_noneKeepsTranslation() {
            // Given
            AdminBrowser editor = BoardFixtures.createEditor(admins);
            JsonNode created = BoardFixtures.createPost(editor, request(boardId, "번역 글", null));
            long id = BoardFixtures.idOf(created);
            marks.mark(Owner.of(BoardFeature.POST_TYPE, id), AiAssistKind.TRANSLATION);

            // When
            Map<String, Object> none = request(boardId, "번역 글", "NONE");
            none.put("version", created.get("version")
                    .asLong());
            JsonNode saved = editor.json(editor.putJson(BoardPostAdminController.BASE + "/" + id, BoardFixtures.json(
                    none)));

            // Then
            assertThat(saved.get("aiAssist")
                    .asString()).isEqualTo("TRANSLATION");
        }

        @Test
        @DisplayName("공개 상세에는 AI 번역만 표시 값이 나오고 작성 보조는 나오지 않는다(사이트 설정 전)")
        void getPublished_showsOnlyTranslationLabel() {
            // Given
            AdminBrowser editor = BoardFixtures.createEditor(admins);
            JsonNode writing = BoardFixtures.createPublishedPost(editor, request(boardId, "작성 보조 글", "WRITING"));
            JsonNode translated = BoardFixtures.createPublishedPost(editor, request(boardId, "번역 글", null));
            marks.mark(Owner.of(BoardFeature.POST_TYPE, BoardFixtures.idOf(translated)), AiAssistKind.TRANSLATION);

            // When
            JsonNode writingDetail = editor.json(editor.get(BoardPublicController.POSTS + "/" + BoardFixtures.idOf(
                    writing)));
            JsonNode translatedDetail = editor.json(editor.get(BoardPublicController.POSTS + "/" + BoardFixtures
                    .idOf(translated)));

            // Then
            assertThat(List.of(writingDetail.get("aiAssist")
                    .toString(),
                    translatedDetail.get("aiAssist")
                            .asString()))
                    .containsExactly("null", "TRANSLATION");
        }
    }

    @Nested
    @DisplayName("translation 테스트")
    class TranslationTest {

        @Test
        @DisplayName("번역 만들기는 게시판·분류·상단 고정을 원문에서 복사한 임시 글을 같은 묶음에 만들고, AI 번역은 기록한다")
        void createDraft_copiesPlacementAndMarksTranslation() {
            // Given
            AdminBrowser editor = BoardFixtures.createEditor(admins);
            Map<String, Object> source = request(boardId, "공지 원문", null);
            source.put("pinned", true);
            JsonNode created = BoardFixtures.createPost(editor, source);
            long id = BoardFixtures.idOf(created);

            // When
            MockHttpServletResponse response = editor.postJson("/api/admin/translations/board-post/" + id
                    + "/drafts", "{\"locale\":\"en\",\"title\":\"Notice\",\"aiTranslated\":true}");

            // Then
            long newId = editor.json(response)
                    .get("id")
                    .asLong();
            JsonNode copy = editor.json(editor.get(BoardPostAdminController.BASE + "/" + newId));
            JsonNode overview = editor.json(editor.get("/api/admin/translations/board-post/" + id));
            assertThat(List.of(Integer.toString(response.getStatus()), copy.get("locale")
                    .asString(),
                    copy.get("status")
                            .asString(),
                    copy.get("boardId")
                            .asString(),
                    copy.get("pinned")
                            .toString(),
                    copy.get("title")
                            .asString(),
                    copy.get("aiAssist")
                            .asString(),
                    overview.get("locales")
                            .get(1)
                            .get("entry")
                            .get("id")
                            .asString()))
                    .containsExactly("201", "en", "DRAFT", Long.toString(boardId), "true", "Notice", "TRANSLATION",
                            Long.toString(newId));
        }

        @Test
        @DisplayName("번역 현황은 번역 글에서 보아도 묶음의 원문이 어느 글인지 알린다")
        void overview_fromTranslation_marksOriginal() {
            // Given
            AdminBrowser editor = BoardFixtures.createEditor(admins);
            long id = BoardFixtures.idOf(BoardFixtures.createPost(editor, request(boardId, "공지 원문", null)));
            long newId = editor.json(editor.postJson("/api/admin/translations/board-post/" + id + "/drafts",
                    "{\"locale\":\"en\",\"title\":\"Notice\"}"))
                    .get("id")
                    .asLong();

            // When
            JsonNode overview = editor.json(editor.get("/api/admin/translations/board-post/" + newId));

            // Then
            JsonNode korean = overview.get("locales")
                    .get(0);
            JsonNode english = overview.get("locales")
                    .get(1);
            assertThat(List.of(overview.get("originalId")
                    .asString(),
                    overview.get("originalLocale")
                            .asString(),
                    korean.get("original")
                            .toString(),
                    korean.get("source")
                            .toString(),
                    english.get("original")
                            .toString(),
                    english.get("source")
                            .toString()))
                    .containsExactly(Long.toString(id), "ko", "true", "false", "false", "true");
        }

        @Test
        @DisplayName("원문이 휴지통에 있으면 남은 번역 글을 원문이라고 하지 않고 그 언어가 휴지통에 있다고 알린다. 복구하면 다시 원문이다")
        void overview_originalTrashed_marksTrashedSlot() {
            // Given
            AdminBrowser editor = BoardFixtures.createEditor(admins);
            long id = BoardFixtures.idOf(BoardFixtures.createPost(editor, request(boardId, "공지 원문", null)));
            long newId = createDraft(editor, id, "en");
            editor.delete(BoardPostAdminController.BASE + "/" + id);

            // When
            JsonNode trashed = editor.json(editor.get(OVERVIEW + newId));
            restore(editor, id);
            JsonNode restored = editor.json(editor.get(OVERVIEW + newId));

            // Then: 언어마다 [원문인지, 휴지통에 있는지]
            assertThat(slots(trashed)).containsExactly("false true", "false false");
            assertThat(trashed.get("originalId")
                    .asLong()).isEqualTo(id);
            assertThat(slots(restored)).containsExactly("true false", "false false");
        }

        @Test
        @DisplayName("휴지통에 있는 동안 같은 언어의 번역을 새로 만들었으면, 복구한 글은 묶음에서 떨어져 따로 돌아온다")
        void restore_localeTakenInGroup_leavesGroup() {
            // Given
            AdminBrowser editor = BoardFixtures.createEditor(admins);
            long id = BoardFixtures.idOf(BoardFixtures.createPost(editor, request(boardId, "공지 원문", null)));
            long english = createDraft(editor, id, "en");
            editor.delete(BoardPostAdminController.BASE + "/" + id);
            long korean = createDraft(editor, english, "ko");

            // When
            restore(editor, id);

            // Then
            JsonNode group = editor.json(editor.get(OVERVIEW + english));
            JsonNode alone = editor.json(editor.get(OVERVIEW + id));
            assertThat(group.get("locales")
                    .get(0)
                    .get("entry")
                    .get("id")
                    .asLong()).isEqualTo(korean);
            assertThat(slots(group)).containsExactly("false false", "true false");
            assertThat(alone.get("groupId")
                    .isNull()).isTrue();
        }

        private long createDraft(AdminBrowser editor, long id, String locale) {
            return editor.json(editor.postJson(OVERVIEW + id + "/drafts", "{\"locale\":\"" + locale
                    + "\",\"title\":\"Notice\"}"))
                    .get("id")
                    .asLong();
        }

        private void restore(AdminBrowser editor, long id) {
            assertThat(editor.postJson("/api/admin/trash/board-post/" + id + "/restore", "{}")
                    .getStatus()).isLessThan(300);
        }

        private List<String> slots(JsonNode overview) {
            List<String> slots = new ArrayList<>();
            for (JsonNode slot : overview.get("locales")) {
                slots.add(slot.get("original") + " " + slot.get("trashed"));
            }
            return slots;
        }

        @Test
        @DisplayName("번역 현황은 원문과 글자가 똑같은 부분을 알린다: 만든 직후에는 제목·본문·이미지 설명, 본문만 고치면 제목·이미지 설명")
        void overview_untranslatedParts_areListed() {
            // Given
            AdminBrowser editor = BoardFixtures.createEditor(admins);
            String image = createImageRow();
            JsonNode created = BoardFixtures.createPost(editor, imageRequest("공지 원문", "<p>본문입니다.</p>", image));
            long id = BoardFixtures.idOf(created);
            long newId = editor.json(editor.postJson("/api/admin/translations/board-post/" + id + "/drafts",
                    "{\"locale\":\"en\"}"))
                    .get("id")
                    .asLong();
            String overviewPath = "/api/admin/translations/board-post/" + newId;
            JsonNode copied = editor.json(editor.get(overviewPath))
                    .get("sameAsOriginal");

            // When
            Map<String, Object> translated = imageRequest("공지 원문", "<p>This is the body.</p>", image);
            translated.put("locale", "en");
            translated.put("version", editor.json(editor.get(BoardPostAdminController.BASE + "/" + newId))
                    .get("version")
                    .asLong());
            MockHttpServletResponse saved = editor.putJson(BoardPostAdminController.BASE + "/" + newId, BoardFixtures
                    .json(translated));

            // Then
            JsonNode original = editor.json(editor.get("/api/admin/translations/board-post/" + id));
            assertThat(List.of(copied.toString(), Integer.toString(saved.getStatus()), editor.json(editor.get(
                    overviewPath))
                    .get("sameAsOriginal")
                    .toString(),
                    original.get("sameAsOriginal")
                            .toString()))
                    .containsExactly("[\"TITLE\",\"BODY\",\"IMAGES\"]", "200", "[\"TITLE\",\"IMAGES\"]", "[]");
        }

        /** 방금 만든 관리자가 올린 이미지의 행을 직접 만든다. 저장소에는 내용이 없다. */
        private String createImageRow() {
            String id = StorageKeys.newFileId();
            JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource())
                    .sql("""
                            INSERT INTO kasl.file (public_id, kind, storage_key, original_name, content_type, size_bytes,
                                                   sha256, width, height, uploaded_by, created_at)
                            VALUES (:id, 'IMAGE', :key, 'photo.jpg', 'image/jpeg', 10, 'x', 100, 50,
                                    (SELECT max(id) FROM kasl.admin_user), '2026-01-01T00:00:00Z')
                            """)
                    .param("id", id)
                    .param("key", "2026/01/" + id + "/image.jpg")
                    .update();
            return id;
        }

        private Map<String, Object> imageRequest(String title, String html, String image) {
            Map<String, Object> request = request(boardId, title, null);
            request.put("body", Map.of("html", html + "<img data-kasl-file=\"" + image + "\">", "images", List.of(
                    Map.of("fileId", image, "altState", "DESCRIBED", "alt", "행사 사진"))));
            return request;
        }

        @Test
        @DisplayName("보기(VIEW) 없이 만들기(CREATE)만 있으면 원문 읽기와 번역 만들기가 403이고 번역 현황은 만들 수 없다고 알린다")
        void original_createWithoutView_isForbidden() {
            // Given
            AdminBrowser editor = BoardFixtures.createEditor(admins);
            long id = BoardFixtures.idOf(BoardFixtures.createPost(editor, request(boardId, "공지 원문", null)));
            AdminBrowser createOnly = admins.loginWithoutView("board", "board:CREATE");
            AdminBrowser viewOnly = admins.loginWith("board:VIEW");

            // When
            int original = createOnly.get("/api/admin/translations/board-post/" + id + "/original")
                    .getStatus();
            int draft = createOnly.postJson("/api/admin/translations/board-post/" + id + "/drafts",
                    "{\"locale\":\"en\",\"title\":\"Notice\"}")
                    .getStatus();
            JsonNode overview = viewOnly.json(viewOnly.get("/api/admin/translations/board-post/" + id));

            // Then
            assertThat(List.of(Integer.toString(original), Integer.toString(draft), overview.get("translatable")
                    .toString())).containsExactly("403", "403", "false");
        }

        @Test
        @DisplayName("원문 읽기는 저장본과 함께 참고용으로 그릴 출력본을 준다")
        void original_post_returnsRenderedHtml() {
            // Given
            AdminBrowser editor = BoardFixtures.createEditor(admins);
            long id = BoardFixtures.idOf(BoardFixtures.createPost(editor, request(boardId, "공지 원문", null)));
            String stored = editor.json(editor.get(BoardPostAdminController.BASE + "/" + id))
                    .get("body")
                    .get("html")
                    .asString();

            // When
            JsonNode original = editor.json(editor.get("/api/admin/translations/board-post/" + id + "/original"));

            // Then
            assertThat(List.of(original.get("bodyHtml")
                    .asString(),
                    Boolean.toString(original.get("renderedHtml")
                            .asString()
                            .contains("<p>"))))
                    .containsExactly(stored, "true");
        }
    }
}
