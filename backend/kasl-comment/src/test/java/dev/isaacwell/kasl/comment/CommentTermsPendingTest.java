package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.PASSWORD;
import static dev.isaacwell.kasl.comment.CommentFixtures.PUBLIC;
import static dev.isaacwell.kasl.comment.CommentFixtures.TYPE;
import static dev.isaacwell.kasl.comment.CommentFixtures.activeMember;
import static dev.isaacwell.kasl.comment.CommentFixtures.allow;
import static dev.isaacwell.kasl.comment.CommentFixtures.boardOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.email;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.json;
import static dev.isaacwell.kasl.comment.CommentFixtures.list;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.superuser;
import static dev.isaacwell.kasl.comment.CommentFixtures.termsNotices;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeAsGuest;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.TermsRequiredException;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 이용약관을 시행하기 전에는 비회원 댓글을 받지 않는다. 비회원 댓글도 신고·임시조치의 대상이라 조치의 내용과 절차를 미리 약관에 밝혀야 한다(정보통신망법 제44조의2 ⑤). 이 클래스만 처리방침은 시행하고
 * 약관은 시행하지 않은 상태에서 시작한다. 시행 중인 약관이 비회원이 쓴 댓글을 다루지 않을 때(비회원 댓글을 끈 채 시행한 회원용 약관)도 같다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentTermsPendingTest {

    private static final String BOTH = "이용약관을 시행해야 회원 가입과 비회원 댓글을 받습니다.";

    private static final String UNCOVERED = "시행 중인 이용약관이 비회원 댓글을 다루지 않아 지금은 비회원 댓글을 받지 않습니다.";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        CommentFixtures.enforceGuestPrivacyPolicy(admins);
    }

    /** 시행한 이용약관이 없던 상태로 돌린다: 약관이 있을 때 쓴 댓글을 그 뒤에 다루는 길을 본다. */
    private static void removeTerms() {
        superuser().sql("DELETE FROM kasl.policy_document WHERE kind = 'TERMS'")
                .update();
    }

    private static String result(AdminBrowser browser, MockHttpServletResponse response) {
        return response.getStatus() + " " + browser.json(response)
                .path("code")
                .asString();
    }

    private static boolean pending(AdminBrowser browser, long postId) {
        return list(browser, postId).get("policy")
                .get("guestTermsPending")
                .asBoolean();
    }

    @Nested
    @DisplayName("createGuest 테스트")
    class CreateGuestTest {

        @Test
        @DisplayName("시행 중인 이용약관이 없으면 비회원 댓글은 409 terms-required이고 저장하지 않으며, 비회원 댓글을 받지 않는다고 알린다")
        void createGuest_withoutTerms_rejects() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.140");

            // When
            MockHttpServletResponse response = writeAsGuest(visitor, postId, null, "약관 전의 댓글");

            // Then
            JsonNode body = visitor.json(response);
            assertThat(List.of(response.getStatus(), body.get("code")
                    .asString(),
                    body.get("detail")
                            .asString(),
                    superuser().sql("SELECT count(*) FROM kasl.comment")
                            .query(Long.class)
                            .single()))
                    .containsExactly(409, TermsRequiredException.CODE,
                            "비회원 댓글에 적용할 이용약관이 아직 없어 지금은 비회원 댓글을 받지 않습니다.", 0L);
        }

        @Test
        @DisplayName("시행 중인 이용약관이 없으면 이메일 인증 코드도 보내지 않는다")
        void requestEmailCode_withoutTerms_sendsNothing() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.141");
            String request = CommentFixtures.withEmail(CommentFixtures.guestBody(postId, null, "손님", "약관 전의 댓글",
                    CommentFixtures.formToken(visitor, postId)), "guest-terms-0199@example.org", false);

            // When
            MockHttpServletResponse response = CommentFixtures.requestEmailCode(visitor, request, false);

            // Then
            assertThat(result(visitor, response) + " " + mails.all()
                    .size()).isEqualTo("409 " + TermsRequiredException.CODE + " 0");
        }

        @Test
        @DisplayName("목록의 규칙은 시행 전에 guestTermsPending이 참이고, 이용약관을 시행하면 거짓이 되어 비회원 댓글을 받는다")
        void createGuest_afterTermsEnforced_accepts() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.142");
            boolean before = pending(visitor, postId);

            // When
            admins.enforceDocument(PolicyKind.TERMS);

            // Then
            assertThat(List.of(before, pending(visitor, postId), writeAsGuest(visitor, postId, null, "약관 뒤의 댓글")
                    .getStatus())).containsExactly(true, false, 201);
        }
    }

    /** 댓글을 작성할 수 있는 사람을 바꾼다(모두 바로 공개). */
    private static void changeAudience(long postId, String audience) {
        allow(boardOf(postId), audience, "IMMEDIATE", "IMMEDIATE");
    }

    /** 회원 댓글만 받는 채로 이용약관을 시행한 뒤 비회원 댓글을 켠 글. */
    private long createPostWithMemberTerms() {
        long postId = openPost("MEMBERS", "IMMEDIATE", "IMMEDIATE");
        admins.enforceDocument(PolicyKind.TERMS);
        changeAudience(postId, "BOTH");
        return postId;
    }

    private static MockHttpServletResponse writeAsMember(AdminBrowser member, long postId) {
        return CommentFixtures.postComment(member, "{\"type\":\"" + TYPE + "\",\"id\":" + postId
                + ",\"parentId\":null,\"body\":\"회원 댓글\"}");
    }

    /** 공개 준비의 시행 단계가 최고관리자에게 보이는 상태와 이유. 초안 단계는 뺀다. */
    private List<String> effectNotices() {
        return termsNotices(admins).stream()
                .filter(notice -> !notice.startsWith("terms-draft"))
                .toList();
    }

    @Nested
    @DisplayName("비회원이 쓴 댓글을 다루지 않는 이용약관 테스트")
    class MemberTermsTest {

        @Test
        @DisplayName("비회원 댓글을 끈 채 시행한 이용약관만 있으면 비회원의 쓰기·답글·인증 코드 요청은 409이고 메일을 보내지 않으며, 회원 댓글은 받는다")
        void createGuest_memberTermsOnly_rejectsGuestsOnly() {
            // Given
            long postId = createPostWithMemberTerms();
            AdminBrowser member = activeMember(admins, mails, email("member-terms"), "회원");
            MockHttpServletResponse byMember = writeAsMember(member, postId);
            long parent = idOf(member, byMember);
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.144");
            mails.clear();

            // When
            String written = result(visitor, writeAsGuest(visitor, postId, null, "비회원 댓글"));
            String replied = result(visitor, writeAsGuest(visitor, postId, parent, "비회원 답글"));
            String code = result(visitor, CommentFixtures.requestEmailCode(visitor, CommentFixtures.withEmail(
                    CommentFixtures.guestBody(postId, null, "손님", "비회원 댓글", CommentFixtures.formToken(visitor,
                            postId)),
                    "guest-terms-0199@example.org", false), false));

            // Then
            String rejected = "409 " + TermsRequiredException.CODE;
            assertThat(List.of(byMember.getStatus(), written, replied, code, mails.all()
                    .size(), pending(visitor, postId))).containsExactly(201, rejected, rejected, rejected, 0, true);
        }

        @Test
        @DisplayName("공개 준비의 시행 단계가 다시 할 일이 되어 비회원 댓글을 받지 않는다고 알리고, 켠 채 새 버전을 시행하면 끝난 단계가 되고 비회원 댓글을 받는다")
        void createGuest_newVersionCoversGuests_accepts() {
            // Given
            long postId = createPostWithMemberTerms();
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.145");
            List<String> before = effectNotices();

            // When
            admins.enforceDocument(PolicyKind.TERMS);

            // Then
            assertThat(List.of(before, effectNotices(), pending(visitor, postId), writeAsGuest(visitor, postId, null,
                    "새 약관 뒤의 댓글").getStatus())).containsExactly(List.of(
                            "terms-effect OPEN " + UNCOVERED), List.of("terms-effect DONE " + BOTH), false, 201);
        }

        @Test
        @DisplayName("이용약관이 없으면 약관을 시행하라고 알리고, 비회원 댓글을 켜지 않으면 회원용 약관으로도 시행 단계가 끝난다")
        void termsNotices_withoutTermsOrGuests_doNotAskForNewVersion() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            List<String> withoutTerms = effectNotices();
            changeAudience(postId, "MEMBERS");

            // When
            admins.enforceDocument(PolicyKind.TERMS);

            // Then
            assertThat(List.of(withoutTerms, effectNotices())).containsExactly(List.of("terms-effect OPEN " + BOTH),
                    List.of(
                            "terms-effect DONE 이용약관을 시행해야 회원 가입을 받습니다."));
        }

        @Test
        @DisplayName("비회원이 쓴 댓글을 다루는 이용약관이 시행 중이면 비회원 댓글을 껐다 켜도 계속 받는다")
        void createGuest_toggledUnderCoveringTerms_stillAccepts() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            admins.enforceDocument(PolicyKind.TERMS);
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.146");

            // When
            changeAudience(postId, "OFF");
            changeAudience(postId, "BOTH");

            // Then
            assertThat(List.of(pending(visitor, postId), writeAsGuest(visitor, postId, null, "다시 켠 뒤의 댓글")
                    .getStatus())).containsExactly(false, 201);
        }

        @Test
        @DisplayName("비회원 댓글을 끈 동안 새 버전을 시행하고 다시 켜면 받지 않지만, 이미 쓴 비회원 댓글은 고치고 지울 수 있다")
        void createGuest_versionEnforcedWhileOff_rejectsButKeepsExisting() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            admins.enforceDocument(PolicyKind.TERMS);
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.147");
            long id = idOf(visitor, writeAsGuest(visitor, postId, null, "앞서 쓴 댓글"));
            changeAudience(postId, "MEMBERS");
            admins.enforceDocument(PolicyKind.TERMS);
            changeAudience(postId, "BOTH");

            // When
            String written = result(visitor, writeAsGuest(visitor, postId, null, "새 댓글"));
            int edited = edit(visitor, id);
            int deleted = delete(visitor, id);

            // Then
            assertThat(List.of(written, edited, deleted, effectNotices())).containsExactly("409 "
                    + TermsRequiredException.CODE, 200, 204, List.of("terms-effect OPEN " + UNCOVERED));
        }
    }

    /** 댓글 관리와 댓글 설정 화면이 받는, 비회원 댓글이 약관 때문에 막혀 있는지. */
    private static List<Boolean> blockedByTerms(AdminBrowser browser) {
        return Stream.of("/api/admin/comments/guest-status", "/api/admin/comment-settings/guest-status")
                .map(path -> browser.json(browser.get(path))
                        .path("blockedByTerms")
                        .asBoolean())
                .toList();
    }

    @Nested
    @DisplayName("guestStatus 테스트")
    class GuestStatusTest {

        @Test
        @DisplayName("비회원 댓글을 켰는데 시행 중인 이용약관이 다루지 않으면 관리자 화면에 막혔다고 알리고, 다루는 버전을 시행하면 알리지 않는다")
        void guestStatus_memberTermsOnly_isBlockedUntilCovered() {
            // Given
            createPostWithMemberTerms();
            AdminBrowser admin = admins.loginAsSuperAdmin();
            List<Boolean> before = blockedByTerms(admin);
            assertThat(admin.json(admin.get("/api/admin/comments/guest-status"))
                    .get("guestsOnly")
                    .asBoolean()).isFalse();

            // When
            admins.enforceDocument(PolicyKind.TERMS);

            // Then
            assertThat(List.of(before, blockedByTerms(admin)))
                    .containsExactly(List.of(true, true), List.of(false, false));
        }

        @Test
        @DisplayName("비회원 댓글을 켠 곳이 없으면 이용약관이 없어도 막혔다고 알리지 않는다")
        void guestStatus_guestsOff_isNotBlocked() {
            // Given
            openPost("MEMBERS", "IMMEDIATE", "IMMEDIATE");

            // When
            List<Boolean> blocked = blockedByTerms(admins.loginAsSuperAdmin());

            // Then
            assertThat(blocked).containsExactly(false, false);
        }
    }

    private static int edit(AdminBrowser visitor, long id) {
        return visitor.postJson(PUBLIC + "/" + id + "/edit", "{\"password\":" + json(PASSWORD)
                + ",\"body\":\"고친 댓글\",\"version\":" + column(id, "body_version") + "}")
                .getStatus();
    }

    private static int delete(AdminBrowser visitor, long id) {
        return visitor.postJson(PUBLIC + "/" + id + "/delete", "{\"password\":" + json(PASSWORD) + "}")
                .getStatus();
    }

    @Nested
    @DisplayName("이미 쓴 댓글과 회원 댓글 테스트")
    class ExistingTest {

        @Test
        @DisplayName("시행 중인 이용약관이 없어도 비회원은 이미 쓴 댓글을 비밀번호로 고치고 지운다")
        void editAndDelete_withoutTerms_areAllowed() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            admins.enforceDocument(PolicyKind.TERMS);
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.143");
            long id = idOf(visitor, writeAsGuest(visitor, postId, null, "고칠 댓글"));
            removeTerms();

            // When
            int edited = edit(visitor, id);
            int deleted = delete(visitor, id);

            // Then
            assertThat(List.of(edited, deleted, String.valueOf(column(id, "status")))).containsExactly(200, 204,
                    "DELETED");
        }

        @Test
        @DisplayName("회원 댓글은 막지 않는다: 회원은 가입할 때 약관에 동의했다")
        void createMember_withoutTerms_accepts() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser member = activeMember(admins, mails, email("terms-pending"), "회원");
            removeTerms();

            // When
            MockHttpServletResponse response = writeAsMember(member, postId);

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
        }
    }
}
