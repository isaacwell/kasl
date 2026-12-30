package dev.isaacwell.kasl.ai;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.ai.internal.AiVisitorController;
import dev.isaacwell.kasl.ai.testapp.AiTestApplication;
import dev.isaacwell.kasl.ai.testapp.AiTestApplication.ScriptedAiProvider;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PrivacyPolicyRequiredException;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 처리방침을 시행하기 전에는 방문자의 질문을 받지 않는다. 질문은 외부 AI 서비스로 전송되므로 그 위탁과 국외 이전을 처리방침으로 먼저 공개해야 한다(보호법 제26조 ②·제28조의8·제30조). 이 클래스만
 * 처리방침을 시행하지 않은 빈 DB에서 시작한다.
 */
@KaslIntegrationTest(classes = AiTestApplication.class, properties = {"kasl.ai.visitor-assistant.enabled=true",
        "kasl.ai.visitor-assistant.name=챗봇", "kasl.ai.visitor-assistant.scope=교회 안내와 예배 일정",
        "kasl.ai.visitor-assistant.ip-per-minute=1", "kasl.ai.visitor-assistant.max-input-chars=100",
        "kasl.ai.admin-assistant.enabled=true"})
class AiVisitorPrivacyPolicyPendingTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private ScriptedAiProvider provider;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Settings settings;

    @BeforeEach
    void resetSharedTestState() {
        AiFixtures.reset(provider, clock, settings);
    }

    private static MockHttpServletResponse ask(AdminBrowser visitor, String message) {
        return visitor.postJson(AiVisitorController.CHAT, AiFixtures.json(Map.of("sessionId", "session-pending-1",
                "message", message)));
    }

    private static String outcome(AdminBrowser visitor, MockHttpServletResponse response) {
        return response.getStatus() + " " + visitor.json(response)
                .path("code")
                .asString("");
    }

    private static long rows(String table) {
        return AiFixtures.superuser()
                .sql("SELECT count(*) FROM kasl." + table)
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("chat 테스트(처리방침 시행 전)")
    class ChatTest {

        @Test
        @DisplayName("시행 중인 처리방침이 없으면 방문자의 질문은 409 privacy-policy-required이고, 공급자를 부르지 않고 사용량·통계도 남기지 않는다")
        void chat_withoutPolicy_rejectsBeforeProvider() {
            // Given
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.140");

            // When
            MockHttpServletResponse response = ask(visitor, "예배는 몇 시인가요?");

            // Then
            assertThat(List.of(outcome(visitor, response), provider.requests()
                    .size() + " " + rows("ai_usage") + " " + rows("ai_assistant_stat")))
                    .containsExactly("409 " + PrivacyPolicyRequiredException.CODE, "0 0 0");
        }

        @Test
        @DisplayName("개인정보로 보이는 글이 든 질문도 내용을 살피기 전에 같은 까닭으로 거절한다")
        void chat_personalDataWithoutPolicy_rejectsBeforeReading() {
            // Given
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.141");

            // When
            MockHttpServletResponse response = ask(visitor, "pending-0141@example.org로 답해 주세요");

            // Then
            assertThat(outcome(visitor, response)).isEqualTo("409 " + PrivacyPolicyRequiredException.CODE);
        }

        @Test
        @DisplayName("처리방침을 시행하면 질문을 받는다. 시행 전에 거절한 질문은 방문자 한 사람의 분당 한도(1)를 쓰지 않았다")
        void chat_afterPolicyEnforced_acceptsWithUnspentLimit() {
            // Given
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.142");
            List<String> result = new ArrayList<>();
            result.add(outcome(visitor, ask(visitor, "처리방침 전의 질문")));
            admins.enforceRequiredDocuments();
            provider.answer("11시입니다");

            // When
            MockHttpServletResponse response = ask(visitor, "예배는 몇 시인가요?");

            // Then
            result.add(outcome(visitor, response));
            result.add(Integer.toString(provider.requests()
                    .size()));
            assertThat(result).containsExactly("409 " + PrivacyPolicyRequiredException.CODE, "200 ", "1");
        }

        @Test
        @DisplayName("관리자 챗봇은 처리방침을 시행하기 전에도 답한다")
        void adminChat_withoutPolicy_answers() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            provider.answer("사이트 설정에서 변경합니다");

            // When
            MockHttpServletResponse response = admin.postJson("/api/admin/ai/assistant/chat", AiFixtures.json(Map.of(
                    "message", "사이트 이름은 어디에서 바꾸나요?")));

            // Then
            assertThat(List.of(response.getStatus(), provider.requests()
                    .size())).containsExactly(200, 1);
        }
    }

    @Nested
    @DisplayName("status 테스트(처리방침 시행 전)")
    class StatusTest {

        private String statusOf(AdminBrowser visitor) {
            JsonNode status = visitor.json(visitor.get(AiVisitorController.STATUS));
            return status.get("available")
                    .asBoolean() + " "
                    + status.get("privacyPolicyPending")
                            .asBoolean();
        }

        @Test
        @DisplayName("상태는 시행 전에 available과 privacyPolicyPending이 모두 참이라 화면이 까닭을 알리고, 시행하면 privacyPolicyPending이 거짓이다")
        void status_beforeAndAfterPolicy_tellsPending() {
            // Given
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.143");
            String before = statusOf(visitor);

            // When
            admins.enforceRequiredDocuments();

            // Then
            assertThat(List.of(before, statusOf(visitor))).containsExactly("true true", "true false");
        }
    }

    /**
     * 시행 중인 버전에 저장된 설정 하나를 바꾼다. AI 설정은 앱을 다시 시작해야 바뀌므로, 다른 설정으로 시행한 뒤 앱을 다시 시작한 사이트를 거꾸로 만든다.
     *
     * @param value
     *            저장된 값. {@code null}이면 그 설정이 없던 때 시행한 버전이다
     */
    private static void storeFact(String key, @Nullable String value) {
        String facts = value == null
                ? "(generated_from -> 'facts') - :key"
                : "(generated_from -> 'facts') || jsonb_build_object(:key::text, :value::text)";
        StatementSpec statement = AiFixtures.superuser()
                .sql("UPDATE kasl.policy_document SET generated_from = jsonb_set(generated_from, '{facts}', " + facts
                        + ") WHERE kind = 'PRIVACY_POLICY' AND status = 'CURRENT'")
                .param("key", key);
        assertThat((value == null ? statement : statement.param("value", value)).update()).isEqualTo(1);
    }

    private static boolean blocked(AdminBrowser admin) {
        return admin.json(admin.get("/api/admin/ai/status"))
                .get("visitorBlockedByPrivacy")
                .asBoolean();
    }

    @Nested
    @DisplayName("지금의 방문자 AI를 다루지 않는 처리방침 테스트")
    class UncoveredTest {

        static Stream<Arguments> differences() {
            return Stream.of(Arguments.of("방문자 AI를 끈 채 시행함", "ai.visitor-assistant", "false"),
                    Arguments.of("AI를 켜기 전에 시행함", "ai.provider", null),
                    Arguments.of("다른 업체로 시행함", "ai.provider", "other-provider"),
                    Arguments.of("다른 이전받는 자로 시행함", "ai.transfer.recipient", "Other Example Inc."),
                    Arguments.of("다른 국가로 시행함", "ai.transfer.country", "가상 국가"));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("differences")
        @DisplayName("방문자의 질문은 409이고 공급자를 부르지 않으며 관리자 화면에 막혔다고 알리고, 새 버전을 시행하면 받는다")
        void chat_uncovered_rejectsUntilNewVersion(String name, String key, @Nullable String value) {
            // Given
            admins.enforceRequiredDocuments();
            storeFact(key, value);
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.144");
            AdminBrowser admin = admins.loginAsSuperAdmin();
            provider.answer("11시입니다");
            String rejected = outcome(visitor, ask(visitor, "예배는 몇 시인가요?"));
            List<Object> before = List.of(rejected, provider.requests()
                    .size(), blocked(admin));

            // When
            admins.enforceDocument(PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(List.of(before, outcome(visitor, ask(visitor, "예배는 몇 시인가요?")), blocked(admin)))
                    .containsExactly(List.of("409 " + PrivacyPolicyRequiredException.CODE, 0, true), "200 ", false);
        }

        @Test
        @DisplayName("보유 기간만 달라졌으면 막지 않는다: 이전받는 자와 국가가 같다")
        void chat_retentionChanged_accepts() {
            // Given
            admins.enforceRequiredDocuments();
            storeFact("ai.transfer.retention", "가상의 다른 기간");
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.145");
            provider.answer("11시입니다");

            // When
            MockHttpServletResponse response = ask(visitor, "예배는 몇 시인가요?");

            // Then
            assertThat(outcome(visitor, response)).isEqualTo("200 ");
        }
    }
}
