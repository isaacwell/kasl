package dev.isaacwell.kasl.policy;

import static dev.isaacwell.kasl.policy.PolicyTestSupport.TODAY;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestForms;
import dev.isaacwell.kasl.web.internal.Sitemap;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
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
 * 처리방침의 공개: 공개 API(시행 중인 버전, 이전 버전의 목록, 예고 중인 버전), 첫 HTML({@code /privacy}, {@code /privacy/:version}), sitemap, 내부
 * 관리계획의 비공개, 공개 폼의 동의 기록에 남는 버전 번호.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PolicyPublicTest {

    private static final String CURRENT = "/api/public/privacy-policy";

    private static final String FIRST = "<h2>처리 목적</h2><p>문의에 답하기 위해 처리합니다.</p>";

    private static final String SECOND = "<h2>처리 목적</h2><p>문의와 행사 신청을 처리합니다.</p>";

    private static final String INQUIRY = "/api/public/forms/" + TestForms.INQUIRY + "/submissions";

    private static final String INQUIRY_BODY = """
            {"values":{"name":"김가상","email":"visitor@example.com","message":"견학 일정을 문의합니다."},
             "consent":{"fourteenOrOlder":true,"collection":true,"transfer":true,"policyVersion":"1"}}
            """;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private PolicyDocuments documents;

    @Autowired
    private Sitemap sitemap;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        sitemap.invalidate();
    }

    private AdminBrowser createSuperAdminBrowser() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    /** 버전 1을 오늘 시행하고, 버전 2를 7일 뒤로 예고한 뒤 그날이 지나 시행되게 한다. */
    private void createTwoEnforcedVersions() {
        AdminBrowser browser = createSuperAdminBrowser();
        PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FIRST, TODAY);
        PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, SECOND, TODAY.plusDays(7));
        clock.advance(Duration.ofDays(8));
        documents.enforceDue();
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

    private static String policyVersionOfLastSubmission() {
        return String.valueOf(PolicyTestSupport.db()
                .sql("SELECT policy_version FROM kasl.form_submission ORDER BY id DESC LIMIT 1")
                .query(String.class)
                .optional()
                .orElse(null));
    }

    @Nested
    @DisplayName("currentPrivacyPolicy 테스트")
    class CurrentPrivacyPolicyTest {

        @Test
        @DisplayName("시행 중인 처리방침이 없으면 404다")
        void current_noPolicy_isNotFound() {
            // Given
            PolicyTestSupport.createDraft(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY);

            // When
            MockHttpServletResponse response = fetch(CURRENT);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("시행 중인 버전의 번호와 본문을 준다")
        void current_enforced_returnsVersionAndBody() {
            // Given
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY, FIRST, TODAY);

            // When
            JsonNode view = fetchJson(CURRENT);

            // Then
            assertThat(List.of(view.path("version")
                    .asString(),
                    view.path("renderedHtml")
                            .asString()))
                    .containsExactly("1", FIRST);
        }

        @Test
        @DisplayName("이전 버전의 목록에 버전 번호와 적용 기간이 있다")
        void current_afterSecondVersion_listsPreviousVersionWithPeriod() {
            // Given
            createTwoEnforcedVersions();

            // When
            JsonNode view = fetchJson(CURRENT);

            // Then
            assertThat(view.path("previousVersions")
                    .toString()).isEqualTo(
                            "[{\"version\":1,\"effectiveFrom\":\"2026-01-01T00:00:00Z\",\"effectiveTo\":\"2026-01-07T15:00:00Z\"}]");
        }

        @Test
        @DisplayName("예고 중인 다음 버전의 번호와 시행 시각을 함께 준다")
        void current_withScheduledVersion_showsUpcoming() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FIRST, TODAY);
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, SECOND, TODAY.plusDays(7));

            // When
            JsonNode view = fetchJson(CURRENT);

            // Then
            assertThat(view.path("upcoming")
                    .toString()).isEqualTo(
                            "{\"version\":2,\"effectiveFrom\":\"2026-01-07T15:00:00Z\",\"majorChange\":false,\"reconsentRequired\":false,\"changeReason\":null}");
        }

        @Test
        @DisplayName("내부 관리계획은 시행해도 공개되지 않는다")
        void current_onlyInternalPlanEnforced_isNotFound() {
            // Given
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.INTERNAL_PLAN, FIRST, TODAY);

            // When
            MockHttpServletResponse response = fetch(CURRENT);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("privacyPolicyVersion 테스트")
    class PrivacyPolicyVersionTest {

        @Test
        @DisplayName("이전 버전의 본문을 볼 수 있다")
        void version_archived_returnsBody() {
            // Given
            createTwoEnforcedVersions();

            // When
            JsonNode view = fetchJson(CURRENT + "/versions/1");

            // Then
            assertThat(List.of(view.path("status")
                    .asString(),
                    view.path("renderedHtml")
                            .asString()))
                    .containsExactly("ARCHIVED", FIRST);
        }

        @Test
        @DisplayName("예고 중인 버전의 본문을 볼 수 있다")
        void version_scheduled_returnsBody() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FIRST, TODAY);
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, SECOND, TODAY.plusDays(7));

            // When
            JsonNode view = fetchJson(CURRENT + "/versions/2");

            // Then
            assertThat(List.of(view.path("status")
                    .asString(),
                    view.path("renderedHtml")
                            .asString()))
                    .containsExactly("SCHEDULED", SECOND);
        }

        @Test
        @DisplayName("초안은 공개하지 않는다")
        void version_draft_isNotFound() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FIRST, TODAY);
            PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // When
            MockHttpServletResponse response = fetch(CURRENT + "/versions/2");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("내부 관리계획의 버전 번호로는 아무것도 볼 수 없다")
        void version_internalPlanVersion_isNotFound() {
            // Given
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.INTERNAL_PLAN, FIRST, TODAY);

            // When
            MockHttpServletResponse response = fetch(CURRENT + "/versions/1");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("privacyPolicyComparison 테스트")
    class PrivacyPolicyComparisonTest {

        private static final String VERSIONS = CURRENT + "/versions/";

        /** 비교의 두 쪽을 "버전 상태 본문"으로 적은 것. */
        private static List<String> sides(JsonNode view) {
            return List.of(side(view.path("previous")), side(view.path("target")));
        }

        private static String side(JsonNode side) {
            return side.path("version")
                    .asString() + " "
                    + side.path("status")
                            .asString()
                    + " " + side.path("renderedHtml")
                            .asString();
        }

        @Test
        @DisplayName("시행 중인 버전과 직전 버전의 본문을 목차 없이 함께 준다")
        void comparison_current_returnsPreviousAndTarget() {
            // Given
            createTwoEnforcedVersions();

            // When
            JsonNode view = fetchJson(VERSIONS + "2/comparison");

            // Then
            assertThat(sides(view)).containsExactly("1 ARCHIVED " + FIRST, "2 CURRENT " + SECOND);
        }

        @Test
        @DisplayName("예고 중인 버전은 시행 중인 버전과 비교한다")
        void comparison_scheduled_comparesWithCurrent() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FIRST, TODAY);
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, SECOND, TODAY.plusDays(7));

            // When
            JsonNode view = fetchJson(VERSIONS + "2/comparison");

            // Then
            assertThat(sides(view)).containsExactly("1 CURRENT " + FIRST, "2 SCHEDULED " + SECOND);
        }

        @Test
        @DisplayName("초안은 비교의 어느 쪽에도 나오지 않는다")
        void comparison_withDraft_neverShowsDraft() throws Exception {
            // Given
            createTwoEnforcedVersions();
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateBody(browser, PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY),
                    "<p>아직 공개하지 않은 초안입니다.</p>");

            // When
            List<Integer> statuses = List.of(fetch(VERSIONS + "3/comparison").getStatus(),
                    fetch("/privacy/3/comparison").getStatus());
            String shown = text(fetch(VERSIONS + "2/comparison")) + text(fetch("/privacy/2/comparison"));

            // Then
            assertThat(statuses).containsExactly(404, 404);
            assertThat(shown).contains("문의와 행사 신청을")
                    .doesNotContain("아직 공개하지 않은 초안");
        }

        @Test
        @DisplayName("예약을 취소해 초안으로 돌아간 버전의 비교는 바로 404가 된다")
        void comparison_scheduleCancelled_isNotFound() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FIRST, TODAY);
            JsonNode scheduled = PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, SECOND,
                    TODAY.plusDays(7));
            int before = fetch(VERSIONS + "2/comparison").getStatus();
            browser.post("/api/admin/policy-documents/" + scheduled.path("id")
                    .asString() + "/cancel-schedule");

            // When
            int after = fetch(VERSIONS + "2/comparison").getStatus();

            // Then
            assertThat(List.of(before, after)).containsExactly(200, 404);
        }

        @Test
        @DisplayName("비교할 앞선 버전이 없는 첫 버전과 없는 버전, 내부 관리계획의 버전은 404다")
        void comparison_firstOrMissing_isNotFound() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FIRST, TODAY);
            PolicyTestSupport.createEnforced(browser, PolicyKind.INTERNAL_PLAN, FIRST, TODAY);

            // When
            List<Integer> statuses = List.of(fetch(VERSIONS + "1/comparison").getStatus(),
                    fetch(VERSIONS + "2/comparison").getStatus(), fetch("/privacy/1/comparison").getStatus(),
                    fetch("/privacy/abc/comparison").getStatus());

            // Then
            assertThat(statuses).containsExactly(404, 404, 404, 404);
        }

        @Test
        @DisplayName("버전 하나의 응답은 비교할 직전 버전의 번호를 준다. 첫 버전이면 null이다")
        void version_previousVersion_isGiven() {
            // Given
            createTwoEnforcedVersions();

            // When
            List<String> previous = List.of(fetchJson(VERSIONS + "1").path("previousVersion")
                    .toString(),
                    fetchJson(VERSIONS + "2").path("previousVersion")
                            .toString());

            // Then
            assertThat(previous).containsExactly("null", "1");
        }

        @Test
        @DisplayName("/privacy/:version/comparison의 첫 HTML은 제목과 두 버전의 링크, 초기 데이터를 두고 색인하지 않는다")
        void page_comparison_linksBothVersions() throws Exception {
            // Given
            createTwoEnforcedVersions();

            // When
            String html = text(fetch("/privacy/2/comparison"));

            // Then
            assertThat(html).contains("<h1>개인정보 처리방침 제2판과 제1판의 비교</h1>", "<a href=\"/privacy/1\">",
                    "<a href=\"/privacy/2\">", "noindex",
                    "{\"url\":\"/api/public/privacy-policy/versions/2/comparison\",\"data\":{\"previous\":{\"version\":1,");
        }
    }

    @Nested
    @DisplayName("자동 목차 테스트")
    class ContentsTest {

        private static final String SECTIONED = "<p>서문입니다.</p><h2>처리 목적</h2><p>문의 응대</p>"
                + "<h2>보유 기간</h2><p>1년</p>";

        private static final String NAV = "<nav data-kasl-toc=\"\" aria-labelledby=\"kasl-toc-label\"><details open>"
                + "<summary id=\"kasl-toc-label\">목차</summary><ol><li><a href=\"#sec-처리-목적\">처리 목적</a></li>"
                + "<li><a href=\"#sec-보유-기간\">보유 기간</a></li></ol></details></nav>";

        @Test
        @DisplayName("공개 API의 본문은 서문 다음에 목차를 두고 제목에 id를 붙인다")
        void current_sectionedBody_hasContentsAfterPreamble() {
            // Given
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY, SECTIONED, TODAY);

            // When
            JsonNode view = fetchJson(CURRENT);

            // Then
            assertThat(view.path("renderedHtml")
                    .asString()).isEqualTo("<p>서문입니다.</p>" + NAV
                            + "<h2 id=\"sec-처리-목적\">처리 목적</h2><p>문의 응대</p>"
                            + "<h2 id=\"sec-보유-기간\">보유 기간</h2><p>1년</p>");
        }

        @Test
        @DisplayName("첫 HTML에도 같은 목차와 id가 있어 JS 없이도 목차 링크가 동작한다")
        void page_sectionedBody_hasContentsWithoutJs() throws Exception {
            // Given
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY, SECTIONED, TODAY);

            // When
            String html = text(fetch("/privacy"));

            // Then
            assertThat(html).contains("<div data-kasl-ssr><h1>개인정보 처리방침</h1>", NAV,
                    "<h2 id=\"sec-보유-기간\">보유 기간</h2>");
        }

        @Test
        @DisplayName("페이지 설명(meta description)에는 목차가 들어가지 않는다")
        void page_sectionedBody_descriptionSkipsContents() throws Exception {
            // Given
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY, SECTIONED, TODAY);

            // When
            String html = text(fetch("/privacy"));

            // Then
            assertThat(html).contains("<meta name=\"description\" content=\"서문입니다. 처리 목적 문의 응대 보유 기간 1년\"");
        }

        @Test
        @DisplayName("이전 버전의 본문에도 목차가 있다")
        void version_sectionedArchived_hasContents() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, SECTIONED, TODAY);
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, SECOND, TODAY.plusDays(7));
            clock.advance(Duration.ofDays(8));
            documents.enforceDue();

            // When
            JsonNode view = fetchJson(CURRENT + "/versions/1");

            // Then
            assertThat(view.path("renderedHtml")
                    .asString()).contains(NAV);
        }

        @Test
        @DisplayName("제목이 하나뿐인 본문은 목차 없이 그대로다")
        void current_singleHeading_hasNoContents() {
            // Given
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY, FIRST, TODAY);

            // When
            JsonNode view = fetchJson(CURRENT);

            // Then
            assertThat(view.path("renderedHtml")
                    .asString()).isEqualTo(FIRST);
        }
    }

    @Nested
    @DisplayName("page 테스트")
    class PageTest {

        @Test
        @DisplayName("/privacy의 첫 HTML에 제목과 시행 중인 본문이 들어 있다")
        void page_privacy_hasTitleAndBody() throws Exception {
            // Given
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY, FIRST, TODAY);

            // When
            String html = text(fetch("/privacy"));

            // Then
            assertThat(html).contains("<h1>개인정보 처리방침</h1>", FIRST);
        }

        @Test
        @DisplayName("/privacy의 첫 HTML에 공개 API와 같은 초기 데이터가 들어 있다")
        void page_privacy_hasInitialData() throws Exception {
            // Given
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY, FIRST, TODAY);

            // When
            String html = text(fetch("/privacy"));

            // Then
            assertThat(html).contains("{\"url\":\"/api/public/privacy-policy\",\"data\":{\"version\":1,");
        }

        @Test
        @DisplayName("/privacy의 첫 HTML에 이전 버전으로 가는 링크가 있다")
        void page_privacyAfterSecondVersion_linksPreviousVersion() throws Exception {
            // Given
            createTwoEnforcedVersions();

            // When
            String html = text(fetch("/privacy"));

            // Then
            assertThat(html).contains("<a href=\"/privacy/1\">이전 제1판 (2026-01-01 ~ 2026-01-08)</a>");
        }

        @Test
        @DisplayName("시행 중인 처리방침이 없으면 /privacy는 404가 아니라 \"준비 중\"이고 색인하지 않는다")
        void page_privacyWithoutPolicy_isPreparing() throws Exception {
            // Given
            PolicyTestSupport.createDraft(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY);

            // When
            MockHttpServletResponse response = fetch("/privacy");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            String html = text(response);
            assertThat(html).contains("<h1>개인정보 처리방침</h1>", "개인정보 처리방침을 준비하고 있습니다", "noindex");
        }

        @Test
        @DisplayName("/privacy/:version의 첫 HTML로 이전 버전의 본문을 공개한다")
        void page_previousVersion_hasBody() throws Exception {
            // Given
            createTwoEnforcedVersions();

            // When
            String html = text(fetch("/privacy/1"));

            // Then
            assertThat(html).contains("<h1>개인정보 처리방침 (제1판)</h1>", FIRST);
        }

        @Test
        @DisplayName("초안의 버전 번호로 연 /privacy/:version은 404다")
        void page_draftVersion_isNotFound() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FIRST, TODAY);
            PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // When
            MockHttpServletResponse response = fetch("/privacy/2");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("page 테스트: 버전 번호가 수가 아닌 주소")
    class PageWithMalformedVersionTest {

        @ParameterizedTest
        @ValueSource(strings = {"abc", "1a", "-1", "1.5", "99999999999999999999"})
        @DisplayName("버전 번호 자리에 수가 아닌 값이 온 /privacy/:version은 404다")
        void page_nonNumericVersion_isNotFound(String version) {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FIRST, TODAY);

            // When
            MockHttpServletResponse response = fetch("/privacy/" + version);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("sitemapEntries 테스트")
    class SitemapEntriesTest {

        @Test
        @DisplayName("시행 중인 처리방침이 있으면 sitemap에 /privacy가 들어간다")
        void sitemap_withCurrentPolicy_listsPrivacy() throws Exception {
            // Given
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY, FIRST, TODAY);
            sitemap.invalidate();

            // When
            String xml = text(fetch("/sitemap.xml"));

            // Then
            assertThat(xml).contains("/privacy</loc><lastmod>2026-01-01T00:00:00Z</lastmod>");
        }

        @Test
        @DisplayName("시행 중인 처리방침이 없으면 sitemap에 /privacy가 없다")
        void sitemap_withoutPolicy_omitsPrivacy() throws Exception {
            // Given
            PolicyTestSupport.createDraft(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY);
            sitemap.invalidate();

            // When
            String xml = text(fetch("/sitemap.xml"));

            // Then
            assertThat(xml).doesNotContain("/privacy");
        }
    }

    @Nested
    @DisplayName("currentPrivacyPolicyVersion 테스트")
    class CurrentPrivacyPolicyVersionTest {

        @Test
        @DisplayName("동의를 받는 폼의 제출에는 그때 시행 중인 처리방침의 버전 번호가 남는다")
        void submit_withCurrentPolicy_storesPolicyVersion() {
            // Given
            createTwoEnforcedVersions();

            // When
            admins.newBrowser()
                    .postJson(INQUIRY, INQUIRY_BODY.replace("\"policyVersion\":\"1\"", "\"policyVersion\":\"2\""));

            // Then
            assertThat(policyVersionOfLastSubmission()).isEqualTo("2");
        }

        @Test
        @DisplayName("예고 중인 버전은 아직 시행 전이므로 제출에는 지금 버전의 번호가 남는다")
        void submit_withScheduledVersion_storesCurrentVersion() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FIRST, TODAY);
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, SECOND, TODAY.plusDays(7));

            // When
            admins.newBrowser()
                    .postJson(INQUIRY, INQUIRY_BODY);

            // Then
            assertThat(policyVersionOfLastSubmission()).isEqualTo("1");
        }

        @ParameterizedTest
        @ValueSource(strings = {TestForms.INQUIRY, TestForms.CONSULT})
        @DisplayName("시행 중인 처리방침이 없으면 개인정보를 받는 폼은 근거가 동의든 계약이든 409 privacy-policy-required로 거부하고 저장하지 않는다")
        void submit_withoutPolicy_rejectsAndStoresNothing(String form) {
            // Given
            String body = form.equals(TestForms.INQUIRY)
                    ? INQUIRY_BODY
                    : "{\"values\":{\"name\":\"박가상\",\"request\":\"대관 견적을 받고 싶습니다.\"}}";
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.postJson("/api/public/forms/" + form + "/submissions",
                    body);

            // Then
            List<String> result = new ArrayList<>();
            result.add(Integer.toString(response.getStatus()));
            result.add(visitor.json(response)
                    .get("code")
                    .asString());
            result.add(String.valueOf(PolicyTestSupport.db()
                    .sql("SELECT count(*) FROM kasl.form_submission")
                    .query(Long.class)
                    .single()));
            assertThat(result).containsExactly("409", PrivacyPolicyRequiredException.CODE, "0");
        }

        @Test
        @DisplayName("폼 정의는 처리방침 시행 전에는 privacyPolicyPending이 참이고, 시행하면 거짓이 되어 제출을 받는다")
        void describe_pendingUntilEnforced() {
            // Given
            AdminBrowser visitor = admins.newBrowser();
            String definition = "/api/public/forms/" + TestForms.INQUIRY;
            List<String> result = new ArrayList<>();
            result.add(visitor.json(visitor.get(definition))
                    .get("privacyPolicyPending")
                    .asString());

            // When
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY, FIRST, TODAY);

            // Then
            result.add(visitor.json(visitor.get(definition))
                    .get("privacyPolicyPending")
                    .asString());
            result.add(Integer.toString(visitor.postJson(INQUIRY, INQUIRY_BODY)
                    .getStatus()));
            assertThat(result).containsExactly("true", "false", "201");
        }
    }
}
