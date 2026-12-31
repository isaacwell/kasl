package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication.NoteReportTarget;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 회원의 불법촬영물 등 신고로 바로 막는 글의 수의 상한: 회원마다 하루 열 건(기본)이고, 최고관리자가 사이트 설정에서 바꾼다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberReportAutoBlockLimitTest {

    private static final String REPORT = "/api/public/reports";

    private static final String MEMBER_PER_DAY = "kasl.report.auto-block.member-per-day";

    private static final String GUEST_PER_REPORTER_DAY = "kasl.report.auto-block.guest-per-reporter-day";

    private static final String GUEST_PER_SITE_HOUR = "kasl.report.auto-block.guest-per-site-hour";

    private static final String GUEST_PER_GROUP_HOUR = "kasl.report.auto-block.guest-per-group-hour";

    /** 정식 신고서에 넣는 지어낸 이름과 번호(실제 사람의 것이 아니다). */
    private static final String FORMAL_NAME = "시험신고인가나다라";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Settings settings;

    private int addresses;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
        settings.invalidate();
        addresses = 0;
        LogLeakMarkers.register(FORMAL_NAME, "01000008412");
    }

    @AfterEach
    void forgetChangedLimits() {
        MemberFixtures.cleanUp(mails, admins);
        settings.invalidate();
    }

    private AdminBrowser member(String name) {
        return MemberFixtures.activeMember(admins, mails, MemberFixtures.email(name), "신고한 회원 " + name);
    }

    private static long createNote() {
        return MemberFixtures.superuser()
                .sql("INSERT INTO site.member_note (body) VALUES ('시험 글') RETURNING id")
                .query(Long.class)
                .single();
    }

    private static boolean hidden(long noteId) {
        return Boolean.TRUE.equals(MemberFixtures.superuser()
                .sql("SELECT hidden FROM site.member_note WHERE id = :id")
                .param("id", noteId)
                .query(Boolean.class)
                .single());
    }

    private static long lastReportId() {
        return MemberFixtures.superuser()
                .sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    private static String lastReport() {
        return MemberFixtures.superuser()
                .sql("""
                        SELECT status || '/' || auto_blocked::text || '/' || coalesce(auto_block_skipped, '-')
                          FROM kasl.report ORDER BY id DESC LIMIT 1
                        """)
                .query(String.class)
                .single();
    }

    private static String lastAudit(String action) {
        return MemberFixtures.superuser()
                .sql("""
                        SELECT coalesce(detail ->> 'autoBlocked', '-') || '/' || coalesce(detail ->> 'autoBlockSkipped', '-')
                          FROM kasl_audit.audit_log WHERE action = :action ORDER BY id DESC LIMIT 1
                        """)
                .param("action", action)
                .query(String.class)
                .single();
    }

    /** 불법촬영물 등으로 신고한다. 신고 접수의 횟수 제한(같은 주소)에 걸리지 않게 주소를 매번 바꾼다. */
    private MockHttpServletResponse report(AdminBrowser reporter, long noteId) {
        addresses++;
        MockHttpServletResponse response = reporter.remoteAddress("198.51.100." + addresses)
                .postJson(REPORT, "{\"targetType\":\"" + NoteReportTarget.TYPE + "\",\"targetId\":" + noteId
                        + ",\"reason\":\"ILLEGAL_FILMING\",\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        return response;
    }

    /** 새 글을 신고하고 그 글이 가려졌는지 돌려준다. */
    private boolean reportNewNote(AdminBrowser reporter) {
        long noteId = createNote();
        report(reporter, noteId);
        return hidden(noteId);
    }

    private List<Boolean> reportNewNotes(AdminBrowser reporter, int count) {
        List<Boolean> blocked = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            blocked.add(reportNewNote(reporter));
        }
        return blocked;
    }

    private int submitFormal(AdminBrowser reporter, MockHttpServletResponse received) {
        return reporter.postJson("/api/public/reports/formal", "{\"token\":" + MemberFixtures.json(reporter.json(
                received)
                .get("formalToken")
                .asString()) + ",\"name\":" + MemberFixtures.json(FORMAL_NAME)
                + ",\"phone\":\"010-0000-8412\",\"email\":\"reporter@example.com\",\"consent\":true}")
                .getStatus();
    }

    private MockHttpServletResponse saveLimits(int memberPerDay) {
        return admins.loginAsSuperAdmin()
                .putJson("/api/admin/settings/forms/report-auto-block", "{\"values\":{\"" + MEMBER_PER_DAY + "\":"
                        + memberPerDay + ",\"" + GUEST_PER_REPORTER_DAY + "\":3,\"" + GUEST_PER_GROUP_HOUR
                        + "\":3,\"" + GUEST_PER_SITE_HOUR + "\":10},\"versions\":{},\"reason\":\"시험\"}");
    }

    private void changeMemberLimit(int memberPerDay) {
        // 버전이 맞아야 저장하므로 앞서 저장한 값은 지우고 새로 넣는다
        MemberFixtures.superuser()
                .sql("DELETE FROM kasl.setting WHERE key LIKE 'kasl.report.auto-block.%'")
                .update();
        settings.invalidate();
        assertThat(saveLimits(memberPerDay).getStatus()).as("설정 저장 응답")
                .isEqualTo(200);
    }

    @Nested
    @DisplayName("report 테스트")
    class ReportTest {

        private static String shape(MockHttpServletResponse response) throws Exception {
            return response.getContentAsString()
                    .replaceAll("\"([^\"]*)\":\"[^\"]*\"", "\"$1\":\"_\"");
        }

        @Test
        @DisplayName("회원 한 명의 신고는 하루 열 건까지 바로 막고, 열한 번째는 접수만 하고 막지 않는다. 까닭이 감사 로그에 남는다")
        void report_memberOverDailyLimit_isReceivedWithoutBlocking() {
            // Given
            AdminBrowser reporter = member("reporter");
            List<Boolean> within = reportNewNotes(reporter, 10);

            // When
            boolean over = reportNewNote(reporter);

            // Then
            assertThat(within).hasSize(10)
                    .containsOnly(true);
            assertThat(over + " " + lastReport() + " " + lastAudit("report.create")).isEqualTo(
                    "false OPEN/false/member-limit false/member-limit");
        }

        @Test
        @DisplayName("상한을 넘은 회원 신고의 응답은 상한 안의 응답과 모양이 같다(신고인에게 상한을 드러내지 않는다)")
        void report_memberOverLimit_answersSameShape() throws Exception {
            // Given
            changeMemberLimit(1);
            AdminBrowser reporter = member("reporter");
            MockHttpServletResponse within = report(reporter, createNote());

            // When
            MockHttpServletResponse over = report(reporter, createNote());

            // Then
            assertThat(lastReport()).isEqualTo("OPEN/false/member-limit");
            assertThat(shape(over)).contains("\"formalToken\":\"_\"")
                    .isEqualTo(shape(within));
        }

        @Test
        @DisplayName("상한은 회원마다 따로이고, 회원의 신고는 비회원의 사이트 전체 상한을 쓰지 않는다")
        void report_memberReports_countPerMemberAndNotAgainstSite() {
            // Given
            AdminBrowser first = member("first");
            AdminBrowser second = member("second");
            reportNewNotes(first, 11);

            // When
            boolean otherMember = reportNewNote(second);
            List<Boolean> guests = new ArrayList<>();
            for (int count = 0; count < 10; count++) {
                guests.add(reportNewNote(admins.newBrowser()));
            }

            // Then
            assertThat(otherMember).isTrue();
            assertThat(guests).containsOnly(true);
        }

        @Test
        @DisplayName("하루가 지나면 그 회원의 신고를 다시 바로 막는다")
        void report_memberAfterDay_blocksAgain() {
            // Given
            changeMemberLimit(1);
            reportNewNotes(member("reporter"), 2);
            clock.advance(Duration.ofHours(25));

            // When
            AdminBrowser again = admins.newBrowser();
            assertThat(again.postJson("/api/member/auth/login", MemberFixtures.loginBody(MemberFixtures.email(
                    "reporter"), MemberFixtures.PASSWORD))
                    .getStatus()).isEqualTo(200);
            boolean blocked = reportNewNote(again);

            // Then
            assertThat(blocked).isTrue();
        }

        @Test
        @DisplayName("이미 가려진 글, 관리자가 판단한 글, 같은 회원의 거듭 신고는 상한을 쓰지 않는다")
        void report_notNewlyBlocking_doesNotSpendLimit() {
            // Given
            changeMemberLimit(2);
            AdminBrowser reporter = member("reporter");
            long reviewed = createNote();
            report(admins.newBrowser(), reviewed);
            assertThat(admins.loginWith("reports:VIEW", "reports:UPDATE")
                    .postJson("/api/admin/reports/" + lastReportId() + "/handle",
                            "{\"action\":\"RESTORE\",\"note\":\"시험 처리\",\"confirmedNotIllegal\":true,\"version\":0}")
                    .getStatus()).isEqualTo(200);
            long hiddenAlready = createNote();
            report(admins.newBrowser(), hiddenAlready);
            long repeated = createNote();
            report(reporter, repeated);

            // When
            report(reporter, repeated);
            report(reporter, reviewed);
            report(reporter, hiddenAlready);

            // Then
            assertThat(reportNewNotes(reporter, 2)).containsExactly(true, false);
        }

        @Test
        @DisplayName("상한을 넘은 회원 신고가 있으면 점검 알림이 뜨고, 신고 상세가 막지 않은 까닭을 준다")
        void report_memberOverLimit_raisesAlertAndDetailTellsReason() {
            // Given
            changeMemberLimit(1);
            reportNewNotes(member("reporter"), 2);
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            JsonNode detail = admin.json(admin.get("/api/admin/reports/" + lastReportId()));

            // Then
            List<String> kinds = new ArrayList<>();
            for (JsonNode alert : admin.json(admin.get("/api/admin/dashboard/review-alerts"))) {
                kinds.add(alert.get("kind")
                        .asString());
            }
            assertThat(kinds).contains("report-auto-block-skipped");
            assertThat(detail.get("autoBlockSkipped")
                    .asString()).isEqualTo("MEMBER_LIMIT");
        }
    }

    @Nested
    @DisplayName("submitFormal 테스트")
    class SubmitFormalTest {

        @Test
        @DisplayName("상한을 넘은 회원 신고에 정식 신고서가 오면 그때 막고, 그 수도 같은 값까지 따로 센다")
        void submitFormal_memberOverLimit_blocksUpToSameNumberSeparately() {
            // Given
            changeMemberLimit(1);
            AdminBrowser reporter = member("reporter");
            reportNewNote(reporter);
            long first = createNote();
            MockHttpServletResponse firstReceived = report(reporter, first);
            long second = createNote();
            MockHttpServletResponse secondReceived = report(reporter, second);
            boolean before = hidden(first);

            // When
            List<Integer> statuses = List.of(submitFormal(reporter, firstReceived), submitFormal(reporter,
                    secondReceived));

            // Then
            assertThat(statuses + " " + before + " " + hidden(first) + " " + hidden(second) + " " + lastReport() + " "
                    + lastAudit("report.formal")).isEqualTo(
                            "[201, 201] false true false OPEN/false/member-limit -/formal-limit");
        }
    }

    @Nested
    @DisplayName("settings 테스트")
    class SettingsTest {

        @Test
        @DisplayName("상한을 늘리면 다시 시작하지 않아도 늘린 만큼 바로 더 막는다. 넘어서 막지 않은 신고는 센 수에 들지 않는다")
        void settings_raisedLimit_blocksExactlyTheDifference() {
            // Given
            changeMemberLimit(1);
            AdminBrowser reporter = member("reporter");
            reportNewNotes(reporter, 4);

            // When
            changeMemberLimit(3);

            // Then
            assertThat(reportNewNotes(reporter, 3)).containsExactly(true, true, false);
        }

        @Test
        @DisplayName("상한을 이미 막은 수보다 작게 줄이면 다음 신고부터 막지 않는다")
        void settings_loweredLimit_stopsAtOnce() {
            // Given
            AdminBrowser reporter = member("reporter");
            reportNewNotes(reporter, 3);

            // When
            changeMemberLimit(2);

            // Then
            assertThat(reportNewNote(reporter)).isFalse();
        }

        @Test
        @DisplayName("범위 밖의 값은 받지 않고 그 칸을 알린다")
        void settings_outOfRange_isRejected() {
            // Given, When
            MockHttpServletResponse response = saveLimits(101);

            // Then
            assertThat(response.getStatus() + " " + admins.newBrowser()
                    .json(response)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString()).isEqualTo("400 " + MEMBER_PER_DAY);
        }
    }
}
