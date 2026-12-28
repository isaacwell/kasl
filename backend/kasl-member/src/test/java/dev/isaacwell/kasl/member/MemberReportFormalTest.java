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
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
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
 * 불법촬영물 정식 신고·심의·결과 통지·기관 요청·신고 기록 내려받기, 권리침해 신고인의 이메일, 임시조치의 30일 상한. 신고 대상은 테스트용 앱의 글({@code site.member_note})이다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = {"kasl.legal.telecom-business=yes",
        "kasl.legal.preventive-measure-operator=no"})
class MemberReportFormalTest {

    private static final String REPORT = "/api/public/reports";

    private static final String FORMAL = "/api/public/reports/formal";

    private static final String ADMIN = "/api/admin/reports";

    /** 테스트용 신고인 이름과 번호(실제 사람의 것이 아니다). 로그에 나오면 빌드가 실패한다. */
    private static final String NAME = "시험신고인가나다라마";

    private static final String PHONE = "010-0000-7311";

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
        LogLeakMarkers.register(NAME, "01000007311");
    }

    private static long createNote() {
        return MemberFixtures.superuser()
                .sql("INSERT INTO site.member_note (body) VALUES ('시험 글') RETURNING id")
                .query(Long.class)
                .single();
    }

    private static String illegalBody(long noteId, String kinds) {
        return "{\"targetType\":\"" + NoteReportTarget.TYPE + "\",\"targetId\":" + noteId
                + ",\"reason\":\"ILLEGAL_FILMING\",\"illegalKinds\":" + kinds + "}";
    }

    private static String formalBody(String token, String email, @Nullable Boolean consent) {
        return "{\"token\":" + MemberFixtures.json(token) + ",\"name\":" + MemberFixtures.json(NAME) + ",\"phone\":"
                + MemberFixtures.json(PHONE) + ",\"email\":" + MemberFixtures.json(email)
                + ",\"birthDate\":\"1990-01-02\",\"consent\":" + consent + "}";
    }

    private static String handleBody(String action, String extra, long version) {
        return "{\"action\":\"" + action + "\",\"note\":\"시험 처리\"" + extra + ",\"version\":" + version + "}";
    }

    private static String reportColumn(String column) {
        return MemberFixtures.superuser()
                .sql("SELECT coalesce(string_agg(" + column
                        + "::text, ',' ORDER BY id), 'none') FROM kasl.report")
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .single();
    }

    private static String contactColumn(String column) {
        return MemberFixtures.superuser()
                .sql("SELECT coalesce(string_agg(" + column + "::text, ','), 'none') FROM kasl.report_contact")
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .single();
    }

    private static boolean noteHidden(long noteId) {
        return Boolean.TRUE.equals(MemberFixtures.superuser()
                .sql("SELECT hidden FROM site.member_note WHERE id = :id")
                .param("id", noteId)
                .query(Boolean.class)
                .single());
    }

    private static long version(long reportId) {
        return MemberFixtures.superuser()
                .sql("SELECT version FROM kasl.report WHERE id = :id")
                .param("id", reportId)
                .query(Long.class)
                .single();
    }

    private static long lastReportId() {
        return MemberFixtures.superuser()
                .sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE", "reports:EXPORT");
    }

    /** 비회원이 불법촬영물을 신고하고 응답(일회용 값이 든)을 돌려준다. */
    private JsonNode reportIllegal(long noteId) {
        AdminBrowser guest = admins.newBrowser()
                .remoteAddress("203.0.113.41");
        MockHttpServletResponse response = guest.postJson(REPORT, illegalBody(noteId, "[\"NONCONSENSUAL_FILMING\","
                + "\"SYNTHETIC_MEDIA\"]"));
        assertThat(response.getStatus()).isEqualTo(201);
        return guest.json(response);
    }

    /** 불법촬영물 신고와 정식 신고를 함께 내고 신고의 id를 돌려준다. */
    private long reportFormally(long noteId, String email) {
        String token = reportIllegal(noteId).get("formalToken")
                .asString();
        MockHttpServletResponse response = admins.newBrowser()
                .postJson(FORMAL, formalBody(token, email, true));
        assertThat(response.getStatus()).isEqualTo(201);
        return lastReportId();
    }

    private List<String> alertKinds() {
        AdminBrowser admin = admins.loginAsSuperAdmin();
        List<String> kinds = new ArrayList<>();
        for (JsonNode alert : admin.json(admin.get("/api/admin/dashboard/review-alerts"))) {
            kinds.add(alert.get("kind")
                    .asString());
        }
        return kinds;
    }

    @Nested
    @DisplayName("report 테스트")
    class ReportTest {

        @Test
        @DisplayName("불법촬영물 신고는 세부 사유를 하나 이상 골라야 한다")
        void report_illegalFilmingWithoutKinds_isRejected() throws UnsupportedEncodingException {
            // Given
            long noteId = createNote();

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(REPORT, illegalBody(noteId, "[]"));

            // Then
            assertThat(response.getStatus() + " " + response.getContentAsString(StandardCharsets.UTF_8)
                    .contains("illegalKinds")).isEqualTo("400 true");
        }

        @Test
        @DisplayName("불법촬영물 신고는 세부 사유를 남기고 바로 차단하며 정식 신고를 이어 낼 일회용 값을 준다")
        void report_illegalFilming_storesKindsBlocksAndIssuesToken() {
            // Given
            long noteId = createNote();

            // When
            JsonNode receipt = reportIllegal(noteId);

            // Then
            assertThat(reportColumn("illegal_kinds") + " " + noteHidden(noteId) + " " + receipt.get("formalToken")
                    .asString()
                    .length()).isEqualTo("{NONCONSENSUAL_FILMING,SYNTHETIC_MEDIA} true 43");
        }

        @Test
        @DisplayName("불법촬영물이 아닌 신고에는 일회용 값을 주지 않는다")
        void report_otherReason_issuesNoToken() {
            // Given
            long noteId = createNote();

            // When
            AdminBrowser guest = admins.newBrowser();
            JsonNode receipt = guest.json(guest.postJson(REPORT, "{\"targetType\":\"" + NoteReportTarget.TYPE
                    + "\",\"targetId\":" + noteId + ",\"reason\":\"SPAM\"}"));

            // Then
            assertThat(receipt.get("formalToken")
                    .isNull()).isTrue();
        }

        @Test
        @DisplayName("권리침해 신고의 비회원 이메일은 동의 없이 받지 않는다")
        void report_rightsEmailWithoutConsent_isRejected() {
            // Given
            long noteId = createNote();

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(REPORT, "{\"targetType\":\"" + NoteReportTarget.TYPE + "\",\"targetId\":" + noteId
                            + ",\"reason\":\"RIGHTS_INFRINGEMENT\",\"email\":" + MemberFixtures.json(MemberFixtures
                                    .email("rights-noconsent"))
                            + "}");

            // Then
            assertThat(response.getStatus() + " " + contactColumn("kind")).isEqualTo("400 none");
        }

        @Test
        @DisplayName("권리침해 신고의 비회원 이메일은 암호화해 따로 두고, 조치하면 그 주소로 결과를 알린다")
        void report_rightsEmail_isSealedAndNotifiedOnHandle() {
            // Given
            long noteId = createNote();
            String email = MemberFixtures.email("rights-guest");
            admins.newBrowser()
                    .postJson(REPORT, "{\"targetType\":\"" + NoteReportTarget.TYPE + "\",\"targetId\":" + noteId
                            + ",\"reason\":\"RIGHTS_INFRINGEMENT\",\"email\":" + MemberFixtures.json(email)
                            + ",\"emailConsent\":true}");
            long reportId = lastReportId();

            // When
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle", "{\"action\":\"TEMPORARY_BLOCK\",\"days\":7,"
                    + "\"note\":\"시험 처리\",\"version\":0}");
            outbox.deliverPending();

            // Then
            assertThat(contactColumn("kind") + " " + contactColumn("sealed").contains("example.org") + " " + mails
                    .lastTo(email)
                    .subject()).endsWith("RIGHTS_EMAIL false [www.example.org] 신고하신 게시물에 임시조치가 적용되었습니다");
        }
    }

    @Nested
    @DisplayName("submitFormal 테스트")
    class SubmitFormalTest {

        @Test
        @DisplayName("정식 신고서는 신고 표와 따로 암호화해 두고 평문을 남기지 않는다. 처리 결과 기한은 신고일부터 14일이다")
        void submitFormal_validRequest_storesSealedContactWithDueDate() {
            // Given
            long noteId = createNote();
            String email = MemberFixtures.email("formal");

            // When
            reportFormally(noteId, email);

            // Then
            String sealed = contactColumn("sealed");
            assertThat(sealed.contains(NAME) + " " + sealed.contains("7311") + " " + contactColumn("kind") + " "
                    + contactColumn("notice_due_on") + " " + reportColumn("formal_at IS NOT NULL")).isEqualTo(
                            "false false ILLEGAL_FILMING_FORMAL " + KstTime.toDate(clock.instant())
                                    .plusDays(14) + " true");
        }

        @Test
        @DisplayName("코어의 주소 검사를 통과하지 못하는 이메일(주소 리터럴)로는 정식 신고를 받지 않는다")
        void submitFormal_addressLiteralEmail_isInvalid() {
            // Given
            String token = reportIllegal(createNote()).get("formalToken")
                    .asString();

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(FORMAL, formalBody(token, "victim@[127.0.0.1]", true));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("정식 신고를 받으면 신고인이 적은 주소로 접수 안내를 보낸다")
        void submitFormal_validRequest_sendsReceipt() {
            // Given
            String email = MemberFixtures.email("formal-receipt");

            // When
            reportFormally(createNote(), email);
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(email)
                    .subject()).endsWith("불법촬영물 등 신고·삭제요청을 받았습니다");
        }

        @Test
        @DisplayName("동의하지 않으면 정식 신고로 받지 않고, 차단은 그대로다")
        void submitFormal_withoutConsent_isRejectedAndKeepsBlock() {
            // Given
            long noteId = createNote();
            String token = reportIllegal(noteId).get("formalToken")
                    .asString();

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(FORMAL, formalBody(token, MemberFixtures.email("formal-noconsent"), false));

            // Then
            assertThat(response.getStatus() + " " + contactColumn("kind") + " " + noteHidden(noteId)).isEqualTo(
                    "400 none true");
        }

        @Test
        @DisplayName("일회용 값은 한 번만 쓸 수 있다")
        void submitFormal_tokenUsedTwice_isRejected() throws UnsupportedEncodingException {
            // Given
            long noteId = createNote();
            String token = reportIllegal(noteId).get("formalToken")
                    .asString();
            String email = MemberFixtures.email("formal-twice");
            admins.newBrowser()
                    .postJson(FORMAL, formalBody(token, email, true));

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(FORMAL, formalBody(token, email, true));

            // Then
            assertThat(response.getStatus() + " " + response.getContentAsString(StandardCharsets.UTF_8)
                    .contains("\"token\"")).isEqualTo("400 true");
        }

        @Test
        @DisplayName("신고 직후(30분)가 지나면 정식 신고를 낼 수 없다")
        void submitFormal_afterWindow_isRejected() {
            // Given
            String token = reportIllegal(createNote()).get("formalToken")
                    .asString();
            clock.advance(Duration.ofMinutes(31));

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(FORMAL, formalBody(token, MemberFixtures.email("formal-late"), true));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }
    }

    @Nested
    @DisplayName("handle 테스트")
    class HandleTest {

        @Test
        @DisplayName("불법촬영물 사유로 막은 글은 '불법촬영물이 아님'을 확인하지 않으면 풀 수 없다")
        void handle_restoreIllegalWithoutConfirmation_isRejected() throws UnsupportedEncodingException {
            // Given
            long noteId = createNote();
            reportIllegal(noteId);
            long reportId = lastReportId();

            // When
            MockHttpServletResponse response = reportAdmin().postJson(ADMIN + "/" + reportId + "/handle", handleBody(
                    "RESTORE", "", 0));

            // Then
            assertThat(response.getStatus() + " " + response.getContentAsString(StandardCharsets.UTF_8)
                    .contains("confirmedNotIllegal") + " " + noteHidden(noteId)).isEqualTo("400 true true");
        }

        @Test
        @DisplayName("심의를 요청한 글은 차단을 유지하고, 심의 중에는 풀 수 없다")
        void handle_restoreDuringReview_isConflict() {
            // Given
            long noteId = createNote();
            reportIllegal(noteId);
            long reportId = lastReportId();
            AdminBrowser admin = reportAdmin();
            admin.postJson(ADMIN + "/" + reportId + "/handle", handleBody("REVIEW_REQUEST", "", 0));

            // When
            MockHttpServletResponse response = admin.postJson(ADMIN + "/" + reportId + "/handle", handleBody("RESTORE",
                    ",\"confirmedNotIllegal\":true", version(reportId)));

            // Then
            assertThat(response.getStatus() + " " + reportColumn("status") + " " + reportColumn(
                    "review_requested_on IS NOT NULL") + " " + noteHidden(noteId)).isEqualTo("409 BLOCKED true true");
        }

        @Test
        @DisplayName("심의에서 '해당' 통보를 적으면 글을 지우고, 정식 신고인에게 결과를 알린다")
        void handle_reviewApplicable_removesAndNotifiesFormalReporter() {
            // Given
            long noteId = createNote();
            String email = MemberFixtures.email("formal-review");
            long reportId = reportFormally(noteId, email);
            AdminBrowser admin = reportAdmin();
            admin.postJson(ADMIN + "/" + reportId + "/handle", handleBody("REVIEW_REQUEST", "", version(reportId)));
            mails.clear();

            // When
            admin.postJson(ADMIN + "/" + reportId + "/handle", handleBody("REVIEW_RESULT",
                    ",\"reviewResult\":\"APPLICABLE\"", version(reportId)));
            outbox.deliverPending();

            // Then
            assertThat(reportColumn("status") + " " + reportColumn("review_result") + " " + contactColumn(
                    "result_notified_at IS NOT NULL") + " "
                    + mails.lastTo(email)
                            .subject())
                    .isEqualTo("REMOVED APPLICABLE true [www.example.org] 신고하신 게시물이 삭제되었습니다");
        }

        @Test
        @DisplayName("처리가 끝나면 정식 신고인 정보의 파기 시각을 3년 뒤로 정하고, 그때 정리 작업이 지운다")
        void handle_closedFormalReport_purgesContactAfterThreeYears() {
            // Given
            long reportId = reportFormally(createNote(), MemberFixtures.email("formal-purge"));
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle", handleBody("REMOVE", "", version(reportId)));
            clock.advance(Duration.ofDays(365 * 3 - 2));
            int early = reports.purgeContacts();
            clock.advance(Duration.ofDays(3));

            // When
            int purged = reports.purgeContacts();

            // Then
            assertThat(early + " " + purged + " " + contactColumn("kind") + " " + reportColumn(
                    "formal_at IS NOT NULL")).isEqualTo("0 1 none true");
        }

        @Test
        @DisplayName("권리침해 신고의 이메일은 처리가 끝나고 5일 안에 지운다")
        void handle_closedRightsReport_purgesEmailWithinFiveDays() {
            // Given
            long noteId = createNote();
            admins.newBrowser()
                    .postJson(REPORT, "{\"targetType\":\"" + NoteReportTarget.TYPE + "\",\"targetId\":" + noteId
                            + ",\"reason\":\"RIGHTS_INFRINGEMENT\",\"email\":" + MemberFixtures.json(MemberFixtures
                                    .email("rights-purge"))
                            + ",\"emailConsent\":true}");
            long reportId = lastReportId();
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle", handleBody("DISMISS", "", 0));
            clock.advance(Duration.ofDays(5)
                    .minusMinutes(30));

            // When
            int purged = reports.purgeContacts();

            // Then
            assertThat(purged + " " + contactColumn("kind")).isEqualTo("1 none");
        }

        @Test
        @DisplayName("불법촬영물 사유에는 임시조치를 쓰지 않는다(409)")
        void handle_temporaryBlockOnIllegal_isConflict() {
            // Given
            reportIllegal(createNote());
            long reportId = lastReportId();

            // When
            MockHttpServletResponse response = reportAdmin().postJson(ADMIN + "/" + reportId + "/handle",
                    "{\"action\":\"TEMPORARY_BLOCK\",\"days\":7,\"note\":\"시험\",\"version\":0}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("임시조치는 다시 걸어도 처음 건 때부터 30일을 넘길 수 없다")
        void handle_temporaryBlockBeyondThirtyDaysTotal_isRejected() throws UnsupportedEncodingException {
            // Given
            long noteId = createNote();
            admins.newBrowser()
                    .postJson(REPORT, "{\"targetType\":\"" + NoteReportTarget.TYPE + "\",\"targetId\":" + noteId
                            + ",\"reason\":\"RIGHTS_INFRINGEMENT\"}");
            long reportId = lastReportId();
            AdminBrowser admin = reportAdmin();
            admin.postJson(ADMIN + "/" + reportId + "/handle", "{\"action\":\"TEMPORARY_BLOCK\",\"days\":20,"
                    + "\"note\":\"시험\",\"version\":0}");
            clock.advance(Duration.ofDays(20));

            // When
            MockHttpServletResponse response = reportAdmin().postJson(ADMIN + "/" + reportId + "/handle",
                    "{\"action\":\"TEMPORARY_BLOCK\",\"days\":15,\"note\":\"시험\",\"version\":1}");

            // Then
            assertThat(response.getStatus() + " " + response.getContentAsString(StandardCharsets.UTF_8)
                    .contains("\"days\"")).isEqualTo("400 true");
        }
    }

    @Nested
    @DisplayName("extendNotice 테스트")
    class ExtendNoticeTest {

        @Test
        @DisplayName("처리 결과 통지 기한을 늘리면 신고인에게 사유와 예정일을 알린다")
        void extendNotice_first_notifiesReporter() {
            // Given
            String email = MemberFixtures.email("formal-extend");
            long reportId = reportFormally(createNote(), email);
            AdminBrowser admin = reportAdmin();
            String until = KstTime.toDate(clock.instant())
                    .plusDays(30)
                    .toString();
            mails.clear();

            // When
            int status = admin.postJson(ADMIN + "/" + reportId + "/notice-extension", "{\"until\":\"" + until
                    + "\",\"reason\":\"심의 회신을 기다림\",\"version\":" + version(reportId) + "}")
                    .getStatus();
            outbox.deliverPending();

            // Then
            assertThat(status + " " + mails.lastTo(email)
                    .text()
                    .contains("심의 회신을 기다림") + " " + lastExtensionAudit()).isEqualTo("200 true null|null");
        }

        @Test
        @DisplayName("두 번째 연장도 받고 감사 기록에 거듭한 연장과 앞의 예정일을 남긴다. 새 예정일은 앞의 예정일보다 늦어야 한다")
        void extendNotice_second_isAllowedAndRecordedAsRepeated() {
            // Given
            long reportId = reportFormally(createNote(), MemberFixtures.email("formal-extend-again"));
            AdminBrowser admin = reportAdmin();
            String first = KstTime.toDate(clock.instant())
                    .plusDays(30)
                    .toString();
            String second = KstTime.toDate(clock.instant())
                    .plusDays(45)
                    .toString();
            admin.postJson(ADMIN + "/" + reportId + "/notice-extension", "{\"until\":\"" + first
                    + "\",\"reason\":\"심의 회신을 기다림\",\"version\":" + version(reportId) + "}");

            // When
            int notLater = admin.postJson(ADMIN + "/" + reportId + "/notice-extension", "{\"until\":\"" + first
                    + "\",\"reason\":\"다시\",\"version\":" + version(reportId) + "}")
                    .getStatus();
            int later = admin.postJson(ADMIN + "/" + reportId + "/notice-extension", "{\"until\":\"" + second
                    + "\",\"reason\":\"다시\",\"version\":" + version(reportId) + "}")
                    .getStatus();

            // Then
            assertThat(notLater + " " + later + " " + lastExtensionAudit()).isEqualTo("400 200 true|" + first);
        }

        @Test
        @DisplayName("사전조치의무사업자가 아닌 사이트(질문 7이 아니요)는 연장 횟수를 제한하지 않는다고 응답에 알려 화면이 경고만 보이게 한다")
        void extendNotice_notPreventiveSite_isNotMarkedLimited() {
            // Given
            long reportId = reportFormally(createNote(), MemberFixtures.email("formal-extend-unlimited"));
            AdminBrowser admin = reportAdmin();
            String first = KstTime.toDate(clock.instant())
                    .plusDays(30)
                    .toString();
            admin.postJson(ADMIN + "/" + reportId + "/notice-extension", "{\"until\":\"" + first
                    + "\",\"reason\":\"심의 회신을 기다림\",\"version\":" + version(reportId) + "}");

            // When
            JsonNode notice = admin.json(admin.get(ADMIN + "/" + reportId))
                    .get("notice");

            // Then
            assertThat(notice.get("extensionLimited")
                    .asBoolean() + " "
                    + notice.get("extendedUntil")
                            .asString())
                    .isEqualTo("false " + first);
        }

        private String lastExtensionAudit() {
            return MemberFixtures.superuser()
                    .sql("""
                            SELECT coalesce(detail ->> 'repeated', 'null') || '|' || coalesce(detail ->> 'previousUntil', 'null')
                              FROM kasl_audit.audit_log
                             WHERE action = 'report.notice-extend' ORDER BY id DESC LIMIT 1
                            """)
                    .query(String.class)
                    .single();
        }
    }

    @Nested
    @DisplayName("registerAgency 테스트")
    class RegisterAgencyTest {

        @Test
        @DisplayName("기관·단체의 요청을 등록하면 글을 바로 막고 기관 요청으로 남는다")
        void registerAgency_validRequest_blocksAndStores() {
            // Given
            long noteId = createNote();

            // When
            AdminBrowser admin = reportAdmin();
            JsonNode created = admin.json(admin.postJson(ADMIN + "/agency", "{\"targetType\":\""
                    + NoteReportTarget.TYPE + "\",\"targetId\":" + noteId
                    + ",\"agencyName\":\"시험 상담소\",\"channel\":\"DOCUMENT\","
                    + "\"illegalKinds\":[\"CHILD_SEXUAL_EXPLOITATION\"]}"));

            // Then
            assertThat(created.get("reporter")
                    .asString() + " "
                    + created.get("status")
                            .asString()
                    + " " + noteHidden(noteId)).isEqualTo("AGENCY BLOCKED true");
        }

        @Test
        @DisplayName("개인 요청(피해자 등)을 등록하면 기관 이름 없이도 글을 바로 막고 개인 요청으로 남으며 감사 로그에 구분과 경로가 남는다")
        void registerAgency_personalRequest_blocksAndStores() {
            // Given
            long noteId = createNote();

            // When
            AdminBrowser admin = reportAdmin();
            MockHttpServletResponse response = admin.postJson(ADMIN + "/agency", "{\"requestKind\":\"PERSONAL\","
                    + "\"targetType\":\"" + NoteReportTarget.TYPE + "\",\"targetId\":" + noteId
                    + ",\"channel\":\"INQUIRY\",\"illegalKinds\":[\"NONCONSENSUAL_DISTRIBUTION\"],"
                    + "\"detail\":\"문의 접수 번호 12\"}");

            // Then
            JsonNode created = admin.json(response);
            String audit = MemberFixtures.superuser()
                    .sql("""
                            SELECT (detail ->> 'source') || ' ' || (detail ->> 'requestChannel')
                              FROM kasl_audit.audit_log WHERE action = 'report.create' ORDER BY id DESC LIMIT 1
                            """)
                    .query(String.class)
                    .single();
            assertThat(response.getStatus() + " " + created.get("reporter")
                    .asString() + " "
                    + created.get("agencyName")
                            .isNull()
                    + " " + created.get("agencyChannel")
                            .asString()
                    + " " + created.get("status")
                            .asString()
                    + " " + created.get("autoBlocked")
                            .asBoolean()
                    + " " + noteHidden(noteId) + " " + audit)
                    .isEqualTo("201 PERSONAL true INQUIRY BLOCKED true true personal INQUIRY");
        }

        @Test
        @DisplayName("구분과 맞지 않는 값은 400이다: 기관 요청에 기관 이름이 없거나 1:1 문의 경로를 고른 경우, 개인 요청에 공문 경로를 고른 경우")
        void registerAgency_fieldsNotMatchingKind_isRejected() {
            // Given
            long noteId = createNote();
            AdminBrowser admin = reportAdmin();
            String target = "\"targetType\":\"" + NoteReportTarget.TYPE + "\",\"targetId\":" + noteId
                    + ",\"illegalKinds\":[\"SYNTHETIC_MEDIA\"]";

            // When
            int agencyWithoutName = admin.postJson(ADMIN + "/agency", "{" + target + ",\"channel\":\"EMAIL\"}")
                    .getStatus();
            int agencyByInquiry = admin.postJson(ADMIN + "/agency", "{" + target
                    + ",\"agencyName\":\"시험 상담소\",\"channel\":\"INQUIRY\"}")
                    .getStatus();
            int personalByDocument = admin.postJson(ADMIN + "/agency", "{\"requestKind\":\"PERSONAL\"," + target
                    + ",\"channel\":\"DOCUMENT\"}")
                    .getStatus();

            // Then
            assertThat(agencyWithoutName + " " + agencyByInquiry + " " + personalByDocument + " " + noteHidden(noteId))
                    .isEqualTo("400 400 400 false");
        }

        @Test
        @DisplayName("신고 기록 내려받기의 구분 열에 개인 요청이 적히고 접수 경로가 함께 나온다")
        void export_personalRequest_isListedAsPersonal() throws UnsupportedEncodingException {
            // Given
            AdminBrowser admin = reportAdmin();
            admin.postJson(ADMIN + "/agency", "{\"requestKind\":\"PERSONAL\",\"targetType\":\""
                    + NoteReportTarget.TYPE + "\",\"targetId\":" + createNote()
                    + ",\"channel\":\"POST\",\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]}");

            // When
            MockHttpServletResponse response = admin.reauthenticate()
                    .get(ADMIN + "/export?" + todayPeriod() + "&reason=개인 요청 기록 확인");

            // Then
            String csv = response.getContentAsString(StandardCharsets.UTF_8);
            assertThat(response.getStatus() + " " + csv.contains("\"개인 요청\"") + " " + csv.contains("\"우편\""))
                    .isEqualTo("200 true true");
        }
    }

    /** 시계의 오늘 하루를 내려받기 기간으로 (기간은 꼭 있다) */
    private String todayPeriod() {
        LocalDate today = KstTime.toDate(clock.instant());
        return "from=" + today + "&to=" + today;
    }

    @Nested
    @DisplayName("formal·export 테스트")
    class FormalViewAndExportTest {

        @Test
        @DisplayName("정식 신고서 보기는 재인증을 받고, 서식의 칸을 푼 값으로 보인다")
        void formal_afterReauth_showsDecryptedForm() {
            // Given
            long reportId = reportFormally(createNote(), MemberFixtures.email("formal-view"));
            AdminBrowser admin = reportAdmin();
            int before = admin.get(ADMIN + "/" + reportId + "/formal")
                    .getStatus();

            // When
            JsonNode form = admin.json(admin.reauthenticate()
                    .get(ADMIN + "/" + reportId + "/formal"));

            // Then
            assertThat(before + " " + form.get("name")
                    .asString() + " "
                    + form.get("phone")
                            .asString()
                    + " " + form.get("location")
                            .asString())
                    .isEqualTo("403 " + NAME + " 01000007311 https://www.example.org/notes/"
                            + MemberFixtures.superuser()
                                    .sql("SELECT target_id FROM kasl.report WHERE id = :id")
                                    .param("id", reportId)
                                    .query(Long.class)
                                    .single());
        }

        @Test
        @DisplayName("신고 기록 내려받기는 정식·간편 신고를 구분하고, 정식 신고는 서식의 칸을 채우며 사유가 감사 로그에 남는다")
        void export_withReason_listsFormalAndSimpleReports() throws UnsupportedEncodingException {
            // Given
            reportFormally(createNote(), MemberFixtures.email("formal-export"));
            reportIllegal(createNote());
            AdminBrowser admin = reportAdmin().reauthenticate();

            // When
            MockHttpServletResponse response = admin.get(ADMIN + "/export?" + todayPeriod() + "&reason=심의 기관 요청");

            // Then
            String csv = response.getContentAsString(StandardCharsets.UTF_8);
            assertThat(response.getStatus() + " " + csv.contains("\"정식 신고\"") + " " + csv.contains("\"간편 신고\"")
                    + " " + csv.contains(NAME) + " " + MemberFixtures.auditActions()
                            .contains("personal-data.export"))
                    .isEqualTo("200 true true true true");
        }

        @Test
        @DisplayName("신고 기록 내려받기는 기간이 꼭 있고 한 번에 1년까지다")
        void export_withoutPeriodOrLongerThanAYear_isRejected() {
            // Given
            reportIllegal(createNote());
            AdminBrowser admin = reportAdmin().reauthenticate();
            LocalDate today = KstTime.toDate(clock.instant());

            // When
            int withoutPeriod = admin.get(ADMIN + "/export?reason=심의 기관 요청")
                    .getStatus();
            int oneYear = admin.get(ADMIN + "/export?from=" + today.minusYears(1)
                    .plusDays(1) + "&to=" + today + "&reason=심의 기관 요청")
                    .getStatus();
            int longer = admin.get(ADMIN + "/export?from=" + today.minusYears(1) + "&to=" + today
                    + "&reason=심의 기관 요청")
                    .getStatus();

            // Then
            assertThat(withoutPeriod + " " + oneYear + " " + longer).isEqualTo("400 200 400");
        }

        @Test
        @DisplayName("신고 기록 내려받기는 묶음 크기보다 많은 신고도 모두 담는다")
        void export_moreThanOneBatch_listsAllReports() throws UnsupportedEncodingException {
            // Given
            reportIllegal(createNote());
            long first = lastReportId();
            MemberFixtures.superuser()
                    .sql("""
                            INSERT INTO kasl.report (target_type, target_id, reason, status, auto_blocked, created_at)
                            SELECT target_type, target_id, reason, status, auto_blocked, created_at
                              FROM kasl.report, generate_series(1, 600)
                             WHERE id = :id
                            """)
                    .param("id", first)
                    .update();
            AdminBrowser admin = reportAdmin().reauthenticate();

            // When
            MockHttpServletResponse response = admin.get(ADMIN + "/export?" + todayPeriod() + "&reason=심의 기관 요청");

            // Then
            long lines = response.getContentAsString(StandardCharsets.UTF_8)
                    .lines()
                    .count();
            long reports = MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.report WHERE reason = 'ILLEGAL_FILMING'")
                    .query(Long.class)
                    .single();
            assertThat(lines).isEqualTo(reports + 1);
        }
    }

    @Nested
    @DisplayName("점검 알림 테스트")
    class ReviewAlertTest {

        @Test
        @DisplayName("임시조치가 3일 안에 끝나면 미리 점검 알림을 띄운다")
        void alerts_measureExpiringSoon_showsAlert() {
            // Given
            long noteId = createNote();
            admins.newBrowser()
                    .postJson(REPORT, "{\"targetType\":\"" + NoteReportTarget.TYPE + "\",\"targetId\":" + noteId
                            + ",\"reason\":\"RIGHTS_INFRINGEMENT\"}");
            reportAdmin().postJson(ADMIN + "/" + lastReportId() + "/handle",
                    "{\"action\":\"TEMPORARY_BLOCK\",\"days\":5,\"note\":\"시험\",\"version\":0}");
            clock.advance(Duration.ofDays(3));

            // When
            List<String> kinds = alertKinds();

            // Then
            assertThat(kinds).contains("report-measure-expiring")
                    .doesNotContain("report-measure-expired");
        }

        @Test
        @DisplayName("정식 신고의 결과 통지 기한이 3일 안이면 점검 알림을 띄운다")
        void alerts_noticeDueSoon_showsAlert() {
            // Given
            reportFormally(createNote(), MemberFixtures.email("formal-due"));
            clock.advance(Duration.ofDays(12));

            // When
            List<String> kinds = alertKinds();

            // Then
            assertThat(kinds).contains("report-notice-due");
        }
    }
}
