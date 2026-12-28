package dev.isaacwell.kasl.ai;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.ai.internal.AiActionNonces;
import dev.isaacwell.kasl.ai.internal.AiFeature;
import dev.isaacwell.kasl.ai.internal.AiJobs;
import dev.isaacwell.kasl.ai.testapp.AiTestApplication.ScriptedAiProvider;
import dev.isaacwell.kasl.ai.testapp.AiTestApplication;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewAlerts;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 금액 대신 요청 횟수와 공급자 쪽 한도: 관리자 하루 요청 수(사이트 설정), 공급자가 그 키의 사용 한도로 거절했을 때, 사용량 기록의 정리와 확인 카드 번호의 정리.
 */
@KaslIntegrationTest(classes = AiTestApplication.class)
class AiUsageLimitTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private ScriptedAiProvider provider;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Settings settings;

    @Autowired
    private AiSettings aiSettings;

    @Autowired
    private AdminMenus menus;

    @Autowired
    private ReviewAlerts reviewAlerts;

    @Autowired
    private AiJobs jobs;

    @Autowired
    private AiActionNonces nonces;

    @BeforeEach
    void resetSharedTestState() {
        AiFixtures.reset(provider, clock, settings);
    }

    private List<String> aiAlerts() {
        return reviewAlerts.current()
                .stream()
                .filter(alert -> alert.type()
                        .code()
                        .startsWith("ai-"))
                .map(AiUsageLimitTest::describe)
                .toList();
    }

    private static String describe(ReviewAlert alert) {
        return alert.type()
                .code() + ":" + alert.reason();
    }

    private void insertUsage(String status, Duration age) {
        AiFixtures.superuser()
                .sql("""
                        INSERT INTO kasl.ai_usage (started_at, task, prompt_version, provider, model, actor_id, status)
                        VALUES (:startedAt, 'summarize', '1', 'scripted', 'test-model', 1, :status)
                        """)
                .param("startedAt", Timestamp.from(clock.instant()
                        .minus(age)))
                .param("status", status)
                .update();
    }

    private static String codeOf(AdminBrowser browser, MockHttpServletResponse response) {
        return response.getStatus() + " " + browser.json(response)
                .path("code")
                .asString("");
    }

    @Nested
    @DisplayName("관리자 하루 요청 수 테스트")
    class AdminDailyTest {

        @Test
        @DisplayName("최고관리자가 사이트 설정에서 낮춘 하루 요청 수가 곧바로 걸린다")
        void run_lowerDailyLimitInSettings_limitsNextRequest() {
            // Given
            AdminBrowser browser = AiFixtures.editor(admins);
            settings.set(aiSettings.adminDailyRequests(), 1L, SettingChange.because("시험"));
            AiFixtures.run(browser, AiFeature.TASK_SUMMARIZE, "본문");

            // When
            MockHttpServletResponse response = AiFixtures.run(browser, AiFeature.TASK_SUMMARIZE, "본문");

            // Then
            assertThat(List.of(codeOf(browser, response), browser.json(response)
                    .get("scope")
                    .asString(),
                    Integer.toString(provider.requests()
                            .size())))
                    .containsExactly("429 ai-limit-exceeded", "ADMIN_DAILY", "1");
        }

        @Test
        @DisplayName("사이트 설정의 범위 밖 값은 받지 않는다(관리자 한도 묶음 폼 API 400)")
        void settings_outOfRangeLimit_isRejected() {
            // Given
            AdminBrowser superAdmin = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = superAdmin.putJson("/api/admin/settings/forms/"
                    + AiSettings.ADMIN_LIMITS_FORM.id(),
                    AiFixtures.json(Map.of("values", Map.of(
                            AiSettings.ADMIN_DAILY_REQUESTS, 5000), "versions",
                            Map.of(), "reason", "시험")));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), superAdmin.json(response)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString())).containsExactly("400", AiSettings.ADMIN_DAILY_REQUESTS);
        }

        @Test
        @DisplayName("켠 사이트라도 쓰지 않는 기능(관리자 챗봇, 번역)의 설정은 목록에 없고 용어집 메뉴도 없다")
        void settings_unusedFeatures_areNotListed() {
            // Given
            AdminBrowser superAdmin = admins.loginAsSuperAdmin();
            List<String> keys = new ArrayList<>();

            // When
            for (JsonNode item : superAdmin.json(superAdmin.get("/api/admin/settings"))) {
                keys.add(item.get("key")
                        .asString());
            }

            // Then
            assertThat(keys).contains(AiSettings.PAUSED.name(), AiSettings.ALT_TEXT_IMAGES_NAME,
                    AiSettings.ADMIN_DAILY_REQUESTS)
                    .doesNotContain(AiSettings.ADMIN_MAX_MESSAGES, AiSettings.GLOSSARY_NAME);
            assertThat(menus.find(AiSettings.GLOSSARY_MENU)).isEmpty();
        }

        @Test
        @DisplayName("한도 값은 최고관리자만 바꾼다(다른 관리자에게는 설정 목록에 나오지 않는다)")
        void settings_limitKey_isSuperAdminOnly() {
            // Given
            AdminBrowser browser = AiFixtures.editor(admins);

            // When
            MockHttpServletResponse response = browser.putJson("/api/admin/settings/"
                    + AiSettings.VISITOR_IP_PER_MINUTE, AiFixtures.json(Map.of("value", 6, "reason", "시험")));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("공급자 쪽 사용 한도 테스트")
    class QuotaTest {

        @Test
        @DisplayName("공급자가 그 키의 사용 한도로 거절하면 503 ai-quota-exceeded(key: ADMIN)이고 사용량에 QUOTA로 남는다")
        void run_providerQuota_returnsQuotaExceeded() {
            // Given
            AdminBrowser browser = AiFixtures.editor(admins);
            provider.fail(new AiProviderException(AiProviderException.Kind.QUOTA, "402"));

            // When
            MockHttpServletResponse response = AiFixtures.run(browser, AiFeature.TASK_SUMMARIZE, "본문");

            // Then
            assertThat(List.of(codeOf(browser, response), browser.json(response)
                    .get("key")
                    .asString(), AiFixtures.usageRows("status, failure"))).containsExactly("503 ai-quota-exceeded",
                            "ADMIN", "FAILED,QUOTA");
        }

        @Test
        @DisplayName("관리자 키가 한도에 닿으면 점검 알림 ai-quota(admin)가 뜬다")
        void reviewAlerts_adminQuota_raisesAlert() {
            // Given
            AdminBrowser browser = AiFixtures.editor(admins);
            provider.fail(new AiProviderException(AiProviderException.Kind.QUOTA, "402"));
            AiFixtures.run(browser, AiFeature.TASK_SUMMARIZE, "본문");

            // When
            List<String> alerts = aiAlerts();

            // Then
            assertThat(alerts).containsExactly("ai-quota:admin");
        }

        @Test
        @DisplayName("그 뒤에 그 키로 성공하면 알림이 사라진다")
        void reviewAlerts_successAfterQuota_clearsAlert() {
            // Given
            AdminBrowser browser = AiFixtures.editor(admins);
            provider.fail(new AiProviderException(AiProviderException.Kind.QUOTA, "402"));
            AiFixtures.run(browser, AiFeature.TASK_SUMMARIZE, "본문");
            clock.advance(Duration.ofMinutes(1));
            provider.answer("요약");
            AiFixtures.run(browser, AiFeature.TASK_SUMMARIZE, "본문");

            // When
            List<String> alerts = aiAlerts();

            // Then
            assertThat(alerts).isEmpty();
        }

        @Test
        @DisplayName("하루가 지나면 지난 한도 거절로는 알림을 띄우지 않는다")
        void reviewAlerts_oldQuota_isIgnored() {
            // Given
            AdminBrowser browser = AiFixtures.editor(admins);
            provider.fail(new AiProviderException(AiProviderException.Kind.QUOTA, "402"));
            AiFixtures.run(browser, AiFeature.TASK_SUMMARIZE, "본문");
            clock.advance(Duration.ofDays(2));

            // When
            List<String> alerts = aiAlerts();

            // Then
            assertThat(alerts).isEmpty();
        }
    }

    @Nested
    @DisplayName("closeStale 테스트")
    class CloseStaleTest {

        @Test
        @DisplayName("끝났다는 기록 없이 한 시간 넘게 남은 호출을 실패로 닫는다")
        void closeStale_oldPendingRow_closesAsFailed() {
            // Given
            insertUsage("PENDING", Duration.ofMinutes(61));
            insertUsage("PENDING", Duration.ofMinutes(5));

            // When
            int closed = jobs.closeStale();

            // Then
            assertThat(List.of(Integer.toString(closed), AiFixtures.usageRows("status"))).containsExactly("1",
                    "FAILED;PENDING");
        }
    }

    @Nested
    @DisplayName("purgeUsage 테스트")
    class PurgeUsageTest {

        @Test
        @DisplayName("보관 기간(13개월)이 지난 사용량 기록만 지운다")
        void purgeUsage_rowsOlderThanRetention_arePurged() {
            // Given
            insertUsage("OK", Duration.ofDays(400));
            insertUsage("OK", Duration.ofDays(390));

            // When
            int purged = jobs.purgeUsage();

            // Then
            assertThat(List.of(Integer.toString(purged), AiFixtures.usageRows("status"))).containsExactly("1", "OK");
        }
    }

    @Nested
    @DisplayName("purgeActionNonces 테스트")
    class PurgeActionNoncesTest {

        @Test
        @DisplayName("유효 시간이 지난 확인 카드의 번호만 지운다")
        void purgeActionNonces_expiredOnly_arePurged() {
            // Given
            nonces.consume("expired-nonce-0000000001", clock.instant()
                    .minusSeconds(1));
            nonces.consume("valid-nonce-000000000001", clock.instant()
                    .plusSeconds(600));

            // When
            int purged = jobs.purgeActionNonces();

            // Then
            assertThat(List.of(Integer.toString(purged), String.join(",", AiFixtures.superuser()
                    .sql("SELECT nonce FROM kasl.ai_action_nonce")
                    .query(String.class)
                    .list()))).containsExactly("1", "valid-nonce-000000000001");
        }

        @Test
        @DisplayName("같은 번호는 두 번 쓸 수 없다")
        void consume_sameNonceTwice_returnsFalseSecondTime() {
            // Given
            nonces.consume("same-nonce-0000000000001", clock.instant()
                    .plusSeconds(600));

            // When
            boolean second = nonces.consume("same-nonce-0000000000001", clock.instant()
                    .plusSeconds(600));

            // Then
            assertThat(second).isFalse();
        }
    }
}
