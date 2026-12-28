package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.TYPE;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.superuser;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeAsGuest;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.trash.TrashOperations;
import dev.isaacwell.kasl.trash.TrashOperations.PurgeOutcome;
import java.sql.Timestamp;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 신고된 댓글이 달린 원본 글의 보존: 글 자신에는 신고가 없어도 그 글에 달린 댓글에 처리 중인 신고가 있으면 휴지통의 영구 삭제가 글을 지우지 않고 남겨 둔다. 남겨 둔 글은 복구할 수 없고, 관리자 신고
 * 상세에서 댓글과 함께 원본 글의 제목과 본문이 보이며, 댓글의 신고가 모두 끝나면 영구 삭제된다. 신고가 없는 글은 바로 지워진다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentPurgeHoldTest {

    private static final String REPORT = "/api/public/reports";

    private static final String REPORT_ADMIN = "/api/admin/reports";

    private static final String TRASH = "/api/admin/trash";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TrashOperations trash;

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
    private long report(long commentId, String ip) {
        MockHttpServletResponse response = guest(ip).postJson(REPORT, "{\"targetType\":\"comment\",\"targetId\":"
                + commentId + ",\"reason\":\"ABUSE\",\"illegalKinds\":null}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        return superuser().sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE");
    }

    private static int dismiss(AdminBrowser admin, long reportId) {
        long version = admin.json(admin.get(REPORT_ADMIN + "/" + reportId))
                .get("version")
                .asLong();
        return admin.postJson(REPORT_ADMIN + "/" + reportId + "/handle",
                "{\"action\":\"DISMISS\",\"note\":\"시험 처리\",\"version\":" + version + "}")
                .getStatus();
    }

    /** 글을 휴지통으로 옮긴다(관리자 화면 대신 DB에). */
    private void trashPost(long postId) {
        superuser().sql("UPDATE kasl.board_post SET deleted_at = :now, status = 'HIDDEN' WHERE id = :id")
                .param("now", Timestamp.from(clock.instant()))
                .param("id", postId)
                .update();
    }

    private static boolean postExists(long postId) {
        return superuser().sql("SELECT count(*) FROM kasl.board_post WHERE id = :id")
                .param("id", postId)
                .query(Integer.class)
                .single() == 1;
    }

    private static int holdRows() {
        return superuser().sql("SELECT count(*) FROM kasl.content_purge_hold")
                .query(Integer.class)
                .single();
    }

    /** 신고된 댓글 하나가 달린, 휴지통에 든 글. 돌려주는 값은 {글 id, 댓글 id, 신고 id}다. */
    private long[] trashedPostWithReportedComment(String writerIp, String reporterIp) {
        long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
        AdminBrowser writer = guest(writerIp);
        long comment = idOf(writer, writeAsGuest(writer, postId, null, "신고된 댓글"));
        long reportId = report(comment, reporterIp);
        trashPost(postId);
        return new long[]{postId, comment, reportId};
    }

    @Nested
    @DisplayName("purge 테스트")
    class PurgeTest {

        @Test
        @DisplayName("신고된 댓글이 달린 글은 글 자신에 신고가 없어도 영구 삭제하지 않고 남겨 둔다")
        void purge_postWithReportedComment_keepsPost() {
            // Given
            long[] ids = trashedPostWithReportedComment("203.0.113.141", "203.0.113.142");

            // When
            PurgeOutcome outcome = trash.purge(TYPE, ids[0]);

            // Then
            String title = superuser().sql("SELECT title || '/' || body FROM kasl.board_post WHERE id = :id")
                    .param("id", ids[0])
                    .query(String.class)
                    .single();
            assertThat(outcome + " " + title + " " + holdRows()).isEqualTo("HELD 시험 글/<p>본문</p> 1");
        }

        @Test
        @DisplayName("남겨 둔 원본 글의 제목과 본문은 관리자 신고 상세에서 신고된 댓글의 내용과 함께 보인다")
        void purge_postWithReportedComment_showsPostAsContextInReportDetail() {
            // Given
            long[] ids = trashedPostWithReportedComment("203.0.113.143", "203.0.113.144");

            // When
            trash.purge(TYPE, ids[0]);

            // Then
            AdminBrowser admin = reportAdmin();
            JsonNode held = admin.json(admin.get(REPORT_ADMIN + "/" + ids[2] + "/held-content"));
            assertThat(held.get("body")
                    .asString() + " | "
                    + held.get("context")
                            .get("type")
                            .asString()
                    + " " + held.get("context")
                            .get("id")
                            .asLong()
                    + " " + held.get("context")
                            .get("title")
                            .asString()
                    + " " + held.get("context")
                            .get("body")
                            .asString())
                    .isEqualTo("신고된 댓글 | " + TYPE + " " + ids[0] + " 시험 글 본문");
        }

        @Test
        @DisplayName("신고가 없는 댓글만 달린 글은 바로 영구 삭제한다")
        void purge_postWithoutReport_deletesNow() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.145");
            writeAsGuest(writer, postId, null, "그냥 댓글");
            trashPost(postId);

            // When
            PurgeOutcome outcome = trash.purge(TYPE, postId);

            // Then
            assertThat(outcome + " " + postExists(postId) + " " + holdRows()).isEqualTo("PURGED false 0");
        }

        @Test
        @DisplayName("처리가 끝난 신고만 있는 댓글이 달린 글은 바로 영구 삭제한다")
        void purge_postWithClosedReportOnly_deletesNow() {
            // Given
            long[] ids = trashedPostWithReportedComment("203.0.113.146", "203.0.113.147");
            dismiss(reportAdmin(), ids[2]);

            // When
            PurgeOutcome outcome = trash.purge(TYPE, ids[0]);

            // Then
            assertThat(outcome + " " + postExists(ids[0])).isEqualTo("PURGED false");
        }

        @Test
        @DisplayName("최고관리자의 영구 삭제 요청은 남겨 둘 때 202로 답하고 휴지통 목록은 그 글을 남겨 둔 글(삭제 보류 중 보존)로 표시한다")
        void purge_viaApi_answersAcceptedAndListsAsHeld() {
            // Given
            long[] ids = trashedPostWithReportedComment("203.0.113.148", "203.0.113.149");
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            int status = admin.delete(TRASH + "/" + TYPE + "/" + ids[0])
                    .getStatus();

            // Then
            JsonNode item = admin.json(admin.get(TRASH))
                    .get("items")
                    .get(0);
            assertThat(status + " " + item.get("id")
                    .asLong() + " "
                    + item.get("purgeHeldAt")
                            .isNull())
                    .isEqualTo("202 " + ids[0] + " false");
        }

        @Test
        @DisplayName("이미 남겨 둔 글을 다시 영구 삭제하려 하면 409다")
        void purge_alreadyHeld_isConflict() {
            // Given
            long[] ids = trashedPostWithReportedComment("203.0.113.150", "203.0.113.151");
            AdminBrowser admin = admins.loginAsSuperAdmin();
            admin.delete(TRASH + "/" + TYPE + "/" + ids[0]);

            // When
            int status = admin.delete(TRASH + "/" + TYPE + "/" + ids[0])
                    .getStatus();

            // Then
            assertThat(status + " " + postExists(ids[0])).isEqualTo("409 true");
        }
    }

    @Nested
    @DisplayName("purgeExpired 테스트")
    class PurgeExpiredTest {

        @Test
        @DisplayName("보관 기간이 지나도 신고된 댓글이 달린 글은 남겨 두고 신고가 없는 글만 지운다")
        void purgeExpired_reportedComment_holdsOnlyThatPost() {
            // Given
            long[] ids = trashedPostWithReportedComment("203.0.113.152", "203.0.113.153");
            long plain = CommentFixtures.post(CommentFixtures.boardOf(ids[0]), "ko", "HIDDEN");
            trashPost(plain);
            clock.advance(trash.retention()
                    .plus(Duration.ofDays(1)));

            // When
            int purged = trash.purgeExpired();

            // Then
            assertThat(purged + " " + postExists(ids[0]) + " " + postExists(plain) + " " + trash.purgeExpired())
                    .isEqualTo("1 true false 0");
        }
    }

    @Nested
    @DisplayName("restore 테스트")
    class RestoreTest {

        @Test
        @DisplayName("영구 삭제를 요청해 남겨 둔 글은 복구할 수 없다(409)")
        void restore_heldPost_isConflict() {
            // Given
            long[] ids = trashedPostWithReportedComment("203.0.113.154", "203.0.113.155");
            trash.purge(TYPE, ids[0]);
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            int status = admin.post(TRASH + "/" + TYPE + "/" + ids[0] + "/restore")
                    .getStatus();

            // Then
            String deletedAt = superuser()
                    .sql("SELECT (deleted_at IS NOT NULL)::text FROM kasl.board_post WHERE id = :id")
                    .param("id", ids[0])
                    .query(String.class)
                    .single();
            assertThat(status + " " + deletedAt).isEqualTo("409 true");
        }
    }

    @Nested
    @DisplayName("handle 테스트")
    class HandleTest {

        @Test
        @DisplayName("댓글의 신고 처리가 끝나면 그 트랜잭션에서 남겨 둔 원본 글의 영구 삭제를 마무리하고 댓글 내용도 비운다")
        void handle_commentReportClosed_finishesPostPurge() {
            // Given
            long[] ids = trashedPostWithReportedComment("203.0.113.156", "203.0.113.157");
            trash.purge(TYPE, ids[0]);
            boolean before = postExists(ids[0]);

            // When
            dismiss(reportAdmin(), ids[2]);

            // Then
            assertThat(before + " " + postExists(ids[0]) + " " + holdRows() + " " + column(ids[1], "body")).isEqualTo(
                    "true false 0 null");
        }

        @Test
        @DisplayName("신고된 댓글이 둘이면 둘 다 끝나야 원본 글을 영구 삭제한다")
        void handle_oneOfTwoCommentReportsClosed_keepsPost() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.158");
            long first = idOf(writer, writeAsGuest(writer, postId, null, "첫 신고 댓글"));
            long firstReport = report(first, "203.0.113.159");
            long second = idOf(writer, writeAsGuest(writer, postId, null, "둘째 신고 댓글"));
            long secondReport = report(second, "203.0.113.160");
            trashPost(postId);
            trash.purge(TYPE, postId);
            AdminBrowser admin = reportAdmin();
            dismiss(admin, firstReport);
            boolean afterFirst = postExists(postId);

            // When
            dismiss(admin, secondReport);

            // Then
            assertThat(afterFirst + " " + postExists(postId)).isEqualTo("true false");
        }

        @Test
        @DisplayName("남겨 둔 원본 글의 영구 삭제가 끝나면 감사 로그에 보류와 영구 삭제가 차례로 남는다")
        void handle_commentReportClosed_auditsHoldThenPurge() {
            // Given
            long[] ids = trashedPostWithReportedComment("203.0.113.161", "203.0.113.162");
            trash.purge(TYPE, ids[0]);

            // When
            dismiss(reportAdmin(), ids[2]);

            // Then
            assertThat(CommentFixtures.auditActions()
                    .stream()
                    .filter(action -> action.startsWith("content.purge"))
                    .toList()).containsExactly("content.purge-hold", "content.purge");
        }
    }
}
