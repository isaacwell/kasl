package dev.isaacwell.kasl.review;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.review.internal.ScaleDuties;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 규모에 따른 의무(손해배상책임 보장, 정보보호 최고책임자)의 이행 기록과 알림. 테스트 설정은 법적 성격 질문 5·6이 모두 대상이다. 대상이 아닌 사이트는
 * {@code LegalProfileNonprofitTest}가 본다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class ScaleDutiesTest {

    private static final String DUTIES = "/api/admin/legal-profile/scale-duties";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private ScaleDuties scaleDuties;

    @Autowired
    private Settings settings;

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        ReviewTestSupport.cleanUp(settings, ipAccess, clock);
    }

    private static MockHttpServletResponse save(AdminBrowser browser, @Nullable String duty, @Nullable String status) {
        return browser.postJson(DUTIES, ReviewTestSupport.json(ReviewTestSupport.body("duty", duty, "status",
                status)));
    }

    private List<String> alerts() {
        return scaleDuties.alerts()
                .stream()
                .map(alert -> alert.type()
                        .code() + " " + alert.reason())
                .toList();
    }

    @Nested
    @DisplayName("save 테스트")
    class SaveTest {

        @Test
        @DisplayName("답하면 답한 날과 관리자가 기록과 감사 로그에 남고 목록의 마지막 답이 된다")
        void save_valid_isRecordedAndAudited() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            save(browser, "DAMAGE_GUARANTEE", "NOT_YET");
            save(browser, "DAMAGE_GUARANTEE", "DONE");

            // Then
            JsonNode list = browser.json(browser.get(DUTIES));
            assertThat(list.toString()).contains("\"duty\":\"DAMAGE_GUARANTEE\",\"last\":{", "\"status\":\"DONE\"",
                    "\"checkedOn\":\"2026-01-01\"", "\"duty\":\"CISO\",\"last\":null");
            assertThat(ReviewTestSupport.auditCount("review.scale-duty.save")).isEqualTo(2);
        }

        @Test
        @DisplayName("의무나 답을 고르지 않으면 저장하지 않고, 최고관리자가 아니면 볼 수 없다")
        void save_invalidOrNotSuperAdmin_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            List<Integer> statuses = List.of(save(browser, null, "DONE").getStatus(), save(browser, "CISO", null)
                    .getStatus(),
                    admins.loginWith("test:VIEW")
                            .get(DUTIES)
                            .getStatus());

            // Then
            assertThat(statuses).containsExactly(400, 400, 403);
        }
    }

    @Nested
    @DisplayName("alerts 테스트")
    class AlertsTest {

        @Test
        @DisplayName("이행했는지 적은 적이 없으면 둘 다 알린다")
        void alerts_neverRecorded_asksBoth() {
            // When
            List<String> alerts = alerts();

            // Then
            assertThat(alerts).containsExactly("damage-guarantee-due never-recorded", "ciso-report-due never-recorded");
        }

        @Test
        @DisplayName("마지막 답이 \"아직 하지 않음\"이면 알린다")
        void alerts_notYet_isDue() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            save(browser, "DAMAGE_GUARANTEE", "NOT_YET");
            save(browser, "CISO", "NOT_YET");

            // When
            List<String> alerts = alerts();

            // Then
            assertThat(alerts).containsExactly("damage-guarantee-due not-yet", "ciso-report-due not-yet");
        }

        @Test
        @DisplayName("둘 다 했다고 적으면 알리지 않다가 1년이 지나면 손해배상책임 보장만 다시 알린다")
        void alerts_doneForAYear_asksOnlyDamageGuarantee() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            save(browser, "DAMAGE_GUARANTEE", "DONE");
            save(browser, "CISO", "DONE");
            List<String> now = alerts();
            clock.advance(Duration.ofDays(367));

            // When
            List<String> later = alerts();

            // Then
            assertThat(List.of(now, later)).containsExactly(List.of(), List.of("damage-guarantee-due interval-passed"));
        }
    }
}
