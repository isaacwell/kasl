package dev.isaacwell.kasl.review;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.auth.AdminAccount;
import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.auth.AdminRole;
import dev.isaacwell.kasl.auth.AdminRoles;
import dev.isaacwell.kasl.review.internal.AccountReviewRequest.AccountDecisionRequest;
import dev.isaacwell.kasl.review.internal.AccountReviewRequest;
import dev.isaacwell.kasl.review.internal.AccountReviews;
import dev.isaacwell.kasl.review.internal.ReviewRecordRepository;
import dev.isaacwell.kasl.review.internal.ReviewSettingKeys;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.JsonNode;

/**
 * 정기 권한 점검: 점검이 필요한 때(지정 날짜, 최대 간격), 결정의 적용(역할 변경, 중지)과 보호 규칙, 점검 날짜 설정.
 *
 * <p>
 * 테스트 시계의 처음은 2026-01-01(한국 시간)이고 기본 점검 날짜는 03-01, 09-01, 최대 간격은 6개월이다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class AccountReviewsTest {

    private static final String SCHEDULE = ReviewTestSupport.ACCOUNTS + "/schedule";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private AccountReviews accountReviews;

    @Autowired
    private ReviewRecordRepository repository;

    @Autowired
    private AdminAccounts accounts;

    @Autowired
    private AdminRoles roles;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private Settings settings;

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private MutableClock clock;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private AuditContextProvider contextProvider;

    @BeforeEach
    void cleanUp() {
        ReviewTestSupport.cleanUp(settings, ipAccess, clock);
    }

    private static Map<String, @Nullable Object> createDecision(long accountId, String decision,
            @Nullable Long roleId, String reason) {
        return ReviewTestSupport.body("accountId", accountId, "decision", decision, "roleId", roleId, "reason",
                reason);
    }

    private static MockHttpServletResponse save(AdminBrowser browser, List<Map<String, @Nullable Object>> decisions) {
        return browser.postJson(ReviewTestSupport.ACCOUNTS,
                ReviewTestSupport.json(ReviewTestSupport.body("opinion", "정기 점검", "decisions", decisions)));
    }

    /** 모든 계정을 유지하는 점검을 서비스로 저장한다(시계를 옮긴 뒤의 준비용). */
    private void createKeepAllReview(TestAdmin reviewer) {
        List<AccountDecisionRequest> decisions = new ArrayList<>();
        accounts.list()
                .forEach(account -> decisions.add(new AccountDecisionRequest(account.id(), AccountDecision.KEEP, null,
                        "업무 계속")));
        accountReviews.save(ReviewTestSupport.createPrincipal(reviewer), new AccountReviewRequest(null, decisions));
    }

    private static long roleIdInDb(long adminUserId) {
        return ReviewTestSupport.db()
                .sql("SELECT admin_role_id FROM kasl.admin_user WHERE id = :id")
                .param("id", adminUserId)
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("due 테스트")
    class DueTest {

        @Test
        @DisplayName("지정한 날짜가 되기 전에는 점검이 필요하지 않다")
        void due_beforeDate_isEmpty() {
            // Given
            admins.createSuperAdmin();

            // When
            Optional<AccountReviews.Due> due = accountReviews.due();

            // Then
            assertThat(due).isEmpty();
        }

        @Test
        @DisplayName("지정한 날짜가 됐는데 그 뒤의 점검이 없으면 점검이 필요하다")
        void due_dateReachedWithoutReview_isDatePassed() {
            // Given
            admins.createSuperAdmin();
            clock.advance(Duration.ofDays(59));

            // When
            Optional<AccountReviews.Due> due = accountReviews.due();

            // Then
            assertThat(due)
                    .contains(new AccountReviews.Due(AccountReviewDueReason.DATE_PASSED, LocalDate.of(2026, 3, 1)));
        }

        @Test
        @DisplayName("지정한 날짜에 점검했으면 다음 날짜까지 점검이 필요하지 않다")
        void due_reviewedOnDate_isEmpty() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            clock.advance(Duration.ofDays(59));
            createKeepAllReview(admin);
            clock.advance(Duration.ofDays(30));

            // When
            Optional<AccountReviews.Due> due = accountReviews.due();

            // Then
            assertThat(due).isEmpty();
        }

        @Test
        @DisplayName("날짜를 정하지 않아도 마지막 점검 뒤 최대 간격(6개월)이 지나면 점검이 필요하다")
        void due_maxIntervalPassed_isMaxInterval() {
            // Given
            admins.createSuperAdmin();
            // 점검 날짜의 기본값은 설정 저장소가 yaml에서 읽는다. 날짜가 없는 yaml로 저장소를 따로 만든다
            Settings withoutDefaultDates = new Settings(jdbcClient, transactionManager, auditLog, contextProvider,
                    clock, List.of(ReviewSettingKeys::all), "ko", Duration.ZERO,
                    new Binder(new MapConfigurationPropertySource(Map.of("kasl.account-review.dates", ""))));
            AccountReviews withoutDates = new AccountReviews(repository, accounts, withoutDefaultDates, auditLog,
                    ReviewTestSupport.createSettings(List.of(), 1, false), clock);
            clock.advance(Duration.ofDays(182));

            // When
            Optional<AccountReviews.Due> due = withoutDates.due();

            // Then
            assertThat(due)
                    .contains(new AccountReviews.Due(AccountReviewDueReason.MAX_INTERVAL, LocalDate.of(2026, 7, 1)));
        }

        @Test
        @DisplayName("최고관리자가 저장한 날짜가 yaml의 기본 날짜보다 우선한다")
        void due_storedDates_overrideDefaults() {
            // Given
            admins.createSuperAdmin();
            settings.set(ReviewSettingKeys.ACCOUNT_REVIEW_DATES, List.of("02-01"), SettingChange.withoutReason());
            clock.advance(Duration.ofDays(31));

            // When
            Optional<AccountReviews.Due> due = accountReviews.due();

            // Then
            assertThat(due)
                    .contains(new AccountReviews.Due(AccountReviewDueReason.DATE_PASSED, LocalDate.of(2026, 2, 1)));
        }
    }

    @Nested
    @DisplayName("alerts 테스트")
    class AlertsTest {

        @Test
        @DisplayName("계정이 하나뿐이면 점검 날짜가 돼도 알리지 않는다")
        void alerts_singleAccount_isEmpty() {
            // Given
            admins.createSuperAdmin();
            clock.advance(Duration.ofDays(59));

            // When
            List<ReviewAlert> alerts = accountReviews.alerts();

            // Then
            assertThat(alerts).isEmpty();
        }

        @Test
        @DisplayName("계정이 둘 이상이고 점검 날짜가 됐으면 알린다")
        void alerts_twoAccountsAndDue_showsAlert() {
            // Given
            admins.createSuperAdmin();
            admins.createAdmin("test:VIEW");
            clock.advance(Duration.ofDays(59));

            // When
            List<ReviewAlert> alerts = accountReviews.alerts();

            // Then
            assertThat(alerts).extracting(ReviewAlert::reason)
                    .containsExactly("date-passed");
        }
    }

    @Nested
    @DisplayName("current 테스트")
    class CurrentTest {

        @Test
        @DisplayName("재인증하지 않으면 점검 화면의 계정 목록을 볼 수 없다")
        void current_withoutReauth_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(ReviewTestSupport.ACCOUNTS + "/current");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("중지되지 않은 모든 계정이 나오고 중지된 계정은 빠진다")
        void current_accounts_excludeDisabled() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            admins.createAdmin("test:VIEW");
            TestAdmin suspended = admins.createAdmin("test:VIEW");
            accounts.suspend(suspended.id(), "퇴직");

            // When
            JsonNode current = browser.json(browser.get(ReviewTestSupport.ACCOUNTS + "/current"));

            // Then
            assertThat(current.path("accounts")).hasSize(2);
        }
    }

    @Nested
    @DisplayName("save 테스트")
    class SaveTest {

        @Test
        @DisplayName("모든 계정을 유지로 저장하면 계정별 결정이 기록으로 남는다")
        void save_keepAll_storesItemPerAccount() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            TestAdmin other = admins.createAdmin("test:VIEW");

            // When
            save(browser, List.of(createDecision(browser.admin()
                    .id(), "KEEP", null, "최고관리자"), createDecision(other.id(), "KEEP", null, "홍보 담당 계속")));

            // Then
            assertThat(ReviewTestSupport.rowCount("account_review_item")).isEqualTo(2);
        }

        @Test
        @DisplayName("권한 변경 결정은 그 계정의 역할을 바로 바꾼다")
        void save_changeRole_appliesNewRole() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            TestAdmin other = admins.createAdmin("test:VIEW");
            AdminRole narrower = roles.create("점검 뒤 역할", null, Set.of(), "점검용");

            // When
            save(browser, List.of(createDecision(browser.admin()
                    .id(), "KEEP", null, "최고관리자"),
                    createDecision(other.id(), "CHANGE_ROLE", narrower.id(), "담당 업무 변경")));

            // Then
            assertThat(roleIdInDb(other.id())).isEqualTo(narrower.id());
        }

        @Test
        @DisplayName("중지 결정은 그 계정을 바로 중지한다")
        void save_suspend_disablesAccount() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            TestAdmin other = admins.createAdmin("test:VIEW");

            // When
            save(browser, List.of(createDecision(browser.admin()
                    .id(), "KEEP", null, "최고관리자"), createDecision(other.id(), "SUSPEND", null, "퇴직")));

            // Then
            assertThat(ReviewTestSupport.accountStatus(other.id())).isEqualTo("DISABLED");
        }

        @Test
        @DisplayName("결정이 빠진 계정이 있으면 저장하지 않는다")
        void save_missingDecision_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            admins.createAdmin("test:VIEW");

            // When
            MockHttpServletResponse response = save(browser, List.of(createDecision(browser.admin()
                    .id(), "KEEP", null, "최고관리자")));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("사유가 없는 결정은 유지여도 저장하지 않는다")
        void save_blankReason_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = save(browser, List.of(createDecision(browser.admin()
                    .id(), "KEEP", null, " ")));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("자기 자신을 중지하는 결정은 거부된다")
        void save_selfSuspend_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            admins.createSuperAdmin();
            long self = browser.admin()
                    .id();
            List<Map<String, @Nullable Object>> decisions = new ArrayList<>();
            accounts.list()
                    .forEach(account -> decisions.add(createDecision(account.id(), account.id() == self
                            ? "SUSPEND"
                            : "KEEP", null, "점검")));

            // When
            MockHttpServletResponse response = save(browser, decisions);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("결정 하나가 거부되면 앞서 적용한 중지도 되돌려진다")
        void save_oneDecisionRejected_rollsBackOthers() {
            // Given
            // 결정은 아이디 순으로 적용된다. 이름은 만들 때마다 달라지므로 순서를 지어내지 않고 목록에서 읽는다:
            // 맨 끝 계정에 거부될 결정(역할 없는 권한 변경)을 두고, 그보다 앞선 계정 하나를 중지한다.
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            admins.createSuperAdmin();
            admins.createAdmin("test:VIEW");
            admins.createAdmin("test:VIEW");
            long self = browser.admin()
                    .id();
            List<AdminAccount> ordered = accounts.list();
            long rejected = ordered.get(ordered.size() - 1)
                    .id();
            long suspended = ordered.stream()
                    .map(AdminAccount::id)
                    .filter(id -> id != self && id != rejected)
                    .findFirst()
                    .orElseThrow();
            List<Map<String, @Nullable Object>> decisions = new ArrayList<>();
            for (AdminAccount account : ordered) {
                String decision = account.id() == rejected
                        ? "CHANGE_ROLE"
                        : account.id() == suspended ? "SUSPEND" : "KEEP";
                decisions.add(createDecision(account.id(), decision, null, "점검"));
            }

            // When
            MockHttpServletResponse response = save(browser, decisions);

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), ReviewTestSupport.accountStatus(suspended)))
                    .containsExactly("400", "ACTIVE");
        }

        @Test
        @DisplayName("재인증하지 않으면 점검을 저장할 수 없다")
        void save_withoutReauth_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = save(browser, List.of(createDecision(browser.admin()
                    .id(), "KEEP", null, "최고관리자")));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("저장한 사실이 유지·변경·중지 건수와 함께 감사 로그에 남는다")
        void save_review_isAuditedWithCounts() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            TestAdmin other = admins.createAdmin("test:VIEW");

            // When
            save(browser, List.of(createDecision(browser.admin()
                    .id(), "KEEP", null, "최고관리자"), createDecision(other.id(), "SUSPEND", null, "퇴직")));

            // Then
            assertThat(ReviewTestSupport.auditDetail("review.account.save", "suspended")).isEqualTo("1");
        }
    }

    @Nested
    @DisplayName("changeSchedule 테스트")
    class ChangeScheduleTest {

        private MockHttpServletResponse change(AdminBrowser browser, List<String> dates) {
            return browser.putJson(SCHEDULE, ReviewTestSupport.json(ReviewTestSupport.body("dates", dates, "reason",
                    "분기마다 점검")));
        }

        @Test
        @DisplayName("저장한 값이 없으면 yaml의 기본 날짜를 쓴다")
        void schedule_withoutStoredValue_usesDefaults() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode schedule = browser.json(browser.get(SCHEDULE));

            // Then
            assertThat(schedule.toString()).contains("\"dates\":[\"03-01\",\"09-01\"]", "\"customized\":false",
                    "\"maxInterval\":\"P6M\"");
        }

        @Test
        @DisplayName("날짜를 바꾸면 그 날짜가 쓰인다")
        void changeSchedule_validDates_areUsed() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            JsonNode schedule = browser.json(change(browser, List.of("12-15", "06-15")));

            // Then
            assertThat(schedule.toString()).contains("\"dates\":[\"06-15\",\"12-15\"]", "\"customized\":true");
        }

        @Test
        @DisplayName("2월 29일은 점검 날짜로 쓸 수 없다")
        void changeSchedule_leapDay_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = change(browser, List.of("02-29"));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("달력에 없는 날짜는 거부한다")
        void changeSchedule_impossibleDate_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = change(browser, List.of("04-31"));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("재인증하지 않으면 날짜를 바꿀 수 없다")
        void changeSchedule_withoutReauth_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = change(browser, List.of("06-15"));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("날짜 변경은 설정 변경으로 감사 로그에 남는다")
        void changeSchedule_change_isAudited() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            change(browser, List.of("06-15"));

            // Then
            assertThat(ReviewTestSupport.auditCount("setting.change")).isEqualTo(1);
        }
    }
}
