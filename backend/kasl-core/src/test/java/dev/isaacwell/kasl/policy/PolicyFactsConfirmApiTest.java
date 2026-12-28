package dev.isaacwell.kasl.policy;

import static dev.isaacwell.kasl.policy.PolicyTestSupport.BASE;
import static dev.isaacwell.kasl.policy.PolicyTestSupport.TODAY;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestPolicyFacts;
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
 * 초안을 만든 뒤에 사이트 설정이 달라진 문서의 시행: 달라진 설정을 본문에 반영했다고 확인받고, 확인하면 설정 요약을 지금 값으로 적어 시행 직후에 "갱신 필요"가 남지 않는다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PolicyFactsConfirmApiTest {

    /** 테스트가 바꾸는 사실: 파기 항목의 문장이 달라지고 안전성 확보조치 항목은 그대로인 것. */
    private static final String FACT = "retention.backup-days";

    /** 안전성 확보조치 항목의 제목. */
    private static final String SAFETY = "개인정보의 안전성 확보조치에 관한 사항";

    private static final String OMISSION = "/api/admin/policy-documents/internal-plan/omission";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private PolicyDocuments documents;

    @Autowired
    private TestPolicyFacts.Mutable facts;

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
    }

    @AfterEach
    void restore() {
        facts.clear();
        PolicyTestSupport.clearContacts(settings);
    }

    private AdminBrowser createSuperAdminBrowser() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    /** 채운 초안을 만든 뒤에 설정 하나가 달라진 처리방침 초안. 한 항목만 다시 만들었다. */
    private JsonNode createStaleDraft(AdminBrowser browser) {
        facts.put(FACT, "30");
        JsonNode draft = PolicyTestSupport.createComposed(browser, PolicyKind.PRIVACY_POLICY);
        facts.put(FACT, "60");
        MockHttpServletResponse response = browser.postJson(BASE + "/" + draft.get("id")
                .asLong() + "/sections/regenerate", PolicyTestSupport.json(
                        Map.of("heading", SAFETY, "lockVersion",
                                draft.get("lockVersion")
                                        .asLong())));
        assertThat(response.getStatus()).as("항목 다시 만들기 응답")
                .isEqualTo(200);
        return createFilled(browser, browser.json(response));
    }

    /** 화면에서 채울 수 없는 자리(서버 설정 파일의 값 등)를 편집기에서 채운 초안. 본문만 바뀌고 설정 요약은 그대로다. */
    private static JsonNode createFilled(AdminBrowser browser, JsonNode draft) {
        return PolicyTestSupport.updateBody(browser, draft, draft.get("bodyHtml")
                .asString()
                .replaceAll("\\[작성 필요[^\\]]*\\]", "적은 내용"));
    }

    @Nested
    @DisplayName("regenerateSection 테스트")
    class RegenerateSectionTest {

        private static List<String> differing(AdminBrowser browser, JsonNode draft) {
            return browser.json(browser.get(BASE + "/" + draft.get("id")
                    .asLong() + "/sections"))
                    .path("sections")
                    .valueStream()
                    .filter(section -> section.get("differs")
                            .asBoolean())
                    .map(section -> section.get("heading")
                            .asString())
                    .toList();
        }

        private static List<String> changedFacts(JsonNode document) {
            return document.path("facts")
                    .valueStream()
                    .filter(fact -> fact.get("changed")
                            .asBoolean())
                    .map(fact -> fact.get("key")
                            .asString())
                    .toList();
        }

        @Test
        @DisplayName("바뀌는 항목을 모두 다시 만들면 갱신 필요가 사라지고, 하나라도 남으면 그대로다")
        void regenerateSection_lastDiffering_isUpToDate() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            facts.put(FACT, "30");
            JsonNode draft = PolicyTestSupport.createComposed(browser, PolicyKind.PRIVACY_POLICY);
            facts.put(FACT, "60");
            List<List<String>> changed = new ArrayList<>();
            changed.add(changedFacts(browser.json(browser.get(BASE + "/" + draft.get("id")
                    .asLong()))));

            // When
            List<String> headings = differing(browser, draft);
            for (String heading : headings) {
                draft = browser.json(browser.postJson(BASE + "/" + draft.get("id")
                        .asLong() + "/sections/regenerate", PolicyTestSupport.json(
                                Map.of("heading", heading,
                                        "lockVersion", draft.get("lockVersion")
                                                .asLong()))));
                changed.add(changedFacts(draft));
            }

            // Then
            assertThat(headings).isNotEmpty();
            assertThat(changed.subList(0, headings.size())).allMatch(facts -> facts.equals(List.of(FACT)));
            assertThat(changed.getLast()).isEmpty();
        }
    }

    @Nested
    @DisplayName("enforce 테스트")
    class EnforceTest {

        @Test
        @DisplayName("항목 하나만 다시 만든 초안은 달라진 설정을 알려 주고, 확인하지 않으면 시행할 수 없다")
        void enforce_changedFactsUnconfirmed_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = createStaleDraft(browser);

            // When
            MockHttpServletResponse response = PolicyTestSupport.send(browser, draft, PolicyTestSupport.withAnswer(
                    PolicyTestSupport.enforceRequest(browser, draft, TODAY), "facts", null));

            // Then
            assertThat(PolicyTestSupport.enforcement(browser, draft)
                    .at("/questions/0/facts/0/key")
                    .asString()).isEqualTo(FACT);
            assertThat(PolicyTestSupport.errorFields(browser, response)).containsExactly("answers.facts");
        }

        @Test
        @DisplayName("시행 화면을 읽은 뒤에 설정이 또 바뀌었으면 시행하지 않는다")
        void enforce_factChangedAfterReview_isConflict() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = createStaleDraft(browser);
            Map<String, @Nullable Object> request = PolicyTestSupport.enforceRequest(browser, draft, TODAY);
            facts.put("retention.another-setting", "P1Y");

            // When
            MockHttpServletResponse response = PolicyTestSupport.send(browser, draft, request);

            // Then
            assertThat(List.of(response.getStatus(), PolicyTestSupport.statusInDb(draft.get("id")
                    .asLong()))).containsExactly(409, "DRAFT");
        }

        @Test
        @DisplayName("확인하고 시행하면 설정 요약이 지금 값이 되어 갱신 필요가 남지 않는다")
        void enforce_confirmed_isNotOutdated() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = createStaleDraft(browser);

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforce(browser, draft, TODAY);

            // Then
            assertThat(List.of(response.getStatus(), documents.update(PolicyKind.PRIVACY_POLICY)
                    .needed()))
                    .containsExactly(200, false);
        }

        @Test
        @DisplayName("확인한 설정의 이름을 감사 로그에 남긴다")
        void enforce_confirmed_recordsAuditDetail() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = createStaleDraft(browser);

            // When
            PolicyTestSupport.enforce(browser, draft, TODAY);

            // Then
            assertThat(PolicyTestSupport.lastAuditDetail("policy.enforce"))
                    .contains("\"facts\": [\"" + FACT + "\"]");
        }

        @Test
        @DisplayName("시행한 뒤에 설정이 바뀌면 다시 갱신 필요로 알린다")
        void enforce_factChangedAfterEnforce_isOutdated() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.enforce(browser, createStaleDraft(browser), TODAY);

            // When
            facts.put(FACT, "90");

            // Then
            assertThat(documents.changedFacts(PolicyKind.PRIVACY_POLICY)).containsExactly(FACT);
        }

        @Test
        @DisplayName("시행 중인 버전을 복사한 초안은 그 버전의 설정 요약을 이어받아 그 뒤에 달라진 설정을 확인하지 않으면 시행할 수 없다")
        void enforce_copiedDraftFactsChanged_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.enforce(browser, createStaleDraft(browser), TODAY);
            facts.put(FACT, "90");
            JsonNode copied = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // When
            MockHttpServletResponse response = PolicyTestSupport.send(browser, copied, PolicyTestSupport.withAnswer(
                    PolicyTestSupport.enforceRequest(browser, copied, TODAY.plusDays(7)), "facts", null));

            // Then
            assertThat(PolicyTestSupport.errorFields(browser, response)).containsExactly("answers.facts");
        }

        @Test
        @DisplayName("본문 전체를 답으로 다시 만들면 지금 설정으로 만든 것이라 확인 없이 시행한다")
        void enforce_recomposed_needsNoConfirmation() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = createFilled(browser, PolicyTestSupport.compose(browser, createStaleDraft(browser)));

            // When
            boolean asked = PolicyTestSupport.questionIds(PolicyTestSupport.enforcement(browser, draft))
                    .contains("facts");
            MockHttpServletResponse response = PolicyTestSupport.enforce(browser, draft, TODAY);

            // Then
            assertThat(asked).isFalse();
            assertThat(List.of(response.getStatus(), documents.update(PolicyKind.PRIVACY_POLICY)
                    .needed()))
                    .containsExactly(200, false);
        }
    }

    @Nested
    @DisplayName("omission 테스트")
    class OmissionTest {

        private static void omit(AdminBrowser browser) {
            MockHttpServletResponse response = browser.putJson(OMISSION,
                    "{\"entity\":\"SMALL_BUSINESS\",\"underTenThousand\":true}");
            assertThat(response.getStatus()).as("생략 기록 응답")
                    .isEqualTo(200);
        }

        @Test
        @DisplayName("처리방침 초안의 관리적 조치에는 내부 관리계획을 적지 않는다: 계획은 처리방침보다 나중에 시행하거나 생략을 기록한다")
        void compose_administrativeMeasures_omitPlan() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode draft = PolicyTestSupport.createComposed(browser, PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(draft.get("bodyHtml")
                    .asString()).contains("관리적 조치: 접속기록과 접근 권한의 정기 점검")
                    .doesNotContain("내부 관리계획 수립");
        }

        @Test
        @DisplayName("처리방침을 시행한 뒤에 내부 관리계획의 생략을 기록해도 처리방침은 갱신 필요가 되지 않는다")
        void changedFacts_planOmittedAfterEnforce_isEmpty() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = createFilled(browser,
                    PolicyTestSupport.createComposed(browser, PolicyKind.PRIVACY_POLICY));
            assertThat(PolicyTestSupport.enforce(browser, draft, TODAY).getStatus()).isEqualTo(200);

            // When
            omit(browser);

            // Then
            assertThat(documents.changedFacts(PolicyKind.PRIVACY_POLICY)).isEmpty();
            assertThat(documents.update(PolicyKind.PRIVACY_POLICY)
                    .needed()).isFalse();
        }

        @Test
        @DisplayName("처리방침을 시행한 뒤에 내부 관리계획의 질문에 답하고 시행해도(사이트 공개 준비의 순서) 처리방침은 갱신 필요가 되지 않는다")
        void changedFacts_planEnforcedAfterPrivacyPolicy_isEmpty() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode privacy = createFilled(browser,
                    PolicyTestSupport.createComposed(browser, PolicyKind.PRIVACY_POLICY));
            assertThat(PolicyTestSupport.enforce(browser, privacy, TODAY).getStatus()).isEqualTo(200);

            // When
            JsonNode plan = createFilled(browser, PolicyTestSupport.createComposed(browser, PolicyKind.INTERNAL_PLAN));
            MockHttpServletResponse enforced = PolicyTestSupport.enforce(browser, plan, TODAY);

            // Then
            assertThat(enforced.getStatus()).isEqualTo(200);
            assertThat(documents.changedFacts(PolicyKind.PRIVACY_POLICY)).isEmpty();
            assertThat(documents.changedFacts(PolicyKind.INTERNAL_PLAN)).isEmpty();
        }

        @Test
        @DisplayName("생략을 기록한 뒤에 시행한 내부 관리계획도 갱신 필요가 아니다")
        void changedFacts_omitted_ignoredForInternalPlan() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            omit(browser);

            // When
            PolicyTestSupport.createEnforced(browser, PolicyKind.INTERNAL_PLAN, "<p>계획</p>", TODAY);

            // Then
            assertThat(documents.changedFacts(PolicyKind.INTERNAL_PLAN)).isEmpty();
        }
    }
}
