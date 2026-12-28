package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.PASSWORD;
import static dev.isaacwell.kasl.comment.CommentFixtures.PUBLIC;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.formToken;
import static dev.isaacwell.kasl.comment.CommentFixtures.guestBody;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.json;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.superuser;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeAsGuest;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeVerified;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 댓글의 신고: 신고 모듈(kasl-moderation)의 신고 기능에 종류 {@code comment}로 등록되어 임시조치는 자리 문구로 공시되고(정보통신망법 제44조의2 ②), 비회원 게시자가 남긴 통지용
 * 이메일로 조치를 알린다(같은 조 ②). 불법촬영물 신고는 바로 막고, 신고로 지우면 내용이 그 자리에서 비워진다. 처리 중인 신고가 걸린 댓글은 고칠 수 없다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentReportTest {

    private static final String REPORT = "/api/public/reports";

    private static final String REPORT_ADMIN = "/api/admin/reports";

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
        CommentFixtures.cleanUp(mails, admins);
    }

    private static String reportBody(long commentId, String reason) {
        String kinds = "ILLEGAL_FILMING".equals(reason) ? "[\"NONCONSENSUAL_FILMING\"]" : "null";
        return "{\"targetType\":\"comment\",\"targetId\":" + commentId + ",\"reason\":\"" + reason
                + "\",\"illegalKinds\":" + kinds + "}";
    }

    private static long lastReportId() {
        return superuser().sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    private static JsonNode firstItem(AdminBrowser browser, long postId) {
        return CommentFixtures.list(browser, postId)
                .get("items")
                .get(0);
    }

    @Nested
    @DisplayName("handle 테스트")
    class HandleTest {

        @Test
        @DisplayName("권리침해 신고에 임시조치를 하면 자리 문구(BLOCKED)로 공시되고 게시자가 남긴 통지용 이메일로 알린다")
        void handle_temporaryBlock_showsPlaceholderAndNotifiesGuest() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = admins.newBrowser()
                    .remoteAddress("203.0.113.90");
            String email = "comment-author-0199@example.org";
            LogLeakMarkers.register("comment-author-0199");
            String token = formToken(writer, postId);
            long id = idOf(writer, writeVerified(writer, mails, guestBody(postId, null, "게시자", "권리침해 글", token)
                    .replace("}", ",\"email\":" + json(email) + ",\"emailConsent\":true}")));
            admins.newBrowser()
                    .remoteAddress("203.0.113.91")
                    .postJson(REPORT, reportBody(id, "RIGHTS_INFRINGEMENT"));

            // When
            admins.loginWith("reports:VIEW", "reports:UPDATE")
                    .postJson(REPORT_ADMIN + "/" + lastReportId() + "/handle",
                            "{\"action\":\"TEMPORARY_BLOCK\",\"days\":7,\"note\":\"시험 처리\",\"version\":0}");
            outbox.deliverPending();

            // Then
            JsonNode item = firstItem(admins.newBrowser(), postId);
            assertThat(item.get("state")
                    .asString() + " "
                    + item.get("body")
                            .isNull()
                    + " " + mails.lastTo(email)
                            .subject())
                    .contains("BLOCKED true", "임시조치");
        }

        @Test
        @DisplayName("영어 글에 달린 댓글의 조치 메일은 그 글이 있는 영어 화면의 주소를 적는다")
        void handle_commentOnEnglishPost_mailHasEnglishAddress() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = admins.newBrowser()
                    .remoteAddress("203.0.113.96");
            String email = "comment-author-0198@example.org";
            LogLeakMarkers.register("comment-author-0198");
            String token = formToken(writer, postId);
            long id = idOf(writer, writeVerified(writer, mails, guestBody(postId, null, "게시자", "권리침해 글", token)
                    .replace("}", ",\"email\":" + json(email) + ",\"emailConsent\":true}")));
            superuser().sql("UPDATE kasl.board_post SET locale = 'en' WHERE id = :id")
                    .param("id", postId)
                    .update();
            admins.newBrowser()
                    .remoteAddress("203.0.113.97")
                    .postJson(REPORT, reportBody(id, "RIGHTS_INFRINGEMENT"));

            // When
            admins.loginWith("reports:VIEW", "reports:UPDATE")
                    .postJson(REPORT_ADMIN + "/" + lastReportId() + "/handle",
                            "{\"action\":\"TEMPORARY_BLOCK\",\"days\":7,\"note\":\"시험 처리\",\"version\":0}");
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(email)
                    .text()).contains("/en/boards/free/" + postId + "#comment-" + id);
        }

        @Test
        @DisplayName("처리 중인 신고가 걸린 댓글은 작성자가 고칠 수 없고 신고 때문이라는 이유를 알린다(409 under-report)")
        void editGuest_underReport_isConflict() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = admins.newBrowser()
                    .remoteAddress("203.0.113.92");
            long id = idOf(writer, writeAsGuest(writer, postId, null, "신고될 글"));
            admins.newBrowser()
                    .remoteAddress("203.0.113.93")
                    .postJson(REPORT, reportBody(id, "SPAM"));

            // When
            MockHttpServletResponse response = writer.postJson(PUBLIC + "/" + id + "/edit", "{\"password\":" + json(
                    PASSWORD) + ",\"body\":\"증거 바꾸기\",\"version\":" + column(id, "body_version") + "}");

            // Then
            JsonNode problem = writer.json(response);
            assertThat(response.getStatus() + " " + problem.get("code")
                    .asString() + " "
                    + problem.get("detail")
                            .asString()
                    + " " + column(id, "body")).isEqualTo(
                            "409 under-report 신고를 처리하는 중인 댓글이라 수정할 수 없습니다. 신고될 글");
        }

        @Test
        @DisplayName("불법촬영물 신고는 접수하면서 바로 막고 신고의 유통 위치에 글 주소와 댓글 앵커가 남는다")
        void report_illegalFilming_blocksImmediatelyWithLocation() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = admins.newBrowser()
                    .remoteAddress("203.0.113.94");
            long id = idOf(writer, writeAsGuest(writer, postId, null, "링크 글"));

            // When
            admins.newBrowser()
                    .remoteAddress("203.0.113.95")
                    .postJson(REPORT, reportBody(id, "ILLEGAL_FILMING"));

            // Then
            String location = superuser().sql("SELECT location FROM kasl.report WHERE id = :id")
                    .param("id", lastReportId())
                    .query(String.class)
                    .single();
            assertThat(firstItem(admins.newBrowser(), postId).get("state")
                    .asString()).isEqualTo("BLOCKED");
            assertThat(location).endsWith("/boards/free/" + postId + "#comment-" + id);
        }

        @Test
        @DisplayName("신고로 지우면 내용이 그 자리에서 비워지고 자리 문구는 신고로 삭제(REMOVED)다")
        void handle_remove_clearsAndShowsRemoved() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = admins.newBrowser()
                    .remoteAddress("203.0.113.96");
            long id = idOf(writer, writeAsGuest(writer, postId, null, "지워질 글"));
            admins.newBrowser()
                    .remoteAddress("203.0.113.97")
                    .postJson(REPORT, reportBody(id, "ABUSE"));

            // When
            admins.loginWith("reports:VIEW", "reports:UPDATE")
                    .postJson(REPORT_ADMIN + "/" + lastReportId() + "/handle",
                            "{\"action\":\"REMOVE\",\"note\":\"시험 처리\",\"version\":0}");

            // Then
            assertThat(firstItem(admins.newBrowser(), postId).get("state")
                    .asString() + " " + column(id, "body") + " " + column(id, "report_removed")).isEqualTo(
                            "REMOVED null true");
        }
    }
}
