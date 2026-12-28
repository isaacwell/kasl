package dev.isaacwell.kasl.ai;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.ai.internal.AiAssistantController;
import dev.isaacwell.kasl.ai.internal.AiVisitorController;
import dev.isaacwell.kasl.ai.testapp.AiTestApplication;
import dev.isaacwell.kasl.ai.testapp.AiTestApplication.ScriptedAiProvider;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * AI는 켰지만 대화 프로필(관리자 챗봇, 방문자 AI)은 켜지 않은 사이트(기본값): 모든 새 기능의 기본값은 꺼짐이다.
 */
@KaslIntegrationTest(classes = AiTestApplication.class)
class AiAssistantOffTest {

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

    @Test
    @DisplayName("챗봇을 켜지 않았으면 상태는 사용 불가이고 질문은 503 task-off이며 공급자를 부르지 않는다")
    void chat_profileOff_returnsTaskOff() {
        // Given
        AdminBrowser browser = admins.loginWith();

        // When
        JsonNode status = browser.json(browser.get(AiAssistantController.BASE + "/status"));
        MockHttpServletResponse response = browser.postJson(AiAssistantController.BASE + "/chat",
                "{\"message\":\"안녕\"}");

        // Then
        assertThat(List.of(status.get("available")
                .toString(),
                status.get("tools")
                        .size() + "",
                Integer.toString(response.getStatus()), browser.json(response)
                        .get("reason")
                        .asString(),
                Integer.toString(provider.requests()
                        .size())))
                .containsExactly("false", "0", "503", "task-off", "0");
    }

    @Test
    @DisplayName("방문자 AI를 켜지 않았으면 available이 거짓이고 질문은 503 task-off이다")
    void visitorChat_profileOff_returnsTaskOff() {
        // Given
        AdminBrowser visitor = admins.newBrowser();

        // When
        JsonNode status = visitor.json(visitor.get(AiVisitorController.STATUS));
        MockHttpServletResponse response = visitor.postJson(AiVisitorController.CHAT,
                "{\"sessionId\":\"session-aaaaaaaa\",\"message\":\"안녕하세요\"}");

        // Then
        assertThat(List.of(status.get("available")
                .toString(), Integer.toString(response.getStatus()),
                visitor.json(response)
                        .get("reason")
                        .asString(),
                Integer.toString(provider.requests()
                        .size())))
                .containsExactly("false", "503", "task-off", "0");
    }
}
