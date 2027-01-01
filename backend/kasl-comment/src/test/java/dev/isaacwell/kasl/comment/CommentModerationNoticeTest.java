package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.ADMIN;
import static dev.isaacwell.kasl.comment.CommentFixtures.MEMBER;
import static dev.isaacwell.kasl.comment.CommentFixtures.TYPE;
import static dev.isaacwell.kasl.comment.CommentFixtures.activeMember;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.email;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.json;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.superuser;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeAsGuest;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.internal.CommentAdmin;
import dev.isaacwell.kasl.comment.internal.CommentMails;
import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 관리자가 댓글을 직접 숨기거나 지울 때: 사유가 필수이고, 글쓴이에게 사실과 이유를 메일로 알린다. 댓글의 내용은 싣지 않는다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentModerationNoticeTest {

    private static final String GUEST_EMAIL = "guest-moderated-0199@example.org";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MailComposer composer;

    @Autowired
    private KaslLocales locales;

    @Autowired
    private CommentAdmin commentAdmin;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        CommentFixtures.cleanUp(mails, admins);
    }

    private AdminBrowser moderator() {
        return admins.loginWith("comments:VIEW", "comments:UPDATE", "comments:DELETE", "board:VIEW");
    }

    private AdminBrowser guest(String ip) {
        return admins.newBrowser()
                .remoteAddress(ip);
    }

    private long guestComment(long postId, String ip) {
        AdminBrowser browser = guest(ip);
        return idOf(browser, writeAsGuest(browser, postId, null, "숨길 비밀내용"));
    }

    private static long memberComment(AdminBrowser member, long postId, String body) {
        return idOf(member, CommentFixtures.postComment(member, "{\"type\":\"" + TYPE + "\",\"id\":" + postId
                + ",\"parentId\":null,\"body\":" + json(body) + "}"));
    }

    private static MockHttpServletResponse act(AdminBrowser admin, long id, String action, String reason) {
        return admin.postJson(ADMIN + "/" + id + "/actions", "{\"action\":\"" + action + "\",\"reason\":" + reason
                + "}");
    }

    /** 앞의 메일(가입 코드, 이메일 인증, 등록 안내)을 비운다. */
    private void forgetMails() {
        outbox.deliverPending();
        mails.clear();
    }

    private static String notified(String action) {
        return superuser().sql("SELECT string_agg(detail ->> 'authorNotified', ' ' ORDER BY id) FROM"
                + " kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(String.class)
                .single();
    }

    @Nested
    @DisplayName("act 테스트")
    class ActTest {

        @Test
        @DisplayName("사유 없이 숨기거나 지우면 하나씩이든 일괄이든 400이고 댓글은 그대로다")
        void act_closingWithoutReason_isRejected() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long id = guestComment(postId, "203.0.113.90");
            AdminBrowser admin = moderator();
            String bulk = "{\"ids\":[" + id + "],\"action\":\"";

            // When
            List<Integer> statuses = List.of(act(admin, id, "HIDE", "null").getStatus(), act(admin, id, "DELETE",
                    "null").getStatus(),
                    admin.postJson(ADMIN + "/bulk", bulk + "HIDE\"}")
                            .getStatus(),
                    admin.postJson(ADMIN + "/bulk", bulk + "DELETE\"}")
                            .getStatus());

            // Then
            assertThat(statuses).containsExactly(400, 400, 400, 400);
            assertThat(column(id, "status")).isEqualTo("PUBLISHED");
        }

        @Test
        @DisplayName("이용약관을 시행한 사이트에서는 이의를 이용약관에 기재된 문의처로 안내하고 그 주소를 싣는다")
        void act_termsEnforced_pointsToTerms() {
            // Given: 이용약관은 준비 단계에서 이미 시행했다(시행해야 회원이 가입할 수 있다)
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            AdminBrowser member = activeMember(admins, mails, email("terms"), "약관 본 이");
            long id = memberComment(member, postId, "숨길 비밀내용");
            forgetMails();

            // When
            act(moderator(), id, "HIDE", "\"SPAM\"");
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(email("terms"))
                    .text()).contains("이용약관에 기재된 문의처", "/terms")
                    .doesNotContain("사이트의 문의처");
        }

        @Test
        @DisplayName("회원의 댓글을 숨기면 정지된 회원에게도 글의 제목과 사유를 알리고 내용은 싣지 않는다")
        void act_hideMemberComment_mailsReasonWithoutBody() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            AdminBrowser member = activeMember(admins, mails, email("hidden"), "숨겨진 이");
            long id = memberComment(member, postId, "숨길 비밀내용");
            superuser().sql("UPDATE kasl.member SET status = 'SUSPENDED', suspended_at = now()")
                    .update();
            // 시행 중인 이용약관이 없을 때의 문구를 본다. 준비 단계가 시행한 약관을 치운다.
            superuser().sql("DELETE FROM kasl.policy_document WHERE kind = 'TERMS'")
                    .update();
            forgetMails();

            // When
            act(moderator(), id, "HIDE", "\"SPAM\"");
            outbox.deliverPending();

            // Then
            assertThat(mails.to(email("hidden"))).singleElement()
                    .satisfies(mail -> {
                        assertThat(mail.subject()).contains("댓글이 숨김 처리되었습니다");
                        assertThat(mail.text()).contains("\"시험 글\"", "사유: 광고·도배", "숨긴 것에 이의가 있으면 사이트의 문의처")
                                .doesNotContain("비밀내용", "/terms");
                    });
            assertThat(notified("comment.hide")).isEqualTo("true");
        }

        @Test
        @DisplayName("비회원의 댓글을 지우면 남긴 주소로 알리고, 주소가 없으면 알리지 못했다고 감사 기록에 남긴다")
        void act_deleteGuestComments_mailsWhenAddressKnown() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");
            AdminBrowser writer = guest("203.0.113.91");
            long known = idOf(writer, writeAsGuest(writer, mails, postId, null, "승인을 기다리는 비밀내용", GUEST_EMAIL, false));
            long unknown = guestComment(postId, "203.0.113.92");
            forgetMails();
            AdminBrowser admin = moderator();

            // When
            act(admin, known, "DELETE", "\"OTHER\"");
            act(admin, unknown, "DELETE", "\"OTHER\"");
            outbox.deliverPending();

            // Then
            assertThat(mails.all()).singleElement()
                    .satisfies(mail -> assertThat(mail.subject() + mail.text()).contains("댓글이 삭제되었습니다",
                            "그 밖의 금지 행위(도용·사칭, 불법 정보, 운영 방해 등)", "삭제한 댓글은 복구할 수 없습니다")
                            .doesNotContain("비밀내용", "이의"));
            assertThat(column(known, "guest_email") + " " + notified("comment.delete")).isEqualTo("null true false");
        }

        @Test
        @DisplayName("승인, 노출 점검의 가리기와 그 해제, 본인 삭제는 이 메일을 보내지 않는다")
        void act_otherActions_sendNothing() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");
            AdminBrowser writer = guest("203.0.113.93");
            long id = idOf(writer, writeAsGuest(writer, mails, postId, null, "여러 처리", GUEST_EMAIL, false));
            AdminBrowser admin = moderator();
            forgetMails();

            // When
            act(admin, id, "APPROVE", "null");
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> commentAdmin.hideForExposure(
                    id));
            act(admin, id, "UNHIDE", "null");
            int deleted = writer.postJson(CommentFixtures.PUBLIC + "/" + id + "/delete", "{\"password\":" + json(
                    CommentFixtures.PASSWORD) + "}")
                    .getStatus();
            outbox.deliverPending();

            // Then
            assertThat(deleted + " " + mails.all()
                    .size()).isEqualTo("204 0");
        }
    }

    @Nested
    @DisplayName("act 테스트: 숨김 해제")
    class UnhideTest {

        @Test
        @DisplayName("숨긴 것을 알린 비회원에게 숨김을 풀 때 사유 없이 한 통으로 알리고 감사 기록에 남긴다")
        void act_unhideTold_mailsShown() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.94");
            long id = idOf(writer, writeAsGuest(writer, mails, postId, null, "되돌릴 비밀내용", GUEST_EMAIL, false));
            AdminBrowser admin = moderator();
            act(admin, id, "HIDE", "\"SPAM\"");
            forgetMails();

            // When
            act(admin, id, "UNHIDE", "null");
            outbox.deliverPending();

            // Then
            assertThat(mails.all()).singleElement()
                    .satisfies(mail -> assertThat(mail.subject() + mail.text()).contains("숨김 처리되었던 댓글이 공개되었습니다",
                            "이제 다른 사람도 댓글을 볼 수 있습니다")
                            .doesNotContain("비밀내용", "사유", "이의"));
            assertThat(notified("comment.unhide") + " " + column(id, "hide_notified")).isEqualTo("true false");
        }

        @Test
        @DisplayName("신고 조치로 계속 가려져 있으면 숨김을 풀어도 공개했다고 알리지 않는다")
        void act_unhideStillBlocked_mailsNothing() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.95");
            long id = idOf(writer, writeAsGuest(writer, mails, postId, null, "막힌 댓글", GUEST_EMAIL, false));
            AdminBrowser admin = moderator();
            act(admin, id, "HIDE", "\"SPAM\"");
            superuser().sql("UPDATE kasl.comment SET report_blocked = true WHERE id = :id")
                    .param("id", id)
                    .update();
            forgetMails();

            // When
            act(admin, id, "UNHIDE", "null");
            outbox.deliverPending();

            // Then
            assertThat(mails.all()).isEmpty();
            assertThat(notified("comment.unhide")).isEqualTo("false");
        }

        @Test
        @DisplayName("한꺼번에 숨김을 풀면 글쓴이마다 한 통으로 알린다")
        void bulk_unhide_sendsOneMail() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            AdminBrowser member = activeMember(admins, mails, email("bulk-shown"), "다");
            String ids = memberComment(member, postId, "하나") + "," + memberComment(member, postId, "둘");
            AdminBrowser admin = moderator();
            admin.postJson(ADMIN + "/bulk", "{\"ids\":[" + ids + "],\"action\":\"HIDE\",\"reason\":\"SPAM\"}");
            forgetMails();

            // When
            admin.postJson(ADMIN + "/bulk", "{\"ids\":[" + ids + "],\"action\":\"UNHIDE\"}");
            outbox.deliverPending();

            // Then
            assertThat(mails.to(email("bulk-shown"))).singleElement()
                    .satisfies(mail -> assertThat(mail.text()).contains("댓글 2개", "이제 다른 사람도 댓글을 볼 수 있습니다"));
        }
    }

    @Nested
    @DisplayName("bulk 테스트")
    class BulkTest {

        @Test
        @DisplayName("일괄 처리는 글쓴이마다 한 통이고 처리하지 못한 댓글은 세지 않는다")
        void bulk_sameAuthor_sendsOneMail() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            AdminBrowser first = activeMember(admins, mails, email("bulk-a"), "가");
            AdminBrowser second = activeMember(admins, mails, email("bulk-b"), "나");
            long one = memberComment(first, postId, "하나");
            long two = memberComment(first, postId, "둘");
            long gone = memberComment(first, postId, "이미 지움");
            long three = memberComment(second, postId, "셋");
            first.delete(MEMBER + "/" + gone);
            forgetMails();

            // When
            moderator().postJson(ADMIN + "/bulk", "{\"ids\":[" + one + "," + two + "," + gone + "," + three
                    + "],\"action\":\"DELETE\",\"reason\":\"ABUSE\"}");
            outbox.deliverPending();

            // Then
            assertThat(mails.to(email("bulk-a"))
                    .size() + " "
                    + mails.to(email("bulk-b"))
                            .size())
                    .isEqualTo("1 1");
            assertThat(mails.lastTo(email("bulk-a"))
                    .text()).contains("댓글 2개", "사유: 욕설·비방");
        }
    }

    @Nested
    @DisplayName("moderated 테스트")
    class ModeratedTest {

        @Test
        @DisplayName("이용약관이 시행 중이면 이용약관의 문의처와 그 주소를 안내한다")
        void moderated_termsInForce_pointsToTerms() {
            // Given
            CommentMails withTerms = new CommentMails(composer, outbox, locales, "https://www.example.org",
                    () -> true);

            // When
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> withTerms.moderated(
                    GUEST_EMAIL, "ko", CommentMails.Moderation.HIDDEN, "RIGHTS",
                    List.of(new CommentMails.ModeratedComment(null, LocalDate.of(
                            2026, 1, 2)))));
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(GUEST_EMAIL)
                    .text()).contains("이용약관에 기재된 문의처", "https://www.example.org/terms", "2026. 1. 2.");
        }
    }
}
