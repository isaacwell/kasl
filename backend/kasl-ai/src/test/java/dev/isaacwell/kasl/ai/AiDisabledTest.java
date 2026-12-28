package dev.isaacwell.kasl.ai;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.ai.internal.AiAdminController;
import dev.isaacwell.kasl.ai.internal.AiAssistantController;
import dev.isaacwell.kasl.ai.internal.AiFeature;
import dev.isaacwell.kasl.ai.internal.AiVisitorController;
import dev.isaacwell.kasl.ai.testapp.AiTestApplication.ScriptedAiProvider;
import dev.isaacwell.kasl.ai.testapp.AiTestApplication;
import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.auth.AdminRole;
import dev.isaacwell.kasl.auth.AdminRoles;
import dev.isaacwell.kasl.policy.PolicyFacts;
import dev.isaacwell.kasl.review.ReviewAlerts;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 모듈은 의존성에 있지만 AI를 켜지 않은 사이트(기본값): 공급자를 부르는 길이 없다.
 */
@KaslIntegrationTest(classes = AiTestApplication.class, properties = "kasl.ai.enabled=false")
class AiDisabledTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private ScriptedAiProvider provider;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Settings settings;

    @Autowired
    private PolicyFacts policyFacts;

    @Autowired
    private ReviewAlerts reviewAlerts;

    @Autowired
    private AdminMenus menus;

    @Autowired
    private AdminRoles roles;

    @BeforeEach
    void resetSharedTestState() {
        AiFixtures.reset(provider, clock, settings);
    }

    @Nested
    @DisplayName("layoutData 테스트")
    class LayoutDataTest {

        @Test
        @DisplayName("켜지 않은 사이트의 첫 HTML에는 방문자 AI의 초기 데이터가 없다")
        void layoutData_aiDisabled_firstHtmlHasNoStatus() throws Exception {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            String html = browser.get("/no-such-page")
                    .getContentAsString(StandardCharsets.UTF_8);

            // Then
            assertThat(html).doesNotContain("kasl-data", "/api/public/ai/status");
        }
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("켜지 않은 사이트에서 작업을 실행하면 503 ai-unavailable(disabled)이고 공급자를 부르지 않는다")
        void run_aiDisabled_returnsUnavailableWithoutCalling() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            MockHttpServletResponse response = AiFixtures.run(browser, AiFeature.TASK_SUMMARIZE, "본문");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .get("reason")
                    .asString(),
                    Integer.toString(provider.requests()
                            .size())))
                    .containsExactly("503", "disabled", "0");
        }
    }

    @Nested
    @DisplayName("assistant 테스트")
    class AssistantTest {

        @Test
        @DisplayName("켜지 않은 사이트의 챗봇은 쓸 수 없고 질문은 503 disabled이며 공급자를 부르지 않는다")
        void chat_aiDisabled_returnsUnavailable() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            JsonNode status = browser.json(browser.get(AiAssistantController.BASE + "/status"));
            MockHttpServletResponse response = browser.postJson(AiAssistantController.BASE + "/chat",
                    "{\"message\":\"안녕\"}");

            // Then
            assertThat(List.of(status.get("available")
                    .toString(), Integer.toString(response.getStatus()),
                    browser.json(response)
                            .get("reason")
                            .asString(),
                    Integer.toString(provider.requests()
                            .size())))
                    .containsExactly("false", "503", "disabled", "0");
        }

        @Test
        @DisplayName("켜지 않은 사이트의 방문자 AI는 available이 거짓이고 질문은 503이다")
        void visitorChat_aiDisabled_returnsUnavailable() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode status = visitor.json(visitor.get(AiVisitorController.STATUS));
            MockHttpServletResponse response = visitor.postJson(AiVisitorController.CHAT,
                    "{\"sessionId\":\"session-aaaaaaaa\",\"message\":\"안녕하세요\"}");

            // Then
            assertThat(List.of(status.get("available")
                    .toString(), Integer.toString(response.getStatus()),
                    Integer.toString(provider.requests()
                            .size())))
                    .containsExactly("false", "503", "0");
        }
    }

    @Nested
    @DisplayName("status 테스트")
    class StatusTest {

        @Test
        @DisplayName("켜지 않은 사이트의 상태는 꺼짐이고 작업과 공급자가 없다")
        void status_aiDisabled_showsDisabledWithoutTasks() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            JsonNode status = browser.json(browser.get(AiAdminController.BASE + "/status"));

            // Then
            assertThat(List.of(status.get("enabled")
                    .toString(),
                    status.get("available")
                            .toString(),
                    status.get("provider")
                            .toString(),
                    status.get("tasks")
                            .toString()))
                    .containsExactly("false", "false", "null", "[]");
        }

        @Test
        @DisplayName("켜지 않은 사이트는 처리방침의 사실과 점검 알림에 AI 항목을 내지 않는다")
        void policyFacts_aiDisabled_haveNoAiEntries() {
            // Given, When
            List<String> aiEntries = new java.util.ArrayList<>(policyFacts.current()
                    .keySet()
                    .stream()
                    .filter(key -> key.startsWith("ai.") || key.equals("module.ai"))
                    .toList());
            reviewAlerts.current()
                    .stream()
                    .map(alert -> alert.type()
                            .code())
                    .filter(code -> code.startsWith("ai-"))
                    .forEach(aiEntries::add);

            // Then
            assertThat(aiEntries).isEmpty();
        }
    }

    @Nested
    @DisplayName("관리자 화면 테스트")
    class AdminScreenTest {

        private static final String SETTINGS = "/api/admin/settings";

        @Test
        @DisplayName("켜지 않은 사이트의 사이트 설정에는 AI 항목이 하나도 없고, 직접 바꾸려 해도 없는 설정(404)이다")
        void settings_aiDisabled_haveNoAiKeys() {
            // Given
            AdminBrowser superAdmin = admins.loginAsSuperAdmin();
            List<String> aiKeys = new ArrayList<>();

            // When
            for (JsonNode item : superAdmin.json(superAdmin.get(SETTINGS))) {
                String key = item.get("key")
                        .asString();
                if (key.startsWith("kasl.ai.")) {
                    aiKeys.add(key);
                }
            }
            MockHttpServletResponse single = superAdmin.putJson(SETTINGS + "/" + AiSettings.PAUSED.name(),
                    AiFixtures.json(Map.of("value", true, "reason", "시험")));
            MockHttpServletResponse form = superAdmin.putJson(SETTINGS + "/forms/" + AiSettings.ADMIN_LIMITS_FORM.id(),
                    AiFixtures.json(Map.of("values", Map.of(AiSettings.ADMIN_DAILY_REQUESTS, 5), "versions", Map.of(),
                            "reason", "시험")));

            // Then
            assertThat(aiKeys).isEmpty();
            assertThat(List.of(single.getStatus(), form.getStatus())).containsExactly(404, 404);
        }

        @Test
        @DisplayName("켜지 않은 사이트에서도 저장된 AI 설정은 지워지지 않고 코드가 읽을 수 있다")
        void settings_aiDisabled_keepStoredValues() {
            // Given
            settings.set(AiSettings.ALT_TEXT_IMAGES, true, SettingChange.because("켰을 때 정한 값"));

            // When
            boolean stored = settings.get(AiSettings.ALT_TEXT_IMAGES);

            // Then
            assertThat(stored).isTrue();
        }

        @Test
        @DisplayName("켜지 않은 사이트에는 용어집 메뉴가 없어 역할의 권한 표와 배정되지 않은 메뉴의 안내에도 나오지 않는다")
        void menus_aiDisabled_haveNoGlossary() {
            // Given, When
            List<String> unassigned = roles.menusWithoutRole()
                    .stream()
                    .map(AdminMenu::key)
                    .toList();

            // Then
            assertThat(menus.find(AiSettings.GLOSSARY_MENU)).isEmpty();
            assertThat(unassigned).doesNotContain(AiSettings.GLOSSARY_MENU);
        }

        @Test
        @DisplayName("AI를 켰을 때 역할에 준 용어집 권한은 끈 동안 보이지 않지만, 역할을 고쳐 저장해도 지워지지 않는다")
        void roles_aiDisabled_keepGlossaryPermission() {
            // Given
            AdminRole role = roles.create("번역 담당", null, Set.of(), "시험");
            JdbcClient db = JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());
            db.sql("""
                    INSERT INTO kasl.admin_role_permission (admin_role_id, menu_key, action)
                    VALUES (:roleId, 'ai-glossary', 'VIEW')
                    """)
                    .param("roleId", role.id())
                    .update();

            // When
            AdminRole updated = roles.update(role.id(), "번역과 안내 담당", null, Set.of(), "이름 변경");

            // Then
            Long kept = db.sql(
                    "SELECT count(*) FROM kasl.admin_role_permission WHERE admin_role_id = :roleId AND menu_key = 'ai-glossary'")
                    .param("roleId", role.id())
                    .query(Long.class)
                    .single();
            assertThat(List.of(updated.permissions()
                    .size(),
                    updated.orphanedPermissions()
                            .size(),
                    kept.intValue())).containsExactly(0, 0, 1);
        }
    }
}
