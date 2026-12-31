package dev.isaacwell.kasl.review;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.compliance.BusinessDays;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.sql.Date;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 근무 시간 외 판정의 휴일 표: 법정 공휴일 자동 추가, 최고관리자의 추가·삭제, 지난 날짜 삭제 거부, 해마다의 공휴일 확인.
 *
 * <p>
 * 테스트 시계의 처음은 2026-01-01 09:00(한국 시간)이다. 예약 작업은 꺼져 있으므로 테스트가 {@link WorkCalendar#syncPublicHolidays()}를 직접 부른다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class WorkCalendarTest {

    private static final String HOLIDAYS = "/api/admin/reviews/holidays";

    /** 2026-06-10 09:00(한국 시간). */
    private static final Instant JUNE = Instant.parse("2026-06-10T00:00:00Z");

    /** 2026-12-01 09:00(한국 시간): 해마다의 공휴일 확인 알림이 시작하는 날. */
    private static final Instant DECEMBER = Instant.parse("2026-12-01T00:00:00Z");

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private Settings settings;

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private MutableClock clock;

    @Autowired
    private WorkCalendar calendar;

    @Autowired
    private BusinessDays businessDays;

    @BeforeEach
    void cleanUp() {
        ReviewTestSupport.cleanUp(settings, ipAccess, clock);
    }

    private static MockHttpServletResponse addHoliday(AdminBrowser browser, String date, String kind, String name) {
        return browser.postJson(HOLIDAYS, ReviewTestSupport.json(ReviewTestSupport.body("date", date, "kind", kind,
                "name", name)));
    }

    private static JsonNode find(JsonNode list, String date) {
        for (JsonNode holiday : list.path("holidays")) {
            if (holiday.path("date")
                    .asString()
                    .equals(date)) {
                return holiday;
            }
        }
        throw new AssertionError("목록에 없는 날: " + date);
    }

    private static List<String> rows() {
        return ReviewTestSupport.db()
                .sql("SELECT holiday_on || ' ' || kind || ' ' || source || ' ' || coalesce(rule_key, name)"
                        + " FROM kasl.site_holiday ORDER BY holiday_on")
                .query((result, rowNumber) -> Objects.requireNonNull(result.getString(1)))
                .list();
    }

    private static void insertKaslRow(String date, String kind, String ruleKey) {
        ReviewTestSupport.db()
                .sql("INSERT INTO kasl.site_holiday (holiday_on, kind, source, rule_key) VALUES (:day, :kind, 'KASL', :key)")
                .param("day", Date.valueOf(LocalDate.parse(date)))
                .param("kind", kind)
                .param("key", ruleKey)
                .update();
    }

    private static long systemAuditCount(String action) {
        return ReviewTestSupport.db()
                .sql("""
                        SELECT count(*) FROM kasl_audit.audit_log
                        WHERE action = :action AND actor_type = 'SYSTEM' AND actor_name = 'holiday-rules'
                        """)
                .param("action", action)
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("영업일 계산 테스트")
    class BusinessDaysBeanTest {

        @Test
        @DisplayName("관리자가 등록한 임시공휴일은 영업일에서 빼고 자체 휴무일은 영업일로 센다")
        void add_registeredHolidays_skipsOnlyPublicOnes() {
            // Given: 12월 23일(수)부터 3영업일은 24, 28, 29일이다
            clock.set(JUNE);
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            int temporary = addHoliday(browser, "2026-12-24", "TEMPORARY", "임시공휴일").getStatus();
            int organization = addHoliday(browser, "2026-12-28", "ORGANIZATION", "창립기념일").getStatus();

            // When
            LocalDate last = businessDays.add(LocalDate.of(2026, 12, 23), 3, BusinessDays.Saturday.DAY_OFF);

            // Then
            assertThat(temporary + " " + organization + " " + last).isEqualTo("201 201 2026-12-30");
        }
    }

    @Nested
    @DisplayName("syncPublicHolidays 테스트")
    class SyncPublicHolidaysTest {

        @Test
        @DisplayName("올해(오늘부터)와 내년의 법정 공휴일을 넣고 넣은 날마다 자동 처리로 감사 로그를 남긴다")
        void syncPublicHolidays_newSite_insertsThisAndNextYear() {
            // When
            int changed = calendar.syncPublicHolidays();

            // Then
            assertThat(List.of(changed, rows().size(), (int) systemAuditCount("review.holiday.add"))).containsExactly(
                    46, 46, 46);
        }

        @Test
        @DisplayName("오늘 전의 날은 넣지 않는다: 지난 기록의 판정을 바꾸지 않는다")
        void syncPublicHolidays_midYear_startsFromToday() {
            // Given
            clock.set(JUNE);

            // When
            calendar.syncPublicHolidays();

            // Then
            assertThat(rows().get(0)).isEqualTo("2026-07-17 PUBLIC KASL constitution");
        }

        @Test
        @DisplayName("같은 날 두 번 돌아도 더 넣지 않고 감사 로그도 늘지 않는다")
        void syncPublicHolidays_twice_changesNothing() {
            // Given
            calendar.syncPublicHolidays();

            // When
            int changed = calendar.syncPublicHolidays();

            // Then
            assertThat(List.of(changed, (int) systemAuditCount("review.holiday.add"))).containsExactly(0, 46);
        }

        @Test
        @DisplayName("오늘 전의 KASL 행은 규칙과 달라도 고치거나 지우지 않는다")
        void syncPublicHolidays_pastRowDiffers_keepsIt() {
            // Given
            insertKaslRow("2026-01-02", "PUBLIC", "new-year");
            clock.set(JUNE);

            // When
            calendar.syncPublicHolidays();

            // Then
            assertThat(rows()).contains("2026-01-02 PUBLIC KASL new-year");
        }

        @Test
        @DisplayName("오늘 이후의 KASL 행이 바뀐 규칙과 다르면 고치고, 규칙에 없으면 지우고, 자동 처리로 감사 로그를 남긴다")
        void syncPublicHolidays_futureRowDiffers_recalculates() {
            // Given
            clock.set(JUNE);
            insertKaslRow("2026-12-24", "PUBLIC", "christmas");
            insertKaslRow("2026-12-25", "PUBLIC", "new-year");

            // When
            calendar.syncPublicHolidays();

            // Then
            assertThat(List.of(String.join(",", rows().stream()
                    .filter(row -> row.startsWith("2026-12"))
                    .toList()), String.valueOf(systemAuditCount("review.holiday.change")), String.valueOf(
                            systemAuditCount("review.holiday.remove"))))
                    .containsExactly(
                            "2026-12-25 PUBLIC KASL christmas", "1", "1");
        }

        @Test
        @DisplayName("최고관리자가 더한 날과 같은 날의 법정 공휴일은 넣지 않고 관리자의 행을 그대로 둔다")
        void syncPublicHolidays_adminRowOnSameDay_keepsAdminRow() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            addHoliday(browser, "2026-05-05", "ORGANIZATION", "가정의 날 휴무");

            // When
            calendar.syncPublicHolidays();

            // Then
            assertThat(rows()).contains("2026-05-05 ORGANIZATION ADMIN 가정의 날 휴무");
        }

        @Test
        @DisplayName("최고관리자가 더한 선거일에는 대체공휴일이 오지 않는다")
        void syncPublicHolidays_adminElectionOnSubstituteDay_movesSubstitute() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            addHoliday(browser, "2027-12-27", "ELECTION", "가상의 선거일");

            // When
            calendar.syncPublicHolidays();

            // Then
            assertThat(rows()).contains("2027-12-28 SUBSTITUTE KASL christmas");
        }
    }

    @Nested
    @DisplayName("offHours 테스트")
    class OffHoursTest {

        @Test
        @DisplayName("근무 시간 외 판정은 휴일 표를 읽는다: 넣기 전에는 법정 공휴일도 없다")
        void offHours_readsHolidayTable() {
            // Given
            List<LocalDate> before = new ArrayList<>(calendar.offHours()
                    .holidays());

            // When
            calendar.syncPublicHolidays();

            // Then
            assertThat(List.of(before.contains(LocalDate.of(2026, 3, 2)), calendar.offHours()
                    .holidays()
                    .contains(LocalDate.of(2026, 3, 2)))).containsExactly(false, true);
        }
    }

    @Nested
    @DisplayName("holidays 테스트")
    class HolidaysTest {

        @Test
        @DisplayName("목록에 KASL이 넣은 대체공휴일이 이름·종류·넣은 곳과 함께 있고 지울 수 없다")
        void holidays_afterSync_showsKindAndSource() {
            // Given
            calendar.syncPublicHolidays();
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode found = find(browser.json(browser.get(HOLIDAYS)), "2026-03-02");

            // Then
            assertThat(List.of(found.path("name")
                    .asString(),
                    found.path("kind")
                            .asString(),
                    found.path("source")
                            .asString(),
                    found.path("removable")
                            .asString()))
                    .containsExactly("대체공휴일(삼일절)", "SUBSTITUTE", "KASL",
                            "false");
        }
    }

    @Nested
    @DisplayName("add 테스트")
    class AddTest {

        @Test
        @DisplayName("재인증하지 않으면 휴일을 더할 수 없다")
        void add_withoutReauth_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = addHoliday(browser, "2026-05-15", "ORGANIZATION", "창립기념일");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("법정 공휴일과 같은 날은 더할 수 없다")
        void add_publicHoliday_isRejected() {
            // Given
            calendar.syncPublicHolidays();
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = addHoliday(browser, "2026-03-02", "TEMPORARY", "겹치는 날");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("법정 공휴일·대체공휴일 종류는 화면에서 더할 수 없다")
        void add_statutoryKind_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = addHoliday(browser, "2026-05-15", "PUBLIC", "창립기념일");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("더한 날의 종류가 감사 로그에 남는다")
        void add_organization_recordsKind() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            addHoliday(browser, "2026-05-15", "ORGANIZATION", "창립기념일");

            // Then
            assertThat(ReviewTestSupport.auditDetail("review.holiday.add", "holidayKind")).isEqualTo("ORGANIZATION");
        }
    }

    @Nested
    @DisplayName("remove 테스트")
    class RemoveTest {

        @Test
        @DisplayName("최고관리자가 더한 오늘 이후의 날은 지울 수 있고 감사 로그에 남는다")
        void remove_futureAdminDay_recordsAudit() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = browser.json(addHoliday(browser, "2026-05-15", "ORGANIZATION", "창립기념일"))
                    .path("id")
                    .asLong();

            // When
            MockHttpServletResponse response = browser.delete(HOLIDAYS + "/" + id);

            // Then
            assertThat(List.of(response.getStatus(), (int) ReviewTestSupport.auditCount("review.holiday.remove")))
                    .containsExactly(204, 1);
        }

        @Test
        @DisplayName("오늘 전의 날도 더한 그날(한국 시간)에는 지울 수 있다: 날짜를 잘못 적은 것을 바로잡는다")
        void remove_pastDayAddedToday_isAllowed() {
            // Given
            clock.set(JUNE);
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            JsonNode added = browser.json(addHoliday(browser, "2026-05-15", "ORGANIZATION", "창립기념일"));

            // When
            MockHttpServletResponse response = browser.delete(HOLIDAYS + "/" + added.path("id")
                    .asLong());

            // Then
            assertThat(List.of(added.path("removable")
                    .asBoolean(), response.getStatus(), rows().size(),
                    (int) ReviewTestSupport.auditCount(
                            "review.holiday.remove")))
                    .containsExactly(true, 204, 0, 1);
        }

        @Test
        @DisplayName("오늘 전의 날은 더한 날이 지나면 지울 수 없다")
        void remove_pastDayAddedYesterday_isConflict() {
            // Given
            clock.set(JUNE);
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = browser.json(addHoliday(browser, "2026-05-15", "ORGANIZATION", "창립기념일"))
                    .path("id")
                    .asLong();
            clock.set(JUNE.plus(Duration.ofDays(1)));
            AdminBrowser nextDay = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = nextDay.delete(HOLIDAYS + "/" + id);

            // Then
            boolean removable = find(nextDay.json(nextDay.get(HOLIDAYS)), "2026-05-15").path("removable")
                    .asBoolean();
            assertThat(List.of(response.getStatus(), removable, rows().size())).containsExactly(409, false, 1);
        }

        @Test
        @DisplayName("오늘 전의 날은 지울 수 없고 이유를 알린다(지난 기록의 판정이 바뀌지 않게)")
        void remove_pastDay_isConflict() {
            // Given
            clock.set(JUNE);
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = ReviewTestSupport.db()
                    .sql("""
                            INSERT INTO kasl.site_holiday
                                (holiday_on, kind, source, name, created_by_id, created_by_name, created_at)
                            VALUES ('2026-05-15', 'ORGANIZATION', 'ADMIN', '창립기념일', 1, '최고관리자', '2026-05-01T00:00:00Z')
                            RETURNING id
                            """)
                    .query(Long.class)
                    .single();

            // When
            MockHttpServletResponse response = browser.delete(HOLIDAYS + "/" + id);

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
            assertThat(browser.json(response)
                    .toString()).contains(
                            "지난 기록의 근무 시간 외 판정이 변경되지 않게");
            assertThat(rows()).hasSize(1);
        }

        @Test
        @DisplayName("KASL이 넣은 법정 공휴일은 오늘 이후여도 지울 수 없다")
        void remove_statutoryDay_isConflict() {
            // Given
            calendar.syncPublicHolidays();
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = find(browser.json(browser.get(HOLIDAYS)), "2027-12-25").path("id")
                    .asLong();

            // When
            MockHttpServletResponse response = browser.delete(HOLIDAYS + "/" + id);

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }
    }

    @Nested
    @DisplayName("alerts 테스트")
    class AlertsTest {

        @Test
        @DisplayName("12월에는 다음 해의 공휴일을 확인하라고 알린다")
        void alerts_december_asksNextYear() {
            // Given
            clock.set(DECEMBER);

            // When
            List<ReviewAlert> alerts = calendar.alerts();

            // Then
            assertThat(alerts).extracting(ReviewAlert::messageArguments)
                    .containsExactly(List.of("2027"));
        }

        @Test
        @DisplayName("2월부터 11월까지는 알리지 않는다")
        void alerts_june_isEmpty() {
            // Given
            clock.set(JUNE);

            // When
            List<ReviewAlert> alerts = calendar.alerts();

            // Then
            assertThat(alerts).isEmpty();
        }

        @Test
        @DisplayName("[확인함]을 누르면 알림이 사라지고 감사 로그는 한 번만 남는다")
        void alerts_afterConfirm_isEmpty() {
            // Given
            clock.set(DECEMBER);
            AdminBrowser browser = admins.loginAsSuperAdmin();
            String body = ReviewTestSupport.json(ReviewTestSupport.body("year", 2027));
            browser.postJson(HOLIDAYS + "/checks", body);
            browser.postJson(HOLIDAYS + "/checks", body);

            // When
            List<ReviewAlert> alerts = calendar.alerts();

            // Then
            assertThat(List.of(alerts.size(), (int) ReviewTestSupport.auditCount("review.holiday.check")))
                    .containsExactly(0, 1);
        }

        @Test
        @DisplayName("올해나 내년이 아닌 해는 확인할 수 없다")
        void confirmYear_otherYear_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.postJson(HOLIDAYS + "/checks", ReviewTestSupport.json(
                    ReviewTestSupport.body("year", 2030)));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }
    }
}
