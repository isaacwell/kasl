package org.example.demo.ai;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.ai.AiSettings;
import dev.isaacwell.kasl.policy.PolicyFacts;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.test.TestImages;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * AI 모듈을 넣은 데모 사이트. 설정 파일의 값 그대로 두면 꺼져 있고, 켜면 가짜 공급자(바깥으로 아무것도 보내지 않는다)로 작업이 끝까지 돈다.
 */
class DemoAiTest {

    private static final String STATUS = "/api/admin/ai/status";

    private static final String SUMMARIZE = "/api/admin/ai/tasks/summarize/run";

    /** 견본 게시물의 만들기 화면에서 부르는 작성 보조(그 글을 만들 권한이 있어야 한다). */
    private static final String BODY = "{\"input\":{\"text\":\"가을 음악회를 10월 셋째 주 토요일에 엽니다.\"},"
            + "\"target\":{\"menu\":\"example-post\"}}";

    private static AdminBrowser createEditor(AdminTestClient admins) {
        return admins.loginWith("example-post:VIEW", "example-post:CREATE", "example-post:UPDATE");
    }

    private static void resetDatabase(MutableClock clock) {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    @Nested
    @DisplayName("AI를 켜지 않은 데모 테스트")
    @KaslIntegrationTest(classes = DemoApplication.class)
    class DisabledTest {

        @Autowired
        private AdminTestClient admins;

        @Autowired
        private MutableClock clock;

        @BeforeEach
        void resetSharedTestState() {
            resetDatabase(clock);
        }

        @Test
        @DisplayName("설정 파일 그대로면 AI는 꺼져 있고 작업 실행은 503 ai-unavailable이다")
        void run_defaultSettings_returnsUnavailable() {
            // Given
            AdminBrowser browser = createEditor(admins);

            // When
            MockHttpServletResponse response = browser.postJson(SUMMARIZE, BODY);

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .get("code")
                    .asString(),
                    browser.json(browser.get(STATUS))
                            .get("enabled")
                            .toString()))
                    .containsExactly("503", "ai-unavailable", "false");
        }
    }

    @Nested
    @DisplayName("가짜 공급자로 AI를 켠 데모 테스트")
    @KaslIntegrationTest(classes = DemoApplication.class, properties = "kasl.ai.enabled=true")
    class FakeProviderTest {

        @Autowired
        private AdminTestClient admins;

        @Autowired
        private MutableClock clock;

        @Autowired
        private TestFiles files;

        @Autowired
        private Settings settings;

        @Autowired
        private PolicyFacts policyFacts;

        @BeforeEach
        void resetSharedTestState() {
            resetDatabase(clock);
            settings.set(AiSettings.ALT_TEXT_IMAGES, false, SettingChange.because("시험 초기화"));
        }

        @Test
        @DisplayName("켠 데모의 상태에 설정 파일의 작업 여섯이 모두 나온다(대체 텍스트는 이미지 전송을 켜면)")
        void status_aiEnabled_listsConfiguredTasks() {
            // Given
            AdminBrowser browser = createEditor(admins);
            settings.set(AiSettings.ALT_TEXT_IMAGES, true, SettingChange.because("시험"));

            // When
            List<String> keys = new ArrayList<>();
            for (JsonNode task : browser.json(browser.get(STATUS))
                    .get("tasks")) {
                keys.add(task.get("key")
                        .asString());
            }

            // Then
            assertThat(keys).containsExactly("alt-text", "content-check", "draft", "polish", "seo-meta", "summarize");
        }

        @Test
        @DisplayName("켠 데모는 처리방침 초안에 적을 AI 업체의 사실을 모두 설정 파일의 예시로 갖춰, 초안에 AI에 관해 작성할 자리를 남기지 않는다")
        void policyFacts_aiEnabled_hasEveryTransferFact() {
            // When
            Map<String, String> facts = policyFacts.current();

            // Then
            assertThat(facts).containsEntry("ai.transfer.recipient", "예시 AI 회사(실제 업체 아님)")
                    .containsEntry("ai.transfer.training", "not-used")
                    .containsKeys("ai.transfer.contact", "ai.transfer.country", "ai.transfer.retention",
                            "ai.transfer.basis");
        }

        @Test
        @DisplayName("요약을 실행하면 가짜 공급자의 답이 AI가 만들었다는 표시와 함께 온다")
        void run_summarizeWithFakeProvider_returnsMarkedSuggestion() {
            // Given
            AdminBrowser browser = createEditor(admins);

            // When
            MockHttpServletResponse response = browser.postJson(SUMMARIZE, BODY);

            // Then
            JsonNode body = browser.json(response);
            assertThat(List.of(Integer.toString(response.getStatus()), body.get("provider")
                    .asString(),
                    body.get("aiGenerated")
                            .toString(),
                    Boolean.toString(body.get("text")
                            .asString()
                            .contains("가짜 AI 서비스"))))
                    .containsExactly("200", "fake", "true", "true");
        }

        @Test
        @DisplayName("올린 이미지의 대체 텍스트 후보를 받는다(저장은 사람이 한다)")
        void altText_uploadedImage_returnsSuggestion() {
            // Given
            AdminBrowser browser = createEditor(admins);
            settings.set(AiSettings.ALT_TEXT_IMAGES, true, SettingChange.because("시험"));
            StoredFile file = files.uploadImage("행사.jpg", TestImages.jpeg(1600, 900), "content", null, browser.admin()
                    .id());

            // When
            MockHttpServletResponse response = browser.postJson("/api/admin/ai/alt-text", "{\"fileId\":\"" + file.id()
                    + "\",\"target\":{\"menu\":\"example-post\"},\"imageSendConfirmed\":true}");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .get("aiGenerated")
                    .toString())).containsExactly("200", "true");
        }

        @Test
        @DisplayName("사용량 화면의 API가 이번 달 요청 수와 토큰 수를 보여 준다(금액은 없다)")
        void usage_afterOneRun_showsRequestsAndTokens() {
            // Given
            AdminBrowser superAdmin = admins.loginAsSuperAdmin();
            superAdmin.postJson(SUMMARIZE, BODY);

            // When
            JsonNode usage = superAdmin.json(superAdmin.get("/api/admin/ai/usage"));

            // Then
            assertThat(List.of(usage.get("requests")
                    .toString(),
                    String.valueOf(usage.has("budget"))))
                    .containsExactly("1", "false");
        }
    }
}
