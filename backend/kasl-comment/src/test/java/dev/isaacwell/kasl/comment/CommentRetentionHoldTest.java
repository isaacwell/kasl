package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.PASSWORD;
import static dev.isaacwell.kasl.comment.CommentFixtures.PUBLIC;
import static dev.isaacwell.kasl.comment.CommentFixtures.TYPE;
import static dev.isaacwell.kasl.comment.CommentFixtures.activeMember;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.email;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.json;
import static dev.isaacwell.kasl.comment.CommentFixtures.memberId;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.superuser;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeAsGuest;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.internal.CommentLifecycle;
import dev.isaacwell.kasl.comment.internal.MemberCommentLinks;
import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.publishing.ContentPurgeCause;
import dev.isaacwell.kasl.retention.RetentionHold;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.test.RetentionHoldRequests;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.trash.TrashOperations;
import java.sql.Timestamp;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 댓글의 자동 삭제 보류 (코어 {@code RetentionHolds}): 보류가 걸린 댓글은 작성자 IP 해시의 기한 정리가 건너뛴다. 댓글의 보류는 원글을 붙잡지 않아, 원글이 영구 삭제되면 보류가 걸린
 * 댓글만 잠긴 채 남는다. 회원에 건 보류는 그 회원이 쓴 댓글을 함께 붙잡는다. 해제하면 다음 실행이 지운다. 근거가 "기타"인 보류는 본인의 삭제를 막지 않는다. 근거가 영장·법원 명령이나 법령상 보존 의무인
 * 보류는 걸 때 사본을 뜨고, 그 뒤의 본인 수정·삭제·탈퇴는 평소대로 처리된다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentRetentionHoldTest {

    private static final String HOLDS = "/api/admin/retention-holds";

    private static final String MEMBER = "/api/member/comments";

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
    private RetentionHoldOperations holds;

    @Autowired
    private MemberCommentLinks links;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        CommentFixtures.cleanUp(mails, admins);
    }

    private AdminBrowser guest(String ip) {
        return admins.newBrowser()
                .remoteAddress(ip);
    }

    /** 최고관리자가 재인증 뒤 API로 보류를 건다. 보류의 id를 돌려준다. */
    private long createHold(String type, long targetId) {
        return createHold(type, targetId, "OTHER");
    }

    private long createHold(String type, long targetId, String basis) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        MockHttpServletResponse response = admin.postJson(HOLDS, "{\"targetType\":\"" + type + "\",\"targetId\":"
                + targetId
                + ",\"basis\":\"" + basis
                + "\",\"reason\":\"보전 요청 공문에 따른 보류\",\"reference\":\"시험-2026-0199\",\"expiresOn\":\""
                + KstTime.today(clock)
                        .plusDays(90)
                + "\"" + RetentionHoldRequests.requiredFields(basis) + "}");
        assertThat(response.getStatus()).as("보류 등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("id")
                .asLong();
    }

    private void release(long holdId) {
        RetentionHold hold = holds.list(false, 0, 10)
                .stream()
                .filter(each -> each.id() == holdId)
                .findFirst()
                .orElseThrow();
        holds.release(holdId, "요청 기관의 종결 통보", hold.version());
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

    private static long writeAsMember(AdminBrowser member, long postId, String body) {
        return idOf(member, CommentFixtures.postComment(member, "{\"type\":\"" + TYPE + "\",\"id\":" + postId
                + ",\"parentId\":null,\"body\":" + json(body) + "}"));
    }

    /** 다른 방문자가 그 댓글을 신고한다. 신고의 id를 돌려준다. */
    private long report(long commentId, String ip) {
        MockHttpServletResponse response = guest(ip).postJson("/api/public/reports",
                "{\"targetType\":\"comment\",\"targetId\":" + commentId
                        + ",\"reason\":\"ABUSE\",\"illegalKinds\":null}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        return superuser().sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    /** 신고 담당 관리자가 신고를 "조치하지 않음"으로 끝낸다. 상태 코드를 돌려준다. */
    private int dismiss(long reportId) {
        AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
        long version = admin.json(admin.get("/api/admin/reports/" + reportId))
                .get("version")
                .asLong();
        return admin.postJson("/api/admin/reports/" + reportId + "/handle",
                "{\"action\":\"DISMISS\",\"note\":\"시험 처리\",\"version\":" + version + "}")
                .getStatus();
    }

    /** 비회원이 비밀번호로 자기 댓글을 지운다. 상태 코드를 돌려준다. */
    private static int deleteAsGuest(AdminBrowser writer, long id) {
        return writer.postJson(PUBLIC + "/" + id + "/delete", "{\"password\":" + json(PASSWORD) + "}")
                .getStatus();
    }

    /** 댓글 담당 관리자(삭제 권한 포함). */
    private AdminBrowser moderator() {
        return admins.loginWith("comments:VIEW", "comments:UPDATE", "comments:DELETE", "board:VIEW",
                "board:UPDATE");
    }

    /** 관리자 화면의 그 댓글의 {@code purgeCheck}. */
    private static String purgeCheck(AdminBrowser admin, long commentId) {
        return admin.json(admin.get(CommentFixtures.ADMIN + "/" + commentId))
                .get("purgeCheck")
                .asString();
    }

    /** 그 댓글의 파기 기록이 보는 감사 기록: 잠가 둔 내용의 파기, 까닭과 마무리한 쪽. */
    private static String destructionAudit(long commentId) {
        return superuser().sql("""
                SELECT coalesce(string_agg(action || ' ' || coalesce(detail ->> 'reason', '')
                                           || coalesce(' ' || (detail ->> 'via'), ''), ', ' ORDER BY id), '')
                  FROM kasl_audit.audit_log
                 WHERE action = 'comment.held-purge'
                   AND target_type = 'comment' AND target_id = :id
                """)
                .param("id", String.valueOf(commentId))
                .query(String.class)
                .single();
    }

    /** 그 보류가 뜬 댓글 사본의 본문. 사본이 없으면 빈 글자다. */
    private static String snapshotBodies(long holdId) {
        return superuser()
                .sql("""
                        SELECT coalesce(string_agg(f ->> 'value', ', ' ORDER BY s.id), '')
                          FROM kasl_retained.hold_snapshot s, jsonb_array_elements(s.fields) f
                         WHERE s.hold_id = :hold AND s.target_type = 'comment' AND f ->> 'labelKey' = 'kasl.comment.retained.body'
                        """)
                .param("hold", holdId)
                .query(String.class)
                .single();
    }

    /** 근거가 "기타"인 보류에 남긴 관리자 삭제의 까닭 기록 수. */
    private static long adminDeleteAudits() {
        return superuser().sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'retention.hold.admin-delete'")
                .query(Long.class)
                .single();
    }

    /** 관리자가 댓글을 지운다. 까닭은 근거가 "기타"인 보류가 덮을 때 적는 것이다. 상태 코드를 돌려준다. */
    private static int adminDelete(AdminBrowser admin, long commentId, String holdReason) {
        long version = admin.json(admin.get(CommentFixtures.ADMIN + "/" + commentId))
                .get("version")
                .asLong();
        String reason = holdReason.isEmpty() ? "" : ",\"holdReason\":" + json(holdReason);
        return admin.postJson(CommentFixtures.ADMIN + "/" + commentId + "/actions", "{\"action\":\"DELETE\","
                + "\"reason\":\"OTHER\",\"version\":" + version + reason + "}")
                .getStatus();
    }

    @Nested
    @DisplayName("act 테스트")
    class ActTest {

        @Test
        @DisplayName("영장 근거의 보류가 직접 걸린 댓글도 관리자가 까닭 없이 지우고, 보류를 걸 때 뜬 사본에 본문이 남는다")
        void act_deleteUnderDirectCourtOrderHold_deletesAndKeepsSnapshot() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long comment = idOf(guest("203.0.113.191"), writeAsGuest(guest("203.0.113.191"), postId, null,
                    "보전할 댓글"));
            long holdId = createHold("comment", comment, "COURT_ORDER");
            AdminBrowser admin = moderator();
            String check = purgeCheck(admin, comment);

            // When
            int status = adminDelete(admin, comment, "");

            // Then
            assertThat(check + " " + status + " " + column(comment, "status") + " " + adminDeleteAudits() + " / "
                    + snapshotBodies(holdId)).isEqualTo("FREE 200 DELETED 0 / 보전할 댓글");
        }

        @Test
        @DisplayName("법령상 보존 의무의 보류가 쓴 회원에 걸려 그 기간에 쓴 댓글도 관리자가 까닭 없이 지우고, 회원 보류를 걸 때 함께 뜬 사본에 본문이 남는다")
        void act_deleteUnderMemberStatutoryHold_deletesAndKeepsSnapshot() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "IMMEDIATE");
            String address = email("held-writer");
            AdminBrowser member = activeMember(admins, mails, address, "보류된 회원");
            long comment = writeAsMember(member, postId, "회원 보류가 덮는 댓글");
            long holdId = createHold("member", memberId(address), "STATUTORY");
            AdminBrowser admin = moderator();
            String check = purgeCheck(admin, comment);

            // When
            int status = adminDelete(admin, comment, "");

            // Then
            assertThat(check + " " + status + " " + column(comment, "status") + " " + adminDeleteAudits() + " / "
                    + snapshotBodies(holdId)).isEqualTo("FREE 200 DELETED 0 / 회원 보류가 덮는 댓글");
        }

        @Test
        @DisplayName("기타 근거의 보류가 쓴 회원에 걸려 있으면 까닭이 없을 때 400이고, 까닭을 적으면 지우고 보류의 감사 로그에 남긴다")
        void act_deleteUnderMemberOtherHold_requiresReason() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "IMMEDIATE");
            String address = email("other-writer");
            AdminBrowser member = activeMember(admins, mails, address, "분쟁 회원");
            long comment = writeAsMember(member, postId, "기타 보류가 덮는 댓글");
            createHold("member", memberId(address), "OTHER");
            AdminBrowser admin = moderator();
            String check = purgeCheck(admin, comment);

            // When
            int withoutReason = adminDelete(admin, comment, "");
            int withReason = adminDelete(admin, comment, "분쟁이 끝남");

            // Then
            assertThat(check + " " + withoutReason + " " + withReason + " " + column(comment, "status") + " "
                    + superuser().sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                            .param("action", "retention.hold.admin-delete")
                            .query(Long.class)
                            .single())
                    .isEqualTo("REASON_REQUIRED 400 200 DELETED 1");
        }

        @Test
        @DisplayName("쓴 회원의 보류를 해제하면 그 댓글은 까닭 없이 지울 수 있다")
        void act_deleteAfterMemberHoldReleased_isFree() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "IMMEDIATE");
            String address = email("released-writer");
            AdminBrowser member = activeMember(admins, mails, address, "풀린 회원");
            long comment = writeAsMember(member, postId, "보류가 풀린 댓글");
            long holdId = createHold("member", memberId(address), "COURT_ORDER");
            release(holdId);
            AdminBrowser admin = moderator();
            String check = purgeCheck(admin, comment);

            // When
            int status = adminDelete(admin, comment, "");

            // Then
            assertThat(check + " " + status + " " + column(comment, "status")).isEqualTo("FREE 200 DELETED");
        }
    }

    @Nested
    @DisplayName("purgeHourly 테스트")
    class PurgeHourlyTest {

        @Test
        @DisplayName("보류가 걸린 댓글의 작성자 IP 해시는 보관 기한이 지나도 비우지 않고 해제하면 다음 실행이 비운다")
        void purgeHourly_commentUnderHold_keepsIpHashUntilReleased() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.181");
            long held = idOf(writer, writeAsGuest(writer, postId, null, "보전할 댓글"));
            long plain = idOf(writer, writeAsGuest(writer, postId, null, "그냥 댓글"));
            long holdId = createHold("comment", held);
            clock.advance(Duration.ofDays(8));

            // When
            lifecycle.purgeHourly();
            String whileHeld = column(held, "ip_hash IS NOT NULL") + " " + column(plain, "ip_hash IS NOT NULL");
            release(holdId);
            lifecycle.purgeHourly();

            // Then
            assertThat(whileHeld + " " + column(held, "ip_hash IS NOT NULL")).isEqualTo("true false false");
        }

        @Test
        @DisplayName("회원에 건 보류는 그 회원이 쓴 댓글의 IP 해시도 함께 붙잡는다")
        void purgeHourly_memberUnderHold_keepsIpHashOfTheirComments() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            String address = email("held-writer");
            AdminBrowser member = activeMember(admins, mails, address, "보류된 회원");
            MockHttpServletResponse written = CommentFixtures.postComment(member,
                    "{\"type\":\"" + TYPE + "\",\"id\":" + postId
                            + ",\"parentId\":null,\"body\":" + json("회원이 쓴 댓글") + "}");
            long mine = idOf(member, written);
            AdminBrowser writer = guest("203.0.113.182");
            long other = idOf(writer, writeAsGuest(writer, postId, null, "다른 사람의 댓글"));
            createHold("member", memberId(address));
            clock.advance(Duration.ofDays(8));

            // When
            lifecycle.purgeHourly();

            // Then
            assertThat(column(mine, "ip_hash IS NOT NULL") + " " + column(other, "ip_hash IS NOT NULL")).isEqualTo(
                    "true false");
        }
    }

    @Nested
    @DisplayName("purgeExpired 테스트")
    class PurgeExpiredTest {

        @Test
        @DisplayName("댓글의 보류는 원글을 붙잡지 않는다: 원글은 보관 기간이 지나면 지워지고 보류가 걸린 댓글만 원글의 종류·번호·주소·지운 시각과 함께 남는다")
        void purgeExpired_postWithCommentUnderHold_purgesPostAndKeepsCommentWithTrace() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.183");
            long comment = idOf(writer, writeAsGuest(writer, postId, null, "보전할 댓글"));
            createHold("comment", comment);
            trashPost(postId);
            clock.advance(trash.retention()
                    .plus(Duration.ofDays(1)));

            // When
            trash.purgeExpired();

            // Then
            String trace = superuser()
                    .sql("SELECT owner_type || ' ' || owner_id || ' ' || (owner_path IS NOT NULL) || ' '"
                            + " || (owner_purged_at IS NOT NULL) FROM kasl.comment_thread t JOIN kasl.comment c ON c.thread_id = t.id"
                            + " WHERE c.id = :id")
                    .param("id", comment)
                    .query(String.class)
                    .single();
            assertThat(postExists(postId) + " " + column(comment, "body") + " " + trace).isEqualTo("false 보전할 댓글 "
                    + TYPE + " " + postId + " true true");
        }

        @Test
        @DisplayName("원글의 영구 삭제 때 보류 때문에 남긴 댓글은 보류를 해제하면 매시 정리가 비우고 남겨 둔 내용의 파기로 적는다")
        void purgeHourly_commentKeptByHoldAfterPostPurge_recordsDestructionWhenReleased() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.184");
            long comment = idOf(writer, writeAsGuest(writer, postId, null, "보전할 댓글"));
            long holdId = createHold("comment", comment);
            trashPost(postId);
            clock.advance(trash.retention()
                    .plus(Duration.ofDays(1)));
            trash.purgeExpired();

            // When
            lifecycle.purgeHourly();
            String whileHeld = column(comment, "body") + " " + destructionAudit(comment);
            release(holdId);
            lifecycle.purgeHourly();
            lifecycle.purgeHourly();

            // Then
            assertThat(whileHeld + " / " + column(comment, "body") + " " + destructionAudit(comment)).isEqualTo(
                    "보전할 댓글  / null comment.held-purge hold-ended");
        }

        @Test
        @DisplayName("보류 때문에 남긴 댓글에 신고가 걸려 끝난 보류의 기록이 먼저 지워져도, 신고가 끝나면 내용이 비워진다")
        void purgeHourly_holdRecordPurgedWhileReported_clearsAfterReport() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.186");
            long comment = idOf(writer, writeAsGuest(writer, postId, null, "보전할 댓글"));
            long reportId = report(comment, "203.0.113.187");
            long holdId = createHold("comment", comment);
            trashPost(postId);
            trash.purge(TYPE, postId);
            release(holdId);
            clock.advance(Duration.ofDays(8));
            lifecycle.purgeHourly();
            holds.purgeEnded();
            String whileReported = column(comment, "body") + " " + holds.find(holdId)
                    .isPresent();

            // When
            dismiss(reportId);
            lifecycle.purgeHourly();

            // Then
            assertThat(whileReported + " / " + column(comment, "body")).isEqualTo("보전할 댓글 false / null");
        }
    }

    @Nested
    @DisplayName("edit 테스트")
    class EditTest {

        @Test
        @DisplayName("영장 근거의 회원 보류가 덮는 댓글도 회원 본인이 평소대로 고치고, 사본은 보류를 걸 때의 본문 그대로다")
        void edit_memberUnderCourtOrderMemberHold_editsAndSnapshotKeepsOriginal() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "IMMEDIATE");
            String address = email("editing-writer");
            AdminBrowser member = activeMember(admins, mails, address, "고치는 회원");
            long comment = writeAsMember(member, postId, "보류 때의 본문");
            long holdId = createHold("member", memberId(address), "COURT_ORDER");

            // When
            int status = member
                    .putJson(MEMBER + "/" + comment,
                            "{\"body\":" + json("보류 뒤에 고친 본문") + ",\"version\":" + column(comment, "body_version")
                                    + "}")
                    .getStatus();

            // Then
            assertThat(status + " " + column(comment, "body") + " " + column(comment, "edited_at IS NOT NULL") + " / "
                    + snapshotBodies(holdId)).isEqualTo("200 보류 뒤에 고친 본문 true / 보류 때의 본문");
        }

        @Test
        @DisplayName("영장 근거의 보류가 직접 걸린 비회원 댓글도 비밀번호로 평소대로 고치고, 사본은 보류를 걸 때의 본문 그대로다")
        void edit_guestUnderDirectCourtOrderHold_editsAndSnapshotKeepsOriginal() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.195");
            long comment = idOf(writer, writeAsGuest(writer, postId, null, "보류 때의 비회원 본문"));
            long holdId = createHold("comment", comment, "COURT_ORDER");

            // When
            int status = writer.postJson(PUBLIC + "/" + comment + "/edit", "{\"password\":" + json(PASSWORD)
                    + ",\"body\":" + json("보류 뒤에 고친 비회원 본문") + ",\"version\":" + column(comment, "body_version") + "}")
                    .getStatus();

            // Then
            assertThat(status + " " + column(comment, "body") + " / " + snapshotBodies(holdId)).isEqualTo(
                    "200 보류 뒤에 고친 비회원 본문 / 보류 때의 비회원 본문");
        }

        @Test
        @DisplayName("법령상 보존 의무의 보류가 걸린 운영자 답글도 관리자가 평소대로 고치고, 사본은 보류를 걸 때의 본문 그대로다")
        void edit_operatorReplyUnderStatutoryHold_editsAndSnapshotKeepsOriginal() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.196");
            long root = idOf(writer, writeAsGuest(writer, postId, null, "질문입니다"));
            AdminBrowser admin = moderator();
            long reply = idOf(admin, admin.postJson(CommentFixtures.ADMIN + "/" + root + "/reply",
                    "{\"body\":" + json("보류 때의 운영자 답변") + "}"));
            long holdId = createHold("comment", reply, "STATUTORY");
            long version = admin.json(admin.get(CommentFixtures.ADMIN + "/" + reply))
                    .get("version")
                    .asLong();

            // When
            int status = admin.putJson(CommentFixtures.ADMIN + "/" + reply, "{\"body\":" + json("보류 뒤에 고친 운영자 답변")
                    + ",\"version\":" + version + "}")
                    .getStatus();

            // Then
            assertThat(status + " " + column(reply, "body") + " / " + snapshotBodies(holdId)).isEqualTo(
                    "200 보류 뒤에 고친 운영자 답변 / 보류 때의 운영자 답변");
        }
    }

    @Nested
    @DisplayName("softDelete 테스트")
    class SoftDeleteTest {

        @Test
        @DisplayName("영장 근거의 회원 보류가 덮는 댓글도 본인이 지우면 바로 내용을 비우고(미루지 않는다), 보류를 걸 때 뜬 사본에 본문이 남는다")
        void softDelete_courtOrderMemberHold_deletesNowAndKeepsSnapshot() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "IMMEDIATE");
            String address = email("deleting-writer");
            AdminBrowser member = activeMember(admins, mails, address, "보류된 글쓴이");
            long kept = writeAsMember(member, postId, "지우지 않는 댓글");
            long deleted = writeAsMember(member, postId, "본인이 지울 댓글");
            long holdId = createHold("member", memberId(address), "COURT_ORDER");

            // When
            int status = member.delete(MEMBER + "/" + deleted)
                    .getStatus();

            // Then
            assertThat(status + " " + column(deleted, "status") + " " + column(deleted, "body") + " " + column(deleted,
                    "delete_held_at") + " " + column(kept, "body") + " / " + snapshotBodies(holdId)).isEqualTo(
                            "204 DELETED null null 지우지 않는 댓글 / 지우지 않는 댓글, 본인이 지울 댓글");
        }

        @Test
        @DisplayName("신고와 영장 보류가 함께 걸린 댓글을 본인이 지우면 신고 때문에만 잠가 두고, 신고가 끝나면 비우며 사본은 남는다")
        void softDelete_pendingReportAndCourtOrderHold_locksForReportOnly() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "IMMEDIATE");
            String address = email("reported-writer");
            AdminBrowser member = activeMember(admins, mails, address, "신고된 글쓴이");
            long plain = writeAsMember(member, postId, "보류만 걸린 댓글");
            long reported = writeAsMember(member, postId, "신고와 보류가 함께 걸린 댓글");
            long reportId = report(reported, "203.0.113.71");
            long holdId = createHold("member", memberId(address), "COURT_ORDER");
            member.delete(MEMBER + "/" + plain);
            member.delete(MEMBER + "/" + reported);
            String whileReported = column(plain, "body") + " " + column(reported, "body");

            // When
            int dismissed = dismiss(reportId);

            // Then
            assertThat(whileReported + " / " + dismissed + " " + column(reported, "body") + " " + column(reported,
                    "delete_held_at") + " " + destructionAudit(reported) + " / " + snapshotBodies(holdId)).isEqualTo(
                            "null 신고와 보류가 함께 걸린 댓글 / 200 null null comment.held-purge hold-released / "
                                    + "보류만 걸린 댓글, 신고와 보류가 함께 걸린 댓글");
        }

        @Test
        @DisplayName("신고 때문에 잠가 둔 댓글에 영장 보류를 걸면 잠긴 내용까지 사본으로 뜨고, 신고가 끝나 비워도 사본은 남는다")
        void register_onReportLockedComment_capturesLockedContent() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.197");
            long comment = idOf(writer, writeAsGuest(writer, postId, null, "잠긴 뒤 보류된 댓글"));
            long reportId = report(comment, "203.0.113.198");
            int deleted = deleteAsGuest(writer, comment);

            // When
            long holdId = createHold("comment", comment, "COURT_ORDER");
            int dismissed = dismiss(reportId);

            // Then
            assertThat(deleted + " " + dismissed + " " + column(comment, "body") + " / " + snapshotBodies(holdId))
                    .isEqualTo("204 200 null / 잠긴 뒤 보류된 댓글");
        }

        @Test
        @DisplayName("기타 근거의 보류는 본인의 댓글 삭제를 미루지 않는다")
        void softDelete_otherBasisHold_deletesNow() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "IMMEDIATE");
            String address = email("other-writer");
            AdminBrowser member = activeMember(admins, mails, address, "기타 근거");
            long comment = writeAsMember(member, postId, "그냥 지울 댓글");
            createHold("member", memberId(address), "OTHER");

            // When
            member.delete(MEMBER + "/" + comment);

            // Then
            assertThat(column(comment, "body") + " " + column(comment, "delete_held_at")).isEqualTo("null null");
        }
    }

    @Nested
    @DisplayName("detach 테스트")
    class DetachTest {

        @Test
        @DisplayName("법령상 보존 의무의 보류 중에 삭제를 골라 탈퇴하면 댓글은 평소대로 비우고, 보류를 걸 때 뜬 사본에 본문이 남는다")
        void detach_deleteUnderStatutoryHold_clearsAndKeepsSnapshot() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "IMMEDIATE");
            String address = email("leaving-writer");
            AdminBrowser member = activeMember(admins, mails, address, "떠나는 회원");
            long comment = writeAsMember(member, postId, "탈퇴하며 지울 댓글");
            long holdId = createHold("member", memberId(address), "STATUTORY");

            // When
            int status = member.postJson("/api/member/me/withdrawal", "{\"currentPassword\":" + json(
                    CommentFixtures.MEMBER_PASSWORD) + ",\"contentChoice\":\"DELETE\"}")
                    .getStatus();
            links.purgeDetached();

            // Then
            assertThat(status + " " + column(comment, "status") + " " + column(comment, "body") + " " + column(comment,
                    "delete_held_at") + " / " + snapshotBodies(holdId)).isEqualTo(
                            "204 DELETED null null / 탈퇴하며 지울 댓글");
        }
    }

    @Nested
    @DisplayName("본인 삭제와 기타 근거 테스트")
    class OtherBasisSelfDeletionTest {

        @Test
        @DisplayName("신고 처리 중에 본인이 지운 댓글은 기타 근거의 보류가 걸려 있어도 신고가 끝나면 내용을 비운다")
        void finishDeletion_authorDeletedUnderOtherHold_clears() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.190");
            long comment = idOf(writer, writeAsGuest(writer, postId, null, "본인이 지울 댓글"));
            long reportId = report(comment, "203.0.113.191");
            createHold("comment", comment, "OTHER");
            int deleted = deleteAsGuest(writer, comment);
            String whileReported = column(comment, "status") + " " + column(comment, "body");

            // When
            int handled = dismiss(reportId);

            // Then
            assertThat(deleted + " " + whileReported + " " + handled + " " + column(comment, "body") + " " + column(
                    comment, "delete_held_at")).isEqualTo("204 DELETED 본인이 지울 댓글 200 null null");
        }

        @Test
        @DisplayName("댓글의 보류는 원글을 붙잡지 않아 글은 영구 삭제되고, 잠가 둔 댓글은 신고가 끝나도 기타 근거의 보류가 남아 있으면 내용을 남긴다")
        void finishDeletion_ownerPurgedUnderOtherHold_keeps() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.192");
            long comment = idOf(writer, writeAsGuest(writer, postId, null, "보류가 붙잡을 댓글"));
            long reportId = report(comment, "203.0.113.193");
            createHold("comment", comment, "OTHER");
            trashPost(postId);
            trash.purge(TYPE, postId);

            // When
            dismiss(reportId);

            // Then
            assertThat(column(comment, "status") + " " + column(comment, "body") + " " + postExists(postId))
                    .isEqualTo("DELETED 보류가 붙잡을 댓글 false");
        }

        @Test
        @DisplayName("댓글에 건 보류는 근거와 상관없이 원글의 영구 삭제를 붙잡지 않는다(원글도 필요하면 원글에 직접 보류를 건다)")
        void holdsPurge_commentHold_neverHoldsPost() {
            // Given
            long otherPost = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long courtPost = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.194");
            long otherComment = idOf(writer, writeAsGuest(writer, otherPost, null, "기타 근거의 댓글"));
            long courtComment = idOf(writer, writeAsGuest(writer, courtPost, null, "영장 근거의 댓글"));
            createHold("comment", otherComment, "OTHER");
            createHold("comment", courtComment, "COURT_ORDER");

            // When
            boolean otherByAuthor = lifecycle.holdsPurge(Owner.of(TYPE, otherPost), ContentPurgeCause.AUTHOR);
            boolean otherBySystem = lifecycle.holdsPurge(Owner.of(TYPE, otherPost), ContentPurgeCause.SYSTEM);
            boolean courtByAuthor = lifecycle.holdsPurge(Owner.of(TYPE, courtPost), ContentPurgeCause.AUTHOR);

            // Then
            assertThat(otherByAuthor + " " + otherBySystem + " " + courtByAuthor).isEqualTo("false false false");
        }
    }
}
