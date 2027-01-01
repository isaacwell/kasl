package dev.isaacwell.kasl.policy;

import static dev.isaacwell.kasl.policy.PolicyTestSupport.BASE;
import static dev.isaacwell.kasl.policy.PolicyTestSupport.TODAY;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.review.ReviewAlerts;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestPolicyFacts;
import dev.isaacwell.kasl.web.internal.Sitemap;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
 * 아동용 개인정보 안내: 종류가 보이는 조건(만 14세 미만 가입), 처리방침과 따로인 버전 관리, 쉬운 말 초안, 예고 일수 없는 시행, 공개 API·첫 HTML·sitemap, 점검 알림 두 가지(없음,
 * 처리방침이 바뀌거나 바뀔 때 확인)와 "확인함".
 */
@KaslIntegrationTest(classes = TestApplication.class)
class ChildPrivacyTest {

    private static final String ALERTS = "/api/admin/dashboard/review-alerts";

    private static final String PUBLIC = "/api/public/child-privacy";

    private static final String CHILD_BODY = "<h2>내 정보는 무엇에 이용되나요?</h2><p>회원 가입에 써요.</p>";

    private static final String CHILD_REVISED = "<h2>내 정보는 무엇에 이용되나요?</h2><p>회원 가입과 문의 답변에 써요.</p>";

    private static final String PRIVACY_BODY = "<h2>처리 목적</h2><p>문의에 답하기 위해 처리합니다.</p>";

    private static final String PRIVACY_REVISED = "<h2>처리 목적</h2><p>문의와 행사 신청을 처리합니다.</p>";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private PolicyDocuments documents;

    @Autowired
    private ReviewAlerts reviewAlerts;

    @Autowired
    private TestPolicyFacts.Mutable facts;

    @Autowired
    private Sitemap sitemap;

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

    /** 도우미의 질문 하나에 답한다. */
    private static void answer(AdminBrowser browser, PolicyKind kind, String question, String choice) {
        long version = browser.json(browser.get(PolicyTestSupport.QUESTIONS + "?kind=" + kind))
                .get("version")
                .asLong();
        MockHttpServletResponse response = browser.putJson(PolicyTestSupport.QUESTIONS,
                PolicyTestSupport.json(Map.of("kind", kind, "version", version, "answers",
                        Map.of(question, PolicyAnswer.of(Map.of("choice", choice))))));
        assertThat(response.getStatus()).as("도우미의 답 저장 응답")
                .isEqualTo(200);
    }

    private static List<String> kinds(AdminBrowser browser) {
        List<String> kinds = new ArrayList<>();
        for (JsonNode kind : browser.json(browser.get(BASE + "/kinds"))
                .path("kinds")) {
            kinds.add(kind.asString());
        }
        return kinds;
    }

    private static List<String> alertKinds(AdminBrowser browser) {
        List<String> kinds = new ArrayList<>();
        for (JsonNode alert : browser.json(browser.get(ALERTS))) {
            kinds.add(alert.path("kind")
                    .asString());
        }
        return kinds;
    }

    private static String alertText(AdminBrowser browser, String kind) {
        for (JsonNode alert : browser.json(browser.get(ALERTS))) {
            if (alert.path("kind")
                    .asString()
                    .equals(kind)) {
                return alert.path("message")
                        .asString();
            }
        }
        return "";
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

    private static String text(MockHttpServletResponse response) throws Exception {
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    @Nested
    @DisplayName("kinds 테스트")
    class KindsTest {

        @Test
        @DisplayName("만 14세 미만 가입을 켜지 않은 사이트에는 아동용 개인정보 안내가 없다")
        void kinds_under14Off_omitsChildPrivacy() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            List<String> kinds = kinds(browser);

            // Then
            assertThat(kinds).containsExactly("PRIVACY_POLICY", "INTERNAL_PLAN");
        }

        @Test
        @DisplayName("만 14세 미만 가입을 법정대리인 동의로 켠 사이트는 처리방침 다음에 아동용 개인정보 안내를 둔다")
        void kinds_under14On_includesChildPrivacy() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            List<String> kinds = kinds(browser);

            // Then
            assertThat(kinds).containsExactly("PRIVACY_POLICY", "CHILD_PRIVACY", "INTERNAL_PLAN");
        }

        @Test
        @DisplayName("종류 목록은 처리방침과 같이 최고관리자만 본다")
        void kinds_notSuperAdmin_isForbidden() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get(BASE + "/kinds");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("createDraft 테스트")
    class CreateDraftTest {

        @Test
        @DisplayName("만 14세 미만 가입을 켜지 않은 사이트는 아동용 안내의 초안을 만들 수 없다")
        void createDraft_under14Off_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            MockHttpServletResponse response = browser.postJson(BASE, "{\"kind\":\"CHILD_PRIVACY\"}");

            // Then
            assertThat(errorFields(browser, response)).containsExactly("kind");
        }

        @Test
        @DisplayName("도우미로 채운 아동용 안내의 첫 초안은 쉬운 말 제목과 작성할 자리로 시작한다")
        void createDraft_under14On_startsWithEasyTemplate() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode draft = PolicyTestSupport.createComposed(browser, PolicyKind.CHILD_PRIVACY);

            // Then
            assertThat(List.of(draft.get("bodyHtml")
                    .asString()
                    .contains("<h2>내 정보를 언제까지 보관(저장)하나요?</h2>"),
                    draft.get("placeholders")
                            .asInt() > 0,
                    draft.get("version")
                            .asInt()))
                    .containsExactly(true, true, 1);
        }

        @Test
        @DisplayName("아동용 안내의 버전 번호는 처리방침과 따로 1부터 센다")
        void createDraft_afterPrivacyVersions_countsOwnVersion() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, PRIVACY_BODY, TODAY);

            // When
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.CHILD_PRIVACY);

            // Then
            assertThat(draft.get("version")
                    .asInt()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("enforce 테스트")
    class EnforceTest {

        @Test
        @DisplayName("초안의 작성할 자리가 남아 있으면 처리방침처럼 시행할 수 없다")
        void enforce_placeholdersRemain_isRejected() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.CHILD_PRIVACY);

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforce(browser, draft, TODAY);

            // Then
            assertThat(errorFields(browser, response)).containsExactly("bodyHtml");
        }

        @Test
        @DisplayName("일을 맡긴 곳이 없다고 하고 운영은 맡겼다고 답했으면 처리방침처럼 본문이 실제와 같다는 확인을 받는다")
        void enforce_agencyMismatch_requiresConfirmation() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createSuperAdminBrowser();
            answer(browser, PolicyKind.INTERNAL_PLAN, "plan-agency", "agency");
            answer(browser, PolicyKind.CHILD_PRIVACY, "child-trustees", "none");
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.CHILD_PRIVACY), CHILD_BODY);
            Map<String, @Nullable Object> request = PolicyTestSupport.enforceRequest(browser, draft, TODAY);

            // When
            MockHttpServletResponse rejected = PolicyTestSupport.send(browser, draft, PolicyTestSupport.withAnswer(
                    request, "agency-mismatch", null));
            MockHttpServletResponse accepted = PolicyTestSupport.send(browser, draft, request);

            // Then
            assertThat(errorFields(browser, rejected)).containsExactly("answers.agency-mismatch");
            assertThat(accepted.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("시행 중인 버전이 있어도 예고 일수 없이 오늘 새 버전을 시행할 수 있다")
        void enforce_secondVersionToday_needsNoNotice() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.CHILD_PRIVACY, CHILD_BODY, TODAY);
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.CHILD_PRIVACY), CHILD_REVISED);

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforce(browser, draft, TODAY);

            // Then
            assertThat(browser.json(response)
                    .get("status")
                    .asString()).isEqualTo("CURRENT");
        }

        @Test
        @DisplayName("뒤의 날짜로 시행하면 시행 예정이 되고, 취소하면 초안으로 돌아간다")
        void enforce_laterDate_canBeCancelled() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode scheduled = PolicyTestSupport.createEnforced(browser, PolicyKind.CHILD_PRIVACY, CHILD_BODY,
                    TODAY.plusDays(3));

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
        @DisplayName("중대한 변경인지는 아동용 안내에 묻지 않고, 답을 보내면 거부한다")
        void enforce_majorChange_isRejected() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.CHILD_PRIVACY), CHILD_BODY);

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforceMarked(browser, draft, TODAY, true, false);

            // Then
            assertThat(errorFields(browser, response)).containsExactly("majorChange");
        }

        @Test
        @DisplayName("아동용 안내를 고쳐 시행해도 처리방침의 버전은 그대로다")
        void enforce_childVersion_keepsPrivacyVersions() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, PRIVACY_BODY, TODAY);
            PolicyTestSupport.createEnforced(browser, PolicyKind.CHILD_PRIVACY, CHILD_BODY, TODAY);

            // When
            PolicyTestSupport.createEnforced(browser, PolicyKind.CHILD_PRIVACY, CHILD_REVISED, TODAY);

            // Then
            assertThat(List.of(documents.currentPrivacyPolicyVersion(), documents.current(PolicyKind.CHILD_PRIVACY)
                    .orElseThrow()
                    .version())).containsExactly("1", 2);
        }
    }

    @Nested
    @DisplayName("currentChildPrivacy 테스트")
    class CurrentChildPrivacyTest {

        @Test
        @DisplayName("만 14세 미만 가입을 켜지 않은 사이트의 공개 API와 첫 HTML은 404다")
        void current_under14Off_isNotFound() {
            // Given
            PolicyTestSupport.createDraft(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY);

            // When
            List<Integer> statuses = List.of(fetch(PUBLIC).getStatus(), fetch("/privacy/children").getStatus());

            // Then
            assertThat(statuses).containsExactly(404, 404);
        }

        @Test
        @DisplayName("켰지만 시행한 버전이 없으면 공개 API는 current가 null이다")
        void current_noVersion_isNull() {
            // Given
            facts.enableUnder14();
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode view = visitor.json(visitor.get(PUBLIC));

            // Then
            assertThat(view.get("current")
                    .isNull()).isTrue();
        }

        @Test
        @DisplayName("켰지만 시행한 버전이 없으면 첫 HTML은 404가 아니라 준비 중과 처리방침 링크를 보인다")
        void firstHtml_noVersion_showsPreparing() throws Exception {
            // Given
            facts.enableUnder14();

            // When
            String html = text(fetch("/privacy/children"));

            // Then
            assertThat(html).contains("아동용 개인정보 안내를 준비하고 있습니다", "href=\"/privacy\"");
        }

        @Test
        @DisplayName("시행 중인 버전의 본문을 공개 API와 첫 HTML에 싣는다")
        void current_enforced_showsBody() throws Exception {
            // Given
            facts.enableUnder14();
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.CHILD_PRIVACY, CHILD_BODY, TODAY);
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode view = visitor.json(visitor.get(PUBLIC));
            String html = text(fetch("/privacy/children"));

            // Then
            assertThat(List.of(view.path("current")
                    .path("version")
                    .asInt(), html.contains("회원 가입에 써요."))).containsExactly(1, true);
        }

        @Test
        @DisplayName("제목이 둘 이상인 안내는 공개 API와 첫 HTML에 목차를 싣는다")
        void current_sectionedBody_hasContents() throws Exception {
            // Given
            facts.enableUnder14();
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.CHILD_PRIVACY,
                    CHILD_BODY + "<h2>어떤 정보를 받나요?</h2><p>이름과 이메일이에요.</p>", TODAY);
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode view = visitor.json(visitor.get(PUBLIC));
            String html = text(fetch("/privacy/children"));

            // Then
            String link = "<a href=\"#sec-어떤-정보를-받나요\">어떤 정보를 받나요?</a>";
            assertThat(List.of(view.path("current")
                    .path("renderedHtml")
                    .asString()
                    .contains(link), html.contains(link))).containsExactly(true, true);
        }

        @Test
        @DisplayName("시행 예정인 버전은 공개하지 않는다")
        void current_scheduledOnly_isPreparing() {
            // Given
            facts.enableUnder14();
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.CHILD_PRIVACY, CHILD_BODY,
                    TODAY.plusDays(2));
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode view = visitor.json(visitor.get(PUBLIC));

            // Then
            assertThat(view.get("current")
                    .isNull()).isTrue();
        }

        @Test
        @DisplayName("시행 중인 버전이 있으면 sitemap에 /privacy/children을 넣는다")
        void sitemap_enforced_includesPath() throws Exception {
            // Given
            facts.enableUnder14();
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.CHILD_PRIVACY, CHILD_BODY, TODAY);
            sitemap.invalidate();

            // When
            String xml = text(fetch("/sitemap.xml"));

            // Then
            assertThat(xml).contains("/privacy/children</loc>");
        }

        @Test
        @DisplayName("시행 중인 버전이 없으면 sitemap에 넣지 않는다")
        void sitemap_noVersion_omitsPath() throws Exception {
            // Given
            facts.enableUnder14();
            sitemap.invalidate();

            // When
            String xml = text(fetch("/sitemap.xml"));

            // Then
            assertThat(xml).doesNotContain("/privacy/children");
        }
    }

    @Nested
    @DisplayName("reviewAlerts 테스트")
    class ReviewAlertsTest {

        /** 처리방침 버전 1과 아동용 안내 버전 1을 오늘 시행하고, 처리방침 버전 2를 7일 뒤로 예고한다. */
        private AdminBrowser createScheduledPrivacyChange() {
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, PRIVACY_BODY, TODAY);
            PolicyTestSupport.createEnforced(browser, PolicyKind.CHILD_PRIVACY, CHILD_BODY, TODAY);
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, PRIVACY_REVISED, TODAY.plusDays(7));
            return browser;
        }

        @Test
        @DisplayName("만 14세 미만 가입을 켰는데 시행 중인 아동용 안내가 없으면 알림을 내고, 할 일에서는 사이트 공개 준비가 맡는다")
        void reviewAlerts_under14OnWithoutChild_showsMissing() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            List<String> kinds = reviewAlerts.current()
                    .stream()
                    .map(alert -> alert.type()
                            .code())
                    .toList();

            // Then
            assertThat(List.of(kinds.contains("child-privacy-missing"), alertKinds(browser).contains(
                    "child-privacy-missing"))).containsExactly(true, false);
        }

        @Test
        @DisplayName("시행 중인 아동용 안내를 만든 뒤 시스템의 사실이 바뀌면 갱신 필요를 알린다")
        void reviewAlerts_childFactsChanged_showsOutdated() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, PRIVACY_BODY, TODAY);
            PolicyTestSupport.createEnforced(browser, PolicyKind.CHILD_PRIVACY, CHILD_BODY, TODAY);
            facts.put("member.under-14.guardian", "phone-identity;PT72H");

            // When
            List<String> kinds = alertKinds(browser);

            // Then
            assertThat(kinds).contains("child-privacy-outdated");
        }

        @Test
        @DisplayName("만 14세 미만 가입을 켜지 않은 사이트에는 아동용 안내 알림이 없다")
        void reviewAlerts_under14Off_showsNoChildAlerts() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            List<String> kinds = alertKinds(browser);

            // Then
            assertThat(kinds).doesNotContain("child-privacy-missing", "child-privacy-check");
        }

        @Test
        @DisplayName("아동용 안내를 시행할 때 시행 중이던 처리방침에는 맞춰 본 것으로 보아 확인 알림을 띄우지 않는다")
        void reviewAlerts_childAfterPrivacy_showsNoCheck() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, PRIVACY_BODY, TODAY);
            PolicyTestSupport.createEnforced(browser, PolicyKind.CHILD_PRIVACY, CHILD_BODY, TODAY);

            // When
            List<String> kinds = alertKinds(browser);

            // Then
            assertThat(kinds).doesNotContain("child-privacy-missing", "child-privacy-check");
        }

        @Test
        @DisplayName("처리방침의 새 버전이 시행 예정이 되면 시행일을 넣어 아동용 안내도 같은 날로 예약하라고 알린다")
        void reviewAlerts_privacyScheduled_showsCheckWithDate() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createScheduledPrivacyChange();

            // When
            String text = alertText(browser, "child-privacy-check");

            // Then
            assertThat(text).isEqualTo("처리방침이 변경됩니다(버전 2, 2026. 1. 8. 시행). 아동용 개인정보 안내도 맞는지 확인하세요. "
                    + "수정할 내용이 있으면 수정한 안내를 같은 날(2026. 1. 8.)이나 그 전에 시행하도록 예약하세요.");
        }

        @Test
        @DisplayName("아동용 안내만 있던 사이트에 처리방침이 시행되면 바뀐 처리방침을 확인하라고 알린다")
        void reviewAlerts_privacyEnforcedAfterChild_showsChanged() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.CHILD_PRIVACY, CHILD_BODY, TODAY);
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, PRIVACY_BODY, TODAY);

            // When
            String text = alertText(browser, "child-privacy-check");

            // Then
            assertThat(text).isEqualTo("처리방침이 변경되었습니다(버전 1, 2026. 1. 1. 시행). 아동용 개인정보 안내도 맞는지 확인하세요.");
        }

        @Test
        @DisplayName("아동용 안내의 새 버전을 처리방침의 시행일과 같은 날로 예약하면 알림이 사라진다")
        void reviewAlerts_childScheduledSameDay_clearsCheck() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createScheduledPrivacyChange();

            // When
            PolicyTestSupport.createEnforced(browser, PolicyKind.CHILD_PRIVACY, CHILD_REVISED, TODAY.plusDays(7));

            // Then
            assertThat(alertKinds(browser)).doesNotContain("child-privacy-check");
        }

        @Test
        @DisplayName("아동용 안내의 새 버전을 처리방침의 시행일보다 뒤로 예약하면 알림이 남는다")
        void reviewAlerts_childScheduledLater_keepsCheck() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createScheduledPrivacyChange();

            // When
            PolicyTestSupport.createEnforced(browser, PolicyKind.CHILD_PRIVACY, CHILD_REVISED, TODAY.plusDays(8));

            // Then
            assertThat(alertKinds(browser)).contains("child-privacy-check");
        }

        @Test
        @DisplayName("아동용 안내의 새 버전을 오늘 시행해도 알림이 사라진다")
        void reviewAlerts_newChildVersionToday_clearsCheck() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createScheduledPrivacyChange();

            // When
            PolicyTestSupport.createEnforced(browser, PolicyKind.CHILD_PRIVACY, CHILD_REVISED, TODAY);

            // Then
            assertThat(alertKinds(browser)).doesNotContain("child-privacy-check");
        }

        @Test
        @DisplayName("처리방침의 예약을 취소하면 알림이 사라진다")
        void reviewAlerts_privacyScheduleCancelled_clearsCheck() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createScheduledPrivacyChange();
            long scheduledId = documents.list(PolicyKind.PRIVACY_POLICY, PageRequestParams.first())
                    .items()
                    .get(0)
                    .id();

            // When
            browser.postJson(BASE + "/" + scheduledId + "/cancel-schedule", "{}");

            // Then
            assertThat(alertKinds(browser)).doesNotContain("child-privacy-check");
        }

        @Test
        @DisplayName("같은 날로 예약한 두 문서가 예약 작업으로 시행된 뒤에도 알림이 없다")
        void enforceDue_bothScheduledSameDay_showsNoCheck() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createScheduledPrivacyChange();
            PolicyTestSupport.createEnforced(browser, PolicyKind.CHILD_PRIVACY, CHILD_REVISED, TODAY.plusDays(7));
            clock.advance(Duration.ofDays(8));

            // When
            documents.enforceDue();

            // Then
            assertThat(documents.childPrivacyCheck()).isEmpty();
        }

        @Test
        @DisplayName("관리자가 확인함을 누르면 알림이 사라지고 감사 로그에 남는다")
        void confirm_privacyScheduled_clearsCheck() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createScheduledPrivacyChange();

            // When
            MockHttpServletResponse response = browser.postJson(BASE + "/child-privacy/check", "{}");

            // Then
            assertThat(List.of(response.getStatus(), alertKinds(browser).contains("child-privacy-check"),
                    PolicyTestSupport.auditCount("policy.child-privacy.check"))).containsExactly(200, false, 1L);
        }

        @Test
        @DisplayName("확인함을 누른 뒤 처리방침이 예약대로 시행되어도 알림이 다시 뜨지 않는다")
        void confirm_thenPrivacyEnforced_staysCleared() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createScheduledPrivacyChange();
            browser.postJson(BASE + "/child-privacy/check", "{}");
            clock.advance(Duration.ofDays(8));

            // When
            documents.enforceDue();

            // Then
            assertThat(documents.childPrivacyCheck()).isEmpty();
        }

        @Test
        @DisplayName("확인할 것이 있으면 종류 목록에 확인 상태(처리방침의 버전과 상태)를 싣는다")
        void kinds_privacyScheduled_hasCheck() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createScheduledPrivacyChange();

            // When
            JsonNode check = browser.json(browser.get(BASE + "/kinds"))
                    .path("childPrivacyCheck");

            // Then
            assertThat(List.of(check.path("privacyVersion")
                    .asInt(),
                    check.path("childVersion")
                            .asInt(),
                    check.path("privacyStatus")
                            .asString()))
                    .containsExactly(2, 1, "SCHEDULED");
        }

        @Test
        @DisplayName("확인할 것이 없는데 확인함을 누르면 409다")
        void confirm_nothingToCheck_isConflict() {
            // Given
            facts.enableUnder14();
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, PRIVACY_BODY, TODAY);
            PolicyTestSupport.createEnforced(browser, PolicyKind.CHILD_PRIVACY, CHILD_BODY, TODAY);

            // When
            MockHttpServletResponse response = browser.postJson(BASE + "/child-privacy/check", "{}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }
    }
}
