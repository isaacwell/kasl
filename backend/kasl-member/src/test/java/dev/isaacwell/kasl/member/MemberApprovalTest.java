package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.internal.MemberJobs;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 가입 방식 {@code approval}: 이메일 확인 → 승인 대기 → 승인·거절, 30일 미처리 자동 파기.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = "kasl.member.signup-mode=approval")
class MemberApprovalTest {

    private static final String BASE = "/api/admin/members";

    private static final String LOGIN = "/api/member/auth/login";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MemberJobs jobs;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    /** 가입하고 이메일을 확인해 승인 대기가 된 회원의 id. */
    private long createPending(String email) {
        AdminBrowser browser = admins.newBrowser();
        String status = MemberFixtures.signUpAndVerify(browser, mails, email, "승인 신청");
        assertThat(status).isEqualTo("APPROVAL_PENDING");
        mails.clear();
        return MemberFixtures.memberId(email);
    }

    @Nested
    @DisplayName("signUp 테스트")
    class SignUpTest {

        @Test
        @DisplayName("승인을 기다리는 회원의 닉네임으로는 가입할 수 없다")
        void signUp_nicknameOfPendingMember_isRejected() {
            // Given
            createPending(MemberFixtures.email("waiting"));
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.verifyEmail(browser, mails, MemberFixtures.email("newcomer"));

            // When
            MockHttpServletResponse response = browser.postJson("/api/member/auth/signup", MemberFixtures.signUpBody(
                    "승인신청"));

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString()).isEqualTo("400 nickname");
        }
    }

    @Nested
    @DisplayName("approve 테스트")
    class ApproveTest {

        @Test
        @DisplayName("승인 전에는 로그인할 수 없고, 승인하면 로그인할 수 있으며 결과 메일이 간다")
        void approve_pendingMember_activatesAndNotifies() {
            // Given
            String email = MemberFixtures.email("apply");
            long id = createPending(email);
            AdminBrowser visitor = admins.newBrowser();
            int before = visitor.postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.PASSWORD))
                    .getStatus();
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/approve", "{\"version\":0}");
            outbox.deliverPending();

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(List.of(before, visitor.postJson(LOGIN, MemberFixtures.loginBody(email,
                    MemberFixtures.PASSWORD))
                    .getStatus())).containsExactly(403, 200);
            assertThat(mails.lastTo(email)
                    .subject()).contains("승인되었습니다");
        }

        @Test
        @DisplayName("화면이 읽은 버전과 다르면 승인하지 않는다(409)")
        void approve_staleVersion_isConflict() {
            // Given
            long id = createPending(MemberFixtures.email("stale"));
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/approve", "{\"version\":99}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }
    }

    @Nested
    @DisplayName("reject 테스트")
    class RejectTest {

        @Test
        @DisplayName("거절하면 신청 정보를 바로 파기하고 결과 메일이 간다")
        void reject_pendingMember_destroysAndNotifies() {
            // Given
            String email = MemberFixtures.email("deny");
            long id = createPending(email);
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/reject", "{\"version\":0}");
            outbox.deliverPending();

            // Then
            assertThat(response.getStatus()).isEqualTo(204);
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.member")
                    .query(Long.class)
                    .single()).isZero();
            assertThat(mails.lastTo(email)
                    .subject()).contains("가입 신청 결과");
        }
    }

    @Nested
    @DisplayName("purgeUnprocessedApprovals 테스트")
    class PurgeUnprocessedApprovalsTest {

        @Test
        @DisplayName("30일 동안 처리하지 않은 신청은 자동으로 파기하고 신청자에게 알린다")
        void purgeUnprocessedApprovals_afterThirtyDays_destroysAndNotifies() {
            // Given
            String email = MemberFixtures.email("wait");
            createPending(email);
            clock.advance(Duration.ofDays(30)
                    .plusMinutes(1));

            // When
            int purged = jobs.purgeUnprocessedApprovals();
            outbox.deliverPending();

            // Then
            assertThat(purged).isEqualTo(1);
            assertThat(mails.lastTo(email)
                    .subject()).contains("처리되지 않아 삭제");
        }

        @Test
        @DisplayName("30일이 되기 전의 신청은 그대로 둔다")
        void purgeUnprocessedApprovals_beforeThirtyDays_keepsMember() {
            // Given
            createPending(MemberFixtures.email("soon"));
            clock.advance(Duration.ofDays(29));

            // When
            int purged = jobs.purgeUnprocessedApprovals();

            // Then
            assertThat(purged).isZero();
        }
    }

    @Nested
    @DisplayName("점검 알림 테스트")
    class ReviewAlertTest {

        @Test
        @DisplayName("승인을 기다리는 신청이 있으면 최고관리자의 점검 알림에 건수와 함께 나온다")
        void reviewAlerts_withPendingApproval_showsCount() {
            // Given
            createPending(MemberFixtures.email("alert"));
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            List<String> alerts = new ArrayList<>();
            for (JsonNode alert : admin.json(admin.get("/api/admin/dashboard/review-alerts"))) {
                alerts.add(alert.get("kind")
                        .asString() + "=" + alert.get("count"));
            }

            // Then
            assertThat(alerts).contains("member-approval-pending=1");
        }

        @Test
        @DisplayName("승인할 수 있는 회원 담당자의 대시보드에도 나오고, 볼 수만 있는 담당자에게는 나오지 않는다")
        void menuAlerts_memberManager_showsOnlyToApprover() {
            // Given
            createPending(MemberFixtures.email("menu-alert"));

            // When
            List<String> approver = menuAlerts(admins.loginWith("members:VIEW", "members:UPDATE"));
            List<String> viewer = menuAlerts(admins.loginWith("members:VIEW"));

            // Then
            assertThat(approver).contains("member-approval-pending=1");
            assertThat(viewer).isEmpty();
        }

        private static List<String> menuAlerts(AdminBrowser admin) {
            List<String> alerts = new ArrayList<>();
            for (JsonNode alert : admin.json(admin.get("/api/admin/dashboard/menu-alerts"))) {
                alerts.add(alert.get("kind")
                        .asString() + "=" + alert.get("count"));
            }
            return alerts;
        }
    }
}
