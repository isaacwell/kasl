package dev.isaacwell.kasl.review;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.auth.AdminLink;
import dev.isaacwell.kasl.auth.AdminRoles;
import dev.isaacwell.kasl.review.internal.DormantAccounts;
import dev.isaacwell.kasl.review.internal.ReviewRecordRepository;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 장기 미사용 계정: 안내 기간(90일), 유지 사유로 숨기기와 다시 안내, 설정을 마치지 않은 계정, 자동 중지(기본 끔).
 */
@KaslIntegrationTest(classes = TestApplication.class)
class DormantAccountsTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private DormantAccounts dormantAccounts;

    @Autowired
    private ReviewRecordRepository repository;

    @Autowired
    private AdminAccounts accounts;

    @Autowired
    private AdminRoles roles;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private MessageSource messages;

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

    /** 지금 로그인해 재인증까지 마친 최고관리자의 브라우저(방금 로그인했으므로 장기 미사용이 아니다). */
    private AdminBrowser loginReviewer(TestAdmin reviewer) {
        return admins.login(reviewer)
                .reauthenticate();
    }

    private static List<Long> listedIds(AdminBrowser browser) {
        MockHttpServletResponse response = browser.get(ReviewTestSupport.DORMANT);
        assertThat(response.getStatus()).as("장기 미사용 계정 응답")
                .isEqualTo(200);
        List<Long> ids = new ArrayList<>();
        for (JsonNode item : browser.json(response)
                .path("items")) {
            ids.add(item.path("id")
                    .asLong());
        }
        return ids;
    }

    private static MockHttpServletResponse keep(AdminBrowser browser, long accountId, String reason) {
        return browser.postJson(ReviewTestSupport.DORMANT + "/" + accountId + "/keep",
                ReviewTestSupport.json(ReviewTestSupport.body("reason", reason)));
    }

    private DormantAccounts createWithAutoSuspend() {
        return new DormantAccounts(repository, accounts, auditLog, messages,
                ReviewTestSupport.createSettings(List.of(), 1, true), clock);
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("재인증하지 않으면 장기 미사용 계정을 볼 수 없다")
        void list_withoutReauth_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(ReviewTestSupport.DORMANT);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("90일이 지나도록 로그인하지 않은 계정이 나온다")
        void list_afterDormantPeriod_includesAccount() {
            // Given
            TestAdmin reviewer = admins.createSuperAdmin();
            TestAdmin unused = admins.createAdmin("test:VIEW");
            clock.advance(Duration.ofDays(91));
            AdminBrowser browser = loginReviewer(reviewer);

            // When
            List<Long> ids = listedIds(browser);

            // Then
            assertThat(ids).containsExactly(unused.id());
        }

        @Test
        @DisplayName("90일이 지나기 전에는 나오지 않는다")
        void list_beforeDormantPeriod_isEmpty() {
            // Given
            TestAdmin reviewer = admins.createSuperAdmin();
            admins.createAdmin("test:VIEW");
            clock.advance(Duration.ofDays(89));
            AdminBrowser browser = loginReviewer(reviewer);

            // When
            List<Long> ids = listedIds(browser);

            // Then
            assertThat(ids).isEmpty();
        }

        @Test
        @DisplayName("초대 링크가 만료됐는데 설정을 마치지 않은 계정도 함께 나온다")
        void list_expiredInvite_includesPendingAccount() {
            // Given
            TestAdmin reviewer = admins.createSuperAdmin();
            AdminLink invited = admins.invite(roles.superAdminRole()
                    .id());
            clock.advance(Duration.ofDays(3));
            AdminBrowser browser = loginReviewer(reviewer);

            // When
            JsonNode items = browser.json(browser.get(ReviewTestSupport.DORMANT))
                    .path("items");

            // Then
            assertThat(items.toString()).contains("\"id\":" + invited.adminUserId(), "\"kind\":\"SETUP_EXPIRED\"");
        }
    }

    @Nested
    @DisplayName("keep 테스트")
    class KeepTest {

        @Test
        @DisplayName("사유를 적고 유지하면 안내에서 사라진다")
        void keep_withReason_hidesAccount() {
            // Given
            TestAdmin reviewer = admins.createSuperAdmin();
            TestAdmin unused = admins.createAdmin("test:VIEW");
            clock.advance(Duration.ofDays(91));
            AdminBrowser browser = loginReviewer(reviewer);
            keep(browser, unused.id(), "육아 휴직 중");

            // When
            List<Long> ids = listedIds(browser);

            // Then
            assertThat(ids).isEmpty();
        }

        @Test
        @DisplayName("유지한 뒤 다시 90일이 지나면 또 안내에 나온다")
        void keep_afterAnotherPeriod_showsAccountAgain() {
            // Given
            TestAdmin reviewer = admins.createSuperAdmin();
            TestAdmin unused = admins.createAdmin("test:VIEW");
            clock.advance(Duration.ofDays(91));
            keep(loginReviewer(reviewer), unused.id(), "육아 휴직 중");
            clock.advance(Duration.ofDays(91));
            AdminBrowser browser = loginReviewer(reviewer);

            // When
            List<Long> ids = listedIds(browser);

            // Then
            assertThat(ids).containsExactly(unused.id());
        }

        @Test
        @DisplayName("사유가 없으면 유지할 수 없다")
        void keep_blankReason_isRejected() {
            // Given
            TestAdmin reviewer = admins.createSuperAdmin();
            TestAdmin unused = admins.createAdmin("test:VIEW");
            clock.advance(Duration.ofDays(91));
            AdminBrowser browser = loginReviewer(reviewer);

            // When
            MockHttpServletResponse response = keep(browser, unused.id(), " ");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("안내 대상이 아닌 계정은 유지 처리할 수 없다")
        void keep_notDormantAccount_isConflict() {
            // Given
            TestAdmin reviewer = admins.createSuperAdmin();
            TestAdmin recent = admins.createAdmin("test:VIEW");
            AdminBrowser browser = loginReviewer(reviewer);

            // When
            MockHttpServletResponse response = keep(browser, recent.id(), "미리 적어 둠");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("이미 유지해 숨긴 계정은 다시 유지 처리할 수 없다")
        void keep_alreadyKept_isConflict() {
            // Given
            TestAdmin reviewer = admins.createSuperAdmin();
            TestAdmin unused = admins.createAdmin("test:VIEW");
            clock.advance(Duration.ofDays(91));
            AdminBrowser browser = loginReviewer(reviewer);
            keep(browser, unused.id(), "육아 휴직 중");

            // When
            MockHttpServletResponse response = keep(browser, unused.id(), "한 번 더");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("유지한 사실이 사유와 함께 감사 로그에 남는다")
        void keep_decision_isAuditedWithReason() {
            // Given
            TestAdmin reviewer = admins.createSuperAdmin();
            TestAdmin unused = admins.createAdmin("test:VIEW");
            clock.advance(Duration.ofDays(91));
            AdminBrowser browser = loginReviewer(reviewer);

            // When
            keep(browser, unused.id(), "육아 휴직 중");

            // Then
            assertThat(ReviewTestSupport.auditDetail("review.dormant.keep", "reason")).isEqualTo("육아 휴직 중");
        }
    }

    @Nested
    @DisplayName("autoSuspend 테스트")
    class AutoSuspendTest {

        @Test
        @DisplayName("자동 중지는 기본으로 꺼져 있어 장기 미사용 계정을 중지하지 않는다")
        void autoSuspend_disabledByDefault_keepsAccountActive() {
            // Given
            admins.createSuperAdmin();
            TestAdmin unused = admins.createAdmin("test:VIEW");
            clock.advance(Duration.ofDays(91));

            // When
            dormantAccounts.autoSuspend();

            // Then
            assertThat(ReviewTestSupport.accountStatus(unused.id())).isEqualTo("ACTIVE");
        }

        @Test
        @DisplayName("자동 중지를 켜면 장기 미사용 계정을 중지한다")
        void autoSuspend_enabled_suspendsDormantAccount() {
            // Given
            admins.createSuperAdmin();
            TestAdmin unused = admins.createAdmin("test:VIEW");
            clock.advance(Duration.ofDays(91));

            // When
            createWithAutoSuspend().autoSuspend();

            // Then
            assertThat(ReviewTestSupport.accountStatus(unused.id())).isEqualTo("DISABLED");
        }

        @Test
        @DisplayName("자동 중지의 사유가 계정 정지 기록에 남는다")
        void autoSuspend_enabled_recordsReason() {
            // Given
            admins.createSuperAdmin();
            admins.createAdmin("test:VIEW");
            clock.advance(Duration.ofDays(91));

            // When
            createWithAutoSuspend().autoSuspend();

            // Then
            assertThat(ReviewTestSupport.auditDetail("auth.account.suspend", "reason")).isEqualTo("장기 미사용 자동 정지");
        }

        @Test
        @DisplayName("마지막 최고관리자는 오래 쓰지 않았어도 자동으로 중지하지 않는다")
        void autoSuspend_lastSuperAdmin_isSkipped() {
            // Given
            TestAdmin onlySuperAdmin = admins.createSuperAdmin();
            admins.createAdmin("test:VIEW");
            clock.advance(Duration.ofDays(91));

            // When
            createWithAutoSuspend().autoSuspend();

            // Then
            assertThat(ReviewTestSupport.accountStatus(onlySuperAdmin.id())).isEqualTo("ACTIVE");
        }

        @Test
        @DisplayName("유지 사유로 숨긴 계정은 자동으로 중지하지 않는다")
        void autoSuspend_keptAccount_isSkipped() {
            // Given
            TestAdmin reviewer = admins.createSuperAdmin();
            TestAdmin unused = admins.createAdmin("test:VIEW");
            clock.advance(Duration.ofDays(91));
            keep(loginReviewer(reviewer), unused.id(), "육아 휴직 중");

            // When
            createWithAutoSuspend().autoSuspend();

            // Then
            assertThat(ReviewTestSupport.accountStatus(unused.id())).isEqualTo("ACTIVE");
        }
    }

    @Nested
    @DisplayName("alerts 테스트")
    class AlertsTest {

        @Test
        @DisplayName("장기 미사용 계정이 있으면 그 수를 알린다")
        void alerts_dormantAccounts_showsCount() {
            // Given
            TestAdmin reviewer = admins.createSuperAdmin();
            admins.createAdmin("test:VIEW");
            admins.createAdmin("test:VIEW");
            clock.advance(Duration.ofDays(91));
            admins.login(reviewer);

            // When
            List<ReviewAlert> alerts = dormantAccounts.alerts();

            // Then
            assertThat(alerts).extracting(ReviewAlert::count)
                    .containsExactly(2);
        }

        @Test
        @DisplayName("계정이 하나뿐이면 오래 쓰지 않았어도 알리지 않는다")
        void alerts_singleAccount_isEmpty() {
            // Given
            admins.createSuperAdmin();
            clock.advance(Duration.ofDays(91));

            // When
            List<ReviewAlert> alerts = dormantAccounts.alerts();

            // Then
            assertThat(alerts).isEmpty();
        }
    }
}
