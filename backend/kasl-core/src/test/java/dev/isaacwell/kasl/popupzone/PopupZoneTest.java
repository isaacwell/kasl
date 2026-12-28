package dev.isaacwell.kasl.popupzone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.test.TestImages;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 팝업존: 게시 기간에 따른 노출, 위치와 언어, 순서, 이미지, 링크 주소 검사, 휴지통, 권한.
 */
// 언어 둘을 켠 설정이 필요하다. 앱을 하나 더 띄우지 않게 첫 HTML 테스트와 같은 설정(같은 앱 컨텍스트)을 쓴다.
@KaslIntegrationTest(classes = TestApplication.class, properties = {
        "kasl.frontend.manifest=classpath:fixtures/first-html/kasl-manifest.json", "kasl.i18n.locales=ko,en",
        "kasl.admin.path=/mgr-test01", "kasl.seo.indexing=true"})
class PopupZoneTest {

    private static final String ADMIN = "/api/admin/popup-zone-items";

    private static final String PUBLIC = "/api/public/popup-zone";

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TestFiles testFiles;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private AdminBrowser editor() {
        return admins.loginWith("popup-zone:VIEW", "popup-zone:CREATE", "popup-zone:UPDATE", "popup-zone:DELETE");
    }

    private Map<String, Object> createRequest(String title) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("title", title);
        request.put("placement", "TOP");
        request.put("newWindow", false);
        request.put("startsAt", clock.instant()
                .toString());
        return request;
    }

    /** 글자가 든 포스터 이미지 카드의 요청. */
    private Map<String, Object> posterRequest(AdminBrowser browser, String title) {
        StoredFile file = testFiles.uploadImage("poster.jpg", TestImages.jpeg(800, 1200), "hero", null, browser.admin()
                .id());
        Map<String, Object> request = createRequest(title);
        request.put("image", Map.of("fileId", file.id(), "altState", "DESCRIBED", "alt", "가을 음악회 포스터",
                "longDescription", "가을 음악회 10월 3일 저녁 7시 대강당"));
        request.put("text", "무료로 관람합니다");
        return request;
    }

    private static JsonNode create(AdminBrowser browser, Map<String, Object> request) {
        MockHttpServletResponse response = browser.postJson(ADMIN, JSON.writeValueAsString(request));
        assertThat(response.getStatus()).as("등록 응답")
                .isEqualTo(201);
        return browser.json(response);
    }

    private List<String> publicTitles(String query) {
        AdminBrowser visitor = admins.newBrowser();
        List<String> titles = new ArrayList<>();
        for (JsonNode card : visitor.json(visitor.get(PUBLIC + query))) {
            titles.add(card.get("title")
                    .asString());
        }
        return titles;
    }

    @Nested
    @DisplayName("active 테스트")
    class ActiveTest {

        @Test
        @DisplayName("게시 기간 안의 공지는 공개 API에 나온다")
        void active_itemWithinPeriod_isListed() {
            // Given
            create(editor(), createRequest("휴관 안내"));

            // When
            List<String> titles = publicTitles("");

            // Then
            assertThat(titles).containsExactly("휴관 안내");
        }

        @Test
        @DisplayName("게시 시작 전의 공지는 나오지 않는다")
        void active_itemBeforeStart_isNotListed() {
            // Given
            Map<String, Object> request = createRequest("다음 주 공지");
            request.put("startsAt", clock.instant()
                    .plus(Duration.ofDays(7))
                    .toString());
            create(editor(), request);

            // When
            List<String> titles = publicTitles("");

            // Then
            assertThat(titles).isEmpty();
        }

        @Test
        @DisplayName("시작 시각이 되면 따로 손대지 않아도 나온다")
        void active_itemAtStart_becomesListed() {
            // Given
            Map<String, Object> request = createRequest("내일 공지");
            request.put("startsAt", clock.instant()
                    .plus(Duration.ofDays(1))
                    .toString());
            create(editor(), request);
            clock.advance(Duration.ofDays(1));

            // When
            List<String> titles = publicTitles("");

            // Then
            assertThat(titles).containsExactly("내일 공지");
        }

        @Test
        @DisplayName("끝 시각이 되면 자동으로 내려간다")
        void active_itemAtEnd_isNotListed() {
            // Given
            Map<String, Object> request = createRequest("오늘까지 공지");
            request.put("endsAt", clock.instant()
                    .plus(Duration.ofHours(6))
                    .toString());
            create(editor(), request);
            clock.advance(Duration.ofHours(6));

            // When
            List<String> titles = publicTitles("");

            // Then
            assertThat(titles).isEmpty();
        }

        @Test
        @DisplayName("위치를 주면 그 위치의 공지만 나온다")
        void active_placementFilter_returnsOnlyThatPlacement() {
            // Given
            AdminBrowser browser = editor();
            create(browser, createRequest("상단 공지"));
            Map<String, Object> left = createRequest("좌측 공지");
            left.put("placement", "LEFT");
            create(browser, left);

            // When
            List<String> titles = publicTitles("?placement=LEFT");

            // Then
            assertThat(titles).containsExactly("좌측 공지");
        }

        @Test
        @DisplayName("다른 언어의 공지는 섞이지 않는다")
        void active_otherLocale_isNotMixed() {
            // Given
            AdminBrowser browser = editor();
            create(browser, createRequest("한국어 공지"));
            Map<String, Object> english = createRequest("English notice");
            english.put("locale", "en");
            create(browser, english);

            // When
            List<List<String>> titles = List.of(publicTitles(""), publicTitles("?locale=en"));

            // Then
            assertThat(titles).containsExactly(List.of("한국어 공지"), List.of("English notice"));
        }

        @Test
        @DisplayName("관리자가 바꾼 순서대로 나온다")
        void active_afterReorder_followsNewOrder() {
            // Given
            AdminBrowser browser = editor();
            long first = create(browser, createRequest("첫째")).get("id")
                    .asLong();
            long second = create(browser, createRequest("둘째")).get("id")
                    .asLong();
            browser.putJson(ADMIN + "/order", "{\"ids\":[" + second + "," + first + "]}");

            // When
            List<String> titles = publicTitles("");

            // Then
            assertThat(titles).containsExactly("둘째", "첫째");
        }

        @Test
        @DisplayName("위치가 여럿이면 섞어 바꾼 순서가 위치마다 그대로 나오고, 위치를 주지 않으면 전체 순서로 나온다")
        void active_severalPlacements_keepOrderWithinEach() {
            // Given
            AdminBrowser browser = editor();
            Map<String, Long> ids = new LinkedHashMap<>();
            for (String title : List.of("TOP 하나", "LEFT 하나", "CONTENT 하나", "TOP 둘", "LEFT 둘")) {
                Map<String, Object> request = createRequest(title);
                request.put("placement", title.substring(0, title.indexOf(' ')));
                ids.put(title, create(browser, request).get("id")
                        .asLong());
            }
            List<String> order = List.of("LEFT 둘", "TOP 둘", "CONTENT 하나", "LEFT 하나", "TOP 하나");
            browser.putJson(ADMIN + "/order", JSON.writeValueAsString(Map.of("ids", order.stream()
                    .map(ids::get)
                    .toList())));

            // When
            List<List<String>> titles = List.of(publicTitles("?placement=TOP"), publicTitles("?placement=LEFT"),
                    publicTitles("?placement=CONTENT"), publicTitles(""));

            // Then
            assertThat(titles).containsExactly(List.of("TOP 둘", "TOP 하나"), List.of("LEFT 둘", "LEFT 하나"),
                    List.of("CONTENT 하나"), order);
        }

        @Test
        @DisplayName("삭제한 공지는 공개 API에서 사라지고 휴지통에 들어간다")
        void active_deletedItem_isNotListedAndGoesToTrash() {
            // Given
            AdminBrowser browser = editor();
            long id = create(browser, createRequest("지울 공지")).get("id")
                    .asLong();
            browser.delete(ADMIN + "/" + id);
            AdminBrowser superAdmin = admins.loginAsSuperAdmin();

            // When
            List<String> titles = publicTitles("");
            JsonNode trash = superAdmin.json(superAdmin.get("/api/admin/trash?type=popup-zone"));

            // Then
            assertThat(List.of(titles.toString(), trash.get("items")
                    .get(0)
                    .get("title")
                    .asString())).containsExactly("[]", "지울 공지");
        }

        @Test
        @DisplayName("값이 없는 항목은 생략하지 않고 null로 나간다")
        void active_cardWithoutOptionalValues_hasNulls() {
            // Given
            create(editor(), createRequest("제목만 있는 공지"));
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode card = visitor.json(visitor.get(PUBLIC))
                    .get(0);

            // Then
            assertThat(List.of(card.get("image")
                    .isNull(),
                    card.get("text")
                            .isNull(),
                    card.get("href")
                            .isNull(),
                    card.get("newWindow")
                            .asBoolean()))
                    .containsExactly(true, true, true, false);
        }

        @Test
        @DisplayName("이미지 카드의 이미지는 주소와 대체 텍스트가 든 PublicImage 모양으로 나간다")
        void active_cardWithImage_hasPublicImage() {
            // Given
            AdminBrowser browser = editor();
            StoredFile file = testFiles.uploadImage("banner.jpg", TestImages.jpeg(1600, 600), "hero", null,
                    browser.admin()
                            .id());
            Map<String, Object> request = createRequest("행사 안내");
            request.put("image", Map.of("fileId", file.id(), "altState", "DESCRIBED", "alt", "가을 음악회 포스터"));
            create(browser, request);
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode image = visitor.json(visitor.get(PUBLIC))
                    .get(0)
                    .get("image");

            // Then
            assertThat(List.of(image.get("alt")
                    .asString(),
                    String.valueOf(image.get("url")
                            .asString()
                            .isBlank()),
                    String.valueOf(image.has("variants")))).containsExactly("가을 음악회 포스터", "false", "true");
        }
    }

    @Nested
    @DisplayName("create 테스트")
    class CreateTest {

        @Test
        @DisplayName("등록하면 감사 로그에 남는다")
        void create_item_isAudited() {
            // Given
            AdminBrowser browser = editor();

            // When
            long id = create(browser, createRequest("휴관 안내")).get("id")
                    .asLong();

            // Then
            assertThat(auditCount("popup-zone.create", id)).isEqualTo(1);
        }

        @Test
        @DisplayName("끝 시각이 시작 시각보다 앞이면 400이다")
        void create_endBeforeStart_isRejected() {
            // Given
            AdminBrowser browser = editor();
            Map<String, Object> request = createRequest("기간이 틀린 공지");
            request.put("endsAt", clock.instant()
                    .minus(Duration.ofDays(1))
                    .toString());

            // When
            MockHttpServletResponse response = browser.postJson(ADMIN, JSON.writeValueAsString(request));

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString()).isEqualTo("400 endsAt");
        }

        @Test
        @DisplayName("포스터 카드는 이미지 내용을 옮긴 글을 이미지에, 짧은 글을 카드에 따로 내보낸다")
        void create_posterImage_publishesImageTextApartFromCardText() {
            // Given
            AdminBrowser browser = editor();
            create(browser, posterRequest(browser, "가을 음악회"));
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode card = visitor.json(visitor.get(PUBLIC))
                    .get(0);

            // Then
            assertThat(List.of(card.at("/image/longDescription")
                    .asString(),
                    card.get("text")
                            .asString()))
                    .containsExactly("가을 음악회 10월 3일 저녁 7시 대강당", "무료로 관람합니다");
        }

        @Test
        @DisplayName("조회 권한만 가진 관리자는 등록할 수 없다(403)")
        void create_withViewPermissionOnly_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("popup-zone:VIEW");

            // When
            MockHttpServletResponse response = browser.postJson(ADMIN,
                    JSON.writeValueAsString(createRequest("권한 없는 등록")));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("관리자 목록은 예정·게시 중·종료 상태를 함께 알려 준다")
        void list_items_haveState() {
            // Given
            AdminBrowser browser = editor();
            Map<String, Object> ended = createRequest("끝난 공지");
            ended.put("startsAt", clock.instant()
                    .minus(Duration.ofDays(3))
                    .toString());
            ended.put("endsAt", clock.instant()
                    .minus(Duration.ofDays(1))
                    .toString());
            create(browser, ended);
            create(browser, createRequest("게시 중인 공지"));
            Map<String, Object> scheduled = createRequest("예정된 공지");
            scheduled.put("startsAt", clock.instant()
                    .plus(Duration.ofDays(1))
                    .toString());
            create(browser, scheduled);

            // When
            List<String> states = new ArrayList<>();
            for (JsonNode item : browser.json(browser.get(ADMIN))) {
                states.add(item.get("state")
                        .asString());
            }

            // Then
            assertThat(states).containsExactly("ENDED", "ACTIVE", "SCHEDULED");
        }

        @Test
        @DisplayName("다른 관리자가 이미지 설명만 고친 공지를 옛 버전으로 수정하면 409다")
        void update_imageAltChangedByOther_isConflict() {
            // Given
            AdminBrowser browser = editor();
            Map<String, Object> request = posterRequest(browser, "음악회");
            JsonNode created = create(browser, request);
            String path = ADMIN + "/" + created.get("id")
                    .asLong();
            request.put("version", created.get("version")
                    .asLong());
            Map<String, Object> described = new LinkedHashMap<>(request);
            described.put("image", Map.of("fileId", created.at("/image/fileId")
                    .asString(), "altState", "DESCRIBED", "alt", "가을 음악회 포스터, 10월 3일"));
            int first = browser.putJson(path, JSON.writeValueAsString(described))
                    .getStatus();
            request.put("title", "늦게 고친 제목");

            // When
            int second = browser.putJson(path, JSON.writeValueAsString(request))
                    .getStatus();

            // Then
            assertThat(List.of(first, second)).containsExactly(200, 409);
        }

        @Test
        @DisplayName("옛 버전으로 수정하면 409다")
        void update_staleVersion_isConflict() {
            // Given
            AdminBrowser browser = editor();
            JsonNode created = create(browser, createRequest("휴관 안내"));
            Map<String, Object> request = createRequest("고친 제목");
            request.put("version", created.get("version")
                    .asLong() + 5);

            // When
            MockHttpServletResponse response = browser.putJson(ADMIN + "/" + created.get("id")
                    .asLong(), JSON.writeValueAsString(request));

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }
    }

    @Nested
    @DisplayName("normalizeHref 테스트")
    class NormalizeHrefTest {

        @ParameterizedTest
        @ValueSource(strings = {"/notices/12", "/en/events?page=2", "https://example.org/a?b=c"})
        @DisplayName("사이트 안의 경로와 https 주소는 받는다")
        void normalizeHref_siteOrHttpsAddress_isAccepted(String href) {
            // Given & When
            String normalized = PopupZone.normalizeHref(" " + href + " ");

            // Then
            assertThat(normalized).isEqualTo(href);
        }

        @ParameterizedTest
        @ValueSource(strings = {"javascript:alert(1)", "//evil.example.org/x", "http://example.org", "data:text/html,x",
                "https://user@example.org", "/a b", "/a\"onclick", "notices/12", "https:///nohost", "/a\\b"})
        @DisplayName("스크립트 주소, 다른 프로토콜, 따옴표나 공백이 든 주소는 거부한다")
        void normalizeHref_unsafeAddress_isRejected(String href) {
            // Given & When & Then
            assertThatThrownBy(() -> PopupZone.normalizeHref(href)).isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("빈 값은 주소 없음이다")
        void normalizeHref_blank_isNull() {
            // Given
            String href = "   ";

            // When
            @Nullable
            String normalized = PopupZone.normalizeHref(href);

            // Then
            assertThat(normalized).isNull();
        }
    }

    private static int auditCount(String action, long id) {
        return TestArticles.db()
                .sql("""
                        SELECT count(*) FROM kasl_audit.audit_log
                        WHERE action = :action AND target_type = 'popup-zone' AND target_id = :id
                        """)
                .param("action", action)
                .param("id", Long.toString(id))
                .query(Integer.class)
                .single();
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateTest {

        @Test
        @DisplayName("공지를 고쳐 저장하면 바뀐 제목과 위치로 공개 API에 나온다")
        void update_titleAndPlacement_isSavedAndListed() {
            // Given
            AdminBrowser browser = editor();
            JsonNode created = create(browser, createRequest("고치기 전 공지"));
            Map<String, Object> request = createRequest("고친 공지");
            request.put("placement", "LEFT");
            request.put("version", created.get("version")
                    .asLong());

            // When
            MockHttpServletResponse response = browser.putJson(ADMIN + "/" + created.get("id")
                    .asLong(), JSON.writeValueAsString(request));

            // Then
            assertThat(response.getStatus() + " " + publicTitles("?placement=LEFT") + " " + publicTitles(
                    "?placement=TOP")).isEqualTo("200 [고친 공지] []");
        }
    }

    @Nested
    @DisplayName("선언한 위치 테스트")
    class DeclaredPlacementTest {

        @Test
        @DisplayName("관리자 API가 사이트 화면에 있는 위치만 내려 준다")
        void placements_declared_areListed() {
            // Given
            AdminBrowser browser = editor();

            // When
            JsonNode placements = browser.json(browser.get(ADMIN + "/placements"));

            // Then
            assertThat(placements.toString()).isEqualTo("[\"TOP\",\"LEFT\",\"CONTENT\"]");
        }

        @Test
        @DisplayName("사이트 화면에 없는 위치로는 저장할 수 없고, 공개 API도 그 위치를 거부한다")
        void create_undeclaredPlacement_isRejected() throws Exception {
            // Given
            Map<String, Object> request = createRequest("오른쪽 공지");
            request.put("placement", "RIGHT");

            // When
            MockHttpServletResponse response = editor().postJson(ADMIN, JSON.writeValueAsString(request));
            int publicStatus = admins.newBrowser()
                    .get(PUBLIC + "?placement=RIGHT")
                    .getStatus();

            // Then
            assertThat(response.getStatus() + " " + publicStatus).isEqualTo("400 400");
            assertThat(response.getContentAsString(StandardCharsets.UTF_8)).contains("\"field\":\"placement\"")
                    .contains("이 사이트 화면에 없는 위치입니다.");
        }

        @Test
        @DisplayName("화면에서 없어진 위치의 공지는 목록이 알리고, 위치를 바꾸면 저장된다. 방문자에게는 나가지 않는다")
        void findAll_itemOnRemovedPlacement_isFlagged() {
            // Given
            AdminBrowser browser = editor();
            Map<String, Object> request = createRequest("옛 위치 공지");
            long id = create(browser, request).get("id")
                    .asLong();
            TestArticles.db()
                    .sql("UPDATE kasl.popup_zone_item SET placement = 'RIGHT' WHERE id = :id")
                    .param("id", id)
                    .update();

            // When
            JsonNode listed = browser.json(browser.get(ADMIN))
                    .get(0);
            List<String> shown = publicTitles("");
            request.put("version", listed.get("version")
                    .asLong());
            int moved = browser.putJson(ADMIN + "/" + id, JSON.writeValueAsString(request))
                    .getStatus();

            // Then
            assertThat(List.of(listed.get("placed")
                    .asBoolean(), shown, moved)).containsExactly(false, List.of(), 200);
        }
    }

    @Nested
    @DisplayName("휴지통 테스트")
    class TrashTest {

        private static final String TRASH = "/api/admin/trash";

        private long trashed(AdminBrowser browser, String title, String locale) {
            Map<String, Object> request = createRequest(title);
            request.put("locale", locale);
            long id = create(browser, request).get("id")
                    .asLong();
            browser.delete(ADMIN + "/" + id);
            return id;
        }

        @Test
        @DisplayName("공개 상태가 없는 종류임과 글의 언어가 목록에 나오고, 언어로 거를 수 있다")
        void list_popupItem_hasLocaleAndNotPublishable() {
            // Given
            AdminBrowser browser = editor();
            trashed(browser, "휴관 안내", "ko");
            trashed(browser, "Closed today", "en");

            // When
            JsonNode items = browser.json(browser.get(TRASH + "?type=popup-zone&locale=en"))
                    .get("items");

            // Then
            assertThat(items.size()).isEqualTo(1);
            assertThat(items.get(0)
                    .get("title")
                    .asString() + " "
                    + items.get(0)
                            .get("locale")
                            .asString()
                    + " " + items.get(0)
                            .get("publishable")
                            .asBoolean())
                    .isEqualTo("Closed today en false");
        }

        @Test
        @DisplayName("복구하면 게시 기간 안의 공지는 방문자에게 바로 다시 보인다")
        void restore_itemWithinPeriod_isListedAgain() {
            // Given
            AdminBrowser browser = editor();
            long id = trashed(browser, "휴관 안내", "ko");
            List<String> before = publicTitles("");

            // When
            browser.postJson(TRASH + "/popup-zone/" + id + "/restore", "{}");

            // Then
            assertThat(List.of(before, publicTitles(""))).containsExactly(List.of(), List.of("휴관 안내"));
        }
    }
}
