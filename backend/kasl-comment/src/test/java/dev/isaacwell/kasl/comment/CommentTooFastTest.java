package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.PUBLIC;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.formToken;
import static dev.isaacwell.kasl.comment.CommentFixtures.guestBody;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 최소 작성 시간(기본 3초): 작성 표를 받고 바로 보낸 글은 저장하되 승인 대기로 보낸다. 표에는 기한이 없다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class, properties = "kasl.comment.min-write-time=PT3S")
class CommentTooFastTest {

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

    @Nested
    @DisplayName("createGuest 테스트")
    class CreateGuestTest {

        @Test
        @DisplayName("작성 표를 받고 3초 안에 보내면 승인 대기(too-fast)로, 오래 쓴 뒤 보내면 바로 공개한다")
        void createGuest_tooFastThenSlow_isPendingThenPublished() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = admins.newBrowser()
                    .remoteAddress("203.0.113.100");
            String token = formToken(browser, postId);
            long fast = idOf(browser, browser.postJson(PUBLIC, guestBody(postId, null, "빠른손", "빨리 쓴 글", token)));
            clock.advance(Duration.ofDays(2));

            // When
            long slow = idOf(browser, browser.postJson(PUBLIC, guestBody(postId, null, "느린손", "오래 쓴 글", token)));

            // Then
            assertThat(column(fast, "status") + " " + column(fast, "flag_reasons") + " " + column(slow, "status"))
                    .isEqualTo("PENDING {too-fast} PUBLISHED");
        }
    }
}
