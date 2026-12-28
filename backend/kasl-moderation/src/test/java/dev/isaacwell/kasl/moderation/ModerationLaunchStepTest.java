package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.moderation.internal.CopyrightFaxStatus;
import dev.isaacwell.kasl.moderation.internal.CopyrightSettings;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * 신고 모듈이 더하는 사이트 공개 준비의 저작권 수령인 단계: 법정 의무라 미룰 수 없고, 점검 알림과 같은 판정을 쓴다. 그 알림은 최고관리자의 할 일에서 빠지고 신고 담당자의 알림에는 남는다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class, ModerationGuestReportTest.Targets.class})
class ModerationLaunchStepTest {

    private static final String CHECKLIST = "/api/admin/dashboard/launch-checklist";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private Settings settings;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        resetAgent();
    }

    @AfterEach
    void restore() {
        resetAgent();
    }

    private void resetAgent() {
        for (SettingKey<String> key : List.of(CopyrightSettings.AGENT_NAME, CopyrightSettings.AGENT_DEPARTMENT,
                CopyrightSettings.AGENT_PHONE, CopyrightSettings.AGENT_FAX, CopyrightSettings.AGENT_FAX_NONE_REASON,
                CopyrightSettings.AGENT_EMAIL, CopyrightSettings.AGENT_ADDRESS)) {
            settings.set(key, "", SettingChange.because("시험 정리"));
        }
        settings.set(CopyrightSettings.AGENT_FAX_STATUS, CopyrightFaxStatus.UNSET, SettingChange.because("시험 정리"));
    }

    private void fillAgent() {
        settings.set(CopyrightSettings.AGENT_NAME, "김수령", SettingChange.because("시험"));
        settings.set(CopyrightSettings.AGENT_DEPARTMENT, "운영팀", SettingChange.because("시험"));
        settings.set(CopyrightSettings.AGENT_PHONE, "02-000-0000", SettingChange.because("시험"));
        settings.set(CopyrightSettings.AGENT_EMAIL, "copyright@example.org", SettingChange.because("시험"));
        settings.set(CopyrightSettings.AGENT_ADDRESS, "서울시 시험구 1", SettingChange.because("시험"));
        settings.set(CopyrightSettings.AGENT_FAX_STATUS, CopyrightFaxStatus.NONE, SettingChange.because("시험"));
        settings.set(CopyrightSettings.AGENT_FAX_NONE_REASON, "팩스가 없어 이메일로 받음", SettingChange.because("시험"));
    }

    private static JsonNode copyrightStep(AdminBrowser browser) {
        for (JsonNode step : browser.json(browser.get(CHECKLIST))
                .path("steps")) {
            if (step.path("code")
                    .asString()
                    .equals("copyright-agent")) {
                return step;
            }
        }
        throw new AssertionError("저작권 수령인 단계가 없습니다");
    }

    private static List<String> kinds(AdminBrowser browser, String path) {
        List<String> kinds = new ArrayList<>();
        for (JsonNode alert : browser.json(browser.get(path))) {
            kinds.add(alert.path("kind")
                    .asString());
        }
        return kinds;
    }

    @Nested
    @DisplayName("checklist 테스트")
    class ChecklistTest {

        @Test
        @DisplayName("수령인을 갖추지 않으면 법정 의무인 할 일이고 미룰 수 없다. 갖추면 완료다")
        void checklist_copyrightAgent_requiredThenDone() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            JsonNode before = copyrightStep(browser);
            int deferral = browser.post("/api/admin/launch-checklist/steps/copyright-agent/deferral")
                    .getStatus();

            // When
            fillAgent();
            JsonNode after = copyrightStep(browser);

            // Then
            assertThat(List.of(before.path("state")
                    .asString(),
                    before.path("duty")
                            .asString(),
                    before.path("deferrable")
                            .asBoolean(),
                    before.path("basis")
                            .asString(),
                    deferral, after.path("state")
                            .asString()))
                    .containsExactly("OPEN", "REQUIRED", false, "저작권법 제103조 ④", 400, "DONE");
        }

        @Test
        @DisplayName("저작권 수령인 알림은 최고관리자의 할 일에서 빠지고 신고 담당자의 알림에는 남는다")
        void reviewAlerts_copyrightAgent_onlyInMenuAlerts() {
            // Given
            AdminBrowser superAdmin = admins.loginAsSuperAdmin();
            AdminBrowser reporter = admins.loginWith("reports:VIEW", "reports:UPDATE");

            // When
            List<String> superKinds = kinds(superAdmin, "/api/admin/dashboard/review-alerts");
            List<String> menuKinds = kinds(reporter, "/api/admin/dashboard/menu-alerts");

            // Then
            assertThat(List.of(superKinds.contains("copyright-agent-unset"), menuKinds.contains(
                    "copyright-agent-unset"))).containsExactly(false, true);
        }
    }
}
