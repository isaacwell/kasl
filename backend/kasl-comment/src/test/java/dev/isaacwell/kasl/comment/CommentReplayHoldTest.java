package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.superuser;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeAsGuest;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.internal.CommentLifecycle;
import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.replay.ReplayOptions;
import dev.isaacwell.kasl.replay.ReplayRunner;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.FileSystemUtils;

/**
 * 백업에서 복원하면 백업 뒤에 등록하거나 연장한 법적 보류가 사라진다. 최고관리자가 다시 등록할 시간을 줄 때까지 댓글의 자동 정리가 쉬고, 작성자가 지운 댓글은 기다리지 않는지 본다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class, properties = "kasl.replay.dir=build/tmp/comment-replay-hold/${random.uuid}")
class CommentReplayHoldTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private ReplayRunner replayRunner;

    @Autowired
    private CommentLifecycle lifecycle;

    @AfterAll
    static void deleteReplayDirs() throws IOException {
        FileSystemUtils.deleteRecursively(Path.of("build/tmp/comment-replay-hold"));
    }

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        CommentFixtures.cleanUp(mails, admins);
    }

    private long comment() {
        AdminBrowser writer = admins.newBrowser()
                .remoteAddress("203.0.113.186");
        return idOf(writer, writeAsGuest(writer, openPost("GUESTS", "IMMEDIATE", "IMMEDIATE"), null, "보전할 댓글"));
    }

    private void restoreBackup() {
        replayRunner.run(new ReplayOptions(clock.instant(), false, Set.of()));
    }

    /** 복원한 DB: 글이 영구 삭제될 때 보류 때문에 잠가 둔 댓글이 있고, 그 보류는 백업 뒤에 연장했지만 만료된 것으로 돌아왔다. */
    private void lockedUnderExpiredHold(long comment, boolean byAuthor) {
        superuser().sql("""
                INSERT INTO kasl.retention_hold (target_type, target_id, basis, reason, reason_type, expires_on,
                        created_by_name, created_at, updated_at)
                VALUES ('comment', :id, 'OTHER', '시험', 'LITIGATION', :expires, '시험', :now, :now)
                """)
                .param("id", comment)
                .param("expires", Date.valueOf(KstTime.today(clock)
                        .minusDays(1)))
                .param("now", Timestamp.from(clock.instant()))
                .update();
        superuser().sql(
                "UPDATE kasl.comment SET status = 'DELETED', password_hash = NULL, delete_held_at = :now, delete_held_by_author = "
                        + ":author WHERE id = :id")
                .param("now", Timestamp.from(clock.instant()))
                .param("author", byAuthor)
                .param("id", comment)
                .update();
    }

    @Test
    @DisplayName("보관 기한이 지난 댓글 작성자의 IP 해시는 복원한 뒤 사흘 동안 비우지 않는다")
    void purgeHourly_afterRestore_keepsIpHashForThreeDays() {
        // Given
        long comment = comment();
        clock.advance(Duration.ofDays(8));
        restoreBackup();

        // When
        lifecycle.purgeHourly();
        String reopened = column(comment, "ip_hash IS NOT NULL");
        clock.advance(Duration.ofDays(4));
        lifecycle.purgeHourly();

        // Then
        assertThat(reopened + " " + column(comment, "ip_hash IS NOT NULL")).isEqualTo("true false");
    }

    @Test
    @DisplayName("글이 삭제될 때 보류 때문에 남긴 댓글은 보류가 만료로 돌아왔어도 복원한 뒤 사흘 동안 비우지 않는다")
    void purgeHourly_afterRestore_keepsLockedCommentForThreeDays() {
        // Given
        long comment = comment();
        lockedUnderExpiredHold(comment, false);
        restoreBackup();

        // When
        lifecycle.purgeHourly();
        lifecycle.cleanupDaily();
        String reopened = column(comment, "body");
        clock.advance(Duration.ofDays(4));
        lifecycle.purgeHourly();

        // Then
        assertThat(reopened + " / " + column(comment, "body")).isEqualTo("보전할 댓글 / null");
    }

    @Test
    @DisplayName("작성자가 지운 댓글은 복원한 뒤에도 기다리지 않고 바로 비운다")
    void purgeHourly_afterRestore_clearsAuthorDeletedAtOnce() {
        // Given
        long comment = comment();
        lockedUnderExpiredHold(comment, true);
        restoreBackup();

        // When
        lifecycle.purgeHourly();

        // Then
        assertThat(column(comment, "body")).isNull();
    }
}
