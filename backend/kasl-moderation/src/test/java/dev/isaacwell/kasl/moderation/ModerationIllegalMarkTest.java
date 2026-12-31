package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.i18n.TypeNames;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.GuestPosts;
import dev.isaacwell.kasl.moderation.internal.ReportRecords;
import dev.isaacwell.kasl.moderation.internal.MeasureRecord;
import dev.isaacwell.kasl.moderation.internal.Reports;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 다른 사유로 접수됐다가 처리 중에 불법촬영물등으로 확인한 신고. 관리자가 삭제나 심의 요청을 하면서 세부 사유로 표시하면 접수 사유는 그대로 두고, 그때부터 불법촬영물등 신고의 절차(보관 기간 3년 하한,
 * 신고기록목록, 심의, 수사기관 신고 기록, 확인 뒤 해제, 다시 자동 차단하지 않는 판단, 제목 가림)를 받는다. 사이트는 사전조치의무사업자이고 처리 기록을 1년으로 골랐으며, 아청법 제34조 ②의 신고의무
 * 기관(학교)이다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class,
        ModerationGuestReportTest.Targets.class}, properties = {"kasl.legal.telecom-business=yes",
                "kasl.legal.preventive-measure-operator=yes",
                "kasl.legal.records-retention-years=1", "kasl.legal.request-documents-retention-months=6",
                "kasl.legal.child-protection-facilities=school"})
class ModerationIllegalMarkTest {

    private static final String ADMIN = "/api/admin/reports";

    private static final String FORMAL = "/api/public/reports/formal";

    private static final String MARK = "\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private GuestPosts posts;

    @Autowired
    private TypeNames typeNames;

    @Autowired
    private Reports reports;

    @Autowired
    private ReportRecords records;

    private int nextIp = 1;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        posts.reset();
        clock.reset();
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private String nextIp() {
        return "203.0.113." + nextIp++;
    }

    /** 비회원이 그 주소에서 글을 신고한다. 신고의 id를 돌려준다. */
    private long report(long postId, String reason, String ip, String extra) {
        MockHttpServletResponse response = admins.newBrowser()
                .remoteAddress(ip)
                .postJson(ReportLookup.PUBLIC_PATH, "{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + postId
                        + ",\"reason\":\"" + reason + "\"" + extra + "}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        return superuser().sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    private long report(long postId, String reason) {
        String extra = "ILLEGAL_FILMING".equals(reason) ? ",\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]" : "";
        return report(postId, reason, nextIp(), extra);
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE");
    }

    /** 관리자가 신고를 처리한다. 버전은 지금 값을 읽어 넣는다. */
    private MockHttpServletResponse handle(AdminBrowser admin, long reportId, String fields) {
        long version = admin.json(admin.get(ADMIN + "/" + reportId))
                .get("version")
                .asLong();
        return admin.postJson(ADMIN + "/" + reportId + "/handle", "{" + fields + ",\"note\":\"직접 확인함\",\"version\":"
                + version + "}");
    }

    private void handleOk(AdminBrowser admin, long reportId, String fields) {
        assertThat(handle(admin, reportId, fields).getStatus()).as("처리 응답")
                .isEqualTo(200);
    }

    /** 신고 행의 상태, 접수 사유, 불법촬영물등 여부, 표시 여부, 세부 사유. */
    private static String row(long reportId) {
        return superuser().sql("""
                SELECT status || ' ' || reason || ' ' || illegal || ' ' || (illegal_marked_at IS NOT NULL) || ' '
                       || coalesce(array_to_string(illegal_kinds, ','), '-')
                  FROM kasl.report WHERE id = :id
                """)
                .param("id", reportId)
                .query(String.class)
                .single();
    }

    private static List<String> errorFields(AdminBrowser browser, MockHttpServletResponse response) {
        List<String> fields = new ArrayList<>();
        for (JsonNode error : browser.json(response)
                .path("errors")) {
            fields.add(error.get("field")
                    .asString());
        }
        return fields;
    }

    private static String reportsOf(long postId) {
        return superuser().sql("""
                SELECT coalesce(string_agg(reason || '/' || status || '/' || illegal, ' ' ORDER BY id), 'none')
                  FROM kasl.report
                 WHERE target_type = :type AND target_id = :id
                """)
                .param("type", GuestPosts.TYPE)
                .param("id", postId)
                .query(String.class)
                .single();
    }

    private Instant yearsAfterNow(int years) {
        return KstTime.toDateTime(clock.instant())
                .plusYears(years)
                .toInstant();
    }

    @Nested
    @DisplayName("handle 테스트")
    class HandleTest {

        @Test
        @DisplayName("스팸 신고를 표시하며 지우면 접수 사유는 그대로 두고 불법촬영물등 신고가 되며 감사 로그에 표시가 남는다")
        void handle_removeWithMark_marksAndKeepsReason() {
            // Given
            long post = posts.create();
            long reportId = report(post, "SPAM");
            AdminBrowser admin = reportAdmin();

            // When
            MockHttpServletResponse response = handle(admin, reportId, "\"action\":\"REMOVE\"," + MARK);

            // Then
            JsonNode view = admin.json(response);
            String audited = superuser()
                    .sql("""
                            SELECT (detail ->> 'reason') || ' ' || (detail ->> 'illegalMarked') || ' ' || (detail -> 'illegalKinds' ->> 0)
                              FROM kasl_audit.audit_log WHERE action = 'report.handle'
                            """)
                    .query(String.class)
                    .single();
            assertThat(response.getStatus() + " " + row(reportId) + " " + view.get("illegalFilming")
                    .asBoolean() + " "
                    + view.get("illegalMarkedAt")
                            .isNull()
                    + " " + posts.removed(post) + " " + audited).isEqualTo(
                            "200 REMOVED SPAM true true NONCONSENSUAL_FILMING true false true SPAM true NONCONSENSUAL_FILMING");
        }

        @Test
        @DisplayName("표시한 신고에는 정식 신고의 결과 통지 기한이 생기지 않는다")
        void handle_removeWithMark_hasNoNotice() {
            // Given
            long post = posts.create();
            long reportId = report(post, "ABUSE");
            AdminBrowser admin = reportAdmin();

            // When
            JsonNode view = admin.json(handle(admin, reportId, "\"action\":\"REMOVE\"," + MARK));

            // Then
            int contacts = superuser().sql("SELECT count(*) FROM kasl.report_contact")
                    .query(Integer.class)
                    .single();
            assertThat(view.get("notice")
                    .isNull() + " " + contacts).isEqualTo("true 0");
        }

        @Test
        @DisplayName("신고의무 기관이 스팸 신고를 성착취물로 표시해 지우면서 수사기관 신고 기록이 없으면 400이고 표시도 남지 않는다")
        void handle_markChildMaterialWithoutInvestigator_rejectsAndRollsBack() {
            // Given
            long post = posts.create();
            long reportId = report(post, "SPAM");
            AdminBrowser admin = reportAdmin();

            // When
            MockHttpServletResponse response = handle(admin, reportId,
                    "\"action\":\"REMOVE\",\"illegalKinds\":[\"CHILD_SEXUAL_EXPLOITATION\"]");

            // Then
            assertThat(response.getStatus() + " " + errorFields(admin, response) + " " + row(reportId)).isEqualTo(
                    "400 [investigatorReportedOn] OPEN SPAM false false -");
        }

        @Test
        @DisplayName("성착취물로 표시해 지우면서 수사기관 신고 기록을 적으면 지운다")
        void handle_markChildMaterialWithInvestigator_removes() {
            // Given
            long post = posts.create();
            long reportId = report(post, "SPAM");
            AdminBrowser admin = reportAdmin();

            // When
            MockHttpServletResponse response = handle(admin, reportId,
                    "\"action\":\"REMOVE\",\"illegalKinds\":[\"CHILD_SEXUAL_EXPLOITATION\"],\"investigatorReportedOn\":\""
                            + KstTime.today(clock) + "\",\"investigatorAgency\":\"가상경찰서 여성청소년과\"");

            // Then
            assertThat(response.getStatus() + " " + row(reportId)).isEqualTo(
                    "200 REMOVED SPAM true true CHILD_SEXUAL_EXPLOITATION");
        }

        @Test
        @DisplayName("스팸 신고를 표시하며 심의를 요청하면 막고, 해당 회신이면 지운다. 성착취물이면 저장한 세부 사유로 수사기관 신고 기록을 받는다")
        void handle_reviewRequestWithMark_blocksThenRemovesOnApplicable() {
            // Given
            long post = posts.create();
            long reportId = report(post, "SPAM");
            AdminBrowser admin = reportAdmin();
            handleOk(admin, reportId, "\"action\":\"REVIEW_REQUEST\",\"illegalKinds\":[\"CHILD_SEXUAL_EXPLOITATION\"]");
            String requested = row(reportId) + " " + posts.blocked(post);

            // When
            MockHttpServletResponse withoutInvestigator = handle(admin, reportId,
                    "\"action\":\"REVIEW_RESULT\",\"reviewResult\":\"APPLICABLE\"");
            MockHttpServletResponse removed = handle(admin, reportId,
                    "\"action\":\"REVIEW_RESULT\",\"reviewResult\":\"APPLICABLE\",\"investigatorReportedOn\":\""
                            + KstTime.today(clock) + "\",\"investigatorAgency\":\"가상경찰서 여성청소년과\"");

            // Then
            assertThat(requested + " " + withoutInvestigator.getStatus() + " " + removed.getStatus() + " " + row(
                    reportId) + " " + posts.removed(post)).isEqualTo(
                            "BLOCKED SPAM true true CHILD_SEXUAL_EXPLOITATION true 400 200 "
                                    + "REMOVED SPAM true true CHILD_SEXUAL_EXPLOITATION true");
        }

        @Test
        @DisplayName("표시한 신고가 비해당이면 임시조치는 409, 확인 없는 해제는 400이고, 확인하고 풀면 그 글은 다시 자동 차단하지 않는다")
        void handle_markedNotApplicable_followsIllegalFilmingRules() {
            // Given
            long post = posts.create();
            long reportId = report(post, "SPAM");
            AdminBrowser admin = reportAdmin();
            handleOk(admin, reportId, "\"action\":\"REVIEW_REQUEST\"," + MARK);
            handleOk(admin, reportId, "\"action\":\"REVIEW_RESULT\",\"reviewResult\":\"NOT_APPLICABLE\"");

            // When
            int temporary = handle(admin, reportId, "\"action\":\"TEMPORARY_BLOCK\",\"days\":7").getStatus();
            int unconfirmed = handle(admin, reportId, "\"action\":\"RESTORE\"").getStatus();
            int confirmed = handle(admin, reportId, "\"action\":\"RESTORE\",\"confirmedNotIllegal\":true")
                    .getStatus();
            long again = report(post, "ILLEGAL_FILMING");

            // Then
            String skipped = superuser()
                    .sql("SELECT status || ' ' || auto_block_skipped FROM kasl.report WHERE id = :id")
                    .param("id", again)
                    .query(String.class)
                    .single();
            assertThat(temporary + " " + unconfirmed + " " + confirmed + " " + posts.blocked(post) + " " + skipped)
                    .isEqualTo("409 400 200 false OPEN reviewed-before");
        }

        @Test
        @DisplayName("위원회가 심의하지 않기로 하면 통보받은 사유가 꼭 있어야 하고, 차단을 유지한 채 다시 관리자의 판단을 기다린다")
        void handle_notReviewed_needsReasonAndKeepsBlocked() {
            // Given
            long post = posts.create();
            long reportId = report(post, "ILLEGAL_FILMING");
            AdminBrowser admin = reportAdmin();
            handleOk(admin, reportId, "\"action\":\"REVIEW_REQUEST\"");
            int waiting = reports.urgentCount();

            // When
            MockHttpServletResponse blank = handle(admin, reportId,
                    "\"action\":\"REVIEW_RESULT\",\"reviewResult\":\"NOT_REVIEWED\",\"reviewReason\":\" \"");
            JsonNode view = admin.json(handle(admin, reportId,
                    "\"action\":\"REVIEW_RESULT\",\"reviewResult\":\"NOT_REVIEWED\",\"reviewReason\":\"보완하지 않음\""));

            // Then
            String audited = superuser().sql("""
                    SELECT (detail ->> 'reviewResult') || ' ' || (detail ->> 'reviewReason') FROM kasl_audit.audit_log
                     WHERE action = 'report.handle' ORDER BY id DESC LIMIT 1
                    """)
                    .query(String.class)
                    .single();
            assertThat(waiting + " " + blank.getStatus() + " " + errorFields(admin, blank) + " " + view.get("status")
                    .asString() + " "
                    + view.get("review")
                            .get("reason")
                            .asString()
                    + " " + posts.blocked(post) + " " + reports.urgentCount() + " " + audited).isEqualTo(
                            "0 400 [reviewReason] BLOCKED 보완하지 않음 true 1 NOT_REVIEWED 보완하지 않음");
        }

        @Test
        @DisplayName("심의하지 않음 통보 뒤에는 비해당과 같다: 확인 없는 해제는 400, 확인하면 풀리고, 다시 심의를 요청할 수 없다")
        void handle_afterNotReviewed_followsNotApplicableRules() {
            // Given
            long post = posts.create();
            long reportId = report(post, "ILLEGAL_FILMING");
            AdminBrowser admin = reportAdmin();
            handleOk(admin, reportId, "\"action\":\"REVIEW_REQUEST\"");
            handleOk(admin, reportId,
                    "\"action\":\"REVIEW_RESULT\",\"reviewResult\":\"NOT_REVIEWED\",\"reviewReason\":\"보완하지 않음\"");

            // When
            int again = handle(admin, reportId, "\"action\":\"REVIEW_REQUEST\"").getStatus();
            int unconfirmed = handle(admin, reportId, "\"action\":\"RESTORE\"").getStatus();
            JsonNode restored = admin.json(handle(admin, reportId,
                    "\"action\":\"RESTORE\",\"confirmedNotIllegal\":true"));

            // Then
            assertThat(again + " " + unconfirmed + " " + restored.get("status")
                    .asString() + " "
                    + restored.get("review")
                            .get("reason")
                            .asString()
                    + " " + posts.blocked(post)).isEqualTo("409 400 RESTORED 보완하지 않음 false");
        }

        @Test
        @DisplayName("임시조치 중인 권리침해 신고를 표시하며 심의를 요청하면 임시조치 기한을 비우고 막은 채 두며, 그 뒤 임시조치는 409다")
        void handle_temporaryBlockedRightsWithReviewMark_clearsMeasure() {
            // Given
            long post = posts.create();
            long reportId = report(post, "RIGHTS_INFRINGEMENT");
            AdminBrowser admin = reportAdmin();
            handleOk(admin, reportId, "\"action\":\"TEMPORARY_BLOCK\",\"days\":7");

            // When
            handleOk(admin, reportId, "\"action\":\"REVIEW_REQUEST\"," + MARK);
            int temporary = handle(admin, reportId, "\"action\":\"TEMPORARY_BLOCK\",\"days\":7").getStatus();

            // Then
            String measure = superuser().sql(
                    "SELECT (measure_until IS NULL) || ' ' || (review_requested_on IS NOT NULL) FROM kasl.report WHERE id = :id")
                    .param("id", reportId)
                    .query(String.class)
                    .single();
            assertThat(row(reportId) + " " + measure + " " + posts.blocked(post) + " " + temporary).isEqualTo(
                    "BLOCKED RIGHTS_INFRINGEMENT true true NONCONSENSUAL_FILMING true true true 409");
        }

        @Test
        @DisplayName("세부 사유는 불법촬영물등이 아닌 신고의 삭제·심의 요청에만 받는다. 심의 요청에는 꼭 있어야 하고 이미 표시한 신고에 다시 주면 400이다")
        void handle_invalidIllegalKinds_rejects() {
            // Given
            AdminBrowser admin = reportAdmin();
            long spam = report(posts.create(), "SPAM");
            long illegal = report(posts.create(), "ILLEGAL_FILMING");
            long reviewed = report(posts.create(), "SPAM");
            handleOk(admin, reviewed, "\"action\":\"REVIEW_REQUEST\"," + MARK);

            // When
            List<String> results = List.of(handle(admin, spam, "\"action\":\"DISMISS\"," + MARK), handle(admin, spam,
                    "\"action\":\"TEMPORARY_BLOCK\",\"days\":7," + MARK),
                    handle(admin, spam,
                            "\"action\":\"REVIEW_REQUEST\""),
                    handle(admin, illegal, "\"action\":\"REMOVE\"," + MARK),
                    handle(admin, reviewed, "\"action\":\"REMOVE\"," + MARK))
                    .stream()
                    .map(response -> response.getStatus() + ":" + errorFields(admin, response))
                    .toList();

            // Then
            assertThat(String.join(" ", results) + " " + row(spam)).isEqualTo(
                    "400:[illegalKinds] 400:[illegalKinds] 400:[illegalKinds] 400:[illegalKinds] 400:[illegalKinds]"
                            + " OPEN SPAM false false -");
        }

        @Test
        @DisplayName("처리가 끝난 신고는 표시할 수 없다(409)")
        void handle_markClosedReport_conflicts() {
            // Given
            AdminBrowser admin = reportAdmin();
            long reportId = report(posts.create(), "SPAM");
            handleOk(admin, reportId, "\"action\":\"DISMISS\"");

            // When
            MockHttpServletResponse response = handle(admin, reportId, "\"action\":\"REMOVE\"," + MARK);

            // Then
            assertThat(response.getStatus() + " " + row(reportId)).isEqualTo("409 DISMISSED SPAM false false -");
        }

        @Test
        @DisplayName("기관 요청으로 막은 신고 행은 표시해도 409다")
        void handle_markLegalRequestRow_conflicts() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            MockHttpServletResponse created = admin.postJson("/api/admin/legal-requests",
                    "{\"basis\":\"KCSC_CORRECTION\","
                            + "\"measure\":\"DELETE_OR_BLOCK\",\"requester\":\"시험심의위원회\",\"opinion\":\"GIVEN\","
                            + "\"notifyAuthor\":false,\"notifyReason\":\"시험\",\"receivedOn\":\"" + KstTime.today(clock)
                            + "\",\"targets\":[{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + post
                            + "}]}");
            assertThat(created.getStatus()).as("기관 요청 등록")
                    .isEqualTo(201);
            long reportId = superuser().sql("SELECT id FROM kasl.report WHERE legal_request_id IS NOT NULL")
                    .query(Long.class)
                    .single();

            // When
            MockHttpServletResponse response = handle(admin, reportId, "\"action\":\"REMOVE\"," + MARK);

            // Then
            assertThat(response.getStatus() + " " + superuser().sql(
                    "SELECT illegal_marked_at IS NULL FROM kasl.report WHERE id = :id")
                    .param("id", reportId)
                    .query(Boolean.class)
                    .single()).isEqualTo("409 true");
        }

        @Test
        @DisplayName("같은 글의 다른 신고는 닫히지 않고 제목은 가려진다")
        void handle_markOneOfTwo_othersStayOpenAndTitleHidden() {
            // Given
            long post = posts.create();
            long marked = report(post, "SPAM");
            long other = report(post, "ABUSE");
            AdminBrowser admin = reportAdmin();

            // When
            handleOk(admin, marked, "\"action\":\"REMOVE\"," + MARK);

            // Then
            JsonNode view = admin.json(admin.get(ADMIN + "/" + other));
            assertThat(row(other) + " " + view.get("targetTitleHidden")
                    .asString()).isEqualTo("OPEN ABUSE false false - ILLEGAL_FILMING");
        }
    }

    @Nested
    @DisplayName("get 테스트")
    class GetTest {

        private boolean withoutReview(AdminBrowser admin, long reportId) {
            return admin.json(admin.get(ADMIN + "/" + reportId))
                    .get("formalWithoutReview")
                    .asBoolean();
        }

        @Test
        @DisplayName("위원회에 보내지 않는다는 안내를 받고 낸 정식 신고서면 상세에 그 사실을 알린다")
        void get_formalWithoutReviewConsent_isMarked() {
            // Given
            long reportId = report(posts.create(), "ILLEGAL_FILMING");
            AdminBrowser admin = reportAdmin();
            boolean noForm = withoutReview(admin, reportId);
            superuser().sql("""
                    INSERT INTO kasl.report_contact (report_id, kind, sealed, locale, consent_version, consented_at,
                                                     notice_due_on, created_at)
                    VALUES (:id, 'ILLEGAL_FILMING_FORMAL', 'v1.test', 'ko', '1', now(), current_date + 14, now())
                    """)
                    .param("id", reportId)
                    .update();
            boolean withReview = withoutReview(admin, reportId);

            // When
            superuser().sql("UPDATE kasl.report_contact SET consent_version = '1-no-review' WHERE report_id = :id")
                    .param("id", reportId)
                    .update();

            // Then
            assertThat(noForm + " " + withReview + " " + withoutReview(admin, reportId)).isEqualTo("false false true");
        }
    }

    @Nested
    @DisplayName("report 테스트")
    class ReportTest {

        @Test
        @DisplayName("불법촬영물등이 아닌 사유의 신고에 세부 사유를 주면 받지 않는다")
        void report_spamWithKinds_rejects() {
            // Given
            long post = posts.create();
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress(nextIp());

            // When
            MockHttpServletResponse response = visitor.postJson(ReportLookup.PUBLIC_PATH, "{\"targetType\":\""
                    + GuestPosts.TYPE + "\",\"targetId\":" + post + ",\"reason\":\"SPAM\"," + MARK + "}");

            // Then
            int count = superuser().sql("SELECT count(*) FROM kasl.report")
                    .query(Integer.class)
                    .single();
            assertThat(response.getStatus() + " " + errorFields(visitor, response) + " " + count).isEqualTo(
                    "400 [illegalKinds] 0");
        }

        @Test
        @DisplayName("심의를 요청하는 사이트의 신고 응답은 신고서의 정보가 위원회에 전달될 수 있다고 알린다")
        void report_reviewSite_answersReviewProvision() {
            // Given
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress(nextIp());

            // When
            JsonNode receipt = visitor.json(visitor.postJson(ReportLookup.PUBLIC_PATH, "{\"targetType\":\""
                    + GuestPosts.TYPE + "\",\"targetId\":" + posts.create() + ",\"reason\":\"ILLEGAL_FILMING\"," + MARK
                    + "}"));

            // Then
            assertThat(receipt.get("reviewProvision")
                    .asBoolean()).isTrue();
        }

        @Test
        @DisplayName("표시한 권리침해 신고의 신고인이 같은 글을 불법촬영물등으로 다시 신고하면 새 신고가 되고 정식 신고 기한은 새 접수일부터다")
        void report_sameReporterAfterMark_createsNewFormalReport() {
            // Given
            long post = posts.create();
            String ip = nextIp();
            long rights = report(post, "RIGHTS_INFRINGEMENT", ip,
                    ",\"email\":\"rights-0801@example.com\",\"emailConsent\":true");
            AdminBrowser admin = reportAdmin();
            handleOk(admin, rights, "\"action\":\"REVIEW_REQUEST\"," + MARK);
            clock.advance(Duration.ofDays(2));

            // When
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress(ip);
            JsonNode receipt = visitor.json(visitor.postJson(ReportLookup.PUBLIC_PATH, "{\"targetType\":\""
                    + GuestPosts.TYPE + "\",\"targetId\":" + post + ",\"reason\":\"ILLEGAL_FILMING\"," + MARK + "}"));
            LogLeakMarkers.register("표시뒤다시신고한사람", "01000008011");
            MockHttpServletResponse formal = visitor.postJson(FORMAL, "{\"token\":\"" + receipt.get("formalToken")
                    .asString()
                    + "\",\"name\":\"표시뒤다시신고한사람\",\"phone\":\"01000008011\",\"email\":\"formal-0801@example.com\","
                    + "\"consent\":true}");

            // Then
            LocalDate due = KstTime.today(clock)
                    .plusDays(14);
            assertThat(formal.getStatus() + " " + visitor.json(formal)
                    .get("noticeDueOn")
                    .asString() + " " + reportsOf(post)).isEqualTo("201 " + due
                            + " RIGHTS_INFRINGEMENT/BLOCKED/true ILLEGAL_FILMING/BLOCKED/true");
        }
    }

    @Nested
    @DisplayName("purgeRecords 테스트")
    class PurgeRecordsTest {

        @Test
        @DisplayName("고른 1년이 지나면 표시하지 않은 스팸 신고는 지우고 표시한 스팸 신고는 3년 남긴다")
        void purgeRecords_afterOneYear_keepsMarked() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            long marked = report(post, "SPAM");
            long other = report(post, "SPAM");
            handleOk(admin, marked, "\"action\":\"REMOVE\"," + MARK);
            handleOk(admin, other, "\"action\":\"DISMISS\"");
            clock.set(yearsAfterNow(2));

            // When
            reports.purgeRecords();

            // Then
            String remaining = superuser().sql("SELECT string_agg(id::text, ',' ORDER BY id) FROM kasl.report")
                    .query(String.class)
                    .single();
            assertThat(remaining).isEqualTo(Long.toString(marked));
        }

        @Test
        @DisplayName("표시한 신고도 처리 완료일부터 3년이 지나면 지운다")
        void purgeRecords_afterThreeYears_deletesMarked() {
            // Given
            AdminBrowser admin = reportAdmin();
            long marked = report(posts.create(), "SPAM");
            handleOk(admin, marked, "\"action\":\"REMOVE\"," + MARK);
            clock.set(yearsAfterNow(3));

            // When
            reports.purgeRecords();

            // Then
            int count = superuser().sql("SELECT count(*) FROM kasl.report")
                    .query(Integer.class)
                    .single();
            assertThat(count).isZero();
        }
    }

    @Nested
    @DisplayName("export 테스트")
    class ExportTest {

        @Test
        @DisplayName("신고기록목록에 표시한 신고가 \"처리 중 확인\"으로 접수 사유, 확인 일시와 함께 들고 표시하지 않은 신고는 빠진다")
        void export_markedReport_listedWithReasonAndMarkedAt() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            long marked = report(post, "SPAM");
            report(post, "ABUSE");
            handleOk(admin, marked, "\"action\":\"REMOVE\"," + MARK);
            LocalDate today = KstTime.today(clock);

            // When
            String csv = new String(records.export(today, today)
                    .getByteArray(), StandardCharsets.UTF_8);

            // Then
            List<String> lines = csv.lines()
                    .toList();
            assertThat(lines).hasSize(2);
            assertThat(lines.get(0)).contains("\"접수 사유\"", "\"처리 중 불법촬영물등으로 확인한 일시\"");
            assertThat(lines.get(1)).startsWith("\"처리 중 확인\",\"" + marked + "\"")
                    .contains("\"광고·도배\"");
        }

        @Test
        @DisplayName("신고기록목록의 대상 게시물은 내부 값이 아니라 화면과 같은 종류 이름과 번호이고, 시각은 한국 시간이다")
        void export_target_usesTypeNameAndKoreanTime() {
            // Given
            long post = posts.create();
            report(post, "ILLEGAL_FILMING");
            LocalDate today = KstTime.today(clock);

            // When
            String csv = new String(records.export(today, today)
                    .getByteArray(), StandardCharsets.UTF_8);

            // Then
            assertThat(csv).doesNotContain(GuestPosts.TYPE + ":")
                    .contains("\"" + typeNames.name(GuestPosts.TYPE) + " " + post + "번\"")
                    .contains("\"" + KstTime.toDateTime(clock.instant())
                            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) + "\"");
        }

        @Test
        @DisplayName("신고기록목록은 막은 상태를 법의 말인 \"접속차단\"으로 적는다")
        void export_blockedReport_usesAccessBlockTerm() {
            // Given
            long blocked = report(posts.create(), "ILLEGAL_FILMING");
            LocalDate today = KstTime.today(clock);

            // When
            String csv = new String(records.export(today, today)
                    .getByteArray(), StandardCharsets.UTF_8);

            // Then
            List<String> lines = csv.lines()
                    .toList();
            assertThat(lines.get(0)).contains("\"접수 즉시 접속차단\"");
            assertThat(lines.get(1)).startsWith("\"간편 신고\",\"" + blocked + "\"")
                    .contains("\"접속차단\",\"예\"");
        }
    }

    @Nested
    @DisplayName("replay 테스트")
    class ReplayTest {

        @Test
        @DisplayName("불법촬영물등으로 막은 기록을 다시 적용할 때 복원된 DB에 스팸 신고만 있으면 그것을 막고 불법촬영물등 신고를 한 건 남긴다")
        void blockForReplay_onlySpamReport_addsIllegalReport() {
            // Given
            long post = posts.create();
            report(post, "SPAM");

            // When
            boolean applied = reports.blockForReplay(GuestPosts.TYPE, post,
                    MeasureRecord.read(Map.of("reason", "ILLEGAL_FILMING")));

            // Then
            assertThat(applied + " " + reportsOf(post)).isEqualTo(
                    "true SPAM/BLOCKED/false ILLEGAL_FILMING/BLOCKED/true");
        }

        @Test
        @DisplayName("불법촬영물등으로 막은 기록을 다시 적용할 때 신고가 없으면 불법촬영물등 신고 한 건을 만든다")
        void blockForReplay_noReport_addsIllegalReport() {
            // Given
            long post = posts.create();

            // When
            reports.blockForReplay(GuestPosts.TYPE, post, MeasureRecord.read(Map.of("reason", "ILLEGAL_FILMING")));

            // Then
            assertThat(reportsOf(post)).isEqualTo("ILLEGAL_FILMING/BLOCKED/true");
        }

        @Test
        @DisplayName("불법촬영물등으로 지운 기록을 다시 적용할 때 복원된 DB에 스팸 신고만 있으면 그것을 닫고 불법촬영물등 신고를 삭제로 남긴다")
        void removeForReplay_onlySpamReport_addsRemovedIllegalReport() {
            // Given
            long post = posts.create();
            report(post, "SPAM");

            // When
            boolean applied = reports.removeForReplay(GuestPosts.TYPE, post,
                    MeasureRecord.read(Map.of("reason", "ILLEGAL_FILMING")));

            // Then
            String handled = superuser().sql("SELECT bool_and(handled_at IS NOT NULL)::text FROM kasl.report")
                    .query(String.class)
                    .single();
            assertThat(applied + " " + reportsOf(post) + " " + posts.removed(post) + " " + handled).isEqualTo(
                    "true SPAM/REMOVED/false ILLEGAL_FILMING/REMOVED/true true true");
        }

        @Test
        @DisplayName("불법촬영물등으로 지운 기록을 다시 적용할 때 신고가 없으면 불법촬영물등 신고를 삭제로 남긴다")
        void removeForReplay_noReport_addsRemovedIllegalReport() {
            // Given
            long post = posts.create();

            // When
            reports.removeForReplay(GuestPosts.TYPE, post, MeasureRecord.read(Map.of("reason", "ILLEGAL_FILMING")));

            // Then
            assertThat(reportsOf(post) + " " + posts.removed(post)).isEqualTo("ILLEGAL_FILMING/REMOVED/true true");
        }

        @Test
        @DisplayName("이미 지운 글이면 다시 적용은 아무것도 남기지 않는다")
        void removeForReplay_alreadyRemoved_addsNothing() {
            // Given
            long post = posts.create();
            posts.remove(post);

            // When
            boolean applied = reports.removeForReplay(GuestPosts.TYPE, post,
                    MeasureRecord.read(Map.of("reason", "ILLEGAL_FILMING")));

            // Then
            assertThat(applied + " " + reportsOf(post)).isEqualTo("false none");
        }

        @Test
        @DisplayName("스팸으로 지운 기록은 불법촬영물등 신고를 만들지 않는다")
        void removeForReplay_spamReason_addsNothing() {
            // Given
            long post = posts.create();
            report(post, "SPAM");

            // When
            reports.removeForReplay(GuestPosts.TYPE, post, MeasureRecord.read(Map.of("reason", "SPAM")));

            // Then
            assertThat(reportsOf(post)).isEqualTo("SPAM/REMOVED/false");
        }
    }

    @Nested
    @DisplayName("스키마 테스트")
    class SchemaTest {

        @Test
        @DisplayName("불법촬영물등이 아닌 접수 사유에 표시 없이 세부 사유를 넣거나, 불법촬영물등 접수 사유에 표시를 넣으면 DB가 거부한다")
        void insert_inconsistentMark_violatesCheck() {
            // Given
            String kindsWithoutMark = """
                    INSERT INTO kasl.report (target_type, target_id, reason, status, created_at, illegal_kinds)
                    VALUES ('guest-post', 1, 'SPAM', 'OPEN', now(), ARRAY['NONCONSENSUAL_FILMING'])
                    """;
            String markOnIllegal = """
                    INSERT INTO kasl.report (target_type, target_id, reason, status, created_at, illegal_kinds,
                                             illegal_marked_at)
                    VALUES ('guest-post', 1, 'ILLEGAL_FILMING', 'OPEN', now(), ARRAY['NONCONSENSUAL_FILMING'], now())
                    """;
            String markWithoutKinds = """
                    INSERT INTO kasl.report (target_type, target_id, reason, status, created_at, illegal_marked_at)
                    VALUES ('guest-post', 1, 'SPAM', 'OPEN', now(), now())
                    """;

            // When / Then
            for (String sql : List.of(kindsWithoutMark, markOnIllegal, markWithoutKinds)) {
                assertThatThrownBy(() -> superuser().sql(sql)
                        .update()).hasMessageContaining("report_illegal_");
            }
        }
    }
}
