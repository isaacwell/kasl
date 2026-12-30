package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.ADMIN;
import static dev.isaacwell.kasl.comment.CommentFixtures.SETTINGS;
import static dev.isaacwell.kasl.comment.CommentFixtures.TYPE;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.superuser;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeAsGuest;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 댓글의 관리자 쪽: 메뉴 권한과 글 메뉴 권한, 승인 대기 큐와 승인·숨김·삭제·일괄 처리, 관리자 답글, 설정·금지어·방문자 막기, 감사 기록(본문 없음), 점검 알림.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentAdminTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        CommentFixtures.cleanUp(mails, admins);
    }

    private AdminBrowser moderator() {
        return admins.loginWith("comments:VIEW", "comments:UPDATE", "comments:DELETE", "board:VIEW",
                "comment-settings:VIEW", "comment-settings:UPDATE");
    }

    private long pendingComment(long postId, String ip, String body) {
        AdminBrowser guest = admins.newBrowser()
                .remoteAddress(ip);
        return idOf(guest, writeAsGuest(guest, postId, null, body));
    }

    private static String auditDetails(String action) {
        return superuser().sql("SELECT coalesce(string_agg(detail::text, '|'), '') FROM kasl_audit.audit_log"
                + " WHERE action = :action")
                .param("action", action)
                .query(String.class)
                .single();
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("댓글 메뉴 권한만 있고 그 글의 메뉴(게시판) 보기 권한이 없으면 큐가 비어 보인다")
        void list_withoutOwnerMenu_hidesComments() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");
            pendingComment(postId, "203.0.113.70", "대기 글");
            AdminBrowser onlyComments = admins.loginWith("comments:VIEW");

            // When
            JsonNode hidden = onlyComments.json(onlyComments.get(ADMIN + "?status=PENDING"));
            JsonNode visible = moderator().json(moderator().get(ADMIN + "?status=PENDING"));

            // Then
            assertThat(hidden.get("totalItems")
                    .asInt() + " "
                    + visible.get("totalItems")
                            .asInt())
                    .isEqualTo("0 1");
        }

        @Test
        @DisplayName("관리자 응답에는 IP 해시·비밀번호 해시·이메일이 없고 같은 방문자 수만 있다")
        void list_response_hasNoSecrets() throws Exception {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");
            pendingComment(postId, "203.0.113.71", "하나");
            pendingComment(postId, "203.0.113.71", "둘");
            AdminBrowser admin = moderator();

            // When
            MockHttpServletResponse response = admin.get(ADMIN + "?status=PENDING");

            // Then
            JsonNode first = admin.json(response)
                    .get("items")
                    .get(0);
            assertThat(response.getContentAsString()).doesNotContain("ipHash", "passwordHash", "guestEmail",
                    "argon2");
            assertThat(first.get("sameVisitorCount")
                    .asInt() + " " + first.get("flagReasons")).isEqualTo("2 [\"review\"]");
        }

        /** 검색어로 찾은 댓글의 번호. */
        private static List<Long> found(AdminBrowser admin, String query) {
            List<Long> ids = new ArrayList<>();
            for (JsonNode item : admin.json(admin.get(ADMIN + "?q=" + query))
                    .get("items")) {
                ids.add(item.get("id")
                        .asLong());
            }
            return ids;
        }

        @Test
        @DisplayName("검색어는 내용과 회원·비회원 닉네임의 일부에서 찾고, 숫자만이면 번호로도 찾으며, %는 글자 그대로 찾는다")
        void list_query_findsByBodyAuthorAndNumber() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            long first = pendingComment(postId, "203.0.113.90", "겨울 음악회 100% 기대합니다");
            long second = pendingComment(postId, "203.0.113.91", "주차장이 있나요?");
            AdminBrowser member = CommentFixtures.activeMember(admins, mails, CommentFixtures.email("search"), "도토리");
            long third = idOf(member, CommentFixtures.postComment(member, "{\"type\":\"" + TYPE + "\",\"id\":"
                    + postId + ",\"parentId\":null,\"body\":\"회원의 글\"}"));
            AdminBrowser admin = moderator();

            // When
            List<List<Long>> results = List.of(found(admin, "음악회"), found(admin, "손"), found(admin, "토리"), found(admin,
                    String.valueOf(second)), found(admin, "%"), found(admin, "없는 말"));

            // Then
            assertThat(results).containsExactly(List.of(first), List.of(second, first), List.of(third), List.of(second),
                    List.of(first), List.of());
        }

        @Test
        @DisplayName("작성자가 지웠지만 신고 때문에 남은 댓글은 목록에 내용이 없으므로 내용이나 닉네임으로 찾아지지 않고, 상태와 검색어를 함께 쓸 수 있다")
        void list_query_ignoresHeldContent() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long held = pendingComment(postId, "203.0.113.92", "지웠지만 남은 말");
            long hidden = pendingComment(postId, "203.0.113.93", "남은 말 둘");
            superuser().sql("UPDATE kasl.comment SET status = 'DELETED', password_hash = NULL, delete_held_at = now()"
                    + " WHERE id = :id")
                    .param("id", held)
                    .update();
            AdminBrowser admin = moderator();
            admin.postJson(ADMIN + "/" + hidden + "/actions", "{\"action\":\"HIDE\",\"reason\":\"SPAM\"}");

            // When
            JsonNode both = admin.json(admin.get(ADMIN + "?status=PUBLISHED&q=" + "남은"));

            // Then
            assertThat(found(admin, "남은 말")).containsExactly(hidden);
            assertThat(both.get("totalItems")
                    .asInt()).isZero();
        }

        @Test
        @DisplayName("검색어는 감사 기록에 남지 않는다")
        void list_query_isNotAudited() {
            // Given
            AdminBrowser admin = moderator();

            // When
            found(admin, "기록되면안되는말");

            // Then
            assertThat(superuser().sql("SELECT count(*) FROM kasl_audit.audit_log l WHERE l::text LIKE '%기록되면안되는말%'")
                    .query(Long.class)
                    .single()).isZero();
        }
    }

    @Nested
    @DisplayName("act 테스트")
    class ActTest {

        @Test
        @DisplayName("승인하면 공개되고 감사 기록에는 대상만 남고 본문·닉네임은 남지 않는다")
        void act_approve_publishesAndAuditsWithoutBody() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");
            long id = pendingComment(postId, "203.0.113.72", "비밀스러운본문");

            // When
            MockHttpServletResponse response = moderator().postJson(ADMIN + "/" + id + "/actions",
                    "{\"action\":\"APPROVE\",\"version\":0}");

            // Then
            assertThat(response.getStatus() + " " + column(id, "status") + " " + CommentFixtures.list(admins
                    .newBrowser(), postId)
                    .get("total")
                    .asInt()).isEqualTo("200 PUBLISHED 1");
            assertThat(auditDetails("comment.approve")).doesNotContain("비밀스러운본문", "손님");
        }

        @Test
        @DisplayName("버전이 다르면 409다")
        void act_staleVersion_isConflict() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");
            long id = pendingComment(postId, "203.0.113.73", "버전 테스트");

            // When
            MockHttpServletResponse response = moderator().postJson(ADMIN + "/" + id + "/actions",
                    "{\"action\":\"APPROVE\",\"version\":7}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("삭제는 댓글 메뉴의 삭제 권한이 있어야 한다")
        void act_deleteWithoutPermission_isForbidden() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");
            long id = pendingComment(postId, "203.0.113.74", "지울 글");
            AdminBrowser updater = admins.loginWith("comments:VIEW", "comments:UPDATE", "board:VIEW");

            // When
            MockHttpServletResponse response = updater.postJson(ADMIN + "/" + id + "/actions",
                    "{\"action\":\"DELETE\",\"reason\":\"SPAM\"}");

            // Then
            assertThat(response.getStatus() + " " + column(id, "status")).isEqualTo("403 PENDING");
        }

        @Test
        @DisplayName("숨긴 댓글은 공개 목록에서 빠지고 되돌리면 다시 보인다")
        void act_hideThenUnhide_togglesVisibility() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long id = pendingComment(postId, "203.0.113.75", "숨길 글");
            AdminBrowser admin = moderator();
            admin.postJson(ADMIN + "/" + id + "/actions", "{\"action\":\"HIDE\",\"reason\":\"SPAM\"}");
            int hidden = CommentFixtures.list(admins.newBrowser(), postId)
                    .get("items")
                    .size();

            // When
            admin.postJson(ADMIN + "/" + id + "/actions", "{\"action\":\"UNHIDE\"}");

            // Then
            assertThat(hidden + " " + CommentFixtures.list(admins.newBrowser(), postId)
                    .get("items")
                    .size() + " " + auditDetails("comment.hide")).contains("0 1", "SPAM");
        }
    }

    @Nested
    @DisplayName("bulk 테스트")
    class BulkTest {

        @Test
        @DisplayName("일괄 승인은 건마다 결과를 돌려주고, 감사 기록은 실제로 바꾼 댓글마다 한 건만 남는다")
        void bulk_approve_returnsPerItemResults() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");
            long first = pendingComment(postId, "203.0.113.76", "하나");
            long second = pendingComment(postId, "203.0.113.77", "둘");
            AdminBrowser admin = moderator();
            admin.postJson(ADMIN + "/" + second + "/actions", "{\"action\":\"APPROVE\"}");

            // When
            JsonNode results = admin.json(admin.postJson(ADMIN + "/bulk", "{\"ids\":[" + first + "," + second
                    + "],\"action\":\"APPROVE\"}"));

            // Then
            assertThat(results.toString()).isEqualTo("[{\"id\":" + first + ",\"ok\":true,\"error\":null},{\"id\":"
                    + second + ",\"ok\":false,\"error\":\"conflict\"}]");
            assertThat(CommentFixtures.auditActions()
                    .stream()
                    .filter(action -> action.startsWith("comment."))
                    .toList()).containsExactly("comment.approve", "comment.approve");
        }
    }

    @Nested
    @DisplayName("reply 테스트")
    class ReplyTest {

        @Test
        @DisplayName("관리자 답글은 사이트의 표시 이름(운영자)으로 바로 공개되고 누가 썼는지는 감사 기록에만 남는다")
        void reply_admin_showsDisplayName() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long root = pendingComment(postId, "203.0.113.78", "질문입니다");

            // When
            MockHttpServletResponse response = moderator().postJson(ADMIN + "/" + root + "/reply",
                    "{\"body\":\"답변드립니다\"}");

            // Then
            JsonNode reply = CommentFixtures.list(admins.newBrowser(), postId)
                    .get("items")
                    .get(0)
                    .get("replies")
                    .get(0);
            assertThat(response.getStatus() + " " + reply.get("author")
                    .toString()).isEqualTo("201 {\"kind\":\"ADMIN\",\"name\":\"운영자\"}");
            assertThat(CommentFixtures.auditActions()).contains("comment.admin-reply");
        }
    }

    @Nested
    @DisplayName("editReply 테스트")
    class EditReplyTest {

        private long adminReply(long postId, String ip) {
            long root = pendingComment(postId, ip, "질문입니다");
            moderator().postJson(ADMIN + "/" + root + "/actions", "{\"action\":\"APPROVE\",\"version\":0}");
            AdminBrowser moderator = moderator();
            return idOf(moderator, moderator.postJson(ADMIN + "/" + root + "/reply", "{\"body\":\"답변드립니다\"}"));
        }

        @Test
        @DisplayName("운영자 답글을 고치면 본문이 바뀌고 누가 고쳤는지는 감사 기록에만 남는다")
        void editReply_adminReply_updatesAndAudits() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long reply = adminReply(postId, "203.0.113.150");
            AdminBrowser moderator = moderator();
            long version = moderator.json(moderator.get(ADMIN + "/" + reply))
                    .get("version")
                    .asLong();

            // When
            MockHttpServletResponse response = moderator.putJson(ADMIN + "/" + reply,
                    "{\"body\":\"고친 답변입니다\",\"version\":" + version + "}");

            // Then
            assertThat(response.getStatus() + " " + column(reply, "body")).isEqualTo("200 고친 답변입니다");
            assertThat(CommentFixtures.auditActions()).contains("comment.admin-reply.edit");
        }

        @Test
        @DisplayName("방문자가 쓴 댓글은 관리자가 고칠 수 없다(404)")
        void editReply_guestComment_isNotFound() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser guest = admins.newBrowser()
                    .remoteAddress("203.0.113.151");
            long id = idOf(guest, writeAsGuest(guest, postId, null, "방문자 글"));

            // When
            MockHttpServletResponse response = moderator().putJson(ADMIN + "/" + id,
                    "{\"body\":\"남의 글 바꾸기\",\"version\":0}");

            // Then
            assertThat(response.getStatus() + " " + column(id, "body")).isEqualTo("404 방문자 글");
        }

        @Test
        @DisplayName("처리 중인 신고가 있으면 조회 응답이 고치기 전에 막힘과 신고 번호를 알린다")
        void get_underReport_showsEditBlockedByReport() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long reply = adminReply(postId, "203.0.113.152");
            JsonNode before = moderator().json(moderator().get(ADMIN + "/" + reply));
            admins.newBrowser()
                    .remoteAddress("203.0.113.153")
                    .postJson("/api/public/reports", "{\"targetType\":\"comment\",\"targetId\":" + reply
                            + ",\"reason\":\"SPAM\"}");
            long reportId = superuser().sql("SELECT max(id) FROM kasl.report")
                    .query(Long.class)
                    .single();

            // When
            JsonNode after = moderator().json(moderator().get(ADMIN + "/" + reply));

            // Then
            assertThat(before.get("editBlockedByReport")
                    .asBoolean() + " "
                    + before.get("pendingReportId")
                            .isNull()
                    + " " + after.get("editBlockedByReport")
                            .asBoolean()
                    + " " + after.get("pendingReportId")
                            .asLong())
                    .isEqualTo("false true true " + reportId);
        }
    }

    @Nested
    @DisplayName("settings 테스트")
    class SettingsTest {

        @Test
        @DisplayName("대시보드 \"이번 주\"의 새 댓글은 승인 대기만이 아니라 모든 댓글의 목록으로 잇는다")
        void weeklyCount_comments_linksToAll() {
            // Given
            AdminBrowser browser = moderator();

            // When
            JsonNode counts = browser.json(browser.get("/api/admin/dashboard/weekly-counts"));

            // Then
            assertThat(counts.path("items")
                    .valueStream()
                    .filter(item -> "comments-written".equals(item.path("key")
                            .asString()))
                    .map(item -> item.path("link")
                            .asString()))
                    .containsExactly("comments-all");
        }

        @Test
        @DisplayName("관리자가 게시판의 댓글을 작성할 수 있는 사람을 바꾸면 코드 기본값(끔)을 이기고 감사 기록에 전후 값이 남는다")
        void updateSetting_board_overridesDefaultAndAudits() {
            // Given
            long board = CommentFixtures.board("notice-board");
            long postId = CommentFixtures.post(board, "ko", "PUBLISHED");
            String before = CommentFixtures.list(admins.newBrowser(), postId)
                    .path("policy")
                    .path("audience")
                    .asString();

            // When
            MockHttpServletResponse response = moderator().putJson(SETTINGS, "{\"type\":\"" + TYPE + "\",\"scope\":\""
                    + board + "\",\"audience\":\"BOTH\",\"memberReview\":\"IMMEDIATE\",\"guestReview\":\"APPROVAL\"}");

            // Then
            String after = CommentFixtures.list(admins.newBrowser(), postId)
                    .path("policy")
                    .path("audience")
                    .asString();
            assertThat(before + " " + response.getStatus() + " " + after).isEqualTo("OFF 200 BOTH");
            assertThat(auditDetails("comment.setting.update")).contains("OFF/IMMEDIATE/APPROVAL",
                    "BOTH/IMMEDIATE/APPROVAL");
        }

        @Test
        @DisplayName("금지어를 더하면 정규화해 두고 같은 낱말은 400이다")
        void addBannedWord_normalizesAndRejectsDuplicate() {
            // Given
            AdminBrowser admin = moderator();

            // When
            JsonNode created = admin.json(admin.postJson(SETTINGS + "/banned-words", "{\"word\":\"Ｓｐａｍ 단어\"}"));
            int duplicate = admin.postJson(SETTINGS + "/banned-words", "{\"word\":\"spam단어\"}")
                    .getStatus();

            // Then
            assertThat(created.get("word")
                    .asString() + " " + duplicate).isEqualTo("spam단어 400");
        }

        @Test
        @DisplayName("큐에서 방문자를 막으면 그 방문자의 다음 비회원 댓글은 막은 방문자로 대기하고 막은 목록에 IP 해시는 없다")
        void blockVisitor_fromQueue_holdsNextComments() throws Exception {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long id = pendingComment(postId, "203.0.113.79", "도배 글");
            AdminBrowser admin = moderator();
            admin.postJson(ADMIN + "/" + id + "/block-visitor", "{\"days\":7}");

            // When
            long next = pendingComment(postId, "203.0.113.79", "또 도배");

            // Then
            MockHttpServletResponse blocks = admin.get(SETTINGS + "/blocks");
            assertThat(column(next, "status") + " " + column(next, "flag_reasons")).isEqualTo(
                    "PENDING {blocked-visitor}");
            assertThat(blocks.getContentAsString()).contains("\"until\"")
                    .doesNotContain("ipHash");
        }
    }

    @Nested
    @DisplayName("reviewAlerts 테스트")
    class ReviewAlertsTest {

        @Test
        @DisplayName("승인 대기 댓글이 있으면 점검 알림 comment-pending이 뜬다")
        void reviewAlerts_pending_showsAlert() throws Exception {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");
            pendingComment(postId, "203.0.113.80", "대기");

            // When
            MockHttpServletResponse response = admins.loginAsSuperAdmin()
                    .get("/api/admin/dashboard/review-alerts");

            // Then
            assertThat(response.getContentAsString()).contains("comment-pending");
        }
    }

    @Nested
    @DisplayName("deleteBannedWord 테스트")
    class DeleteBannedWordTest {

        @Test
        @DisplayName("금지어를 지우면 목록에서 사라지고 그 말이 든 댓글이 바로 공개된다")
        void deleteBannedWord_existing_publishesNextComment() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser admin = moderator();
            long wordId = admin.json(admin.postJson(SETTINGS + "/banned-words", "{\"word\":\"시험금지말\"}"))
                    .get("id")
                    .asLong();
            long before = pendingComment(postId, "203.0.113.91", "시험금지말이 든 글");

            // When
            MockHttpServletResponse response = admin.delete(SETTINGS + "/banned-words/" + wordId);

            // Then
            long after = pendingComment(postId, "203.0.113.92", "시험금지말이 다시 든 글");
            assertThat(response.getStatus() + " " + admin.json(admin.get(SETTINGS + "/banned-words"))
                    .size() + " " + column(before, "status") + " " + column(after, "status")).isEqualTo(
                            "204 0 PENDING PUBLISHED");
        }
    }

    @Nested
    @DisplayName("unblock 테스트")
    class UnblockTest {

        @Test
        @DisplayName("막은 방문자를 풀면 목록에서 사라지고 그 방문자의 다음 댓글이 바로 공개된다")
        void unblock_blockedVisitor_publishesNextComment() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long id = pendingComment(postId, "203.0.113.93", "첫 글");
            AdminBrowser admin = moderator();
            admin.postJson(ADMIN + "/" + id + "/block-visitor", "{\"days\":7}");
            long held = pendingComment(postId, "203.0.113.93", "막힌 동안의 글");
            long blockId = admin.json(admin.get(SETTINGS + "/blocks"))
                    .at("/0/id")
                    .asLong();

            // When
            MockHttpServletResponse response = admin.delete(SETTINGS + "/blocks/" + blockId);

            // Then
            long after = pendingComment(postId, "203.0.113.93", "푼 뒤의 글");
            assertThat(response.getStatus() + " " + admin.json(admin.get(SETTINGS + "/blocks"))
                    .size() + " " + column(held, "status") + " " + column(after, "status")).isEqualTo(
                            "204 0 PENDING PUBLISHED");
        }
    }
}
