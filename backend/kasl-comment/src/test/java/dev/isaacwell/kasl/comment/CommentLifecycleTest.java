package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.PUBLIC;
import static dev.isaacwell.kasl.comment.CommentFixtures.TYPE;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.superuser;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeAsGuest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.comment.internal.CommentLifecycle;
import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.policy.PolicyFacts;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.trash.TrashOperations;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 댓글의 공개 범위와 수명: 공개 글·그 언어에만, 휴지통과 다시 공개, 영구 삭제의 묶음 파기, 닫기, 답글 한 단계(DB까지), 작성자 IP 해시의 보관 기간, 처리방침 사실.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentLifecycleTest {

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
    private PolicyFacts policyFacts;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        CommentFixtures.cleanUp(mails, admins);
    }

    private AdminBrowser guest() {
        return admins.newBrowser()
                .remoteAddress("203.0.113.60");
    }

    private static int listStatus(AdminBrowser browser, long postId, String locale) {
        return browser.get(PUBLIC + "?type=" + TYPE + "&id=" + postId + "&locale=" + locale)
                .getStatus();
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("공개가 아닌 글(숨김)과 다른 언어의 글은 404다")
        void list_notPublicOrOtherLocale_isNotFound() {
            // Given
            long board = CommentFixtures.board("free");
            long hidden = CommentFixtures.post(board, "ko", "HIDDEN");
            long english = CommentFixtures.post(board, "en", "PUBLISHED");
            CommentFixtures.allow(board, "GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest();

            // When
            String statuses = listStatus(browser, hidden, "ko") + " " + listStatus(browser, english, "ko") + " "
                    + listStatus(browser, english, "en");

            // Then
            assertThat(statuses).isEqualTo("404 404 200");
        }

        @Test
        @DisplayName("댓글을 받지 않게 한 글의 목록은 오류가 아니라 받지 않는다는 규칙과 빈 목록이다: 전에 쓴 댓글은 나오지 않고, 쓰기는 404다")
        void list_audienceOff_isEmptyWithRule() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest();
            writeAsGuest(browser, postId, null, "끄기 전에 쓴 댓글");
            String token = CommentFixtures.formToken(browser, postId);
            CommentFixtures.allow(CommentFixtures.boardOf(postId), "OFF", "IMMEDIATE", "IMMEDIATE");

            // When
            MockHttpServletResponse response = browser.get(PUBLIC + "?type=" + TYPE + "&id=" + postId);
            int written = browser.postJson(PUBLIC, CommentFixtures.guestBody(postId, null, "손님", "끈 뒤에 쓰는 댓글", token))
                    .getStatus();

            // Then
            JsonNode page = browser.json(response);
            assertThat(response.getStatus() + " " + page.path("policy")
                    .path("audience")
                    .asString() + " " + page.path("total") + " " + page.path("items") + " " + written)
                    .isEqualTo("200 OFF 0 [] 404");
        }

        @Test
        @DisplayName("휴지통으로 간 글의 댓글은 404이고, 복구해 다시 공개하면 돌아온다")
        void list_trashedThenRestoredAndPublished_returns() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest();
            writeAsGuest(browser, postId, null, "남는 댓글");
            superuser().sql("UPDATE kasl.board_post SET deleted_at = now(), status = 'HIDDEN' WHERE id = :id")
                    .param("id", postId)
                    .update();
            int trashed = listStatus(browser, postId, "ko");

            // When
            superuser().sql("UPDATE kasl.board_post SET deleted_at = NULL, status = 'PUBLISHED' WHERE id = :id")
                    .param("id", postId)
                    .update();

            // Then
            assertThat(trashed + " " + CommentFixtures.list(browser, postId)
                    .get("total")
                    .asInt()).isEqualTo("404 1");
        }

        @Test
        @DisplayName("답글의 답글은 API가 400으로 막고 DB의 외래 키도 막는다")
        void create_replyToReply_isRejectedDownToDatabase() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest();
            long root = idOf(browser, writeAsGuest(browser, postId, null, "원 댓글"));
            long reply = idOf(browser, writeAsGuest(browser, postId, root, "답글"));

            // When
            MockHttpServletResponse response = writeAsGuest(browser, postId, reply, "답글의 답글");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
            assertThatThrownBy(() -> superuser().sql("""
                    INSERT INTO kasl.comment (thread_id, parent_id, depth, author_kind, nickname, password_hash, body,
                                              status, created_at, status_changed_at)
                    SELECT thread_id, :parent, 1, 'GUEST', 'x', 'x', 'x', 'PUBLISHED', now(), now()
                      FROM kasl.comment WHERE id = :parent
                    """)
                    .param("parent", reply)
                    .update()).isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        @DisplayName("관리자가 닫은 글에는 새 댓글이 409 comments-closed이고 목록은 보인다")
        void create_closedThread_isConflict() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest();
            admins.loginWith("comments:VIEW", "comments:UPDATE", "board:VIEW")
                    .putJson(CommentFixtures.ADMIN + "/threads/" + TYPE + "/" + postId + "/closed",
                            "{\"mode\":\"NEW_ONLY\",\"reason\":\"토론 종료\"}");

            // When
            MockHttpServletResponse response = writeAsGuest(browser, postId, null, "닫힌 뒤");

            // Then
            JsonNode list = CommentFixtures.list(browser, postId);
            assertThat(response.getStatus() + " " + browser.json(response)
                    .get("code")
                    .asString() + " "
                    + list.get("policy")
                            .get("closed")
                            .asBoolean())
                    .isEqualTo("409 comments-closed true");
        }
    }

    @Nested
    @DisplayName("onPurged 테스트")
    class OnPurgedTest {

        @Test
        @DisplayName("글을 영구 삭제하면 그 글의 댓글 묶음이 통째로 지워지고 감사 기록이 남는다")
        void onPurged_trashPurge_deletesThread() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest();
            writeAsGuest(browser, postId, null, "사라질 댓글");
            superuser().sql("UPDATE kasl.board_post SET deleted_at = now() WHERE id = :id")
                    .param("id", postId)
                    .update();

            // When
            trash.purge(TYPE, postId);

            // Then
            Integer left = superuser().sql("SELECT count(*) FROM kasl.comment_thread")
                    .query(Integer.class)
                    .single();
            assertThat(left + " " + CommentFixtures.auditActions()
                    .contains("comment.thread.purge")).isEqualTo("0 true");
        }
    }

    @Nested
    @DisplayName("purgeHourly 테스트")
    class PurgeHourlyTest {

        @Test
        @DisplayName("작성자 IP 해시는 작성 뒤 7일에서 실행 간격을 뺀 때가 지나면 비워진다")
        void purgeHourly_afterRetention_clearsIpHash() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest();
            long id = idOf(browser, writeAsGuest(browser, postId, null, "해시 보관"));
            clock.advance(Duration.ofDays(6)
                    .plusHours(22));
            lifecycle.purgeHourly();
            String before = column(id, "ip_hash IS NOT NULL");
            clock.advance(Duration.ofHours(1));

            // When
            lifecycle.purgeHourly();

            // Then
            assertThat(before + " " + column(id, "ip_hash IS NOT NULL")).isEqualTo("true false");
        }
    }

    @Nested
    @DisplayName("cleanupDaily 테스트")
    class CleanupDailyTest {

        @Test
        @DisplayName("답글이 모두 빠진 자리 행은 매일 정리가 지운다")
        void cleanupDaily_placeholderWithoutReplies_isDeleted() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest();
            long root = idOf(browser, writeAsGuest(browser, postId, null, "원 댓글"));
            long reply = idOf(browser, writeAsGuest(browser, postId, root, "답글"));
            browser.postJson(PUBLIC + "/" + root + "/delete", "{\"password\":" + CommentFixtures.json(
                    CommentFixtures.PASSWORD) + "}");
            browser.postJson(PUBLIC + "/" + reply + "/delete", "{\"password\":" + CommentFixtures.json(
                    CommentFixtures.PASSWORD) + "}");

            // When
            int deleted = lifecycle.cleanupDaily();

            // Then
            assertThat(deleted + " " + column(root, "status")).isEqualTo("2 null");
        }
    }

    @Nested
    @DisplayName("policyFacts 테스트")
    class PolicyFactsTest {

        @Test
        @DisplayName("비회원 댓글을 켜면 처리방침 사실에 비회원 댓글 항목과 IP 해시 보관 기간이 생긴다")
        void policyFacts_guestCommentsEnabled_addsFacts() {
            // Given
            String before = policyFacts.current()
                    .toString();
            openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");

            // When
            String after = policyFacts.current()
                    .toString();

            // Then
            assertThat(before).doesNotContain("comment.guest");
            assertThat(after).contains("comment.guest", "comment.ip-hash-retention");
        }
    }
}
