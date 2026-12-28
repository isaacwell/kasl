package dev.isaacwell.kasl.review;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.policy.PolicyFacts;
import dev.isaacwell.kasl.privacy.DataSubjects;
import dev.isaacwell.kasl.privacy.SubjectCount;
import dev.isaacwell.kasl.review.internal.CoreReviewAlertType;
import dev.isaacwell.kasl.review.internal.ReviewRecordRepository;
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
import org.springframework.context.support.StaticMessageSource;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 개인정보 이용·제공 내역 통지 (개인정보 보호법 제20조의2): 알릴 의무가 있는지의 해마다의 답, 통지 기록, 미답(보관하는 사람이 5만 명 이상)·기록 없음·1년 경과의 알림.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class UsageNoticeTest {

    private static final String NOTICES = "/api/admin/usage-notices";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private UsageNotices usageNotices;

    @Autowired
    private ReviewRecordRepository repository;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private Settings settings;

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private MutableClock clock;

    @Autowired
    private PolicyFacts policyFacts;

    @BeforeEach
    void cleanUp() {
        ReviewTestSupport.cleanUp(settings, ipAccess, clock);
    }

    /** 올해 알릴 의무가 있는지 답한다. */
    private static MockHttpServletResponse answerFor(AdminBrowser browser, int year, @Nullable String target) {
        return browser.postJson(NOTICES + "/target", ReviewTestSupport.json(ReviewTestSupport.body("forYear", year,
                "target", target)));
    }

    private static void answer(AdminBrowser browser, String target) {
        assertThat(answerFor(browser, 2026, target).getStatus()).isEqualTo(201);
    }

    /** 이 사이트가 개인정보를 보관하는 사람이 그만큼인 구성의 알림. */
    private List<String> alertsWithCount(long count) {
        UsageNotices notices = new UsageNotices(repository, auditLog, List::of,
                () -> List.of(new DataSubjects.KindCount(
                        "member", "회원", SubjectCount.Unit.PEOPLE, count)),
                () -> false, new StaticMessageSource(), clock);
        return notices.alerts()
                .stream()
                .map(alert -> alert.reason() + " " + alert.messageArguments())
                .toList();
    }

    private static MockHttpServletResponse record(AdminBrowser browser, @Nullable String noticedOn,
            @Nullable String method, String summary) {
        return browser.postJson(NOTICES, ReviewTestSupport.json(ReviewTestSupport.body("noticedOn", noticedOn,
                "method", method, "recipientCount", 1200, "summary", summary)));
    }

    private List<String> alertReasons() {
        return usageNotices.alerts()
                .stream()
                .filter(alert -> alert.type() == CoreReviewAlertType.USAGE_NOTICE_DUE)
                .map(ReviewAlert::reason)
                .toList();
    }

    @Nested
    @DisplayName("saveUsageNotice 테스트")
    class SaveUsageNoticeTest {

        @Test
        @DisplayName("통지를 적으면 통지일, 방법, 수, 요약과 적은 관리자가 기록에 남고 감사 로그에 남는다")
        void saveUsageNotice_valid_isRecordedAndAudited() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode saved = browser.json(record(browser, "2025-12-20", "SMS", "비회원 신청자에게 문자로 알림"));

            // Then
            assertThat(saved.toString()).contains("\"noticedOn\":\"2025-12-20\"", "\"method\":\"SMS\"",
                    "\"recipientCount\":1200", "\"channel\":null", "\"recordedByName\"");
            assertThat(ReviewTestSupport.auditCount("review.usage-notice.save")).isEqualTo(1);
            assertThat(browser.json(browser.get(NOTICES))
                    .path("totalItems")
                    .asLong()).isEqualTo(1);
        }

        @Test
        @DisplayName("방법이 없거나 통지일이 오늘보다 뒤면 저장하지 않는다")
        void saveUsageNotice_invalid_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse noMethod = record(browser, null, null, "요약");
            MockHttpServletResponse future = record(browser, "2026-01-02", "EMAIL", "요약");

            // Then
            assertThat(noMethod.getStatus()).isEqualTo(400);
            assertThat(browser.json(noMethod)
                    .toString()).contains("method");
            assertThat(future.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("최고관리자가 아니면 적거나 볼 수 없다")
        void saveUsageNotice_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse saved = record(browser, null, "EMAIL", "요약");
            MockHttpServletResponse listed = browser.get(NOTICES);

            // Then
            assertThat(saved.getStatus()).isEqualTo(403);
            assertThat(listed.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("saveTarget 테스트")
    class SaveTargetTest {

        @Test
        @DisplayName("답하면 해, 답, 그때 보관하던 수가 기록과 감사 로그에 남고 화면의 올해 답이 된다")
        void saveTarget_valid_isRecordedAndAudited() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            JsonNode before = browser.json(browser.get(NOTICES + "/form"));

            // When
            answer(browser, "TARGET");

            // Then
            JsonNode after = browser.json(browser.get(NOTICES + "/form"));
            assertThat(before.path("currentTarget")
                    .isNull()).isTrue();
            assertThat(after.toString()).contains("\"year\":2026", "\"currentTarget\":\"TARGET\"",
                    "\"forYear\":2026", "\"countedTotal\":0");
            assertThat(ReviewTestSupport.auditCount("review.usage-notice-target.save")).isEqualTo(1);
        }

        @Test
        @DisplayName("고르지 않으면 400, 화면이 물은 해가 올해가 아니면 409로 저장하지 않는다")
        void saveTarget_missingOrOtherYear_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            int missing = answerFor(browser, 2026, null).getStatus();
            int otherYear = answerFor(browser, 2025, "TARGET").getStatus();

            // Then
            assertThat(List.of(missing, otherYear)).containsExactly(400, 409);
        }
    }

    @Nested
    @DisplayName("alerts 테스트")
    class AlertsTest {

        @Test
        @DisplayName("답한 적이 없고 보관하는 사람이 5만 명 이상이면 그 수와 해를 적어 답하라고 알린다")
        void alerts_unansweredOverMinimum_asksForAnswer() {
            // When
            List<String> alerts = alertsWithCount(50_000);

            // Then
            assertThat(alerts).containsExactly("target-unanswered [50000, 2026]");
        }

        @Test
        @DisplayName("보관하는 사람이 5만 명보다 적으면 답하지 않았어도 알리지 않는다")
        void alerts_unansweredUnderMinimum_isQuiet() {
            // When
            List<String> alerts = alertsWithCount(49_999);

            // Then
            assertThat(alerts).isEmpty();
        }

        @Test
        @DisplayName("해가 바뀌면 지난해에 답했어도 5만 명 이상인 사이트에는 다시 묻는다")
        void alerts_nextYear_asksAgain() {
            // Given
            answer(admins.loginAsSuperAdmin(), "NOT_TARGET");
            clock.advance(Duration.ofDays(365));

            // When
            List<String> alerts = alertsWithCount(50_000);

            // Then
            assertThat(alerts).containsExactly("target-unanswered [50000, 2027]");
        }

        @Test
        @DisplayName("의무가 없다고 답하면 알리지 않는다")
        void alerts_notTarget_isQuiet() {
            // Given
            answer(admins.loginAsSuperAdmin(), "NOT_TARGET");
            clock.advance(Duration.ofDays(800));

            // When
            List<String> reasons = alertReasons();

            // Then
            assertThat(reasons).isEmpty();
        }

        @Test
        @DisplayName("의무가 있는데 통지 기록이 없으면 알린다")
        void alerts_targetWithoutRecord_isDue() {
            // Given
            answer(admins.loginAsSuperAdmin(), "TARGET");

            // When
            List<String> reasons = alertReasons();

            // Then
            assertThat(reasons).containsExactly("never-noticed");
        }

        @Test
        @DisplayName("통지를 적으면 알림이 사라지고, 마지막 통지일부터 1년이 지나면 다시 알린다")
        void alerts_afterNotice_isDueAgainAfterAYear() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            answer(browser, "TARGET");
            record(browser, null, "EMAIL", "회원 전원에게 메일");
            List<String> afterNotice = alertReasons();
            clock.advance(Duration.ofDays(366));

            // When
            List<String> later = alertReasons();

            // Then
            assertThat(afterNotice).isEmpty();
            assertThat(later).containsExactly("interval-passed");
        }

        @Test
        @DisplayName("같은 해에 다시 답하면 마지막 답을 따른다")
        void alerts_followsLatestAnswer() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            answer(browser, "TARGET");
            answer(browser, "NOT_TARGET");

            // When
            List<String> reasons = alertReasons();

            // Then
            assertThat(reasons).isEmpty();
            assertThat(usageNotices.target()).isFalse();
        }
    }

    @Nested
    @DisplayName("usageNoticePolicyFacts 테스트")
    class UsageNoticePolicyFactsTest {

        @Test
        @DisplayName("마지막 답이 의무가 있음이면 처리방침 초안의 사실 privacy.usage-notice가 target이다")
        void usageNoticePolicyFacts_target_addsFact() {
            // Given
            answer(admins.loginAsSuperAdmin(), "TARGET");

            // When
            String fact = policyFacts.current()
                    .get("privacy.usage-notice");

            // Then
            assertThat(fact).isEqualTo("target");
        }

        @Test
        @DisplayName("마지막 답이 의무가 없음이면 그 사실을 내지 않는다")
        void usageNoticePolicyFacts_notTarget_omitsFact() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            answer(browser, "TARGET");
            answer(browser, "NOT_TARGET");

            // When
            boolean present = policyFacts.current()
                    .containsKey("privacy.usage-notice");

            // Then
            assertThat(present).isFalse();
        }
    }
}
