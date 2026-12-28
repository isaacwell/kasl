package dev.isaacwell.kasl.maintenance;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.maintenance.internal.MaintenanceNotice;
import dev.isaacwell.kasl.maintenance.internal.MaintenanceNoticeLayoutData;
import dev.isaacwell.kasl.maintenance.internal.MaintenanceNoticeView;
import dev.isaacwell.kasl.maintenance.internal.MaintenanceSchedules;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.web.InitialData;
import dev.isaacwell.kasl.web.PublicPageRequest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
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
 * 시스템 점검 예정 안내: 최고관리자가 일정 하나를 적고·고치고·지우며 모두 감사 로그에 남는다. 공개 API와 모든 공개 페이지의 첫 HTML은 시작 72시간 전(기본값)부터 끝 예정 시각 전까지만 안내를
 * 낸다.
 */
// 언어 둘을 켠 설정이 필요하다. 앱을 하나 더 띄우지 않게 첫 HTML 테스트와 같은 설정(같은 앱 컨텍스트)을 쓴다.
@KaslIntegrationTest(classes = TestApplication.class, properties = {
        "kasl.frontend.manifest=classpath:fixtures/first-html/kasl-manifest.json", "kasl.i18n.locales=ko,en",
        "kasl.admin.path=/mgr-test01", "kasl.seo.indexing=true"})
class MaintenanceScheduleTest {

    private static final String BASE = "/api/admin/maintenance-schedule";

    private static final String NOTICE = "/api/public/maintenance-notice";

    /** 테스트의 처음 시각(2026-01-01T00:00Z)에서 나흘 뒤 새벽 2시(한국 시간)에 시작해 두 시간 동안. */
    private static final Instant STARTS = Instant.parse("2026-01-04T17:00:00Z");

    private static final Instant ENDS = STARTS.plus(Duration.ofHours(2));

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MaintenanceSchedules schedules;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MaintenanceNoticeLayoutData layoutData;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        schedules.invalidate();
    }

    private static String body(Instant startsAt, Instant endsAt, @Nullable String reason, @Nullable Long version) {
        return bodyWith(startsAt, endsAt, reason == null ? "{}" : "{\"ko\":\"" + reason + "\"}", version);
    }

    /** 언어별 내용({@code reasons})을 JSON 그대로 받는 요청. */
    private static String bodyWith(Instant startsAt, Instant endsAt, String reasons, @Nullable Long version) {
        return "{\"startsAt\":\"" + startsAt + "\",\"endsAt\":\"" + endsAt + "\",\"reasons\":" + reasons
                + ",\"version\":" + version + "}";
    }

    private static long auditCount(String action) {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(Long.class)
                .single();
    }

    /** 일정을 API로 적고 버전을 돌려준다. */
    private long create(AdminBrowser admin) {
        MockHttpServletResponse response = admin.putJson(BASE, body(STARTS, ENDS, "서버 이전", null));
        assertThat(response.getStatus()).as("일정 적기")
                .isEqualTo(200);
        return admin.json(response)
                .get("version")
                .asLong();
    }

    private JsonNode publicNotice() {
        AdminBrowser visitor = admins.newBrowser();
        return visitor.json(visitor.get(NOTICE))
                .get("notice");
    }

    @Nested
    @DisplayName("save 테스트")
    class SaveTest {

        @Test
        @DisplayName("최고관리자가 적으면 일정과 안내 시작 시간(분)이 나오고 감사 로그에 남는다")
        void put_superAdmin_savesAndAudits() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            create(admin);
            JsonNode state = admin.json(admin.get(BASE));

            // Then
            assertThat(List.of(state.get("schedule")
                    .get("startsAt")
                    .asString(),
                    state.get("schedule")
                            .get("reasons")
                            .get("ko")
                            .asString(),
                    String.valueOf(state.get("schedule")
                            .get("ended")
                            .asBoolean()),
                    String.valueOf(state.get("leadTimeMinutes")
                            .asLong()),
                    String.valueOf(auditCount("maintenance.schedule.create"))))
                    .containsExactly(STARTS.toString(), "서버 이전", "false", "4320", "1");
        }

        @Test
        @DisplayName("적은 사람은 로그인 아이디가 아니라 그때의 관리자 표시 이름으로 남는다")
        void put_admin_recordsDisplayName() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String displayName = "테스트 " + admin.admin()
                    .username();

            // When
            create(admin);
            JsonNode state = admin.json(admin.get(BASE));

            // Then
            assertThat(state.get("schedule")
                    .get("updatedByName")
                    .asString()).isEqualTo(displayName);
        }

        @Test
        @DisplayName("고칠 때는 버전을 보내야 하고, 지난 버전이면 409, 맞으면 고치고 감사 로그에 남는다")
        void put_existing_requiresVersion() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            long version = create(admin);

            // When
            int withoutVersion = admin.putJson(BASE, body(STARTS, ENDS, "다른 내용", null))
                    .getStatus();
            int stale = admin.putJson(BASE, body(STARTS, ENDS, "다른 내용", version + 5))
                    .getStatus();
            MockHttpServletResponse updated = admin.putJson(BASE, body(STARTS, ENDS.plus(Duration.ofHours(1)), null,
                    version));

            // Then
            assertThat(List.of(withoutVersion, stale, updated.getStatus(), (int) auditCount(
                    "maintenance.schedule.update"),
                    admin.json(updated)
                            .get("reasons")
                            .isEmpty() ? 1 : 0))
                    .containsExactly(409, 409, 200, 1, 1);
        }

        @Test
        @DisplayName("지난 끝 시각, 뒤집힌 순서, 7일 넘는 기간, 긴 내용, 여러 줄 내용은 400이다")
        void put_invalid_returns400() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            Instant past = MutableClock.INITIAL.minus(Duration.ofHours(1));

            // When
            List<Integer> statuses = List.of(admin.putJson(BASE, body(past.minus(Duration.ofHours(1)), past, null,
                    null))
                    .getStatus(),
                    admin.putJson(BASE, body(ENDS, STARTS, null, null))
                            .getStatus(),
                    admin.putJson(BASE, body(STARTS, STARTS.plus(Duration.ofDays(8)), null, null))
                            .getStatus(),
                    admin.putJson(BASE, body(STARTS, ENDS, "가".repeat(101), null))
                            .getStatus(),
                    admin.putJson(BASE, body(STARTS, ENDS, "첫 줄\\n둘째 줄", null))
                            .getStatus());

            // Then
            assertThat(statuses).containsExactly(400, 400, 400, 400, 400);
        }

        @Test
        @DisplayName("내용의 오류는 그 언어의 칸에 붙고, 켜지 않은 언어의 내용은 받지 않는다")
        void put_invalidReason_pointsAtLocaleField() throws Exception {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse tooLong = admin.putJson(BASE, bodyWith(STARTS, ENDS, "{\"ko\":\"서버 이전\",\"en\":\""
                    + "a".repeat(101) + "\"}", null));
            MockHttpServletResponse unknown = admin.putJson(BASE, bodyWith(STARTS, ENDS, "{\"fr\":\"Serveur\"}", null));

            // Then
            assertThat(tooLong.getStatus() + " " + unknown.getStatus()).isEqualTo("400 400");
            assertThat(tooLong.getContentAsString(StandardCharsets.UTF_8)).contains("\"field\":\"reasons.en\"");
        }

    }

    @Nested
    @DisplayName("delete 테스트")
    class DeleteTest {

        @Test
        @DisplayName("지우면 204이고 감사 로그에 남으며, 없는데 지우면 404다")
        void delete_removesAndAudits() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            create(admin);

            // When
            int first = admin.delete(BASE)
                    .getStatus();
            int second = admin.delete(BASE)
                    .getStatus();

            // Then
            assertThat(List.of(first, second, (int) auditCount("maintenance.schedule.delete"), admin.json(admin.get(
                    BASE))
                    .get("schedule")
                    .isNull() ? 1 : 0))
                    .containsExactly(204, 404, 1, 1);
        }

    }

    @Nested
    @DisplayName("관리 API 권한 테스트")
    class AccessTest {

        @Test
        @DisplayName("최고관리자가 아니면 메뉴 권한이 있어도 403이다")
        void api_notSuperAdmin_returns403() {
            // Given
            AdminBrowser admin = admins.loginWith("redirect:VIEW", "redirect:CREATE", "redirect:DELETE");

            // When
            List<Integer> statuses = List.of(admin.get(BASE)
                    .getStatus(),
                    admin.putJson(BASE, body(STARTS, ENDS, null, null))
                            .getStatus(),
                    admin.delete(BASE)
                            .getStatus());

            // Then
            assertThat(statuses).containsExactly(403, 403, 403);
        }
    }

    @Nested
    @DisplayName("notice 테스트")
    class NoticeTest {

        @Test
        @DisplayName("시작 72시간 전부터 끝 예정 전까지만 나온다")
        void notice_onlyWithinWindow() {
            // Given
            create(admins.loginAsSuperAdmin());

            // When
            boolean early = publicNotice().isNull();
            clock.set(STARTS.minus(Duration.ofDays(3)));
            schedules.invalidate();
            JsonNode lead = publicNotice();
            clock.set(ENDS.minusSeconds(1));
            schedules.invalidate();
            boolean during = !publicNotice().isNull();
            clock.set(ENDS);
            schedules.invalidate();
            boolean after = publicNotice().isNull();

            // Then
            assertThat(List.of(String.valueOf(early), lead.get("endsAt")
                    .asString(),
                    lead.get("reason")
                            .asString(),
                    String.valueOf(during), String.valueOf(after)))
                    .containsExactly("true", ENDS.toString(), "서버 이전", "true", "true");
        }

        @Test
        @DisplayName("내용은 그 언어의 것만 나오고, 적지 않은 언어에는 일시만 나온다(다른 언어의 글로 대신하지 않는다)")
        void notice_reason_onlyOfRequestedLocale() {
            // Given
            clock.set(STARTS.minus(Duration.ofHours(1)));
            AdminBrowser admin = admins.loginAsSuperAdmin();
            AdminBrowser visitor = admins.newBrowser();
            long version = create(admin);

            // When
            JsonNode missing = visitor.json(visitor.get(NOTICE + "?locale=en"))
                    .get("notice");
            admin.putJson(BASE, bodyWith(STARTS, ENDS, "{\"ko\":\"서버 이전\",\"en\":\"Server move\"}", version));
            JsonNode english = visitor.json(visitor.get(NOTICE + "?locale=en"))
                    .get("notice");
            JsonNode korean = publicNotice();

            // Then
            assertThat(List.of(missing.get("startsAt")
                    .asString() + " "
                    + missing.get("reason")
                            .isNull(),
                    english.get("reason")
                            .asString(),
                    korean.get("reason")
                            .asString()))
                    .containsExactly(STARTS + " true", "Server move", "서버 이전");
        }

        @Test
        @DisplayName("고치거나 지우면 캐시를 기다리지 않고 바로 바뀐다")
        void notice_changesImmediatelyAfterWrite() {
            // Given
            clock.set(STARTS.minus(Duration.ofHours(1)));
            AdminBrowser admin = admins.loginAsSuperAdmin();
            boolean before = publicNotice().isNull();

            // When
            create(admin);
            boolean shown = !publicNotice().isNull();
            admin.delete(BASE);
            boolean gone = publicNotice().isNull();

            // Then
            assertThat(List.of(before, shown, gone)).containsExactly(true, true, true);
        }
    }

    @Nested
    @DisplayName("layoutData 테스트")
    class LayoutDataTest {

        private List<InitialData> layoutOf(Locale locale, boolean defaultLocale) {
            return layoutData.layoutData(new PublicPageRequest("/", Map.of(), locale, defaultLocale, Map.of()));
        }

        @Test
        @DisplayName("안내 기간이면 첫 HTML에 언어를 붙인 공개 API 주소와 안내를 싣는다")
        void layoutData_withinWindow_hasNotice() {
            // Given
            clock.set(STARTS.minus(Duration.ofHours(1)));
            create(admins.loginAsSuperAdmin());

            // When
            List<InitialData> korean = layoutOf(Locale.KOREAN, true);
            List<InitialData> english = layoutOf(Locale.ENGLISH, false);

            // Then
            assertThat(List.of(korean.getFirst()
                    .url(),
                    english.getFirst()
                            .url(),
                    String.valueOf(((MaintenanceNoticeView) korean.getFirst()
                            .data()).notice()),
                    String.valueOf(((MaintenanceNoticeView) english.getFirst()
                            .data()).notice())))
                    .containsExactly(NOTICE, NOTICE + "?locale=en",
                            String.valueOf(new MaintenanceNotice(STARTS, ENDS, "서버 이전")),
                            String.valueOf(new MaintenanceNotice(STARTS, ENDS, null)));
        }

        @Test
        @DisplayName("안내 기간이 아니거나 일정이 없으면 싣지 않는다")
        void layoutData_outsideWindow_isEmpty() {
            // Given
            boolean none = layoutOf(Locale.KOREAN, true).isEmpty();
            create(admins.loginAsSuperAdmin());

            // When
            boolean early = layoutOf(Locale.KOREAN, true).isEmpty();

            // Then
            assertThat(List.of(none, early)).containsExactly(true, true);
        }
    }
}
