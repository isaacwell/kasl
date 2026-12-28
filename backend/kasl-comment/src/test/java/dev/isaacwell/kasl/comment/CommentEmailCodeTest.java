package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.ADMIN;
import static dev.isaacwell.kasl.comment.CommentFixtures.PASSWORD;
import static dev.isaacwell.kasl.comment.CommentFixtures.PUBLIC;
import static dev.isaacwell.kasl.comment.CommentFixtures.TYPE;
import static dev.isaacwell.kasl.comment.CommentFixtures.allow;
import static dev.isaacwell.kasl.comment.CommentFixtures.boardOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.formToken;
import static dev.isaacwell.kasl.comment.CommentFixtures.guestBody;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.json;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.requestEmailCode;
import static dev.isaacwell.kasl.comment.CommentFixtures.superuser;
import static dev.isaacwell.kasl.comment.CommentFixtures.verifyEmailCode;
import static dev.isaacwell.kasl.comment.CommentFixtures.withEmail;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeAsGuest;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.internal.CommentEmailCodes;
import dev.isaacwell.kasl.comment.internal.CommentKeys;
import dev.isaacwell.kasl.comment.internal.CommentLifecycle;
import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 비회원 댓글의 이메일 인증: 메일로 받은 코드를 넣은 브라우저만 그 주소로 댓글을 등록하고, 인증하지 않은 주소는 어디에도 저장하지 않는다. 주소와 IP는 모두 지어낸 값이다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentEmailCodeTest {

    private static final String LOCAL = "guest-code-0199";

    private static final String EMAIL = LOCAL + "@example.org";

    private static final String OTHER_EMAIL = "guest-swap-0199@example.org";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private CommentLifecycle lifecycle;

    @Autowired
    private CommentEmailCodes emailCodes;

    @Autowired
    private CommentKeys keys;

    @BeforeEach
    void resetSharedTestState() {
        LogLeakMarkers.register(LOCAL, "guest-swap-0199");
        clock.reset();
        CommentFixtures.cleanUp(mails, admins);
    }

    private AdminBrowser guest(String ip) {
        return admins.newBrowser()
                .remoteAddress(ip);
    }

    /** 이메일을 적은 비회원 작성 본문. */
    private static String request(AdminBrowser browser, long postId, String email) {
        return withEmail(guestBody(postId, null, "손님", "원 댓글 비밀내용", formToken(browser, postId)), email, false);
    }

    /** 응답을 {@code <상태 코드> <오류의 code>}로. 오류가 아니면 상태 코드만. */
    private static String answer(AdminBrowser browser, MockHttpServletResponse response) {
        if (response.getStatus() < 400) {
            return String.valueOf(response.getStatus());
        }
        return response.getStatus() + " " + browser.json(response)
                .get("code")
                .asString();
    }

    /** 코드 요청의 답을 {@code <인증함> <새로 보냄> <남은 초> <남은 연장>}으로. */
    private static String state(AdminBrowser browser, MockHttpServletResponse response) {
        assertThat(response.getStatus()).as("인증 코드 요청의 상태 코드")
                .isEqualTo(200);
        JsonNode body = browser.json(response);
        return body.get("verified") + " " + body.get("sent") + " " + body.get("expiresInSeconds") + " " + body.get(
                "extensionsLeft");
    }

    private String codeSentTo(String email) {
        return mails.codeOf(mails.lastTo(email));
    }

    /** 맞지 않는 코드. */
    private static String wrong(String code) {
        return code.equals("000000") ? "000001" : "000000";
    }

    private static MockHttpServletResponse extend(AdminBrowser browser) {
        return browser.postJson(PUBLIC + "/email-code/extend", "{}");
    }

    private static int count(String table) {
        return superuser().sql("SELECT count(*) FROM kasl." + table)
                .query(Integer.class)
                .single();
    }

    private static void close(AdminTestClient admins, long postId) {
        assertThat(admins.loginAsSuperAdmin()
                .putJson(ADMIN + "/threads/" + TYPE + "/" + postId + "/closed",
                        "{\"mode\":\"NEW_ONLY\",\"reason\":\"토론 종료\"}")
                .getStatus()).as("댓글 작성 차단")
                .isLessThan(300);
    }

    private void block(long commentId) {
        assertThat(admins.loginWith("comments:VIEW", "comments:UPDATE", "board:VIEW")
                .postJson(ADMIN + "/" + commentId + "/block-visitor", "{\"days\":7}")
                .getStatus()).as("방문자 막기")
                .isLessThan(300);
    }

    @Nested
    @DisplayName("createGuest 테스트")
    class CreateGuestTest {

        @Test
        @DisplayName("이메일 없이 쓰면 인증 없이 등록되고 메일이 없다")
        void createGuest_withoutEmail_needsNoCode() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.130");

            // When
            MockHttpServletResponse response = writeAsGuest(browser, postId, null, "이메일 없는 댓글");
            outbox.deliverPending();

            // Then
            assertThat(answer(browser, response) + " " + mails.all()
                    .size() + " " + count("comment_email_code")).isEqualTo("201 0 0");
        }

        @Test
        @DisplayName("이메일을 적고 인증하지 않았으면 409이고 댓글도 주소도 저장하지 않는다")
        void createGuest_unverifiedEmail_isRejected() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.131");
            String request = request(browser, postId, EMAIL);
            String neverRequested = answer(browser, browser.postJson(PUBLIC, request));
            requestEmailCode(browser, request, false);

            // When
            String notEntered = answer(browser, browser.postJson(PUBLIC, request));

            // Then
            assertThat(List.of(neverRequested, notEntered)).containsOnly("409 comment-email-unverified");
            assertThat(count("comment")).isZero();
        }

        @Test
        @DisplayName("메일의 코드를 넣으면 등록되고 주소가 암호문으로 저장된다. 코드 메일에는 쓴 글·닉네임·IP가, 인증 행에는 주소가 없다")
        void createGuest_verifiedEmail_isSaved() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.132");
            String request = request(browser, postId, EMAIL);
            String requested = state(browser, requestEmailCode(browser, request, false));
            MailMessage codeMail = mails.lastTo(EMAIL);
            String row = superuser().sql("SELECT row_to_json(c)::text FROM kasl.comment_email_code c")
                    .query(String.class)
                    .single();
            int verified = verifyEmailCode(browser, mails.codeOf(codeMail)).getStatus();

            // When
            MockHttpServletResponse created = browser.postJson(PUBLIC, request);
            outbox.deliverPending();

            // Then
            assertThat(requested + " " + verified + " " + created.getStatus()).isEqualTo("false true 600 10 204 201");
            assertThat(codeMail.subject()).contains("댓글 이메일 인증 코드");
            assertThat(codeMail.text()).doesNotContain("비밀내용", "손님", "시험 글", "203.0.113", "http");
            assertThat(row).doesNotContain(LOCAL, mails.codeOf(codeMail));
            assertThat(column(idOf(browser, created), "guest_email")).startsWith("k2.");
            assertThat(mails.to(EMAIL)).hasSize(2);
        }

        @Test
        @DisplayName("인증한 뒤 다른 주소로 바꿔 등록하면 409다")
        void createGuest_swappedAddress_isRejected() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.133");
            requestEmailCode(browser, request(browser, postId, EMAIL), false);
            verifyEmailCode(browser, codeSentTo(EMAIL));

            // When
            MockHttpServletResponse swapped = browser.postJson(PUBLIC, request(browser, postId, OTHER_EMAIL));

            // Then
            assertThat(answer(browser, swapped) + " " + count("comment")).isEqualTo("409 comment-email-unverified 0");
        }

        @Test
        @DisplayName("다른 브라우저에서는 맞는 코드도 쓸 수 없고, 인증을 마친 주소로도 등록하지 못한다")
        void createGuest_otherSession_isRejected() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser owner = guest("203.0.113.134");
            AdminBrowser other = guest("203.0.113.134");
            requestEmailCode(owner, request(owner, postId, EMAIL), false);
            String code = codeSentTo(EMAIL);
            String stolenCode = answer(other, verifyEmailCode(other, code));
            verifyEmailCode(owner, code);

            // When
            String stolenState = answer(other, other.postJson(PUBLIC, request(other, postId, EMAIL)));

            // Then
            assertThat(List.of(stolenCode, stolenState)).containsExactly("400 code-expired",
                    "409 comment-email-unverified");
        }

        @Test
        @DisplayName("인증한 뒤 등록하기 전에 글이 닫히면 409 comments-closed이고 저장하지 않는다. 인증한 상태는 남는다")
        void createGuest_closedAfterVerified_keepsVerification() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.136");
            // 닫을 댓글 묶음은 첫 댓글이 만든다
            writeAsGuest(browser, postId, null, "먼저 쓴 댓글");
            String request = request(browser, postId, EMAIL);
            requestEmailCode(browser, request, false);
            verifyEmailCode(browser, codeSentTo(EMAIL));
            close(admins, postId);

            // When
            String closed = answer(browser, browser.postJson(PUBLIC, request));

            // Then
            int verified = superuser().sql(
                    "SELECT count(*) FROM kasl.comment_email_code WHERE verified_until IS NOT NULL")
                    .query(Integer.class)
                    .single();
            assertThat(closed + " " + count("comment") + " " + verified).isEqualTo("409 comments-closed 1 1");
        }

        @Test
        @DisplayName("막은 방문자가 코드를 요청한 브라우저를 막지 않은 IP로 옮겨도 그 주소로 등록하지 못한다")
        void createGuest_blockedSessionOnOtherIp_isRejected() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.137");
            block(idOf(browser, writeAsGuest(browser, postId, null, "막을 방문자")));
            String request = request(browser, postId, EMAIL);
            requestEmailCode(browser, request, false);
            String guessed = answer(browser, verifyEmailCode(browser, "123456"));

            // When
            browser.remoteAddress("203.0.113.138");
            String guessedElsewhere = answer(browser, verifyEmailCode(browser, "654321"));
            String moved = answer(browser, browser.postJson(PUBLIC, request));

            // Then
            assertThat(List.of(guessed, guessedElsewhere, moved)).containsExactly("400 code-invalid",
                    "400 code-invalid", "409 comment-email-unverified");
            assertThat(count("comment")).isEqualTo(1);
        }

        @Test
        @DisplayName("인증해 둔 뒤 막힌 방문자의 댓글은 대기로 받되 주소를 저장하지 않고 안내 메일도 보내지 않는다")
        void createGuest_blockedAfterVerified_dropsAddress() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.135");
            block(idOf(browser, writeAsGuest(browser, postId, null, "막을 방문자")));
            superuser().sql("UPDATE kasl.comment_block SET until = created_at - interval '1 day'")
                    .update();
            String request = withEmail(guestBody(postId, null, "손님", "막힌 뒤", formToken(browser, postId)), EMAIL, true);
            requestEmailCode(browser, request, false);
            verifyEmailCode(browser, codeSentTo(EMAIL));
            superuser().sql("UPDATE kasl.comment_block SET until = created_at + interval '7 days'")
                    .update();
            mails.clear();

            // When
            MockHttpServletResponse response = browser.postJson(PUBLIC, request);
            outbox.deliverPending();

            // Then
            long id = idOf(browser, response);
            assertThat(response.getStatus() + " " + column(id, "flag_reasons") + " " + column(id, "guest_email") + " "
                    + column(id, "reply_notice") + " " + mails.all()
                            .size())
                    .isEqualTo("201 {blocked-visitor} null false 0");
        }
    }

    @Nested
    @DisplayName("requestEmailCode 테스트")
    class RequestEmailCodeTest {

        @Test
        @DisplayName("인증한 브라우저는 30분 동안 같은 주소에 코드를 다시 받지 않고, 지나면 새 코드를 받는다")
        void requestEmailCode_verifiedAddress_isReusedForThirtyMinutes() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.140");
            String request = request(browser, postId, EMAIL);
            requestEmailCode(browser, request, false);
            verifyEmailCode(browser, codeSentTo(EMAIL));
            clock.advance(Duration.ofMinutes(29));
            String within = state(browser, requestEmailCode(browser, request, false));
            int mailsWithin = mails.to(EMAIL)
                    .size();
            clock.advance(Duration.ofMinutes(2));

            // When
            String expired = answer(browser, browser.postJson(PUBLIC, request));
            String later = state(browser, requestEmailCode(browser, request, false));

            // Then
            assertThat(within + " / " + mailsWithin + " / " + expired + " / " + later).isEqualTo(
                    "true false null null / 1 / 409 comment-email-unverified / false true 600 10");
        }

        @Test
        @DisplayName("쓸 수 있는 코드가 있으면 메일을 다시 보내지 않고 남은 시간을 알리며, 다시 받으면 앞 코드는 쓸 수 없다")
        void requestEmailCode_liveCode_isContinuedUntilResend() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.141");
            String request = request(browser, postId, EMAIL);
            requestEmailCode(browser, request, false);
            String first = codeSentTo(EMAIL);
            clock.advance(Duration.ofMinutes(4));
            extend(browser);
            clock.advance(Duration.ofMinutes(1));
            String continued = state(browser, requestEmailCode(browser, request, false));
            int mailsBefore = mails.to(EMAIL)
                    .size();

            // When
            String resent = state(browser, requestEmailCode(browser, request, true));

            // Then
            String second = codeSentTo(EMAIL);
            assertThat(continued + " / " + mailsBefore + " / " + resent + " / " + mails.to(EMAIL)
                    .size()).isEqualTo("false false 540 9 / 1 / false true 600 10 / 2");
            // 두 코드가 우연히 같으면(백만분의 일) 앞 코드가 맞는 것이 옳다
            assertThat(answer(browser, verifyEmailCode(browser, first))).isEqualTo(first.equals(second)
                    ? "204"
                    : "400 code-invalid");
        }

        @Test
        @DisplayName("등록할 수 없는 댓글이면 등록할 때와 같은 오류로 답하고 코드를 보내지 않는다")
        void requestEmailCode_unpostableComment_sendsNothing() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.142");
            String token = formToken(browser, postId);
            String good = guestBody(postId, null, "손님", "댓글", token);
            List<String> requests = List.of(withEmail(guestBody(postId, null, "관리자", "댓글", token), EMAIL, false),
                    withEmail(guestBody(postId, null, "손님", "제 번호는 010-0000-0000입니다", token), EMAIL, false), withEmail(
                            guestBody(postId, null, "손님", "댓글", "0.틀린표"), EMAIL, false),
                    good, good.replace("}", ",\"email\":\"" + EMAIL + "\"}"), withEmail(guestBody(987654L, null, "손님",
                            "댓글", token), EMAIL, false));

            // When
            List<Integer> statuses = new ArrayList<>();
            for (String request : requests) {
                statuses.add(requestEmailCode(browser, request, false).getStatus());
            }
            allow(boardOf(postId), "MEMBERS", "IMMEDIATE", "IMMEDIATE");
            statuses.add(requestEmailCode(browser, withEmail(good, EMAIL, false), false).getStatus());
            allow(boardOf(postId), "GUESTS", "IMMEDIATE", "IMMEDIATE");
            close(admins, postId);
            String closed = answer(browser, requestEmailCode(browser, withEmail(good, EMAIL, false), false));

            // Then
            assertThat(statuses).containsExactly(400, 422, 400, 400, 400, 404, 403);
            assertThat(closed + " " + mails.all()
                    .size() + " " + count("comment_email_code")).isEqualTo("409 comments-closed 0 0");
        }

        @Test
        @DisplayName("봇 함정에 걸린 요청은 보낸 것처럼 답하고 행도 메일도 만들지 않는다")
        void requestEmailCode_honeypot_doesNothing() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.143");
            String request = request(browser, postId, EMAIL).replace("}", ",\"website\":\"x\"}");

            // When
            String answered = state(browser, requestEmailCode(browser, request, false));

            // Then
            assertThat(answered + " / " + mails.all()
                    .size() + " " + count("comment_email_code")).isEqualTo("false true 600 10 / 0 0");
        }

        @Test
        @DisplayName("막은 방문자에게는 같은 답을 하고 메일을 보내지 않으며, 틀린 코드와 연장의 답도 같다")
        void requestEmailCode_blockedVisitor_looksSameWithoutMail() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser blocked = guest("203.0.113.144");
            block(idOf(blocked, writeAsGuest(blocked, postId, null, "막을 방문자")));
            AdminBrowser normal = guest("203.0.113.145");
            String normalState = state(normal, requestEmailCode(normal, request(normal, postId, OTHER_EMAIL), false));

            // When
            String blockedState = state(blocked, requestEmailCode(blocked, request(blocked, postId, EMAIL), false));

            // Then
            assertThat(blockedState).isEqualTo(normalState);
            assertThat(answer(blocked, verifyEmailCode(blocked, "모양이 틀림")) + " " + answer(blocked, extend(blocked)))
                    .isEqualTo(answer(normal, verifyEmailCode(normal, "모양이 틀림")) + " " + answer(normal, extend(
                            normal)));
            assertThat(mails.to(EMAIL)).isEmpty();
        }

        @Test
        @DisplayName("막은 방문자의 인증 행은 어떤 6자리 코드와도 맞지 않는다")
        void requestEmailCode_blockedVisitor_rowMatchesNoCode() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser blocked = guest("203.0.113.147");
            block(idOf(blocked, writeAsGuest(blocked, postId, null, "막을 방문자")));
            AdminBrowser normal = guest("203.0.113.148");
            requestEmailCode(normal, request(normal, postId, OTHER_EMAIL), false);
            CodeRow sent = codeRow(OTHER_EMAIL);

            // When
            requestEmailCode(blocked, request(blocked, postId, EMAIL), false);

            // Then: 메일로 보낸 코드에서는 같은 계산이 맞으므로, 맞는 것이 없다는 결과를 믿을 수 있다
            assertThat(keys.emailCodeHash(sent.id(), codeSentTo(OTHER_EMAIL))).isEqualTo(sent.codeHash());
            CodeRow row = codeRow(EMAIL);
            assertThat(row.codeHash()).hasSameSizeAs(sent.codeHash());
            assertThat(IntStream.range(0, 1_000_000)
                    .parallel()
                    .mapToObj(number -> String.format(Locale.ROOT, "%06d", number))
                    .filter(code -> keys.emailCodeHash(row.id(), code)
                            .equals(row.codeHash()))
                    .toList()).isEmpty();
        }

        /** 그 주소의 인증 행. */
        private CodeRow codeRow(String email) {
            return superuser().sql("SELECT id, code_hash FROM kasl.comment_email_code WHERE address_key = :address")
                    .param("address", keys.addressKey(email))
                    .query((result, rowNumber) -> new CodeRow(result.getLong(1), String.valueOf(result.getString(2))))
                    .single();
        }

        @Test
        @DisplayName("지워진 댓글이나 답글에 다는 답글이면 코드를 보내지 않고 등록할 때와 같은 오류로 답한다")
        void requestEmailCode_unreplyableParent_sendsNothing() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.149");
            long root = idOf(browser, writeAsGuest(browser, postId, null, "원 댓글"));
            long reply = idOf(browser, writeAsGuest(browser, postId, root, "답글"));
            long deleted = idOf(browser, writeAsGuest(browser, postId, null, "지울 댓글"));
            int deletedStatus = browser.postJson(PUBLIC + "/" + deleted + "/delete", "{\"password\":" + json(PASSWORD)
                    + "}")
                    .getStatus();
            long otherPost = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            List<String> requests = List.of(reply(browser, postId, deleted), reply(browser, postId, reply), reply(
                    browser, otherPost, root));

            // When
            List<String> answers = new ArrayList<>();
            for (String request : requests) {
                MockHttpServletResponse response = requestEmailCode(browser, request, false);
                answers.add(response.getStatus() + " " + browser.json(response)
                        .toString()
                        .contains("parentId"));
            }

            // Then
            assertThat(deletedStatus).isEqualTo(204);
            assertThat(answers).containsExactly("400 true", "400 true", "400 true");
            assertThat(mails.all()
                    .size() + " " + count("comment_email_code")).isEqualTo("0 0");
            assertThat(requestEmailCode(browser, reply(browser, postId, root), false).getStatus()).isEqualTo(200);
        }

        private static String reply(AdminBrowser browser, long postId, long parentId) {
            return withEmail(guestBody(postId, parentId, "손님", "답글", formToken(browser, postId)), EMAIL, false);
        }

        @Test
        @DisplayName("한 주소로는 한 시간에 다섯 통, 하루에 열 통까지 보내고 넘으면 429다. 한 시간 한도에 걸린 요청은 하루 몫을 쓰지 않는다")
        void requestEmailCode_overAddressLimit_isRateLimited() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            List<Integer> statuses = new ArrayList<>();

            // When: 한 시간 간격으로 세 번, 방문자를 바꿔 가며 일곱 번씩 요청한다
            for (int hour = 0; hour < 3; hour++) {
                for (int index = 0; index < 7; index++) {
                    AdminBrowser browser = guest("203.0.113." + (150 + index));
                    statuses.add(requestEmailCode(browser, request(browser, postId, EMAIL), true).getStatus());
                }
                clock.advance(Duration.ofMinutes(61));
            }

            // Then
            assertThat(statuses).containsExactly(200, 200, 200, 200, 200, 429, 429, 200, 200, 200, 200, 200, 429, 429,
                    429, 429, 429, 429, 429, 429, 429);
            assertThat(mails.to(EMAIL)).hasSize(10);
        }

        @Test
        @DisplayName("한 IP가 일으키는 코드 메일은 하루 서른 통까지다. 넘은 방문자의 요청은 그 주소의 몫을 쓰지 않는다")
        void requestEmailCode_overVisitorDay_isRateLimited() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            int sent = 0;
            for (int index = 0; index < 30; index++) {
                if (index % 10 == 0) {
                    clock.advance(Duration.ofMinutes(11));
                }
                AdminBrowser browser = guest("203.0.113.160");
                String email = "guest-many-" + index + "-0199@example.org";
                sent += requestEmailCode(browser, request(browser, postId, email), false).getStatus() == 200 ? 1 : 0;
            }
            clock.advance(Duration.ofMinutes(11));

            // When
            List<Integer> over = new ArrayList<>();
            for (int index = 0; index < 6; index++) {
                AdminBrowser browser = guest("203.0.113.160");
                over.add(requestEmailCode(browser, request(browser, postId, EMAIL), false).getStatus());
            }

            // Then
            AdminBrowser other = guest("203.0.113.161");
            int otherVisitor = requestEmailCode(other, request(other, postId, EMAIL), false).getStatus();
            assertThat(sent + " " + otherVisitor).isEqualTo("30 200");
            assertThat(over).containsOnly(429);
        }

        @Test
        @DisplayName("코드 메일을 보내지 못하면 그 코드를 버려, 다시 요청하면 새로 보낸다")
        void requestEmailCode_mailFailure_discardsCode() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.146");
            String request = request(browser, postId, EMAIL);
            mails.failing(true);
            requestEmailCode(browser, request, false);
            int rows = count("comment_email_code");
            mails.failing(false);

            // When
            String again = state(browser, requestEmailCode(browser, request, false));

            // Then
            assertThat(rows + " / " + again + " / " + mails.to(EMAIL)
                    .size()).isEqualTo("0 / false true 600 10 / 1");
        }
    }

    /** 인증 행의 id와 코드의 해시. */
    private record CodeRow(long id, String codeHash) {
    }

    @Nested
    @DisplayName("discard 테스트")
    class DiscardTest {

        private static final String BINDING = "늦은 실패를 보는 브라우저";

        @Test
        @DisplayName("앞 코드의 발송 실패가 늦게 돌아와도 그사이 새로 받은 코드는 남아 맞는다")
        void discard_afterNewCode_keepsNewCode() {
            // Given
            String address = keys.addressKey(EMAIL);
            CommentEmailCodes.Issued first = emailCodes.issue(BINDING, address);
            CommentEmailCodes.Issued second = emailCodes.issue(BINDING, address);

            // When
            emailCodes.discard(first);

            // Then
            assertThat(emailCodes.check(BINDING, second.code())
                    .outcome()).isEqualTo(CommentEmailCodes.Outcome.MATCHED);
        }

        @Test
        @DisplayName("발송 실패가 늦게 돌아와도 그 코드로 마친 인증은 남는다")
        void discard_afterVerified_keepsVerification() {
            // Given
            String address = keys.addressKey(EMAIL);
            CommentEmailCodes.Issued issued = emailCodes.issue(BINDING, address);
            emailCodes.check(BINDING, issued.code());

            // When
            emailCodes.discard(issued);

            // Then
            assertThat(emailCodes.verified(BINDING, address)).isTrue();
        }
    }

    @Nested
    @DisplayName("verifyEmailCode 테스트")
    class VerifyEmailCodeTest {

        @Test
        @DisplayName("틀리면 남은 입력 수를 알리고, 다섯 번 틀리면 맞는 코드도 쓸 수 없다")
        void verifyEmailCode_wrongFiveTimes_expiresCode() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.170");
            requestEmailCode(browser, request(browser, postId, EMAIL), false);
            String code = codeSentTo(EMAIL);
            List<String> answers = new ArrayList<>();
            for (int index = 0; index < 5; index++) {
                MockHttpServletResponse response = verifyEmailCode(browser, index == 1 ? "모양이 틀림" : wrong(code));
                JsonNode left = browser.json(response)
                        .get("attemptsLeft");
                answers.add(answer(browser, response) + (left == null ? "" : " " + left));
            }

            // When
            String right = answer(browser, verifyEmailCode(browser, code));

            // Then
            assertThat(answers).containsExactly("400 code-invalid 4", "400 code-invalid 3", "400 code-invalid 2",
                    "400 code-invalid 1", "400 code-expired");
            assertThat(right).isEqualTo("400 code-expired");
        }

        @Test
        @DisplayName("틀린 코드를 동시에 보내도 하나씩 센다: 남은 입력 수가 겹치지 않는다")
        void verifyEmailCode_concurrentWrong_countsEach() throws Exception {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.171");
            requestEmailCode(browser, request(browser, postId, EMAIL), false);
            String wrong = wrong(codeSentTo(EMAIL));
            int requests = 8;
            CountDownLatch start = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(requests);
            List<Future<String>> results = new ArrayList<>();

            // When
            List<String> answers = new ArrayList<>();
            try {
                for (int index = 0; index < requests; index++) {
                    results.add(pool.submit(() -> {
                        start.await();
                        MockHttpServletResponse response = verifyEmailCode(browser, wrong);
                        return browser.json(response)
                                .get("code")
                                .asString() + " "
                                + browser.json(response)
                                        .get("attemptsLeft");
                    }));
                }
                start.countDown();
                for (Future<String> result : results) {
                    answers.add(result.get(60, TimeUnit.SECONDS));
                }
            } finally {
                pool.shutdownNow();
            }

            // Then
            assertThat(answers).containsExactlyInAnyOrder("code-invalid 4", "code-invalid 3", "code-invalid 2",
                    "code-invalid 1", "code-expired null", "code-expired null", "code-expired null",
                    "code-expired null");
        }

        @Test
        @DisplayName("10분이 지난 코드와 요청하지 않은 브라우저의 코드는 쓸 수 없다")
        void verifyEmailCode_expiredOrNeverRequested_isRejected() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.172");
            requestEmailCode(browser, request(browser, postId, EMAIL), false);
            clock.advance(Duration.ofMinutes(10));

            // When
            String expired = answer(browser, verifyEmailCode(browser, codeSentTo(EMAIL)));

            // Then
            AdminBrowser stranger = guest("203.0.113.173");
            assertThat(List.of(expired, answer(stranger, verifyEmailCode(stranger, "123456")), answer(stranger, extend(
                    stranger)))).containsOnly("400 code-expired");
        }
    }

    @Nested
    @DisplayName("extendEmailCode 테스트")
    class ExtendEmailCodeTest {

        @Test
        @DisplayName("연장하면 같은 코드를 처음 기한 뒤에도 쓰고, 열 번을 다 쓰면 409다")
        void extendEmailCode_tenTimes_thenLimit() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.180");
            requestEmailCode(browser, request(browser, postId, EMAIL), false);
            List<String> left = new ArrayList<>();
            for (int index = 0; index < 10; index++) {
                clock.advance(Duration.ofMinutes(2));
                JsonNode extended = browser.json(extend(browser));
                left.add(extended.get("expiresInSeconds") + " " + extended.get("extensionsLeft"));
            }
            clock.advance(Duration.ofMinutes(2));

            // When
            String eleventh = answer(browser, extend(browser));

            // Then: 22분이 지났지만 마지막 연장(20분)에서 10분이 지나지 않았다
            assertThat(left).containsExactly("600 9", "600 8", "600 7", "600 6", "600 5", "600 4", "600 3", "600 2",
                    "600 1", "600 0");
            assertThat(eleventh + " " + answer(browser, verifyEmailCode(browser, codeSentTo(EMAIL)))).isEqualTo(
                    "409 code-extension-limit 204");
        }

        @Test
        @DisplayName("만든 때부터 100분을 넘겨 늘리지 않는다")
        void extendEmailCode_maxLifetime_isCapped() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.181");
            requestEmailCode(browser, request(browser, postId, EMAIL), false);
            String seconds = "";
            for (int index = 0; index < 10; index++) {
                clock.advance(Duration.ofSeconds(9 * 60 + 30));
                seconds = String.valueOf(browser.json(extend(browser))
                        .get("expiresInSeconds"));
            }

            // When: 95분에 늘린 기한은 100분에서 멈춘다
            clock.advance(Duration.ofMinutes(5));

            // Then
            assertThat(seconds + " " + answer(browser, extend(browser)) + " " + answer(browser, verifyEmailCode(browser,
                    codeSentTo(EMAIL)))).isEqualTo("300 400 code-expired 400 code-expired");
        }
    }

    @Nested
    @DisplayName("purgeHourly 테스트")
    class PurgeHourlyTest {

        @Test
        @DisplayName("기한이 지난 코드는 지우고, 인증한 상태는 30분 동안 남겼다가 지운다")
        void purgeHourly_expiredRows_areDeleted() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser left = guest("203.0.113.190");
            requestEmailCode(left, request(left, postId, OTHER_EMAIL), false);
            AdminBrowser verified = guest("203.0.113.191");
            requestEmailCode(verified, request(verified, postId, EMAIL), false);
            verifyEmailCode(verified, codeSentTo(EMAIL));
            lifecycle.purgeHourly();
            int fresh = count("comment_email_code");
            clock.advance(Duration.ofMinutes(11));
            lifecycle.purgeHourly();
            int afterCode = count("comment_email_code");
            clock.advance(Duration.ofMinutes(20));

            // When
            lifecycle.purgeHourly();

            // Then
            assertThat(fresh + " " + afterCode + " " + count("comment_email_code")).isEqualTo("2 1 0");
        }
    }
}
