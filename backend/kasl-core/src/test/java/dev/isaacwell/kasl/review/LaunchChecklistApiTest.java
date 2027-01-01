package dev.isaacwell.kasl.review;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.policy.PolicyAnswer;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PolicyTestSupport;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import dev.isaacwell.kasl.retention.RetentionAccessResponseNotice;
import dev.isaacwell.kasl.retention.RetentionSettings;
import dev.isaacwell.kasl.review.internal.CoreReviewAlertType;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestPolicyFacts;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 대시보드의 사이트 공개 준비: 단계와 분모, 실제 상태에서 센 완료, 미루기·되돌리기와 감사 기록, 점검 알림과의 관계, 내부 관리계획의 생략 기록. 인증은 우회하지 않는다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class LaunchChecklistApiTest {

    private static final String CHECKLIST = "/api/admin/dashboard/launch-checklist";

    private static final String OMISSION = "/api/admin/policy-documents/internal-plan/omission";

    private static final String DOCUMENTS = "/api/admin/policy-documents";

    private static final LocalDate TODAY = LocalDate.of(2026, 1, 1);

    private static final String FILLED = "<h2>처리 목적</h2><p>문의에 답하기 위해 처리합니다.</p>";

    /** 처리방침에 꼭 적는 연락처(처리자 이름, 성명, 전화번호)만 담은 저장 요청의 안쪽. */
    private static final String CONTACTS_MINIMUM = "\"processorName\":\"데모재단\",\"officerName\":\"김하늘\","
            + "\"officerPhone\":\"02-123-4567\"";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private Settings settings;

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private MutableClock clock;

    @Autowired
    private ReviewAlerts reviewAlerts;

    @Autowired
    private LaunchChecklist launchChecklist;

    @Autowired
    private TestPolicyFacts.Mutable facts;

    @Autowired
    private PolicyDocuments documents;

    @BeforeEach
    void cleanUp() {
        ReviewTestSupport.cleanUp(settings, ipAccess, clock);
        facts.clear();
    }

    @AfterEach
    void restore() {
        PolicyTestSupport.clearContacts(settings);
        // 사이트 이름은 한 번 정하면 비울 수 없어 테이블에서 지운다
        TestArticles.db()
                .sql("DELETE FROM kasl.setting WHERE key = :key")
                .param("key", SiteSettings.SITE_NAME.name())
                .update();
        settings.invalidate();
        facts.clear();
    }

    private static JsonNode checklist(AdminBrowser browser) {
        MockHttpServletResponse response = browser.get(CHECKLIST);
        assertThat(response.getStatus()).as("공개 준비 응답")
                .isEqualTo(200);
        return browser.json(response);
    }

    private static JsonNode step(JsonNode checklist, String code) {
        for (JsonNode step : checklist.path("steps")) {
            if (step.path("code")
                    .asString()
                    .equals(code)) {
                return step;
            }
        }
        throw new AssertionError("단계가 없습니다: " + code);
    }

    private static String state(AdminBrowser browser, String code) {
        return step(checklist(browser), code).path("state")
                .asString();
    }

    private static List<String> codes(JsonNode checklist) {
        List<String> codes = new ArrayList<>();
        for (JsonNode step : checklist.path("steps")) {
            codes.add(step.path("code")
                    .asString());
        }
        return codes;
    }

    /** 처리방침에 적는 연락처를 저장한 응답. */
    private static JsonNode saveContacts(AdminBrowser browser, String fields) {
        String version = browser.json(browser.get("/api/admin/policy-contacts"))
                .get("version")
                .asString();
        MockHttpServletResponse saved = browser.putJson("/api/admin/policy-contacts",
                "{" + fields + ",\"version\":\"" + version + "\"}");
        assertThat(saved.getStatus()).as("연락처 저장")
                .isEqualTo(200);
        return browser.json(saved);
    }

    private void chooseAccessNotice() {
        settings.set(RetentionSettings.ACCESS_RESPONSE_NOTICE, RetentionAccessResponseNotice.OMIT, SettingChange
                .withoutReason());
    }

    private static String json(Map<String, @Nullable Object> body) {
        return ReviewTestSupport.json(body);
    }

    private static JsonNode createDraft(AdminBrowser browser, String kind) {
        if (kind.equals(PolicyKind.PRIVACY_POLICY.name())) {
            // 국외 이전 질문에 답하지 않으면 처리방침을 시행할 수 없다
            PolicyTestSupport.answerNoOverseas(browser);
        }
        MockHttpServletResponse response = browser.postJson(DOCUMENTS, "{\"kind\":\"" + kind + "\"}");
        assertThat(response.getStatus()).as("초안 만들기 응답")
                .isEqualTo(201);
        return browser.json(response);
    }

    private static JsonNode updateBody(AdminBrowser browser, JsonNode draft, String html) {
        Map<String, @Nullable Object> body = new LinkedHashMap<>();
        body.put("bodyHtml", html);
        body.put("lockVersion", draft.get("lockVersion")
                .asLong());
        MockHttpServletResponse response = browser.putJson(DOCUMENTS + "/" + draft.get("id")
                .asLong(), json(body));
        assertThat(response.getStatus()).as("초안 수정 응답")
                .isEqualTo(200);
        return browser.json(response);
    }

    private static void enforcePrivacyPolicy(AdminBrowser browser, JsonNode draft, LocalDate date) {
        MockHttpServletResponse response = PolicyTestSupport.enforce(browser, draft, date);
        assertThat(response.getStatus()).as("시행 응답")
                .isEqualTo(200);
    }

    private static MockHttpServletResponse omit(AdminBrowser browser, @Nullable String entity,
            boolean underTenThousand) {
        Map<String, @Nullable Object> body = new LinkedHashMap<>();
        body.put("entity", entity);
        body.put("underTenThousand", underTenThousand);
        return browser.putJson(OMISSION, json(body));
    }

    private List<String> currentAlertKinds() {
        return reviewAlerts.current()
                .stream()
                .map(alert -> alert.type()
                        .code())
                .toList();
    }

    @Nested
    @DisplayName("checklist 테스트")
    class ChecklistTest {

        @Test
        @DisplayName("최고관리자가 아니면 공개 준비를 볼 수 없다")
        void checklist_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get(CHECKLIST);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("빈 사이트에서는 코어의 단계가 차례대로 나오고 분모가 단계 수다. 다음 할 일은 첫 할 일이다")
        void checklist_emptySite_listsCoreStepsInOrder() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            ReviewTestSupport.db()
                    .sql("UPDATE kasl.admin_user SET email_verified_at = NULL")
                    .update();

            // When
            JsonNode checklist = checklist(browser);

            // Then
            assertThat(List.of(codes(checklist), checklist.path("total")
                    .asInt(),
                    checklist.path("next")
                            .asString(),
                    step(checklist, "policy-contacts").path("duty")
                            .asString(),
                    step(checklist, "policy-contacts").path("deferrable")
                            .asBoolean(),
                    step(checklist, "policy-contacts").path("basis")
                            .asString()))
                    .containsExactly(List.of("mail-check", "site-name", "policy-contacts",
                            "privacy-policy-draft", "privacy-policy-effect", "privacy-training", "internal-plan"),
                            7, "mail-check",
                            "REQUIRED", false, "개인정보 보호법 제30조 ① 제6호");
            // 개인정보 처리방침과 내부 관리계획은 저마다 자기 메뉴의 화면으로 보낸다
            assertThat(List.of(step(checklist, "privacy-policy-draft").path("link")
                    .asString(),
                    step(checklist, "internal-plan").path("link")
                            .asString()))
                    .containsExactly("policy-documents", "internal-plan-documents");
        }

        @Test
        @DisplayName("만 14세 미만 가입을 켜면 아동용 안내 단계가 들어간다")
        void checklist_under14_addsChildPrivacy() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            List<String> codes = codes(checklist(browser));

            // Then
            assertThat(codes).containsSubsequence("privacy-policy-effect", "child-privacy", "internal-plan");
        }

        @Test
        @DisplayName("이메일을 확인한 최고관리자가 있으면 확인 이메일 단계가 완료다")
        void checklist_verifiedSuperAdmin_mailCheckDone() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            ReviewTestSupport.db()
                    .sql("UPDATE kasl.admin_user SET email = 'admin@example.org', email_verified_at = now()")
                    .update();

            // When
            String state = state(browser, "mail-check");

            // Then
            assertThat(state).isEqualTo("DONE");
        }

        @Test
        @DisplayName("사이트 이름을 채우면 사이트 이름 단계가 완료다")
        void checklist_siteName_done() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            String before = state(browser, "site-name");
            settings.set(SiteSettings.SITE_NAME, "ko", "데모재단", SettingChange.withoutReason());

            // When
            String after = state(browser, "site-name");

            // Then
            assertThat(List.of(before, after)).containsExactly("OPEN", "DONE");
        }

        @Test
        @DisplayName("법정 최소(처리자 이름, 성명, 전화번호)만 채우고 안내 문구를 정하면 연락처 단계는 완료이고, 권장하는 값이 남아도 단계를 따로 두지 않는다")
        void checklist_contactsMinimum_done() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            chooseAccessNotice();
            JsonNode saved = saveContacts(browser, CONTACTS_MINIMUM);

            // When
            JsonNode checklist = checklist(browser);

            // Then
            assertThat(List.of(step(checklist, "policy-contacts").path("state")
                    .asString(),
                    saved.path("missingRecommended")
                            .toString(),
                    codes(checklist).stream()
                            .filter(code -> code.startsWith("policy-contacts"))
                            .toList()))
                    .containsExactly("DONE", "[\"officerDepartment\",\"officerEmail\"]", List.of("policy-contacts"));
        }

        @Test
        @DisplayName("개인정보 처리방침에 적는 연락처를 모두 채우고 안내 문구를 정하면 연락처 단계가 완료다")
        void checklist_contacts_done() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            chooseAccessNotice();
            String before = state(browser, "policy-contacts");
            saveContacts(browser, "\"processorName\":\"데모재단\",\"officerName\":\"김하늘\",\"officerTitle\":\"사무국장\","
                    + "\"officerPhone\":\"02-123-4567\",\"officerEmail\":\"privacy@example.org\","
                    + "\"officerDepartment\":\"사무국\",\"accessDepartment\":\"사무국\","
                    + "\"accessContact\":\"02-123-4567\"");

            // When
            String after = state(browser, "policy-contacts");

            // Then
            assertThat(List.of(before, after)).containsExactly("OPEN", "DONE");
        }

        @Test
        @DisplayName("연락처를 다 채워도 열람 요구에 답변할 때 넣는 안내 문구를 정하지 않으면 할 일이고, 이유와 갈 곳이 그 선택을 가리킨다")
        void checklist_onlyAccessNoticeLeft_openWithReason() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            JsonNode before = step(checklist(browser), "policy-contacts");
            saveContacts(browser, CONTACTS_MINIMUM);

            // When
            JsonNode after = step(checklist(browser), "policy-contacts");

            // Then
            assertThat(before.path("link")
                    .asString()).isEqualTo("policy-contacts");
            assertThat(List.of(after.path("state")
                    .asString(),
                    after.path("link")
                            .asString()))
                    .containsExactly("OPEN", "access-response-notice");
            assertThat(after.path("reason")
                    .asString()).contains("모두 입력했습니다", "안내 문구를 누구에게 안내할지 선택하면 완료됩니다");
        }

        @Test
        @DisplayName("안내 문구를 정하지 않고 직접 쓴 처리방침이 시행 중이면 초안을 막을 일이 없으므로 연락처만으로 완료다")
        void checklist_policyInForceWithoutAccessNotice_done() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            JsonNode draft = updateBody(browser, createDraft(browser, "PRIVACY_POLICY"), FILLED);
            enforcePrivacyPolicy(browser, draft, TODAY);
            saveContacts(browser, CONTACTS_MINIMUM);

            // When
            String state = state(browser, "policy-contacts");

            // Then
            assertThat(state).isEqualTo("DONE");
        }

        @Test
        @DisplayName("담당부서만 적어 처리방침의 연락처가 끝나도 내부 관리계획 단계는 초안에 보호책임자의 성명이 필요하다고 알린다")
        void checklist_departmentOnly_internalPlanNotesOfficerName() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            chooseAccessNotice();
            saveContacts(browser,
                    "\"processorName\":\"데모재단\",\"officerDepartment\":\"사무국\",\"officerPhone\":\"02-123-4567\"");
            JsonNode checklist = checklist(browser);

            // When
            saveContacts(browser, CONTACTS_MINIMUM);
            JsonNode named = step(checklist(browser), "internal-plan");

            // Then
            assertThat(List.of(step(checklist, "policy-contacts").path("state")
                    .asString(),
                    step(checklist, "internal-plan").path("stateNote")
                            .asString(),
                    named.path("state")
                            .asString(),
                    named.path("stateNote")
                            .isNull()))
                    .containsExactly("DONE", "초안 작성 도우미로 초안을 만들려면 사이트 설정에 개인정보 보호책임자의 성명을 입력해야 합니다.", "OPEN", true);
        }

        @Test
        @DisplayName("초안에 작성할 자리가 남으면 할 일과 남은 수, 그 초안의 id를 주고 다 채우면 완료다")
        void checklist_draftPlaceholders_openThenDone() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            JsonNode draft = createDraft(browser, "PRIVACY_POLICY");
            draft = updateBody(browser, draft, "<p>[작성 필요: 처리 목적]</p><p>[작성 필요: 보유 기간]</p>");
            JsonNode before = step(checklist(browser), "privacy-policy-draft");

            // When
            updateBody(browser, draft, FILLED);
            JsonNode after = step(checklist(browser), "privacy-policy-draft");

            // Then
            assertThat(List.of(before.path("state")
                    .asString(),
                    before.path("stateNote")
                            .asString(),
                    before.path("linkId")
                            .asLong(),
                    after.path("state")
                            .asString()))
                    .containsExactly("OPEN", "[작성 필요] 2곳 남음", draft.get("id")
                            .asLong(), "DONE");
        }

        @Test
        @DisplayName("본문이 빈 초안은 작성할 자리가 없어도 초안을 쓴 것이 아니라 할 일이고, 그 초안의 id를 준다")
        void checklist_emptyDraft_open() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            JsonNode draft = createDraft(browser, "PRIVACY_POLICY");

            // When
            JsonNode created = step(checklist(browser), "privacy-policy-draft");
            updateBody(browser, draft, "<p> </p><p></p>");
            JsonNode blankLines = step(checklist(browser), "privacy-policy-draft");

            // Then
            assertThat(List.of(created.path("state")
                    .asString(),
                    created.path("stateNote")
                            .isNull(),
                    created.path("linkId")
                            .asLong(),
                    blankLines.path("state")
                            .asString()))
                    .containsExactly("OPEN", true, draft.get("id")
                            .asLong(), "OPEN");
        }

        @Test
        @DisplayName("도우미의 답으로 만든 초안에 [작성 필요]가 남으면 할 일과 남은 수를 주고, 다 채우면 완료, 다시 비우면 할 일이다")
        void checklist_composedDraft_followsRemainingPlaceholders() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            JsonNode draft = createDraft(browser, "PRIVACY_POLICY");
            PolicyTestSupport.fillMissing(browser, PolicyKind.PRIVACY_POLICY);
            MockHttpServletResponse response = browser.postJson(DOCUMENTS + "/" + draft.get("id")
                    .asLong() + "/compose",
                    "{\"lockVersion\":" + draft.get("lockVersion")
                            .asLong() + "}");
            JsonNode composed = browser.json(response);
            JsonNode afterCompose = step(checklist(browser), "privacy-policy-draft");

            // When
            JsonNode filled = updateBody(browser, composed, FILLED);
            String afterFill = state(browser, "privacy-policy-draft");
            updateBody(browser, filled, "");
            String afterClear = state(browser, "privacy-policy-draft");

            // Then
            assertThat(List.of(composed.path("placeholders")
                    .asInt() > 0,
                    afterCompose.path("state")
                            .asString(),
                    afterCompose.path("stateNote")
                            .asString(),
                    afterFill, afterClear))
                    .containsExactly(true, "OPEN", "[작성 필요] " + composed.path("placeholders")
                            .asInt() + "곳 남음", "DONE", "OPEN");
        }

        @Test
        @DisplayName("처리방침을 시행 예약하면 시행 단계는 기다림이고 점검 알림이 사라지며, 시행되면 완료다")
        void checklist_enforce_waitingThenDone() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            JsonNode draft = updateBody(browser, createDraft(browser, "PRIVACY_POLICY"), FILLED);
            enforcePrivacyPolicy(browser, draft, TODAY.plusDays(7));
            JsonNode scheduled = step(checklist(browser), "privacy-policy-effect");
            boolean alertWhileScheduled = currentAlertKinds().contains("privacy-policy-missing");

            // When
            clock.advance(Duration.ofDays(7));
            documents.enforceDue();
            // 시계를 옮기면 로그인 세션이 끝나므로 서비스로 센다(화면과 같은 판정)
            String after = launchChecklist.current()
                    .stream()
                    .filter(item -> item.step()
                            .code()
                            .equals("privacy-policy-effect"))
                    .findFirst()
                    .orElseThrow()
                    .status()
                    .state()
                    .name();

            // Then
            assertThat(List.of(scheduled.path("state")
                    .asString(),
                    scheduled.path("stateNote")
                            .asString(),
                    alertWhileScheduled, after, currentAlertKinds().contains("privacy-policy-missing")))
                    .containsExactly("WAITING", "2026. 1. 8. 시행 예정", false, "DONE", false);
        }
    }

    @Nested
    @DisplayName("deferral 테스트")
    class DeferralTest {

        @Test
        @DisplayName("목록 조회, 미루기, 되돌리기, 점검 알림은 요청마다 사이트 설정의 사실을 한 번만 모은다: 단계마다 다시 모으면 짧은 조회가 쌓여 대시보드가 느려진다")
        void dashboard_eachRequest_collectsFactsOnce() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            List<Integer> counts = new ArrayList<>();
            List<Supplier<MockHttpServletResponse>> requests = List.of(() -> browser.get(CHECKLIST),
                    () -> browser.post("/api/admin/launch-checklist/steps/site-name/deferral"),
                    () -> browser.delete("/api/admin/launch-checklist/steps/site-name/deferral"),
                    () -> browser.get("/api/admin/dashboard/review-alerts"));

            // When
            for (Supplier<MockHttpServletResponse> request : requests) {
                int before = facts.collected();
                assertThat(request.get()
                        .getStatus()).isEqualTo(200);
                counts.add(facts.collected() - before);
            }

            // Then
            assertThat(counts).containsExactly(1, 1, 1, 1);
        }

        @Test
        @DisplayName("권장 단계를 미루면 미룬 사람·시각과 함께 남고 감사 기록이 남는다. 되돌리면 다시 할 일이다")
        void defer_recommended_recordsAndResumes() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse deferred = browser.post("/api/admin/launch-checklist/steps/site-name/deferral");
            JsonNode afterDefer = browser.json(deferred);
            MockHttpServletResponse again = browser.post("/api/admin/launch-checklist/steps/site-name/deferral");
            MockHttpServletResponse resumed = browser.delete("/api/admin/launch-checklist/steps/site-name/deferral");
            JsonNode afterResume = browser.json(resumed);

            // Then
            assertThat(List.of(deferred.getStatus(), again.getStatus(), resumed.getStatus(),
                    afterDefer.path("deferred")
                            .asInt(),
                    step(afterDefer, "site-name").path("deferred")
                            .path("by")
                            .isMissingNode(),
                    step(afterResume, "site-name").path("deferred")
                            .isNull(),
                    ReviewTestSupport.auditCount("launch.step.defer"),
                    ReviewTestSupport.auditCount("launch.step.resume")))
                    .containsExactly(200, 200, 200, 1, false, true, 1L, 1L);
        }

        @Test
        @DisplayName("미룬 단계는 다음 할 일로 고르지 않는다")
        void defer_skipsInNext() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            ReviewTestSupport.db()
                    .sql("UPDATE kasl.admin_user SET email_verified_at = NULL")
                    .update();

            // When
            JsonNode result = browser.json(browser.post("/api/admin/launch-checklist/steps/mail-check/deferral"));

            // Then
            assertThat(result.path("next")
                    .asString()).isEqualTo("site-name");
        }

        @Test
        @DisplayName("법정 단계와 없는 단계는 미룰 수 없다(400)")
        void defer_requiredOrUnknown_isBadRequest() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            int required = browser.post("/api/admin/launch-checklist/steps/policy-contacts/deferral")
                    .getStatus();
            int unknown = browser.post("/api/admin/launch-checklist/steps/no-such-step/deferral")
                    .getStatus();

            // Then
            assertThat(List.of(required, unknown, ReviewTestSupport.auditCount("launch.step.defer")))
                    .containsExactly(400, 400, 0L);
        }

        @Test
        @DisplayName("최고관리자가 아니면 미룰 수 없다(403)")
        void defer_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.post("/api/admin/launch-checklist/steps/site-name/deferral");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("reviewAlerts 테스트")
    class ReviewAlertsTest {

        @Test
        @DisplayName("공개 준비가 맡은 알림은 최고관리자의 할 일에서 빠지고, 알림 제공자는 그대로 낸다")
        void reviewAlerts_coveredKinds_areExcluded() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            List<String> shown = ReviewTestSupport.alertKinds(browser);

            // Then
            assertThat(List.of(shown.contains("privacy-policy-missing"), shown.contains("internal-plan-missing"),
                    currentAlertKinds().contains("privacy-policy-missing"), currentAlertKinds().contains(
                            "internal-plan-missing")))
                    .containsExactly(false, false, true, true);
        }

        @Test
        @DisplayName("이용약관에만 쓰는 질문이 바뀌면 이용약관 화면으로 가는 알림만 낸다")
        void alerts_termsQuestionChanged_linksToTerms() {
            // Given
            facts.useSignupMode("open");
            admins.createSuperAdmin();
            settings.set(PolicyQuestions.ANSWERS, null, Map.of("terms-automated-signup",
                    new PolicyQuestions.Stored(PolicyAnswer.of(Map.of("choice", "disallow")), 99,
                            PolicyQuestions.CATALOG)),
                    SettingChange.withoutReason());

            // When
            List<String> changed = currentAlertKinds().stream()
                    .filter(kind -> kind.endsWith("-questions-changed"))
                    .toList();

            // Then
            assertThat(changed).containsExactly("terms-questions-changed");
            assertThat(CoreReviewAlertType.TERMS_QUESTIONS_CHANGED.link()).isEqualTo("terms-documents");
        }

        @Test
        @DisplayName("단계가 할 일인 것과 그 단계가 맡은 알림이 있는 것이 늘 같다")
        void consistency_stepOpen_matchesAlert() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            List<String> mismatches = new ArrayList<>();

            // When
            mismatches.addAll(mismatches());
            omit(browser, "ORGANIZATION", true);
            mismatches.addAll(mismatches());
            browser.delete(OMISSION);
            mismatches.addAll(mismatches());
            // 시행을 예약하면 할 일이 아니라 기다림이고 알림도 없다
            enforcePrivacyPolicy(browser, updateBody(browser, createDraft(browser, "PRIVACY_POLICY"), FILLED), TODAY
                    .plusDays(7));
            mismatches.addAll(mismatches());

            // Then
            assertThat(mismatches).isEmpty();
        }

        private List<String> mismatches() {
            List<String> alerts = currentAlertKinds();
            List<String> found = new ArrayList<>();
            for (LaunchChecklist.Evaluated item : launchChecklist.current()) {
                boolean open = item.status()
                        .state() == LaunchStepState.OPEN;
                for (ReviewAlertType type : item.step()
                        .alertKinds()) {
                    if (open != alerts.contains(type.code())) {
                        found.add(item.step()
                                .code() + "/" + type.code());
                    }
                }
            }
            return found;
        }
    }

    @Nested
    @DisplayName("omission 테스트")
    class OmissionTest {

        @Test
        @DisplayName("생략함을 고르면 고른 사람과 날짜가 남고 내부 관리계획 단계가 완료, 알림이 사라진다")
        void omit_recorded_completesStep() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = omit(browser, "SMALL_BUSINESS", true);
            JsonNode step = step(checklist(browser), "internal-plan");

            // Then
            JsonNode omission = browser.json(response)
                    .path("omission");
            assertThat(List.of(response.getStatus(), omission.path("entity")
                    .asString(),
                    omission.path("recordedByName")
                            .asString()
                            .isEmpty(),
                    step.path("state")
                            .asString(),
                    step.path("stateNote")
                            .asString()
                            .startsWith("생략함: 2026. 1. 1."),
                    currentAlertKinds().contains("internal-plan-missing"),
                    ReviewTestSupport.auditCount("policy.internal-plan.omit")))
                    .containsExactly(200, "SMALL_BUSINESS", false, "DONE", true, false, 1L);
        }

        @Test
        @DisplayName("구분을 고르지 않거나 1만 명 미만을 확인하지 않으면 기록하지 않는다(400)")
        void omit_missingConditions_isBadRequest() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            int noEntity = omit(browser, null, true).getStatus();
            int notUnder = omit(browser, "INDIVIDUAL", false).getStatus();

            // Then
            assertThat(List.of(noEntity, notUnder, ReviewTestSupport.auditCount("policy.internal-plan.omit")))
                    .containsExactly(400, 400, 0L);
        }

        @Test
        @DisplayName("시행 중이거나 시행을 예약한 내부 관리계획이 있으면 생략함으로 기록하지 않고(400), 화면이 알릴 수 있게 그 사실을 준다")
        void omit_planExists_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            boolean before = browser.json(browser.get(OMISSION))
                    .path("planExists")
                    .asBoolean();
            enforcePrivacyPolicy(browser, updateBody(browser, createDraft(browser, "INTERNAL_PLAN"), FILLED), TODAY
                    .plusDays(7));

            // When
            int scheduled = omit(browser, "INDIVIDUAL", true).getStatus();
            clock.advance(Duration.ofDays(8));
            int enforced = omit(admins.loginAsSuperAdmin(), "INDIVIDUAL", true).getStatus();

            // Then
            JsonNode view = admins.loginAsSuperAdmin()
                    .json(admins.loginAsSuperAdmin()
                            .get(OMISSION));
            assertThat(List.of(before, scheduled, enforced, view.path("planExists")
                    .asBoolean(),
                    view.path("omission")
                            .isNull()))
                    .containsExactly(false, 400, 400, true, true);
        }

        @Test
        @DisplayName("생략 기록을 취소하면 단계가 다시 할 일이고 감사 기록이 남는다")
        void cancel_recorded_reopensStep() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            omit(browser, "INDIVIDUAL", true);

            // When
            MockHttpServletResponse response = browser.delete(OMISSION);

            // Then
            assertThat(List.of(response.getStatus(), browser.json(browser.get(OMISSION))
                    .path("omission")
                    .isNull(), state(browser, "internal-plan"),
                    ReviewTestSupport.auditCount("policy.internal-plan.omit-cancel")))
                    .containsExactly(200, true, "OPEN", 1L);
        }

        @Test
        @DisplayName("최고관리자가 아니면 생략 기록을 읽거나 쓸 수 없다(403)")
        void omit_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            int read = browser.get(OMISSION)
                    .getStatus();
            int write = omit(browser, "INDIVIDUAL", true).getStatus();

            // Then
            assertThat(List.of(read, write)).containsExactly(403, 403);
        }
    }
}
