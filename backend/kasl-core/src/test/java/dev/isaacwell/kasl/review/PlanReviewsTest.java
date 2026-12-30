package dev.isaacwell.kasl.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.compliance.internal.InternalPlanItem;
import dev.isaacwell.kasl.policy.PolicyAnswer;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import dev.isaacwell.kasl.review.internal.CoreReviewAlertType;
import dev.isaacwell.kasl.review.internal.PlanActionAlerts;
import dev.isaacwell.kasl.review.internal.PlanReviewCheck;
import dev.isaacwell.kasl.review.internal.PlanReviewGroup;
import dev.isaacwell.kasl.review.internal.PlanReviews;
import dev.isaacwell.kasl.review.internal.ReviewAuditAction;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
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
 * 내부 관리계획 이행 점검: 저장과 목록, 1년 주기의 알림, 시행 중인 내부 관리계획이 없을 때의 알림.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PlanReviewsTest {

    private static final String TODAY = "2026-01-01";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private PlanReviews planReviews;

    @Autowired
    private Settings settings;

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private MutableClock clock;

    @Autowired
    private PlanActionAlerts planActionAlerts;

    @BeforeEach
    void cleanUp() {
        ReviewTestSupport.cleanUp(settings, ipAccess, clock);
    }

    private static MockHttpServletResponse save(AdminBrowser browser, @Nullable String reviewedOn) {
        return saveChecks(browser, reviewedOn, Map.of());
    }

    private static MockHttpServletResponse saveChecks(AdminBrowser browser, @Nullable String reviewedOn,
            Map<String, Map<String, @Nullable Object>> details) {
        return browser.postJson(ReviewTestSupport.PLAN, ReviewTestSupport.json(ReviewTestSupport.planBody(browser,
                "reviewedOn", reviewedOn, "groups", ReviewTestSupport.planGroups(details), "summary",
                "보호책임자와 담당자 2명이 함께 점검함")));
    }

    /** 그렇지 않은 것 하나. */
    private static Map<String, @Nullable Object> notTrue(String dueOn) {
        return ReviewTestSupport.notTrue("퇴직자 계정 말소가 늦음", "말소 절차를 문서로 만듦", dueOn);
    }

    /** 사실이고 어떻게 고쳤는지 적은 것 하나. */
    private static Map<String, @Nullable Object> fixed(String memo) {
        return ReviewTestSupport.body("memo", memo);
    }

    /** 오늘부터 시행하는 내부 관리계획이 있는 사이트의 최고관리자. */
    private AdminBrowser loginWithPlan() {
        AdminBrowser browser = admins.loginAsSuperAdmin()
                .reauthenticate();
        ReviewTestSupport.createInternalPlan(browser, TODAY);
        return browser;
    }

    private static MockHttpServletResponse saveBody(AdminBrowser browser, @Nullable Object... pairs) {
        return browser.postJson(ReviewTestSupport.PLAN,
                ReviewTestSupport.json(ReviewTestSupport.planBody(browser, pairs)));
    }

    private static JsonNode form(AdminBrowser browser) {
        return browser.json(browser.get(ReviewTestSupport.PLAN + "/form"));
    }

    /** 화면이 받은 확인할 것 하나. */
    private static JsonNode check(JsonNode form, String key) {
        for (JsonNode group : form.path("checklist")
                .path("groups")) {
            for (JsonNode check : group.path("checks")) {
                if (key.equals(check.path("key")
                        .asString())) {
                    return check;
                }
            }
        }
        throw new AssertionError("화면에 없는 확인할 것입니다: " + key);
    }

    /** 초안 작성 도우미에 개인정보 처리를 맡긴 업체가 없다고 답한다. */
    private void answerNoTrustees() {
        settings.set(PolicyQuestions.ANSWERS, null, Map.of("trustees",
                new PolicyQuestions.Stored(PolicyAnswer.of(Map.of("choice", "none")), 1, 1)),
                SettingChange.withoutReason());
    }

    /** 그 호의 기록 한 줄. */
    private static String row(int number, String column) {
        return String.valueOf(ReviewTestSupport.db()
                .sql("SELECT " + column
                        + " FROM kasl_audit.plan_review_item WHERE item_no = :number ORDER BY id DESC LIMIT 1")
                .param("number", number)
                .query()
                .singleRow()
                .values()
                .iterator()
                .next());
    }

    /** 400 응답의 오류 필드 이름. */
    private static List<String> errorFields(AdminBrowser browser, MockHttpServletResponse response) {
        List<String> fields = new ArrayList<>();
        browser.json(response)
                .path("errors")
                .forEach(error -> fields.add(error.path("field")
                        .asString()));
        return fields;
    }

    /** 가장 최근 점검에서 그 키의 항목 id. */
    private static long itemId(String key) {
        return ReviewTestSupport.db()
                .sql("""
                        SELECT i.id FROM kasl_audit.plan_review_item i
                          JOIN kasl_audit.plan_review r ON r.id = i.plan_review_id
                         WHERE i.item_key = :key
                         ORDER BY r.reviewed_on DESC, r.id DESC
                         LIMIT 1
                        """)
                .param("key", key)
                .query(Long.class)
                .single();
    }

    private static MockHttpServletResponse recordAction(AdminBrowser browser, long itemId, @Nullable Object... pairs) {
        return browser.postJson(ReviewTestSupport.PLAN + "/items/" + itemId + "/actions",
                ReviewTestSupport.json(ReviewTestSupport.body(pairs)));
    }

    /** 409 응답의 문구. */
    private static String errorDetail(AdminBrowser browser, MockHttpServletResponse response) {
        return browser.json(response)
                .path("detail")
                .asString();
    }

    private List<String> alertReasons(CoreReviewAlertType type) {
        return planReviews.alerts()
                .stream()
                .filter(alert -> alert.type() == type)
                .map(ReviewAlert::reason)
                .toList();
    }

    @Nested
    @DisplayName("save 테스트")
    class SaveTest {

        @Test
        @DisplayName("다섯 묶음에 답해 저장하면 점검한 버전, 항목 목록의 버전과 함께 18개 호마다 이름·근거·확인한 문장이 한 줄씩 남는다")
        void save_allTrue_recordsEighteenRows() {
            // Given
            AdminBrowser browser = loginWithPlan();

            // When
            JsonNode saved = browser.json(save(browser, null));

            // Then
            assertThat(List.of(saved.path("reviewedOn")
                    .asString(),
                    saved.path("planVersion")
                            .asString(),
                    saved.path("checklistRevision")
                            .asString(),
                    saved.path("counts")
                            .path("compliant")
                            .asString(),
                    String.valueOf(ReviewTestSupport.rowCount("plan_review_item")),
                    row(5, "item_title || '|' || basis || '|' || group_key || '|' || check_key || '|' || check_text")))
                    .containsExactly(TODAY, "1", ComplianceDefaults.INTERNAL_PLAN_ITEMS_REVISION, "18", "18",
                            "접근 권한 관리|개인정보의 안전성 확보조치 기준 제4조 제1항 제5호·제5조, 개인정보 보호법 시행령 제30조 제1항 제2호|people|rights"
                                    + "|내부 관리계획을 시행한 날(2026. 1. 1.) 뒤에 일을 그만두었거나 담당 업무가 변경된 사람의 관리자 계정은 바로 정지하거나 역할을 변경했고, 관리자 계정 하나를 여러 사람이 함께 사용하지 않습니다.");
        }

        @Test
        @DisplayName("시행 중인 내부 관리계획이 없으면 저장하지 않고 409로 알린다")
        void save_withoutCurrentPlan_isConflict() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = save(browser, null);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), errorDetail(browser, response), String.valueOf(
                    ReviewTestSupport.rowCount("plan_review"))))
                    .containsExactly("409", "시행 중인 내부 관리계획이 없어 이행 점검을 저장할 수 없습니다.", "0");
        }

        @Test
        @DisplayName("화면을 연 뒤 확인할 것의 문장이 달라졌으면 409로 거부하고, 다시 불러오면 저장된다")
        void save_changedSentence_isConflict() {
            // Given
            AdminBrowser browser = loginWithPlan();
            Map<String, @Nullable Object> opened = ReviewTestSupport.planBody(browser);
            answerNoTrustees();

            // When
            MockHttpServletResponse stale = browser.postJson(ReviewTestSupport.PLAN, ReviewTestSupport.json(opened));
            MockHttpServletResponse reloaded = save(browser, null);

            // Then
            assertThat(List.of(stale.getStatus(), reloaded.getStatus())).containsExactly(409, 201);
        }

        @Test
        @DisplayName("점검일이 오늘보다 뒤면 저장하지 않는다")
        void save_futureDate_isRejected() {
            // Given
            AdminBrowser browser = loginWithPlan();

            // When
            MockHttpServletResponse response = save(browser, "2026-01-02");

            // Then
            assertThat(errorFields(browser, response)).containsExactly("reviewedOn");
        }

        @Test
        @DisplayName("점검일이 지난 이행 점검일보다 앞이면 저장하지 않고, 같은 날이면 저장한다")
        void save_beforeLastReview_isRejected() {
            // Given
            AdminBrowser browser = loginWithPlan();
            save(browser, "2025-12-01");

            // When
            MockHttpServletResponse earlier = save(browser, "2025-11-30");
            MockHttpServletResponse sameDay = save(browser, "2025-12-01");

            // Then
            assertThat(errorFields(browser, earlier)).containsExactly("reviewedOn");
            assertThat(sameDay.getStatus()).isEqualTo(201);
        }

        @Test
        @DisplayName("답하지 않은 묶음이 있으면 저장하지 않고 그 묶음을 모두 알린다")
        void save_missingGroup_isRejected() {
            // Given
            AdminBrowser browser = loginWithPlan();
            List<Map<String, @Nullable Object>> groups = ReviewTestSupport.planGroups(Map.of());
            groups.get(1)
                    .put("answer", null);
            groups.remove(4);

            // When
            MockHttpServletResponse response = saveBody(browser, "groups", groups);

            // Then
            assertThat(errorFields(browser, response)).containsExactly("groups.access.answer", "groups.plan.answer");
        }

        @Test
        @DisplayName("\"그렇지 않은 것이 있습니다\"를 고르고 어느 것인지 고르지 않으면 저장하지 않는다")
        void save_someNotWithoutCheck_isRejected() {
            // Given
            AdminBrowser browser = loginWithPlan();
            List<Map<String, @Nullable Object>> groups = ReviewTestSupport.planGroups(Map.of());
            groups.get(2)
                    .put("answer", "SOME_NOT");

            // When
            MockHttpServletResponse response = saveBody(browser, "groups", groups);

            // Then
            assertThat(errorFields(browser, response)).containsExactly("groups.files.checks");
        }

        @Test
        @DisplayName("그렇지 않은 것에 무엇이 다른지, 어떻게 고칠지, 기한이 없으면 세 칸을 한 번에 알린다")
        void save_notTrueWithoutDetails_reportsAllFields() {
            // Given
            AdminBrowser browser = loginWithPlan();

            // When
            MockHttpServletResponse response = saveChecks(browser, null,
                    Map.of("encryption", ReviewTestSupport.notTrue(null, " ", null)));

            // Then
            assertThat(errorFields(browser, response)).containsExactly("checks.encryption.memo",
                    "checks.encryption.action", "checks.encryption.actionDueOn");
        }

        @Test
        @DisplayName("확인할 것 하나가 호 둘을 맡으면 두 줄 모두에 같은 답이 남는다")
        void save_checkOfTwoItems_recordsBothRows() {
            // Given
            AdminBrowser browser = loginWithPlan();

            // When
            JsonNode saved = browser.json(saveChecks(browser, null, Map.of("paper", notTrue("2026-03-31"))));

            // Then
            assertThat(List.of(row(11, "status || '|' || memo || '|' || action_due_on"), row(13,
                    "status || '|' || memo || '|' || action_due_on"),
                    saved.path("counts")
                            .path("insufficient")
                            .asString()))
                    .containsExactly("INSUFFICIENT|퇴직자 계정 말소가 늦음|2026-03-31", "INSUFFICIENT|퇴직자 계정 말소가 늦음|2026-03-31",
                            "2");
        }

        @Test
        @DisplayName("개인정보 처리를 맡긴 업체가 없다고 확인하면 16호는 사유와 함께 \"해당 없음\"이다")
        void save_noTrustees_isNotApplicable() {
            // Given
            AdminBrowser browser = loginWithPlan();
            answerNoTrustees();

            // When
            JsonNode saved = browser.json(save(browser, null));

            // Then
            assertThat(List.of(row(16, "status || '|' || memo"), saved.path("counts")
                    .path("notApplicable")
                    .asString())).containsExactly("NOT_APPLICABLE|개인정보 처리를 맡긴 업체가 없음", "1");
        }

        @Test
        @DisplayName("사실이라고 답한 것에 온 메모, 다음 조치, 기한은 저장하지 않는다")
        void save_detailsOnTrue_areDropped() {
            // Given
            AdminBrowser browser = loginWithPlan();

            // When
            saveChecks(browser, null, Map.of("malware", ReviewTestSupport.body("memo", "백신이 오래됨", "action", "백신 교체",
                    "actionDueOn", "2026-03-01")));

            // Then
            assertThat(ReviewTestSupport.db()
                    .sql("SELECT count(*) FROM kasl_audit.plan_review_item WHERE memo IS NOT NULL OR action IS NOT NULL"
                            + " OR action_due_on IS NOT NULL")
                    .query(Long.class)
                    .single()).isZero();
        }

        @Test
        @DisplayName("기한은 점검일부터 1년 안이다: 점검일보다 앞이거나 1년 하루 뒤면 저장하지 않고, 꼭 1년 뒤는 저장한다")
        void save_dueOnRange_isChecked() {
            // Given
            AdminBrowser browser = loginWithPlan();
            MockHttpServletResponse before = saveChecks(browser, null, Map.of("encryption", notTrue("2025-12-31")));
            MockHttpServletResponse tooLate = saveChecks(browser, null,
                    Map.of("encryption", notTrue("2027-01-02")));

            // When
            MockHttpServletResponse limit = saveChecks(browser, null, Map.of("encryption", notTrue("2027-01-01")));

            // Then
            assertThat(List.of(String.join(",", errorFields(browser, before)), String.join(",",
                    errorFields(browser, tooLate)), String.valueOf(limit.getStatus())))
                    .containsExactly("checks.encryption.actionDueOn", "checks.encryption.actionDueOn", "201");
        }

        @Test
        @DisplayName("화면이 받은 항목 목록의 버전이 지금과 다르면 409로 거부한다")
        void save_otherRevision_isConflict() {
            // Given
            AdminBrowser browser = loginWithPlan();

            // When
            MockHttpServletResponse response = saveBody(browser, "checklistRevision", "2024-1");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("최고관리자가 아니면 저장할 수 없다")
        void save_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = save(browser, null);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("저장한 사실이 상태별 개수와 미흡·해당 없음의 호 번호와 함께 감사 로그에 남고, 글은 남지 않는다")
        void save_review_isAuditedWithCounts() {
            // Given
            AdminBrowser browser = loginWithPlan();
            answerNoTrustees();

            // When
            saveChecks(browser, null, Map.of("rights", notTrue("2026-03-31"), "logs",
                    notTrue("2026-02-28"), "paper", notTrue("2026-02-28")));

            // Then
            assertThat(List.of(String.valueOf(ReviewTestSupport.auditDetail("review.plan.save", "insufficient")),
                    String.valueOf(ReviewTestSupport.auditDetail("review.plan.save", "insufficient_items")),
                    String.valueOf(ReviewTestSupport.auditDetail("review.plan.save", "not_applicable_items")),
                    String.valueOf(ReviewTestSupport.auditDetail("review.plan.save", "memo"))))
                    .containsExactly("4", "5,8,11,13", "16", "null");
        }
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("이행 점검 기록이 상태별 항목 수와 함께 목록으로 나온다")
        void list_savedReview_isListedWithCounts() {
            // Given
            AdminBrowser browser = loginWithPlan();
            saveChecks(browser, null, Map.of("encryption", notTrue("2026-03-31")));

            // When
            JsonNode page = browser.json(browser.get(ReviewTestSupport.PLAN));

            // Then
            JsonNode counts = page.path("items")
                    .path(0)
                    .path("counts");
            assertThat(List.of(page.path("totalItems")
                    .asLong(),
                    counts.path("compliant")
                            .asLong(),
                    counts.path("insufficient")
                            .asLong()))
                    .containsExactly(1L, 17L, 1L);
        }
    }

    @Nested
    @DisplayName("recordAction 테스트")
    class RecordActionTest {

        @Test
        @DisplayName("미흡 항목은 기한 전이면 조치 중이고, 조치 완료를 기록하면 완료일과 함께 조치 완료가 되며 감사 로그에는 글 없이 종류와 날짜만 남는다")
        void recordAction_done_marksItemDone() {
            // Given
            AdminBrowser browser = loginWithPlan();
            saveChecks(browser, null, Map.of("rights", notTrue("2026-03-31")));
            long id = itemId("access-rights");

            // When
            MockHttpServletResponse response = recordAction(browser, id, "kind", "DONE", "doneOn", TODAY, "note",
                    "말소 절차를 문서로 만들고 퇴직자 계정 2개를 중지함", "doneBy", "총무팀", "evidence", "결재 문서 2026-031");

            // Then
            JsonNode followUp = browser.json(response);
            assertThat(List.of(String.valueOf(response.getStatus()), followUp.path("state")
                    .asString(),
                    followUp.path("doneOn")
                            .asString(),
                    String.valueOf(followUp.path("records")
                            .size()),
                    String.valueOf(ReviewTestSupport.auditDetail("review.plan.action.record", "kind")),
                    String.valueOf(ReviewTestSupport.auditDetail("review.plan.action.record", "item_no")),
                    String.valueOf(ReviewTestSupport.auditDetail("review.plan.action.record", "note"))))
                    .containsExactly("201", "DONE", TODAY, "1", "DONE", "5", "null");
        }

        @Test
        @DisplayName("기한이 지나면 기한 지남과 지난 날 수가 되고, 기한을 바꾸면 처음 기한을 남긴 채 지금 기한이 바뀌어 조치 중으로 돌아간다")
        void recordAction_dueChanged_movesDue() {
            // Given
            AdminBrowser browser = loginWithPlan();
            saveChecks(browser, "2025-12-20", Map.of("rights", notTrue("2025-12-27")));
            long id = itemId("access-rights");
            JsonNode overdue = check(form(browser), "rights")
                    .path("last")
                    .path("followUp");

            // When
            JsonNode changed = browser.json(recordAction(browser, id, "kind", "DUE_CHANGED", "newDueOn", "2026-02-28",
                    "note", "업체 일정이 밀림"));

            // Then
            assertThat(List.of(overdue.path("state")
                    .asString(),
                    overdue.path("overdueDays")
                            .asString(),
                    changed.path("state")
                            .asString(),
                    changed.path("dueOn")
                            .asString(),
                    changed.path("originalDueOn")
                            .asString()))
                    .containsExactly("OVERDUE", "5", "IN_PROGRESS", "2026-02-28", "2025-12-27");
        }

        @Test
        @DisplayName("칸이 틀리면 한 번에 모두 알린다: 사유 없음과 지금 기한과 같은 새 기한")
        void recordAction_invalid_reportsAllErrors() {
            // Given
            AdminBrowser browser = loginWithPlan();
            saveChecks(browser, null, Map.of("rights", notTrue("2026-03-31")));

            // When
            MockHttpServletResponse response = recordAction(browser, itemId("access-rights"), "kind", "DUE_CHANGED",
                    "newDueOn", "2026-03-31", "note", " ");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
            assertThat(errorFields(browser, response)).containsExactly("note", "newDueOn");
        }

        @Test
        @DisplayName("새 기한은 오늘보다 앞이거나 점검일부터 1년보다 뒤일 수 없고, 완료일은 점검일보다 앞이거나 오늘보다 뒤일 수 없다")
        void recordAction_datesOutOfRange_areRejected() {
            // Given
            AdminBrowser browser = loginWithPlan();
            saveChecks(browser, "2025-12-01", Map.of("rights", notTrue("2026-03-31")));
            long id = itemId("access-rights");

            // When
            List<Integer> statuses = List.of(recordAction(browser, id, "kind", "DUE_CHANGED", "newDueOn", "2025-12-31",
                    "note", "사유")
                    .getStatus(),
                    recordAction(browser, id, "kind", "DUE_CHANGED", "newDueOn", "2026-12-02", "note", "사유")
                            .getStatus(),
                    recordAction(browser, id, "kind", "DONE", "doneOn", "2025-11-30", "note", "한 일")
                            .getStatus(),
                    recordAction(browser, id, "kind", "DONE", "doneOn", "2026-01-02", "note", "한 일")
                            .getStatus(),
                    recordAction(browser, id, "kind", "DUE_CHANGED", "newDueOn", "2026-12-01", "note", "사유")
                            .getStatus());

            // Then
            assertThat(statuses).containsExactly(400, 400, 400, 400, 201);
        }

        @Test
        @DisplayName("조치 완료에 다시 완료나 기한 변경은 409이고, 완료 취소를 기록하면 조치 중으로 돌아가며 완료가 아닌데 완료 취소는 409다")
        void recordAction_stateTransitions_areChecked() {
            // Given
            AdminBrowser browser = loginWithPlan();
            saveChecks(browser, null, Map.of("rights", notTrue("2026-03-31")));
            long id = itemId("access-rights");
            recordAction(browser, id, "kind", "DONE", "note", "한 일");

            // When
            MockHttpServletResponse doneAgain = recordAction(browser, id, "kind", "DONE", "note", "한 일");
            MockHttpServletResponse dueChange = recordAction(browser, id, "kind", "DUE_CHANGED", "newDueOn",
                    "2026-04-30", "note", "사유");
            JsonNode reopened = browser.json(recordAction(browser, id, "kind", "REOPENED", "note", "다시 확인하니 1개가 남음"));
            MockHttpServletResponse reopenAgain = recordAction(browser, id, "kind", "REOPENED", "note", "사유");

            // Then
            assertThat(List.of(String.valueOf(doneAgain.getStatus()), errorDetail(browser, doneAgain),
                    String.valueOf(dueChange.getStatus()), reopened.path("state")
                            .asString(),
                    String.valueOf(reopened.path("records")
                            .size()),
                    String.valueOf(reopenAgain.getStatus()), errorDetail(browser, reopenAgain)))
                    .containsExactly("409", "이미 조치 완료로 기록했습니다. 변경하려면 먼저 완료 취소를 기록해 주세요.", "409", "IN_PROGRESS", "2",
                            "409", "조치 완료로 기록하지 않은 것입니다.");
        }

        @Test
        @DisplayName("새 점검을 저장하면 앞 점검의 열린 미흡은 다음 점검에서 다시 판단함이 되고 그 항목에는 더 기록할 수 없다")
        void recordAction_afterNewReview_isCarried() {
            // Given
            AdminBrowser browser = loginWithPlan();
            saveChecks(browser, "2025-12-01", Map.of("rights", notTrue("2026-03-31")));
            long oldItem = itemId("access-rights");
            long oldReview = browser.json(browser.get(ReviewTestSupport.PLAN))
                    .path("items")
                    .path(0)
                    .path("id")
                    .asLong();
            saveChecks(browser, null, Map.of("rights", notTrue("2026-03-31")));

            // When
            MockHttpServletResponse response = recordAction(browser, oldItem, "kind", "DONE", "note", "한 일");
            JsonNode list = browser.json(browser.get(ReviewTestSupport.PLAN));

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), errorDetail(browser, response),
                    list.path("items")
                            .path(1)
                            .path("id")
                            .asString(),
                    list.path("items")
                            .path(1)
                            .path("followUpCounts")
                            .path("carried")
                            .asString(),
                    list.path("items")
                            .path(0)
                            .path("followUpCounts")
                            .path("inProgress")
                            .asString()))
                    .containsExactly("409", "그 뒤에 한 이행 점검에서 다시 답한 것입니다. 가장 최근 이행 점검의 것에 기록해 주세요.",
                            String.valueOf(oldReview), "1",
                            "1");
        }

        @Test
        @DisplayName("미흡이 아닌 항목은 409, 없는 항목은 404, 최고관리자가 아니면 403이다")
        void recordAction_wrongTarget_isRejected() {
            // Given
            AdminBrowser owner = loginWithPlan();
            saveChecks(owner, null, Map.of("rights", notTrue("2026-03-31")));
            AdminBrowser viewer = admins.loginWith("test:VIEW");

            // When
            List<Integer> statuses = List.of(recordAction(owner, itemId("organization"), "kind", "DONE", "note", "한 일")
                    .getStatus(),
                    recordAction(owner, 999_999, "kind", "DONE", "note", "한 일")
                            .getStatus(),
                    recordAction(viewer, itemId("access-rights"), "kind", "DONE", "note", "한 일")
                            .getStatus());

            // Then
            assertThat(statuses).containsExactly(409, 404, 403);
        }

        @Test
        @DisplayName("지난 점검에서 조치하기로 한 것을 새 점검에서 사실이라고 답하면 어떻게 고쳤는지가 필수이고, 조치 완료를 기록한 것은 필수가 아니다")
        void save_openCheckTrue_requiresMemo() {
            // Given
            AdminBrowser browser = loginWithPlan();
            saveChecks(browser, "2025-12-01", Map.of("rights", notTrue("2026-03-31"), "encryption",
                    notTrue("2026-03-31")));
            recordAction(browser, itemId("encryption"), "kind", "DONE", "note", "암호화 적용");

            // When
            MockHttpServletResponse withoutMemo = save(browser, null);
            MockHttpServletResponse withMemo = saveChecks(browser, null, Map.of("rights",
                    fixed("말소 절차를 만들고 다음 달 확인함")));

            // Then
            assertThat(List.of(withoutMemo.getStatus(), withMemo.getStatus())).containsExactly(400, 201);
            assertThat(errorFields(browser, withoutMemo)).containsExactly("checks.rights.memo");
        }

        @Test
        @DisplayName("호 둘을 맡은 것의 조치는 두 줄에 함께 남고, 조치할 것은 하나로 센다")
        void recordAction_checkOfTwoItems_recordsBothAndCountsOnce() {
            // Given
            AdminBrowser browser = loginWithPlan();
            JsonNode saved = browser.json(saveChecks(browser, null, Map.of("paper", notTrue("2026-03-31"))));

            // When
            recordAction(browser, itemId("destruction"), "kind", "DONE", "note", "잠금장치를 설치함");

            // Then
            JsonNode counts = browser.json(browser.get(ReviewTestSupport.PLAN))
                    .path("items")
                    .path(0)
                    .path("followUpCounts");
            assertThat(List.of(saved.path("followUpCounts")
                    .path("inProgress")
                    .asString(), String.valueOf(ReviewTestSupport.rowCount("plan_review_action")),
                    counts.path("done")
                            .asString(),
                    String.valueOf(ReviewTestSupport.auditDetail("review.plan.action.record", "item_no"))))
                    .containsExactly("1", "2", "1", "11,13");
        }
    }

    @Nested
    @DisplayName("detail 테스트")
    class DetailTest {

        @Test
        @DisplayName("상세는 호 순서의 항목과 바로 앞 점검의 같은 항목의 답을 준다")
        void detail_secondReview_showsPreviousStatus() {
            // Given
            AdminBrowser browser = loginWithPlan();
            saveChecks(browser, "2025-06-01", Map.of("encryption", notTrue("2025-09-30")));
            long id = browser.json(saveChecks(browser, null, Map.of("encryption", fixed("백업 암호화를 설정함"))))
                    .path("id")
                    .asLong();

            // When
            JsonNode detail = browser.json(browser.get(ReviewTestSupport.PLAN + "/" + id));

            // Then
            JsonNode encryption = detail.path("items")
                    .path(6);
            assertThat(List.of(detail.path("items")
                    .size(),
                    encryption.path("number")
                            .asInt(),
                    encryption.path("status")
                            .asString(),
                    encryption.path("previousStatus")
                            .asString(),
                    detail.path("previousReviewedOn")
                            .asString()))
                    .containsExactly(18, 7, "COMPLIANT", "INSUFFICIENT", "2025-06-01");
        }

        @Test
        @DisplayName("없는 기록은 404다")
        void detail_missing_isNotFound() {
            // Given
            AdminBrowser browser = loginWithPlan();

            // When
            MockHttpServletResponse response = browser.get(ReviewTestSupport.PLAN + "/999999");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("최고관리자가 아니면 상세를 볼 수 없다")
        void detail_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser owner = loginWithPlan();
            long id = owner.json(save(owner, null))
                    .path("id")
                    .asLong();
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get(ReviewTestSupport.PLAN + "/" + id);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("미흡 항목의 조치 기한 알림 테스트")
    class ActionDueAlertTest {

        /** 2025-12-20 점검: 5호는 기한이 지났고(2025-12-27), 11호는 14일 안(2026-01-10), 8호는 멀다(2026-03-31). */
        private AdminBrowser saveDueReview() {
            AdminBrowser browser = loginWithPlan();
            saveChecks(browser, "2025-12-20", Map.of("rights", notTrue("2025-12-27"), "paper",
                    notTrue("2026-01-10"), "logs", notTrue("2026-03-31")));
            return browser;
        }

        private List<ReviewAlert> actionAlerts() {
            return planReviews.alerts()
                    .stream()
                    .filter(alert -> alert.type() == CoreReviewAlertType.PLAN_REVIEW_ACTION_DUE)
                    .toList();
        }

        private int countMails() {
            return ReviewTestSupport.db()
                    .sql("SELECT count(*) FROM kasl.mail_outbox WHERE kind = :kind")
                    .param("kind", PlanActionAlerts.KIND)
                    .query(Integer.class)
                    .single();
        }

        private int countAlertAudits() {
            return ReviewTestSupport.db()
                    .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                    .param("action", ReviewAuditAction.PLAN_ACTION_ALERT.code())
                    .query(Integer.class)
                    .single();
        }

        @Test
        @DisplayName("기한 지남과 14일 안을 따로 개수와 가장 이른 기한으로 알리고, 시행 중인 내부 관리계획이 없어도 알린다")
        void alerts_overdueAndSoon_areCounted() {
            // Given
            saveDueReview();
            ReviewTestSupport.db()
                    .sql("UPDATE kasl.policy_document SET status = 'ARCHIVED', effective_to = effective_from")
                    .update();

            // When
            List<ReviewAlert> alerts = actionAlerts();

            // Then
            assertThat(alerts).extracting(ReviewAlert::reason, ReviewAlert::count, alert -> String.valueOf(alert
                    .dueOn()))
                    .containsExactly(tuple("overdue", 1, "2025-12-27"),
                            tuple("soon", 1, "2026-01-10"));
            assertThat(alertReasons(CoreReviewAlertType.INTERNAL_PLAN_MISSING)).containsExactly("no-current");
        }

        @Test
        @DisplayName("조치 완료나 기한 변경을 기록하면 그 항목은 알림에서 빠진다")
        void alerts_doneOrMoved_disappear() {
            // Given
            AdminBrowser browser = saveDueReview();

            // When
            recordAction(browser, itemId("access-rights"), "kind", "DONE", "doneOn", TODAY, "note", "말소 절차를 문서로 만듦");
            recordAction(browser, itemId("physical"), "kind", "DUE_CHANGED", "newDueOn", "2026-04-30", "note",
                    "업체 일정이 밀림");

            // Then
            assertThat(actionAlerts()).isEmpty();
        }

        @Test
        @DisplayName("이메일은 처음 한 번 최고관리자에게 개수와 날짜만 보내고, 같은 주에는 다시 보내지 않으며 7일 뒤 남아 있으면 다시 보낸다")
        void alert_mailsSuperAdminsWeekly() {
            // Given
            saveDueReview();

            // When
            int first = planActionAlerts.alert();
            int sameDay = planActionAlerts.alert();
            clock.advance(Duration.ofDays(7));
            int nextWeek = planActionAlerts.alert();

            // Then
            List<@Nullable String> bodies = ReviewTestSupport.db()
                    .sql("SELECT coalesce(subject, '') || ' ' || coalesce(body, '') AS text FROM kasl.mail_outbox WHERE kind = :kind")
                    .param("kind", PlanActionAlerts.KIND)
                    .query(String.class)
                    .list();
            assertThat(List.of(first > 0, sameDay, nextWeek > 0, countAlertAudits(),
                    String.valueOf(ReviewTestSupport.auditDetail("review.plan.action-alert", "overdue")),
                    String.valueOf(ReviewTestSupport.auditDetail("review.plan.action-alert", "earliest_due_on"))))
                    .containsExactly(true, 0, true, 2, "1", "2025-12-27");
            assertThat(bodies).isNotEmpty()
                    .allSatisfy(body -> assertThat(body).contains("2025. 12. 27.")
                            .doesNotContain("접근 권한", "물리적", "퇴직자", "말소", "http"));
            assertThat(countMails()).isEqualTo(first + nextWeek);
        }

        @Test
        @DisplayName("알릴 것이 없으면 보내지 않고 기록도 남기지 않는다")
        void alert_nothingDue_sendsNothing() {
            // Given
            AdminBrowser browser = loginWithPlan();
            saveChecks(browser, null, Map.of("rights", notTrue("2026-03-31")));

            // When
            int sent = planActionAlerts.alert();

            // Then
            assertThat(List.of(sent, countMails(), countAlertAudits())).containsExactly(0, 0, 0);
        }
    }

    @Nested
    @DisplayName("alerts 테스트")
    class AlertsTest {

        @Test
        @DisplayName("초안 작성 도우미의 질문이 바뀌어 확인이 필요한 답이 있으면 관리자에게 알린다")
        void alerts_questionChanged_showsQuestionsChanged() {
            // Given
            admins.createSuperAdmin();
            // 지금 버전(1)보다 뒤의 버전에서 저장한 답: 버전을 되돌린 경우로, 확인 필요다
            settings.set(PolicyQuestions.ANSWERS, null, Map.of("trustees",
                    new PolicyQuestions.Stored(PolicyAnswer.of(Map.of("choice", "none")), 2, 1)),
                    SettingChange.withoutReason());

            // When
            List<String> changed = alertReasons(CoreReviewAlertType.POLICY_QUESTIONS_CHANGED);

            // Then
            assertThat(changed).containsExactly("changed");
            // 수탁자 질문은 처리방침도 쓰므로 처리방침의 알림만 낸다
            assertThat(alertReasons(CoreReviewAlertType.INTERNAL_PLAN_QUESTIONS_CHANGED)).isEmpty();
        }

        @Test
        @DisplayName("내부 관리계획에만 쓰는 질문이 바뀌면 처리방침이 아니라 내부 관리계획 화면으로 가는 알림을 낸다")
        void alerts_planQuestionChanged_showsInternalPlanQuestionsChanged() {
            // Given
            admins.createSuperAdmin();
            settings.set(PolicyQuestions.ANSWERS, null, Map.of("plan-agency",
                    new PolicyQuestions.Stored(PolicyAnswer.of(Map.of("choice", "none")), 99, 1)),
                    SettingChange.withoutReason());

            // When
            List<String> changed = alertReasons(CoreReviewAlertType.INTERNAL_PLAN_QUESTIONS_CHANGED);

            // Then
            assertThat(changed).containsExactly("changed");
            assertThat(alertReasons(CoreReviewAlertType.POLICY_QUESTIONS_CHANGED)).isEmpty();
            assertThat(CoreReviewAlertType.INTERNAL_PLAN_QUESTIONS_CHANGED.link()).isEqualTo("internal-plan-documents");
        }

        @Test
        @DisplayName("시행 중인 내부 관리계획이 없으면 이행 점검이 아니라 계획이 없다고 알린다")
        void alerts_noCurrentPlan_showsMissingOnly() {
            // Given
            admins.createSuperAdmin();

            // When
            List<String> due = alertReasons(CoreReviewAlertType.PLAN_REVIEW_DUE);

            // Then
            assertThat(due).isEmpty();
        }

        @Test
        @DisplayName("내부 관리계획을 시행한 지 1년이 안 됐으면 이행 점검을 알리지 않는다")
        void alerts_withinFirstYear_isNotDue() {
            // Given
            ReviewTestSupport.createInternalPlan(admins.loginAsSuperAdmin()
                    .reauthenticate(), TODAY);
            clock.advance(Duration.ofDays(300));

            // When
            List<String> due = alertReasons(CoreReviewAlertType.PLAN_REVIEW_DUE);

            // Then
            assertThat(due).isEmpty();
        }

        @Test
        @DisplayName("시행한 뒤 1년이 지나도록 이행 점검이 없으면 알린다")
        void alerts_neverReviewedAfterAYear_isDue() {
            // Given
            ReviewTestSupport.createInternalPlan(admins.loginAsSuperAdmin()
                    .reauthenticate(), TODAY);
            clock.advance(Duration.ofDays(366));

            // When
            List<ReviewAlert> due = planReviews.alerts()
                    .stream()
                    .filter(alert -> alert.type() == CoreReviewAlertType.PLAN_REVIEW_DUE)
                    .toList();

            // Then: 앞선 점검의 기록이 파기되었을 수도 있어, 첫 시행일부터 센 날을 기한으로 알리지 않는다
            assertThat(due).singleElement()
                    .satisfies(alert -> assertThat(alert.reason() + " " + alert.dueOn()).isEqualTo(
                            "never-reviewed null"));
        }

        @Test
        @DisplayName("이행 점검을 하면 알림이 사라진다")
        void alerts_afterReview_isNotDue() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            ReviewTestSupport.createInternalPlan(browser, TODAY);
            clock.advance(Duration.ofDays(366));
            AdminBrowser later = admins.login(browser.admin());
            save(later, null);

            // When
            List<String> due = alertReasons(CoreReviewAlertType.PLAN_REVIEW_DUE);

            // Then
            assertThat(due).isEmpty();
        }

        @Test
        @DisplayName("마지막 이행 점검 뒤 1년이 지나면 다시 알린다")
        void alerts_aYearAfterLastReview_isDueAgain() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            ReviewTestSupport.createInternalPlan(browser, TODAY);
            save(browser, null);
            clock.advance(Duration.ofDays(366));

            // When
            List<String> due = alertReasons(CoreReviewAlertType.PLAN_REVIEW_DUE);

            // Then
            assertThat(due).containsExactly("interval-passed");
        }
    }

    @Nested
    @DisplayName("PlanReviewCheck 테스트")
    class PlanReviewCheckTest {

        @Test
        @DisplayName("18개 호는 저마다 확인할 것 하나에만 든다")
        void items_allChecks_coverEveryItemOnce() {
            // When
            List<InternalPlanItem> items = Arrays.stream(PlanReviewCheck.values())
                    .flatMap(check -> check.items()
                            .stream())
                    .toList();

            // Then
            assertThat(items).containsExactlyInAnyOrder(InternalPlanItem.values());
        }

        @Test
        @DisplayName("한 묶음에 확인할 것이 둘에서 넷 사이로 있다")
        void checks_everyGroup_hasFewChecks() {
            // When
            List<Integer> sizes = Arrays.stream(PlanReviewGroup.values())
                    .map(group -> group.checks()
                            .size())
                    .toList();

            // Then
            assertThat(sizes).containsExactly(4, 2, 3, 2, 4);
        }
    }

    @Nested
    @DisplayName("form 테스트")
    class FormTest {

        @Test
        @DisplayName("시행 중인 내부 관리계획이 없으면 물을 것 없이 계획이 없다고 알린다")
        void form_withoutPlan_isNoPlan() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode form = form(browser);

            // Then
            assertThat(List.of(form.path("state")
                    .asString(),
                    String.valueOf(form.path("checklist")
                            .isNull())))
                    .containsExactly("NO_PLAN", "true");
        }

        @Test
        @DisplayName("내부 관리계획을 생략한다고 기록했으면 묻지 않고 언제 누가 기록했는지 준다")
        void form_omitted_showsOmission() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            MockHttpServletResponse omitted = browser.putJson("/api/admin/policy-documents/internal-plan/omission",
                    "{\"entity\":\"SMALL_BUSINESS\",\"underTenThousand\":true}");

            // When
            JsonNode form = form(browser);

            // Then
            assertThat(List.of(String.valueOf(omitted.getStatus()), form.path("state")
                    .asString(),
                    form.path("omission")
                            .path("recordedOn")
                            .asString(),
                    String.valueOf(form.path("checklist")
                            .isNull()),
                    String.valueOf(save(browser, null)
                            .getStatus())))
                    .containsExactly("200", "OMITTED", TODAY, "true", "409");
        }

        @Test
        @DisplayName("시행 중인 계획이 있으면 다섯 묶음을 차례로 주고, 묶음마다 지금 값과 확인할 문장이 있다")
        void form_ready_listsFiveGroups() {
            // Given
            AdminBrowser browser = loginWithPlan();

            // When
            JsonNode form = form(browser);

            // Then
            List<String> groups = new ArrayList<>();
            form.path("checklist")
                    .path("groups")
                    .forEach(group -> groups.add(group.path("key")
                            .asString() + " "
                            + (group.path("values")
                                    .size() > 0)));
            assertThat(form.path("state")
                    .asString()).isEqualTo("READY");
            assertThat(groups).containsExactly("people true", "access true", "files true", "security true",
                    "plan true");
        }

        @Test
        @DisplayName("한 관리자의 교육을 기록해도 교육 기록이 없는 다른 관리자가 몇 명인지 알리고, 모두 기록하면 알리지 않는다")
        void form_someAdminsUntrained_countsThem() {
            // Given
            AdminBrowser browser = loginWithPlan();
            TestAdmin staff = admins.createAdmin("test-archive:VIEW");
            recordTraining(browser, browser.admin()
                    .id());

            // When
            String some = peopleNotices(browser);
            recordTraining(browser, staff.id());
            String all = peopleNotices(browser);

            // Then
            assertThat(some).contains("관리자 1명의 보관 중인 교육 기록이 없거나");
            assertThat(all).doesNotContain("교육 기록이 없거나");
        }

        /** 사람을 묻는 묶음(첫째)이 확인할 문장 옆에 알리는 것. */
        private static String peopleNotices(AdminBrowser browser) {
            JsonNode people = form(browser).path("checklist")
                    .path("groups")
                    .path(0);
            return people.path("notices")
                    .toString();
        }

        private static void recordTraining(AdminBrowser browser, long accountId) {
            assertThat(browser.postJson("/api/admin/reviews/training/records", ReviewTestSupport.json(ReviewTestSupport
                    .body("trainedOn", null, "accountIds", List.of(accountId), "otherAudience", null, "summary",
                            "처리방침과 접속기록 점검 절차")))
                    .getStatus()).as("교육 기록 저장")
                    .isEqualTo(201);
        }

        @Test
        @DisplayName("계획의 번호가 같은 절의 글을 확인할 것 옆에 준다")
        void form_planSections_areNextToChecks() {
            // Given
            AdminBrowser browser = loginWithPlan();
            ReviewTestSupport.db()
                    .sql("UPDATE kasl.policy_document SET body_html = :html")
                    .param("html", "<h2>11. 물리적 안전조치</h2><p>서류는 잠근다.</p><h2>13. 파기</h2><p>파쇄한다.</p>")
                    .update();

            // When
            JsonNode sections = check(form(browser), "paper").path("sections");

            // Then
            List<String> shown = new ArrayList<>();
            sections.forEach(section -> shown.add(section.path("number")
                    .asString() + " "
                    + section.path("title")
                            .asString()
                    + " " + section.path("renderedHtml")
                            .asString()
                            .strip()));
            assertThat(shown).containsExactly("11 물리적 안전조치 <p>서류는 잠근다.</p>", "13 파기 <p>파쇄한다.</p>");
        }

        @Test
        @DisplayName("조치하기로 한 것은 가장 최근 점검에서 오고, 접속기록 점검 수는 그 점검 뒤로 센다")
        void form_lastReview_showsFollowUps() {
            // Given
            AdminBrowser browser = loginWithPlan();
            saveChecks(browser, "2025-06-01", Map.of("encryption", notTrue("2025-09-30")));
            saveChecks(browser, "2025-12-01", Map.of("paper", notTrue("2026-01-31"), "encryption",
                    fixed("백업 암호화를 설정함")));
            ReviewTestSupport.saveAccessReview(browser, "이상 없음");

            // When
            JsonNode form = form(browser);

            // Then
            List<String> followUps = new ArrayList<>();
            form.path("followUps")
                    .forEach(last -> followUps.add(last.path("key")
                            .asString() + " " + last.path("numbers")
                            + " " + last.path("reviewedOn")
                                    .asString()
                            + " " + last.path("actionDueOn")
                                    .asString()));
            assertThat(followUps).containsExactly("paper [11,13] 2025-12-01 2026-01-31");
            assertThat(form.path("checklist")
                    .path("groups")
                    .path(1)
                    .path("values")
                    .path(1)
                    .path("text")
                    .asString()).isEqualTo("지난 이행 점검(2025. 12. 1.) 뒤 1건, 마지막 2026. 1. 1.");
        }
    }
}
