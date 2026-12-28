package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.moderation.internal.Reports;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication.NoteReportTarget;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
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
 * 신고와 임시조치: 신고 접수, 불법촬영물 등의 즉시 차단, 관리자의 조치와 알림. 신고 대상은 테스트용 앱의 글({@code site.member_note})이다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = {"kasl.legal.telecom-business=yes",
        "kasl.legal.preventive-measure-operator=no"})
class MemberReportTest {

    private static final String REPORT = "/api/public/reports";

    private static final String ADMIN = "/api/admin/reports";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private Reports reports;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    /** 글 하나를 만든다. 글쓴 회원이 없으면 작성자 없는 글이다. */
    private static long createNote(@Nullable Long authorId) {
        return MemberFixtures.superuser()
                .sql("INSERT INTO site.member_note (member_id, body) VALUES (:memberId, '시험 글') RETURNING id")
                .param("memberId", authorId)
                .query(Long.class)
                .single();
    }

    private static String reportBody(long noteId, String reason) {
        String kinds = "ILLEGAL_FILMING".equals(reason) ? "[\"NONCONSENSUAL_FILMING\"]" : "null";
        return "{\"targetType\":\"" + NoteReportTarget.TYPE + "\",\"targetId\":" + noteId + ",\"reason\":\"" + reason
                + "\",\"illegalKinds\":" + kinds + ",\"detail\":\"시험 신고\"}";
    }

    /** 처리 요청. 불법촬영물 사유의 해제·조치하지 않음에 필요한 확인을 함께 싣는다(다른 사유에서는 쓰지 않는다). */
    private static String handleBody(String action, @Nullable Integer days, long version) {
        return "{\"action\":\"" + action + "\",\"days\":" + days
                + ",\"note\":\"시험 처리\",\"confirmedNotIllegal\":true,\"version\":" + version + "}";
    }

    private static String noteState(long noteId) {
        return MemberFixtures.superuser()
                .sql("SELECT hidden::text || '/' || body FROM site.member_note WHERE id = :id")
                .param("id", noteId)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .single();
    }

    private static String reportColumn(String column) {
        return MemberFixtures.superuser()
                .sql("SELECT coalesce(string_agg(" + column + "::text, ','), 'none') FROM kasl.report")
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .single();
    }

    /** 신고의 상태와 자동 차단 여부(접수한 순서). */
    private static String reportsInOrder() {
        return MemberFixtures.superuser()
                .sql("SELECT string_agg(status || '/' || auto_blocked::text, ',' ORDER BY id) FROM kasl.report")
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .single();
    }

    private static long scalar(String expression) {
        return MemberFixtures.superuser()
                .sql("SELECT " + expression + " FROM kasl.report")
                .query(Long.class)
                .single();
    }

    /** 비회원이 신고하고 그 신고의 id를 돌려준다. */
    private long reportAsGuest(long noteId, String reason) {
        MockHttpServletResponse response = admins.newBrowser()
                .remoteAddress("203.0.113.40")
                .postJson(REPORT, reportBody(noteId, reason));
        assertThat(response.getStatus()).isEqualTo(201);
        return scalar("max(id)");
    }

    /**
     * 서로 다른 비회원 열 명이 불법촬영물 신고를 내 사이트 전체의 자동 차단 상한(한 시간 열 건)을 채운 뒤, 또 다른 비회원이 새 글을 신고한다. 돌려주는 값은 그 막히지 않은 글의 id다.
     */
    private long fillGuestAutoBlockLimitAndReportOneMore() {
        for (int count = 0; count <= 10; count++) {
            MockHttpServletResponse response = admins.newBrowser()
                    .remoteAddress("198.51.100." + (count + 1))
                    .postJson(REPORT, reportBody(createNote(null), "ILLEGAL_FILMING"));
            assertThat(response.getStatus()).isEqualTo(201);
        }
        return MemberFixtures.superuser()
                .sql("SELECT target_id FROM kasl.report ORDER BY id DESC LIMIT 1")
                .query(Long.class)
                .single();
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE");
    }

    private List<String> alertKinds() {
        return alertKinds(admins.loginAsSuperAdmin(), "/api/admin/dashboard/review-alerts");
    }

    private static List<String> alertKinds(AdminBrowser admin, String path) {
        MockHttpServletResponse response = admin.get(path);
        assertThat(response.getStatus()).isEqualTo(200);
        List<String> kinds = new ArrayList<>();
        for (JsonNode alert : admin.json(response)) {
            kinds.add(alert.get("kind")
                    .asString());
        }
        return kinds;
    }

    @Nested
    @DisplayName("report 테스트")
    class ReportTest {

        @Test
        @DisplayName("비회원도 신고할 수 있고 접수 상태로 쌓인다. 글은 그대로 보인다")
        void report_byGuest_isStoredOpenAndKeepsContentVisible() {
            // Given
            long noteId = createNote(null);

            // When
            reportAsGuest(noteId, "SPAM");

            // Then
            assertThat(reportColumn("status") + " " + noteState(noteId)).isEqualTo("OPEN false/시험 글");
        }

        @Test
        @DisplayName("신고한 비회원의 IP는 원문으로 남기지 않는다")
        void report_byGuest_storesNoRawIp() {
            // Given
            long noteId = createNote(null);

            // When
            reportAsGuest(noteId, "ABUSE");

            // Then
            assertThat(reportColumn("reporter_ip_hash")).hasSize(64)
                    .doesNotContain("203.0.113");
        }

        @Test
        @DisplayName("신고한 비회원의 IP 해시는 키 없는 SHA-256이 아니다(주소를 하나씩 넣어 보아 되짚을 수 없다)")
        void report_byGuest_ipHashIsNotPlainDigest() throws NoSuchAlgorithmException {
            // Given
            long noteId = createNote(null);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            HexFormat hex = HexFormat.of();
            String plainOfAddress = hex.formatHex(digest.digest("report:203.0.113.40".getBytes(
                    StandardCharsets.UTF_8)));
            String plainOfUnit = hex.formatHex(digest.digest("report:203.0.113.40/32".getBytes(
                    StandardCharsets.UTF_8)));

            // When
            reportAsGuest(noteId, "ABUSE");

            // Then
            assertThat(reportColumn("reporter_ip_hash")).hasSize(64)
                    .isNotEqualTo(plainOfAddress)
                    .isNotEqualTo(plainOfUnit);
        }

        @Test
        @DisplayName("같은 IPv6 /64 안의 다른 주소로 같은 글을 다시 신고해도 한 건만 쌓인다")
        void report_sameIpv6PrefixTwice_storesOnce() {
            // Given
            long noteId = createNote(null);
            admins.newBrowser()
                    .remoteAddress("2001:db8:5:6::1")
                    .postJson(REPORT, reportBody(noteId, "SPAM"));

            // When
            admins.newBrowser()
                    .remoteAddress("2001:db8:5:6:aaaa:bbbb:cccc:dddd")
                    .postJson(REPORT, reportBody(noteId, "SPAM"));

            // Then
            assertThat(scalar("count(*)")).isEqualTo(1);
        }

        @Test
        @DisplayName("관리자가 차단을 푼 글은 같은 사유(불법촬영물 등)의 신고가 다시 와도 자동으로 차단하지 않고 접수로만 받는다")
        void report_illegalFilmingAfterAdminRestored_isStoredOpenWithoutBlocking() {
            // Given
            long noteId = createNote(null);
            long first = reportAsGuest(noteId, "ILLEGAL_FILMING");
            reportAdmin().postJson(ADMIN + "/" + first + "/handle", handleBody("RESTORE", null, 0));

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .remoteAddress("203.0.113.41")
                    .postJson(REPORT, reportBody(noteId, "ILLEGAL_FILMING"));

            // Then
            assertThat(response.getStatus() + " " + reportsInOrder() + " " + noteState(noteId)).isEqualTo(
                    "201 RESTORED/true,OPEN/false false/시험 글");
        }

        @Test
        @DisplayName("관리자가 조치하지 않기로 한 글도 같은 사유의 신고로 다시 자동 차단되지 않는다")
        void report_illegalFilmingAfterAdminDismissed_isStoredOpenWithoutBlocking() {
            // Given
            long noteId = createNote(null);
            long first = reportAsGuest(noteId, "ILLEGAL_FILMING");
            AdminBrowser admin = reportAdmin();
            admin.postJson(ADMIN + "/" + first + "/handle", handleBody("RESTORE", null, 0));
            admins.newBrowser()
                    .remoteAddress("203.0.113.41")
                    .postJson(REPORT, reportBody(noteId, "ILLEGAL_FILMING"));
            admin.postJson(ADMIN + "/" + scalar("max(id)") + "/handle", handleBody("DISMISS", null, 0));

            // When
            admins.newBrowser()
                    .remoteAddress("203.0.113.42")
                    .postJson(REPORT, reportBody(noteId, "ILLEGAL_FILMING"));

            // Then
            assertThat(reportsInOrder() + " " + noteState(noteId)).isEqualTo(
                    "RESTORED/true,DISMISSED/false,OPEN/false false/시험 글");
        }

        @Test
        @DisplayName("관리자가 차단을 푼 적이 있어도 다른 글의 불법촬영물 신고는 바로 차단한다")
        void report_illegalFilmingOnOtherTarget_stillBlocksImmediately() {
            // Given
            long reviewed = createNote(null);
            long first = reportAsGuest(reviewed, "ILLEGAL_FILMING");
            reportAdmin().postJson(ADMIN + "/" + first + "/handle", handleBody("RESTORE", null, 0));
            long other = createNote(null);

            // When
            reportAsGuest(other, "ILLEGAL_FILMING");

            // Then
            assertThat(noteState(other)).isEqualTo("true/시험 글");
        }

        @Test
        @DisplayName("같은 사람이 같은 글을 처리 전에 다시 신고해도 한 건만 쌓인다")
        void report_sameGuestTwice_storesOnce() {
            // Given
            long noteId = createNote(null);
            reportAsGuest(noteId, "SPAM");

            // When
            reportAsGuest(noteId, "SPAM");

            // Then
            assertThat(scalar("count(*)")).isEqualTo(1);
        }

        @Test
        @DisplayName("없는 글이나 모르는 종류는 400이다")
        void report_unknownTarget_isRejected() {
            // Given
            String unknownType = "{\"targetType\":\"no-such-type\",\"targetId\":1,\"reason\":\"SPAM\"}";

            // When
            int missingNote = admins.newBrowser()
                    .postJson(REPORT, reportBody(999_999, "SPAM"))
                    .getStatus();
            int missingType = admins.newBrowser()
                    .postJson(REPORT, unknownType)
                    .getStatus();

            // Then
            assertThat(List.of(missingNote, missingType)).containsExactly(400, 400);
        }

        @Test
        @DisplayName("불법촬영물 등의 신고는 접수하면서 바로 차단하고 점검 알림에 뜬다")
        void report_illegalFilming_blocksImmediatelyAndRaisesAlert() {
            // Given
            long noteId = createNote(null);

            // When
            reportAsGuest(noteId, "ILLEGAL_FILMING");

            // Then
            assertThat(reportColumn("status") + " " + noteState(noteId) + " " + alertKinds().contains(
                    "report-urgent")).isEqualTo("BLOCKED true/시험 글 true");
        }

        @Test
        @DisplayName("비회원 신고의 자동 차단 상한이 찬 뒤에도 회원의 불법촬영물 신고는 바로 차단한다")
        void report_illegalFilmingByMemberAfterGuestLimit_blocksImmediately() {
            // Given
            long skipped = fillGuestAutoBlockLimitAndReportOneMore();
            long noteId = createNote(null);
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("reporter"),
                    "신고한 회원");

            // When
            member.postJson(REPORT, reportBody(noteId, "ILLEGAL_FILMING"));

            // Then
            assertThat(noteState(skipped) + " " + noteState(noteId)).isEqualTo("false/시험 글 true/시험 글");
        }

        @Test
        @DisplayName("상한을 넘어 막지 않은 글을 회원이 불법촬영물로 신고하면 그때 차단하고 막지 않았다는 점검 알림이 사라진다")
        void report_illegalFilmingByMemberOnSkippedNote_blocksAndClearsAlert() {
            // Given
            long skipped = fillGuestAutoBlockLimitAndReportOneMore();
            boolean alertBefore = alertKinds().contains("report-auto-block-skipped");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("reporter"),
                    "신고한 회원");

            // When
            member.postJson(REPORT, reportBody(skipped, "ILLEGAL_FILMING"));

            // Then
            assertThat(alertBefore + " " + noteState(skipped) + " " + alertKinds().contains(
                    "report-auto-block-skipped")).isEqualTo("true true/시험 글 false");
        }

        @Test
        @DisplayName("로그인한 회원의 신고는 회원의 신고로 남고, 그 회원이 탈퇴하면 회원을 가리키는 값이 남지 않는다")
        void report_byMemberWhoLaterWithdraws_leavesNoMemberReference() {
            // Given
            String email = MemberFixtures.email("reporter");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "신고한 회원");
            long memberId = MemberFixtures.memberId(email);
            member.postJson(REPORT, reportBody(createNote(null), "ABUSE"));
            String before = reportColumn("reporter_member_id");

            // When
            member.postJson("/api/member/me/withdrawal", "{\"currentPassword\":" + MemberFixtures.json(
                    MemberFixtures.PASSWORD) + ",\"contentChoice\":\"KEEP\"}");

            // Then
            List<String> remaining = new MemberPurgeInspector(KaslPostgres.shared()
                    .database()
                    .superuserDataSource()).remainingRows(memberId);
            assertThat(before + " " + remaining.isEmpty()).isEqualTo(memberId + " true");
        }

        @Test
        @DisplayName("회원의 글이 기관 요청의 대상이면 글쓴 회원의 번호가 남고, 그 회원이 탈퇴하면 처리 기록에서 지워진다")
        void legalRequest_authorWhoLaterWithdraws_leavesNoMemberReference() {
            // Given
            String email = MemberFixtures.email("author");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "글쓴 회원");
            long memberId = MemberFixtures.memberId(email);
            assertThat(reportAdmin().postJson("/api/admin/legal-requests", "{\"basis\":\"KCSC_CORRECTION\","
                    + "\"measure\":\"DELETE_OR_BLOCK\",\"requester\":\"방송미디어통신심의위원회\",\"opinion\":\"GIVEN\","
                    + "\"notifyAuthor\":false,\"notifyReason\":\"시험\",\"receivedOn\":\"" + KstTime.today(clock)
                    + "\",\"targets\":[{\"targetType\":\"" + NoteReportTarget.TYPE + "\",\"targetId\":" + createNote(
                            memberId)
                    + "}]}")
                    .getStatus()).isEqualTo(201);
            String authors = "SELECT coalesce(string_agg(author_member_id::text, ','), 'none') FROM kasl.legal_request_target";
            String before = MemberFixtures.superuser()
                    .sql(authors)
                    .query(String.class)
                    .single();

            // When
            member.postJson("/api/member/me/withdrawal", "{\"currentPassword\":" + MemberFixtures.json(
                    MemberFixtures.PASSWORD) + ",\"contentChoice\":\"KEEP\"}");

            // Then
            assertThat(before + " " + MemberFixtures.superuser()
                    .sql(authors)
                    .query(String.class)
                    .single()).isEqualTo(memberId + " none");
        }

        @Test
        @DisplayName("회원의 로그인·신고와 비회원의 신고는 감사 기록에 IP 주소와 브라우저 정보를 남기지 않고, 신고를 처리한 관리자의 기록에는 남긴다")
        void audit_memberAndGuest_withoutClientInfo() {
            // Given
            long guestReport = reportAsGuest(createNote(null), "SPAM");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("reporter"),
                    "신고한 회원");
            member.postJson(REPORT, reportBody(createNote(null), "ABUSE"));

            // When
            reportAdmin().postJson(ADMIN + "/" + guestReport + "/handle", handleBody("DISMISS", null, 0));

            // Then
            List<@Nullable String> kept = MemberFixtures.superuser()
                    .sql("""
                            SELECT action || ' ' || bool_or(ip IS NOT NULL) || ' ' || bool_or(user_agent IS NOT NULL)
                              FROM kasl_audit.audit_log
                             WHERE action IN ('member.login', 'report.create', 'report.handle')
                             GROUP BY action ORDER BY action
                            """)
                    .query(String.class)
                    .list();
            assertThat(kept).satisfiesExactly(login -> assertThat(login).isEqualTo("member.login false false"),
                    create -> assertThat(create).isEqualTo("report.create false false"),
                    handle -> assertThat(handle).startsWith("report.handle true"));
        }
    }

    @Nested
    @DisplayName("purgeReportIpHashes 테스트")
    class PurgeReportIpHashesTest {

        @Test
        @DisplayName("처리한 지 5일이 지난 신고에서는 신고인의 IP 해시를 비운다")
        void purgeReportIpHashes_handledOverFiveDaysAgo_clearsHash() {
            // Given
            long reportId = reportAsGuest(createNote(null), "SPAM");
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle", handleBody("DISMISS", null, 0));
            clock.advance(Duration.ofDays(5)
                    .plusMinutes(1));

            // When
            int cleared = reports.purgeIpHashes();

            // Then
            assertThat(cleared + " " + reportColumn("reporter_ip_hash")).isEqualTo("1 none");
        }

        @Test
        @DisplayName("매시 도는 작업이 다음 실행 전에 5일을 넘기지 않도록, 처리한 지 4일 23시간이 지난 신고의 IP 해시도 비운다")
        void purgeReportIpHashes_withinLastHourBeforeFiveDays_clearsHash() {
            // Given
            long reportId = reportAsGuest(createNote(null), "SPAM");
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle", handleBody("DISMISS", null, 0));
            clock.advance(Duration.ofDays(5)
                    .minusMinutes(50));

            // When
            int cleared = reports.purgeIpHashes();

            // Then
            assertThat(cleared + " " + reportColumn("reporter_ip_hash")).isEqualTo("1 none");
        }

        @Test
        @DisplayName("처리한 지 5일이 안 된 신고의 IP 해시는 그대로 둔다")
        void purgeReportIpHashes_handledRecently_keepsHash() {
            // Given
            long reportId = reportAsGuest(createNote(null), "SPAM");
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle", handleBody("DISMISS", null, 0));
            clock.advance(Duration.ofDays(4));

            // When
            int cleared = reports.purgeIpHashes();

            // Then
            assertThat(cleared + " " + reportColumn("reporter_ip_hash")
                    .length()).isEqualTo("0 64");
        }

        @Test
        @DisplayName("처리하지 않은 신고의 IP 해시는 오래돼도 그대로 둔다(거듭 신고를 줄이는 데 쓴다)")
        void purgeReportIpHashes_unhandled_keepsHash() {
            // Given
            reportAsGuest(createNote(null), "SPAM");
            clock.advance(Duration.ofDays(30));

            // When
            int cleared = reports.purgeIpHashes();

            // Then
            assertThat(cleared + " " + reportColumn("reporter_ip_hash")
                    .length()).isEqualTo("0 64");
        }
    }

    @Nested
    @DisplayName("purgeReportRecords 테스트")
    class PurgeReportRecordsTest {

        /** 처리 완료(지금 시계)부터 한국 날짜로 3년 뒤. */
        private Instant threeYearsAfterNow() {
            return KstTime.toDateTime(clock.instant())
                    .plusYears(3)
                    .toInstant();
        }

        @Test
        @DisplayName("처리 완료일부터 3년이 지난 신고 행을 지운다")
        void purgeReportRecords_closedThreeYearsAgo_deletesRow() {
            // Given
            long reportId = reportAsGuest(createNote(null), "SPAM");
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle", handleBody("DISMISS", null, 0));
            clock.set(threeYearsAfterNow());

            // When
            int purged = reports.purgeRecords();

            // Then
            assertThat(purged + " " + scalar("count(*)")).isEqualTo("1 0");
        }

        @Test
        @DisplayName("매시 도는 작업이 다음 실행 전에 3년을 넘기지 않도록, 3년이 되기 1시간 안의 신고 행도 지운다")
        void purgeReportRecords_withinLastHourBeforeThreeYears_deletesRow() {
            // Given
            long reportId = reportAsGuest(createNote(null), "SPAM");
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle", handleBody("DISMISS", null, 0));
            clock.set(threeYearsAfterNow().minus(Duration.ofMinutes(50)));

            // When
            int purged = reports.purgeRecords();

            // Then
            assertThat(purged + " " + scalar("count(*)")).isEqualTo("1 0");
        }

        @Test
        @DisplayName("처리 완료일부터 3년이 되기 하루 전의 신고 행은 그대로 둔다")
        void purgeReportRecords_closedLessThanThreeYearsAgo_keepsRow() {
            // Given
            long reportId = reportAsGuest(createNote(null), "SPAM");
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle", handleBody("DISMISS", null, 0));
            clock.set(threeYearsAfterNow().minus(Duration.ofDays(1)));

            // When
            int purged = reports.purgeRecords();

            // Then
            assertThat(purged + " " + scalar("count(*)")).isEqualTo("0 1");
        }

        @Test
        @DisplayName("처리하지 않은 신고, 임시조치 중인 신고, 심의 중인 신고는 오래돼도 지우지 않는다")
        void purgeReportRecords_openMeasuredOrUnderReview_keepsRows() {
            // Given
            reportAsGuest(createNote(null), "SPAM");
            long measured = reportAsGuest(createNote(null), "ABUSE");
            reportAdmin().postJson(ADMIN + "/" + measured + "/handle", handleBody("TEMPORARY_BLOCK", 7, 0));
            long reviewed = reportAsGuest(createNote(null), "ILLEGAL_FILMING");
            reportAdmin().postJson(ADMIN + "/" + reviewed + "/handle", handleBody("REVIEW_REQUEST", null, 0));
            clock.set(threeYearsAfterNow().plus(Duration.ofDays(365)));

            // When
            int purged = reports.purgeRecords();

            // Then
            assertThat(purged + " " + reportsInOrder()).isEqualTo("0 OPEN/false,BLOCKED/false,BLOCKED/true");
        }

        @Test
        @DisplayName("신고 행을 지워도 삭제한 글은 글 쪽에서 지운 상태 그대로다")
        void purgeReportRecords_removedReport_keepsContentRemoved() {
            // Given
            long noteId = createNote(null);
            long reportId = reportAsGuest(noteId, "SPAM");
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle", handleBody("REMOVE", null, 0));
            clock.set(threeYearsAfterNow());

            // When
            reports.purgeRecords();

            // Then
            assertThat(scalar("count(*)") + " " + noteState(noteId)).isEqualTo("0 true/삭제된 게시물입니다");
        }

        @Test
        @DisplayName("지운 신고는 건수만 감사 로그(report.purge)에 남긴다")
        void purgeReportRecords_closedReports_recordsCountInAudit() {
            // Given
            AdminBrowser admin = reportAdmin();
            for (int i = 0; i < 2; i++) {
                long reportId = reportAsGuest(createNote(null), "SPAM");
                admin.postJson(ADMIN + "/" + reportId + "/handle", handleBody("DISMISS", null, 0));
            }
            clock.set(threeYearsAfterNow());

            // When
            reports.purgeRecords();

            // Then
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = 'report.purge'")
                    .query(String.class)
                    .list()).singleElement()
                    .asString()
                    .contains("\"count\": 2");
        }

        @Test
        @DisplayName("지운 행이 없으면 감사 로그를 남기지 않는다")
        void purgeReportRecords_nothingDue_recordsNoAudit() {
            // Given
            reportAsGuest(createNote(null), "SPAM");
            clock.set(threeYearsAfterNow());

            // When
            reports.purgeRecords();

            // Then
            assertThat(MemberFixtures.auditActions()).doesNotContain("report.purge");
        }
    }

    @Nested
    @DisplayName("handle 테스트")
    class HandleTest {

        @Test
        @DisplayName("임시조치를 하면 글이 가려지고 끝나는 시각이 남는다")
        void handle_temporaryBlock_hidesContentUntilDeadline() {
            // Given
            long noteId = createNote(null);
            long reportId = reportAsGuest(noteId, "RIGHTS_INFRINGEMENT");
            AdminBrowser admin = reportAdmin();

            // When
            JsonNode handled = admin.json(admin.postJson(ADMIN + "/" + reportId + "/handle", handleBody(
                    "TEMPORARY_BLOCK", 30, 0)));

            // Then
            assertThat(handled.get("status")
                    .asString() + " "
                    + handled.get("measureUntil")
                            .asString()
                    + " " + noteState(noteId)).isEqualTo("BLOCKED 2026-01-31T00:00:00Z true/시험 글");
        }

        @Test
        @DisplayName("임시조치 기간은 30일을 넘길 수 없다")
        void handle_temporaryBlockOverThirtyDays_isRejected() {
            // Given
            long noteId = createNote(null);
            long reportId = reportAsGuest(noteId, "RIGHTS_INFRINGEMENT");
            AdminBrowser admin = reportAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(ADMIN + "/" + reportId + "/handle", handleBody(
                    "TEMPORARY_BLOCK", 31, 0));

            // Then
            assertThat(response.getStatus() + " " + noteState(noteId)).isEqualTo("400 false/시험 글");
        }

        @Test
        @DisplayName("임시조치를 하면 게시자에게 알림 메일이 간다")
        void handle_temporaryBlock_notifiesAuthor() {
            // Given
            String email = MemberFixtures.email("author");
            MemberFixtures.activeMember(admins, mails, email, "글쓴 회원");
            long reportId = reportAsGuest(createNote(MemberFixtures.memberId(email)), "RIGHTS_INFRINGEMENT");
            mails.clear();

            // When
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle", handleBody("TEMPORARY_BLOCK", 7, 0));
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(email)
                    .subject()).contains("임시조치");
        }

        @Test
        @DisplayName("차단을 풀면 글이 다시 보인다")
        void handle_restoreAfterBlock_showsContentAgain() {
            // Given
            long noteId = createNote(null);
            long reportId = reportAsGuest(noteId, "ILLEGAL_FILMING");
            AdminBrowser admin = reportAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(ADMIN + "/" + reportId + "/handle", handleBody("RESTORE",
                    null, 0));

            // Then
            assertThat(response.getStatus() + " " + reportColumn("status") + " " + noteState(noteId)).isEqualTo(
                    "200 RESTORED false/시험 글");
        }

        @Test
        @DisplayName("임시조치를 풀면 게시자에게 \"임시조치를 해제했습니다\" 메일이 간다")
        void handle_restoreTemporaryBlock_mailSaysTemporaryMeasure() {
            // Given
            String email = MemberFixtures.email("lifted");
            MemberFixtures.activeMember(admins, mails, email, "글쓴 회원");
            long reportId = reportAsGuest(createNote(MemberFixtures.memberId(email)), "RIGHTS_INFRINGEMENT");
            AdminBrowser admin = reportAdmin();
            admin.postJson(ADMIN + "/" + reportId + "/handle", handleBody("TEMPORARY_BLOCK", 7, 0));
            long version = Long.parseLong(reportColumn("version"));
            mails.clear();

            // When
            admin.postJson(ADMIN + "/" + reportId + "/handle", handleBody("RESTORE", null, version));
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(email)
                    .subject()).endsWith("게시물의 임시조치가 해제되었습니다");
        }

        @Test
        @DisplayName("불법촬영물 등의 신고로 막은 글을 풀면 게시자에게 \"접속차단을 해제했습니다\" 메일이 간다")
        void handle_restoreIllegalFilming_mailSaysAccessBlock() {
            // Given
            String email = MemberFixtures.email("unblocked");
            MemberFixtures.activeMember(admins, mails, email, "글쓴 회원");
            long reportId = reportAsGuest(createNote(MemberFixtures.memberId(email)), "ILLEGAL_FILMING");
            mails.clear();

            // When
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle", handleBody("RESTORE", null, 0));
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(email)
                    .subject()).endsWith("게시물의 숨김 처리가 해제되었습니다");
        }

        @Test
        @DisplayName("접속차단을 해제한 메일은 신고로 가려 두었던 것부터 알리고, 신고 사유와 신고인, 글의 제목은 적지 않는다")
        void handle_restoreIllegalFilming_mailExplainsWithoutReporter() {
            // Given
            String email = MemberFixtures.email("explained");
            MemberFixtures.activeMember(admins, mails, email, "글쓴 회원");
            AdminBrowser reporter = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("whistle"), "알린사람");
            reporter.postJson(REPORT, reportBody(createNote(MemberFixtures.memberId(email)), "ILLEGAL_FILMING"));
            long reportId = scalar("max(id)");
            mails.clear();

            // When
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle", handleBody("RESTORE", null, 0));
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(email)
                    .text()).contains("숨김 처리가 해제되어 다시 공개되었습니다", "이제 다른 사람도 게시물을 볼 수 있습니다")
                    .doesNotContain("불법촬영물", "알린사람", "시험 글");
        }

        @Test
        @DisplayName("회원이 불법촬영물 등으로 신고해 막은 글을 풀면 신고한 회원에게도 결과 메일이 간다")
        void handle_restoreIllegalFilmingReportedByMember_mailsReporter() {
            // Given
            String email = MemberFixtures.email("told");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "신고한 회원");
            member.postJson(REPORT, reportBody(createNote(null), "ILLEGAL_FILMING"));
            long reportId = Long.parseLong(reportColumn("id"));
            mails.clear();

            // When
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle", handleBody("RESTORE", null, 0));
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(email)
                    .subject()).endsWith("신고하신 게시물의 숨김 처리가 해제되었습니다");
        }

        @Test
        @DisplayName("삭제하면 글의 내용이 지워진다")
        void handle_remove_deletesContent() {
            // Given
            long noteId = createNote(null);
            long reportId = reportAsGuest(noteId, "ILLEGAL_CONTENT");

            // When
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle", handleBody("REMOVE", null, 0));

            // Then
            assertThat(reportColumn("status") + " " + noteState(noteId)).isEqualTo("REMOVED true/삭제된 게시물입니다");
        }

        @Test
        @DisplayName("조치하지 않기로 하면 글은 그대로이고 신고한 회원에게 결과를 알린다")
        void handle_dismiss_keepsContentAndNotifiesReporter() {
            // Given
            String email = MemberFixtures.email("dismissed");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "신고한 회원");
            long noteId = createNote(null);
            member.postJson(REPORT, reportBody(noteId, "OTHER"));
            long reportId = scalar("max(id)");
            mails.clear();

            // When
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle", handleBody("DISMISS", null, 0));
            outbox.deliverPending();

            // Then
            assertThat(noteState(noteId) + " " + mails.lastTo(email)
                    .subject()).startsWith("false/시험 글 ")
                    .endsWith("신고 처리 결과 안내");
        }

        @Test
        @DisplayName("읽었던 버전이 다르거나 지금 상태에서 할 수 없는 조치는 409다")
        void handle_staleVersionOrInvalidTransition_isConflict() {
            // Given
            long reportId = reportAsGuest(createNote(null), "SPAM");
            AdminBrowser admin = reportAdmin();

            // When
            int staleVersion = admin.postJson(ADMIN + "/" + reportId + "/handle", handleBody("DISMISS", null, 7))
                    .getStatus();
            int restoreOpen = admin.postJson(ADMIN + "/" + reportId + "/handle", handleBody("RESTORE", null, 0))
                    .getStatus();

            // Then
            assertThat(List.of(staleVersion, restoreOpen)).containsExactly(409, 409);
        }

        @Test
        @DisplayName("신고 목록과 상세에는 신고한 사람이 회원인지 비회원인지만 나온다")
        void list_reports_showsReporterKindOnly() {
            // Given
            reportAsGuest(createNote(null), "SPAM");
            AdminBrowser admin = reportAdmin();

            // When
            JsonNode item = admin.json(admin.get(ADMIN + "?status=OPEN"))
                    .get("items")
                    .get(0);

            // Then
            assertThat(item.get("reporter")
                    .asString() + " " + item.has("reporterMemberId") + " " + item.has("reporterIpHash")).isEqualTo(
                            "GUEST false false");
        }

        @Test
        @DisplayName("신고 처리 권한이 없는 관리자는 목록을 볼 수 없다")
        void list_withoutPermission_isForbidden() {
            // Given
            AdminBrowser admin = admins.loginWith("members:VIEW");

            // When
            MockHttpServletResponse response = admin.get(ADMIN);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("접수와 처리가 감사 로그에 남는다")
        void handle_anyAction_recordsAudit() {
            // Given
            long reportId = reportAsGuest(createNote(null), "SPAM");

            // When
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle", handleBody("DISMISS", null, 0));

            // Then
            assertThat(MemberFixtures.auditActions()).contains("report.create", "report.handle");
        }
    }

    @Nested
    @DisplayName("점검 알림 테스트")
    class ReviewAlertTest {

        @Test
        @DisplayName("처리를 기다리는 신고가 있으면 점검 알림에 뜬다")
        void reviewAlerts_openReport_raisesAlert() {
            // Given
            reportAsGuest(createNote(null), "SPAM");

            // When
            List<String> kinds = alertKinds();

            // Then
            assertThat(kinds).contains("report-open");
        }

        @Test
        @DisplayName("임시조치 기간이 끝나도 저절로 풀지 않고, 삭제하거나 풀라는 점검 알림을 띄운다")
        void reviewAlerts_measureExpired_keepsBlockedAndRaisesAlert() {
            // Given
            long noteId = createNote(null);
            long reportId = reportAsGuest(noteId, "RIGHTS_INFRINGEMENT");
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle", handleBody("TEMPORARY_BLOCK", 30, 0));
            clock.advance(Duration.ofDays(31));

            // When
            List<String> kinds = alertKinds();

            // Then
            assertThat(noteState(noteId) + " " + kinds.contains("report-measure-expired")).isEqualTo(
                    "true/시험 글 true");
        }

        @Test
        @DisplayName("신고의 기한 알림은 신고 메뉴를 볼 수 있는 관리자의 대시보드에도 뜬다(신고 알림만)")
        void menuAlerts_reportMenuAdmin_seesReportAlertsOnly() {
            // Given
            long noteId = createNote(null);
            long expiredId = reportAsGuest(noteId, "RIGHTS_INFRINGEMENT");
            reportAdmin().postJson(ADMIN + "/" + expiredId + "/handle", handleBody("TEMPORARY_BLOCK", 30, 0));
            clock.advance(Duration.ofDays(31));
            reportAsGuest(createNote(null), "SPAM");

            // When
            List<String> kinds = alertKinds(admins.loginWith("reports:VIEW"), "/api/admin/dashboard/menu-alerts");

            // Then
            assertThat(kinds).contains("report-open", "report-measure-expired")
                    .allMatch(kind -> kind.startsWith("report-") || kind.startsWith("legal-request-") || kind
                            .startsWith("copyright-"));
        }

        @Test
        @DisplayName("신고 메뉴를 볼 수 없는 관리자에게는 신고 알림이 오지 않는다")
        void menuAlerts_withoutReportMenu_returnsNoReportAlerts() {
            // Given
            reportAsGuest(createNote(null), "SPAM");

            // When
            List<String> kinds = alertKinds(admins.loginWith("members:VIEW"), "/api/admin/dashboard/menu-alerts");

            // Then
            assertThat(kinds).isEmpty();
        }

        @Test
        @DisplayName("최고관리자 전용 점검 알림은 메뉴 담당자에게 열리지 않는다(403)")
        void reviewAlerts_reportMenuAdmin_isForbidden() {
            // When
            MockHttpServletResponse response = admins.loginWith("reports:VIEW")
                    .get("/api/admin/dashboard/review-alerts");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }
}
