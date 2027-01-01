package org.example.demo.examplepost;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.ContentSample;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.PublishableContractTest;
import dev.isaacwell.kasl.test.TestFiles;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.example.demo.DemoApplication;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 견본 게시물의 API 테스트. 표준 동작(공개 상태에 따른 노출, 파일, 감사 기록, 휴지통, 미리보기, 권한)은 계약 테스트가 검사한다. 여기에는 주소와 요청 모양만 적고, 기능 고유의 규칙(행사 날짜와
 * 장소)의 테스트를 더한다.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
class ExamplePostApiTest extends PublishableContractTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private KaslLocales locales;

    @Override
    protected String contentType() {
        return ExamplePostFeature.TYPE;
    }

    @Override
    protected String adminPath() {
        return ExamplePostAdminController.BASE;
    }

    @Override
    protected String pagePath() {
        return ExamplePostPublicPages.LIST_PATH;
    }

    @Override
    protected String publicPath() {
        return ExamplePostPublicController.BASE;
    }

    @Override
    protected Map<String, Object> request(ContentSample sample) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("title", sample.title());
        request.put("body", sample.body());
        request.put("locale", sample.locale());
        // 행사 날짜와 장소: 이 기능의 필수 필드
        request.put("startsOn", "2026-04-08");
        request.put("venue", "대강당");
        return request;
    }

    @Override
    protected AuditActionType createAction() {
        return ExamplePostAction.CREATE;
    }

    @Override
    protected AuditActionType updateAction() {
        return ExamplePostAction.UPDATE;
    }

    @Override
    protected boolean hasRssFeed() {
        return true;
    }

    @Override
    protected boolean hasTags() {
        return true;
    }

    @Test
    @DisplayName("다른 관리자가 첨부만 고친 글을 그 전에 읽은 버전으로 저장하면 409다")
    void update_attachmentChangedByOther_isConflict() {
        // Given
        AdminBrowser editor = admins.loginWith(ExamplePostFeature.TYPE + ":VIEW", ExamplePostFeature.TYPE + ":CREATE",
                ExamplePostFeature.TYPE + ":UPDATE");
        StoredFile file = testFiles.uploadDocumentAs(editor.admin()
                .id());
        Map<String, Object> request = request(ContentSample.korean());
        JsonNode created = editor
                .json(editor.postJson(ExamplePostAdminController.BASE, JSON.writeValueAsString(request)));
        String path = ExamplePostAdminController.BASE + "/" + created.get("id")
                .asLong();
        request.put("version", created.get("version")
                .asLong());
        Map<String, Object> changed = new LinkedHashMap<>(request);
        changed.put("attachmentFileIds", List.of(file.id()));
        int first = editor.putJson(path, JSON.writeValueAsString(changed))
                .getStatus();
        request.put("title", "늦게 고친 제목");

        // When
        int second = editor.putJson(path, JSON.writeValueAsString(request))
                .getStatus();

        // Then
        assertThat(List.of(first, second)).containsExactly(200, 409);
    }

    @Nested
    @DisplayName("행사 날짜와 장소 테스트")
    class EventTest {

        private AdminBrowser editor() {
            return admins.loginWith(ExamplePostFeature.TYPE + ":VIEW", ExamplePostFeature.TYPE + ":CREATE",
                    ExamplePostFeature.TYPE + ":UPDATE");
        }

        private Map<String, Object> eventRequest(String startsOn, @Nullable String endsOn, String venue) {
            Map<String, Object> request = request(ContentSample.titled("봄 행사"));
            request.put("startsOn", startsOn);
            request.put("endsOn", endsOn);
            request.put("venue", venue);
            return request;
        }

        private MockHttpServletResponse create(AdminBrowser editor, Map<String, Object> request) {
            return editor.postJson(ExamplePostAdminController.BASE, JSON.writeValueAsString(request));
        }

        private long createPublished(AdminBrowser editor, Map<String, Object> request) {
            JsonNode created = editor.json(create(editor, request));
            long id = created.get("id")
                    .asLong();
            int status = editor.postJson(ExamplePostAdminController.BASE + "/" + id + "/status",
                    "{\"status\":\"PUBLISHED\",\"publishAt\":null,\"version\":" + created.get("version")
                            .asLong() + "}")
                    .getStatus();
            assertThat(status).as("공개 응답")
                    .isEqualTo(200);
            return id;
        }

        private String html(String path) throws Exception {
            MockHttpServletResponse response = admins.newBrowser()
                    .get(path);
            return response.getContentAsString(StandardCharsets.UTF_8);
        }

        private static String eventOf(JsonNode node) {
            return node.get("startsOn")
                    .asString() + "|"
                    + node.get("endsOn")
                            .asString("하루")
                    + "|" + node.get("venue")
                            .asString();
        }

        @Test
        @DisplayName("공개 목록·상세와 관리자 목록·상세·미리보기가 모두 행사 날짜와 장소를 돌려준다")
        void event_allResponses_carryDatesAndVenue() {
            // Given
            AdminBrowser editor = editor();
            long id = createPublished(editor, eventRequest("2026-04-08", "2026-04-09", "대강당"));
            AdminBrowser visitor = admins.newBrowser();
            String admin = ExamplePostAdminController.BASE;
            String open = ExamplePostPublicController.BASE;

            // When
            List<String> events = List.of(eventOf(visitor.json(visitor.get(open))
                    .get("items")
                    .get(0)), eventOf(visitor.json(visitor.get(open + "/" + id))),
                    eventOf(editor.json(editor.get(admin))
                            .get("items")
                            .get(0)),
                    eventOf(editor.json(editor.get(admin + "/" + id))),
                    eventOf(editor.json(editor.get(admin + "/" + id + "/preview"))));

            // Then
            assertThat(events).hasSize(5)
                    .containsOnly("2026-04-08|2026-04-09|대강당");
        }

        @Test
        @DisplayName("고치면 날짜와 장소가 바뀌고, 종료일을 비우면 하루 행사가 된다")
        void update_eventFields_areChanged() {
            // Given
            AdminBrowser editor = editor();
            JsonNode created = editor.json(create(editor, eventRequest("2026-04-08", "2026-04-09", "대강당")));
            Map<String, Object> request = eventRequest("2026-05-01", null, "앞마당");
            request.put("version", created.get("version")
                    .asLong());

            // When
            JsonNode saved = editor.json(editor.putJson(ExamplePostAdminController.BASE + "/" + created.get("id")
                    .asLong(), JSON.writeValueAsString(request)));

            // Then
            assertThat(eventOf(saved)).isEqualTo("2026-05-01|하루|앞마당");
        }

        @Test
        @DisplayName("종료일이 시작일보다 앞서면 400이고 종료일 칸의 오류로 알린다")
        void create_endBeforeStart_isRejectedAtEndField() {
            // When
            MockHttpServletResponse response = create(editor(), eventRequest("2026-04-08", "2026-04-07", "대강당"));

            // Then
            JsonNode error = JSON.readTree(response.getContentAsByteArray())
                    .get("errors")
                    .get(0);
            assertThat(List.of(String.valueOf(response.getStatus()), error.get("field")
                    .asString(),
                    error.get("message")
                            .asString()))
                    .containsExactly("400", "endsOn", "종료일은 시작일과 같거나 시작일보다 뒤여야 합니다. 종료일을 다시 입력해 주세요.");
        }

        @Test
        @DisplayName("종료일이 시작일과 같으면 저장된다")
        void create_endEqualsStart_isSaved() {
            // When
            int status = create(editor(), eventRequest("2026-04-08", "2026-04-08", "대강당")).getStatus();

            // Then
            assertThat(status).isEqualTo(201);
        }

        @Test
        @DisplayName("시작일이나 장소가 없거나 장소가 100자를 넘으면 400이고 그 칸의 오류로 알린다")
        void create_missingOrLongField_isRejectedAtField() {
            // Given
            AdminBrowser editor = editor();
            Map<String, Object> noStart = eventRequest("2026-04-08", null, "대강당");
            noStart.remove("startsOn");

            // When
            List<String> fields = new ArrayList<>();
            for (Map<String, Object> request : List.of(noStart, eventRequest("2026-04-08", null, " "),
                    eventRequest("2026-04-08", null, "가".repeat(101)))) {
                MockHttpServletResponse response = create(editor, request);
                fields.add(response.getStatus() + " " + JSON.readTree(response.getContentAsByteArray())
                        .get("errors")
                        .get(0)
                        .get("field")
                        .asString());
            }

            // Then
            assertThat(fields).containsExactly("400 startsOn", "400 venue", "400 venue");
        }

        @Test
        @DisplayName("상세의 첫 HTML과 RSS 요약에 날짜와 장소가 이름과 함께 실린다")
        void event_firstHtmlAndFeed_nameDatesAndVenue() throws Exception {
            // Given
            long id = createPublished(editor(), eventRequest("2026-04-08", "2026-04-09", "대강당"));

            // When
            String page = html(ExamplePostPublicPages.LIST_PATH + "/" + id);
            String feed = html(ExamplePostPublicPages.LIST_PATH + "/rss.xml");

            // Then
            assertThat(page).contains("<p>행사 날짜: 2026. 4. 8. ~ 2026. 4. 9.</p>", "<p>장소: 대강당</p>");
            assertThat(feed).contains("행사 날짜: 2026. 4. 8. ~ 2026. 4. 9. / 장소: 대강당 / ");
        }

        @Test
        @DisplayName("영어 글의 첫 HTML에는 날짜와 장소의 이름이 영어로 실리고, 하루 행사는 날짜를 하나만 적는다")
        void event_englishFirstHtml_isLocalized() throws Exception {
            // Given
            assumeTrue(locales.locales()
                    .contains(Locale.ENGLISH), "영어를 켠 사이트에서만 검사합니다");
            Map<String, Object> request = eventRequest("2026-04-08", null, "Main hall");
            request.put("locale", "en");
            long id = createPublished(editor(), request);

            // When
            String page = html("/en" + ExamplePostPublicPages.LIST_PATH + "/" + id);

            // Then
            assertThat(page).contains("<p>Event dates: Apr 8, 2026</p>", "<p>Venue: Main hall</p>");
        }

        @Test
        @DisplayName("번역으로 만든 임시 글은 원문의 날짜와 장소를 이어받는다")
        void createTranslationDraft_event_isCopied() {
            // Given
            assumeTrue(locales.locales()
                    .contains(Locale.ENGLISH), "영어를 켠 사이트에서만 검사합니다");
            AdminBrowser editor = editor();
            JsonNode created = editor.json(create(editor, eventRequest("2026-04-08", "2026-04-09", "대강당")));

            // When
            long id = editor.json(editor.postJson("/api/admin/translations/" + ExamplePostFeature.TYPE + "/"
                    + created.get("id")
                            .asLong()
                    + "/drafts", "{\"locale\":\"en\",\"title\":\"Spring event\"}"))
                    .get("id")
                    .asLong();

            // Then
            assertThat(eventOf(editor.json(editor.get(ExamplePostAdminController.BASE + "/" + id))))
                    .isEqualTo("2026-04-08|2026-04-09|대강당");
        }
    }
}
