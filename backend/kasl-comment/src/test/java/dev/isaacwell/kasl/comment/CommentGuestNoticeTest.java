package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.PASSWORD;
import static dev.isaacwell.kasl.comment.CommentFixtures.PUBLIC;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.formToken;
import static dev.isaacwell.kasl.comment.CommentFixtures.guestBody;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.json;
import static dev.isaacwell.kasl.comment.CommentFixtures.linkToken;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.superuser;
import static dev.isaacwell.kasl.comment.CommentFixtures.useLink;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeAsGuest;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.internal.CommentLifecycle;
import dev.isaacwell.kasl.comment.internal.CommentNotices;
import dev.isaacwell.kasl.comment.internal.CommentReportTarget;
import dev.isaacwell.kasl.comment.internal.Comments;
import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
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

/**
 * 비회원 댓글의 답글 알림: 등록 안내 메일, 쓸 때 인증한 주소로 바로 보내는 답글 알림, 끄기와 주소 지우기. 링크의 값이 틀리면 댓글이 있든 없든 답이 같다. 이메일 인증은
 * {@link CommentEmailCodeTest}가 본다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentGuestNoticeTest {

    private static final String EMAIL = "guest-notice-0199@example.org";

    private static final String REMOVE_PAGE = "/comment-email-remove";

    private static final String OFF_PAGE = "/comment-notice-off";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private CommentNotices notices;

    @Autowired
    private CommentReportTarget reportTarget;

    @Autowired
    private CommentLifecycle lifecycle;

    @BeforeEach
    void resetSharedTestState() {
        LogLeakMarkers.register("guest-notice-0199");
        clock.reset();
        CommentFixtures.cleanUp(mails, admins);
    }

    private AdminBrowser guest(String ip) {
        return admins.newBrowser()
                .remoteAddress(ip);
    }

    private int mailsTo(String address) {
        outbox.deliverPending();
        return mails.to(address)
                .size();
    }

    /** 이메일을 남긴 비회원의 원 댓글. */
    private long createRoot(long postId, String ip, boolean replyNotice) {
        AdminBrowser browser = guest(ip);
        long id = idOf(browser, writeAsGuest(browser, mails, postId, null, "원 댓글", EMAIL, replyNotice));
        outbox.deliverPending();
        return id;
    }

    /** 등록 안내 메일. 이메일을 남긴 댓글 하나에 한 통이다. */
    private MailMessage savedMail() {
        List<MailMessage> saved = mails.to(EMAIL)
                .stream()
                .filter(mail -> mail.subject()
                        .contains("댓글에 이메일 주소를 남겼습니다"))
                .toList();
        assertThat(saved).as("등록 안내 메일")
                .hasSize(1);
        return saved.getFirst();
    }

    private void reply(long postId, long root, String ip) {
        AdminBrowser browser = guest(ip);
        assertThat(writeAsGuest(browser, postId, root, "답글 비밀내용").getStatus()).as("답글 작성")
                .isEqualTo(201);
    }

    private int sendAfterBundle() {
        mails.clear();
        clock.advance(Duration.ofMinutes(61));
        int sent = notices.send();
        outbox.deliverPending();
        return sent;
    }

    @Nested
    @DisplayName("createGuest 테스트")
    class CreateGuestTest {

        @Test
        @DisplayName("이메일을 남기면 등록 안내가 한 통 가고 주소 지우기 링크가 있다. 끄기 링크는 답글 알림을 골랐을 때만 있고, 댓글과 닉네임·글 제목은 없다")
        void createGuest_withEmail_sendsSavedMail() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");

            // When
            long plain = createRoot(postId, "203.0.113.50", false);
            String plainText = savedMail().text();
            mails.clear();
            createRoot(postId, "203.0.113.53", true);
            String noticeText = savedMail().text();

            // Then
            assertThat(column(plain, "status") + " " + column(plain, "reply_notice")).isEqualTo("PENDING false");
            assertThat(plainText).contains(REMOVE_PAGE + "#")
                    .doesNotContain(OFF_PAGE, "답글 알림", "원 댓글", "손님", "시험 글");
            assertThat(noticeText).contains(REMOVE_PAGE + "#", OFF_PAGE + "#")
                    .doesNotContain("원 댓글", "손님", "시험 글");
        }

        @Test
        @DisplayName("이메일 없이 답글 알림을 고르면 400이고, 답글에서 고른 값은 보지 않는다")
        void createGuest_replyNoticeWithoutEmail_isRejectedOnRootOnly() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long root = createRoot(postId, "203.0.113.51", false);
            AdminBrowser browser = guest("203.0.113.52");
            String request = guestBody(postId, null, "손님", "댓글", formToken(browser, postId)).replace("}",
                    ",\"replyNotice\":true}");

            // When
            MockHttpServletResponse rejected = browser.postJson(PUBLIC, request);
            MockHttpServletResponse reply = writeAsGuest(browser, mails, postId, root, "답글", EMAIL, true);

            // Then
            assertThat(rejected.getStatus() + " " + browser.json(rejected)
                    .toString()
                    .contains("\"email\"") + " " + reply.getStatus() + " "
                    + column(idOf(browser, reply), "reply_notice")).isEqualTo("400 true 201 false");
        }
    }

    @Nested
    @DisplayName("send 테스트")
    class SendTest {

        @Test
        @DisplayName("쓸 때 인증한 주소는 첫 답글부터 알림을 받는다. 등록 안내의 끄기 링크로 끄면 주소는 남고 알림만 멈춘다")
        void send_guestRoot_fromFirstReplyUntilOff() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long root = createRoot(postId, "203.0.113.70", true);
            String off = linkToken(savedMail(), OFF_PAGE);
            reply(postId, root, "203.0.113.71");
            int first = sendAfterBundle();
            MailMessage notice = mails.lastTo(EMAIL);
            int turnedOff = useLink(guest("203.0.113.72"), "notice-off", off);
            reply(postId, root, "203.0.113.71");

            // When
            int afterOff = sendAfterBundle();

            // Then
            assertThat(List.of(first, turnedOff, afterOff)).containsExactly(1, 204, 0);
            assertThat(notice.text()).contains("답글 1개", "#comment-" + root)
                    .doesNotContain("비밀내용", "내 정보");
            // 알림 메일의 끄기 링크도 같은 값이다
            assertThat(linkToken(notice, OFF_PAGE)).isEqualTo(off);
            assertThat(column(root, "guest_email IS NOT NULL")).isEqualTo("true");
        }

        @Test
        @DisplayName("같은 주소를 인증하고 자기 댓글에 단 답글은 알리지 않고, 그 뒤에 다른 사람이 단 답글만 센다")
        void send_ownReplyWithSameEmail_countsOthersOnly() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long root = createRoot(postId, "203.0.113.78", true);
            AdminBrowser own = guest("203.0.113.78");
            idOf(own, writeAsGuest(own, mails, postId, root, "제가 덧붙입니다", EMAIL, false));
            int afterOwn = sendAfterBundle();
            reply(postId, root, "203.0.113.79");

            // When
            int afterOther = sendAfterBundle();

            // Then
            assertThat(List.of(afterOwn, afterOther)).containsExactly(0, 1);
            assertThat(mails.lastTo(EMAIL)
                    .text()).contains("답글 1개");
        }

        @Test
        @DisplayName("답글 알림에 동의하지 않은 주소에는 인증한 주소여도 보내지 않는다")
        void send_withoutConsent_sendsNothing() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long root = createRoot(postId, "203.0.113.73", false);
            reply(postId, root, "203.0.113.75");

            // When
            int sent = sendAfterBundle();

            // Then
            assertThat(sent).isZero();
        }
    }

    @Nested
    @DisplayName("removeEmail 테스트")
    class RemoveEmailTest {

        @Test
        @DisplayName("주소를 지우면 알림도 함께 꺼지고 댓글은 남으며, 조치 통지와 삭제 확인 링크를 더 보내지 않는다")
        void removeEmail_link_clearsAddressAndKeepsComment() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long root = createRoot(postId, "203.0.113.76", true);
            String remove = linkToken(savedMail(), REMOVE_PAGE);
            mails.clear();

            // When
            int removed = useLink(guest("203.0.113.77"), "email-remove", remove);

            // Then
            int again = useLink(guest("203.0.113.77"), "email-remove", remove);
            guest("203.0.113.77").postJson(PUBLIC + "/" + root + "/delete-link", "{\"email\":" + json(EMAIL) + "}");
            assertThat(List.of(removed, again, mailsTo(EMAIL))).containsExactly(204, 204, 0);
            assertThat(column(root, "status") + " " + column(root, "guest_email") + " " + column(root,
                    "reply_notice") + " "
                    + reportTarget
                            .authorNoticeContact(root))
                    .isEqualTo("PUBLISHED null false null");
        }

        @Test
        @DisplayName("신고 처리 중에 지워 내용을 남겨 둔 댓글에서도 주소를 지우고, 남긴 내용은 그대로다")
        void removeEmail_heldComment_clearsAddressAndKeepsHeldBody() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.84");
            long root = idOf(writer, writeAsGuest(writer, mails, postId, null, "신고된 댓글", EMAIL, true));
            outbox.deliverPending();
            String remove = linkToken(mails.lastTo(EMAIL), REMOVE_PAGE);
            guest("203.0.113.85").postJson("/api/public/reports", "{\"targetType\":\"comment\",\"targetId\":" + root
                    + ",\"reason\":\"SPAM\",\"illegalKinds\":null}");
            writer.postJson(PUBLIC + "/" + root + "/delete", "{\"password\":" + json(PASSWORD) + "}");

            // When
            int removed = useLink(guest("203.0.113.86"), "email-remove", remove);

            // Then
            assertThat(removed + " " + column(root, "delete_held_at IS NOT NULL") + " " + column(root, "body") + " "
                    + column(root, "guest_email") + " " + reportTarget.authorNoticeContact(root)).isEqualTo(
                            "204 true 신고된 댓글 null null");
        }

        @Test
        @DisplayName("백업에서 되살아난 주소와 알림은 다시 적용 기록이 다시 지우고 끈다")
        void apply_replayRecords_removeAgain() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long removed = createRoot(postId, "203.0.113.78", true);
            long off = createRoot(postId, "203.0.113.79", true);

            // When
            lifecycle.apply(record(removed, "remove-email"));
            lifecycle.apply(record(off, "reply-notice-off"));

            // Then
            assertThat(column(removed, "guest_email") + " " + column(removed, "reply_notice") + " " + column(off,
                    "guest_email IS NOT NULL") + " " + column(off, "reply_notice")).isEqualTo("null false true false");
        }

        private ReplayRecord record(long commentId, String action) {
            return new ReplayRecord(clock.instant(), "test", 1, Comments.REPLAY_CLOSE, ReplayTarget.of(
                    CommentFeature.TYPE, commentId), "tx", Map.of("action", action));
        }
    }

    @Nested
    @DisplayName("링크 값 테스트")
    class TokenTest {

        @Test
        @DisplayName("값이 틀리면 있는 댓글이든 없는 댓글이든 같은 400이다")
        void links_wrongToken_answerAlike() throws Exception {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long root = createRoot(postId, "203.0.113.80", true);
            AdminBrowser browser = guest("203.0.113.81");

            // When
            List<String> answers = new ArrayList<>();
            for (String action : List.of("notice-off", "email-remove")) {
                String kind = action.equals("notice-off") ? "c" : "";
                for (long id : List.of(root, 987654L)) {
                    MockHttpServletResponse response = browser.postJson(PUBLIC + "/" + action, "{\"token\":\"" + kind
                            + id + ".AAAA\"}");
                    answers.add(response.getStatus() + response.getContentAsString());
                }
            }

            // Then
            assertThat(answers).allMatch(answer -> answer.startsWith("400"));
            assertThat(answers.get(0) + answers.get(2)).isEqualTo(answers.get(1) + answers.get(3));
            assertThat(column(root, "reply_notice") + " " + column(root, "guest_email IS NOT NULL")).isEqualTo(
                    "true true");
        }

        @Test
        @DisplayName("신고 처리 중에 지운 댓글은 알림이 꺼지고 주소는 신고가 끝날 때까지 남는다: 조치를 통지한다")
        void delete_underReport_keepsAddressAndTurnsNoticeOff() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.82");
            long root = idOf(writer, writeAsGuest(writer, mails, postId, null, "신고될 댓글", EMAIL, true));
            guest("203.0.113.83").postJson("/api/public/reports", "{\"targetType\":\"comment\",\"targetId\":" + root
                    + ",\"reason\":\"SPAM\",\"illegalKinds\":null}");

            // When
            writer.postJson(PUBLIC + "/" + root + "/delete", "{\"password\":" + json(PASSWORD) + "}");

            // Then
            assertThat(column(root, "status") + " " + column(root, "reply_notice") + " "
                    + (reportTarget.authorNoticeContact(root) != null)).isEqualTo(
                            "DELETED false true");
            assertThat(superuser().sql("SELECT count(*) FROM kasl.comment_notice")
                    .query(Integer.class)
                    .single()).isZero();
        }
    }
}
