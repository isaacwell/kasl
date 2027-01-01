package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.ADMIN;
import static dev.isaacwell.kasl.comment.CommentFixtures.MEMBER;
import static dev.isaacwell.kasl.comment.CommentFixtures.MEMBER_PASSWORD;
import static dev.isaacwell.kasl.comment.CommentFixtures.PASSWORD;
import static dev.isaacwell.kasl.comment.CommentFixtures.PUBLIC;
import static dev.isaacwell.kasl.comment.CommentFixtures.TYPE;
import static dev.isaacwell.kasl.comment.CommentFixtures.activeMember;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.email;
import static dev.isaacwell.kasl.comment.CommentFixtures.formToken;
import static dev.isaacwell.kasl.comment.CommentFixtures.guestBody;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.json;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.superuser;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeAsGuest;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeVerified;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.internal.CommentLifecycle;
import dev.isaacwell.kasl.comment.internal.Comments;
import dev.isaacwell.kasl.comment.internal.MemberCommentLinks;
import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.moderation.internal.Reports;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.trash.TrashOperations;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 처리 중인 신고가 있는 댓글의 삭제: 작성자가 지우면 공개·작성자 화면에서는 지운 것과 같고 내용은 신고 처리가 끝날 때까지 남아 관리자 신고 상세에서만 보인다. 처리가 끝나면 그 트랜잭션에서
 * 비운다(해제·조치하지 않음이어도 되살리지 않는다). 신고가 없으면 바로 비운다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentDeleteHoldTest {

    private static final String REPORT = "/api/public/reports";

    private static final String REPORT_ADMIN = "/api/admin/reports";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TrashOperations trash;

    @Autowired
    private CommentLifecycle lifecycle;

    @Autowired
    private MemberCommentLinks links;

    @Autowired
    private Reports reports;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        CommentFixtures.cleanUp(mails, admins);
    }

    private AdminBrowser guest(String ip) {
        return admins.newBrowser()
                .remoteAddress(ip);
    }

    /** 다른 방문자가 그 댓글을 신고한다. 신고의 id를 돌려준다. */
    private long report(long commentId, String reason, String ip) {
        MockHttpServletResponse response = guest(ip).postJson(REPORT, "{\"targetType\":\"comment\",\"targetId\":"
                + commentId + ",\"reason\":\"" + reason + "\",\"illegalKinds\":null}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        return superuser().sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE");
    }

    private static JsonNode reportView(AdminBrowser admin, long reportId) {
        return admin.json(admin.get(REPORT_ADMIN + "/" + reportId));
    }

    /** 신고를 처리한다(읽은 버전으로). 상태 코드를 돌려준다. */
    private static int handle(AdminBrowser admin, long reportId, String action) {
        long version = reportView(admin, reportId).get("version")
                .asLong();
        String extra = "TEMPORARY_BLOCK".equals(action) ? ",\"days\":7" : "";
        return admin.postJson(REPORT_ADMIN + "/" + reportId + "/handle", "{\"action\":\"" + action + "\"" + extra
                + ",\"note\":\"시험 처리\",\"version\":" + version + "}")
                .getStatus();
    }

    /** 관리자 신고 상세의 잠가 둔 내용(본문). 없으면 상태 코드. */
    private static String heldBody(AdminBrowser admin, long reportId) {
        MockHttpServletResponse response = admin.get(REPORT_ADMIN + "/" + reportId + "/held-content");
        if (response.getStatus() != 200) {
            return String.valueOf(response.getStatus());
        }
        return admin.json(response)
                .get("body")
                .asString();
    }

    private static String deleteAsGuest(AdminBrowser browser, long id) {
        MockHttpServletResponse response = browser.postJson(PUBLIC + "/" + id + "/delete", "{\"password\":" + json(
                PASSWORD) + "}");
        return response.getStatus() + ":" + response.getContentAsByteArray().length;
    }

    private static String publicItems(AdminBrowser browser, long postId) {
        return CommentFixtures.list(browser, postId)
                .get("items")
                .toString();
    }

    private static long writeAsMember(AdminBrowser member, long postId, String body) {
        MockHttpServletResponse response = CommentFixtures.postComment(member,
                "{\"type\":\"" + TYPE + "\",\"id\":" + postId
                        + ",\"parentId\":null,\"body\":" + json(body) + "}");
        assertThat(response.getStatus()).as("회원 작성의 상태 코드")
                .isEqualTo(201);
        return idOf(member, response);
    }

    @Nested
    @DisplayName("deleteGuest 테스트")
    class DeleteGuestTest {

        @Test
        @DisplayName("처리 중인 신고가 있는 댓글을 비밀번호로 지우면 응답과 공개 목록은 신고 없는 삭제와 같고 내용은 DB에 남는다")
        void deleteGuest_underReport_looksDeletedButKeepsContent() {
            // Given
            long plainPost = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long reportedPost = CommentFixtures.post(CommentFixtures.boardOf(plainPost), "ko", "PUBLISHED");
            AdminBrowser writer = guest("203.0.113.101");
            long plain = idOf(writer, writeAsGuest(writer, plainPost, null, "그냥 지울 글"));
            long reported = idOf(writer, writeAsGuest(writer, reportedPost, null, "신고된 글"));
            report(reported, "ABUSE", "203.0.113.102");

            // When
            String plainResponse = deleteAsGuest(writer, plain);
            String reportedResponse = deleteAsGuest(writer, reported);

            // Then
            assertThat(reportedResponse + " " + publicItems(writer, reportedPost) + " " + column(reported, "status"))
                    .isEqualTo(plainResponse + " " + publicItems(writer, plainPost) + " " + column(plain, "status"));
            assertThat(column(plain, "body") + " " + column(reported, "body")).isEqualTo("null 신고된 글");
        }

        @Test
        @DisplayName("잠가 둔 댓글의 내용과 삭제 요청 시각은 관리자 신고 상세에서만 보이고 댓글 관리 화면에는 본문이 없다")
        void deleteGuest_underReport_showsContentOnlyInReportDetail() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.103");
            long id = idOf(writer, writeAsGuest(writer, postId, null, "증거로 남을 글"));
            long reportId = report(id, "RIGHTS_INFRINGEMENT", "203.0.113.104");

            // When
            deleteAsGuest(writer, id);

            // Then
            AdminBrowser admin = reportAdmin();
            JsonNode deletion = reportView(admin, reportId).get("deletion");
            AdminBrowser commentAdmin = admins.loginAsSuperAdmin();
            JsonNode managed = commentAdmin.json(commentAdmin.get(ADMIN + "/" + id));
            assertThat(heldBody(admin, reportId) + " " + deletion.get("cause")
                    .asString() + " "
                    + deletion.get("requestedAt")
                            .isNull()
                    + " " + managed.get("body")
                            .isNull()
                    + " " + managed.get("authorName")
                            .isNull())
                    .isEqualTo("증거로 남을 글 AUTHOR false true true");
        }

        @Test
        @DisplayName("신고 처리 중의 삭제 요청은 내용 없이 감사 로그에 남고 다시 고치거나 지우려 하면 없는 댓글이다")
        void deleteGuest_underReport_auditsAndBecomesNotFound() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.105");
            long id = idOf(writer, writeAsGuest(writer, postId, null, "감사 기록 글"));
            report(id, "SPAM", "203.0.113.106");

            // When
            deleteAsGuest(writer, id);
            int again = writer.postJson(PUBLIC + "/" + id + "/delete", "{\"password\":" + json(PASSWORD) + "}")
                    .getStatus();
            int edit = writer.postJson(PUBLIC + "/" + id + "/edit", "{\"password\":" + json(PASSWORD)
                    + ",\"body\":\"바꿔 치기\",\"version\":" + column(id, "body_version") + "}")
                    .getStatus();

            // Then
            String detail = superuser().sql(
                    "SELECT detail::text FROM kasl_audit.audit_log WHERE action = 'report.delete-hold'")
                    .query(String.class)
                    .single();
            assertThat(again + " " + edit + " " + detail.contains("감사 기록 글") + " " + detail.contains("\"targetId\""))
                    .isEqualTo("404 404 false true");
        }

        @Test
        @DisplayName("신고가 없는 댓글은 그 자리에서 내용을 비운다")
        void deleteGuest_withoutReport_clearsAtOnce() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.107");
            long id = idOf(writer, writeAsGuest(writer, postId, null, "바로 지울 글"));

            // When
            deleteAsGuest(writer, id);

            // Then
            assertThat(column(id, "status") + " " + column(id, "body") + " " + column(id, "delete_held_at")).isEqualTo(
                    "DELETED null null");
        }

        @Test
        @DisplayName("처리가 끝난 신고만 있는 댓글은 그 자리에서 내용을 비운다")
        void deleteGuest_afterReportClosed_clearsAtOnce() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.108");
            long id = idOf(writer, writeAsGuest(writer, postId, null, "신고가 끝난 글"));
            long reportId = report(id, "SPAM", "203.0.113.109");
            handle(reportAdmin(), reportId, "DISMISS");

            // When
            deleteAsGuest(writer, id);

            // Then
            assertThat(column(id, "status") + " " + column(id, "body")).isEqualTo("DELETED null");
        }
    }

    @Nested
    @DisplayName("deleteOwn 테스트")
    class DeleteOwnTest {

        private static final String CONTENT = "/api/member/auth/suspended/content";

        /** 회원을 정지하고, 그 회원으로 본인 확인을 마친 브라우저를 돌려준다. */
        private AdminBrowser createSuspended(String name) {
            superuser().sql("""
                    UPDATE kasl.member SET status = 'SUSPENDED', suspended_at = :now, status_changed_at = :now
                     WHERE email = :email
                    """)
                    .param("now", Timestamp.from(clock.instant()))
                    .param("email", email(name))
                    .update();
            AdminBrowser browser = admins.newBrowser();
            assertThat(browser.json(browser.postJson("/api/member/auth/login", "{\"email\":" + json(email(name))
                    + ",\"password\":" + json(MEMBER_PASSWORD) + "}"))
                    .path("selfServiceAvailable")
                    .asBoolean()).as("표를 받았는지")
                    .isTrue();
            return browser;
        }

        private static List<String> summaries(AdminBrowser browser) {
            List<String> found = new ArrayList<>();
            browser.json(browser.get(CONTENT))
                    .at("/groups/0/items")
                    .forEach(item -> found.add(item.get("summary")
                            .asString()));
            return found;
        }

        @Test
        @DisplayName("정지된 회원은 자기 댓글만 보고 지우며, 남의 댓글은 404이고 댓글 작성는 401이다")
        void deleteOwn_suspendedMember_deletesOnlyOwn() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "IMMEDIATE");
            long own = writeAsMember(activeMember(admins, mails, email("suspended"), "정지 회원"), postId, "지울 댓글");
            long others = writeAsMember(activeMember(admins, mails, email("bystander"), "다른 회원"), postId, "남의 댓글");
            AdminBrowser browser = createSuspended("suspended");
            List<String> before = summaries(browser);

            // When
            List<Integer> statuses = List.of(browser.delete(CONTENT + "/comments/" + others)
                    .getStatus(),
                    browser.delete(CONTENT + "/comments/" + own)
                            .getStatus(),
                    browser.delete(MEMBER + "/" + others)
                            .getStatus(),
                    CommentFixtures.postComment(browser, "{\"type\":\"" + TYPE + "\",\"id\":" + postId
                            + ",\"parentId\":null,\"body\":\"정지 중의 댓글\"}")
                            .getStatus());

            // Then
            assertThat(before + " " + statuses + " " + summaries(browser) + " " + column(own, "body") + " " + column(
                    others, "body")).isEqualTo("[지울 댓글] [404, 204, 401, 401] [] null 남의 댓글");
        }

        @Test
        @DisplayName("신고 처리 중인 댓글을 지우면 응답과 목록은 지운 댓글과 같고 내용은 신고 처리가 끝날 때까지 남는다")
        void deleteOwn_underReport_keepsContentUntilHandled() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "IMMEDIATE");
            long id = writeAsMember(activeMember(admins, mails, email("reported"), "신고된 회원"), postId, "신고된 댓글");
            long reportId = report(id, "ABUSE", "203.0.113.141");
            AdminBrowser browser = createSuspended("reported");

            // When
            int status = browser.delete(CONTENT + "/comments/" + id)
                    .getStatus();

            // Then
            List<String> after = summaries(browser);
            String held = column(id, "status") + " " + column(id, "body");
            handle(reportAdmin(), reportId, "DISMISS");
            assertThat(status + " " + after + " " + held + " " + column(id, "body")).isEqualTo(
                    "204 [] DELETED 신고된 댓글 null");
        }
    }

    @Nested
    @DisplayName("handle 테스트")
    class HandleTest {

        @Test
        @DisplayName("조치하지 않음으로 끝내도 작성자가 삭제를 요청한 댓글은 되살아나지 않고 그 트랜잭션에서 내용이 비워진다")
        void handle_dismissAfterAuthorDelete_clearsContent() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.111");
            long id = idOf(writer, writeAsGuest(writer, postId, null, "조치하지 않을 글"));
            long reportId = report(id, "ABUSE", "203.0.113.112");
            deleteAsGuest(writer, id);
            AdminBrowser admin = reportAdmin();

            // When
            int status = handle(admin, reportId, "DISMISS");

            // Then
            assertThat(status + " " + column(id, "status") + " " + column(id, "body") + " " + column(id,
                    "delete_held_at") + " " + publicItems(writer, postId) + " " + heldBody(admin, reportId)).isEqualTo(
                            "200 DELETED null null [] 404");
        }

        @Test
        @DisplayName("임시조치한 뒤 작성자가 지운 댓글은 차단 해제로 끝내도 공개로 돌아오지 않고 내용이 비워진다")
        void handle_restoreAfterAuthorDelete_doesNotRepublish() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.113");
            long id = idOf(writer, writeAsGuest(writer, postId, null, "임시조치된 글"));
            long reportId = report(id, "RIGHTS_INFRINGEMENT", "203.0.113.114");
            AdminBrowser admin = reportAdmin();
            handle(admin, reportId, "TEMPORARY_BLOCK");
            deleteAsGuest(writer, id);
            String held = heldBody(admin, reportId);

            // When
            int status = handle(admin, reportId, "RESTORE");

            // Then
            assertThat(held + " " + status + " " + column(id, "status") + " " + column(id, "body") + " " + publicItems(
                    writer, postId)).isEqualTo("임시조치된 글 200 DELETED null []");
        }

        @Test
        @DisplayName("작성자가 지운 뒤에는 읽어 둔 버전으로 처리할 수 없다(409): 삭제 요청을 본 뒤에 처리하게 한다")
        void handle_staleVersionAfterAuthorDelete_isConflict() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.115");
            long id = idOf(writer, writeAsGuest(writer, postId, null, "버전이 바뀌는 글"));
            long reportId = report(id, "ABUSE", "203.0.113.116");
            AdminBrowser admin = reportAdmin();
            long before = reportView(admin, reportId).get("version")
                    .asLong();
            deleteAsGuest(writer, id);

            // When
            int status = admin.postJson(REPORT_ADMIN + "/" + reportId + "/handle",
                    "{\"action\":\"DISMISS\",\"note\":\"시험 처리\",\"version\":" + before + "}")
                    .getStatus();

            // Then
            assertThat(status + " " + column(id, "body")).isEqualTo("409 버전이 바뀌는 글");
        }

        @Test
        @DisplayName("신고가 여러 건이면 모두 끝났을 때 내용을 비운다")
        void handle_severalReports_clearsWhenAllClosed() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.117");
            long id = idOf(writer, writeAsGuest(writer, postId, null, "두 번 신고된 글"));
            long first = report(id, "ABUSE", "203.0.113.118");
            long second = report(id, "SPAM", "203.0.113.119");
            deleteAsGuest(writer, id);
            AdminBrowser admin = reportAdmin();
            handle(admin, first, "DISMISS");
            String afterFirst = column(id, "body");

            // When
            handle(admin, second, "DISMISS");

            // Then
            assertThat(afterFirst + " " + column(id, "body")).isEqualTo("두 번 신고된 글 null");
        }

        @Test
        @DisplayName("신고로 지우면 잠가 둔 내용도 비워지고 자리 문구는 신고로 삭제(REMOVED)다")
        void handle_removeAfterAuthorDelete_clearsAsReportRemoval() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.120");
            long id = idOf(writer, writeAsGuest(writer, postId, null, "신고로 지울 글"));
            long reportId = report(id, "ABUSE", "203.0.113.121");
            deleteAsGuest(writer, id);

            // When
            handle(reportAdmin(), reportId, "REMOVE");

            // Then
            assertThat(column(id, "body") + " " + column(id, "report_removed") + " " + column(id, "delete_held_at"))
                    .isEqualTo("null true null");
        }
    }

    @Nested
    @DisplayName("deleteByLink 테스트")
    class DeleteByLinkTest {

        @Test
        @DisplayName("삭제 확인 링크로 지워도 처리 중인 신고가 있으면 내용은 신고 상세에 남는다")
        void deleteByLink_underReport_keepsContentForReport() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.123");
            String address = "guest-hold-0199@example.org";
            LogLeakMarkers.register("guest-hold-0199");
            String token = formToken(writer, postId);
            long id = idOf(writer, writeVerified(writer, mails, guestBody(postId, null, "손님", "링크로 지울 신고 글", token)
                    .replace("}", ",\"email\":" + json(address) + ",\"emailConsent\":true}")));
            long reportId = report(id, "ABUSE", "203.0.113.124");
            writer.postJson(PUBLIC + "/" + id + "/delete-link", "{\"email\":" + json(address) + "}");
            String link = mails.tokenOf(mails.lastTo(address));
            LogLeakMarkers.register(link);

            // When
            int status = writer.postJson(PUBLIC + "/delete-by-link", "{\"token\":" + json(link) + "}")
                    .getStatus();

            // Then
            assertThat(status + " " + column(id, "status") + " " + heldBody(reportAdmin(), reportId)).isEqualTo(
                    "204 DELETED 링크로 지울 신고 글");
        }
    }

    @Nested
    @DisplayName("deleteMember 테스트")
    class DeleteMemberTest {

        @Test
        @DisplayName("회원이 처리 중인 신고가 있는 자기 댓글을 지우면 응답과 내가 작성한 댓글 목록은 신고 없는 삭제와 같고 내용은 신고 상세에 남는다")
        void deleteMember_underReport_looksDeletedToAuthor() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            AdminBrowser member = activeMember(admins, mails, email("hold"), "글쓴이");
            long plain = writeAsMember(member, postId, "그냥 지울 회원 글");
            long reported = writeAsMember(member, postId, "신고된 회원 글");
            long reportId = report(reported, "ABUSE", "203.0.113.126");

            // When
            int plainStatus = member.delete(MEMBER + "/" + plain)
                    .getStatus();
            int reportedStatus = member.delete(MEMBER + "/" + reported)
                    .getStatus();

            // Then
            JsonNode mine = member.json(member.get(MEMBER + "/mine"));
            assertThat(plainStatus + " " + reportedStatus + " " + mine.get("total")
                    .asInt() + " "
                    + mine.get("items")
                            .size()
                    + " " + member.delete(MEMBER + "/" + reported)
                            .getStatus()
                    + " " + heldBody(reportAdmin(), reportId)).isEqualTo(plainStatus + " " + plainStatus
                            + " 0 0 404 신고된 회원 글");
        }
    }

    @Nested
    @DisplayName("detach 테스트")
    class DetachTest {

        @Test
        @DisplayName("탈퇴하며 삭제를 골라도 처리 중인 신고가 있는 댓글의 내용은 야간 정리가 비우지 않고 신고 처리가 끝나면 비워진다")
        void detach_deleteUnderReport_keepsUntilReportCloses() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            AdminBrowser member = activeMember(admins, mails, email("leave"), "떠남");
            long plain = writeAsMember(member, postId, "탈퇴로 지울 글");
            long reported = writeAsMember(member, postId, "탈퇴해도 남을 신고 글");
            long reportId = report(reported, "ABUSE", "203.0.113.128");

            // When
            member.postJson("/api/member/me/withdrawal", "{\"currentPassword\":" + json(MEMBER_PASSWORD)
                    + ",\"contentChoice\":\"DELETE\"}");
            links.purgeDetached();
            AdminBrowser admin = reportAdmin();
            String held = column(plain, "body") + " " + heldBody(admin, reportId) + " " + publicItems(admins
                    .newBrowser(), postId);
            handle(admin, reportId, "DISMISS");

            // Then
            assertThat(held + " " + column(reported, "body")).isEqualTo("null 탈퇴해도 남을 신고 글 [] null");
        }
    }

    @Nested
    @DisplayName("onPurged 테스트")
    class OnPurgedTest {

        @Test
        @DisplayName("처리 중인 신고가 있는 댓글이 달린 글을 영구 삭제해도 그 댓글은 관리자 신고 상세에 남고 나머지 댓글은 바로 지워진다")
        void onPurged_reportedComment_staysForReport() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.130");
            long root = idOf(writer, writeAsGuest(writer, postId, null, "원 댓글"));
            long reported = idOf(writer, writeAsGuest(writer, postId, root, "신고된 답글"));
            long other = idOf(writer, writeAsGuest(writer, postId, null, "다른 댓글"));
            long reportId = report(reported, "ABUSE", "203.0.113.131");
            superuser().sql("UPDATE kasl.board_post SET deleted_at = now(), status = 'HIDDEN' WHERE id = :id")
                    .param("id", postId)
                    .update();

            // When
            trash.purge(TYPE, postId);

            // Then
            AdminBrowser admin = reportAdmin();
            assertThat(heldBody(admin, reportId) + " " + reportView(admin, reportId).get("deletion")
                    .get("cause")
                    .asString() + " " + column(other, "id") + " " + column(root, "body") + " "
                    + column(reported,
                            "status"))
                    .isEqualTo("신고된 답글 OWNER_PURGED null null DELETED");
        }

        @Test
        @DisplayName("글이 영구 삭제된 뒤 남겨 둔 댓글은 신고 처리가 끝나면 비워지고 매일 정리가 빈 묶음까지 지운다")
        void onPurged_reportClosedLater_clearsAndCleansThread() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.132");
            long reported = idOf(writer, writeAsGuest(writer, postId, null, "글과 함께 지워질 신고 글"));
            long reportId = report(reported, "ABUSE", "203.0.113.133");
            superuser().sql("UPDATE kasl.board_post SET deleted_at = now(), status = 'HIDDEN' WHERE id = :id")
                    .param("id", postId)
                    .update();
            trash.purge(TYPE, postId);
            handle(reportAdmin(), reportId, "DISMISS");
            String cleared = column(reported, "body");

            // When
            lifecycle.cleanupDaily();

            // Then
            Integer threads = superuser().sql("SELECT count(*) FROM kasl.comment_thread")
                    .query(Integer.class)
                    .single();
            assertThat(cleared + " " + column(reported, "id") + " " + threads).isEqualTo("null null 0");
        }
    }

    @Nested
    @DisplayName("apply 테스트")
    class ApplyTest {

        @Test
        @DisplayName("복원 뒤 다시 적용하는 작성자 삭제도 처리 중인 신고가 있으면 내용을 비우지 않고 잠가 둔다")
        void apply_authorDeleteUnderReport_holdsAgain() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.135");
            long id = idOf(writer, writeAsGuest(writer, postId, null, "복원된 신고 글"));
            long reportId = report(id, "ABUSE", "203.0.113.136");
            ReplayRecord record = new ReplayRecord(clock.instant(), "test", 1, Comments.REPLAY_CLOSE, ReplayTarget.of(
                    CommentFeature.TYPE, id), "tx", Map.of("action", "delete", "by", "author"));

            // When
            lifecycle.apply(record);

            // Then
            assertThat(column(id, "status") + " " + heldBody(reportAdmin(), reportId)).isEqualTo("DELETED 복원된 신고 글");
        }
    }

    @Nested
    @DisplayName("purgeHourly 테스트")
    class PurgeHourlyTest {

        @Test
        @DisplayName("처리 중인 신고가 걸린 댓글의 작성자 IP 해시는 보관 기한이 지나도 비우지 않고 신고가 걸리지 않은 댓글의 것만 비운다")
        void purgeHourly_pendingReport_keepsIpHash() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.140");
            long reported = idOf(writer, writeAsGuest(writer, postId, null, "신고된 댓글"));
            long plain = idOf(writer, writeAsGuest(writer, postId, null, "신고되지 않은 댓글"));
            report(reported, "ABUSE", "203.0.113.141");
            clock.advance(Duration.ofDays(8));

            // When
            lifecycle.purgeHourly();

            // Then
            assertThat(column(reported, "ip_hash IS NOT NULL") + " " + column(plain, "ip_hash IS NOT NULL"))
                    .isEqualTo("true false");
        }

        @Test
        @DisplayName("임시조치로 막아 둔 동안에도 IP 해시를 남기고 신고 처리가 끝나면 다음 실행이 비운다")
        void purgeHourly_reportClosed_clearsIpHashOnNextRun() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.142");
            long id = idOf(writer, writeAsGuest(writer, postId, null, "막아 둔 댓글"));
            long reportId = report(id, "RIGHTS_INFRINGEMENT", "203.0.113.143");
            handle(reportAdmin(), reportId, "TEMPORARY_BLOCK");
            clock.advance(Duration.ofDays(8));
            lifecycle.purgeHourly();
            String blocked = column(id, "ip_hash IS NOT NULL");
            handle(reportAdmin(), reportId, "RESTORE");

            // When
            lifecycle.purgeHourly();

            // Then
            assertThat(blocked + " " + column(id, "ip_hash IS NOT NULL")).isEqualTo("true false");
        }
    }

    @Nested
    @DisplayName("heldDeletionIds 테스트")
    class HeldDeletionIdsTest {

        @Test
        @DisplayName("신고 행만 끝나고 마무리가 불리지 않아 남은 잠가 둔 댓글은 매일 점검이 찾아 내용을 비운다")
        void heldDeletionIds_missedFinish_sweepClearsContent() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.150");
            long id = idOf(writer, writeAsGuest(writer, postId, null, "마무리를 놓친 글"));
            report(id, "ABUSE", "203.0.113.151");
            deleteAsGuest(writer, id);
            String held = column(id, "body");
            superuser().sql("UPDATE kasl.report SET status = 'DISMISSED', handled_at = now() WHERE target_id = :id")
                    .param("id", id)
                    .update();

            // When
            int finished = reports.finishMissedDeletions();

            // Then
            assertThat(held + " " + finished + " " + column(id, "body") + " " + column(id, "delete_held_at"))
                    .isEqualTo("마무리를 놓친 글 1 null null");
        }

        @Test
        @DisplayName("신고가 처리 중인 잠가 둔 댓글은 매일 점검이 건드리지 않는다")
        void heldDeletionIds_pendingReport_sweepKeepsContent() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.152");
            long id = idOf(writer, writeAsGuest(writer, postId, null, "아직 판단할 글"));
            report(id, "ABUSE", "203.0.113.153");
            deleteAsGuest(writer, id);

            // When
            int finished = reports.finishMissedDeletions();

            // Then
            assertThat(finished + " " + column(id, "body")).isEqualTo("0 아직 판단할 글");
        }
    }
}
