package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.internal.FileAuditAction;
import dev.isaacwell.kasl.files.internal.FileConsistency.Report;
import dev.isaacwell.kasl.files.internal.FileConsistency;
import dev.isaacwell.kasl.files.internal.LocalFileStore;
import dev.isaacwell.kasl.files.internal.StorageKeys;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestFileFeatures;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 매일 하는 일관성 점검: 디스크에만 있는 파일, DB에만 있는 파일.
 *
 * <p>
 * 다른 테스트 클래스와 저장소를 함께 쓰지 않게 따로 띄운다(DB는 테스트마다 비우지만 디스크는 남는다).
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.ops-alert.recipients=ops@example.org")
class FileConsistencyTest {

    private static final Owner POST = Owner.of(TestFileFeatures.POST, 81);

    @Autowired
    private FileConsistency consistency;

    @Autowired
    private FileStore store;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() throws IOException {
        FileTestSupport.cleanUp();
        clock.reset();
        // 앞 테스트가 디스크에 남긴 파일을 치운다.
        store.forEach(object -> {
            try {
                Files.deleteIfExists(root().resolve(object.key()));
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private Path root() {
        return ((LocalFileStore) store).root();
    }

    /** DB에 없는 파일을 저장소에 직접 놓는다. 쓴 시각을 정할 수 있다. */
    private String createStrayFile(Instant modifiedAt) throws IOException {
        String key = "2026/01/" + StorageKeys.newFileId() + "/file.pdf";
        Path path = root().resolve(key);
        Files.createDirectories(path.getParent());
        Files.writeString(path, "stray");
        Files.setLastModifiedTime(path, FileTime.from(modifiedAt));
        return key;
    }

    @Nested
    @DisplayName("check 테스트")
    class CheckTest {

        @Test
        @DisplayName("저장소와 DB가 맞으면 어긋난 것이 없다고 보고한다")
        void check_consistentStore_reportsNothing() {
            // Given
            testFiles.uploadAndLink(POST, "attachment");

            // When
            Report report = consistency.check();

            // Then
            assertThat(report.consistent()).isTrue();
        }

        @Test
        @DisplayName("DB에 없는데 디스크에 있는 오래된 파일을 찾는다")
        void check_strayFileOnDisk_reportsDiskOnly() throws IOException {
            // Given
            String key = createStrayFile(clock.instant()
                    .minus(Duration.ofHours(2)));

            // When
            Report report = consistency.check();

            // Then
            assertThat(report.diskOnly()).containsExactly(key);
        }

        @Test
        @DisplayName("방금 쓴 파일은 올리는 중일 수 있어 디스크에만 있어도 보고하지 않는다")
        void check_freshFileOnDisk_ignored() throws IOException {
            // Given
            createStrayFile(clock.instant()
                    .minus(Duration.ofMinutes(5)));

            // When
            Report report = consistency.check();

            // Then
            assertThat(report.diskOnly()).isEmpty();
        }

        @Test
        @DisplayName("DB에는 있는데 디스크에 없는 파일을 찾는다")
        void check_fileMissingOnDisk_reportsDatabaseOnly() throws IOException {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, "attachment");
            Files.delete(root().resolve(file.storageKey()));

            // When
            Report report = consistency.check();

            // Then
            assertThat(report.databaseOnly()).containsExactly(file.storageKey());
        }

        @Test
        @DisplayName("점검은 아무것도 지우지 않는다")
        void check_strayFileOnDisk_keepsFile() throws IOException {
            // Given
            String key = createStrayFile(clock.instant()
                    .minus(Duration.ofHours(2)));

            // When
            consistency.check();

            // Then
            assertThat(root().resolve(key)).exists();
        }

        @Test
        @DisplayName("결과를 감사 로그에 남긴다")
        void check_strayFileOnDisk_recordsAudit() throws IOException {
            // Given
            createStrayFile(clock.instant()
                    .minus(Duration.ofHours(2)));

            // When
            consistency.check();

            // Then
            assertThat(FileTestSupport.auditDetails(FileAuditAction.CONSISTENCY_CHECK, "disk_only"))
                    .containsExactly("1");
        }

        @Test
        @DisplayName("어긋난 것이 있으면 운영 알림 메일을 넣는다")
        void check_inconsistent_enqueuesOpsAlert() throws IOException {
            // Given
            createStrayFile(clock.instant()
                    .minus(Duration.ofHours(2)));

            // When
            consistency.check();

            // Then
            assertThat(FileTestSupport.outboxCount("ops.file-consistency")).isEqualTo(1);
        }

        @Test
        @DisplayName("어긋난 것이 없으면 알림 메일을 넣지 않는다")
        void check_consistent_doesNotAlert() {
            // Given
            testFiles.uploadAndLink(POST, "attachment");

            // When
            consistency.check();

            // Then
            assertThat(FileTestSupport.outboxCount("ops.file-consistency")).isZero();
        }
    }
}
