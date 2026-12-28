package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.web.internal.AiCrawlerSync;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * AI 크롤러 설정의 앞단 반영 대기: 설정을 바꾸면 대기 상태가 되고, [반영 완료]로 풀리고, 그동안 점검 알림에 뜬다. 운영 알림 메일은 {@link AiCrawlerAlertMailTest}가 본다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class AiCrawlerSyncTest {

    private static final String SETTING = "/api/admin/settings/kasl.seo.ai-crawlers";

    private static final String STATUS = "/api/admin/settings/ai-crawlers/status";

    private static final String CONFIRM = "/api/admin/settings/ai-crawlers/confirm";

    private static final String ALERTS = "/api/admin/dashboard/review-alerts";

    private static final String ALERT_KIND = "ai-crawlers-edge-pending";

    private static final AtomicInteger TEST_COUNTER = new AtomicInteger();

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private Settings settings;

    @Autowired
    private AiCrawlerSync sync;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        // DB를 직접 비웠으므로 앞선 테스트가 설정 캐시에 남긴 값이 보이지 않게, 테스트마다 캐시 유효 시간보다 뒤의 시각에서 시작한다.
        clock.set(MutableClock.INITIAL.plus(Duration.ofHours(TEST_COUNTER.incrementAndGet())));
    }

    private AdminBrowser createReauthenticatedSuperAdmin() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    private static void change(AdminBrowser browser, String policy) {
        MockHttpServletResponse response = browser.putJson(SETTING,
                "{\"value\":\"" + policy + "\",\"reason\":\"고객사 요청\"}");
        assertThat(response.getStatus()).as("AI 크롤러 설정 변경의 상태 코드")
                .isEqualTo(200);
    }

    private static List<String> alertReasons(AdminBrowser browser) {
        List<String> reasons = new ArrayList<>();
        for (JsonNode alert : browser.json(browser.get(ALERTS))) {
            if (ALERT_KIND.equals(alert.path("kind")
                    .asString())) {
                reasons.add(alert.path("reason")
                        .asString());
            }
        }
        return reasons;
    }

    private static long confirmAuditCount() {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'site.ai-crawlers.confirm'")
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("status 테스트")
    class StatusTest {

        @Test
        @DisplayName("한 번도 바꾸지 않았으면 yaml의 기본값이고 기다리는 것이 없다")
        void status_neverChanged_returnsDefaultWithoutPending() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(STATUS);

            // Then
            assertThat(browser.json(response)
                    .toString())
                    .isEqualTo("{\"policy\":\"BLOCK\",\"customized\":false,\"edgeSync\":true,\"edgePending\":false,"
                            + "\"pendingPolicy\":null,\"changedAt\":null,\"alertRecipients\":0}");
        }

        @Test
        @DisplayName("설정 API로 허용으로 바꾸면 앞단 반영 대기가 된다")
        void status_afterChange_isPending() {
            // Given
            AdminBrowser browser = createReauthenticatedSuperAdmin();
            change(browser, "ALLOW");

            // When
            JsonNode status = browser.json(browser.get(STATUS));

            // Then
            assertThat(status.path("policy")
                    .asString() + " "
                    + status.path("edgePending")
                            .asBoolean()
                    + " " + status.path("pendingPolicy")
                            .asString())
                    .isEqualTo("ALLOW true ALLOW");
        }

        @Test
        @DisplayName("대기 중이면 바뀐 시각이 그 변경의 시각이다")
        void status_pending_returnsChangeTime() {
            // Given
            AdminBrowser browser = createReauthenticatedSuperAdmin();
            change(browser, "ALLOW");

            // When
            JsonNode status = browser.json(browser.get(STATUS));

            // Then
            assertThat(status.path("changedAt")
                    .asString()).isEqualTo(clock.instant()
                            .toString());
        }

        @Test
        @DisplayName("최고관리자가 아니면 403이다")
        void status_regularAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get(STATUS);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("onSettingChanged 테스트")
    class OnSettingChangedTest {

        @Test
        @DisplayName("기본값과 같은 값을 저장하면 적용 값이 그대로라 대기가 생기지 않는다")
        void onSettingChanged_sameAsDefault_doesNotStartPending() {
            // Given
            SettingChange change = SettingChange.because("기본값을 명시");

            // When
            settings.set(SiteSettings.AI_CRAWLERS, AiCrawlerPolicy.BLOCK, change);

            // Then
            assertThat(sync.status()
                    .edgePending()).isFalse();
        }

        @Test
        @DisplayName("허용을 기본값으로 되돌리면 차단으로 맞추라는 대기가 된다")
        void onSettingChanged_resetToDefault_startsPendingForBlock() {
            // Given
            settings.set(SiteSettings.AI_CRAWLERS, AiCrawlerPolicy.ALLOW, SettingChange.because("고객사 요청"));
            sync.confirm();

            // When
            settings.reset(SiteSettings.AI_CRAWLERS, null, SettingChange.because("다시 차단"));

            // Then
            assertThat(sync.status()
                    .pendingPolicy()).isEqualTo(AiCrawlerPolicy.BLOCK);
        }

        @Test
        @DisplayName("다른 설정의 변경에는 대기가 생기지 않는다")
        void onSettingChanged_otherKey_isIgnored() {
            // Given
            SettingChange change = SettingChange.withoutReason();

            // When
            settings.set(SiteSettings.SITE_NAME, "ko", "시험 사이트", change);

            // Then
            assertThat(sync.status()
                    .edgePending()).isFalse();
        }
    }

    @Nested
    @DisplayName("confirm 테스트")
    class ConfirmTest {

        @Test
        @DisplayName("[반영 완료]를 누르면 대기가 풀린다")
        void confirm_pending_clearsPending() {
            // Given
            AdminBrowser browser = createReauthenticatedSuperAdmin();
            change(browser, "ALLOW");

            // When
            MockHttpServletResponse response = browser.post(CONFIRM);

            // Then
            assertThat(browser.json(response)
                    .path("edgePending")
                    .asBoolean()).isFalse();
        }

        @Test
        @DisplayName("[반영 완료]는 설정 값을 바꾸지 않는다")
        void confirm_pending_keepsPolicy() {
            // Given
            AdminBrowser browser = createReauthenticatedSuperAdmin();
            change(browser, "ALLOW");

            // When
            browser.post(CONFIRM);

            // Then
            assertThat(sync.policy()).isEqualTo(AiCrawlerPolicy.ALLOW);
        }

        @Test
        @DisplayName("[반영 완료]는 감사 로그에 남는다")
        void confirm_pending_recordsAudit() {
            // Given
            AdminBrowser browser = createReauthenticatedSuperAdmin();
            change(browser, "ALLOW");

            // When
            browser.post(CONFIRM);

            // Then
            assertThat(confirmAuditCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("기다리는 것이 없으면 아무것도 남기지 않는다")
        void confirm_notPending_recordsNothing() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            browser.post(CONFIRM);

            // Then
            assertThat(confirmAuditCount()).isZero();
        }

        @Test
        @DisplayName("최고관리자가 아니면 403이다")
        void confirm_regularAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW", "test:UPDATE");

            // When
            MockHttpServletResponse response = browser.post(CONFIRM);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("alerts 테스트")
    class AlertsTest {

        @Test
        @DisplayName("대기 중이면 점검 알림에 맞출 값과 함께 뜬다")
        void alerts_pending_appearsInReviewAlerts() {
            // Given
            AdminBrowser browser = createReauthenticatedSuperAdmin();
            change(browser, "ALLOW");

            // When
            List<String> reasons = alertReasons(browser);

            // Then
            assertThat(reasons).containsExactly("allow");
        }

        @Test
        @DisplayName("[반영 완료] 뒤에는 점검 알림에서 사라진다")
        void alerts_afterConfirm_disappears() {
            // Given
            AdminBrowser browser = createReauthenticatedSuperAdmin();
            change(browser, "ALLOW");
            browser.post(CONFIRM);

            // When
            List<String> reasons = alertReasons(browser);

            // Then
            assertThat(reasons).isEmpty();
        }

        @Test
        @DisplayName("알림의 글은 서버가 풀어 준다")
        void alerts_pending_hasResolvedMessage() {
            // Given
            AdminBrowser browser = createReauthenticatedSuperAdmin();
            change(browser, "ALLOW");

            // When
            String body = browser.json(browser.get(ALERTS))
                    .toString();

            // Then
            assertThat(body).contains("CDN·웹 방화벽의 AI 봇 설정을 허용으로 맞춘 뒤");
        }
    }
}
