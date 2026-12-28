package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.MEMBER;
import static dev.isaacwell.kasl.comment.CommentFixtures.MEMBER_PASSWORD;
import static dev.isaacwell.kasl.comment.CommentFixtures.TYPE;
import static dev.isaacwell.kasl.comment.CommentFixtures.activeMember;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.email;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.json;
import static dev.isaacwell.kasl.comment.CommentFixtures.memberId;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.internal.MemberCommentLinks;
import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.member.MemberPurgeInspector;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 회원 댓글: 바로 공개와 내 댓글 표시, 남의 댓글 고치기 404, 탈퇴(남기기·삭제)와 회원 파기 검사, 보호자 동의 필요의 가리기. 알림 메일은 {@link CommentNoticeTest}.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentMemberTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MemberCommentLinks links;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        CommentFixtures.cleanUp(mails, admins);
    }

    private static String memberBody(long postId, @Nullable Long parentId, String body) {
        return "{\"type\":\"" + TYPE + "\",\"id\":" + postId + ",\"parentId\":" + parentId + ",\"body\":" + json(body)
                + "}";
    }

    private static long write(AdminBrowser member, long postId, @Nullable Long parentId, String body) {
        MockHttpServletResponse response = CommentFixtures.postComment(member, memberBody(postId, parentId, body));
        assertThat(response.getStatus()).as("회원 작성의 상태 코드")
                .isEqualTo(201);
        return idOf(member, response);
    }

    @Nested
    @DisplayName("댓글을 가리키는 링크의 목록 테스트")
    class LinkedCommentTest {

        @Test
        @DisplayName("번호를 주면 그 댓글이 있는 쪽을 준다: 답글은 원 댓글의 쪽, 지워진 댓글은 있던 자리의 쪽이다")
        void list_withComment_returnsItsPage() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "APPROVAL");
            AdminBrowser member = activeMember(admins, mails, email("linked"), "글쓴이");
            long first = write(member, postId, null, "첫 댓글");
            insertRoots(first, CommentFeature.PAGE_SIZE);
            long last = CommentFixtures.superuser()
                    .sql("SELECT max(id) FROM kasl.comment")
                    .query(Long.class)
                    .single();
            long reply = write(member, postId, last, "둘째 쪽 댓글의 답글");
            String list = MEMBER + "?type=" + TYPE + "&id=" + postId;

            // When
            int byRoot = page(member, list + "&comment=" + last);
            int byReply = page(member, list + "&comment=" + reply);
            int byReplyOnPublic = page(admins.newBrowser(), CommentFixtures.PUBLIC + "?type=" + TYPE + "&id=" + postId
                    + "&comment=" + reply);
            int firstPage = page(member, list + "&page=2&comment=" + first);
            member.delete(MEMBER + "/" + reply);
            int deleted = page(member, list + "&comment=" + reply);

            // Then
            assertThat(List.of(byRoot, byReply, byReplyOnPublic, firstPage, deleted)).containsExactly(2, 2, 2, 1, 2);
        }

        @Test
        @DisplayName("다른 글의 댓글이거나 없는 번호면 쪽 번호 그대로다")
        void list_withUnknownComment_keepsPage() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "APPROVAL");
            long otherPost = CommentFixtures.post(CommentFixtures.boardOf(postId), "ko", "PUBLISHED");
            AdminBrowser member = activeMember(admins, mails, email("linked-other"), "글쓴이");
            insertRoots(write(member, postId, null, "첫 댓글"), CommentFeature.PAGE_SIZE);
            long other = write(member, otherPost, null, "다른 글의 댓글");
            String list = MEMBER + "?type=" + TYPE + "&id=" + postId + "&page=2&comment=";

            // When
            int byOther = page(member, list + other);
            int byMissing = page(member, list + 999_999_999);

            // Then
            assertThat(List.of(byOther, byMissing)).containsExactly(2, 2);
        }

        private static int page(AdminBrowser browser, String url) {
            return browser.json(browser.get(url))
                    .get("page")
                    .asInt();
        }

        /** 그 댓글과 같은 글에 같은 모양의 원 댓글을 더한다. */
        private static void insertRoots(long like, int count) {
            CommentFixtures.superuser()
                    .sql("""
                            INSERT INTO kasl.comment (thread_id, depth, author_kind, body, status, created_at, status_changed_at)
                            SELECT c.thread_id, 0, c.author_kind, '댓글 ' || n, c.status, c.created_at, c.created_at
                              FROM kasl.comment c, generate_series(1, :count) n WHERE c.id = :id
                            """)
                    .param("id", like)
                    .param("count", count)
                    .update();
        }
    }

    @Nested
    @DisplayName("createMember 테스트")
    class CreateMemberTest {

        @Test
        @DisplayName("회원 댓글은 바로 공개되고, 회원 API의 목록은 내 댓글을 표시하고 공개 API는 하지 않는다")
        void createMember_immediate_isPublishedAndMarkedMine() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "APPROVAL");
            AdminBrowser member = activeMember(admins, mails, email("mine"), "글쓴이");

            // When
            write(member, postId, null, "회원 댓글");

            // Then
            JsonNode mine = member.json(member.get(MEMBER + "?type=" + TYPE + "&id=" + postId))
                    .get("items")
                    .get(0);
            JsonNode anonymous = CommentFixtures.list(admins.newBrowser(), postId)
                    .get("items")
                    .get(0);
            assertThat(mine.get("author")
                    .toString() + " "
                    + mine.get("mine")
                            .asBoolean()
                    + " " + anonymous.get("mine")
                            .isNull())
                    .isEqualTo("{\"kind\":\"MEMBER\",\"name\":\"글쓴이\"} true true");
        }

        @Test
        @DisplayName("쓰는 사이 다른 회원이 로그인하면 등록하지 않고 409 writer-changed다. 쓴 회원의 id가 없으면 400이고, 목록은 받은 회원의 id를 회원 API에서만 준다")
        void createMember_writerChanged_isConflictAndNotSaved() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "APPROVAL");
            activeMember(admins, mails, email("writer-first"), "먼저");
            AdminBrowser second = activeMember(admins, mails, email("writer-second"), "나중");
            long first = memberId(email("writer-first"));
            String body = memberBody(postId, null, "먼저 로그인한 회원의 글");
            String open = body.substring(0, body.length() - 1);

            // When
            MockHttpServletResponse changed = second.postJson(MEMBER, open + ",\"writerId\":" + first + "}");
            int without = second.postJson(MEMBER, body)
                    .getStatus();

            // Then
            JsonNode list = second.json(second.get(MEMBER + "?type=" + TYPE + "&id=" + postId));
            JsonNode anonymous = CommentFixtures.list(admins.newBrowser(), postId);
            assertThat(changed.getStatus() + " " + second.json(changed)
                    .get("code")
                    .asString() + " " + without + " "
                    + list.get("total")
                            .asInt()
                    + " " + anonymous.get("viewerId")
                            .isNull())
                    .isEqualTo("409 writer-changed 400 0 true");
            assertThat(list.get("viewerId")
                    .asLong()).isEqualTo(memberId(email("writer-second")));
        }

        @Test
        @DisplayName("두 탭에서 연 자기 댓글을 차례로 고치면 나중 저장은 409이고 먼저 저장한 내용이 남는다. 버전이 없어도 409다")
        void editMember_staleVersion_isConflictAndKeepsFirstSave() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            AdminBrowser owner = activeMember(admins, mails, email("two-tabs"), "두탭");
            AdminBrowser other = activeMember(admins, mails, email("two-tabs-other"), "남");
            long id = write(owner, postId, null, "처음 글");
            String list = MEMBER + "?type=" + TYPE + "&id=" + postId;
            String version = owner.json(owner.get(list))
                    .get("items")
                    .get(0)
                    .get("version")
                    .toString();
            String othersVersion = other.json(other.get(list))
                    .get("items")
                    .get(0)
                    .get("version")
                    .toString();
            int first = owner.putJson(MEMBER + "/" + id, "{\"body\":\"첫 탭\",\"version\":" + version + "}")
                    .getStatus();

            // When
            MockHttpServletResponse second = owner.putJson(MEMBER + "/" + id, "{\"body\":\"둘째 탭\",\"version\":"
                    + version + "}");
            int without = owner.putJson(MEMBER + "/" + id, "{\"body\":\"버전 없음\"}")
                    .getStatus();

            // Then
            assertThat(othersVersion + " " + first + " " + second.getStatus() + " " + owner.json(second)
                    .get("code")
                    .asString() + " " + without + " " + column(id, "body")).isEqualTo(
                            "null 200 409 conflict 409 첫 탭");
        }

        @Test
        @DisplayName("다른 회원의 댓글을 고치거나 지우면 404다")
        void editMember_othersComment_isNotFound() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            AdminBrowser owner = activeMember(admins, mails, email("owner"), "주인");
            AdminBrowser other = activeMember(admins, mails, email("other"), "남");
            long id = write(owner, postId, null, "내 글");

            // When
            int edit = other
                    .putJson(MEMBER + "/" + id, "{\"body\":\"남이 고침\",\"version\":" + column(id, "body_version") + "}")
                    .getStatus();
            int delete = other.delete(MEMBER + "/" + id)
                    .getStatus();

            // Then
            assertThat(edit + " " + delete + " " + column(id, "body")).isEqualTo("404 404 내 글");
        }

        @Test
        @DisplayName("회원이 답글이 달린 자기 댓글을 고쳐 승인 대기가 되면 본문은 본인에게만 보이고 다른 회원·공개 목록에는 자리만 남는다")
        void editMember_pendingRootWithReplies_bodyOnlyForAuthor() {
            // Given
            long postId = openPost("MEMBERS", "APPROVAL", "APPROVAL");
            AdminBrowser owner = activeMember(admins, mails, email("draft-owner"), "주인");
            AdminBrowser other = activeMember(admins, mails, email("draft-other"), "남");
            long root = write(owner, postId, null, "처음 글");
            CommentFixtures.superuser()
                    .sql("UPDATE kasl.comment SET status = 'PUBLISHED', flag_reasons = NULL")
                    .update();
            write(other, postId, root, "답글");
            CommentFixtures.superuser()
                    .sql("UPDATE kasl.comment SET status = 'PUBLISHED', flag_reasons = NULL")
                    .update();
            owner.putJson(MEMBER + "/" + root, "{\"body\":\"고친 글\",\"version\":" + column(root, "body_version") + "}");

            // When
            JsonNode mine = owner.json(owner.get(MEMBER + "?type=" + TYPE + "&id=" + postId))
                    .get("items")
                    .get(0);
            JsonNode others = other.json(other.get(MEMBER + "?type=" + TYPE + "&id=" + postId))
                    .get("items")
                    .get(0);
            JsonNode anonymous = CommentFixtures.list(admins.newBrowser(), postId)
                    .get("items")
                    .get(0);

            // Then
            assertThat(column(root, "status") + " " + mine.get("body")
                    .asString() + " "
                    + others.get("body")
                            .isNull()
                    + " " + others.get("author")
                            .get("name")
                            .isNull()
                    + " " + anonymous.get("body")
                            .isNull()
                    + " " + anonymous.get("state")
                            .asString())
                    .isEqualTo("PENDING 고친 글 true true true PENDING");
        }
    }

    @Nested
    @DisplayName("detach 테스트")
    class DetachTest {

        @Test
        @DisplayName("탈퇴하며 남기기를 고르면 댓글은 남고 작성자가 탈퇴한 회원(이름 없음)이 되며 회원을 가리키는 행이 남지 않는다")
        void detach_keep_leavesCommentWithoutAuthor() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            String address = email("keep");
            AdminBrowser member = activeMember(admins, mails, address, "떠남");
            long memberId = memberId(address);
            write(member, postId, null, "남는 댓글");

            // When
            member.postJson("/api/member/me/withdrawal", "{\"currentPassword\":" + json(MEMBER_PASSWORD)
                    + ",\"contentChoice\":\"KEEP\"}");

            // Then
            JsonNode item = CommentFixtures.list(admins.newBrowser(), postId)
                    .get("items")
                    .get(0);
            MemberPurgeInspector inspector = new MemberPurgeInspector(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());
            assertThat(item.get("body")
                    .asString() + " "
                    + item.get("author")
                            .get("name")
                            .isNull())
                    .isEqualTo("남는 댓글 true");
            assertThat(inspector.remainingRows(memberId)).isEmpty();
        }

        @Test
        @DisplayName("탈퇴하며 삭제를 고른 회원의 댓글은 야간 정리 전에도 신고받지 않는다: 지울 내용을 신고가 붙잡지 않는다")
        void report_detachedComment_isRejectedAndPurged() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            AdminBrowser member = activeMember(admins, mails, email("report-detached"), "떠난 이");
            long id = write(member, postId, null, "떠나며 지운 댓글");
            member.postJson("/api/member/me/withdrawal", "{\"currentPassword\":" + json(MEMBER_PASSWORD)
                    + ",\"contentChoice\":\"DELETE\"}");

            // When
            MockHttpServletResponse response = report(id, "\"SPAM\",\"illegalKinds\":null");
            links.purgeDetached();

            // Then
            assertThat(response.getStatus() + " " + column(id, "body")).isEqualTo("400 null");
        }

        @Test
        @DisplayName("보호자 동의를 기다리느라 가린 댓글의 불법촬영물 신고는 받아 막고, 동의한 뒤에도 막힌 채다")
        void report_authorHiddenComment_staysBlockedAfterConsent() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            String address = email("report-hidden");
            AdminBrowser member = activeMember(admins, mails, address, "가린 이");
            long id = write(member, postId, null, "다시 보일 댓글");
            links.hideAuthorContent(memberId(address));

            // When
            MockHttpServletResponse response = report(id,
                    "\"ILLEGAL_FILMING\",\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]");
            links.showAuthorContent(memberId(address));

            // Then
            assertThat(response.getStatus() + " " + CommentFixtures.list(admins.newBrowser(), postId)
                    .get("items")
                    .get(0)
                    .get("state")
                    .asString()).isEqualTo("201 BLOCKED");
        }

        private MockHttpServletResponse report(long commentId, String reason) {
            return admins.newBrowser()
                    .remoteAddress("203.0.113.98")
                    .postJson("/api/public/reports", "{\"targetType\":\"comment\",\"targetId\":" + commentId
                            + ",\"reason\":" + reason + "}");
        }

        @Test
        @DisplayName("탈퇴하며 삭제를 고르면 바로 공개에서 빠지고 야간 정리가 내용을 비운다")
        void detach_delete_hidesNowAndPurgesLater() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            AdminBrowser member = activeMember(admins, mails, email("erase"), "지움");
            long id = write(member, postId, null, "지울 댓글");

            // When
            member.postJson("/api/member/me/withdrawal", "{\"currentPassword\":" + json(MEMBER_PASSWORD)
                    + ",\"contentChoice\":\"DELETE\"}");
            int before = CommentFixtures.list(admins.newBrowser(), postId)
                    .get("items")
                    .size();
            links.purgeDetached();

            // Then
            assertThat(before + " " + column(id, "status") + " " + column(id, "body")).isEqualTo("0 DELETED null");
        }

        @Test
        @DisplayName("보호자 동의 필요로 가리면 공개에서 빠지고 되돌리면 다시 보인다")
        void hideAuthorContent_thenShow_togglesVisibility() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            String address = email("guardian");
            AdminBrowser member = activeMember(admins, mails, address, "보호");
            write(member, postId, null, "가릴 댓글");
            long memberId = memberId(address);

            // When
            links.hideAuthorContent(memberId);
            int hidden = CommentFixtures.list(admins.newBrowser(), postId)
                    .get("total")
                    .asInt();
            links.showAuthorContent(memberId);

            // Then
            assertThat(hidden + " " + CommentFixtures.list(admins.newBrowser(), postId)
                    .get("total")
                    .asInt()).isEqualTo("0 1");
        }
    }
}
