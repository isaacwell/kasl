package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.PUBLIC;
import static dev.isaacwell.kasl.comment.CommentFixtures.formToken;
import static dev.isaacwell.kasl.comment.CommentFixtures.guestBody;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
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

/** 비회원 댓글 찾기: 결과에 보이는 값(닉네임과 본문 앞부분)에서만 찾는다. */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentDataSubjectsTest {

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

    private static int find(AdminBrowser handler, String query) {
        return handler.json(handler.get("/api/admin/data-subjects/search?context=privacy-requests&type=comment&q="
                + query))
                .get("items")
                .size();
    }

    @Nested
    @DisplayName("search 테스트")
    class SearchTest {

        @Test
        @DisplayName("결과에 보이지 않는 본문 뒷부분의 말로는 찾지 않는다")
        void search_hiddenBodyPart_findsNothing() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser guest = admins.newBrowser()
                    .remoteAddress("203.0.113.71");
            assertThat(guest.postJson(PUBLIC, guestBody(postId, null, "손님가상", "앞에 보이는 말 " + "가".repeat(40)
                    + " 뒤에숨은말", formToken(guest, postId)))
                    .getStatus()).as("댓글 작성")
                    .isEqualTo(201);
            AdminBrowser handler = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE");

            // When
            List<Integer> found = List.of(find(handler, "손님"), find(handler, "앞에 보이는"), find(handler, "뒤에숨은말"));

            // Then
            assertThat(found).containsExactly(1, 1, 0);
        }
    }
}
