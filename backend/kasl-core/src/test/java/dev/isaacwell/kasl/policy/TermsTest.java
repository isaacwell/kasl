package dev.isaacwell.kasl.policy;

import static dev.isaacwell.kasl.policy.PolicyTestSupport.BASE;
import static dev.isaacwell.kasl.policy.PolicyTestSupport.TODAY;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.policy.internal.TermsPublicPages;
import dev.isaacwell.kasl.review.LaunchChecklist;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewAlerts;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestPolicyFacts;
import dev.isaacwell.kasl.web.PublicPageRequest;
import dev.isaacwell.kasl.web.internal.Sitemap;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.params.provider.CsvSource;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 이용약관: 종류가 보이는 조건(회원 모듈, 신고·임시조치를 하는 콘텐츠), 처리방침과 따로인 버전 관리, 시행 전 확인 목록, 공개 API·첫 HTML·sitemap, 사이트 공개 준비의 두 단계와 점검 알림.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class TermsTest {

    private static final String PUBLIC = "/api/public/terms";

    private static final String FIRST = "<h2>제1조(목적)</h2><p>이 약관은 사이트의 이용 조건을 정합니다.</p>";

    private static final String SECOND = "<h2>제1조(목적)</h2><p>이 약관은 사이트의 이용 조건과 절차를 정합니다.</p>"
            + "<h2>제2조(회원)</h2><p>회원은 약관에 동의하고 가입한 사람입니다.</p>";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private PolicyDocuments documents;

    @Autowired
    private ReviewAlerts reviewAlerts;

    @Autowired
    private LaunchChecklist launchChecklist;

    @Autowired
    private TestPolicyFacts.Mutable facts;

    @Autowired
    private Sitemap sitemap;

    @Autowired
    private TermsPublicPages pages;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Settings settings;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        facts.clear();
        sitemap.invalidate();
    }

    @AfterEach
    void restoreFacts() {
        // 같은 앱을 쓰는 다른 테스트에 사실과 설정이 남지 않게 한다.
        PolicyTestSupport.clearContacts(settings);
        facts.clear();
        sitemap.invalidate();
    }

    private AdminBrowser createSuperAdminBrowser() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    /** 회원 없이 누구에게나 물건을 파는 사이트로 만든다. */
    private void useSales() {
        facts.put("sales.kinds", "goods");
        facts.put("sales.buyers", "anyone");
        facts.put("sales.recurring", "none");
        facts.put("sales.contact", "02-0000-0000, shop@example.org");
    }

    /** 버전 1을 오늘 시행하고, 버전 2를 7일 뒤로 예약한 뒤 그날이 지나 시행되게 한다. */
    private void createTwoEnforcedVersions() {
        AdminBrowser browser = createSuperAdminBrowser();
        PolicyTestSupport.createEnforced(browser, PolicyKind.TERMS, FIRST, TODAY);
        PolicyTestSupport.createEnforced(browser, PolicyKind.TERMS, SECOND, TODAY.plusDays(7));
        clock.advance(Duration.ofDays(8));
        documents.enforceDue();
    }

    /** 이용약관의 첫 버전을 시행해 둔 최고관리자의 브라우저. */
    private AdminBrowser createBrowserWithFirstVersion() {
        facts.useSignupMode("open");
        AdminBrowser browser = createSuperAdminBrowser();
        PolicyTestSupport.createEnforced(browser, PolicyKind.TERMS, FIRST, TODAY);
        return browser;
    }

    private static JsonNode createSecondDraft(AdminBrowser browser) {
        return PolicyTestSupport.updateBody(browser, PolicyTestSupport.createDraft(browser, PolicyKind.TERMS), SECOND);
    }

    /** 불리한 변경인지의 답과 사유를 골라 시행한다. {@code null}이면 보내지 않는다. 초안을 만든 뒤 달라진 사이트 설정이 있으면 본문에 반영했다고 확인한다. */
    private static MockHttpServletResponse enforceSecond(AdminBrowser browser, JsonNode draft, LocalDate date,
            @Nullable Boolean adverse, @Nullable String earlyReason) {
        Map<String, @Nullable Object> body = PolicyTestSupport.enforceRequest(browser, draft, date);
        body.remove("adverseChange");
        if (adverse != null) {
            body.put("adverseChange", adverse);
        }
        if (earlyReason != null) {
            body.put("earlyReason", earlyReason);
        }
        return PolicyTestSupport.send(browser, draft, body);
    }

    private static List<String> errorFields(AdminBrowser browser, MockHttpServletResponse response) {
        List<String> fields = new ArrayList<>();
        for (JsonNode error : browser.json(response)
                .path("errors")) {
            fields.add(error.get("field")
                    .asString());
        }
        return fields;
    }

    private MockHttpServletResponse fetch(String path) {
        return admins.newBrowser()
                .get(path);
    }

    private JsonNode fetchJson(String path) {
        AdminBrowser visitor = admins.newBrowser();
        return visitor.json(visitor.get(path));
    }

    private static String text(MockHttpServletResponse response) throws Exception {
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    /** 그 주소를 색인에서 빼는지. 테스트용 앱은 사이트 전체의 색인을 막아 두어 HTML로는 구분되지 않으므로 제공자의 값을 본다. */
    private boolean noindex(String pattern, Map<String, String> params) {
        return pages.page(new PublicPageRequest(pattern, params, Locale.KOREAN, true, Map.of()))
                .orElseThrow()
                .meta()
                .noindex();
    }

    private List<String> kinds() {
        AdminBrowser browser = createSuperAdminBrowser();
        return browser.json(browser.get(BASE + "/kinds"))
                .path("kinds")
                .valueStream()
                .map(JsonNode::asString)
                .toList();
    }

    @Nested
    @DisplayName("kinds 테스트")
    class KindsTest {

        @Test
        @DisplayName("회원 모듈도 신고·임시조치를 하는 콘텐츠도 없는 사이트에는 이용약관이 없다")
        void kinds_noMemberModule_omitsTerms() {
            // When
            List<String> kinds = kinds();

            // Then
            assertThat(kinds).containsExactly("PRIVACY_POLICY", "INTERNAL_PLAN");
        }

        @Test
        @DisplayName("회원 모듈이 없어도 신고·임시조치를 하는 콘텐츠가 있으면 이용약관이 있고, 비회원에게 적용된다고 알린다")
        void kinds_reportTargetsOnly_includesTermsForGuests() {
            // Given
            facts.useReportTargets();
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode view = browser.json(browser.get(BASE + "/kinds"));

            // Then
            assertThat(List.of(kinds(), view.get("termsAudience")
                    .asString())).containsExactly(List.of("PRIVACY_POLICY", "INTERNAL_PLAN", "TERMS"), "GUESTS");
        }

        @ParameterizedTest
        @ValueSource(strings = {"open", "approval", "invite", "closed"})
        @DisplayName("회원 모듈이 있는 사이트는 가입 방식과 상관없이 끝에 이용약관을 둔다")
        void kinds_memberModule_includesTerms(String mode) {
            // Given
            facts.useSignupMode(mode);

            // When
            List<String> kinds = kinds();

            // Then
            assertThat(kinds).containsExactly("PRIVACY_POLICY", "INTERNAL_PLAN", "TERMS");
        }
    }

    @Nested
    @DisplayName("createDraft 테스트")
    class CreateDraftTest {

        @Test
        @DisplayName("회원 모듈도 신고·임시조치를 하는 콘텐츠도 없는 사이트는 이용약관의 초안을 만들 수 없다")
        void createDraft_noMemberModule_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            MockHttpServletResponse response = browser.postJson(BASE, "{\"kind\":\"TERMS\"}");

            // Then
            assertThat(List.of(response.getStatus(), errorFields(browser, response)))
                    .containsExactly(400, List.of("kind"));
        }

        @Test
        @DisplayName("첫 초안은 빈 본문이고 버전 번호는 처리방침과 따로 1부터 센다")
        void createDraft_afterPrivacyVersion_isBlankVersionOne() {
            // Given
            facts.useSignupMode("open");
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FIRST, TODAY);

            // When
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.TERMS);

            // Then
            assertThat(List.of(draft.get("bodyHtml")
                    .asString(),
                    draft.get("version")
                            .asInt(),
                    draft.get("missingContacts")
                            .size()))
                    .containsExactly("", 1, 0);
        }

        @Test
        @DisplayName("이용약관은 중대한 변경 대신 불리한 변경인지 묻는다: 중대한 변경의 답을 보내면 거부한다")
        void enforce_majorChange_isRejected() {
            // Given
            facts.useSignupMode("open");
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = createSecondDraft(browser);

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforceMarked(browser, draft, TODAY, true, false);

            // Then
            assertThat(List.of(response.getStatus(), errorFields(browser, response)))
                    .containsExactly(400, List.of("majorChange"));
        }
    }

    @Nested
    @DisplayName("enforce 테스트")
    class EnforceTest {

        @Test
        @DisplayName("직접 쓴 약관은 동의한 것으로 보는 조항이 없는지 묻고, 답하지 않으면 거부한다")
        void enforce_deemedConsentUnanswered_isRejected() {
            // Given
            facts.useSignupMode("open");
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.TERMS), FIRST);

            // When
            MockHttpServletResponse response = PolicyTestSupport.send(browser, draft, PolicyTestSupport.withAnswer(
                    PolicyTestSupport.enforceRequest(browser, draft, TODAY), "item:terms-no-deemed-consent", null));

            // Then
            assertThat(List.of(response.getStatus(), errorFields(browser, response)))
                    .containsExactly(400, List.of("answers.item:terms-no-deemed-consent"));
        }

        @Test
        @DisplayName("첫 버전은 오늘 시행되어 시행 중인 버전 번호가 되고, 처리방침의 버전은 그대로다")
        void enforce_firstVersion_becomesCurrent() {
            // Given
            facts.useSignupMode("open");
            AdminBrowser browser = createSuperAdminBrowser();
            boolean before = documents.currentTermsVersion()
                    .isPresent();

            // When
            PolicyTestSupport.createEnforced(browser, PolicyKind.TERMS, FIRST, TODAY);

            // Then
            assertThat(List.of(before, documents.currentTermsVersion()
                    .orElseThrow(),
                    documents.current(PolicyKind.PRIVACY_POLICY)
                            .isPresent()))
                    .containsExactly(false, 1, false);
        }

        @Test
        @DisplayName("뒤의 날짜로 시행하면 시행 예정이 되고, 취소하면 초안으로 돌아간다")
        void enforce_laterDate_canBeCancelled() {
            // Given
            facts.useSignupMode("open");
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode scheduled = PolicyTestSupport.createEnforced(browser, PolicyKind.TERMS, FIRST, TODAY.plusDays(3));

            // When
            MockHttpServletResponse response = browser.postJson(BASE + "/" + scheduled.get("id")
                    .asLong() + "/cancel-schedule", "{}");

            // Then
            assertThat(List.of(scheduled.get("status")
                    .asString(),
                    browser.json(response)
                            .get("status")
                            .asString()))
                    .containsExactly("SCHEDULED", "DRAFT");
        }

        @Test
        @DisplayName("시행 중인 약관을 바꾸는 버전은 회원에게 불리한 변경인지 답하지 않으면 거부한다")
        void enforce_newVersionWithoutAnswer_isRejected() {
            // Given
            AdminBrowser browser = createBrowserWithFirstVersion();
            JsonNode draft = createSecondDraft(browser);

            // When
            MockHttpServletResponse response = enforceSecond(browser, draft, TODAY.plusDays(30), null, null);

            // Then
            assertThat(List.of(response.getStatus(), errorFields(browser, response)))
                    .containsExactly(400, List.of("adverseChange"));
        }

        @Test
        @DisplayName("첫 버전에 불리한 변경인지의 답을 보내면 거부한다")
        void enforce_firstVersionWithAnswer_isRejected() {
            // Given
            facts.useSignupMode("open");
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = createSecondDraft(browser);

            // When
            MockHttpServletResponse response = enforceSecond(browser, draft, TODAY, false, null);

            // Then
            assertThat(List.of(response.getStatus(), errorFields(browser, response)))
                    .containsExactly(400, List.of("adverseChange"));
        }

        @Test
        @DisplayName("처리방침의 시행에 불리한 변경인지의 답을 보내면 거부한다")
        void enforce_privacyPolicyWithAnswer_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), FIRST);

            // When
            MockHttpServletResponse response = enforceSecond(browser, draft, TODAY, true, null);

            // Then
            assertThat(List.of(response.getStatus(), errorFields(browser, response)))
                    .containsExactly(400, List.of("adverseChange"));
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        @DisplayName("답은 중대한 변경과 다시 동의의 두 표시에 함께 적히고 감사 기록에 남는다")
        void enforce_answered_setsBothMarks(boolean adverse) {
            // Given
            AdminBrowser browser = createBrowserWithFirstVersion();
            JsonNode draft = createSecondDraft(browser);

            // When
            JsonNode enforced = browser.json(enforceSecond(browser, draft, TODAY.plusDays(30), adverse, null));

            // Then
            assertThat(List.of(enforced.get("majorChange")
                    .asBoolean(),
                    enforced.get("reconsentRequired")
                            .asBoolean(),
                    PolicyTestSupport.lastAuditDetail("policy.schedule")
                            .contains("\"adverseChange\": " + adverse)))
                    .containsExactly(adverse, adverse, true);
        }

        @Test
        @DisplayName("회원 모듈이 없는 사이트의 불리한 변경은 중대한 변경으로만 표시하고 다시 동의를 요구하지 않으며, 문구는 작성자를 말한다")
        void enforce_adverseWithoutMembers_setsMajorChangeOnly() {
            // Given
            facts.useGuestComments();
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.TERMS, FIRST, TODAY);
            JsonNode draft = createSecondDraft(browser);
            MockHttpServletResponse unanswered = enforceSecond(browser, draft, TODAY.plusDays(30), null, null);

            // When
            JsonNode enforced = browser.json(enforceSecond(browser, draft, TODAY.plusDays(30), true, null));

            // Then
            assertThat(List.of(browser.json(unanswered)
                    .get("errors")
                    .get(0)
                    .get("message")
                    .asString(),
                    enforced.get("majorChange")
                            .asBoolean(),
                    enforced.get("reconsentRequired")
                            .asBoolean()))
                    .containsExactly("작성자에게 불리한 변경이 있는지 선택해 주세요.", true, false);
        }

        @Test
        @DisplayName("회원과 비회원 댓글이 함께 있는 사이트는 비회원에게만 불리한 변경도 놓치지 않게 둘을 함께 말하고, 회원에게 다시 동의를 받는다")
        void enforce_adverseWithMembersAndGuests_namesBothAndRequiresReconsent() {
            // Given
            facts.useSignupMode("open");
            facts.useGuestComments();
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.TERMS, FIRST, TODAY);
            JsonNode draft = createSecondDraft(browser);
            MockHttpServletResponse unanswered = enforceSecond(browser, draft, TODAY.plusDays(30), null, null);

            // When
            JsonNode enforced = browser.json(enforceSecond(browser, draft, TODAY.plusDays(30), true, null));

            // Then
            assertThat(List.of(browser.json(unanswered)
                    .get("errors")
                    .get(0)
                    .get("message")
                    .asString(),
                    enforced.get("reconsentRequired")
                            .asBoolean()))
                    .containsExactly("회원이나 비회원에게 불리한 변경이 있는지 선택해 주세요.", true);
        }

        @Test
        @DisplayName("회원 모듈이 없는 사이트는 이용 제한과 동의에 관한 확인 항목을 묻지 않고, 시행한 버전의 항목은 뒤에 회원 기능을 더해도 그대로다")
        void enforce_withoutMembers_usesGuestChecklist() {
            // Given
            facts.useGuestComments();
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode enforced = PolicyTestSupport.createEnforced(browser, PolicyKind.TERMS, FIRST, TODAY);
            facts.useSignupMode("open");

            // When
            JsonNode read = browser.json(browser.get(BASE + "/" + enforced.get("id")
                    .asLong()));

            // Then
            assertThat(read.at("/enforcement/answers")
                    .valueStream()
                    .map(answer -> answer.get("item")
                            .asString("") + " "
                            + answer.get("answer")
                                    .asString())
                    .toList()).containsExactly("terms-measures ELSEWHERE", "terms-guest-important CONFIRMED");
        }

        @Test
        @DisplayName("시행 화면은 새 버전의 권장 시행일을 7일 뒤로, 불리한 변경의 가장 이른 시행일을 30일 뒤로 준다")
        void enforcement_newVersionDraft_showsBothRecommendedDates() {
            // Given
            AdminBrowser browser = createBrowserWithFirstVersion();

            // When
            JsonNode view = PolicyTestSupport.enforcement(browser, createSecondDraft(browser));

            // Then
            assertThat(List.of(view.get("recommendedEffectiveDate")
                    .asString(),
                    view.get("adverseEarliestEffectiveDate")
                            .asString()))
                    .containsExactly(TODAY.plusDays(7)
                            .toString(),
                            TODAY.plusDays(30)
                                    .toString());
        }

        @ParameterizedTest
        @CsvSource({"6, , 400", "6, 오탈자 정정, 200", "0, 오탈자 정정, 200", "7, , 200"})
        @DisplayName("불리하지 않은 변경은 권장 예고 일수(7일)보다 이르면 사유를 받고, 사유가 있으면 이르게도 시행한다")
        void enforce_favorableEarlierThanRecommended_requiresReason(int days, @Nullable String reason, int status) {
            // Given
            AdminBrowser browser = createBrowserWithFirstVersion();
            JsonNode draft = createSecondDraft(browser);

            // When
            MockHttpServletResponse response = enforceSecond(browser, draft, TODAY.plusDays(days), false, reason);

            // Then
            assertThat(List.of(response.getStatus(), errorFields(browser, response)))
                    .containsExactly(status, status == 400 ? List.of("earlyReason") : List.of());
        }

        @ParameterizedTest
        @CsvSource({"6, 청약철회 기간을 늘립니다., 오탈자 정정, 400, effectiveDate", "7, , , 400, changeReason",
                "7, 청약철회 기간을 늘립니다., , 200, ''"})
        @DisplayName("파는 사이트의 약관은 불리하지 않은 변경도 7일보다 이르게 시행할 수 없고, 바꾸는 이유가 있어야 한다")
        void enforce_sellingSite_requiresNoticeAndReason(int days, @Nullable String changeReason,
                @Nullable String earlyReason, int status, String field) {
            // Given
            useSales();
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.TERMS, FIRST, TODAY);
            JsonNode draft = createSecondDraft(browser);
            Map<String, @Nullable Object> body = PolicyTestSupport.enforceRequest(browser, draft, TODAY.plusDays(
                    days));
            body.put("changeReason", changeReason);
            body.put("earlyReason", earlyReason);

            // When
            MockHttpServletResponse response = PolicyTestSupport.send(browser, draft, body);

            // Then
            assertThat(List.of(response.getStatus(), String.join(",", errorFields(browser, response))))
                    .containsExactly(status, field);
        }

        @Test
        @DisplayName("파는 사이트가 약관을 변경하는 이유는 예고와 그 버전의 공개 응답에 있고 감사 로그에 남는다")
        void enforce_sellingSite_publishesChangeReason() {
            // Given
            useSales();
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.TERMS, FIRST, TODAY);

            // When
            PolicyTestSupport.createEnforced(browser, PolicyKind.TERMS, SECOND, TODAY.plusDays(7));

            // Then
            assertThat(List.of(fetchJson(PUBLIC).at("/current/upcoming/changeReason")
                    .asString(),
                    fetchJson("/api/public/terms/versions/2").path("changeReason")
                            .asString(),
                    fetchJson("/api/public/terms/versions/1").path("changeReason")
                            .isNull()))
                    .containsExactly("연락처를 바꿉니다.", "연락처를 바꿉니다.", true);
            assertThat(PolicyTestSupport.lastAuditDetail("policy.schedule")).contains("연락처를 바꿉니다.");
        }

        @Test
        @DisplayName("팔지 않는 사이트의 약관은 바꾸는 이유를 묻지 않고, 보내면 거부한다")
        void enforce_notSelling_rejectsChangeReason() {
            // Given
            AdminBrowser browser = createBrowserWithFirstVersion();
            JsonNode draft = createSecondDraft(browser);
            Map<String, @Nullable Object> body = PolicyTestSupport.enforceRequest(browser, draft, TODAY.plusDays(7));
            body.put("changeReason", "연락처를 바꿉니다.");

            // When
            MockHttpServletResponse response = PolicyTestSupport.send(browser, draft, body);

            // Then
            assertThat(errorFields(browser, response)).containsExactly("changeReason");
        }

        @ParameterizedTest
        @CsvSource({"29, ", "29, 법령 시행", "0, 법령 시행", "-1, 법령 시행"})
        @DisplayName("불리한 변경은 시행일이 30일 뒤보다 이르면 사유가 있어도 거부하고 정할 수 있는 가장 이른 날을 알린다")
        void enforce_adverseWithinThirtyDays_isRejected(int days, @Nullable String reason) {
            // Given
            AdminBrowser browser = createBrowserWithFirstVersion();
            JsonNode draft = createSecondDraft(browser);

            // When
            MockHttpServletResponse response = enforceSecond(browser, draft, TODAY.plusDays(days), true, reason);

            // Then
            assertThat(List.of(response.getStatus(), errorFields(browser, response), browser.json(response)
                    .at("/errors/0/message")
                    .asString()))
                    .containsExactly(400, List.of("effectiveDate"), "회원에게 불리한 변경은 시행일 30일 전부터 이용약관 화면에 예고해야 합니다. 시행일을 "
                            + TODAY.plusDays(30) + " 이후로 정해 주세요.");
        }

        @Test
        @DisplayName("불리한 변경은 30일 뒤부터 시행할 수 있다")
        void enforce_adverseAfterThirtyDays_isScheduled() {
            // Given
            AdminBrowser browser = createBrowserWithFirstVersion();
            JsonNode draft = createSecondDraft(browser);

            // When
            MockHttpServletResponse response = enforceSecond(browser, draft, TODAY.plusDays(30), true, null);

            // Then
            assertThat(browser.json(response)
                    .path("status")
                    .asString()).isEqualTo("SCHEDULED");
        }

        @Test
        @DisplayName("예약한 불리하지 않은 변경을 취소하고 불리하다고 답하면 앞서 알린 날수를 잇지 않고 그날부터 30일을 센다")
        void enforce_rescheduledAsAdverse_countsThirtyDaysFromThatDay() {
            // Given
            AdminBrowser before = createBrowserWithFirstVersion();
            long id = before.json(enforceSecond(before, createSecondDraft(before), TODAY.plusDays(30), false, null))
                    .get("id")
                    .asLong();
            clock.advance(Duration.ofDays(10));
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = browser.json(browser.postJson(BASE + "/" + id + "/cancel-schedule", "{}"));

            // When
            int original = enforceSecond(browser, draft, TODAY.plusDays(30), true, null).getStatus();

            // Then
            assertThat(List.of(original, enforceSecond(browser, draft, TODAY.plusDays(40), true, null).getStatus()))
                    .containsExactly(400, 200);
        }

        @Test
        @DisplayName("시행 예정을 취소하면 불리한 변경의 표시도 지워 다시 시행할 때 다시 답하게 한다")
        void cancelSchedule_adverseVersion_clearsMarks() {
            // Given
            AdminBrowser browser = createBrowserWithFirstVersion();
            JsonNode scheduled = browser.json(enforceSecond(browser, createSecondDraft(browser), TODAY.plusDays(30),
                    true, null));

            // When
            JsonNode cancelled = browser.json(browser.postJson(BASE + "/" + scheduled.get("id")
                    .asLong() + "/cancel-schedule", "{}"));

            // Then
            assertThat(List.of(cancelled.get("majorChange")
                    .asBoolean(),
                    cancelled.get("reconsentRequired")
                            .asBoolean()))
                    .containsExactly(false, false);
        }
    }

    @Nested
    @DisplayName("termsReconsentVersion 테스트")
    class TermsReconsentVersionTest {

        @Test
        @DisplayName("불리한 변경은 시행 예정인 동안에는 세지 않고 시행일이 되면 센다")
        void termsReconsentVersion_scheduledAdverse_countsFromEffectiveDate() {
            // Given
            AdminBrowser browser = createBrowserWithFirstVersion();
            enforceSecond(browser, createSecondDraft(browser), TODAY.plusDays(30), true, null);
            Optional<Integer> whileScheduled = documents.termsReconsentVersion();

            // When
            clock.advance(Duration.ofDays(31));
            documents.enforceDue();

            // Then
            assertThat(List.of(whileScheduled, documents.termsReconsentVersion()))
                    .containsExactly(Optional.empty(), Optional.of(2));
        }

        @Test
        @DisplayName("불리한 변경 뒤에 불리하지 않은 버전이 시행돼도 불리한 버전의 번호를 그대로 준다")
        void termsReconsentVersion_laterFavorableVersion_keepsAdverseVersion() {
            // Given
            AdminBrowser before = createBrowserWithFirstVersion();
            enforceSecond(before, createSecondDraft(before), TODAY.plusDays(30), true, null);
            clock.advance(Duration.ofDays(31));
            documents.enforceDue();
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            enforceSecond(browser, createSecondDraft(browser), TODAY.plusDays(31), false, "테스트");

            // Then
            assertThat(List.of(documents.currentTermsVersion(), documents.termsReconsentVersion()))
                    .containsExactly(Optional.of(3), Optional.of(2));
        }
    }

    @Nested
    @DisplayName("currentTerms 테스트")
    class CurrentTermsTest {

        @Test
        @DisplayName("회원 모듈도 신고·임시조치를 하는 콘텐츠도 없는 사이트의 공개 API와 첫 HTML은 404다")
        void current_noMemberModule_isNotFound() {
            // When
            List<Integer> statuses = List.of(fetch(PUBLIC).getStatus(), fetch("/terms").getStatus());

            // Then
            assertThat(statuses).containsExactly(404, 404);
        }

        @Test
        @DisplayName("회원 모듈이 없어도 신고·임시조치를 하는 콘텐츠가 있으면 시행하기 전의 공개 화면은 준비 중이다")
        void current_reportTargetsOnly_isPreparing() throws Exception {
            // Given
            facts.useReportTargets();

            // When
            JsonNode view = fetchJson(PUBLIC);
            String html = text(fetch("/terms"));

            // Then
            assertThat(List.of(view.get("current")
                    .isNull(), html.contains("이용약관을 준비하고 있습니다."))).containsExactly(true, true);
        }

        @Test
        @DisplayName("시행한 버전이 없으면 공개 API는 current가 null이고 첫 HTML은 색인하지 않는 준비 중이다")
        void current_draftOnly_isPreparing() throws Exception {
            // Given
            facts.useSignupMode("open");
            PolicyTestSupport.createDraft(createSuperAdminBrowser(), PolicyKind.TERMS);

            // When
            JsonNode view = fetchJson(PUBLIC);
            String html = text(fetch("/terms"));

            // Then
            assertThat(List.of(view.get("current")
                    .isNull(), html.contains("이용약관을 준비하고 있습니다."), noindex("/terms", Map.of())))
                    .containsExactly(true, true, true);
        }

        @Test
        @DisplayName("시행 중인 버전의 본문과 목차를 공개 API와 첫 HTML에 싣고 색인하게 둔다. 첫 HTML은 버전 번호도 적는다")
        void current_enforced_showsBodyWithContents() throws Exception {
            // Given
            facts.useSignupMode("open");
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.TERMS, SECOND, TODAY);

            // When
            String body = fetchJson(PUBLIC).path("current")
                    .path("renderedHtml")
                    .asString();
            String html = text(fetch("/terms"));

            // Then
            String link = "제2조(회원)</a>";
            assertThat(List.of(body.contains(link), html.contains("<h1>이용약관</h1>"), html.contains("</time><p>버전 1</p>"),
                    html.contains(link), noindex("/terms", Map.of()))).containsExactly(true, true, true, true, false);
        }

        @Test
        @DisplayName("시행 예약한 다음 버전은 번호와 시행 시각을 함께 주고, 첫 HTML에서 그 버전으로 링크한다")
        void current_withScheduledVersion_showsUpcoming() throws Exception {
            // Given
            facts.useSignupMode("open");
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.TERMS, FIRST, TODAY);
            PolicyTestSupport.createEnforced(browser, PolicyKind.TERMS, SECOND, TODAY.plusDays(7));

            // When
            String upcoming = fetchJson(PUBLIC).path("current")
                    .path("upcoming")
                    .toString();
            String html = text(fetch("/terms"));

            // Then
            assertThat(List.of(upcoming, html.contains("<a href=\"/terms/2\">시행 예정인 약관 보기: 버전 2 (2026-01-08 시행)</a>")))
                    .containsExactly("{\"version\":2,\"effectiveFrom\":\"2026-01-07T15:00:00Z\","
                            + "\"majorChange\":false,\"reconsentRequired\":false,\"changeReason\":null}", true);
        }

        @Test
        @DisplayName("시행 중인 버전이 있을 때만 sitemap에 /terms를 넣는다")
        void sitemap_enforced_includesPath() throws Exception {
            // Given
            facts.useSignupMode("open");
            sitemap.invalidate();
            String before = text(fetch("/sitemap.xml"));
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.TERMS, FIRST, TODAY);
            sitemap.invalidate();

            // When
            String after = text(fetch("/sitemap.xml"));

            // Then
            assertThat(List.of(before.contains("/terms</loc>"), after.contains("/terms</loc>")))
                    .containsExactly(false, true);
        }
    }

    @Nested
    @DisplayName("termsVersion 테스트")
    class TermsVersionTest {

        @Test
        @DisplayName("이전 버전의 본문과 적용 기간을 볼 수 있고, 그 주소의 첫 HTML은 색인하지 않는다")
        void version_archived_returnsBody() throws Exception {
            // Given
            facts.useSignupMode("open");
            createTwoEnforcedVersions();

            // When
            JsonNode view = fetchJson(PUBLIC + "/versions/1");
            String html = text(fetch("/terms/1"));

            // Then
            assertThat(List.of(view.path("status")
                    .asString(),
                    view.path("renderedHtml")
                            .asString(),
                    view.path("effectiveTo")
                            .asString(),
                    html.contains("<h1>이용약관 버전 1</h1>"), noindex("/terms/:version", Map.of("version", "1"))))
                    .containsExactly("ARCHIVED", FIRST, "2026-01-07T15:00:00Z", true, true);
        }

        @Test
        @DisplayName("시행 예정인 버전의 첫 HTML은 제목에서 시행 예정임을 알린다")
        void version_scheduled_titleSaysUpcoming() throws Exception {
            // Given
            facts.useSignupMode("open");
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.TERMS, FIRST, TODAY.plusDays(7));

            // When
            String html = text(fetch("/terms/1"));

            // Then
            assertThat(html).contains("<h1>시행 예정인 이용약관(버전 1)</h1>");
        }

        @Test
        @DisplayName("직전 버전과의 비교를 공개하고, 초안과 첫 버전의 비교는 404다")
        void comparison_enforcedVersions_returnsBothBodies() throws Exception {
            // Given
            facts.useSignupMode("open");
            createTwoEnforcedVersions();
            PolicyTestSupport.createDraft(createSuperAdminBrowser(), PolicyKind.TERMS);

            // When
            JsonNode view = fetchJson(PUBLIC + "/versions/2/comparison");
            String html = text(fetch("/terms/2/comparison"));
            List<Integer> statuses = List.of(fetch(PUBLIC + "/versions/1/comparison").getStatus(),
                    fetch(PUBLIC + "/versions/3/comparison").getStatus(), fetch("/terms/3/comparison").getStatus());

            // Then
            assertThat(List.of(view.path("previous")
                    .path("renderedHtml")
                    .asString(),
                    view.path("target")
                            .path("renderedHtml")
                            .asString(),
                    html.contains("<h1>이용약관 버전 2와 버전 1의 비교</h1>")))
                    .containsExactly(FIRST, SECOND, true);
            assertThat(statuses).containsExactly(404, 404, 404);
        }

        @Test
        @DisplayName("초안과 없는 버전, 처리방침의 버전 번호는 404다")
        void version_draftOrMissing_isNotFound() {
            // Given
            facts.useSignupMode("open");
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FIRST, TODAY);
            PolicyTestSupport.createDraft(browser, PolicyKind.TERMS);

            // When
            List<Integer> statuses = List.of(fetch(PUBLIC + "/versions/1").getStatus(), fetch("/terms/1").getStatus(),
                    fetch(PUBLIC + "/versions/9").getStatus());

            // Then
            assertThat(statuses).containsExactly(404, 404, 404);
        }
    }

    @Nested
    @DisplayName("사이트 공개 준비와 점검 알림 테스트")
    class LaunchTest {

        private List<String> termsSteps() {
            return launchChecklist.current()
                    .stream()
                    .filter(item -> item.step()
                            .code()
                            .startsWith("terms-"))
                    .map(item -> item.step()
                            .code() + " "
                            + item.status()
                                    .state())
                    .toList();
        }

        /** 이용약관 시행 단계의 이유를 고르는 이름 */
        private String effectReason() {
            return launchChecklist.current()
                    .stream()
                    .map(item -> item.step()
                            .reasonKey())
                    .filter(key -> key.startsWith("kasl.launch.step.terms-effect.reason."))
                    .map(key -> key.substring(key.lastIndexOf('.') + 1))
                    .findFirst()
                    .orElse("");
        }

        private boolean hasAlert() {
            return reviewAlerts.current()
                    .stream()
                    .anyMatch(alert -> alert.type()
                            .code()
                            .equals("terms-missing"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"open", "approval", "invite"})
        @DisplayName("가입을 받는 사이트에는 이용약관의 두 단계와 알림이 있고, 작성하면 초안 단계가, 시행하면 둘 다 끝나고 알림이 그친다")
        void launch_signupOpen_followsDocument(String mode) {
            // Given
            facts.useSignupMode(mode);
            AdminBrowser browser = createSuperAdminBrowser();
            List<String> before = termsSteps();
            boolean alertBefore = hasAlert();
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.TERMS), FIRST);
            List<String> drafted = termsSteps();

            // When
            PolicyTestSupport.enforce(browser, draft, TODAY);

            // Then
            assertThat(List.of(before, alertBefore, drafted, termsSteps(), hasAlert()))
                    .containsExactly(List.of("terms-draft OPEN", "terms-effect OPEN"), true,
                            List.of("terms-draft DONE", "terms-effect OPEN"),
                            List.of("terms-draft DONE", "terms-effect DONE"), false);
        }

        @Test
        @DisplayName("비회원을 다루지 않는 약관이 시행 중이면, 초안이 없을 때는 새 버전을 만들라고 하고 있으면 그 초안을 시행하라고 한다")
        void launch_guestsUncovered_reasonFollowsDraft() {
            // Given
            AdminBrowser browser = createBrowserWithFirstVersion();
            facts.useGuestComments();
            String withoutDraft = effectReason();

            // When
            createSecondDraft(browser);

            // Then
            assertThat(List.of(withoutDraft, effectReason())).containsExactly("guest-uncovered",
                    "guest-uncovered-draft");
        }

        @Test
        @DisplayName("비회원 댓글을 켠 뒤에는 시행 단계가 다시 할 일이고, 비회원을 다루는 새 버전을 예약하면 기다림, 시행되면 끝이다")
        void launch_guestsTurnedOnAfterEnforce_reopensUntilCovered() {
            // Given
            AdminBrowser browser = createBrowserWithFirstVersion();
            facts.useGuestComments();
            List<String> uncovered = termsSteps();

            // When
            enforceSecond(browser, createSecondDraft(browser), TODAY.plusDays(7), false, null);
            List<String> scheduled = termsSteps();
            clock.advance(Duration.ofDays(8));
            documents.enforceDue();

            // Then
            assertThat(List.of(uncovered, scheduled, termsSteps())).containsExactly(List.of("terms-draft DONE",
                    "terms-effect OPEN"), List.of("terms-draft DONE", "terms-effect WAITING"),
                    List.of(
                            "terms-draft DONE", "terms-effect DONE"));
        }

        @Test
        @DisplayName("비회원 댓글을 끈 채 예약한 버전은 기다릴 것이 아니라 시행 단계가 할 일로 남는다")
        void launch_scheduledWithoutGuests_staysOpen() {
            // Given
            AdminBrowser browser = createBrowserWithFirstVersion();
            int scheduled = enforceSecond(browser, createSecondDraft(browser), TODAY.plusDays(7), false, null)
                    .getStatus();

            // When
            facts.useGuestComments();

            // Then
            assertThat(List.of(scheduled, termsSteps())).containsExactly(200, List.of("terms-draft DONE",
                    "terms-effect OPEN"));
        }

        @Test
        @DisplayName("시행 예약하면 시행 단계는 기다림이다")
        void launch_scheduled_isWaiting() {
            // Given
            facts.useSignupMode("open");

            // When
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.TERMS, FIRST, TODAY.plusDays(7));

            // Then
            assertThat(termsSteps()).containsExactly("terms-draft DONE", "terms-effect WAITING");
        }

        @ParameterizedTest
        @CsvSource({"'', false, targets", "'', true, guest", "closed, false, targets", "closed, true, guest",
                "open, false, signup", "open, true, both"})
        @DisplayName("신고·임시조치를 하는 게시물을 받으면 회원 모듈이 없거나 가입을 닫았어도 두 단계와 알림이 있고, 이유는 시행하기 전에 받지 않는 것을 말한다")
        void launch_reportTargets_requiresTerms(String mode, boolean guests, String variant) {
            // Given
            if (!mode.isEmpty()) {
                facts.useSignupMode(mode);
            }
            if (guests) {
                facts.useGuestComments();
            } else {
                facts.put("report.targets", "member-post");
            }

            // When
            List<String> reasons = launchChecklist.current()
                    .stream()
                    .map(item -> item.step()
                            .reasonKey())
                    .filter(key -> key.startsWith("kasl.launch.step.terms-"))
                    .toList();
            List<String> alerts = reviewAlerts.current()
                    .stream()
                    .filter(alert -> alert.type()
                            .code()
                            .equals("terms-missing"))
                    .map(ReviewAlert::reason)
                    .toList();

            // Then
            assertThat(List.of(reasons, alerts)).containsExactly(List.of("kasl.launch.step.terms-draft.reason."
                    + variant, "kasl.launch.step.terms-effect.reason." + variant), List.of("no-current-" + variant));
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "closed"})
        @DisplayName("신고·임시조치를 하는 콘텐츠가 없으면, 회원 모듈이 없거나 가입을 닫은 사이트에는 단계도 알림도 없다")
        void launch_noSignup_hasNoStepsOrAlert(String mode) {
            // Given
            if (!mode.isEmpty()) {
                facts.useSignupMode(mode);
            }

            // When
            List<String> steps = termsSteps();

            // Then
            assertThat(List.of(steps, hasAlert())).containsExactly(List.of(), false);
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "closed"})
        @DisplayName("신고 대상이 댓글뿐이고 댓글을 받는 곳이 없으면 단계도 알림도 없지만, 이용약관은 만들 수 있다")
        void launch_commentsOff_hasNoStepsButStaysAvailable(String mode) {
            // Given
            if (!mode.isEmpty()) {
                facts.useSignupMode(mode);
            }
            facts.useReportTargets();

            // When
            List<String> steps = termsSteps();

            // Then
            assertThat(List.of(steps, hasAlert(), kinds()
                    .contains("TERMS"))).containsExactly(List.of(), false, true);
        }
    }
}
