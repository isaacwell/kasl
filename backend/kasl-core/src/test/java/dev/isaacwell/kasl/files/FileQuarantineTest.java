package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.files.internal.FileAuditAction;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RecordingCachePurger;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestFileFeatures;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.FileSystemUtils;

/**
 * 야간 전체 검사에서 탐지된 업로드 파일의 격리와 오탐 해제.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.ops-alert.recipients=ops@example.org")
class FileQuarantineTest {

    private static final Owner POST = Owner.of(TestFileFeatures.POST, 41);

    private static final String ROLE = "attachment";

    private static final String SIGNATURE = "Win.Trojan.Example-1";

    private static final Path STATUS_DIR = createStatusDir();

    @Autowired
    private FileQuarantine quarantine;

    @Autowired
    private StoredFiles files;

    @Autowired
    private MediaUrls mediaUrls;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private RecordingCachePurger purger;

    @Autowired
    private MutableClock clock;

    @DynamicPropertySource
    static void statusDir(DynamicPropertyRegistry registry) {
        registry.add("kasl.status.dir", STATUS_DIR::toString);
    }

    private static Path createStatusDir() {
        try {
            return Files.createTempDirectory("kasl-status-");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 클래스가 만든 임시 폴더를 지운다(클래스 단위 설정 값이라 @TempDir로 둘 수 없다). */
    @AfterAll
    static void deleteTempDir() throws IOException {
        FileSystemUtils.deleteRecursively(STATUS_DIR);
    }

    @BeforeEach
    void cleanUp() throws IOException {
        FileTestSupport.cleanUp();
        clock.reset();
        purger.clear();
        Files.deleteIfExists(STATUS_DIR.resolve("malware-scan.json"));
    }

    /** 전체 검사의 결과 파일을 쓴다. 탐지 경로는 사이트 폴더 기준이다. */
    private static void writeScanResult(String finishedAt, String... detectedPaths) throws IOException {
        StringBuilder detections = new StringBuilder();
        for (String path : detectedPaths) {
            if (!detections.isEmpty()) {
                detections.append(", ");
            }
            detections.append("{ \"path\": \"")
                    .append(path)
                    .append("\", \"signature\": \"")
                    .append(SIGNATURE)
                    .append("\" }");
        }
        Files.writeString(STATUS_DIR.resolve("malware-scan.json"), """
                {
                  "schema": 1,
                  "job": "malware-scan",
                  "started_at": "2026-01-01T01:00:00+09:00",
                  "finished_at": "%s",
                  "result": "failed",
                  "message": "탐지 있음",
                  "details": { "signature_version": "27500", "scanned_files": 1200, "detections": [%s] }
                }
                """.formatted(finishedAt, detections));
    }

    @Nested
    @DisplayName("applyScanResult 테스트")
    class ApplyScanResultTest {

        @Test
        @DisplayName("탐지 경로가 uploads/ 아래이면 그 저장 경로의 파일을 격리한다")
        void applyScanResult_detectionUnderUploads_quarantinesFile() throws IOException {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);
            writeScanResult("2026-01-01T02:10:00+09:00", "uploads/" + file.storageKey());

            // When
            quarantine.applyScanResult();

            // Then
            assertThat(testFiles.reload(file)
                    .quarantined()).isTrue();
        }

        @Test
        @DisplayName("격리된 파일은 공개 글에 연결돼 있어도 비공개로 고정된다")
        void applyScanResult_publicFile_becomesPrivate() throws IOException {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);
            writeScanResult("2026-01-01T02:10:00+09:00", "uploads/" + file.storageKey());

            // When
            quarantine.applyScanResult();

            // Then
            assertThat(testFiles.reload(file)
                    .visibility()).isEqualTo(FileVisibility.PRIVATE);
        }

        @Test
        @DisplayName("격리하면 그 주소를 캐시에서 지운다")
        void applyScanResult_publicFile_purgesCache() throws IOException {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);
            writeScanResult("2026-01-01T02:10:00+09:00", "uploads/" + file.storageKey());

            // When
            quarantine.applyScanResult();

            // Then
            assertThat(purger.urls()).containsExactly(mediaUrls.url(file.storageKey()));
        }

        @Test
        @DisplayName("격리는 탐지 이름과 함께 감사 로그에 남는다")
        void applyScanResult_detection_recordsAudit() throws IOException {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);
            writeScanResult("2026-01-01T02:10:00+09:00", "uploads/" + file.storageKey());

            // When
            quarantine.applyScanResult();

            // Then
            assertThat(FileTestSupport.auditDetails(FileAuditAction.QUARANTINE, "signature"))
                    .containsExactly(SIGNATURE);
        }

        @Test
        @DisplayName("운영 알림 메일에 파일 id, 탐지 이름, 어느 글에 쓰였는지를 담는다")
        void applyScanResult_detection_enqueuesOpsAlertWithUsage() throws IOException {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);
            writeScanResult("2026-01-01T02:10:00+09:00", "uploads/" + file.storageKey());

            // When
            quarantine.applyScanResult();

            // Then
            assertThat(FileTestSupport.outboxBodies("ops.malware-quarantine")).singleElement()
                    .asString()
                    .contains(file.id(), SIGNATURE, POST.toString());
        }

        @Test
        @DisplayName("파일은 지우지 않는다(오탐일 수 있다)")
        void applyScanResult_detection_keepsFileOnDisk() throws IOException {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);
            writeScanResult("2026-01-01T02:10:00+09:00", "uploads/" + file.storageKey());

            // When
            quarantine.applyScanResult();

            // Then
            assertThat(testFiles.stored(file)).isTrue();
        }

        @Test
        @DisplayName("같은 결과를 다시 읽어도 이미 격리한 파일은 다시 알리지 않는다")
        void applyScanResult_sameResultTwice_alertsOnce() throws IOException {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);
            writeScanResult("2026-01-01T02:10:00+09:00", "uploads/" + file.storageKey());
            quarantine.applyScanResult();

            // When
            List<StoredFile> second = quarantine.applyScanResult();

            // Then
            assertThat(List.of(second.size(), FileTestSupport.outboxCount("ops.malware-quarantine")))
                    .containsExactly(0, 1);
        }

        @Test
        @DisplayName("절대 경로로 온 탐지도 /uploads/ 뒤를 저장 경로로 읽는다")
        void applyScanResult_absolutePath_quarantinesFile() throws IOException {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);
            writeScanResult("2026-01-01T02:10:00+09:00", "/srv/demo/uploads/" + file.storageKey());

            // When
            List<StoredFile> quarantined = quarantine.applyScanResult();

            // Then
            assertThat(quarantined).extracting(StoredFile::id)
                    .containsExactly(file.id());
        }

        @Test
        @DisplayName("업로드 폴더 밖의 탐지와 모양이 틀린 경로는 건너뛴다")
        void applyScanResult_detectionOutsideUploads_ignored() throws IOException {
            // Given
            testFiles.uploadPublic(POST, ROLE);
            writeScanResult("2026-01-01T02:10:00+09:00", "home/kasl/malware.bin", "uploads/../db/base/1",
                    "uploads/2026/01/not-a-file-id/file.pdf");

            // When
            List<StoredFile> quarantined = quarantine.applyScanResult();

            // Then
            assertThat(quarantined).isEmpty();
        }

        @Test
        @DisplayName("결과 파일이 없으면 아무 일도 하지 않는다")
        void applyScanResult_noStatusFile_doesNothing() {
            // Given
            testFiles.uploadPublic(POST, ROLE);

            // When
            List<StoredFile> quarantined = quarantine.applyScanResult();

            // Then
            assertThat(quarantined).isEmpty();
        }
    }

    @Nested
    @DisplayName("quarantine 테스트")
    class QuarantineTest {

        @Test
        @DisplayName("격리된 파일은 새로 연결할 수 없다")
        void quarantine_thenLink_fails() {
            // Given
            StoredFile file = testFiles.uploadDocument();
            quarantine.quarantine(file.id(), SIGNATURE);

            // When & Then
            assertThatThrownBy(() -> files.link(POST, ROLE, List.of(file.id())))
                    .isInstanceOf(InvalidInputException.class);
        }
    }
}
