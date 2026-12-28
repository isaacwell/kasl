package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.MEMBER_PASSWORD;
import static dev.isaacwell.kasl.comment.CommentFixtures.TYPE;
import static dev.isaacwell.kasl.comment.CommentFixtures.activeMember;
import static dev.isaacwell.kasl.comment.CommentFixtures.auditActions;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.email;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.json;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.superuser;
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/**
 * 탈퇴한 회원이 남긴 댓글의 삭제 요구: 관리자가 정보주체 요구로 접수하고, 처리(요청자를 알아볼 수 있어 지움·확인할 수 없지만 지움·지우지 않음)를 기본값 없이 고르며, 지우면 그 결정의 트랜잭션에서 댓글이
 * 지워진다. 처리 중인 신고가 있는 댓글은 내용을 잠가 둔다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentWithdrawnContentTest {

    private static final String BASE = "/api/admin/privacy-requests";

    private static final String TODAY = "2026-01-01";

    private static final String WITHDRAWN_REQUEST = "{\"receivedOn\":\"" + TODAY + "\",\"channel\":\"EMAIL\","
            + "\"kinds\":[\"DELETION\"],\"relation\":\"SELF\",\"requestDetail\":\"탈퇴 전에 남긴 댓글 삭제\","
            + "\"identityCheck\":\"요청 메일 주소로 회신 확인\",\"withdrawnContent\":true,\"version\":0}";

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
        superuser().sql("TRUNCATE kasl.privacy_request CASCADE")
                .update();
    }

    private AdminBrowser privacyAdmin() {
        return admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE", "privacy-requests:UPDATE",
                "board:VIEW", "board:DELETE");
    }

    /** 회원이 댓글을 쓰고 "글 남기기"로 탈퇴한다. 남긴 댓글의 id를 돌려준다. */
    private long leftByWithdrawnMember(String name, long postId, String body) {
        AdminBrowser member = activeMember(admins, mails, email(name), name);
        MockHttpServletResponse written = CommentFixtures.postComment(member,
                "{\"type\":\"" + TYPE + "\",\"id\":" + postId
                        + ",\"parentId\":null,\"body\":" + json(body) + "}");
        assertThat(written.getStatus()).as("회원 작성")
                .isEqualTo(201);
        long id = idOf(member, written);
        assertThat(member.postJson("/api/member/me/withdrawal", "{\"currentPassword\":" + json(MEMBER_PASSWORD)
                + ",\"contentChoice\":\"KEEP\"}")
                .getStatus()).as("탈퇴")
                .isEqualTo(204);
        return id;
    }

    private static long register(AdminBrowser admin) {
        MockHttpServletResponse response = admin.postJson(BASE, WITHDRAWN_REQUEST);
        assertThat(response.getStatus()).as("접수")
                .isEqualTo(201);
        return admin.json(response)
                .get("id")
                .asLong();
    }

    private static MockHttpServletResponse decide(AdminBrowser admin, long requestId, String fields) {
        return admin.postJson(BASE + "/" + requestId + "/decision", "{" + fields + ",\"version\":0}");
    }

    private static String contents(long commentId) {
        return "\"contents\":[{\"type\":\"comment\",\"id\":" + commentId + "}]";
    }

    private static String errorField(AdminBrowser admin, MockHttpServletResponse response) {
        return response.getStatus() + " " + admin.json(response)
                .path("errors")
                .path(0)
                .path("field")
                .asString();
    }

    @Nested
    @DisplayName("withdrawnContent 테스트")
    class WithdrawnContentTest {

        @Test
        @DisplayName("탈퇴한 회원이 남긴 댓글은 공개 주소로 찾을 수 있고 회원이 아직 있는 댓글은 찾지 못한다")
        void withdrawnContent_byAddress_findsOnlyWithdrawnAuthors() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            long left = leftByWithdrawnMember("left", postId, "탈퇴하며 남긴 댓글");
            AdminBrowser stays = activeMember(admins, mails, email("stays"), "남음");
            long kept = idOf(stays, CommentFixtures.postComment(stays, "{\"type\":\"" + TYPE + "\",\"id\":" + postId
                    + ",\"parentId\":null,\"body\":\"아직 회원인 댓글\"}"));
            AdminBrowser admin = privacyAdmin();
            JsonNode byId = admin.json(admin.get(BASE + "/withdrawn-content?type=comment&id=" + left));

            // When
            JsonNode byAddress = admin.json(admin.perform(MockMvcRequestBuilders.get(BASE + "/withdrawn-content")
                    .param("address", "https://example.org" + byId.get("publicPath")
                            .asString())));
            int stillMember = admin.get(BASE + "/withdrawn-content?type=comment&id=" + kept)
                    .getStatus();

            // Then
            assertThat(List.of(byAddress.get("id")
                    .asString(),
                    byAddress.get("title")
                            .asString(),
                    byAddress.get("retention")
                            .asString(),
                    byAddress.get("erasable")
                            .asString(),
                    String.valueOf(stillMember)))
                    .containsExactly(String.valueOf(left), "탈퇴하며 남긴 댓글", "FREE", "true", "404");
        }
    }

    @Nested
    @DisplayName("profile 테스트")
    class ProfileTest {

        @Test
        @DisplayName("프로필에 지울 수 있는 종류로 댓글이 있고, 거절 근거 목록에는 탈퇴 회원 글 전용 근거가 없다")
        void profile_listsCommentTypeWithoutWithdrawnBasis() {
            // Given
            AdminBrowser admin = privacyAdmin();

            // When
            JsonNode profile = admin.json(admin.get(BASE + "/profile"));

            // Then
            assertThat(List.of(profile.get("withdrawnContentTypes")
                    .path(0)
                    .path("type")
                    .asString(),
                    String.valueOf(profile.get("refusalBases")
                            .toString()
                            .contains("WITHDRAWN_KEPT"))))
                    .containsExactly("comment", "false");
        }
    }

    @Nested
    @DisplayName("decide 테스트")
    class DecideTest {

        @Test
        @DisplayName("요청자를 알아볼 수 있는 댓글이라 지우기로 하면 그 자리에서 내용이 비워지고 결과와 감사 로그가 남는다")
        void decide_identifiable_erasesAndRecords() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            long left = leftByWithdrawnMember("erase", postId, "제 이름과 전화번호가 든 댓글");
            AdminBrowser admin = privacyAdmin();
            long requestId = register(admin);

            // When
            MockHttpServletResponse response = decide(admin, requestId,
                    "\"withdrawnChoice\":\"IDENTIFIABLE\",\"withdrawnReason\":\"댓글에 요청자의 실명과 연락처가 있다\","
                            + contents(left));

            // Then
            JsonNode decided = admin.json(response);
            assertThat(List.of(String.valueOf(response.getStatus()), decided.get("outcome")
                    .asString(),
                    decided.get("withdrawnChoice")
                            .asString(),
                    decided.get("contents")
                            .path(0)
                            .path("result")
                            .asString(),
                    String.valueOf(column(left, "status")), String.valueOf(column(left, "body")), String.valueOf(
                            auditActions().contains("privacy.request.content-erase"))))
                    .containsExactly("200", "DONE", "IDENTIFIABLE", "ERASED", "DELETED", "null", "true");
        }

        @Test
        @DisplayName("처리 중인 신고가 있는 댓글은 지워도 내용을 잠가 두고 결과는 잠가 둠이다")
        void decide_reportedComment_isHeld() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            long left = leftByWithdrawnMember("held", postId, "신고된 채 남긴 댓글");
            assertThat(admins.newBrowser()
                    .remoteAddress("203.0.113.140")
                    .postJson("/api/public/reports", "{\"targetType\":\"comment\",\"targetId\":" + left
                            + ",\"reason\":\"ABUSE\",\"illegalKinds\":null}")
                    .getStatus()).as("신고")
                    .isEqualTo(201);
            AdminBrowser admin = privacyAdmin();
            long requestId = register(admin);

            // When
            JsonNode decided = admin.json(decide(admin, requestId,
                    "\"withdrawnChoice\":\"UNVERIFIED\",\"withdrawnReason\":\"확인할 수 없지만 요청을 받아들인다\","
                            + contents(left)));

            // Then
            assertThat(List.of(decided.get("contents")
                    .path(0)
                    .path("result")
                    .asString(), String.valueOf(column(left, "status")), String.valueOf(column(left, "body"))))
                    .containsExactly("HELD", "DELETED", "신고된 채 남긴 댓글");
        }

        @Test
        @DisplayName("지우지 않기로 하면 이의제기 방법이 꼭 있고, 결과는 거절이며 댓글은 그대로다")
        void decide_keep_refusesWithObjection() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            long left = leftByWithdrawnMember("keep", postId, "남겨 둘 댓글");
            AdminBrowser admin = privacyAdmin();
            long requestId = register(admin);
            String keep = "\"withdrawnChoice\":\"KEEP\",\"withdrawnReason\":\"요청자를 알아볼 내용이 없고 본인 확인이 안 된다\","
                    + contents(left);

            // When
            String withoutObjection = errorField(admin, decide(admin, requestId, keep));
            JsonNode decided = admin.json(decide(admin, requestId, keep
                    + ",\"objectionMethod\":\"개인정보 보호책임자에게 메일로 이의를 낼 수 있다\""));

            // Then
            assertThat(List.of(withoutObjection, decided.get("outcome")
                    .asString(),
                    decided.get("refusalBasis")
                            .asString(),
                    decided.get("refusalNote")
                            .asString(),
                    decided.get("contents")
                            .path(0)
                            .path("result")
                            .asString(),
                    String.valueOf(column(left, "body"))))
                    .containsExactly("400 objectionMethod", "REFUSED", "WITHDRAWN_KEPT",
                            "요청자를 알아볼 내용이 없고 본인 확인이 안 된다", "KEPT", "남겨 둘 댓글");
        }

        @Test
        @DisplayName("처리를 고르지 않거나 까닭이 없거나 지울 글이 없으면 400이고 아무것도 지우지 않는다")
        void decide_missingChoiceReasonOrContents_isRejected() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            long left = leftByWithdrawnMember("missing", postId, "아직 남은 댓글");
            AdminBrowser admin = privacyAdmin();
            long requestId = register(admin);

            // When
            String noChoice = errorField(admin, decide(admin, requestId, "\"withdrawnReason\":\"까닭\","
                    + contents(left)));
            String noReason = errorField(admin, decide(admin, requestId, "\"withdrawnChoice\":\"UNVERIFIED\","
                    + contents(left)));
            String noContents = errorField(admin, decide(admin, requestId,
                    "\"withdrawnChoice\":\"UNVERIFIED\",\"withdrawnReason\":\"까닭\",\"contents\":[]"));

            // Then
            assertThat(List.of(noChoice, noReason, noContents, String.valueOf(column(left, "body"))))
                    .containsExactly("400 withdrawnChoice", "400 withdrawnReason", "400 contents", "아직 남은 댓글");
        }

        @Test
        @DisplayName("회원이 아직 있는 댓글은 지정할 수 없다(400)")
        void decide_memberStillPresent_isRejected() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            AdminBrowser stays = activeMember(admins, mails, email("present"), "있음");
            long kept = idOf(stays, CommentFixtures.postComment(stays, "{\"type\":\"" + TYPE + "\",\"id\":" + postId
                    + ",\"parentId\":null,\"body\":\"회원이 지울 수 있는 댓글\"}"));
            AdminBrowser admin = privacyAdmin();
            long requestId = register(admin);

            // When
            String rejected = errorField(admin, decide(admin, requestId,
                    "\"withdrawnChoice\":\"UNVERIFIED\",\"withdrawnReason\":\"까닭\"," + contents(kept)));

            // Then
            assertThat(List.of(rejected, String.valueOf(column(kept, "body"))))
                    .containsExactly("400 contents", "회원이 지울 수 있는 댓글");
        }

        @Test
        @DisplayName("그 글을 다루는 메뉴의 삭제 권한이 없으면 지울 수 없다(403)")
        void decide_withoutContentMenuDelete_isForbidden() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            long left = leftByWithdrawnMember("noperm", postId, "권한 없이는 못 지우는 댓글");
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE",
                    "privacy-requests:UPDATE", "board:VIEW");
            long requestId = register(admin);

            // When
            int status = decide(admin, requestId, "\"withdrawnChoice\":\"UNVERIFIED\",\"withdrawnReason\":\"까닭\","
                    + contents(left)).getStatus();

            // Then
            assertThat(List.of(String.valueOf(status), String.valueOf(column(left, "body"))))
                    .containsExactly("403", "권한 없이는 못 지우는 댓글");
        }

        @Test
        @DisplayName("한 번 정한 처리는 다시 정할 수 없다(409)")
        void decide_twice_isConflict() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            long left = leftByWithdrawnMember("twice", postId, "한 번만 지울 댓글");
            AdminBrowser admin = privacyAdmin();
            long requestId = register(admin);
            decide(admin, requestId, "\"withdrawnChoice\":\"UNVERIFIED\",\"withdrawnReason\":\"까닭\","
                    + contents(left));

            // When
            MockHttpServletResponse again = admin.postJson(BASE + "/" + requestId + "/decision",
                    "{\"withdrawnChoice\":\"KEEP\",\"withdrawnReason\":\"다시\",\"objectionMethod\":\"메일\","
                            + "\"version\":1}");

            // Then
            assertThat(again.getStatus()).isEqualTo(409);
        }
    }
}
