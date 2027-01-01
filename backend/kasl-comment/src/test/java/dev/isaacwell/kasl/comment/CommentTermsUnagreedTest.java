package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.MEMBER;
import static dev.isaacwell.kasl.comment.CommentFixtures.PUBLIC;
import static dev.isaacwell.kasl.comment.CommentFixtures.TYPE;
import static dev.isaacwell.kasl.comment.CommentFixtures.activeMember;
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
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/**
 * 회원에게 불리하게 바뀐 이용약관에 아직 동의하지 않은 회원의 댓글: 자기 댓글의 확인과 삭제, 내 정보에 있는 알림 전체 설정은 되고 나머지 회원 기능은 막힌다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentTermsUnagreedTest {

    private static final String REQUIRED = "403 terms-agreement-required";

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

    private static String memberBody(long postId, String body) {
        return "{\"type\":\"" + TYPE + "\",\"id\":" + postId + ",\"parentId\":null,\"body\":" + json(body) + "}";
    }

    /** 회원이 댓글을 하나 쓴 뒤 불리한 약관이 시행됐다. */
    private Unagreed createUnagreedAuthor() {
        long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
        AdminBrowser member = activeMember(admins, mails, email("unagreed"), "작성자");
        long commentId = idOf(member, CommentFixtures.postComment(member, memberBody(postId, "약관이 바뀌기 전의 댓글")));
        admins.enforceAdverseTerms();
        return new Unagreed(member, postId, commentId);
    }

    private record Unagreed(AdminBrowser member, long postId, long commentId) {
    }

    private static String result(AdminBrowser member, MockHttpServletResponse response) {
        return response.getStatus() + " " + member.json(response)
                .path("code")
                .asString();
    }

    @Nested
    @DisplayName("열어 둔 주소 테스트")
    class OpenTest {

        @Test
        @DisplayName("내가 작성한 댓글의 목록이 보인다")
        void mine_beforeReagreement_listsOwnComments() {
            // Given
            Unagreed author = createUnagreedAuthor();

            // When
            JsonNode mine = author.member()
                    .json(author.member()
                            .get(MEMBER + "/mine"));

            // Then
            assertThat(mine.at("/items/0/id")
                    .asLong()).isEqualTo(author.commentId());
        }

        @Test
        @DisplayName("내 댓글을 지울 수 있다")
        void delete_beforeReagreement_removesOwnComment() {
            // Given
            Unagreed author = createUnagreedAuthor();

            // When
            MockHttpServletResponse response = author.member()
                    .perform(MockMvcRequestBuilders.delete(MEMBER + "/" + author.commentId()));

            // Then
            int left = author.member()
                    .json(author.member()
                            .get(MEMBER + "/mine"))
                    .get("total")
                    .asInt();
            assertThat(List.of(response.getStatus(), left)).containsExactly(204, 0);
        }

        @Test
        @DisplayName("댓글 알림의 전체 설정을 보고 바꿀 수 있다")
        void settings_beforeReagreement_canBeChanged() {
            // Given
            Unagreed author = createUnagreedAuthor();

            // When
            int changed = author.member()
                    .putJson(MEMBER + "/settings", "{\"notice\":false}")
                    .getStatus();

            // Then
            JsonNode settings = author.member()
                    .json(author.member()
                            .get(MEMBER + "/settings"));
            assertThat(List.of(changed, settings.get("notice")
                    .asBoolean())).containsExactly(200, false);
        }

        @Test
        @DisplayName("공개 댓글 목록은 로그인하지 않은 것과 같게 보인다")
        void publicList_beforeReagreement_isVisible() {
            // Given
            Unagreed author = createUnagreedAuthor();

            // When
            MockHttpServletResponse response = author.member()
                    .get(PUBLIC + "?type=" + TYPE + "&id=" + author.postId());

            // Then
            assertThat(List.of(response.getStatus(), author.member()
                    .json(response)
                    .at("/items/0/id")
                    .asLong())).containsExactly(200, author.commentId());
        }

        @Test
        @DisplayName("비회원 댓글을 받는 글에는 비회원으로 쓸 수 있다")
        void guestComment_beforeReagreement_isAccepted() {
            // Given
            Unagreed author = createUnagreedAuthor();

            // When
            MockHttpServletResponse response = writeAsGuest(author.member(), author.postId(), null, "비회원으로 쓴 댓글");

            // Then
            long attached = superuser().sql("SELECT count(*) FROM kasl.comment WHERE body = '비회원으로 쓴 댓글'"
                    + " AND author_kind = 'MEMBER'")
                    .query(Long.class)
                    .single();
            assertThat(List.of(response.getStatus(), attached)).containsExactly(201, 0L);
        }
    }

    @Nested
    @DisplayName("막은 주소 테스트")
    class ClosedTest {

        @Test
        @DisplayName("회원 댓글을 쓰고 고치는 일은 403 terms-agreement-required이고 댓글은 그대로다")
        void write_beforeReagreement_isForbidden() {
            // Given
            Unagreed author = createUnagreedAuthor();
            AdminBrowser member = author.member();

            // When
            List<String> results = List.of(
                    result(member, CommentFixtures.postComment(member, memberBody(author.postId(), "새 댓글"))),
                    result(member, member.putJson(MEMBER + "/" + author.commentId(),
                            "{\"body\":\"고친 댓글\",\"version\":0}")));

            // Then
            List<@Nullable String> bodies = superuser().sql("SELECT body FROM kasl.comment")
                    .query(String.class)
                    .list();
            assertThat(List.of(results, bodies)).containsExactly(List.of(REQUIRED, REQUIRED), List.of(
                    "약관이 바뀌기 전의 댓글"));
        }

        @Test
        @DisplayName("회원 목록, 승인 대기 목록, 댓글 하나와 글 하나의 알림은 403 terms-agreement-required다")
        void memberFeatures_beforeReagreement_areForbidden() {
            // Given
            Unagreed author = createUnagreedAuthor();
            AdminBrowser member = author.member();
            String target = "?type=" + TYPE + "&id=" + author.postId();

            // When
            List<String> results = List.of(result(member, member.get(MEMBER + target)),
                    result(member, member.get(MEMBER + "/pending" + target)),
                    result(member, member.putJson(MEMBER + "/" + author.commentId() + "/notice",
                            "{\"enabled\":false}")),
                    result(member, member.putJson(MEMBER + "/post-notice", "{\"type\":\"" + TYPE + "\",\"id\":"
                            + author.postId() + ",\"enabled\":false}")));

            // Then
            assertThat(results).containsOnly(REQUIRED);
        }
    }
}
