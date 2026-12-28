package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.PUBLIC;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeAsGuest;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.internal.CommentKeys;
import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.compliance.SecurityBaseline;
import dev.isaacwell.kasl.security.Argon2Hashing;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * 비회원 비밀번호 잠금의 동시 요청: 해시를 비교하기 전에 시도를 예약하므로, 동시에 몰린 요청 중 해시 비교까지 가는 것은 잠금 한 번에 많아야 한도만큼이다. 타이밍에 따라 수가 달라지므로 상한만 본다.
 */
@KaslIntegrationTest(classes = {CommentTestApplication.class, CommentPasswordRaceTest.Counting.class})
class CommentPasswordRaceTest {

    private static final int REQUESTS = 15;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private CountingCommentKeys keys;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        CommentFixtures.cleanUp(mails, admins);
    }

    @Nested
    @DisplayName("editGuest 테스트")
    class EditGuestTest {

        @Test
        @DisplayName("틀린 비밀번호 15개를 동시에 보내도 해시 비교까지 가는 것은 한도(5) 이하이고 댓글은 잠긴다")
        void editGuest_concurrentWrongPasswords_comparesAtMostLimit() throws Exception {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = admins.newBrowser()
                    .remoteAddress("203.0.113.120");
            long id = idOf(writer, writeAsGuest(writer, postId, null, "동시 잠금 시험"));
            List<AdminBrowser> browsers = new ArrayList<>();
            for (int index = 0; index < REQUESTS; index++) {
                browsers.add(admins.newBrowser()
                        .remoteAddress("203.0.113.121"));
            }
            keys.reset();
            CountDownLatch start = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(REQUESTS);
            List<Future<Integer>> results = new ArrayList<>();

            // When
            try {
                for (int index = 0; index < REQUESTS; index++) {
                    AdminBrowser browser = browsers.get(index);
                    String body = "{\"password\":\"wrong-" + index + "\",\"body\":\"고침\"}";
                    results.add(pool.submit(() -> {
                        start.await();
                        return browser.postJson(PUBLIC + "/" + id + "/edit", body)
                                .getStatus();
                    }));
                }
                start.countDown();
                for (Future<Integer> result : results) {
                    result.get(60, TimeUnit.SECONDS);
                }
            } finally {
                pool.shutdownNow();
            }

            // Then
            assertThat(keys.compared()).isLessThanOrEqualTo(SecurityBaseline.LOGIN_FAILURE_LIMIT);
            assertThat(column(id, "password_locked_until")).isNotNull();
        }
    }

    /** 비밀번호 해시 비교를 센다. */
    static final class CountingCommentKeys extends CommentKeys {

        private final AtomicInteger compared = new AtomicInteger();

        CountingCommentKeys(ServerKeys keys, Argon2Hashing argon2) {
            super(keys, argon2);
        }

        @Override
        public boolean matchesPassword(long commentId, String password, @Nullable String stored) {
            compared.incrementAndGet();
            return super.matchesPassword(commentId, password, stored);
        }

        int compared() {
            return compared.get();
        }

        void reset() {
            compared.set(0);
        }
    }

    /** 비교 횟수를 세는 {@link CountingCommentKeys}를 댓글 기능에 넣는다. */
    @Configuration(proxyBeanMethods = false)
    static class Counting {

        @Bean
        @Primary
        CountingCommentKeys countingCommentKeys(ServerKeys keys, Argon2Hashing argon2) {
            return new CountingCommentKeys(keys, argon2);
        }
    }
}
