package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.TYPE;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.superuser;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeAsGuest;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.trash.TrashOperations;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 비회원 댓글을 신고나 기관 등의 요청으로 지우거나 신고를 해제했을 때의 통지(정보통신망법 제44조의2 ②). 지우면 통지용 이메일도 함께 비워지므로, 지우기 전에 읽은 주소로 정확히 한 통을 보내고 주소는
 * 남기지 않는지 삭제 경로마다 본다. 댓글 관리에서 지운 댓글은 {@link CommentModerationNoticeTest}가 본다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class, properties = {"kasl.legal.telecom-business=yes",
        "kasl.legal.preventive-measure-operator=no"})
class CommentReportRemovalNoticeTest {

    private static final String REPORT_ADMIN = "/api/admin/reports";

    private static final String LEGAL_ADMIN = "/api/admin/legal-requests";

    private static final String EMAIL = "removed-guest-0301@example.org";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TrashOperations trash;

    private long postId;

    private long commentId;

    @BeforeEach
    void createGuestComment() {
        clock.reset();
        CommentFixtures.cleanUp(mails, admins);
        LogLeakMarkers.register("removed-guest-0301");
        postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
        AdminBrowser writer = admins.newBrowser()
                .remoteAddress("203.0.113.140");
        commentId = idOf(writer, writeAsGuest(writer, mails, postId, null, "지워질 비회원 댓글", EMAIL, false));
        outbox.deliverPending();
        mails.clear();
        assertThat(column(commentId, "guest_email")).as("지우기 전의 봉인된 이메일")
                .isNotNull();
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE");
    }

    private long report(String reason, String kinds) {
        MockHttpServletResponse response = admins.newBrowser()
                .remoteAddress("203.0.113.141")
                .postJson("/api/public/reports", "{\"targetType\":\"comment\",\"targetId\":" + commentId
                        + ",\"reason\":\"" + reason + "\",\"illegalKinds\":" + kinds + "}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        return superuser().sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    /** 읽은 버전으로 처리한다. */
    private static void act(AdminBrowser admin, String resource, String path, String fields) {
        long version = admin.json(admin.get(resource))
                .get("version")
                .asLong();
        MockHttpServletResponse response = admin.postJson(resource + path, "{" + fields
                + ",\"note\":\"시험 처리\",\"version\":" + version + "}");
        assertThat(response.getStatus()).as("처리 응답")
                .isEqualTo(200);
    }

    private long createLegalRequest(AdminBrowser admin, String fields) {
        MockHttpServletResponse response = admin.postJson(LEGAL_ADMIN, "{" + fields
                + ",\"receivedOn\":\"2026-01-01\",\"targets\":[{\"targetType\":\"comment\",\"targetId\":" + commentId
                + "}]}");
        assertThat(response.getStatus()).as("등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("requests")
                .get(0)
                .get("id")
                .asLong();
    }

    /** 글쓴이에게 온 메일은 이 제목의 한 통뿐이다. */
    private void assertSingleMail(String subject) {
        outbox.deliverPending();
        assertThat(mails.to(EMAIL)).extracting(MailMessage::subject)
                .singleElement()
                .asString()
                .endsWith(subject);
    }

    /** 메일은 한 통뿐이고, 지운 댓글의 자리에 주소가 남지 않았다. */
    private void assertNotifiedOnce(String subject) {
        assertSingleMail(subject);
        assertThat(column(commentId, "status") + " " + column(commentId, "guest_email")).isEqualTo("DELETED null");
    }

    @Nested
    @DisplayName("handle 테스트")
    class HandleTest {

        @Test
        @DisplayName("신고를 삭제로 처리하면 비회원 글쓴이에게 한 통을 보내고 주소를 남기지 않는다")
        void handle_remove_notifiesGuestOnce() {
            // Given
            long reportId = report("RIGHTS_INFRINGEMENT", "null");

            // When
            act(reportAdmin(), REPORT_ADMIN + "/" + reportId, "/handle", "\"action\":\"REMOVE\"");

            // Then
            assertNotifiedOnce("댓글이 삭제되었습니다");
        }

        @Test
        @DisplayName("심의 결과 \"해당\"으로 지워도 비회원 글쓴이에게 한 통을 보내고 주소를 남기지 않는다")
        void handle_reviewApplicable_notifiesGuestOnce() {
            // Given
            String resource = REPORT_ADMIN + "/" + report("ILLEGAL_FILMING", "[\"NONCONSENSUAL_FILMING\"]");
            AdminBrowser admin = reportAdmin();
            act(admin, resource, "/handle", "\"action\":\"REVIEW_REQUEST\"");
            // 신고를 받고 바로 가렸다는 메일은 따로 간다: 여기서는 지운 메일만 본다
            outbox.deliverPending();
            mails.clear();

            // When
            act(admin, resource, "/handle", "\"action\":\"REVIEW_RESULT\",\"reviewResult\":\"APPLICABLE\"");

            // Then
            assertNotifiedOnce("댓글이 삭제되었습니다");
        }

        @Test
        @DisplayName("원본 글이 영구 삭제되어 내용을 잠가 둔 댓글도 신고를 삭제로 처리하면 비회원 글쓴이에게 한 통을 보낸다")
        void handle_removeAfterPostPurged_notifiesGuestOnce() {
            // Given
            long reportId = report("ABUSE", "null");
            superuser().sql("UPDATE kasl.board_post SET deleted_at = now(), status = 'HIDDEN' WHERE id = :id")
                    .param("id", postId)
                    .update();
            trash.purge(TYPE, postId);

            // When
            act(reportAdmin(), REPORT_ADMIN + "/" + reportId, "/handle", "\"action\":\"REMOVE\"");

            // Then
            assertSingleMail("댓글이 삭제되었습니다");
            assertThat(column(commentId, "id")).as("원본 글이 없어 주소와 함께 지운 행")
                    .isNull();
        }
    }

    /** 해제한 뒤 다른 사람이 볼 수 없는 까닭. 모두 임시조치한 동안 일어난다. */
    enum HiddenWhileBlocked {
        COMMENT_HIDDEN, ALL_COMMENTS_HIDDEN, COMMENTS_TURNED_OFF, POST_HIDDEN, DELETED_BY_AUTHOR
    }

    @Nested
    @DisplayName("해제 테스트")
    class RestoreTest {

        private void hide(HiddenWhileBlocked cause) {
            AdminBrowser admin = admins.loginWith("comments:VIEW", "comments:UPDATE", "board:VIEW", "board:UPDATE");
            MockHttpServletResponse response = switch (cause) {
                case COMMENT_HIDDEN -> admin.postJson(CommentFixtures.ADMIN + "/" + commentId + "/actions",
                        "{\"action\":\"HIDE\",\"reason\":\"SPAM\"}");
                case ALL_COMMENTS_HIDDEN -> admin.putJson(CommentFixtures.ADMIN + "/threads/" + TYPE + "/" + postId
                        + "/closed",
                        "{\"mode\":\"HIDE_ALL\",\"reason\":\"정리\"}");
                case COMMENTS_TURNED_OFF -> {
                    CommentFixtures.allow(CommentFixtures.boardOf(postId), "OFF", "IMMEDIATE", "IMMEDIATE");
                    yield new MockHttpServletResponse();
                }
                case DELETED_BY_AUTHOR -> admins.newBrowser()
                        .remoteAddress("203.0.113.140")
                        .postJson(CommentFixtures.PUBLIC + "/" + commentId + "/delete", "{\"password\":"
                                + CommentFixtures.json(CommentFixtures.PASSWORD) + "}");
                case POST_HIDDEN -> {
                    superuser().sql("UPDATE kasl.board_post SET status = 'HIDDEN' WHERE id = :id")
                            .param("id", postId)
                            .update();
                    yield new MockHttpServletResponse();
                }
            };
            assertThat(response.getStatus()).as("가리는 요청의 응답")
                    .isBetween(200, 204);
        }

        /** 임시조치한 비회원 댓글의 신고. 조치를 알린 메일은 비운다. */
        private String blockedReport(AdminBrowser admin) {
            String resource = REPORT_ADMIN + "/" + report("ABUSE", "null");
            act(admin, resource, "/handle", "\"action\":\"TEMPORARY_BLOCK\",\"days\":7");
            outbox.deliverPending();
            mails.clear();
            return resource;
        }

        private boolean targetVisible(AdminBrowser admin, String resource) {
            return admin.json(admin.get(resource))
                    .get("targetVisible")
                    .asBoolean();
        }

        @ParameterizedTest
        @EnumSource(value = HiddenWhileBlocked.class, names = "DELETED_BY_AUTHOR", mode = EnumSource.Mode.EXCLUDE)
        @DisplayName("임시조치한 동안 다른 까닭으로 가려진 댓글의 해제는 글쓴이에게 계속 볼 수 없다고 알린다")
        void handle_restoreHiddenComment_mailSaysStillHidden(HiddenWhileBlocked cause) {
            // Given
            AdminBrowser admin = reportAdmin();
            String resource = blockedReport(admin);
            hide(cause);
            // 숨김을 알리는 메일은 따로 간다: 여기서는 해제 메일만 본다
            outbox.deliverPending();
            mails.clear();

            // When
            act(admin, resource, "/handle", "\"action\":\"RESTORE\"");

            // Then
            assertSingleMail("댓글의 임시조치가 해제되었지만 댓글은 계속 볼 수 없습니다");
            assertThat(mails.lastTo(EMAIL)
                    .text()).doesNotContain("다시 볼 수 있게", "숨", "삭제");
            assertThat(targetVisible(admin, resource)).as("관리자 신고 상세의 공개 여부")
                    .isFalse();
        }

        @Test
        @DisplayName("임시조치한 동안 글쓴이가 지운 댓글이면 해제해도 글쓴이에게 알리지 않는다")
        void handle_restoreDeletedByAuthor_mailsNothing() {
            // Given
            AdminBrowser admin = reportAdmin();
            String resource = blockedReport(admin);
            hide(HiddenWhileBlocked.DELETED_BY_AUTHOR);

            // When
            act(admin, resource, "/handle", "\"action\":\"RESTORE\"");
            outbox.deliverPending();

            // Then
            assertThat(mails.to(EMAIL)).isEmpty();
            assertThat(targetVisible(admin, resource)).isFalse();
        }

        @Test
        @DisplayName("불법촬영물등 신고로 가린 비회원 댓글의 글쓴이에게 가렸다는 사실과 다시 공개한 사실을 댓글이라고 불러 알린다")
        void handle_illegalFilmingComment_mailsHideThenReopen() {
            // Given
            AdminBrowser admin = reportAdmin();
            outbox.deliverPending();
            mails.clear();
            String resource = REPORT_ADMIN + "/" + report("ILLEGAL_FILMING", "[\"NONCONSENSUAL_FILMING\"]");
            outbox.deliverPending();
            List<String> hidden = mails.to(EMAIL)
                    .stream()
                    .map(MailMessage::subject)
                    .toList();
            mails.clear();

            // When
            act(admin, resource, "/handle", "\"action\":\"RESTORE\",\"confirmedNotIllegal\":true");

            // Then
            assertThat(hidden).singleElement()
                    .asString()
                    .endsWith("댓글이 숨김 처리되었습니다");
            assertSingleMail("댓글의 숨김 처리가 해제되었습니다");
            assertThat(mails.lastTo(EMAIL)
                    .text()).contains("이제 다른 사람도 댓글을 볼 수 있습니다")
                    .doesNotContain("신고", "불법");
        }

        private void moderate(String fields) {
            MockHttpServletResponse response = admins.loginWith("comments:VIEW", "comments:UPDATE", "board:VIEW")
                    .postJson(CommentFixtures.ADMIN + "/" + commentId + "/actions", "{" + fields + "}");
            assertThat(response.getStatus()).as("댓글 관리의 응답")
                    .isEqualTo(200);
        }

        @Test
        @DisplayName("숨긴 것을 알린 댓글을 신고로도 가린 뒤 숨김을 먼저 풀어도, 접속차단을 해제할 때 다시 공개했다고 한 번 알린다")
        void handle_restoreAfterUnhide_mailsReopenedOnce() {
            // Given: 숨기기 전에 들어온 신고를 숨긴 뒤에 불법촬영물등으로 보고 심의를 요청한다. 이미 보이지 않으므로 가렸다는 메일은 없다
            AdminBrowser admin = reportAdmin();
            String resource = REPORT_ADMIN + "/" + report("ABUSE", "null");
            moderate("\"action\":\"HIDE\",\"reason\":\"SPAM\"");
            act(admin, resource, "/handle", "\"action\":\"REVIEW_REQUEST\","
                    + "\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]");
            outbox.deliverPending();
            List<String> hidden = mails.to(EMAIL)
                    .stream()
                    .map(MailMessage::subject)
                    .toList();
            mails.clear();
            moderate("\"action\":\"UNHIDE\"");
            outbox.deliverPending();
            List<MailMessage> unhidden = List.copyOf(mails.to(EMAIL));
            act(admin, resource, "/handle", "\"action\":\"REVIEW_RESULT\",\"reviewResult\":\"NOT_APPLICABLE\"");

            // When
            act(admin, resource, "/handle", "\"action\":\"RESTORE\",\"confirmedNotIllegal\":true");

            // Then
            assertThat(hidden).singleElement()
                    .asString()
                    .contains("댓글이 숨김 처리되었습니다");
            assertThat(unhidden).isEmpty();
            assertSingleMail("댓글의 숨김 처리가 해제되었습니다");
            assertThat(mails.lastTo(EMAIL)
                    .text()).contains("이제 다른 사람도 댓글을 볼 수 있습니다");
        }

        @Test
        @DisplayName("가려지지 않은 댓글의 해제는 글쓴이에게 다시 볼 수 있다고 알린다")
        void handle_restoreShownComment_mailSaysVisibleAgain() {
            // Given
            AdminBrowser admin = reportAdmin();
            String resource = blockedReport(admin);

            // When
            act(admin, resource, "/handle", "\"action\":\"RESTORE\"");

            // Then
            assertSingleMail("댓글의 임시조치가 해제되었습니다");
            assertThat(mails.lastTo(EMAIL)
                    .text()).contains("다시 볼 수 있게 되었습니다");
            assertThat(targetVisible(admin, resource)).as("관리자 신고 상세의 공개 여부")
                    .isTrue();
        }
    }

    @Nested
    @DisplayName("기관 등의 요청 테스트")
    class LegalRequestTest {

        @Test
        @DisplayName("후보자의 요청으로 바로 지워도 비회원 글쓴이에게 한 통을 보내고 주소를 남기지 않는다")
        void create_candidateDelete_notifiesGuestOnce() {
            // When
            createLegalRequest(reportAdmin(), "\"basis\":\"CANDIDATE\",\"measure\":\"DELETE\","
                    + "\"requester\":\"시험후보자\",\"comply\":true,\"complyReason\":\"시험\"");

            // Then
            assertNotifiedOnce("후보자의 요청으로 댓글이 삭제되었습니다");
        }

        @Test
        @DisplayName("기관의 명령으로 가릴 때 비회원 글쓴이에게 알리고, 나중에 지울 때 또 보내지 않으며 주소를 남기지 않는다")
        void act_removeAfterOrder_keepsSingleNotice() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = createLegalRequest(admin, "\"basis\":\"KCC_ORDER\",\"measure\":\"RESTRICT\","
                    + "\"requester\":\"방송미디어통신위원회\",\"notifyAuthor\":true,\"notifyReason\":\"시험\","
                    + "\"opinion\":\"GIVEN\"");

            // When
            act(admin, LEGAL_ADMIN + "/" + id, "/actions", "\"action\":\"REMOVE\"");

            // Then
            assertNotifiedOnce("방송미디어통신위원회의 명령으로 댓글이 숨김 처리되었습니다");
        }
    }
}
