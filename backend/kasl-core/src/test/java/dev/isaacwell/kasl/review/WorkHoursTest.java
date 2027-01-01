package dev.isaacwell.kasl.review;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.review.internal.AccessAnomalyQueries;
import dev.isaacwell.kasl.review.internal.WorkHours;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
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
 * 근무 시간 외 판정에 쓰는 근무 시간 이력과 계정별 제외: 요일별 판정, 지난 기간은 그때의 기준, 이미 적용된 기준의 삭제 거부, 모든 계정의 판정 끄기와 계정 제외, 감사 로그.
 *
 * <p>
 * 시계는 2026-06-10(수) 09:00(한국 시간)에 둔다. 판정할 로그인 기록은 superuser 연결로 원하는 시각에 넣고, 접속기록 점검과 같은
 * SQL({@link AccessAnomalyQueries})로 센다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class WorkHoursTest {

    private static final String WORK_HOURS = "/api/admin/reviews/work-hours";

    /** 2026-06-10 수요일 09:00(한국 시간). */
    private static final Instant JUNE = Instant.parse("2026-06-10T00:00:00Z");

    /** 2026-06-06 토요일 12:00(한국 시간): 기준을 바꾸기 전의 주말. */
    private static final Instant SATURDAY_BEFORE = Instant.parse("2026-06-06T03:00:00Z");

    /** 2026-06-13 토요일 12:00(한국 시간): 기준을 바꾼 뒤의 주말. */
    private static final Instant SATURDAY_AFTER = Instant.parse("2026-06-13T03:00:00Z");

    /** 2026-06-27 토요일 12:00(한국 시간). */
    private static final Instant SATURDAY_LATER = Instant.parse("2026-06-27T03:00:00Z");

    /** 2026-06-15 월요일 08:30(한국 시간). */
    private static final Instant MONDAY_EARLY = Instant.parse("2026-06-14T23:30:00Z");

    private static final Instant PERIOD_FROM = Instant.parse("2026-05-31T15:00:00Z");

    private static final Instant PERIOD_TO = Instant.parse("2026-06-30T15:00:00Z");

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private Settings settings;

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private MutableClock clock;

    @Autowired
    private AccessAnomalyQueries queries;

    @Autowired
    private WorkCalendar calendar;

    @Autowired
    private WorkHours workHours;

    @BeforeEach
    void cleanUp() {
        ReviewTestSupport.cleanUp(settings, ipAccess, clock);
        clock.set(JUNE);
    }

    /** 그 관리자의 로그인 기록을 그 시각으로 넣는다. */
    private static void createLogin(long adminId, Instant at) {
        ReviewTestSupport.db()
                .sql("""
                        INSERT INTO kasl_audit.audit_log (occurred_at, actor_type, actor_id, actor_name, channel, action)
                        VALUES (:at, 'ADMIN', :id, '시험 관리자', 'UI', 'auth.login')
                        """)
                .param("at", Timestamp.from(at))
                .param("id", adminId)
                .update();
    }

    private long offHoursLogins() {
        return queries.countOffHoursLogins(PERIOD_FROM, PERIOD_TO);
    }

    private static Map<String, @Nullable Object> day(String day, String start, String end) {
        return ReviewTestSupport.body("day", day, "start", start, "end", end);
    }

    private static List<Map<String, @Nullable Object>> weekdays(String start, String end) {
        List<Map<String, @Nullable Object>> days = new ArrayList<>();
        for (String name : List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY")) {
            days.add(day(name, start, end));
        }
        return days;
    }

    private static MockHttpServletResponse change(AdminBrowser browser, String effectiveOn, boolean enabled,
            @Nullable String reason, List<Map<String, @Nullable Object>> days) {
        return browser.postJson(WORK_HOURS, ReviewTestSupport.json(ReviewTestSupport.body("effectiveOn", effectiveOn,
                "enabled", enabled, "reason", reason, "holidaysOff", true, "days", days)));
    }

    private static MockHttpServletResponse exempt(AdminBrowser browser, long adminId, String reason) {
        return browser.postJson(WORK_HOURS + "/exemptions", ReviewTestSupport.json(ReviewTestSupport.body("adminId",
                adminId, "reason", reason)));
    }

    private static long versionCount() {
        return ReviewTestSupport.db()
                .sql("SELECT count(*) FROM kasl.work_hours")
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("page 테스트")
    class PageTest {

        @Test
        @DisplayName("처음 기준은 설정 파일의 값이다: 월~금 09:00~18:00, 토·일 쉼, 휴일 쉼")
        void page_initial_usesConfigValues() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode current = browser.json(browser.get(WORK_HOURS))
                    .path("current");

            // Then
            assertThat(List.of(current.path("source")
                    .asString(),
                    current.path("days")
                            .size(),
                    current.path("days")
                            .path(0)
                            .path("start")
                            .asString(),
                    current.path("days")
                            .path(4)
                            .path("end")
                            .asString(),
                    current.path("holidaysOff")
                            .asString()))
                    .containsExactly("CONFIG", 5, "09:00", "18:00",
                            "true");
        }

        @Test
        @DisplayName("최고관리자가 아니면 볼 수 없다")
        void page_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get(WORK_HOURS);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("change 테스트")
    class ChangeTest {

        @Test
        @DisplayName("재인증하지 않으면 기준을 바꿀 수 없다")
        void change_withoutReauth_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = change(browser, "2026-06-10", true, null, weekdays("08:00", "17:00"));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("요일별 근무 시간으로 판정한다: 토요일에 근무하면 토요일 낮은 근무 시간 외가 아니고, 월요일 08:30은 근무 시간 외다")
        void change_saturdayWork_judgesByDay() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long adminId = browser.admin()
                    .id();
            List<Map<String, @Nullable Object>> days = weekdays("09:00", "18:00");
            days.add(day("SATURDAY", "10:00", "14:00"));
            change(browser, "2026-06-10", true, null, days);
            createLogin(adminId, SATURDAY_AFTER);
            createLogin(adminId, MONDAY_EARLY);

            // When
            long count = offHoursLogins();

            // Then
            assertThat(count).isEqualTo(1);
        }

        @Test
        @DisplayName("지난 기간은 그때의 기준으로 판정한다: 바꾸기 전의 토요일은 그대로 근무 시간 외다")
        void change_history_keepsPastJudgment() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long adminId = browser.admin()
                    .id();
            createLogin(adminId, SATURDAY_BEFORE);
            createLogin(adminId, SATURDAY_AFTER);
            List<Map<String, @Nullable Object>> days = weekdays("09:00", "18:00");
            days.add(day("SATURDAY", "09:00", "18:00"));

            // When
            MockHttpServletResponse response = change(browser, "2026-06-10", true, null, days);

            // Then
            assertThat(List.of(response.getStatus(), (int) offHoursLogins(), (int) versionCount(),
                    (int) ReviewTestSupport.auditCount("review.work-hours.change"))).containsExactly(201, 1, 2, 2);
        }

        @Test
        @DisplayName("앞날부터 적용하는 기준은 그날 0시부터 판정에 쓴다")
        void change_futureDate_appliesFromThatDay() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long adminId = browser.admin()
                    .id();
            createLogin(adminId, SATURDAY_AFTER);
            createLogin(adminId, SATURDAY_LATER);
            List<Map<String, @Nullable Object>> days = weekdays("09:00", "18:00");
            days.add(day("SATURDAY", "09:00", "18:00"));

            // When
            change(browser, "2026-06-20", true, null, days);

            // Then
            assertThat(offHoursLogins()).isEqualTo(1);
        }

        @Test
        @DisplayName("적용 시작일이 오늘 전이면 거부한다")
        void change_pastDate_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = change(browser, "2026-06-09", true, null, weekdays("09:00", "18:00"));

            // Then
            assertThat(List.of(response.getStatus(), (int) versionCount())).containsExactly(400, 0);
        }

        @Test
        @DisplayName("시작이 끝보다 늦은 근무 시간은 거부한다")
        void change_startAfterEnd_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = change(browser, "2026-06-10", true, null, weekdays("18:00", "09:00"));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("모든 계정의 판정을 끌 때 사유가 없으면 거부한다")
        void change_disableWithoutReason_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = change(browser, "2026-06-10", false, " ", weekdays("09:00", "18:00"));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("모든 계정의 판정을 끄면 그 뒤의 기록만 근무 시간 외가 아니고, 사유가 감사 로그에 남는다")
        void change_disable_stopsJudgmentFromThen() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long adminId = browser.admin()
                    .id();
            createLogin(adminId, SATURDAY_BEFORE);
            createLogin(adminId, SATURDAY_AFTER);

            // When
            change(browser, "2026-06-10", false, "24시간 상담 운영", weekdays("09:00", "18:00"));

            // Then
            assertThat(List.of(String.valueOf(offHoursLogins()), String.valueOf(ReviewTestSupport.auditDetail(
                    "review.work-hours.change", "reason")))).containsExactly("1", "24시간 상담 운영");
        }

        @Test
        @DisplayName("오늘 날짜의 기준은 저장한 시각부터다")
        void change_today_startsNow() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            JsonNode saved = browser.json(change(browser, "2026-06-10", true, null, weekdays("09:00", "18:00")));

            // Then
            assertThat(saved.path("effectiveFrom")
                    .asString()).isEqualTo("2026-06-10T00:00:00Z");
        }
    }

    @Nested
    @DisplayName("remove 테스트")
    class RemoveTest {

        @Test
        @DisplayName("앞으로 적용될 기준은 지울 수 있고 감사 로그에 남는다")
        void remove_scheduled_recordsAudit() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = browser.json(change(browser, "2026-07-01", true, null, weekdays("08:00", "17:00")))
                    .path("id")
                    .asLong();

            // When
            MockHttpServletResponse response = browser.delete(WORK_HOURS + "/" + id);

            // Then
            assertThat(List.of(response.getStatus(), (int) versionCount(), (int) ReviewTestSupport.auditCount(
                    "review.work-hours.cancel"))).containsExactly(204, 1, 1);
        }

        @Test
        @DisplayName("이미 적용된 기준은 지울 수 없고 이유를 알린다(지난 기록의 판정이 바뀌지 않게)")
        void remove_applied_isConflict() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = browser.json(change(browser, "2026-06-10", true, null, weekdays("08:00", "17:00")))
                    .path("id")
                    .asLong();

            // When
            MockHttpServletResponse response = browser.delete(WORK_HOURS + "/" + id);

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
            assertThat(browser.json(response)
                    .toString()).contains("지난 기록의 근무 시간 외 판정이 변경되지 않게");
        }

        @Test
        @DisplayName("기본값(설정 파일에서 온 처음 기준)은 지울 수 없다")
        void remove_initial_isConflict() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            change(browser, "2026-07-01", true, null, weekdays("08:00", "17:00"));
            long initial = ReviewTestSupport.db()
                    .sql("SELECT id FROM kasl.work_hours WHERE source = 'CONFIG'")
                    .query(Long.class)
                    .single();

            // When
            MockHttpServletResponse response = browser.delete(WORK_HOURS + "/" + initial);

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }
    }

    @Nested
    @DisplayName("exempt 테스트")
    class ExemptTest {

        @Test
        @DisplayName("뺀 계정의 뺀 뒤 기록만 근무 시간 외가 아니고, 다른 계정과 뺀 앞·다시 판정한 뒤의 기록은 그대로다")
        void exempt_thenEnd_judgesByPeriod() {
            // Given
            clock.set(SATURDAY_AFTER);
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            TestAdmin shift = admins.createAdmin("test:VIEW");
            TestAdmin other = admins.createAdmin("test:VIEW");
            createLogin(shift.id(), SATURDAY_BEFORE);
            createLogin(shift.id(), SATURDAY_AFTER.plus(Duration.ofMinutes(1)));
            createLogin(other.id(), SATURDAY_AFTER.plus(Duration.ofMinutes(1)));
            createLogin(shift.id(), SATURDAY_AFTER.plus(Duration.ofMinutes(10)));
            long id = browser.json(exempt(browser, shift.id(), "야간 교대 근무"))
                    .path("id")
                    .asLong();
            clock.advance(Duration.ofMinutes(5));
            browser.reauthenticate();

            // When
            MockHttpServletResponse ended = browser.post(WORK_HOURS + "/exemptions/" + id + "/end");

            // Then
            assertThat(List.of(ended.getStatus(), (int) offHoursLogins(), (int) ReviewTestSupport.auditCount(
                    "review.work-hours.exempt"), (int) ReviewTestSupport.auditCount("review.work-hours.exempt-end")))
                    .containsExactly(200, 3, 1, 1);
        }

        @Test
        @DisplayName("사유가 없으면 뺄 수 없다")
        void exempt_withoutReason_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            TestAdmin shift = admins.createAdmin("test:VIEW");

            // When
            MockHttpServletResponse response = exempt(browser, shift.id(), "");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("이미 뺀 계정은 다시 뺄 수 없다")
        void exempt_twice_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            TestAdmin shift = admins.createAdmin("test:VIEW");
            exempt(browser, shift.id(), "야간 교대 근무");

            // When
            MockHttpServletResponse response = exempt(browser, shift.id(), "다시");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("재인증하지 않으면 계정을 뺄 수 없다")
        void exempt_withoutReauth_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            TestAdmin shift = admins.createAdmin("test:VIEW");

            // When
            MockHttpServletResponse response = exempt(browser, shift.id(), "야간 교대 근무");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("offHours 테스트")
    class OffHoursTest {

        @Test
        @DisplayName("자바의 판정(contains)이 SQL과 같다: 기준 변경 이력과 제외를 따른다")
        void offHours_contains_matchesHistory() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            List<Map<String, @Nullable Object>> days = weekdays("09:00", "18:00");
            days.add(day("SATURDAY", "09:00", "18:00"));
            change(browser, "2026-06-10", true, null, days);
            TestAdmin shift = admins.createAdmin("test:VIEW");
            exempt(browser, shift.id(), "야간 교대 근무");

            // When
            AuditLogQuery.OffHours offHours = calendar.offHours();

            // Then
            assertThat(List.of(offHours.contains(SATURDAY_BEFORE, null), offHours.contains(SATURDAY_AFTER, null),
                    offHours.contains(MONDAY_EARLY, null), offHours.contains(MONDAY_EARLY, shift.id())))
                    .containsExactly(true, false, true, false);
        }
    }

    @Nested
    @DisplayName("policyFact 테스트")
    class PolicyFactTest {

        @Test
        @DisplayName("지금 적용 중인 기준을 내부 관리계획 8호에 가져올 사실로 적는다: 근무 요일의 시간과 휴일 판정")
        void policyFact_currentRule_listsWorkDays() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            change(browser, "2026-06-10", true, null, weekdays("09:00", "18:00"));

            // When
            String fact = workHours.policyFact();

            // Then
            assertThat(fact).isEqualTo("mon=09:00-18:00,tue=09:00-18:00,wed=09:00-18:00,thu=09:00-18:00,"
                    + "fri=09:00-18:00;holidays-off");
        }

        @Test
        @DisplayName("모든 계정의 판정을 끄면 off로 적는다")
        void policyFact_disabled_isOff() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            change(browser, "2026-06-10", false, "24시간 상담 운영", weekdays("09:00", "18:00"));

            // When
            String fact = workHours.policyFact();

            // Then
            assertThat(fact).isEqualTo("off");
        }
    }

    @Nested
    @DisplayName("summary 테스트")
    class SummaryTest {

        @Test
        @DisplayName("접속기록 점검 화면에 기간에 판정에서 뺀 계정 수와 모든 계정의 판정을 끈 상태가 보인다")
        void summary_showsExemptionsAndDisabled() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            TestAdmin shift = admins.createAdmin("test:VIEW");
            exempt(browser, shift.id(), "야간 교대 근무");
            change(browser, "2026-06-10", false, "24시간 상담 운영", weekdays("09:00", "18:00"));
            clock.advance(Duration.ofMinutes(10));

            // When
            JsonNode workHours = browser.json(browser.get(ReviewTestSupport.ACCESS
                    + "/summary?from=2026-06-01T00:00:00Z&to=2026-06-10T00:05:00Z"))
                    .path("thresholds")
                    .path("workHours");

            // Then
            assertThat(List.of(workHours.path("enabled")
                    .asString(),
                    workHours.path("reason")
                            .asString(),
                    workHours.path("disabledInPeriod")
                            .asString(),
                    workHours.path("changedInPeriod")
                            .asString(),
                    workHours.path("exemptedAccounts")
                            .asString()))
                    .containsExactly("false", "24시간 상담 운영", "true",
                            "true", "1");
        }
    }
}
