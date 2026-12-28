package dev.isaacwell.kasl.review;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.KrIpListFixture;
import dev.isaacwell.kasl.access.internal.AccessAuditAction;
import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.access.internal.IpAccessRule;
import dev.isaacwell.kasl.access.internal.IpRuleDraft;
import dev.isaacwell.kasl.access.internal.IpRuleKind;
import dev.isaacwell.kasl.access.internal.IpRuleScope;
import dev.isaacwell.kasl.access.internal.KrIpRanges;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.PersonalDataAuditAction;
import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.auth.internal.AuthAuditAction;
import dev.isaacwell.kasl.review.ReviewViews.AccessReviewSummary;
import dev.isaacwell.kasl.review.internal.AccessAnomalyQueries;
import dev.isaacwell.kasl.review.internal.AccessReviews;
import dev.isaacwell.kasl.review.internal.ReviewRecordKind;
import dev.isaacwell.kasl.review.internal.ReviewRecordRepository;
import dev.isaacwell.kasl.review.internal.WorkHours;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 접속기록 점검: 이상 징후 집계(근무 시간 외, 반복 실패, 대량 조회, 새 IP, 해외 IP, 내려받기), 점검 저장과 감사 기록, 알림 시작일.
 *
 * <p>
 * 테스트 시계의 처음은 2026-01-01 09:00(한국 시간, 목요일)이다. 감사 기록은 만든 뒤 아래의 시각으로 옮겨 기간 안에 넣는다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class AccessReviewsTest {

    /** 2025-12-27 토요일 12:00(한국 시간): 주말. */
    private static final Instant SATURDAY_NOON = Instant.parse("2025-12-27T03:00:00Z");

    /** 2025-12-29 월요일 11:00(한국 시간): 근무 시간. */
    private static final Instant MONDAY_MORNING = Instant.parse("2025-12-29T02:00:00Z");

    /** 2025-12-29 월요일 18:00(한국 시간): 근무 시간이 끝난 시각. */
    private static final Instant MONDAY_EVENING = Instant.parse("2025-12-29T09:00:00Z");

    private static final String PERIOD = "?from=2025-12-01T00:00:00Z&to=2026-01-01T00:00:00Z";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private AccessReviews accessReviews;

    @Autowired
    private ReviewRecordRepository repository;

    @Autowired
    private AccessAnomalyQueries queries;

    @Autowired
    private AdminAccounts accounts;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private Settings settings;

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private KrIpRanges krIpRanges;

    @Autowired
    private WorkHours workHours;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        ReviewTestSupport.cleanUp(settings, ipAccess, clock);
    }

    @AfterEach
    void unloadKrList() {
        KrIpListFixture.unload(krIpRanges, ipAccess);
    }

    private static JsonNode summary(AdminBrowser browser) {
        MockHttpServletResponse response = browser.get(ReviewTestSupport.ACCESS + "/summary" + PERIOD);
        assertThat(response.getStatus()).as("점검 화면 응답")
                .isEqualTo(200);
        return browser.json(response);
    }

    private void createFailures(long adminId, int count, String ip) {
        for (int i = 0; i < count; i++) {
            ReviewTestSupport.createAudit(auditLog, AuthAuditAction.LOGIN_FAILURE, adminId, null,
                    Map.of("reason", "signature"));
        }
        ReviewTestSupport.setAuditIp(AuthAuditAction.LOGIN_FAILURE.code(), ip);
        ReviewTestSupport.moveAudit(AuthAuditAction.LOGIN_FAILURE.code(), MONDAY_MORNING);
    }

    private void createListViews(long adminId, int requests, int subjectsPerRequest) {
        String refs = IntStream.rangeClosed(1, subjectsPerRequest)
                .mapToObj(number -> "member:" + number)
                .collect(Collectors.joining(","));
        for (int i = 0; i < requests; i++) {
            ReviewTestSupport.createAudit(auditLog, PersonalDataAuditAction.LIST, adminId, refs, Map.of());
        }
        ReviewTestSupport.moveAudit(PersonalDataAuditAction.LIST.code(), MONDAY_MORNING);
    }

    @Nested
    @DisplayName("summary 테스트")
    class SummaryTest {

        @Test
        @DisplayName("최고관리자가 아니면 점검 화면을 볼 수 없다")
        void summary_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get(ReviewTestSupport.ACCESS + "/summary");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("주말의 로그인은 근무 시간 외 로그인으로 센다")
        void summary_weekendLogin_countsOffHoursLogin() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            ReviewTestSupport.moveAudit(AuthAuditAction.LOGIN.code(), SATURDAY_NOON);

            // When
            JsonNode summary = summary(browser);

            // Then
            assertThat(ReviewTestSupport.anomalyCount(summary, AccessAnomalyKind.OFF_HOURS_LOGIN)).isEqualTo(1);
        }

        @Test
        @DisplayName("평일 근무 시간의 로그인은 근무 시간 외 로그인이 아니다")
        void summary_workHoursLogin_isNotOffHours() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            ReviewTestSupport.moveAudit(AuthAuditAction.LOGIN.code(), MONDAY_MORNING);

            // When
            JsonNode summary = summary(browser);

            // Then
            assertThat(ReviewTestSupport.anomalyCount(summary, AccessAnomalyKind.OFF_HOURS_LOGIN)).isZero();
        }

        @Test
        @DisplayName("근무 시간이 끝나는 시각(18시)의 로그인은 근무 시간 외다")
        void summary_loginAtWorkEnd_countsOffHoursLogin() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            ReviewTestSupport.moveAudit(AuthAuditAction.LOGIN.code(), MONDAY_EVENING);

            // When
            JsonNode summary = summary(browser);

            // Then
            assertThat(ReviewTestSupport.anomalyCount(summary, AccessAnomalyKind.OFF_HOURS_LOGIN)).isEqualTo(1);
        }

        @Test
        @DisplayName("근무 시간 밖의 개인정보 열람은 근무 시간 외 개인정보 열람·내려받기로 센다")
        void summary_eveningPersonalDataView_countsOffHoursPersonalData() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            ReviewTestSupport.createAudit(auditLog, PersonalDataAuditAction.VIEW, browser.admin()
                    .id(), "member:1", Map.of());
            ReviewTestSupport.moveAudit(PersonalDataAuditAction.VIEW.code(), MONDAY_EVENING);

            // When
            JsonNode summary = summary(browser);

            // Then
            assertThat(ReviewTestSupport.anomalyCount(summary, AccessAnomalyKind.OFF_HOURS_PERSONAL_DATA)).isEqualTo(
                    1);
        }

        @Test
        @DisplayName("근무 시간의 개인정보 열람은 근무 시간 외 개인정보 열람·내려받기가 아니다")
        void summary_morningPersonalDataView_isNotOffHours() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            ReviewTestSupport.createAudit(auditLog, PersonalDataAuditAction.VIEW, browser.admin()
                    .id(), "member:1", Map.of());
            ReviewTestSupport.moveAudit(PersonalDataAuditAction.VIEW.code(), MONDAY_MORNING);

            // When
            JsonNode summary = summary(browser);

            // Then
            assertThat(ReviewTestSupport.anomalyCount(summary, AccessAnomalyKind.OFF_HOURS_PERSONAL_DATA)).isZero();
        }

        @Test
        @DisplayName("같은 IP에서 하루에 인증 실패가 5번이면 반복 실패 한 건이다")
        void summary_fiveFailuresFromOneIp_countsRepeatedFailure() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            createFailures(browser.admin()
                    .id(), 5, "203.0.113.9");

            // When
            JsonNode summary = summary(browser);

            // Then
            assertThat(ReviewTestSupport.anomalyCount(summary, AccessAnomalyKind.REPEATED_FAILURE)).isEqualTo(1);
        }

        @Test
        @DisplayName("인증 실패가 기준(5번)보다 적으면 반복 실패가 아니다")
        void summary_fourFailures_isNotRepeatedFailure() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            createFailures(browser.admin()
                    .id(), 4, "203.0.113.9");

            // When
            JsonNode summary = summary(browser);

            // Then
            assertThat(ReviewTestSupport.anomalyCount(summary, AccessAnomalyKind.REPEATED_FAILURE)).isZero();
        }

        @Test
        @DisplayName("반복 실패 목록에는 날짜(한국 시간), IP, 실패 수가 나온다")
        void summary_repeatedFailure_listsDateIpAndCount() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            createFailures(browser.admin()
                    .id(), 6, "203.0.113.9");

            // When
            JsonNode summary = summary(browser);

            // Then
            assertThat(summary.path("repeatedFailures")
                    .toString()).isEqualTo("[{\"date\":\"2025-12-29\",\"ip\":\"203.0.113.9\",\"failures\":6}]");
        }

        @Test
        @DisplayName("한 관리자가 하루에 열람한 정보주체가 300명이면 대량 조회 한 건이다")
        void summary_threeHundredSubjectsInADay_countsBulkView() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            createListViews(browser.admin()
                    .id(), 3, 100);

            // When
            JsonNode summary = summary(browser);

            // Then
            assertThat(ReviewTestSupport.anomalyCount(summary, AccessAnomalyKind.BULK_VIEW)).isEqualTo(1);
        }

        @Test
        @DisplayName("열람한 정보주체가 기준(300명)보다 적으면 대량 조회가 아니다")
        void summary_fewerSubjects_isNotBulkView() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            createListViews(browser.admin()
                    .id(), 2, 100);

            // When
            JsonNode summary = summary(browser);

            // Then
            assertThat(ReviewTestSupport.anomalyCount(summary, AccessAnomalyKind.BULK_VIEW)).isZero();
        }

        @Test
        @DisplayName("기간 안에 차단 규칙에 막힌 접속이 건수와 함께 IP, 영역, 이유, 규칙 id로 나온다")
        void summary_blockedAccess_isListedWithCount() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            IpAccessRule rule = ipAccess.addRule(
                    new IpRuleDraft(IpRuleKind.BLOCK, "198.51.100.77", IpRuleScope.SITE, null), "시험", null);
            admins.newBrowser()
                    .remoteAddress("198.51.100.77")
                    .get("/api/public/csrf-token");
            // 감사 기록의 시각은 DB의 시각이라 테스트용 시계를 따르지 않는다. 점검 기간 안으로 옮긴다.
            ReviewTestSupport.moveAudit(AccessAuditAction.BLOCKED.code(), MONDAY_MORNING);

            // When
            JsonNode summary = summary(browser);

            // Then
            JsonNode blocked = summary.path("blockedAccesses")
                    .path(0);
            assertThat(List.of(summary.path("blockedAccessCount")
                    .asString(),
                    blocked.path("ip")
                            .asString(),
                    blocked.path("adminArea")
                            .asString(),
                    blocked.path("verdict")
                            .asString(),
                    blocked.path("ruleId")
                            .asString()))
                    .containsExactly("1", "198.51.100.77", "false", "BLOCKED", Long.toString(rule.id()));
        }

        @Test
        @DisplayName("다른 IP로 로그인한 적 있는 계정이 처음 보는 IP에서 로그인하면 새 IP 한 건이다")
        void summary_loginFromSecondIp_countsNewIp() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            admins.newBrowser()
                    .remoteAddress("203.0.113.10")
                    .login(admin);
            clock.advance(Duration.ofHours(1));
            AdminBrowser browser = admins.newBrowser()
                    .remoteAddress("203.0.113.11");
            browser.login(admin);
            clock.advance(Duration.ofMinutes(1));

            // When
            JsonNode summary = browser.json(browser.get(ReviewTestSupport.ACCESS
                    + "/summary?from=2025-12-31T15:00:00Z"));

            // Then
            assertThat(ReviewTestSupport.anomalyCount(summary, AccessAnomalyKind.NEW_IP)).isEqualTo(1);
        }

        @Test
        @DisplayName("계정의 첫 로그인 IP는 새 IP로 세지 않는다")
        void summary_firstLoginIp_isNotNewIp() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser browser = admins.newBrowser()
                    .remoteAddress("203.0.113.10");
            browser.login(admin);

            // When
            JsonNode summary = browser.json(browser.get(ReviewTestSupport.ACCESS
                    + "/summary?from=2025-12-31T15:00:00Z"));

            // Then
            assertThat(ReviewTestSupport.anomalyCount(summary, AccessAnomalyKind.NEW_IP)).isZero();
        }

        @Test
        @DisplayName("국내 IP 목록에 없는 공인 주소의 로그인은 해외 IP로 센다")
        void summary_loginOutsideKrList_countsForeignIp() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            admins.newBrowser()
                    .remoteAddress("203.0.113.50")
                    .login(admin);
            admins.newBrowser()
                    .remoteAddress("198.51.100.7")
                    .login(admin);
            ReviewTestSupport.moveAudit(AuthAuditAction.LOGIN.code(), MONDAY_MORNING);
            KrIpListFixture.load(krIpRanges);

            // When
            AccessReviewSummary summary = accessReviews.summary(Instant.parse("2025-12-01T00:00:00Z"),
                    Instant.parse("2026-01-01T00:00:00Z"));

            // Then
            assertThat(summary.foreignIps()).extracting(ReviewViews.IpLoginStat::ip)
                    .containsExactly("203.0.113.50");
        }

        @Test
        @DisplayName("로그인한 IP가 2,000개를 넘어도 해외 IP를 빠뜨리지 않고 센다")
        void summary_manyIps_countsEveryForeignIp() {
            // Given
            ReviewTestSupport.db()
                    .sql("""
                            INSERT INTO kasl_audit.audit_log (occurred_at, actor_type, channel, action, ip)
                            SELECT CAST(:at AS timestamptz) - n * interval '1 second', 'ADMIN', 'UI', :login,
                                   CAST('203.0.0.0' AS inet) + n
                              FROM generate_series(1, 2500) AS n
                            """)
                    .param("at", MONDAY_MORNING.toString())
                    .param("login", AuthAuditAction.LOGIN.code())
                    .update();
            KrIpListFixture.load(krIpRanges);

            // When
            AccessReviewSummary summary = accessReviews.summary(Instant.parse("2025-12-01T00:00:00Z"),
                    Instant.parse("2026-01-01T00:00:00Z"));

            // Then
            assertThat(summary.anomalies()).filteredOn(count -> count.kind() == AccessAnomalyKind.FOREIGN_IP)
                    .extracting(ReviewViews.AnomalyCount::count)
                    .containsExactly(2500L);
        }

        @Test
        @DisplayName("국내 IP 목록이 없으면 해외 IP를 판정하지 않았다고 알린다")
        void summary_withoutKrList_reportsForeignIpNotChecked() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode summary = summary(browser);

            // Then
            assertThat(summary.path("foreignIpChecked")
                    .asBoolean()).isFalse();
        }

        @Test
        @DisplayName("IP별 로그인 현황에 IP마다 로그인 수가 나온다")
        void summary_logins_areGroupedByIp() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            admins.newBrowser()
                    .remoteAddress("203.0.113.50")
                    .login(admin);
            AdminBrowser browser = admins.newBrowser()
                    .remoteAddress("203.0.113.50");
            browser.login(admin);
            ReviewTestSupport.moveAudit(AuthAuditAction.LOGIN.code(), MONDAY_MORNING);

            // When
            JsonNode summary = summary(browser);

            // Then
            assertThat(summary.path("loginsByIp")
                    .path(0)
                    .toString()).contains("\"ip\":\"203.0.113.50\"", "\"logins\":2", "\"accounts\":1");
        }

        @Test
        @DisplayName("개인정보 내려받기는 사유와 함께 내려받기 현황에 나온다")
        void summary_personalDataExport_isListedWithReason() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            ReviewTestSupport.createAudit(auditLog, PersonalDataAuditAction.EXPORT, browser.admin()
                    .id(), "member:1,member:2", Map.of("reason", "총회 명부 인쇄"));
            ReviewTestSupport.moveAudit(PersonalDataAuditAction.EXPORT.code(), MONDAY_MORNING);

            // When
            JsonNode summary = summary(browser);

            // Then
            assertThat(summary.path("exports")
                    .path(0)
                    .toString()).contains("\"reason\":\"총회 명부 인쇄\"", "\"subjects\":2");
        }

        @Test
        @DisplayName("점검 화면을 조회한 사실이 감사 로그에 남는다")
        void summary_view_isAudited() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            summary(browser);

            // Then
            assertThat(ReviewTestSupport.auditCount("review.access.view")).isEqualTo(1);
        }

        @Test
        @DisplayName("기간을 주지 않으면 지난 점검의 끝부터 본다")
        void summary_withoutPeriod_startsAtPreviousReviewEnd() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            ReviewTestSupport.saveAccessReview(browser, "이상 없음");
            clock.advance(Duration.ofDays(1));
            AdminBrowser nextDay = admins.login(browser.admin());

            // When
            JsonNode summary = nextDay.json(nextDay.get(ReviewTestSupport.ACCESS + "/summary"));

            // Then
            assertThat(summary.path("from")
                    .asString()).isEqualTo("2026-01-01T00:00:00Z");
        }

        @Test
        @DisplayName("기간의 끝이 지금보다 뒤면 거부한다")
        void summary_futureEnd_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(ReviewTestSupport.ACCESS
                    + "/summary?to=2026-02-01T00:00:00Z");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }
    }

    @Nested
    @DisplayName("save 테스트")
    class SaveTest {

        @Test
        @DisplayName("점검을 저장하면 201과 함께 점검자와 의견이 든 기록이 온다")
        void save_validRequest_returnsCreatedRecord() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = ReviewTestSupport.saveAccessReview(browser, "이상 없음");

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
        }

        @Test
        @DisplayName("이상 징후 건수는 서버가 점검 기간으로 다시 계산해 저장한다")
        void save_anomalies_areRecomputedByServer() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            ReviewTestSupport.moveAudit(AuthAuditAction.LOGIN.code(), SATURDAY_NOON);

            // When
            JsonNode saved = browser.json(ReviewTestSupport.saveAccessReview(browser, "주말 로그인은 본인 확인함"));

            // Then
            assertThat(ReviewTestSupport.anomalyCount(saved, AccessAnomalyKind.OFF_HOURS_LOGIN)).isEqualTo(1);
        }

        @Test
        @DisplayName("점검 기간의 계정 중지는 조치 건수로 함께 남는다")
        void save_suspensionInPeriod_isCountedAsAction() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            TestAdmin other = admins.createAdmin("test:VIEW");
            accounts.suspend(other.id(), "퇴직");
            ReviewTestSupport.moveAudit(AuthAuditAction.ACCOUNT_SUSPEND.code(), MONDAY_MORNING);

            // When
            JsonNode saved = browser.json(ReviewTestSupport.saveAccessReview(browser, "퇴직자 계정 중지"));

            // Then
            assertThat(saved.path("actions")
                    .toString()).isEqualTo("{\"ipBlocks\":0,\"roleChanges\":0,\"suspensions\":1}");
        }

        @Test
        @DisplayName("저장한 사실이 감사 로그에 남는다")
        void save_review_isAudited() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            ReviewTestSupport.saveAccessReview(browser, "이상 없음");

            // Then
            assertThat(ReviewTestSupport.auditCount("review.access.save")).isEqualTo(1);
        }

        @Test
        @DisplayName("의견이 비어 있으면 저장하지 않는다")
        void save_blankOpinion_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = ReviewTestSupport.saveAccessReview(browser, " ");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("최고관리자가 아니면 점검을 저장할 수 없다")
        void save_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = ReviewTestSupport.saveAccessReview(browser, "이상 없음");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("같은 달에 여러 번 점검해도 모두 기록으로 남는다")
        void save_twiceInAMonth_keepsBothRecords() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            ReviewTestSupport.saveAccessReview(browser, "첫 점검");
            clock.advance(Duration.ofMinutes(5));

            // When
            ReviewTestSupport.saveAccessReview(browser, "둘째 점검");

            // Then
            assertThat(ReviewTestSupport.rowCount("access_review")).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("점검 기록은 최근 것부터 나온다")
        void list_records_areNewestFirst() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            ReviewTestSupport.saveAccessReview(browser, "첫 점검");
            clock.advance(Duration.ofMinutes(5));
            ReviewTestSupport.saveAccessReview(browser, "둘째 점검");

            // When
            JsonNode page = browser.json(browser.get(ReviewTestSupport.ACCESS));

            // Then
            assertThat(page.path("items")
                    .path(0)
                    .path("opinion")
                    .asString()).isEqualTo("둘째 점검");
        }
    }

    @Nested
    @DisplayName("alerts 테스트")
    class AlertsTest {

        private AccessReviews createWithAlertDay(int day) {
            return new AccessReviews(repository, queries, ipAccess, krIpRanges, auditLog,
                    ReviewTestSupport.createSettings(List.of(), day, false), workHours, ReviewRecordKind.ACCESS_REVIEW
                            .floor(),
                    clock);
        }

        /** 한국 시간 그날 10시로 시계를 옮긴다. */
        private void moveTo(String date) {
            clock.set(Instant.parse(date + "T01:00:00Z"));
        }

        /** 2026년 12월 25일에 첫 관리자를 만든 사이트의 최고관리자. */
        private TestAdmin createSiteStartedInDecember() {
            moveTo("2026-12-25");
            return admins.createSuperAdmin();
        }

        private List<String> alertKeys(AccessReviews reviews) {
            return reviews.alerts()
                    .stream()
                    .map(alert -> alert.reason() + " " + alert.messageArguments() + " " + alert.dueOn())
                    .toList();
        }

        private JsonNode defaultSummary(AdminBrowser browser) {
            return browser.json(browser.get(ReviewTestSupport.ACCESS + "/summary"));
        }

        @Test
        @DisplayName("사이트를 시작한 달에는 끝난 달이 없으므로 알리지 않는다")
        void alerts_monthSiteStarted_isEmpty() {
            // Given
            createSiteStartedInDecember();
            moveTo("2026-12-31");

            // When
            List<String> alerts = alertKeys(accessReviews);

            // Then
            assertThat(alerts).isEmpty();
        }

        @Test
        @DisplayName("다음 달 1일이 되면 시작한 달의 접속기록을 그달 말일까지 점검하라고 알린다")
        void alerts_firstDayOfNextMonth_asksPreviousMonth() {
            // Given
            createSiteStartedInDecember();
            clock.set(Instant.parse("2026-12-31T15:00:00Z"));

            // When
            List<String> alerts = alertKeys(accessReviews);

            // Then
            assertThat(alerts).containsExactly("month-unreviewed [2026, 12, 2026, 12] 2027-01-31");
        }

        @Test
        @DisplayName("알림 시작일 전에는 알리지 않는다")
        void alerts_beforeAlertDay_isEmpty() {
            // Given
            createSiteStartedInDecember();
            moveTo("2027-01-09");

            // When
            List<String> alerts = alertKeys(createWithAlertDay(10));

            // Then
            assertThat(alerts).isEmpty();
        }

        @Test
        @DisplayName("첫 점검의 기본 기간은 첫 관리자 계정을 만든 때부터 지난달 말일 끝까지다")
        void summary_firstReview_coversFromSiteStart() {
            // Given
            TestAdmin admin = createSiteStartedInDecember();
            moveTo("2027-01-05");
            AdminBrowser browser = admins.login(admin);

            // When
            JsonNode summary = defaultSummary(browser);

            // Then
            assertThat(List.of(summary.path("from")
                    .asString(),
                    summary.path("to")
                            .asString()))
                    .containsExactly("2026-12-25T01:00:00Z", "2026-12-31T15:00:00Z");
        }

        @Test
        @DisplayName("끝난 달을 점검하면 알림이 사라지고, 다음 달에 그 뒤의 한 달을 알린다")
        void alerts_afterReview_returnsNextMonth() {
            // Given
            TestAdmin admin = createSiteStartedInDecember();
            moveTo("2027-01-05");
            ReviewTestSupport.saveAccessReview(admins.login(admin), "이상 없음");
            List<String> january = alertKeys(accessReviews);
            moveTo("2027-02-01");

            // When
            List<String> february = alertKeys(accessReviews);

            // Then
            assertThat(List.of(january, february)).containsExactly(List.of(), List.of(
                    "month-unreviewed [2027, 1, 2027, 1] 2027-02-28"));
        }

        @Test
        @DisplayName("지난달까지 점검한 뒤의 기본 기간은 지금까지라 직접 더 점검할 수 있다")
        void summary_lastMonthReviewed_endsNow() {
            // Given
            TestAdmin admin = createSiteStartedInDecember();
            moveTo("2027-01-05");
            AdminBrowser browser = admins.login(admin);
            ReviewTestSupport.saveAccessReview(browser, "이상 없음");

            // When
            JsonNode summary = defaultSummary(browser);

            // Then
            assertThat(List.of(summary.path("from")
                    .asString(),
                    summary.path("to")
                            .asString()))
                    .containsExactly("2026-12-31T15:00:00Z", "2027-01-05T01:00:00Z");
        }

        @Test
        @DisplayName("달의 중간까지만 점검했으면 다음 달에 그달을 다시 알린다")
        void alerts_partlyReviewedMonth_asksAgain() {
            // Given
            TestAdmin admin = createSiteStartedInDecember();
            moveTo("2027-01-12");
            AdminBrowser browser = admins.login(admin);
            browser.postJson(ReviewTestSupport.ACCESS, ReviewTestSupport.json(ReviewTestSupport.body("opinion", "이상 없음",
                    "serverAccessChecked", true, "to", "2027-01-10T15:00:00Z")));
            moveTo("2027-02-01");

            // When
            List<String> alerts = alertKeys(accessReviews);

            // Then
            assertThat(alerts).containsExactly("month-unreviewed [2027, 1, 2027, 1] 2027-02-28");
        }

        @Test
        @DisplayName("여러 달을 거르면 알림이 첫 달과 마지막 달을 적고, 기본 기간에 모두 들어온다")
        void alerts_skippedMonths_areCoveredAtOnce() {
            // Given
            TestAdmin admin = createSiteStartedInDecember();
            moveTo("2027-02-03");
            AdminBrowser browser = admins.login(admin);

            // When
            JsonNode summary = defaultSummary(browser);

            // Then
            assertThat(List.of(alertKeys(accessReviews)
                    .getFirst(),
                    summary.path("from")
                            .asString(),
                    summary.path("to")
                            .asString()))
                    .containsExactly("months-unreviewed [2026, 12, 2027, 1] 2027-02-28",
                            "2026-12-25T01:00:00Z", "2027-01-31T15:00:00Z");
        }

        /** 그 기간의 접속기록만 점검한다. */
        private void saveReview(AdminBrowser browser, String from, String to) {
            MockHttpServletResponse saved = browser.postJson(ReviewTestSupport.ACCESS, ReviewTestSupport.json(
                    ReviewTestSupport.body("opinion", "이상 없음", "serverAccessChecked", true, "from", from, "to", to)));
            assertThat(saved.getStatus()).as("점검 저장")
                    .isEqualTo(201);
        }

        private static List<String> unreviewedMonths(JsonNode summary) {
            return summary.path("unreviewedMonths")
                    .valueStream()
                    .map(JsonNode::asString)
                    .toList();
        }

        @Test
        @DisplayName("건너뛴 달보다 뒤의 달을 먼저 점검해도 건너뛴 달은 점검하지 않은 것으로 남고, 그 달을 점검하면 사라진다")
        void alerts_laterMonthReviewedFirst_keepsSkippedMonth() {
            // Given
            moveTo("2026-10-05");
            TestAdmin admin = admins.createSuperAdmin();
            moveTo("2026-11-03");
            ReviewTestSupport.saveAccessReview(admins.login(admin), "이상 없음");
            moveTo("2027-01-05");
            AdminBrowser browser = admins.login(admin);
            saveReview(browser, "2026-11-30T15:00:00Z", "2026-12-31T15:00:00Z");

            // When
            List<String> skipped = alertKeys(accessReviews);
            JsonNode summary = defaultSummary(browser);
            saveReview(browser, "2026-10-31T15:00:00Z", "2026-11-30T15:00:00Z");
            List<String> filled = alertKeys(accessReviews);

            // Then
            assertThat(List.of(skipped, unreviewedMonths(summary), summary.path("from")
                    .asString(), filled, unreviewedMonths(defaultSummary(browser)))).containsExactly(List.of(
                            "month-unreviewed [2026, 11, 2026, 11] 2027-01-31"), List.of("2026-11"),
                            "2026-10-31T15:00:00Z", List.of(), List.of());
        }

        @Test
        @DisplayName("점검하지 않은 달 사이에 점검한 달이 있으면 알림이 달의 수를 적는다")
        void alerts_reviewedMonthBetween_countsMonths() {
            // Given
            moveTo("2026-10-05");
            TestAdmin admin = admins.createSuperAdmin();
            moveTo("2027-01-05");
            saveReview(admins.login(admin), "2026-10-31T15:00:00Z", "2026-11-30T15:00:00Z");

            // When
            List<String> alerts = alertKeys(accessReviews);

            // Then
            assertThat(alerts).containsExactly("some-months-unreviewed [2026, 10, 2026, 12, 2] 2027-01-31");
        }

        @Test
        @DisplayName("점검 기록의 보관 기간보다 앞의 달은 점검 기록이 파기되어 알 수 없으므로 점검하지 않은 달로 세지 않는다")
        void alerts_beforeRecordRetention_isNotCounted() {
            // Given
            moveTo("2026-10-05");
            TestAdmin admin = admins.createSuperAdmin();
            moveTo("2028-06-05");
            saveReview(admins.login(admin), "2027-05-31T15:00:00Z", "2028-05-31T15:00:00Z");

            // When
            List<String> alerts = alertKeys(createWithAlertDay(1));

            // Then
            assertThat(alerts).isEmpty();
        }

        @Test
        @DisplayName("끝 날짜로 오늘의 끝을 주면 지금까지로 센다")
        void summary_endOfToday_endsNow() {
            // Given
            TestAdmin admin = createSiteStartedInDecember();
            moveTo("2027-01-05");
            AdminBrowser browser = admins.login(admin);

            // When
            JsonNode summary = browser.json(browser.get(ReviewTestSupport.ACCESS + "/summary?to=2027-01-05T15:00:00Z"));

            // Then
            assertThat(summary.path("to")
                    .asString()).isEqualTo("2027-01-05T01:00:00Z");
        }
    }
}
