package dev.isaacwell.kasl.policy;

import static dev.isaacwell.kasl.policy.PolicyTestSupport.QUESTIONS;
import static dev.isaacwell.kasl.policy.PolicyTestSupport.TODAY;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.policy.internal.PolicyOverseas;
import dev.isaacwell.kasl.policy.internal.PolicyOverseasFacts;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
 * 국외 이전의 답과 처리방침의 시행: 다섯 질문에 모두 답해야 시행하고, 시행한 버전에 그때의 답을 고정하며, 답이 달라지면 갱신이 필요하다고 알린다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PolicyOverseasApiTest {

    private static final String FILLED = "<h2>처리 목적</h2><p>문의에 답하기 위해 처리합니다.</p>";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private PolicyDocuments documents;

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
    void clearAnswers() {
        PolicyTestSupport.clearContacts(settings);
    }

    private AdminBrowser createSuperAdminBrowser() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    private static PolicyAnswer rows(String retention) {
        return PolicyAnswer.of(Map.of("choice", "rows", "rows", List.of(Map.of("recipient", "Example Edge", "contact",
                "privacy@example.com", "country", "us", "retention", retention))));
    }

    /** 다섯 질문의 답. 접속 중계만 해외다. */
    private static Map<String, PolicyAnswer> relayOnly(String retention) {
        Map<String, PolicyAnswer> answers = new LinkedHashMap<>();
        PolicyOverseas.QUESTIONS.forEach(id -> answers.put(id, PolicyTestSupport.noOverseas(id)));
        answers.put(PolicyOverseas.RELAY, rows(retention));
        return answers;
    }

    /** 국외 이전 질문에 답하지 않고 본문만 직접 쓴 처리방침 초안. */
    private static JsonNode createWrittenDraft(AdminBrowser browser) {
        return PolicyTestSupport.updateBody(browser, PolicyTestSupport.createDraftOnly(browser,
                PolicyKind.PRIVACY_POLICY), FILLED);
    }

    @Nested
    @DisplayName("enforce 테스트")
    class EnforceTest {

        @ParameterizedTest
        @ValueSource(strings = {"overseas-backup", "overseas-hosting", "overseas-relay", "overseas-mail",
                "overseas-other"})
        @DisplayName("다섯 질문 가운데 하나라도 답하지 않으면, 본문을 직접 썼어도 시행하지 않는다")
        void enforce_oneUnanswered_isRejected(String unanswered) {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            Map<String, PolicyAnswer> answers = relayOnly("60일");
            answers.remove(unanswered);
            PolicyTestSupport.answerOverseas(browser, answers);
            JsonNode draft = createWrittenDraft(browser);

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforce(browser, draft, TODAY);

            // Then
            assertThat(response.getStatus() + " " + PolicyTestSupport.errorFields(browser, response))
                    .isEqualTo("400 [overseas]");
        }

        @Test
        @DisplayName("업체의 이름이나 접속기록의 선택을 비운 답도 덜 답한 것이라 시행하지 않는다")
        void enforce_incompleteAnswer_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            Map<String, PolicyAnswer> answers = relayOnly("60일");
            answers.put(PolicyOverseas.BACKUP, PolicyAnswer.of(Map.of("choice", "none")));
            PolicyTestSupport.answerOverseas(browser, answers);
            JsonNode draft = createWrittenDraft(browser);

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforce(browser, draft, TODAY);

            // Then
            assertThat(response.getStatus() + " " + PolicyTestSupport.errorFields(browser, response))
                    .isEqualTo("400 [overseas]");
        }

        @Test
        @DisplayName("이용약관과 내부 관리계획은 국외 이전에 답하지 않아도 시행한다")
        void enforce_otherKind_doesNotNeedAnswers() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.updateBody(browser, PolicyTestSupport.createDraftOnly(browser,
                    PolicyKind.INTERNAL_PLAN), FILLED);

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforce(browser, draft, TODAY);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("시행한 버전에 그때의 답을 고정하고, 뒤에 답을 바꿔도 시행 중인 목록은 그대로다")
        void enforce_answered_pinsTransfers() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.answerOverseas(browser, relayOnly("60일"));
            PolicyTestSupport.enforce(browser, createWrittenDraft(browser), TODAY);

            // When
            PolicyTestSupport.answerOverseas(browser, relayOnly("90일"));

            // Then
            assertThat(documents.currentPrivacyPolicy()).isNotNull()
                    .satisfies(current -> {
                        assertThat(current.version()).isEqualTo("1");
                        assertThat(current.transfers()).singleElement()
                                .satisfies(transfer -> assertThat(transfer.retention()).isEqualTo("60일"));
                    });
        }

        @Test
        @DisplayName("예약한 버전은 예약할 때의 답으로 고정되고, 시행일이 되어야 폼이 읽는 목록이 바뀐다")
        void enforce_scheduled_appliesOnEffectiveDate() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);
            PolicyTestSupport.answerOverseas(browser, relayOnly("60일"));
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY.plusDays(7));
            PolicyTestSupport.answerOverseas(browser, relayOnly("90일"));
            int before = Objects.requireNonNull(documents.currentPrivacyPolicy())
                    .transfers()
                    .size();

            // When
            clock.advance(Duration.ofDays(8));
            documents.enforceDue();

            // Then
            assertThat(before).isZero();
            assertThat(documents.currentPrivacyPolicy()).isNotNull()
                    .satisfies(current -> assertThat(current.transfers()).singleElement()
                            .satisfies(transfer -> assertThat(transfer.retention()).isEqualTo("60일")));
        }

        @Test
        @DisplayName("초안을 만든 뒤 답이 바뀌면 달라진 것으로 보이고, 확인하지 않으면 시행하지 않는다")
        void enforce_answerChangedAfterDraft_requiresConfirmation() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.answerOverseas(browser, relayOnly("60일"));
            JsonNode draft = createWrittenDraft(browser);
            PolicyTestSupport.answerOverseas(browser, relayOnly("90일"));

            Map<String, @Nullable Object> request = PolicyTestSupport.enforceRequest(browser, draft, TODAY);

            // When
            MockHttpServletResponse rejected = PolicyTestSupport.send(browser, draft, PolicyTestSupport.withAnswer(
                    request, "facts", null));
            MockHttpServletResponse confirmed = PolicyTestSupport.send(browser, draft, request);

            // Then
            assertThat(rejected.getStatus()).isEqualTo(400);
            assertThat(PolicyTestSupport.errorFields(browser, rejected)).containsExactly("answers.facts");
            assertThat(confirmed.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("시행 화면을 연 뒤에 답이 바뀌면 시행하지 않고 화면을 다시 읽게 한다")
        void enforce_answerChangedAfterReview_isConflict() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.answerOverseas(browser, relayOnly("60일"));
            JsonNode draft = createWrittenDraft(browser);
            Map<String, @Nullable Object> request = PolicyTestSupport.enforceRequest(browser, draft, TODAY);
            PolicyTestSupport.answerOverseas(browser, relayOnly("90일"));

            // When
            MockHttpServletResponse response = PolicyTestSupport.send(browser, draft, request);

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("시행한 뒤 답을 바꾸면 시행 중인 처리방침은 갱신이 필요하다")
        void changedFacts_answerChangedAfterEnforcement_isListed() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.answerOverseas(browser, relayOnly("60일"));
            PolicyTestSupport.enforce(browser, createWrittenDraft(browser), TODAY);
            List<String> before = documents.changedFacts(PolicyKind.PRIVACY_POLICY);
            PolicyTestSupport.answerOverseas(browser, relayOnly("90일"));

            // When
            List<String> after = documents.changedFacts(PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(before).isEmpty();
            assertThat(after).containsExactly(PolicyOverseasFacts.FACT_ANSWERS);
        }
    }

    @Nested
    @DisplayName("enforcement 테스트")
    class EnforcementTest {

        @Test
        @DisplayName("처리방침의 시행 화면에는 시행하면 양식이 안내할 국외 이전과, 양식마다 동의를 받는지가 있다")
        void enforcement_draft_showsWhatFormsWillNotice() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = createWrittenDraft(browser);
            JsonNode unanswered = PolicyTestSupport.enforcement(browser, draft)
                    .get("overseas");
            PolicyTestSupport.answerOverseas(browser, relayOnly("60일"));

            // When
            JsonNode overseas = PolicyTestSupport.enforcement(browser, draft)
                    .get("overseas");

            // Then
            assertThat(unanswered.get("answered")
                    .asBoolean()).isFalse();
            assertThat(overseas.get("transfers")
                    .get(0)
                    .get("recipient")
                    .asString()).isEqualTo("Example Edge");
            Map<String, Boolean> forms = new HashMap<>();
            overseas.get("forms")
                    .forEach(form -> forms.put(form.get("name")
                            .asString(),
                            form.get("consent")
                                    .asBoolean()));
            assertThat(forms).isEqualTo(Map.of("시험 문의", true, "시험 1:1 문의", true, "시험 견적 상담", false));
        }
    }

    @Nested
    @DisplayName("view 테스트")
    class ViewTest {

        @Test
        @DisplayName("한국어만 쓰는 사이트에는 영어 칸을 묻지 않는다")
        void view_koreanOnly_hasNoEnglishColumns() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode view = browser.json(browser.get(QUESTIONS + "?kind=PRIVACY_POLICY"));

            // Then
            assertThat(view.get("questions")
                    .valueStream()
                    .filter(question -> question.get("id")
                            .asString()
                            .startsWith("overseas-"))
                    .flatMap(question -> question.get("fields")
                            .valueStream())
                    .flatMap(field -> field.get("columns")
                            .valueStream())
                    .map(column -> column.get("id")
                            .asString()))
                    .isNotEmpty()
                    .noneMatch(column -> column.endsWith("-en"));
        }
    }
}
