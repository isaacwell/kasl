package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.GuestPosts;
import dev.isaacwell.kasl.moderation.internal.ReportDeadlineAlerts;
import dev.isaacwell.kasl.moderation.internal.ReportDeadlineAlerts.NoticeDue;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 사전조치의무사업자(질문 7이 "예")의 사이트에서 정식 신고의 처리 결과 통지 기한은 한 차례만 연장한다 (유통방지 고시 제5조 ③). 두 번째 연장은 409로 거부하고, 처리와 결과 통지는 그대로 할 수
 * 있으며, 연장한 기한이 지나면 기한이 지난 신고로 센다. "아니요"인 사이트의 두 번째 연장은 {@code MemberReportFormalTest}가 본다. 기한을 넘긴 신고의 표시(응답의
 * {@code overdue}·{@code overdueDays})와 목록 필터({@code overdue=true})도 여기서 본다. 넘겼는지는 질문 7과 상관없이 같고, 화면이 "법정 기한"으로 적을지는
 * {@code extensionLimited}로 정한다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class,
        ModerationGuestReportTest.Targets.class}, properties = {"kasl.legal.telecom-business=yes",
                "kasl.legal.preventive-measure-operator=yes"})
class ModerationPreventiveNoticeExtensionTest {

    private static final String REPORT = ReportLookup.PUBLIC_PATH;

    private static final String FORMAL = "/api/public/reports/formal";

    private static final String ADMIN = "/api/admin/reports";

    /** 정식 신고서에 넣는 지어낸 이름과 번호(실제 사람의 것이 아니다). */
    private static final String FORMAL_NAME = "시험신고인차카타파";

    private static final String FORMAL_PHONE = "010-0000-7614";

    private static final String FORMAL_EMAIL = "reporter-0203@example.com";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @Autowired
    private ReportDeadlineAlerts alerts;

    @Autowired
    private GuestPosts posts;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        posts.reset();
        clock.reset();
        LogLeakMarkers.register(FORMAL_NAME, "01000007614");
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private static long lastReportId() {
        return superuser().sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    private static String contactColumn(String column) {
        return superuser()
                .sql("SELECT coalesce(string_agg(" + column + "::text, ','), 'none') FROM kasl.report_contact")
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .single();
    }

    private static int extensionAudits() {
        return superuser().sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'report.notice-extend'")
                .query(Integer.class)
                .single();
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE");
    }

    /** 새 글 하나를 불법촬영물로 신고하고 정식 신고서를 이어서 낸다. 신고의 id를 돌려준다. */
    private long formalReport(String ip) {
        long id = posts.create();
        AdminBrowser visitor = admins.newBrowser()
                .remoteAddress(ip);
        MockHttpServletResponse reported = visitor.postJson(REPORT, "{\"targetType\":\"" + GuestPosts.TYPE
                + "\",\"targetId\":" + id
                + ",\"reason\":\"ILLEGAL_FILMING\",\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]}");
        assertThat(reported.getStatus()).as("신고 응답")
                .isEqualTo(201);
        String token = visitor.json(reported)
                .get("formalToken")
                .asString();
        MockHttpServletResponse response = admins.newBrowser()
                .remoteAddress(ip)
                .postJson(FORMAL, "{\"token\":\"" + token + "\",\"name\":\"" + FORMAL_NAME + "\",\"phone\":\""
                        + FORMAL_PHONE + "\",\"email\":\"" + FORMAL_EMAIL + "\",\"consent\":true}");
        assertThat(response.getStatus()).as("정식 신고 응답")
                .isEqualTo(201);
        return lastReportId();
    }

    private static long version(AdminBrowser admin, long reportId) {
        return admin.json(admin.get(ADMIN + "/" + reportId))
                .get("version")
                .asLong();
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), ZoneId.of("Asia/Seoul"));
    }

    private static MockHttpServletResponse extend(AdminBrowser admin, long reportId, LocalDate until) {
        return admin.postJson(ADMIN + "/" + reportId + "/notice-extension", "{\"until\":\"" + until
                + "\",\"reason\":\"심의 회신을 기다림\",\"version\":" + version(admin, reportId) + "}");
    }

    @Nested
    @DisplayName("extendNotice 테스트")
    class ExtendNoticeTest {

        @Test
        @DisplayName("사전조치의무사업자의 사이트는 첫 연장을 받고 응답에 연장 횟수가 제한된다고 알린다")
        void extendNotice_firstOnPreventiveSite_isAllowedAndMarkedLimited() {
            // Given
            long reportId = formalReport("203.0.113.61");
            AdminBrowser admin = reportAdmin();

            // When
            MockHttpServletResponse response = extend(admin, reportId, today().plusDays(30));

            // Then
            JsonNode notice = admin.json(response)
                    .get("notice");
            assertThat(response.getStatus() + " " + notice.get("extensionLimited")
                    .asBoolean() + " " + extensionAudits()).isEqualTo("200 true 1");
        }

        @Test
        @DisplayName("사전조치의무사업자의 사이트는 두 번째 연장을 409 report-notice-extension-limit으로 거부하고 기한과 감사 기록을 바꾸지 않는다")
        void extendNotice_secondOnPreventiveSite_isRejected() {
            // Given
            long reportId = formalReport("203.0.113.62");
            AdminBrowser admin = reportAdmin();
            LocalDate first = today().plusDays(30);
            extend(admin, reportId, first);
            outbox.deliverPending();
            mails.clear();

            // When
            MockHttpServletResponse response = extend(admin, reportId, today().plusDays(45));
            outbox.deliverPending();

            // Then
            assertThat(response.getStatus() + " " + admin.json(response)
                    .get("code")
                    .asString() + " " + contactColumn("notice_extended_until") + " " + extensionAudits() + " "
                    + mails.to(FORMAL_EMAIL)
                            .size())
                    .isEqualTo("409 report-notice-extension-limit " + first + " 1 0");
        }

        @Test
        @DisplayName("거부 응답의 문구는 고시가 허용하는 한 차례를 이미 썼다는 까닭을 알린다")
        void extendNotice_secondOnPreventiveSite_explainsReason() {
            // Given
            long reportId = formalReport("203.0.113.63");
            AdminBrowser admin = reportAdmin();
            extend(admin, reportId, today().plusDays(30));

            // When
            MockHttpServletResponse response = extend(admin, reportId, today().plusDays(45));

            // Then
            assertThat(admin.json(response)
                    .get("detail")
                    .asString()).contains("한 차례만 연장할 수 있습니다", "제5조 ③");
        }
    }

    @Nested
    @DisplayName("handle 테스트")
    class HandleTest {

        @Test
        @DisplayName("두 번째 연장이 거부돼도 처리할 수 있고 신고인에게 결과를 알린다")
        void handle_afterRejectedExtension_notifiesResult() {
            // Given
            long reportId = formalReport("203.0.113.64");
            AdminBrowser admin = reportAdmin();
            extend(admin, reportId, today().plusDays(30));
            extend(admin, reportId, today().plusDays(45));

            // When
            int status = admin.postJson(ADMIN + "/" + reportId + "/handle", "{\"action\":\"REMOVE\","
                    + "\"note\":\"시험 처리\",\"version\":" + version(admin, reportId) + "}")
                    .getStatus();

            // Then
            assertThat(status + " " + contactColumn("result_notified_at IS NOT NULL")).isEqualTo("200 true");
        }
    }

    @Nested
    @DisplayName("noticeDue 테스트")
    class NoticeDueTest {

        @Test
        @DisplayName("더 연장할 수 없는 신고도 연장한 기한이 지나면 기한이 지난 신고로 센다")
        void noticeDue_afterExtendedDatePassed_countsAsPassed() {
            // Given
            long reportId = formalReport("203.0.113.65");
            AdminBrowser admin = reportAdmin();
            extend(admin, reportId, today().plusDays(20));
            extend(admin, reportId, today().plusDays(40));

            // When
            clock.advance(Duration.ofDays(21));
            NoticeDue due = alerts.noticeDue();

            // Then
            assertThat(due.count() + " " + due.passed()).isEqualTo("1 1");
        }
    }

    /** 신고 응답의 결과 통지 기한 (연장했으면 연장한 날). */
    private static LocalDate currentDue(AdminBrowser admin, long reportId) {
        JsonNode notice = admin.json(admin.get(ADMIN + "/" + reportId))
                .get("notice");
        JsonNode extended = notice.get("extendedUntil");
        return LocalDate.parse(extended.isNull()
                ? notice.get("dueOn")
                        .asString()
                : extended.asString());
    }

    /** 신고 응답의 기한 넘김 표시: "overdue overdueDays". */
    private static String overdue(AdminBrowser admin, long reportId) {
        JsonNode notice = admin.json(admin.get(ADMIN + "/" + reportId))
                .get("notice");
        return notice.get("overdue")
                .asBoolean() + " "
                + notice.get("overdueDays")
                        .asInt();
    }

    /** 기한을 넘긴 신고만 조회한 목록의 id들. */
    private static String overdueList(AdminBrowser admin) {
        JsonNode page = admin.json(admin.get(ADMIN + "?overdue=true"));
        StringBuilder ids = new StringBuilder();
        for (JsonNode item : page.get("items")) {
            ids.append(item.get("id")
                    .asLong())
                    .append(',');
        }
        return page.get("totalItems")
                .asLong() + ":" + ids;
    }

    /**
     * 오늘(한국 날짜)이 {@code date}에서 {@code days}일 뒤가 되도록 시계를 옮기고 다시 로그인한 브라우저를 돌려준다(관리자 세션은 비활동으로 끝나므로).
     */
    private AdminBrowser advanceTo(LocalDate date, long days) {
        clock.advance(Duration.ofDays(Duration.between(today().atStartOfDay(), date.atStartOfDay())
                .toDays() + days));
        return reportAdmin();
    }

    @Nested
    @DisplayName("get 테스트")
    class GetTest {

        @Test
        @DisplayName("결과 통지 기한 당일에는 기한을 넘긴 것으로 표시하지 않는다")
        void get_onDueDate_isNotOverdue() {
            // Given
            long reportId = formalReport("203.0.113.71");
            AdminBrowser admin = reportAdmin();

            // When
            AdminBrowser later = advanceTo(currentDue(admin, reportId), 0);

            // Then
            assertThat(overdue(later, reportId)).isEqualTo("false 0");
        }

        @Test
        @DisplayName("결과를 알리지 않은 채 기한이 지나면 넘긴 날수를 서버의 한국 날짜로 세어 보낸다")
        void get_afterDueDate_isOverdueWithDays() {
            // Given
            long reportId = formalReport("203.0.113.72");
            AdminBrowser admin = reportAdmin();

            // When
            AdminBrowser later = advanceTo(currentDue(admin, reportId), 3);

            // Then
            assertThat(overdue(later, reportId)).isEqualTo("true 3");
        }

        @Test
        @DisplayName("연장했으면 처음 기한이 지나도 넘긴 것이 아니고 연장한 기한이 지나야 넘긴 것으로 센다")
        void get_afterExtendedDate_countsFromExtendedDate() {
            // Given
            long reportId = formalReport("203.0.113.73");
            AdminBrowser admin = reportAdmin();
            LocalDate first = currentDue(admin, reportId);
            LocalDate extended = first.plusDays(10);
            extend(admin, reportId, extended);
            String beforeExtendedDue = overdue(advanceTo(first, 2), reportId);

            // When
            AdminBrowser later = advanceTo(extended, 1);

            // Then
            assertThat(beforeExtendedDue + " / " + overdue(later, reportId)).isEqualTo("false 0 / true 1");
        }

        @Test
        @DisplayName("기한을 넘긴 뒤라도 처리해 결과를 알리면 더는 기한을 넘긴 것으로 표시하지 않는다")
        void get_afterResultNotified_isNotOverdue() {
            // Given
            long reportId = formalReport("203.0.113.74");
            AdminBrowser admin = reportAdmin();
            AdminBrowser later = advanceTo(currentDue(admin, reportId), 2);
            String before = overdue(later, reportId);

            // When
            later.postJson(ADMIN + "/" + reportId + "/handle", "{\"action\":\"REMOVE\","
                    + "\"note\":\"시험 처리\",\"version\":" + version(later, reportId) + "}");

            // Then
            assertThat(before + " / " + overdue(later, reportId)).isEqualTo("true 2 / false 0");
        }
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("overdue=true는 기한을 넘겼는데 결과를 알리지 않은 정식 신고만 보이고 기한 안의 신고와 알린 신고는 뺀다")
        void list_overdueFilter_returnsOnlyOverdueUnnotified() {
            // Given
            AdminBrowser admin = reportAdmin();
            long notified = formalReport("203.0.113.75");
            long overdue = formalReport("203.0.113.76");
            AdminBrowser later = advanceTo(currentDue(admin, overdue), 1);
            later.postJson(ADMIN + "/" + notified + "/handle", "{\"action\":\"REMOVE\","
                    + "\"note\":\"시험 처리\",\"version\":" + version(later, notified) + "}");
            // 기한이 아직 남은 신고
            formalReport("203.0.113.77");

            // When
            String listed = overdueList(later);

            // Then
            assertThat(listed).isEqualTo("1:" + overdue + ",");
        }
    }
}
