package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.files.UploadRejectedException.Reason;
import dev.isaacwell.kasl.files.internal.DocumentRules;
import dev.isaacwell.kasl.files.internal.FileAuditAction;
import dev.isaacwell.kasl.files.internal.FileRepository;
import dev.isaacwell.kasl.files.internal.LocalFileStore;
import dev.isaacwell.kasl.files.internal.UploadBlockAlerts;
import dev.isaacwell.kasl.test.FakeMalwareScanner;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 이미지 올리기의 기본 구조: 이미지 처리 단계({@link ImageIngest})를 끼우면 검사 → 처리 → 보관본과 사본 저장이 이어진다.
 *
 * <p>
 * 실제 처리(imaging)는 여기서 다루지 않는다. 처리 단계 대신 정해 둔 결과를 돌려주는 구현을 끼운다(앱은 픽셀을 디코딩하지 않는다).
 */
@KaslIntegrationTest(classes = TestApplication.class)
@Import(FileImageUploadTest.IngestConfiguration.class)
class FileImageUploadTest {

    private static final byte[] ORIGINAL = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4};

    @Autowired
    private FileUploads uploads;

    @Autowired
    private StoredFileOperations files;

    @Autowired
    private FileStore store;

    @Autowired
    private RecordingIngest ingest;

    @Autowired
    private FakeMalwareScanner scanner;

    @Autowired
    private MutableClock clock;

    @Autowired
    private FileRepository repository;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private UploadBlockAlerts blockAlerts;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @TestConfiguration(proxyBeanMethods = false)
    static class IngestConfiguration {

        @Bean
        RecordingIngest recordingIngest() {
            return new RecordingIngest();
        }
    }

    /** 원본을 그대로 보관본으로, 앞의 네 바이트를 사본으로 돌려주는 처리 단계. 불린 횟수를 센다. */
    static class RecordingIngest implements ImageIngest {

        private final AtomicInteger calls = new AtomicInteger();

        @Override
        public boolean accepts() {
            return true;
        }

        @Override
        public IngestedImage ingest(Request request) {
            calls.incrementAndGet();
            try {
                byte[] original = Files.readAllBytes(request.original());
                Path archive = Files.write(request.temp()
                        .createTempFile(), original);
                Path variant = Files.write(request.temp()
                        .createTempFile(), new byte[]{original[0], original[1], original[2], original[3]});
                return new IngestedImage(new Rendition(null, archive, "image/jpeg", 1520, 1000),
                        List.of(new Rendition("960", variant, "image/jpeg", 960, 632)));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    @BeforeEach
    void cleanUp() {
        FileTestSupport.cleanUp();
        clock.reset();
        scanner.reset();
        ingest.calls.set(0);
    }

    /** 검사기가 불리면 업로드 임시 폴더의 파일을 지우고(서버 백신), 다 읽고 깨끗하다고 답하는 검사기. */
    private MalwareScanner createTempDeletingScanner() {
        Path temp = ((LocalFileStore) store).root()
                .resolve(LocalFileStore.TEMP_DIRECTORY);
        return content -> {
            try (Stream<Path> entries = Files.list(temp)) {
                for (Path file : entries.toList()) {
                    Files.delete(file);
                }
                content.transferTo(OutputStream.nullOutputStream());
            } catch (IOException e) {
                return ScanResult.unavailable("내용을 읽을 수 없음");
            }
            return ScanResult.clean();
        };
    }

    private static FileUploads.Upload createUpload(byte[] content) {
        return FileUploads.Upload.of("행사 사진.jpg", content, 7L);
    }

    @Nested
    @DisplayName("uploadImage 테스트")
    class UploadImageTest {

        @Test
        @DisplayName("처리 단계가 돌려준 보관본을 이미지 파일로 저장한다")
        void uploadImage_ingested_storesArchiveAsImageFile() {
            // Given
            FileUploads.Upload upload = createUpload(ORIGINAL);

            // When
            StoredFile file = uploads.uploadImage(upload, "content", "행사 사진");

            // Then
            assertThat(files.find(file.id())).get()
                    .extracting(StoredFile::kind, StoredFile::contentType, StoredFile::width, StoredFile::height,
                            StoredFile::defaultAlt, StoredFile::storageKey)
                    .containsExactly(FileKind.IMAGE, "image/jpeg", 1520, 1000, "행사 사진",
                            "2026/01/" + file.id() + "/image.jpg");
        }

        @Test
        @DisplayName("사본은 같은 폴더에 사본 이름으로 저장하고 file_variant에 적는다")
        void uploadImage_ingested_storesVariants() {
            // Given
            FileUploads.Upload upload = createUpload(ORIGINAL);

            // When
            StoredFile file = uploads.uploadImage(upload, "content", null);

            // Then
            assertThat(files.variants(file.id()))
                    .containsExactly(new FileVariant("960", "2026/01/" + file.id() + "/960.jpg", 960, 632, 4));
        }

        @Test
        @DisplayName("보관본과 사본의 내용이 저장소에 들어간다")
        void uploadImage_ingested_writesRenditionsToStore() {
            // Given
            FileUploads.Upload upload = createUpload(ORIGINAL);

            // When
            StoredFile file = uploads.uploadImage(upload, "content", null);

            // Then
            assertThat(List.of(store.exists(file.storageKey()), store.exists("2026/01/" + file.id() + "/960.jpg")))
                    .containsExactly(true, true);
        }

        @Test
        @DisplayName("탐지된 원본은 이미지 처리 단계에 넘기지 않는다(imaging보다 검사가 먼저)")
        void uploadImage_eicar_rejectedBeforeIngest() {
            // Given
            FileUploads.Upload upload = createUpload(FakeMalwareScanner.eicar());

            // When & Then
            assertThatThrownBy(() -> uploads.uploadImage(upload, "content", null))
                    .isInstanceOfSatisfying(UploadRejectedException.class,
                            e -> assertThat(List.of(e.reason()
                                    .code(), String.valueOf(ingest.calls.get()))).containsExactly("blocked", "0"));
        }

        @Test
        @DisplayName("검사 중에 서버 백신이 임시 파일을 지우면 이미지 처리 단계에 넘기지 않고 차단으로 거부한다")
        void uploadImage_tempRemovedByHostAntivirus_rejectedBeforeIngest() {
            // Given
            FileUploads interfered = new FileUploads(store, createTempDeletingScanner(), ingest, repository,
                    auditLog, blockAlerts, transactionManager, clock,
                    new DocumentRules(List.of(), new FileOwnerTypes(List.of()), 64 * 1024, false), 64 * 1024,
                    () -> null);
            FileUploads.Upload upload = createUpload(ORIGINAL);

            // When & Then
            assertThatThrownBy(() -> interfered.uploadImage(upload, "content", null))
                    .isInstanceOfSatisfying(UploadRejectedException.class,
                            e -> assertThat(List.of(e.reason()
                                    .code(), String.valueOf(ingest.calls.get()),
                                    String.valueOf(FileTestSupport
                                            .auditDetails(FileAuditAction.UPLOAD_BLOCKED, "cause"))))
                                    .containsExactly("blocked", "0", "[removed]"));
        }

        @Test
        @DisplayName("검사기가 응답하지 않으면 이미지도 받지 않는다")
        void uploadImage_scannerUnavailable_rejects() {
            // Given
            scanner.unavailable(true);
            FileUploads.Upload upload = createUpload(ORIGINAL);

            // When & Then
            assertThatThrownBy(() -> uploads.uploadImage(upload, "content", null))
                    .isInstanceOfSatisfying(UploadRejectedException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.SCAN_UNAVAILABLE));
        }
    }
}
