package dev.isaacwell.kasl.review;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.policy.PolicyAnswer;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import dev.isaacwell.kasl.review.internal.PrivacyTrainings;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.time.LocalDate;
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
 * 개인정보취급자 교육: 교육 일정, 관리자마다의 기한과 알림, 교육 기록, 사이트 공개 준비의 첫 교육. 시계는 2026-01-01에서 시작한다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PrivacyTrainingTest {

    private static final String TRAINING = "/api/admin/reviews/training";

    private static final String RECORDS = TRAINING + "/records";

    private static final String CHECKLIST = "/api/admin/dashboard/launch-checklist";

    private static final String DEFERRAL = "/api/admin/launch-checklist/steps/privacy-training/deferral";

    /** 개인정보를 다루는 메뉴의 권한. */
    private static final String PERSONAL_DATA = "test-archive:VIEW";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private PrivacyTrainings trainings;

    @Autowired
    private Settings settings;

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        ReviewTestSupport.cleanUp(settings, ipAccess, clock);
    }

    private static MockHttpServletResponse save(AdminBrowser browser, @Nullable String trainedOn,
            List<Long> accountIds, @Nullable String otherAudience, String summary) {
        return browser.postJson(RECORDS, ReviewTestSupport.json(ReviewTestSupport.body("trainedOn", trainedOn,
                "accountIds", accountIds, "otherAudience", otherAudience, "summary", summary)));
    }

    private static void saveFor(AdminBrowser browser, long... accountIds) {
        List<Long> ids = new ArrayList<>();
        for (long id : accountIds) {
            ids.add(id);
        }
        assertThat(save(browser, null, ids, null, "처리방침과 접속기록 점검 절차").getStatus()).as("교육 기록 저장")
                .isEqualTo(201);
    }

    private static MockHttpServletResponse changeSchedule(AdminBrowser browser, String interval, String firstTraining,
            String... methods) {
        return browser.putJson(TRAINING + "/schedule", ReviewTestSupport.json(ReviewTestSupport.body("interval",
                interval, "firstTraining", firstTraining, "methods", List.of(methods))));
    }

    /** 알림마다 "사유 사람 수 기한". */
    private List<String> alerts() {
        return trainings.alerts()
                .stream()
                .map(alert -> alert.reason() + " " + alert.count() + " " + alert.dueOn())
                .toList();
    }

    private static JsonNode person(AdminBrowser browser, long accountId) {
        for (JsonNode person : browser.json(browser.get(TRAINING))
                .path("people")) {
            if (person.path("accountId")
                    .asLong() == accountId) {
                return person;
            }
        }
        throw new AssertionError("교육 현황에 없는 계정입니다: " + accountId);
    }

    private static List<String> stepCodes(AdminBrowser browser) {
        return browser.json(browser.get(CHECKLIST))
                .path("steps")
                .valueStream()
                .map(step -> step.path("code")
                        .asString())
                .toList();
    }

    private static JsonNode step(AdminBrowser browser) {
        for (JsonNode step : browser.json(browser.get(CHECKLIST))
                .path("steps")) {
            if (step.path("code")
                    .asString()
                    .equals("privacy-training")) {
                return step;
            }
        }
        throw new AssertionError("사이트 공개 준비에 교육 단계가 없습니다");
    }

    /** 교육 기록의 보관 기간이 지나 야간 정리가 파기한 상태를 만든다. */
    private void purgeTrainingRecords() {
        clock.advance(Duration.ofDays(3660));
        ReviewTestSupport.db()
                .sql("DELETE FROM kasl_audit.privacy_training_attendee")
                .update();
        ReviewTestSupport.db()
                .sql("DELETE FROM kasl_audit.privacy_training")
                .update();
    }

    private void answerOperation(String choice) {
        settings.set(PolicyQuestions.ANSWERS, Map.of("plan-solo", new PolicyQuestions.Stored(PolicyAnswer.of(Map.of(
                "choice", choice)), 1, 1)), SettingChange.withoutReason());
    }

    @Nested
    @DisplayName("save 테스트")
    class SaveTest {

        @Test
        @DisplayName("교육받은 관리자를 계정에서 고르면 그때의 표시 이름과 적은 관리자가 기록에 남는다")
        void save_accounts_recordsNames() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            TestAdmin staff = admins.createAdmin(PERSONAL_DATA);

            // When
            JsonNode saved = browser.json(save(browser, "2025-12-20", List.of(browser.admin()
                    .id(), staff.id()), " 자원봉사자 2명 ", "처리방침과 접속기록 점검 절차"));

            // Then
            assertThat(List.of(saved.path("trainedOn")
                    .asString(),
                    saved.path("attendees")
                            .get(1)
                            .asString(),
                    saved.path("attendees")
                            .size(),
                    saved.path("otherAudience")
                            .asString(),
                    saved.path("recordedByName")
                            .asString()
                            .isEmpty()))
                    .containsExactly("2025-12-20", "테스트 " + staff.username(), 2, "자원봉사자 2명", false);
        }

        @Test
        @DisplayName("관리자 계정이 없는 대상만 적어도 저장한다")
        void save_otherAudienceOnly_isSaved() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = save(browser, null, List.of(), "자원봉사자 2명", "요약");

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
        }

        @Test
        @DisplayName("교육받은 관리자도 계정이 없는 대상도 없으면 저장하지 않는다")
        void save_nobody_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = save(browser, null, List.of(), " ", "요약");

            // Then
            assertThat(List.of(response.getStatus(), browser.json(response)
                    .toString()
                    .contains("accountIds"))).containsExactly(400, true);
        }

        @Test
        @DisplayName("없는 계정이 들어 있으면 저장하지 않는다")
        void save_unknownAccount_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = save(browser, null, List.of(999_999L), null, "요약");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("교육한 날짜가 오늘보다 뒤면 저장하지 않는다")
        void save_futureDate_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = save(browser, "2026-01-02", List.of(browser.admin()
                    .id()), null, "요약");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("최고관리자가 아니면 적을 수도 볼 수도 없다")
        void save_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith(PERSONAL_DATA);

            // When
            int write = save(browser, null, List.of(browser.admin()
                    .id()), null, "요약").getStatus();
            int read = browser.get(TRAINING)
                    .getStatus();

            // Then
            assertThat(List.of(write, read)).containsExactly(403, 403);
        }

        @Test
        @DisplayName("적은 사실이 감사 로그에 남고, 이름은 넣지 않는다")
        void save_valid_isAudited() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            saveFor(browser, browser.admin()
                    .id());

            // Then
            String detail = ReviewTestSupport.db()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = 'review.training.save'")
                    .query(String.class)
                    .single();
            assertThat(detail).contains("2026-01-01", "\"trained_admins\": 1")
                    .doesNotContain("테스트");
        }
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("계정의 이름이 바뀌어도 기록은 적은 때의 이름으로 읽힌다")
        void list_renamedAccount_keepsName() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            TestAdmin staff = admins.createAdmin(PERSONAL_DATA);
            saveFor(browser, staff.id());
            ReviewTestSupport.db()
                    .sql("UPDATE kasl.admin_user SET display_name = '바뀐 이름' WHERE id = :id")
                    .param("id", staff.id())
                    .update();

            // When
            JsonNode page = browser.json(browser.get(RECORDS));

            // Then
            assertThat(List.of(page.path("totalItems")
                    .asLong(),
                    page.path("items")
                            .get(0)
                            .path("attendees")
                            .get(0)
                            .asString()))
                    .containsExactly(1L, "테스트 " + staff.username());
        }
    }

    @Nested
    @DisplayName("alerts 테스트")
    class AlertsTest {

        @Test
        @DisplayName("교육 기록이 없는 관리자는 바로 알리고 이름을 적는다")
        void alerts_neverTrained_namesPeople() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();

            // When
            List<ReviewAlert> due = trainings.alerts();

            // Then
            assertThat(due).singleElement()
                    .satisfies(alert -> assertThat(List.of(alert.reason(), alert.messageArguments()))
                            .containsExactly("first-needed", List.of(1, "테스트 " + admin.username())));
        }

        @Test
        @DisplayName("새 관리자를 더하면 그 사람만 알리고, 교육받은 관리자로 기록하면 사라진다")
        void alerts_newAdmin_appearsUntilRecorded() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            saveFor(browser, browser.admin()
                    .id());
            List<String> before = alerts();

            // When
            TestAdmin added = admins.createAdmin(PERSONAL_DATA);
            List<String> afterAdding = alerts();
            saveFor(browser, added.id());
            List<String> afterTraining = alerts();

            // Then
            assertThat(List.of(before, afterAdding, afterTraining)).containsExactly(List.of(),
                    List.of("first-needed 1 null"), List.of());
        }

        @Test
        @DisplayName("초대만 받고 아직 설정하지 않은 관리자도 알린다: 개인정보를 다루기 전에 교육해야 한다")
        void alerts_invitedAdmin_isDue() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            saveFor(browser, browser.admin()
                    .id());
            admins.invite(browser.admin()
                    .roleId());

            // When
            List<String> due = alerts();

            // Then
            assertThat(due).containsExactly("first-needed 1 null");
        }

        @Test
        @DisplayName("개인정보를 다루는 메뉴의 권한이 없는 관리자와 정지된 관리자는 알리지 않는다")
        void alerts_noPersonalDataOrSuspended_isExcluded() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            saveFor(browser, browser.admin()
                    .id());
            TestAdmin editor = admins.createAdmin("test:VIEW");
            TestAdmin suspended = admins.createAdmin(PERSONAL_DATA);
            ReviewTestSupport.db()
                    .sql("UPDATE kasl.admin_user SET status = 'DISABLED' WHERE id = :id")
                    .param("id", suspended.id())
                    .update();

            // When
            List<String> due = alerts();

            // Then
            List<String> people = browser.json(browser.get(TRAINING))
                    .path("people")
                    .valueStream()
                    .map(person -> person.path("accountId")
                            .asLong() + " "
                            + person.path("handlesPersonalData")
                                    .asBoolean())
                    .toList();
            assertThat(List.of(due, people)).containsExactly(List.of(), List.of(browser.admin()
                    .id() + " true", editor.id() + " false"));
        }

        @Test
        @DisplayName("정기 교육은 기한 한 달 전부터 알리고, 1년이 지나면 기한이 지났다고 알린다")
        void alerts_yearly_noticesAMonthBefore() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            saveFor(browser, browser.admin()
                    .id());

            // When: 2026-11-30, 2026-12-01, 2027-01-01, 2027-01-02
            clock.advance(Duration.ofDays(333));
            List<String> dayBeforeNotice = alerts();
            clock.advance(Duration.ofDays(1));
            List<String> noticed = alerts();
            clock.advance(Duration.ofDays(31));
            List<String> onDueDay = alerts();
            clock.advance(Duration.ofDays(1));
            List<String> overdue = alerts();

            // Then
            assertThat(List.of(dayBeforeNotice, noticed, onDueDay, overdue)).containsExactly(List.of(),
                    List.of("soon 1 2027-01-01"), List.of("soon 1 2027-01-01"), List.of("overdue 1 2027-01-01"));
        }

        @Test
        @DisplayName("기한은 사람마다 센다: 한 사람만 다시 교육하면 다른 사람은 그대로 알린다")
        void alerts_perPerson_countsSeparately() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            TestAdmin staff = admins.createAdmin(PERSONAL_DATA);
            long id = browser.admin()
                    .id();
            save(browser, "2025-01-10", List.of(id, staff.id()), null, "작년 교육");

            // When
            List<String> both = alerts();
            saveFor(browser, id);
            List<String> one = alerts();

            // Then
            assertThat(List.of(both, one, person(browser, staff.id()).path("dueOn")
                    .asString())).containsExactly(List.of("soon 2 2026-01-10"), List.of("soon 1 2026-01-10"),
                            "2026-01-10");
        }

        @Test
        @DisplayName("교육 기록이 보관 기간이 지나 파기되면 첫 교육이라고 하지 않고, 새로 더한 관리자의 첫 교육과 따로 알린다")
        void alerts_recordsPurged_isNotFirstTraining() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            saveFor(browser, browser.admin()
                    .id());
            purgeTrainingRecords();
            admins.createAdmin(PERSONAL_DATA);

            // When
            List<String> due = alerts();

            // Then
            assertThat(due).containsExactly("no-record 1 null", "first-needed 1 null");
        }

        @Test
        @DisplayName("첫 교육의 기한을 정한 사이트도 교육 기록이 파기된 관리자에게는 계정을 만든 날부터 센 기한을 알리지 않는다")
        void alerts_recordsPurgedWithFirstDueDays_hasNoDueDate() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            changeSchedule(browser, "YEARLY", "WITHIN_7_DAYS", "ONLINE");
            saveFor(browser, browser.admin()
                    .id());
            purgeTrainingRecords();

            // When
            List<String> due = alerts();

            // Then
            assertThat(List.of(due, trainings.untrainedCount())).containsExactly(List.of("no-record 1 null"), 1);
        }

        @Test
        @DisplayName("이름은 다섯 명까지 적고 나머지는 센다")
        void alerts_manyPeople_shortensNames() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            for (int i = 0; i < 6; i++) {
                admins.invite(browser.admin()
                        .roleId());
            }

            // When
            List<Object> arguments = trainings.alerts()
                    .get(0)
                    .messageArguments();

            // Then
            assertThat(arguments.get(1)
                    .toString()).endsWith(" 외 2명");
        }
    }

    @Nested
    @DisplayName("대표자 혼자 운영하는 사이트의 alerts 테스트")
    class SoloAlertsTest {

        @Test
        @DisplayName("교육 기록이 없으면 의무가 아니라 권하는 사유로 알리고, 다시 교육할 시기에도 그렇다")
        void alerts_solo_recommends() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            answerOperation("solo");
            List<String> first = trainings.alerts()
                    .stream()
                    .map(ReviewAlert::reason)
                    .toList();
            saveFor(browser, browser.admin()
                    .id());
            clock.advance(Duration.ofDays(366));

            // When
            List<String> again = trainings.alerts()
                    .stream()
                    .map(ReviewAlert::reason)
                    .toList();

            // Then
            assertThat(List.of(first, again)).containsExactly(List.of("recommended-first"), List.of(
                    "recommended-again"));
        }
    }

    @Nested
    @DisplayName("changeSchedule 테스트")
    class ChangeScheduleTest {

        @Test
        @DisplayName("정하지 않은 사이트는 1년마다, 개인정보를 다루기 전, 온라인 강의다")
        void schedule_default_isReadyToUse() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode schedule = browser.json(browser.get(TRAINING))
                    .path("schedule");

            // Then
            assertThat(schedule.toString()).isEqualTo(
                    "{\"interval\":\"YEARLY\",\"firstTraining\":\"BEFORE_ACCESS\",\"methods\":[\"ONLINE\"]}");
        }

        @Test
        @DisplayName("주기를 6개월로 바꾸면 기한이 바뀌고, 바뀐 값마다 감사 로그에 남는다")
        void changeSchedule_halfYearly_movesDueDates() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            long id = browser.admin()
                    .id();
            saveFor(browser, id);
            String before = person(browser, id).path("dueOn")
                    .asString();

            // When
            JsonNode changed = browser.json(changeSchedule(browser, "HALF_YEARLY", "BEFORE_ACCESS", "IN_PERSON",
                    "ONLINE"));

            // Then
            assertThat(List.of(before, person(browser, id).path("dueOn")
                    .asString(),
                    changed.path("methods")
                            .toString(),
                    ReviewTestSupport.auditCount("setting.change")))
                    .containsExactly("2027-01-01", "2026-07-01", "[\"ONLINE\",\"IN_PERSON\"]", 2L);
        }

        @Test
        @DisplayName("첫 교육을 7일 안으로 정하면 계정을 만든 날부터 센 기한과 함께 알리고, 지나면 지났다고 알린다")
        void changeSchedule_within7Days_setsFirstDueDate() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            changeSchedule(browser, "YEARLY", "WITHIN_7_DAYS", "ONLINE");

            // When
            List<String> soon = alerts();
            clock.advance(Duration.ofDays(8));
            List<String> overdue = alerts();

            // Then
            assertThat(List.of(soon, overdue)).containsExactly(List.of("first-soon 1 " + LocalDate.of(2026, 1, 8)),
                    List.of("first-overdue 1 2026-01-08"));
        }

        @Test
        @DisplayName("방법을 하나도 고르지 않거나 1년보다 긴 주기를 보내면 저장하지 않는다")
        void changeSchedule_invalid_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            int noMethod = changeSchedule(browser, "YEARLY", "BEFORE_ACCESS").getStatus();
            int tooLong = changeSchedule(browser, "TWO_YEARS", "BEFORE_ACCESS", "ONLINE").getStatus();

            // Then
            assertThat(List.of(noMethod, tooLong)).containsExactly(400, 400);
        }
    }

    @Nested
    @DisplayName("사이트 공개 준비 테스트")
    class LaunchTest {

        @Test
        @DisplayName("첫날에는 교육이 공개 준비의 할 일이고 점검 알림에는 겹쳐 나오지 않는다. 기록하면 완료다")
        void launch_firstDay_isStepNotAlert() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            String before = step(browser).path("state")
                    .asString();
            boolean alerted = ReviewTestSupport.alertKinds(browser)
                    .contains("privacy-training-due");

            // When
            saveFor(browser, browser.admin()
                    .id());

            // Then
            assertThat(List.of(before, alerted, step(browser).path("state")
                    .asString())).containsExactly("OPEN", false, "DONE");
        }

        @Test
        @DisplayName("단계를 끝낸 뒤 새 관리자를 더하면 단계는 완료로 남고 점검 알림이 나온다")
        void launch_afterDone_newAdminIsAlerted() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            saveFor(browser, browser.admin()
                    .id());

            // When
            admins.createAdmin(PERSONAL_DATA);

            // Then
            assertThat(List.of(step(browser).path("state")
                    .asString(),
                    ReviewTestSupport.alertKinds(browser)
                            .contains("privacy-training-due")))
                    .containsExactly("DONE", true);
        }

        @Test
        @DisplayName("공개한 사이트의 교육 기록이 모두 파기되어도 공개 준비의 단계로 되돌아가지 않고 점검 알림이 알린다")
        void launch_recordsPurgedAfterOpening_isAlertedNotStep() {
            // Given
            AdminBrowser before = admins.loginAsSuperAdmin();
            admins.enforceRequiredDocuments();
            saveFor(before, before.admin()
                    .id());
            purgeTrainingRecords();

            // When
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // Then
            assertThat(List.of(stepCodes(browser).contains("privacy-training"), ReviewTestSupport.alertKinds(browser)
                    .contains("privacy-training-due"))).containsExactly(false, true);
        }

        @Test
        @DisplayName("처리방침을 시행하지 않아 아직 준비 중인 사이트는 계정을 만든 지 오래되어도 교육 단계가 할 일로 남는다")
        void launch_oldAccountBeforeOpening_keepsStep() {
            // Given
            admins.createSuperAdmin();
            clock.advance(Duration.ofDays(400));

            // When
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // Then
            assertThat(step(browser).path("state")
                    .asString()).isEqualTo("OPEN");
        }

        @Test
        @DisplayName("계정이 하나뿐이면 미룰 수 있고, 다른 할 일이 남아 목록이 펼쳐져 있는 동안에는 알림을 겹쳐 내지 않는다")
        void launch_deferredWhileListOpen_isNotAlerted() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            int deferred = browser.post(DEFERRAL)
                    .getStatus();

            // Then
            assertThat(List.of(deferred, ReviewTestSupport.alertKinds(browser)
                    .contains("privacy-training-due"))).containsExactly(200, false);
        }

        @Test
        @DisplayName("계정이 여럿이면 법정 의무라 미룰 수 없다")
        void launch_severalAccounts_isRequired() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            String alone = step(browser).path("duty")
                    .asString();
            admins.createAdmin(PERSONAL_DATA);

            // When
            JsonNode step = step(browser);

            // Then
            assertThat(List.of(alone, step.path("duty")
                    .asString(),
                    step.path("basis")
                            .asString(),
                    browser.post(DEFERRAL)
                            .getStatus()))
                    .containsExactly("REQUIRED_UNLESS_EXEMPT", "REQUIRED", "개인정보 보호법 제28조 ②", 400);
        }

        @Test
        @DisplayName("대표자 혼자 운영한다고 답하고 계정이 하나면 권장이고, 직원이 있다고 답하면 계정이 하나여도 법정 의무다")
        void launch_operationAnswer_changesDuty() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            answerOperation("solo");
            String solo = step(browser).path("duty")
                    .asString();
            answerOperation("team");
            String team = step(browser).path("duty")
                    .asString();

            // Then
            assertThat(List.of(solo, team)).containsExactly("RECOMMENDED", "REQUIRED");
        }
    }
}
