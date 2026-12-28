package dev.isaacwell.kasl.settings;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.AccessSettings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestSettings;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.time.Duration;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

/**
 * 사이트 설정 API: 키 정의에 따른 권한·재인증·사유 검사, 언어별 값, 동시 수정, 되돌리기, 감사 기록.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class SettingApiTest {

    private static final String BASE = "/api/admin/settings";

    private static final AtomicInteger TEST_COUNTER = new AtomicInteger();

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private Settings settings;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        // DB를 직접 비웠으므로 앞선 테스트가 설정 캐시에 남긴 값이 보이지 않게, 테스트마다 캐시 유효 시간보다 뒤의 시각에서 시작한다.
        clock.set(MutableClock.INITIAL.plus(Duration.ofHours(TEST_COUNTER.incrementAndGet())));
    }

    private static String path(SettingKey<?> key) {
        return BASE + "/" + key.name();
    }

    private static List<String> keysOf(AdminBrowser browser, MockHttpServletResponse response) {
        List<String> keys = new ArrayList<>();
        for (JsonNode item : browser.json(response)) {
            keys.add(item.path("key")
                    .asString());
        }
        return keys;
    }

    private static JsonNode itemOf(AdminBrowser browser, MockHttpServletResponse response, SettingKey<?> key) {
        for (JsonNode item : browser.json(response)) {
            if (key.name()
                    .equals(item.path("key")
                            .asString())) {
                return item;
            }
        }
        throw new AssertionError("목록에 키가 없습니다: " + key.name());
    }

    private static MockHttpServletResponse deleteJson(AdminBrowser browser, String path, String body) {
        return browser.perform(MockMvcRequestBuilders.delete(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private static long auditCount(String targetId) {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'setting.change' AND target_id = :id")
                .param("id", targetId)
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("최고관리자에게는 코어와 사이트의 키가 모두 나온다")
        void list_superAdmin_returnsAllKeys() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(BASE);

            // Then
            assertThat(keysOf(browser, response)).contains(SiteSettings.SITE_NAME.name(),
                    SiteSettings.AI_CRAWLERS.name(), SiteSettings.GOOGLE_SITE_VERIFICATION.name(),
                    SiteSettings.NAVER_SITE_VERIFICATION.name(), TestSettings.CONTACT_PHONE.name(),
                    "kasl.access.admin-domestic-only", "kasl.account-review.dates");
        }

        @Test
        @DisplayName("코드만 쓰는 내부 키는 목록에 나오지 않는다")
        void list_internalKey_isHidden() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(BASE);

            // Then
            assertThat(keysOf(browser, response)).doesNotContain(SiteSettings.AI_CRAWLERS_EDGE_PENDING.name());
        }

        @Test
        @DisplayName("일반 관리자에게는 자기 권한으로 바꿀 수 있는 키만 나온다")
        void list_permissionHolder_returnsOnlyChangeableKeys() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW", "test:UPDATE");

            // When
            MockHttpServletResponse response = browser.get(BASE);

            // Then
            assertThat(keysOf(browser, response)).containsExactly(TestSettings.CONTACT_PHONE.name());
        }

        @Test
        @DisplayName("권한이 없는 관리자에게는 빈 목록이다")
        void list_withoutPermission_returnsEmpty() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get(BASE);

            // Then
            assertThat(keysOf(browser, response)).isEmpty();
        }

        @Test
        @DisplayName("로그인하지 않으면 401이다")
        void list_anonymous_isUnauthorized() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.get(BASE);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("키의 정의가 함께 나온다: 표시 이름, 형식, 고를 값, 재인증·사유 필요 여부")
        void list_item_describesKeyDefinition() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode item = itemOf(browser, browser.get(BASE), SiteSettings.AI_CRAWLERS);

            // Then
            assertThat(List.of(item.path("label")
                    .asString(),
                    item.path("format")
                            .asString(),
                    item.path("options")
                            .toString(),
                    item.path("superAdminOnly")
                            .toString(),
                    item.path("requiresReauth")
                            .toString(),
                    item.path("requiresReason")
                            .toString(),
                    item.path("defaultValue")
                            .toString()))
                    .containsExactly("AI 크롤러", "enum", "[\"BLOCK\",\"ALLOW\"]", "true", "true", "true",
                            "\"BLOCK\"");
        }

        @Test
        @DisplayName("꼭 채울 키는 목록에 required로 나오고 나머지는 아니다")
        void list_requiredKey_isMarkedRequired() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(BASE);

            // Then
            assertThat(List.of(itemOf(browser, response, SiteSettings.SITE_NAME).path("required")
                    .asBoolean(),
                    itemOf(browser, response, SiteSettings.GOOGLE_SITE_VERIFICATION).path("required")
                            .asBoolean()))
                    .containsExactly(true, false);
        }

        @Test
        @DisplayName("키마다 들어가는 묶음(탭)의 이름, 풀린 제목, 순서가 나온다")
        void list_item_carriesGroup() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode group = itemOf(browser, browser.get(BASE), SiteSettings.AI_CRAWLERS).path("group");

            // Then
            assertThat(List.of(group.path("id")
                    .asString(),
                    group.path("title")
                            .asString(),
                    group.path("order")
                            .asInt()))
                    .containsExactly("search", "검색·AI 수집", 200);
        }

        @Test
        @DisplayName("묶음을 붙이지 않은 키는 맨 뒤의 \"기타\" 묶음에 들어간다")
        void list_keyWithoutGroup_isInOtherGroup() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode group = itemOf(browser, browser.get(BASE), TestSettings.CONTACT_PHONE).path("group");

            // Then
            assertThat(List.of(group.path("id")
                    .asString(),
                    group.path("title")
                            .asString(),
                    group.path("order")
                            .asInt()))
                    .containsExactly("other", "기타", Integer.MAX_VALUE);
        }

        @Test
        @DisplayName("사이트가 만든 묶음은 그대로 나오고, 제목 문구가 없으면 묶음 이름이 제목이다")
        void list_siteGroupWithoutMessage_fallsBackToId() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode group = itemOf(browser, browser.get(BASE), TestSettings.FOOTER_TEXT).path("group");

            // Then
            assertThat(List.of(group.path("id")
                    .asString(),
                    group.path("title")
                            .asString(),
                    group.path("order")
                            .asInt()))
                    .containsExactly("test-site", "test-site", 600);
        }

        @Test
        @DisplayName("문구가 없는 키의 표시 이름은 키 이름이고 안내는 null이다")
        void list_keyWithoutMessage_fallsBackToKeyName() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode item = itemOf(browser, browser.get(BASE), TestSettings.CONTACT_PHONE);

            // Then
            assertThat(item.path("label")
                    .asString() + " "
                    + item.path("help")
                            .isNull())
                    .isEqualTo("test.contact-phone true");
        }

        @Test
        @DisplayName("저장된 값이 없는 칸은 기본값과 버전 0으로 나온다")
        void list_nothingStored_returnsDefaultCell() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode item = itemOf(browser, browser.get(BASE), TestSettings.CONTACT_PHONE);

            // Then
            assertThat(item.path("values")
                    .toString())
                    .isEqualTo("[{\"locale\":null,\"value\":\"02-000-0000\",\"stored\":false,\"version\":0,"
                            + "\"updatedAt\":null,\"summary\":null}]");
        }

        @Test
        @DisplayName("언어별 값을 갖는 키는 켠 언어마다 칸이 하나씩 나온다")
        void list_localizedKey_returnsCellPerLocale() {
            // Given
            settings.set(SiteSettings.SITE_NAME, "ko", "시험 사이트", SettingChange.withoutReason());
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode item = itemOf(browser, browser.get(BASE), SiteSettings.SITE_NAME);

            // Then
            assertThat(item.path("values")
                    .path(0)
                    .path("locale")
                    .asString() + "="
                    + item.path("values")
                            .path(0)
                            .path("value")
                            .asString())
                    .isEqualTo("ko=시험 사이트");
        }
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateTest {

        @Test
        @DisplayName("값을 바꾸면 저장되고 버전이 1이 된다")
        void update_validValue_storesWithVersionOne() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW", "test:UPDATE");

            // When
            MockHttpServletResponse response = browser.putJson(path(TestSettings.CONTACT_PHONE),
                    "{\"value\":\"02-123-4567\"}");

            // Then
            assertThat(browser.json(response)
                    .path("values")
                    .path(0)
                    .toString())
                    .startsWith("{\"locale\":null,\"value\":\"02-123-4567\",\"stored\":true,\"version\":1,");
        }

        @Test
        @DisplayName("바꾼 값은 설정 저장소에서 바로 읽힌다")
        void update_validValue_isReadableFromStore() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW", "test:UPDATE");

            // When
            browser.putJson(path(TestSettings.CONTACT_PHONE), "{\"value\":\"02-123-4567\"}");

            // Then
            assertThat(settings.get(TestSettings.CONTACT_PHONE)).isEqualTo("02-123-4567");
        }

        @Test
        @DisplayName("변경은 감사 로그에 남는다")
        void update_validValue_recordsAudit() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW", "test:UPDATE");

            // When
            browser.putJson(path(TestSettings.CONTACT_PHONE), "{\"value\":\"02-123-4567\"}");

            // Then
            assertThat(auditCount(TestSettings.CONTACT_PHONE.name())).isEqualTo(1);
        }

        @Test
        @DisplayName("최고관리자 전용 키를 일반 관리자가 바꾸면 403이다")
        void update_superAdminKeyByRegularAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW", "test:UPDATE")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = browser.putJson(path(SiteSettings.SITE_NAME),
                    "{\"value\":\"바꾼 이름\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("키가 요구하는 권한이 없는 관리자가 바꾸면 403이다")
        void update_withoutKeyPermission_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.putJson(path(TestSettings.CONTACT_PHONE),
                    "{\"value\":\"02-123-4567\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("재인증이 필요한 키를 재인증 없이 바꾸면 403 reauth-required다")
        void update_reauthKeyWithoutReauth_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.putJson(path(SiteSettings.AI_CRAWLERS),
                    "{\"value\":\"ALLOW\",\"reason\":\"고객사 요청\"}");

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .path("code")
                    .asString()).isEqualTo("403 reauth-required");
        }

        @Test
        @DisplayName("재인증 없이 거부된 변경은 저장되지 않는다")
        void update_reauthKeyWithoutReauth_storesNothing() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            browser.putJson(path(SiteSettings.AI_CRAWLERS), "{\"value\":\"ALLOW\",\"reason\":\"고객사 요청\"}");

            // Then
            assertThat(settings.find(SiteSettings.AI_CRAWLERS, null)
                    .stored()).isFalse();
        }

        @Test
        @DisplayName("전용 API로만 바꾸는 키(관리자 접속은 국내 IP만)는 재인증을 했어도 409 setting-read-only다")
        void update_readOnlyKey_isRejectedAsReadOnly() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = browser.putJson(path(AccessSettings.ADMIN_DOMESTIC_ONLY),
                    "{\"value\":false,\"reason\":\"자기 잠김 검사를 건너뛰려는 요청\"}");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .path("code")
                    .asString())).containsExactly("409", "setting-read-only");
        }

        @Test
        @DisplayName("전용 API로만 바꾸는 키를 범용 API로 바꾸려 해도 값은 그대로다")
        void update_readOnlyKey_storesNothing() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            boolean before = settings.get(AccessSettings.ADMIN_DOMESTIC_ONLY);

            // When
            browser.putJson(path(AccessSettings.ADMIN_DOMESTIC_ONLY), "{\"value\":" + !before + ",\"reason\":\"시험\"}");

            // Then
            assertThat(settings.get(AccessSettings.ADMIN_DOMESTIC_ONLY)).isEqualTo(before);
        }

        @Test
        @DisplayName("전용 API로만 바꾸는 키는 기본값으로 되돌리기도 409 setting-read-only다")
        void reset_readOnlyKey_isRejectedAsReadOnly() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = deleteJson(browser, path(AccessSettings.ADMIN_DOMESTIC_ONLY),
                    "{\"reason\":\"시험\"}");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .path("code")
                    .asString())).containsExactly("409", "setting-read-only");
        }

        @Test
        @DisplayName("전용 API로만 바꾸는 키는 목록에 readOnly로 나온다")
        void list_readOnlyKey_isMarkedReadOnly() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode item = itemOf(browser, browser.get(BASE), AccessSettings.ADMIN_DOMESTIC_ONLY);

            // Then
            assertThat(item.path("readOnly")
                    .asBoolean()).isTrue();
        }

        @Test
        @DisplayName("재인증을 한 최고관리자는 재인증이 필요한 키를 바꿀 수 있다")
        void update_reauthKeyAfterReauth_succeeds() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = browser.putJson(path(SiteSettings.AI_CRAWLERS),
                    "{\"value\":\"ALLOW\",\"reason\":\"고객사 요청\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("사유가 필요한 키를 사유 없이 바꾸면 400이고 reason 항목의 오류다")
        void update_reasonKeyWithoutReason_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = browser.putJson(path(SiteSettings.AI_CRAWLERS),
                    "{\"value\":\"ALLOW\"}");

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString()).isEqualTo("400 reason");
        }

        @Test
        @DisplayName("형식이 다른 값은 400이고 value 항목의 오류다")
        void update_wrongFormat_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = browser.putJson(path(SiteSettings.AI_CRAWLERS),
                    "{\"value\":\"MAYBE\",\"reason\":\"고객사 요청\"}");

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString()).isEqualTo("400 value");
        }

        @Test
        @DisplayName("키의 검증을 통과하지 못한 값은 400이다")
        void update_failsValidator_isRejected() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW", "test:UPDATE");

            // When
            MockHttpServletResponse response = browser.putJson(path(TestSettings.CONTACT_PHONE),
                    "{\"value\":\"  \"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("값이 없는 요청은 400이다")
        void update_withoutValue_isRejected() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW", "test:UPDATE");

            // When
            MockHttpServletResponse response = browser.putJson(path(TestSettings.CONTACT_PHONE), "{}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("법정 기준보다 느슨한 값은 400이다")
        void update_looserThanCompliance_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            String looser = Period.ofMonths(2)
                    .toString();

            // When
            MockHttpServletResponse response = browser.putJson(path(TestSettings.ACCESS_REVIEW_INTERVAL),
                    "{\"value\":\"" + looser + "\",\"reason\":\"시험\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("언어를 주면 그 언어의 값만 바뀐다")
        void update_withLocale_changesOnlyThatLocale() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            settings.set(TestSettings.FOOTER_TEXT, "ko", "한국어 바닥글", SettingChange.withoutReason());

            // When
            browser.putJson(path(TestSettings.FOOTER_TEXT), "{\"value\":\"바꾼 바닥글\",\"locale\":\"ko\"}");

            // Then
            assertThat(settings.get(TestSettings.FOOTER_TEXT, "ko")).isEqualTo("바꾼 바닥글");
        }

        @Test
        @DisplayName("켜지 않은 언어를 주면 400이고 locale 항목의 오류다")
        void update_unknownLocale_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.putJson(path(TestSettings.FOOTER_TEXT),
                    "{\"value\":\"글\",\"locale\":\"fr\"}");

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString()).isEqualTo("400 locale");
        }

        @Test
        @DisplayName("언어별 값을 갖지 않는 키에 언어를 주면 400이다")
        void update_localeOnPlainKey_isRejected() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW", "test:UPDATE");

            // When
            MockHttpServletResponse response = browser.putJson(path(TestSettings.CONTACT_PHONE),
                    "{\"value\":\"02-123-4567\",\"locale\":\"ko\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("화면이 읽은 버전과 지금 버전이 다르면 409다")
        void update_staleVersion_isConflict() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW", "test:UPDATE");
            browser.putJson(path(TestSettings.CONTACT_PHONE), "{\"value\":\"02-111-1111\",\"version\":0}");

            // When
            MockHttpServletResponse response = browser.putJson(path(TestSettings.CONTACT_PHONE),
                    "{\"value\":\"02-222-2222\",\"version\":0}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("정의되지 않은 키는 404다")
        void update_unknownKey_isNotFound() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = browser.putJson(BASE + "/test.unregistered", "{\"value\":\"값\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("코드만 쓰는 내부 키는 최고관리자도 바꿀 수 없다(404)")
        void update_internalKey_isNotFound() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = browser
                    .putJson(path(SiteSettings.AI_CRAWLERS_EDGE_PENDING), "{\"value\":\"\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("reset 테스트")
    class ResetTest {

        @Test
        @DisplayName("되돌리면 저장된 값이 지워지고 기본값이 나온다")
        void reset_storedValue_returnsDefault() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW", "test:UPDATE");
            browser.putJson(path(TestSettings.CONTACT_PHONE), "{\"value\":\"02-123-4567\"}");

            // When
            MockHttpServletResponse response = browser.delete(path(TestSettings.CONTACT_PHONE));

            // Then
            assertThat(browser.json(response)
                    .path("values")
                    .path(0)
                    .toString())
                    .isEqualTo("{\"locale\":null,\"value\":\"02-000-0000\",\"stored\":false,\"version\":0,"
                            + "\"updatedAt\":null,\"summary\":null}");
        }

        @Test
        @DisplayName("되돌린 것도 감사 로그에 남는다")
        void reset_storedValue_recordsAudit() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW", "test:UPDATE");
            browser.putJson(path(TestSettings.CONTACT_PHONE), "{\"value\":\"02-123-4567\"}");

            // When
            browser.delete(path(TestSettings.CONTACT_PHONE));

            // Then
            assertThat(auditCount(TestSettings.CONTACT_PHONE.name())).isEqualTo(2);
        }

        @Test
        @DisplayName("사유가 필요한 키는 본문의 사유와 함께 되돌린다")
        void reset_reasonKeyWithReason_succeeds() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            browser.putJson(path(SiteSettings.AI_CRAWLERS), "{\"value\":\"ALLOW\",\"reason\":\"고객사 요청\"}");

            // When
            deleteJson(browser, path(SiteSettings.AI_CRAWLERS), "{\"reason\":\"다시 차단\"}");

            // Then
            assertThat(settings.find(SiteSettings.AI_CRAWLERS, null)
                    .stored()).isFalse();
        }

        @Test
        @DisplayName("사유가 필요한 키를 사유 없이 되돌리면 400이다")
        void reset_reasonKeyWithoutReason_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            browser.putJson(path(SiteSettings.AI_CRAWLERS), "{\"value\":\"ALLOW\",\"reason\":\"고객사 요청\"}");

            // When
            MockHttpServletResponse response = browser.delete(path(SiteSettings.AI_CRAWLERS));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("권한이 없는 관리자가 되돌리면 403이다")
        void reset_withoutPermission_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.delete(path(TestSettings.CONTACT_PHONE));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("화면이 읽은 버전과 지금 버전이 다르면 409다")
        void reset_staleVersion_isConflict() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW", "test:UPDATE");
            browser.putJson(path(TestSettings.CONTACT_PHONE), "{\"value\":\"02-123-4567\"}");

            // When
            MockHttpServletResponse response = deleteJson(browser, path(TestSettings.CONTACT_PHONE),
                    "{\"version\":7}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }
    }

    /** 꼭 채울 값(사이트 이름)과 길이 한도. */
    @Nested
    @DisplayName("required·max-length 테스트")
    class RequiredTest {

        private JsonNode firstError(AdminBrowser browser, MockHttpServletResponse response) {
            assertThat(response.getStatus()).isEqualTo(400);
            return browser.json(response)
                    .path("errors")
                    .path(0);
        }

        @Test
        @DisplayName("꼭 채울 값의 기본 언어 값은 비울 수 없다(공백만 있어도)")
        void update_blankRequiredDefaultLocale_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            settings.set(SiteSettings.SITE_NAME, "ko", "시험 사이트", SettingChange.withoutReason());

            // When
            JsonNode error = firstError(browser,
                    browser.putJson(path(SiteSettings.SITE_NAME), "{\"value\":\"  \",\"locale\":\"ko\"}"));

            // Then
            assertThat(List.of(error.path("field")
                    .asString(),
                    error.path("message")
                            .asString(),
                    settings.get(SiteSettings.SITE_NAME)))
                    .containsExactly("value", "값을 입력해 주세요. 꼭 필요한 설정입니다.", "시험 사이트");
        }

        @Test
        @DisplayName("글 값은 앞뒤 공백을 빼고 저장한다")
        void update_paddedText_isStripped() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            browser.putJson(path(SiteSettings.SITE_NAME), "{\"value\":\" 시험 사이트  \",\"locale\":\"ko\"}");

            // Then
            assertThat(settings.get(SiteSettings.SITE_NAME)).isEqualTo("시험 사이트");
        }

        @Test
        @DisplayName("기본값이 빈 꼭 채울 값은 기본 언어에서 기본값으로 되돌릴 수 없다")
        void reset_requiredWithoutDefault_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            settings.set(SiteSettings.SITE_NAME, "ko", "시험 사이트", SettingChange.withoutReason());

            // When
            JsonNode error = firstError(browser,
                    deleteJson(browser, path(SiteSettings.SITE_NAME), "{\"locale\":\"ko\"}"));

            // Then
            assertThat(List.of(error.path("message")
                    .asString(), settings.get(SiteSettings.SITE_NAME)))
                    .containsExactly("값을 입력해 주세요. 꼭 필요한 설정입니다.", "시험 사이트");
        }

        @Test
        @DisplayName("한도를 넘은 값은 몇 자까지인지 알린다")
        void update_tooLong_tellsLimit() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode name = firstError(browser, browser.putJson(path(SiteSettings.SITE_NAME),
                    "{\"value\":\"" + "가".repeat(101) + "\",\"locale\":\"ko\"}"));
            JsonNode verification = firstError(browser, browser.putJson(path(SiteSettings.GOOGLE_SITE_VERIFICATION),
                    "{\"value\":\"" + "a".repeat(201) + "\"}"));

            // Then
            assertThat(List.of(name.path("message")
                    .asString(),
                    verification.path("message")
                            .asString()))
                    .containsExactly("100자 안으로 입력해 주세요.", "200자 안으로 입력해 주세요.");
        }
    }

    @Nested
    @DisplayName("updateForm 테스트")
    class UpdateFormTest {

        private static final String FORM = BASE + "/forms/" + TestSettings.LIMITS_FORM.id();

        @Test
        @DisplayName("묶음 폼은 두 값을 사유 하나로 함께 저장하고 감사 기록은 키마다 남는다")
        void updateForm_validValues_storesBothAndAuditsPerKey() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.putJson(FORM,
                    "{\"values\":{\"test.limit-a\":4,\"test.limit-b\":6},\"versions\":{},\"reason\":\"부하 조정\"}");

            // Then
            assertThat(List.of(response.getStatus(), settings.get(TestSettings.LIMIT_A),
                    settings.get(TestSettings.LIMIT_B), auditCount(TestSettings.LIMIT_A.name()),
                    auditCount(TestSettings.LIMIT_B.name()))).containsExactly(200, 4L, 6L, 1L, 1L);
        }

        @Test
        @DisplayName("한 칸이 범위를 벗어나면 그 키 이름을 칸으로 400이고 다른 칸도 저장하지 않는다")
        void updateForm_oneValueOutOfRange_rejectsAll() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.putJson(FORM,
                    "{\"values\":{\"test.limit-a\":4,\"test.limit-b\":11},\"versions\":{},\"reason\":\"부하 조정\"}");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString(), Long.toString(settings.get(TestSettings.LIMIT_A))))
                    .containsExactly("400", "test.limit-b", "3");
        }

        @Test
        @DisplayName("사유가 필요한 폼을 사유 없이 저장하면 사유 칸으로 400이다")
        void updateForm_withoutReason_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.putJson(FORM,
                    "{\"values\":{\"test.limit-a\":4,\"test.limit-b\":6},\"versions\":{}}");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString())).containsExactly("400", "reason");
        }

        @Test
        @DisplayName("폼에 없는 키를 보내면 400이다")
        void updateForm_unknownKey_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.putJson(FORM,
                    "{\"values\":{\"test.limit-a\":4,\"test.limit-b\":6,\"test.contact-phone\":\"1\"},"
                            + "\"versions\":{},\"reason\":\"부하 조정\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("화면이 읽은 뒤 다른 사람이 바꿨으면 409다")
        void updateForm_staleVersion_isConflict() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.putJson(FORM,
                    "{\"values\":{\"test.limit-a\":4,\"test.limit-b\":6},\"versions\":{\"test.limit-a\":5},"
                            + "\"reason\":\"부하 조정\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("없는 폼이면 404다")
        void updateForm_unknownForm_isNotFound() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.putJson(BASE + "/forms/no-such-form",
                    "{\"values\":{},\"versions\":{},\"reason\":\"사유\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("묶음 폼의 키는 한 키씩 바꾸는 API로는 바꿀 수 없다")
        void update_formKeyAlone_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.putJson(path(TestSettings.LIMIT_A),
                    "{\"value\":4,\"reason\":\"부하 조정\"}");

            // Then
            assertThat(response.getStatus()).isNotEqualTo(200);
        }

        @Test
        @DisplayName("목록의 항목에 범위와 폼이 실린다")
        void list_formKey_carriesRangeAndForm() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode item = itemOf(browser, browser.get(BASE), TestSettings.LIMIT_A);

            // Then
            assertThat(List.of(item.path("min")
                    .asLong(),
                    item.path("max")
                            .asLong(),
                    item.path("form")
                            .path("id")
                            .asString(),
                    item.path("readOnly")
                            .asBoolean()))
                    .containsExactly(1L, 10L, "test-limits", true);
        }
    }
}
