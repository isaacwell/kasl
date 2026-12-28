package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.list;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.superuser;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeAsGuest;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PrivacyPolicyRequiredException;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 처리방침을 시행하기 전에는 비회원 댓글을 받지 않는다. 비회원 댓글의 닉네임·비밀번호·접속 정보는 동의 없이 처리하므로 그 근거를 처리방침으로 공개해야 한다(보호법 제22조 ③·제30조). 이 클래스만
 * 처리방침을 시행하지 않은 빈 DB에서 시작한다. 시행 중인 처리방침이 비회원 댓글을 다루지 않을 때(비회원 댓글을 끈 채 시행한 처리방침)도 같다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentPrivacyPolicyPendingTest {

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
    }

    private static long commentCount() {
        return superuser().sql("SELECT count(*) FROM kasl.comment")
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("createGuest 테스트")
    class CreateGuestTest {

        @Test
        @DisplayName("시행 중인 처리방침이 없으면 비회원 댓글은 409 privacy-policy-required이고 저장하지 않는다")
        void createGuest_withoutPolicy_rejects() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.130");

            // When
            MockHttpServletResponse response = writeAsGuest(visitor, postId, null, "처리방침 전의 댓글");

            // Then
            List<String> result = new ArrayList<>();
            result.add(Integer.toString(response.getStatus()));
            result.add(visitor.json(response)
                    .get("code")
                    .asString());
            result.add(Long.toString(commentCount()));
            assertThat(result).containsExactly("409", PrivacyPolicyRequiredException.CODE, "0");
        }

        @Test
        @DisplayName("시행 중인 처리방침이 없으면 이메일 인증 코드도 보내지 않는다: 주소를 받을 근거를 아직 공개하지 않았다")
        void requestEmailCode_withoutPolicy_sendsNothing() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.132");
            String request = CommentFixtures.withEmail(CommentFixtures.guestBody(postId, null, "손님", "처리방침 전의 댓글",
                    CommentFixtures.formToken(visitor, postId)), "guest-pending-0199@example.org", false);

            // When
            MockHttpServletResponse response = CommentFixtures.requestEmailCode(visitor, request, false);

            // Then
            assertThat(response.getStatus() + " " + visitor.json(response)
                    .get("code")
                    .asString() + " "
                    + mails.all()
                            .size())
                    .isEqualTo("409 " + PrivacyPolicyRequiredException.CODE + " 0");
        }

        @Test
        @DisplayName("목록의 규칙은 시행 전에 guestPrivacyPolicyPending이 참이고, 처리방침을 시행하면 거짓이 되어 비회원 댓글을 받는다")
        void createGuest_afterPolicyEnforced_accepts() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.131");
            List<String> result = new ArrayList<>();
            result.add(list(visitor, postId).get("policy")
                    .get("guestPrivacyPolicyPending")
                    .asString());

            // When
            admins.enforceRequiredDocuments();

            // Then
            result.add(list(visitor, postId).get("policy")
                    .get("guestPrivacyPolicyPending")
                    .asString());
            result.add(Integer.toString(writeAsGuest(visitor, postId, null, "처리방침 뒤의 댓글").getStatus()));
            assertThat(result).containsExactly("true", "false", "201");
        }
    }

    /** 비회원 댓글을 켜기 전에 두 문서를 시행하고, 비회원 댓글을 켠 뒤 비회원을 다루는 이용약관만 새로 시행한 글. */
    private long createPostUncoveredByPolicy() {
        long postId = openPost("MEMBERS", "IMMEDIATE", "IMMEDIATE");
        admins.enforceRequiredDocuments();
        CommentFixtures.allow(CommentFixtures.boardOf(postId), "BOTH", "IMMEDIATE", "IMMEDIATE");
        admins.enforceDocument(PolicyKind.TERMS);
        return postId;
    }

    private static String outcome(AdminBrowser visitor, MockHttpServletResponse response) {
        return response.getStatus() + " " + visitor.json(response)
                .path("code")
                .asString("");
    }

    private static String pending(AdminBrowser visitor, long postId) {
        return list(visitor, postId).get("policy")
                .get("guestPrivacyPolicyPending")
                .asString();
    }

    @Nested
    @DisplayName("비회원 댓글을 다루지 않는 처리방침 테스트")
    class UncoveredTest {

        @Test
        @DisplayName("비회원 댓글을 끈 채 시행한 처리방침만 있으면 비회원 댓글과 인증 코드 요청은 409 privacy-policy-required이고 저장도 발송도 하지 않는다")
        void createGuest_policyEnforcedBeforeGuests_rejects() {
            // Given
            long postId = createPostUncoveredByPolicy();
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.133");
            String request = CommentFixtures.withEmail(CommentFixtures.guestBody(postId, null, "손님", "비회원 댓글",
                    CommentFixtures.formToken(visitor, postId)), "guest-uncovered-0199@example.org", false);
            mails.clear();

            // When
            String written = outcome(visitor, writeAsGuest(visitor, postId, null, "비회원 댓글"));
            String code = outcome(visitor, CommentFixtures.requestEmailCode(visitor, request, false));

            // Then
            String rejected = "409 " + PrivacyPolicyRequiredException.CODE;
            assertThat(List.of(written, code, pending(visitor, postId), commentCount(), mails.all()
                    .size())).containsExactly(rejected, rejected, "true", 0L, 0);
        }

        @Test
        @DisplayName("비회원 댓글을 켠 채 새 버전을 시행하면 받는다")
        void createGuest_newVersionCoversGuests_accepts() {
            // Given
            long postId = createPostUncoveredByPolicy();
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.134");

            // When
            admins.enforceDocument(PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(List.of(pending(visitor, postId), writeAsGuest(visitor, postId, null, "새 버전 뒤의 댓글")
                    .getStatus())).containsExactly("false", 201);
        }

        @Test
        @DisplayName("다루지 않는 처리방침으로 바뀌어도 이미 쓴 비회원 댓글은 본인이 지울 수 있다")
        void deleteGuest_uncovered_isAllowed() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            admins.enforceRequiredDocuments();
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.135");
            long id = CommentFixtures.idOf(visitor, writeAsGuest(visitor, postId, null, "앞서 쓴 댓글"));
            CommentFixtures.allow(CommentFixtures.boardOf(postId), "MEMBERS", "IMMEDIATE", "IMMEDIATE");
            admins.enforceDocument(PolicyKind.PRIVACY_POLICY);
            CommentFixtures.allow(CommentFixtures.boardOf(postId), "BOTH", "IMMEDIATE", "IMMEDIATE");

            // When
            String written = outcome(visitor, writeAsGuest(visitor, postId, null, "새 댓글"));
            int deleted = visitor.postJson(CommentFixtures.PUBLIC + "/" + id + "/delete", "{\"password\":"
                    + CommentFixtures.json(CommentFixtures.PASSWORD) + "}")
                    .getStatus();

            // Then
            assertThat(List.of(written, deleted)).containsExactly("409 " + PrivacyPolicyRequiredException.CODE, 204);
        }
    }

    @Nested
    @DisplayName("guestStatus 테스트")
    class GuestStatusTest {

        /** 댓글 관리와 댓글 설정 화면이 받는, 비회원 댓글이 처리방침 때문에 막혀 있는지. */
        private static List<Boolean> blockedByPrivacy(AdminBrowser browser) {
            return Stream.of("/api/admin/comments/guest-status", "/api/admin/comment-settings/guest-status")
                    .map(path -> browser.json(browser.get(path))
                            .get("blockedByPrivacy")
                            .asBoolean())
                    .toList();
        }

        @Test
        @DisplayName("비회원 댓글을 켰는데 처리방침이 없거나 다루지 않으면 관리자 화면에 막혔다고 알리고, 다루는 버전을 시행하면 알리지 않는다")
        void guestStatus_uncovered_isBlockedUntilCovered() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser admin = admins.loginAsSuperAdmin();
            List<Boolean> withoutPolicy = blockedByPrivacy(admin);
            CommentFixtures.allow(CommentFixtures.boardOf(postId), "MEMBERS", "IMMEDIATE", "IMMEDIATE");
            List<Boolean> guestsOff = blockedByPrivacy(admin);
            admins.enforceRequiredDocuments();
            CommentFixtures.allow(CommentFixtures.boardOf(postId), "BOTH", "IMMEDIATE", "IMMEDIATE");
            List<Boolean> uncovered = blockedByPrivacy(admin);

            // When
            admins.enforceDocument(PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(List.of(withoutPolicy, guestsOff, uncovered, blockedByPrivacy(admin))).containsExactly(List.of(
                    true, true), List.of(false, false), List.of(true, true), List.of(false, false));
        }
    }
}
