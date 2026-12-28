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

import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 글 단위 댓글 닫기: 새 댓글만 막기와 기존 댓글도 숨기기, 이유 필수, 감사 기록, 다시 열면 다시 보임, 숨김은 삭제가 아님(댓글 상태·내 댓글 목록·본인 삭제가 그대로).
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentThreadCloseTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private CommentCounts counts;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        CommentFixtures.cleanUp(mails, admins);
    }

    private AdminBrowser guest() {
        return admins.newBrowser()
                .remoteAddress("203.0.113.61");
    }

    private AdminBrowser commentAdmin() {
        return admins.loginWith("comments:VIEW", "comments:UPDATE", "board:VIEW");
    }

    private static String closedUrl(long postId) {
        return ADMIN + "/threads/" + TYPE + "/" + postId + "/closed";
    }

    private static String request(String mode, String reason) {
        return "{\"mode\":\"" + mode + "\",\"reason\":" + json(reason) + "}";
    }

    private static long writeAsMember(AdminBrowser member, long postId, String body) {
        MockHttpServletResponse response = CommentFixtures.postComment(member,
                "{\"type\":\"" + TYPE + "\",\"id\":" + postId
                        + ",\"parentId\":null,\"body\":" + json(body) + "}");
        assertThat(response.getStatus()).as("회원 작성의 상태 코드")
                .isEqualTo(201);
        return idOf(member, response);
    }

    private static JsonNode thread(AdminBrowser admin, long postId) {
        return admin.json(admin.get(ADMIN + "/threads/" + TYPE + "/" + postId));
    }

    @Nested
    @DisplayName("thread 테스트")
    class ThreadTest {

        @Test
        @DisplayName("댓글을 받지 않는 게시판의 글은 공개된 글도 초안도 accepting이 거짓이다")
        void thread_boardWithoutComments_isNotAccepting() {
            // Given
            long boardId = CommentFixtures.board("closed-board");
            long published = CommentFixtures.post(boardId, "ko", "PUBLISHED");
            long draft = CommentFixtures.post(boardId, "ko", "DRAFT");
            AdminBrowser admin = commentAdmin();

            // When
            List<String> accepting = List.of(thread(admin, published).path("accepting")
                    .toString(),
                    thread(admin, draft).path("accepting")
                            .toString());

            // Then
            assertThat(accepting).containsExactly("false", "false");
        }

        @Test
        @DisplayName("그 게시판만 댓글을 받게 했으면 초안도 그 게시판의 설정을 따라 accepting이 참이고, 닫고 다시 연 응답도 같다")
        void thread_draftOnAcceptingBoard_isAccepting() {
            // Given
            long boardId = CommentFixtures.board("open-board");
            CommentFixtures.allow(boardId, "GUESTS", "IMMEDIATE", "IMMEDIATE");
            long draft = CommentFixtures.post(boardId, "ko", "DRAFT");
            AdminBrowser admin = commentAdmin();

            // When
            List<String> accepting = List.of(thread(admin, draft).path("accepting")
                    .toString(),
                    admin.json(admin.putJson(closedUrl(draft), request("NEW_ONLY", "토론 종료")))
                            .path("accepting")
                            .toString(),
                    admin.json(admin.putJson(closedUrl(draft), request("OPEN", "")))
                            .path("accepting")
                            .toString());

            // Then
            assertThat(accepting).containsExactly("true", "true", "true");
        }
    }

    @Nested
    @DisplayName("setClosed 테스트")
    class SetClosedTest {

        @Test
        @DisplayName("새 댓글만 막으면 목록은 그대로 보이고 새 댓글은 409이며, 방식·이유가 응답과 감사 기록에 남는다")
        void setClosed_newOnly_keepsListAndRecordsReason() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest();
            writeAsGuest(browser, postId, null, "먼저 쓴 댓글");
            AdminBrowser admin = commentAdmin();

            // When
            JsonNode view = admin.json(admin.putJson(closedUrl(postId), request("NEW_ONLY", "토론 종료")));
            int write = writeAsGuest(browser, postId, null, "닫힌 뒤").getStatus();

            // Then
            JsonNode list = CommentFixtures.list(browser, postId);
            String detail = superuser().sql("""
                    SELECT detail ->> 'mode' || ' ' || (detail ->> 'reason') FROM kasl_audit.audit_log
                     WHERE action = 'comment.thread.close' ORDER BY id DESC LIMIT 1
                    """)
                    .query(String.class)
                    .single();
            assertThat(view.get("mode")
                    .asString() + " "
                    + view.get("closed")
                            .asBoolean()
                    + " " + view.get("reason")
                            .asString()
                    + " " + write + " " + list.get("total")
                            .asInt()
                    + " " + list.get("policy")
                            .get("closedMode")
                            .asString()
                    + " " + detail).isEqualTo("NEW_ONLY true 토론 종료 409 1 NEW_ONLY NEW_ONLY 토론 종료");
        }

        @Test
        @DisplayName("닫을 때 이유가 비었으면 400이고 닫히지 않는다")
        void setClosed_blankReason_isRejected() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser admin = commentAdmin();

            // When
            MockHttpServletResponse response = admin.putJson(closedUrl(postId), request("HIDE_ALL", "  "));

            // Then
            JsonNode view = admin.json(admin.get(ADMIN + "/threads/" + TYPE + "/" + postId));
            assertThat(response.getStatus() + " " + admin.json(response)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString() + " "
                    + view.get("mode")
                            .asString())
                    .isEqualTo("400 reason OPEN");
        }

        @Test
        @DisplayName("기존 댓글도 숨기면 공개 목록과 댓글 수가 비지만 댓글은 지워지지 않고, 다시 열면 그대로 보인다")
        void setClosed_hideAll_hidesUntilReopened() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest();
            long id = idOf(browser, writeAsGuest(browser, postId, null, "숨겨질 댓글"));
            AdminBrowser admin = commentAdmin();

            // When
            admin.putJson(closedUrl(postId), request("HIDE_ALL", "분쟁"));
            JsonNode hidden = CommentFixtures.list(browser, postId);
            Integer hiddenCount = counts.get(TYPE, List.of(postId))
                    .getOrDefault(postId, 0);
            String statusWhileHidden = column(id, "status");
            JsonNode reopened = admin.json(admin.putJson(closedUrl(postId), "{\"mode\":\"OPEN\"}"));

            // Then
            JsonNode shown = CommentFixtures.list(browser, postId);
            assertThat(hidden.get("total")
                    .asInt() + " "
                    + hidden.get("items")
                            .size()
                    + " " + hidden.get("policy")
                            .get("closedMode")
                            .asString()
                    + " " + hiddenCount + " " + statusWhileHidden + " " + reopened.get("mode")
                            .asString()
                    + " " + reopened.get("reason")
                            .isNull()
                    + " " + shown.get("total")
                            .asInt()
                    + " " + counts.get(TYPE, List.of(postId))
                            .get(postId)
                    + " " + CommentFixtures.auditActions()
                            .contains("comment.thread.open"))
                    .isEqualTo("0 0 HIDE_ALL 0 PUBLISHED OPEN true 1 1 true");
        }

        @Test
        @DisplayName("댓글 관리의 수정 권한이 없으면 닫을 수 없다(403)")
        void setClosed_withoutUpdate_isForbidden() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser viewer = admins.loginWith("comments:VIEW", "board:VIEW");

            // When
            int status = viewer.putJson(closedUrl(postId), request("NEW_ONLY", "이유"))
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("mine 테스트")
    class MineTest {

        @Test
        @DisplayName("기존 댓글을 숨겨도 쓴 회원은 내 댓글 목록에서 계속 보고 스스로 지울 수 있다")
        void mine_hideAll_stillListedAndDeletable() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser member = activeMember(admins, mails, email("closed"), "글쓴이");
            long id = writeAsMember(member, postId, "숨겨질 회원 댓글");
            commentAdmin().putJson(closedUrl(postId), request("HIDE_ALL", "분쟁"));

            // When
            JsonNode mine = member.json(member.get(MEMBER + "/mine"));
            int deleted = member.delete(MEMBER + "/" + id)
                    .getStatus();

            // Then
            assertThat(mine.get("total")
                    .asInt() + " " + deleted + " " + column(id, "status")).isEqualTo("1 204 DELETED");
        }
    }
}
