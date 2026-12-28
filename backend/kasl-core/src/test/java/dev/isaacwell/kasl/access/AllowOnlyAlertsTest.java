package dev.isaacwell.kasl.access;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.AccessAuditAction;
import dev.isaacwell.kasl.access.internal.AllowOnlyAlerts;
import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.access.internal.IpAccessRule;
import dev.isaacwell.kasl.access.internal.IpRuleDraft;
import dev.isaacwell.kasl.access.internal.IpRuleKind;
import dev.isaacwell.kasl.access.internal.IpRuleScope;
import dev.isaacwell.kasl.access.internal.KrIpRanges;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.status.OpsAlerts;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.JsonNode;

/**
 * 관리자 화면의 전용 허용이 만료로 풀리는 것의 알림: 만료 7일 전과 풀린 뒤에 점검 알림과 운영 알림 메일로 알린다. 제한이 풀리는 것 자체는 그대로다(막으면 관리자가 모두 잠긴다).
 */
@KaslIntegrationTest(classes = TestApplication.class)
class AllowOnlyAlertsTest {

    private static final String ENDING = "ops.ip-allow-only-ending";

    private static final String ENDED = "ops.ip-allow-only-ended";

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private KrIpRanges krIpRanges;

    @Autowired
    private Settings settings;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MailComposer composer;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        AccessTestSupport.cleanUp(ipAccess, krIpRanges, settings);
        clock.reset();
    }

    @AfterEach
    void cleanUpAfter() {
        AccessTestSupport.cleanUp(ipAccess, krIpRanges, settings);
        clock.reset();
    }

    /** 받는 사람을 테스트용으로 준 알림. 통합 테스트의 앱에는 받는 사람 설정이 없어 같은 부품으로 따로 만든다. */
    private AllowOnlyAlerts createAlerts() {
        return new AllowOnlyAlerts(ipAccess, new OpsAlerts(outbox, composer, List.of("ops@example.org")), auditLog,
                transactionManager, clock);
    }

    private IpAccessRule createRule(String range, @Nullable Duration validFor) {
        return ipAccess.addRule(new IpRuleDraft(IpRuleKind.ALLOW_ONLY, range, IpRuleScope.ADMIN, validFor == null
                ? null
                : clock.instant()
                        .plus(validFor)),
                "시험", null);
    }

    private static int outboxCount(String kind) {
        return AccessTestSupport.db()
                .sql("SELECT count(*) FROM kasl.mail_outbox WHERE kind = :kind")
                .param("kind", kind)
                .query(Integer.class)
                .single();
    }

    @Nested
    @DisplayName("check 테스트")
    class CheckTest {

        @Test
        @DisplayName("모두 7일 안에 만료되면 만료 전에 한 번만 메일로 알린다")
        void check_allExpireSoon_sendsOnce() {
            // Given
            createRule("203.0.113.0/24", Duration.ofDays(2));
            createRule("198.51.100.0/24", Duration.ofDays(6));

            // When
            boolean first = createAlerts().check();
            boolean second = createAlerts().check();

            // Then
            assertThat(first + " " + second + " " + outboxCount(ENDING)).isEqualTo("true false 1");
        }

        @Test
        @DisplayName("만료일이 없거나 7일 뒤에 만료되는 전용 허용이 남아 있으면 알리지 않는다")
        void check_anotherRuleStays_sendsNothing() {
            // Given
            createRule("203.0.113.0/24", Duration.ofDays(2));
            createRule("198.51.100.0/24", null);

            // When
            boolean alerted = createAlerts().check();

            // Then
            assertThat(alerted).isFalse();
        }

        @Test
        @DisplayName("마지막 전용 허용이 만료되면 풀린 것을 메일과 감사 로그에 한 번 남긴다")
        void check_lastRuleExpired_recordsEnded() {
            // Given
            Instant expiresAt = Instant.parse(String.valueOf(createRule("203.0.113.0/24", Duration.ofDays(1))
                    .expiresAt()));
            clock.advance(Duration.ofDays(1)
                    .plusMinutes(5));

            // When
            createAlerts().check();
            createAlerts().check();

            // Then
            assertThat(outboxCount(ENDED)).isEqualTo(1);
            assertThat(AccessTestSupport.auditDetails(AccessAuditAction.ALLOW_ONLY_ENDED, "expires_at"))
                    .containsExactly(expiresAt.toString());
        }

        @Test
        @DisplayName("관리자가 마지막 전용 허용을 직접 삭제한 것은 알리지 않는다")
        void check_removedByAdmin_sendsNothing() {
            // Given
            IpAccessRule rule = createRule("203.0.113.0/24", null);
            ipAccess.removeRule(rule.id(), "시험", null);

            // When
            boolean alerted = createAlerts().check();

            // Then
            assertThat(alerted).isFalse();
        }
    }

    @Nested
    @DisplayName("점검 알림 테스트")
    class ReviewAlertTest {

        private List<String> alerts(AdminBrowser admin) {
            List<String> found = new ArrayList<>();
            for (JsonNode alert : admin.json(admin.get("/api/admin/dashboard/review-alerts"))) {
                if ("admin-allow-only-ending".equals(alert.get("kind")
                        .asString())) {
                    found.add(alert.get("message")
                            .asString());
                }
            }
            return found;
        }

        @Test
        @DisplayName("만료 전에는 곧 풀린다고, 만료된 규칙이 지워진 뒤에도 풀렸다고 알린다")
        void reviewAlerts_expiry_warnsBeforeAndAfter() {
            // Given
            // MockMvc의 접속 주소(127.0.0.1)가 막히지 않게 그 주소를 허용한다
            createRule("127.0.0.1", Duration.ofDays(3));
            List<String> before = alerts(admins.loginAsSuperAdmin());
            clock.advance(Duration.ofDays(3)
                    .plusMinutes(1));
            createAlerts().check();
            ipAccess.purgeExpired();

            // When
            List<String> after = alerts(admins.loginAsSuperAdmin());

            // Then
            assertThat(before).singleElement()
                    .asString()
                    .contains("모두 만료됩니다");
            assertThat(after).singleElement()
                    .asString()
                    .contains("모두 만료되어");
        }

        @Test
        @DisplayName("풀린 뒤 관리자가 IP 규칙을 바꾸거나 14일이 지나면 알림을 거둔다")
        void notice_afterRuleChangeOrTwoWeeks_isGone() {
            // Given
            createRule("203.0.113.0/24", Duration.ofDays(1));
            clock.advance(Duration.ofDays(1)
                    .plusMinutes(5));
            AllowOnlyAlerts alerts = createAlerts();
            alerts.check();
            boolean shown = alerts.notice()
                    .isPresent();

            // When
            clock.advance(AllowOnlyAlerts.ENDED_VISIBLE_FOR);
            boolean afterTwoWeeks = alerts.notice()
                    .isPresent();
            clock.reset();
            clock.advance(Duration.ofDays(2));
            ipAccess.addRule(new IpRuleDraft(IpRuleKind.BLOCK, "192.0.2.1", IpRuleScope.ADMIN, null), "시험", null);
            boolean afterChange = alerts.notice()
                    .isPresent();

            // Then
            assertThat(shown + " " + afterTwoWeeks + " " + afterChange).isEqualTo("true false false");
        }
    }
}
