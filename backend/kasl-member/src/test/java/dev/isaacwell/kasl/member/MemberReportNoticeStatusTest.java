package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication.NoteReportTarget;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 신고와 기관 요청의 통지는 계정의 상태를 가리지 않는다: 알릴 의무와 정보를 낼 의무를 정한 법이 정지된 게시자나 신고인을 빼지 않는다(정보통신망법 제44조의2 ②, 저작권법 제103조 ②, 제103조의3 ③,
 * 제133조의2 ③). 승인 대기 회원은 로그인할 수 없어 글이나 신고가 없는 것이 보통이지만, 있으면 같게 다룬다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = {"kasl.legal.telecom-business=yes",
        "kasl.legal.preventive-measure-operator=no"})
@DisplayName("계정 상태별 신고·기관 요청 통지 테스트")
class MemberReportNoticeStatusTest {

    private static final String REPORTS = "/api/admin/reports/";

    private static final String REQUESTS = "/api/admin/legal-requests";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MailOutbox outbox;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private static void setStatus(String email, String status) {
        MemberFixtures.superuser()
                .sql("""
                        UPDATE kasl.member
                           SET status = :status, suspended_at = CASE WHEN :status = 'SUSPENDED' THEN status_changed_at END
                         WHERE email = :email
                        """)
                .param("status", status)
                .param("email", email)
                .update();
    }

    /** 활성일 때 쓴 글을 남기고 그 상태가 된 회원의 글. */
    private long createNoteOf(String email, String status) {
        MemberFixtures.activeMember(admins, mails, email, "글쓴 회원");
        long noteId = createNote(MemberFixtures.memberId(email));
        setStatus(email, status);
        mails.clear();
        return noteId;
    }

    private static long createNote(@Nullable Long authorId) {
        return MemberFixtures.superuser()
                .sql("INSERT INTO site.member_note (member_id, body) VALUES (:memberId, '시험 글') RETURNING id")
                .param("memberId", authorId)
                .query(Long.class)
                .single();
    }

    private static long report(AdminBrowser reporter, long noteId) {
        assertThat(reporter.postJson("/api/public/reports", "{\"targetType\":\"" + NoteReportTarget.TYPE
                + "\",\"targetId\":" + noteId + ",\"reason\":\"OTHER\",\"illegalKinds\":null,\"detail\":\"시험 신고\"}")
                .getStatus()).as("신고의 상태 코드")
                .isEqualTo(201);
        return MemberFixtures.superuser()
                .sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE");
    }

    private void handle(long reportId, String action, @Nullable Integer days) {
        assertThat(reportAdmin().postJson(REPORTS + reportId + "/handle", "{\"action\":\"" + action + "\",\"days\":"
                + days + ",\"note\":\"시험 처리\",\"confirmedNotIllegal\":true,\"version\":0}")
                .getStatus()).as("처리의 상태 코드")
                .isEqualTo(200);
        outbox.deliverPending();
    }

    private JsonNode createRequest(AdminBrowser admin, String fields, long noteId) {
        MockHttpServletResponse response = admin.postJson(REQUESTS, "{" + fields + ",\"receivedOn\":\"" + KstTime
                .today(clock) + "\",\"targets\":[{\"targetType\":\"" + NoteReportTarget.TYPE + "\",\"targetId\":"
                + noteId + "}]}");
        assertThat(response.getStatus()).as("요청 등록의 상태 코드")
                .isEqualTo(201);
        return admin.json(response)
                .get("requests")
                .get(0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUSPENDED", "APPROVAL_PENDING", "GUARDIAN_REQUIRED"})
    @DisplayName("신고로 임시조치한 글의 게시자는 활성이 아니어도 조치 사실을 통지받는다")
    void handle_inactiveAuthor_isNotified(String status) {
        // Given
        String email = MemberFixtures.email("author");
        long reportId = report(admins.newBrowser(), createNoteOf(email, status));

        // When
        handle(reportId, "TEMPORARY_BLOCK", 7);

        // Then
        assertThat(mails.lastTo(email)
                .subject()).contains("임시조치");
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUSPENDED", "APPROVAL_PENDING", "GUARDIAN_REQUIRED"})
    @DisplayName("신고한 회원은 그 뒤에 활성이 아니게 되어도 처리 결과를 통지받는다")
    void handle_inactiveReporter_isNotified(String status) {
        // Given
        String email = MemberFixtures.email("reporter");
        AdminBrowser reporter = MemberFixtures.activeMember(admins, mails, email, "신고한 회원");
        long reportId = report(reporter, createNote(null));
        setStatus(email, status);
        mails.clear();

        // When
        handle(reportId, "DISMISS", null);

        // Then
        assertThat(mails.lastTo(email)
                .subject()).endsWith("신고 처리 결과 안내");
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUSPENDED", "APPROVAL_PENDING", "GUARDIAN_REQUIRED"})
    @DisplayName("기관 요청으로 조치한 글의 게시자는 활성이 아니어도 통지받는다")
    void legalRequest_inactiveAuthor_isNotified(String status) {
        // Given
        String email = MemberFixtures.email("ordered");
        long noteId = createNoteOf(email, status);

        // When
        createRequest(reportAdmin(), "\"basis\":\"KCSC_CORRECTION\",\"measure\":\"DELETE_OR_BLOCK\","
                + "\"requester\":\"시험심의위원회\",\"opinion\":\"GIVEN\",\"notifyAuthor\":true,"
                + "\"notifyReason\":\"시험\"", noteId);
        outbox.deliverPending();

        // Then
        assertThat(mails.lastTo(email)
                .text()).contains("시험심의위원회");
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUSPENDED", "APPROVAL_PENDING", "GUARDIAN_REQUIRED"})
    @DisplayName("계정 정지 명령의 대상 회원은 이미 활성이 아니어도 정지하기 전에 메일로 통지받는다")
    void suspension_inactiveMember_isNotified(String status) {
        // Given
        String email = MemberFixtures.email("suspended");
        long noteId = createNoteOf(email, status);
        AdminBrowser admin = reportAdmin();
        JsonNode request = createRequest(admin, "\"basis\":\"COPYRIGHT_ORDER\",\"measure\":\"SUSPEND_ACCOUNT\","
                + "\"requester\":\"문화체육관광부\"", noteId);

        // When
        admin.postJson(REQUESTS + "/" + request.get("id")
                .asLong() + "/suspension", "{\"targetId\":"
                        + request.at("/targets/0/id")
                                .asLong()
                        + ",\"days\":20,\"version\":" + request.get("version")
                                .asLong()
                        + "}");
        outbox.deliverPending();

        // Then
        assertThat(mails.lastTo(email)
                .text()).contains("경고를 3회 이상 받았고");
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUSPENDED", "APPROVAL_PENDING", "GUARDIAN_REQUIRED"})
    @DisplayName("정보 제공 명령에 낼 작성자의 연락처는 회원이 활성이 아니어도 나온다")
    void authorInfo_inactiveMember_hasContact(String status) {
        // Given
        String email = MemberFixtures.email("info");
        long noteId = createNoteOf(email, status);
        AdminBrowser admin = reportAdmin();
        JsonNode request = createRequest(admin, "\"basis\":\"COPYRIGHT_INFO_ORDER\",\"measure\":\"PROVIDE_INFO\","
                + "\"requester\":\"문화체육관광부장관\",\"notifyAuthor\":false,\"notifyReason\":\"시험\"", noteId);
        admin.reauthenticate();

        // When
        MockHttpServletResponse response = admin.get(REQUESTS + "/" + request.get("id")
                .asLong() + "/author-info?reason=test");

        // Then
        assertThat(admin.json(response)
                .at("/0/contact")
                .asString()).isEqualTo(email);
    }
}
