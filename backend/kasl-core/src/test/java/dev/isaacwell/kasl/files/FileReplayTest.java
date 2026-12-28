package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.internal.StorageKeys;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayReport;
import dev.isaacwell.kasl.replay.ReplayResult;
import dev.isaacwell.kasl.replay.ReplayStatus;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.replay.ReplayFinisher;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RecordingCachePurger;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestFileFeatures;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 파일 영역의 다시 적용 처리기와 마무리 작업 ({@code docs/recipes/README.md} "다시 적용 기록").
 *
 * <p>
 * 복원된 DB에는 백업 뒤에 지운 파일이 다시 살아 있다. 테스트는 "살아 있는 파일"을 만든 뒤 기록을 처리기에 넘겨 그 상태를 흉내 낸다. 실행기처럼 기록마다 트랜잭션을 연다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class FileReplayTest {

    private static final Owner POST = Owner.of(TestFileFeatures.POST, 61);

    private static final String ROLE = "attachment";

    @Autowired
    private List<ReplayHandler> handlers;

    @Autowired
    private List<ReplayFinisher> finishers;

    @Autowired
    private StoredFiles files;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private RecordingCachePurger purger;

    @Autowired
    private MutableClock clock;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void cleanUp() {
        FileTestSupport.cleanUp();
        clock.reset();
        purger.clear();
    }

    private ReplayRecord createRecord(String kind, String fileId, Map<String, Object> payload) {
        return new ReplayRecord(clock.instant(), "app-test", 1, kind,
                new ReplayTarget(StoredFileOperations.TARGET_FILE, fileId),
                "app-test-1", payload);
    }

    /** 실행기처럼 그 종류의 처리기를 트랜잭션 안에서 부른다. */
    private ReplayResult apply(ReplayRecord record) {
        ReplayHandler handler = handlers.stream()
                .filter(candidate -> candidate.kind()
                        .equals(record.kind()))
                .findFirst()
                .orElseThrow();
        ReplayResult result = new TransactionTemplate(transactionManager).execute(status -> handler.apply(record));
        if (result == null) {
            throw new IllegalStateException("처리기가 결과를 반환하지 않았습니다");
        }
        return result;
    }

    private ReplayFinisher finisher(String name) {
        return finishers.stream()
                .filter(candidate -> candidate.name()
                        .equals(name))
                .findFirst()
                .orElseThrow();
    }

    @Nested
    @DisplayName("file.delete 처리기 테스트")
    class FileDeleteTest {

        @Test
        @DisplayName("복원으로 되살아난 임시 파일을 다시 지운다")
        void apply_restoredFile_deletesAgain() {
            // Given
            StoredFile file = testFiles.uploadDocument();
            ReplayRecord record = createRecord(StoredFileOperations.REPLAY_FILE_DELETE, file.id(),
                    Map.of("storageKeys", List.of(file.storageKey())));

            // When
            ReplayResult result = apply(record);

            // Then
            assertThat(List.of(result.status() == ReplayStatus.APPLIED, files.find(file.id())
                    .isPresent(), testFiles.stored(file))).containsExactly(true, false, false);
        }

        @Test
        @DisplayName("복원된 DB에 연결이 남아 있으면 연결째 지우고 더 닫힌 쪽으로 처리했다고 알린다")
        void apply_restoredFileWithLinks_deletesWithLinksAndReportsClosed() {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);
            ReplayRecord record = createRecord(StoredFileOperations.REPLAY_FILE_DELETE, file.id(),
                    Map.of("storageKeys", List.of(file.storageKey())));

            // When
            ReplayResult result = apply(record);

            // Then
            assertThat(List.of(result.status() == ReplayStatus.APPLIED_CLOSED, files.links(POST)
                    .isEmpty())).containsExactly(true, true);
        }

        @Test
        @DisplayName("이미 없는 파일은 건너뛴다(여러 번 실행해도 같다)")
        void apply_alreadyDeleted_skips() {
            // Given
            StoredFile file = testFiles.uploadDocument();
            ReplayRecord record = createRecord(StoredFileOperations.REPLAY_FILE_DELETE, file.id(),
                    Map.of("storageKeys", List.of(file.storageKey())));
            apply(record);

            // When
            ReplayResult result = apply(record);

            // Then
            assertThat(result.status()).isEqualTo(ReplayStatus.SKIPPED);
        }

        @Test
        @DisplayName("기록의 저장 경로가 업로드 폴더 밖을 가리켜도 그 파일은 건드리지 않는다")
        void apply_payloadWithPathOutsideRoot_skips() {
            // Given
            ReplayRecord record = createRecord(StoredFileOperations.REPLAY_FILE_DELETE, StorageKeys.newFileId(),
                    Map.of("storageKeys", List.of("../../etc/passwd")));

            // When
            ReplayResult result = apply(record);

            // Then
            assertThat(result.status()).isEqualTo(ReplayStatus.SKIPPED);
        }
    }

    @Nested
    @DisplayName("file.quarantine 처리기 테스트")
    class FileQuarantineReplayTest {

        @Test
        @DisplayName("복원으로 다시 열린 파일을 다시 격리한다")
        void apply_restoredFile_quarantinesAgain() {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);
            ReplayRecord record = createRecord(FileQuarantine.REPLAY_FILE_QUARANTINE, file.id(),
                    Map.of("signature", "Win.Trojan.Example-1"));

            // When
            apply(record);

            // Then
            assertThat(testFiles.reload(file)).extracting(StoredFile::quarantined, StoredFile::visibility)
                    .containsExactly(true, FileVisibility.PRIVATE);
        }

        @Test
        @DisplayName("이미 격리된 파일은 건너뛴다")
        void apply_alreadyQuarantined_skips() {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);
            ReplayRecord record = createRecord(FileQuarantine.REPLAY_FILE_QUARANTINE, file.id(), Map.of());
            apply(record);

            // When
            ReplayResult result = apply(record);

            // Then
            assertThat(result.status()).isEqualTo(ReplayStatus.SKIPPED);
        }
    }

    @Nested
    @DisplayName("마무리 작업 테스트")
    class FinisherTest {

        @Test
        @DisplayName("공개 상태 재계산은 연결과 어긋난 값을 바로잡는다")
        void finish_visibilityRecalculation_fixesStaleVisibility() {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);
            FileTestSupport.db()
                    .sql("UPDATE kasl.file SET visibility = 'PUBLIC' WHERE public_id = :id")
                    .param("id", file.id())
                    .update();

            // When
            finisher("file-visibility-recalculate").finish(new ReplayReport(false, List.of(), List.of(), List.of()));

            // Then
            assertThat(testFiles.reload(file)
                    .visibility()).isEqualTo(FileVisibility.PRIVATE);
        }

        @Test
        @DisplayName("캐시 퍼지 마무리는 캐시 전체를 지운다")
        void finish_cachePurge_purgesEverything() {
            // Given
            ReplayReport report = new ReplayReport(false, List.of(), List.of(), List.of());

            // When
            finisher("cache-purge").finish(report);

            // Then
            assertThat(purger.purgeAllCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("공개 상태 재계산이 전체 캐시 퍼지보다 먼저 돈다")
        void finishers_order_recalculationBeforeCachePurge() {
            // Given
            List<String> names = finishers.stream()
                    .map(ReplayFinisher::name)
                    .toList();

            // When
            int recalculation = names.indexOf("file-visibility-recalculate");

            // Then
            assertThat(recalculation).isBetween(0, names.indexOf("cache-purge") - 1);
        }
    }
}
