package dev.isaacwell.kasl.publishing;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.auth.AdminPermission;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.files.FileVisibility;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.publishing.internal.ContentReplayHandlers;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayOptions;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayReport;
import dev.isaacwell.kasl.replay.ReplayResult;
import dev.isaacwell.kasl.replay.ReplayRunner;
import dev.isaacwell.kasl.replay.ReplayStatus;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.test.FakeImageProcessor;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.test.TestImages;
import dev.isaacwell.kasl.testapp.TestAdminFeatures;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestContentFeatures;
import dev.isaacwell.kasl.trash.TrashOperations;
import dev.isaacwell.kasl.trash.TrashedItem;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.FileSystemUtils;
import org.junit.jupiter.api.AfterAll;
import java.nio.file.Path;
import java.io.IOException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 복원 뒤 다시 적용의 처리기: 공개 해제, 휴지통 이동, 영구 삭제. 백업을 복원한 DB(내린 글이 다시 공개돼 있는 상태)에 기록을 다시 적용하는 상황을 만든다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.replay.dir=build/tmp/content-replay/${random.uuid}")
class ContentReplayTest {

    @Autowired
    private ContentReplayHandlers handlers;

    @Autowired
    private Publishing publishing;

    @Autowired
    private TestArticles articles;

    @Autowired
    private StoredFiles files;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private FakeImageProcessor imaging;

    @Autowired
    private ReplayRunner replayRunner;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TrashOperations trash;

    @Autowired
    private ReplayLog replayLog;

    private static final AtomicInteger DAY = new AtomicInteger();

    /** 이 클래스의 앱이 쓴 다시 적용 기록 폴더를 지운다(설정의 {@code random.uuid} 아래라 실행마다 쌓인다). */
    @AfterAll
    static void deleteReplayDirs() throws IOException {
        FileSystemUtils.deleteRecursively(Path.of("build/tmp/content-replay"));
    }

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        imaging.reset();
        clock.reset();
    }

    private static ReplayRecord createRecord(String kind, String type, long id, Map<String, Object> payload) {
        return new ReplayRecord(MutableClock.INITIAL, "test-writer", 1, kind, ReplayTarget.of(type, id), "tx-1",
                Map.copyOf(payload));
    }

    /** 복원된 DB에서처럼 공개 상태로 살아 있는 글. */
    private long createPublished() {
        long id = articles.create("복원된 글");
        articles.with(id, article -> publishing.change(article, PublishStatus.PUBLISHED));
        return id;
    }

    /** 복원을 흉내 낸다: 글을 백업 시점의 공개 상태로 되돌린다. */
    private static void restoreAsPublished(long id) {
        TestArticles.db()
                .sql("UPDATE site.test_article SET status = 'PUBLISHED', scheduled_at = NULL WHERE id = :id")
                .param("id", id)
                .update();
    }

    /** 테스트마다 다른 날의 기록만 다시 적용하도록 시작 시각을 100일씩 민다(기록 폴더는 테스트끼리 함께 쓰고, 한 테스트가 시계를 두 달 넘게 돌리기도 한다). */
    private static Instant nextSince() {
        return MutableClock.INITIAL.plus(Duration.ofDays(400 + 100L * DAY.incrementAndGet()));
    }

    private StoredFile linkImage(long id) {
        StoredFile file = testFiles.uploadImage("사진.jpg", TestImages.jpeg(800, 600), "content", "행사장 전경", null);
        files.link(TestArticles.owner(id), "cover", List.of(file.id()));
        return file;
    }

    private ReplayResult inTransaction(Supplier<ReplayResult> action) {
        ReplayResult result = new TransactionTemplate(transactionManager).execute(status -> action.get());
        if (result == null) {
            throw new IllegalStateException("결과가 없습니다");
        }
        return result;
    }

    @Nested
    @DisplayName("unpublish 테스트")
    class UnpublishTest {

        @Test
        @DisplayName("공개돼 있는 글을 기록의 상태로 내린다")
        void unpublish_publishedPost_isClosedToRecordedStatus() {
            // Given
            long id = createPublished();
            ReplayRecord record = createRecord(Publishing.REPLAY_UNPUBLISH, TestContentFeatures.ARTICLE, id,
                    Map.of("status", "DRAFT"));

            // When
            inTransaction(() -> handlers.unpublish()
                    .apply(record));

            // Then
            assertThat(TestArticles.statusInDb(id)).isEqualTo("DRAFT");
        }

        @Test
        @DisplayName("공개 중인 글을 예약으로 돌린 뒤 복원하면, 다시 적용이 되살아난 공개 글을 임시로 내린다")
        void unpublish_publishedThenScheduled_isClosedAfterRestore() {
            // Given: 공개 → 예약 전환이 기록됐고, 복원으로 글이 다시 공개 상태가 됐다
            clock.set(nextSince());
            long id = createPublished();
            articles.with(id, article -> publishing.schedule(article, clock.instant()
                    .plus(Duration.ofDays(7))));
            restoreAsPublished(id);

            // When
            replayRunner.run(new ReplayOptions(clock.instant(), false, Set.of()));

            // Then
            assertThat(TestArticles.statusInDb(id)).isEqualTo("DRAFT");
        }

        @Test
        @DisplayName("예약을 뒤로 미룬 뒤 복원하면, 다시 적용이 앞선 시각의 예약으로 되살아난 글을 임시로 내린다")
        void unpublish_schedulePostponed_isClosedAfterRestore() {
            // Given
            clock.set(nextSince());
            long id = articles.create("예약한 글");
            articles.with(id, article -> publishing.schedule(article, clock.instant()
                    .plus(Duration.ofDays(1))));
            articles.with(id, article -> publishing.schedule(article, clock.instant()
                    .plus(Duration.ofDays(30))));

            // When
            replayRunner.run(new ReplayOptions(clock.instant(), false, Set.of()));

            // Then
            assertThat(TestArticles.statusInDb(id)).isEqualTo("DRAFT");
        }

        @Test
        @DisplayName("예약을 앞당긴 것은 닫는 변경이 아니어서 다시 적용이 건드리지 않는다")
        void unpublish_scheduleBroughtForward_isNotRecorded() {
            // Given
            clock.set(nextSince());
            long id = articles.create("예약한 글");
            articles.with(id, article -> publishing.schedule(article, clock.instant()
                    .plus(Duration.ofDays(30))));
            articles.with(id, article -> publishing.schedule(article, clock.instant()
                    .plus(Duration.ofDays(1))));

            // When
            replayRunner.run(new ReplayOptions(clock.instant(), false, Set.of()));

            // Then
            assertThat(TestArticles.statusInDb(id)).isEqualTo("SCHEDULED");
        }

        @Test
        @DisplayName("글을 내리면서 파일도 비공개로 돌린다")
        void unpublish_publishedPost_makesFilesPrivate() {
            // Given
            long id = articles.create("복원된 글");
            StoredFile file = linkImage(id);
            articles.with(id, article -> publishing.change(article, PublishStatus.PUBLISHED));
            ReplayRecord record = createRecord(Publishing.REPLAY_UNPUBLISH, TestContentFeatures.ARTICLE, id,
                    Map.of("status", "HIDDEN"));

            // When
            inTransaction(() -> handlers.unpublish()
                    .apply(record));

            // Then
            assertThat(testFiles.reload(file)
                    .visibility()).isEqualTo(FileVisibility.PRIVATE);
        }

        @Test
        @DisplayName("상태 값을 읽을 수 없으면 더 닫힌 쪽(숨김)으로 내리고 그렇게 알린다")
        void unpublish_unreadableStatus_closesToHidden() {
            // Given
            long id = createPublished();
            ReplayRecord record = createRecord(Publishing.REPLAY_UNPUBLISH, TestContentFeatures.ARTICLE, id,
                    Map.of("status", "PUBLISHED"));

            // When
            ReplayResult result = inTransaction(() -> handlers.unpublish()
                    .apply(record));

            // Then
            assertThat(List.of(result.status()
                    .name(), String.valueOf(TestArticles.statusInDb(id))))
                    .containsExactly(ReplayStatus.APPLIED_CLOSED.name(), "HIDDEN");
        }

        @Test
        @DisplayName("이미 내린 글이면 건너뛴다(여러 번 실행해도 같다)")
        void unpublish_alreadyClosed_isSkipped() {
            // Given
            long id = articles.create("임시 글");
            ReplayRecord record = createRecord(Publishing.REPLAY_UNPUBLISH, TestContentFeatures.ARTICLE, id,
                    Map.of("status", "HIDDEN"));

            // When
            ReplayResult result = inTransaction(() -> handlers.unpublish()
                    .apply(record));

            // Then
            assertThat(result.status()).isEqualTo(ReplayStatus.SKIPPED);
        }

        @Test
        @DisplayName("등록되지 않은 종류의 기록은 건너뛴다")
        void unpublish_unknownType_isSkipped() {
            // Given
            ReplayRecord record = createRecord(Publishing.REPLAY_UNPUBLISH, "removed-feature", 1,
                    Map.of("status", "HIDDEN"));

            // When
            ReplayResult result = inTransaction(() -> handlers.unpublish()
                    .apply(record));

            // Then
            assertThat(result.status()).isEqualTo(ReplayStatus.SKIPPED);
        }
    }

    @Nested
    @DisplayName("trash 테스트")
    class TrashHandlerTest {

        @Test
        @DisplayName("공개돼 있는 글을 다시 휴지통으로 옮기고 내린다")
        void trash_publishedPost_isTrashedAndHidden() {
            // Given
            long id = createPublished();
            ReplayRecord record = createRecord(TrashOperations.REPLAY_TRASH, TestContentFeatures.ARTICLE, id, Map.of());

            // When
            inTransaction(() -> handlers.trash()
                    .apply(record));

            // Then
            assertThat(List.of(articles.visible(id), "HIDDEN".equals(TestArticles.statusInDb(id))))
                    .containsExactly(false, true);
        }
    }

    @Nested
    @DisplayName("purge 테스트")
    class PurgeHandlerTest {

        @Test
        @DisplayName("살아 있는 글을 다시 지우고 파일 연결을 푼다")
        void purge_restoredPost_isDeletedWithFileLinks() {
            // Given
            long id = articles.create("복원된 글");
            StoredFile file = linkImage(id);
            ReplayRecord record = createRecord(TrashOperations.REPLAY_PURGE, TestContentFeatures.ARTICLE, id, Map.of());

            // When
            inTransaction(() -> handlers.purge()
                    .apply(record));

            // Then
            assertThat(List.of(TestArticles.statusInDb(id) == null, files.find(file.id())
                    .isEmpty())).containsExactly(true, true);
        }

        @Test
        @DisplayName("없는 글이면 건너뛴다")
        void purge_missingPost_isSkipped() {
            // Given
            ReplayRecord record = createRecord(TrashOperations.REPLAY_PURGE, TestContentFeatures.ARTICLE, 987654,
                    Map.of());

            // When
            ReplayResult result = inTransaction(() -> handlers.purge()
                    .apply(record));

            // Then
            assertThat(result.status()).isEqualTo(ReplayStatus.SKIPPED);
        }
    }

    @Nested
    @DisplayName("trashDeadlines 테스트")
    class TrashDeadlinesTest {

        /** 백업 전에 휴지통에 넣은 글. 백업 뒤에 되살린 것은 복원으로 사라졌다. */
        private long createTrashed() {
            long id = articles.create("백업 뒤에 되살린 글");
            articles.with(id, trash::moveToTrash);
            return id;
        }

        private void restoreBackup() {
            replayRunner.run(new ReplayOptions(clock.instant(), false, Set.of()));
        }

        private List<Instant> purgeTimes() {
            AdminPrincipal admin = new AdminPrincipal(1, "editor", "편집자", 1, "콘텐츠 담당자", false,
                    Set.of(new AdminPermission(TestAdminFeatures.MENU, PermissionAction.DELETE)), null);
            return trash.list(admin, null)
                    .stream()
                    .map(TrashedItem::purgeAt)
                    .toList();
        }

        @Test
        @DisplayName("복원으로 휴지통에 돌아온 글은 보관 기간이 이미 지났어도 복원한 때부터 다시 잰 기간이 지나야 지운다")
        void finish_trashedPostPastRetention_isKeptForNewRetention() {
            // Given
            clock.set(nextSince());
            long id = createTrashed();
            clock.advance(Duration.ofDays(31));
            Instant restoredAt = clock.instant();

            // When
            restoreBackup();
            trash.purgeExpired();

            // Then
            assertThat(TestArticles.statusInDb(id)).isNotNull();
            assertThat(purgeTimes()).containsExactly(restoredAt.plus(trash.retention()));

            clock.set(restoredAt.plus(trash.retention())
                    .minusSeconds(1));
            trash.purgeExpired();
            assertThat(TestArticles.statusInDb(id)).isNotNull();

            clock.set(restoredAt.plus(trash.retention())
                    .plusSeconds(1));
            trash.purgeExpired();
            assertThat(TestArticles.statusInDb(id)).isNull();
        }

        @Test
        @DisplayName("복원한 뒤에 휴지통에 넣은 글은 넣은 때부터 잰다")
        void finish_postTrashedAfterRestore_countsFromTrashing() {
            // Given
            clock.set(nextSince());
            restoreBackup();
            clock.advance(Duration.ofDays(5));

            // When
            createTrashed();

            // Then
            assertThat(purgeTimes()).containsExactly(clock.instant()
                    .plus(trash.retention()));
        }

        @Test
        @DisplayName("백업 뒤에 영구 삭제한 글은 기간을 새로 재지 않고 다시 적용할 때 바로 지운다")
        void finish_postPurgedAfterBackup_isDeletedAtOnce() {
            // Given: 다시 적용 기록에 영구 삭제가 있고, 복원된 DB에는 휴지통에 든 채로 있다
            clock.set(nextSince());
            Instant since = clock.instant();
            long id = createTrashed();
            replayLogPurge(id);

            // When
            replayRunner.run(new ReplayOptions(since, false, Set.of()));

            // Then
            assertThat(TestArticles.statusInDb(id)).isNull();
        }

        private void replayLogPurge(long id) {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> replayLog.record(
                    TrashOperations.REPLAY_PURGE, ReplayTarget.of(TestContentFeatures.ARTICLE, id), Map.of()));
        }

        @Test
        @DisplayName("관리자는 새로 재는 기간을 기다리지 않고 바로 영구 삭제할 수 있다")
        void finish_adminPurge_deletesAtOnce() {
            // Given
            clock.set(nextSince());
            long id = createTrashed();
            restoreBackup();

            // When
            trash.purge(TestContentFeatures.ARTICLE, id);

            // Then
            assertThat(TestArticles.statusInDb(id)).isNull();
        }
    }

    @Nested
    @DisplayName("ownerVisibilitySync 테스트")
    class OwnerVisibilitySyncTest {

        @Test
        @DisplayName("글은 공개가 아닌데 파일 쪽에 공개로 남은 소유자를 비공개로 맞춘다")
        void finish_staleOwnerVisibility_isClosed() {
            // Given: 글의 상태만 SQL로 내려, 파일 쪽 값이 어긋난 상태를 만든다
            long id = articles.create("복원된 글");
            StoredFile file = linkImage(id);
            articles.with(id, article -> publishing.change(article, PublishStatus.PUBLISHED));
            TestArticles.db()
                    .sql("UPDATE site.test_article SET status = 'HIDDEN' WHERE id = :id")
                    .param("id", id)
                    .update();

            // When
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> handlers.ownerVisibilitySync()
                    .finish(new ReplayReport(false, List.of(), List.of(), List.of())));

            // Then
            assertThat(testFiles.reload(file)
                    .visibility()).isEqualTo(FileVisibility.PRIVATE);
        }
    }
}
