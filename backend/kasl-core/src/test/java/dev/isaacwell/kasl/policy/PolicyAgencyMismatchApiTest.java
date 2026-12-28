package dev.isaacwell.kasl.policy;

import static dev.isaacwell.kasl.policy.PolicyTestSupport.TODAY;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 수탁자는 없다고 하고 홈페이지 운영은 맡겼다고 답한 채로 시행하려 할 때: 처리방침은 위탁이 없다고, 내부 관리계획은 수탁자가 운영한다고 쓰게 되므로 두 문서 모두 확인받는다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PolicyAgencyMismatchApiTest {

    @Autowired
    private AdminTestClient admins;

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
        PolicyTestSupport.clearContacts(settings);
    }

    private AdminBrowser createSuperAdminBrowser() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    /** 수탁자는 없다고, 운영은 주어진 대로 답한다. 저장을 막지 않는다. */
    private static void answer(AdminBrowser browser, String agency) {
        long version = browser.json(browser.get(PolicyTestSupport.QUESTIONS + "?kind=INTERNAL_PLAN"))
                .get("version")
                .asLong();
        MockHttpServletResponse response = browser.putJson(PolicyTestSupport.QUESTIONS, PolicyTestSupport.json(Map.of(
                "kind", "INTERNAL_PLAN", "version", version, "answers",
                Map.of("trustees", PolicyAnswer.of(Map.of("choice", "none")), "plan-agency",
                        PolicyAnswer.of(Map.of("choice", agency))))));
        assertThat(response.getStatus()).as("어긋난 답 저장 응답")
                .isEqualTo(200);
    }

    /** 직접 쓴 본문의 초안. */
    private static JsonNode createDraft(AdminBrowser browser, PolicyKind kind) {
        return PolicyTestSupport.updateBody(browser, PolicyTestSupport.createDraft(browser, kind),
                "<p>직접 쓴 본문입니다.</p>");
    }

    @Nested
    @DisplayName("enforce 테스트")
    class EnforceTest {

        @ParameterizedTest
        @EnumSource(value = PolicyKind.class, names = {"PRIVACY_POLICY", "INTERNAL_PLAN"})
        @DisplayName("어긋난 채로는 시행하지 않고, 본문이 실제와 같다고 확인하면 시행하고 감사 로그에 남긴다")
        void enforce_mismatch_requiresConfirmation(PolicyKind kind) {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            answer(browser, "agency");
            JsonNode draft = createDraft(browser, kind);

            // When
            Map<String, @Nullable Object> request = PolicyTestSupport.enforceRequest(browser, draft, TODAY);
            MockHttpServletResponse rejected = PolicyTestSupport.send(browser, draft, PolicyTestSupport.withAnswer(
                    request, "agency-mismatch", null));
            MockHttpServletResponse accepted = PolicyTestSupport.send(browser, draft, request);

            // Then
            assertThat(PolicyTestSupport.errorFields(browser, rejected)).containsExactly("answers.agency-mismatch");
            assertThat(accepted.getStatus()).isEqualTo(200);
            assertThat(PolicyTestSupport.lastAuditDetail("policy.enforce")).contains(
                    "\"type\": \"AGENCY_MISMATCH\"");
        }

        @Test
        @DisplayName("운영을 맡기지 않았다고 답을 고치면 확인을 받지 않는다")
        void enforce_answersCorrected_isNotAsked() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            answer(browser, "agency");
            JsonNode draft = createDraft(browser, PolicyKind.PRIVACY_POLICY);
            answer(browser, "none");

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforce(browser, draft, TODAY);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(PolicyTestSupport.lastAuditDetail("policy.enforce")).doesNotContain("AGENCY_MISMATCH");
        }
    }
}
