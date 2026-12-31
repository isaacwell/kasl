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
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.status.OpsAlerts;
import dev.isaacwell.kasl.test.FakeImageProcessor;
import dev.isaacwell.kasl.test.FakeMalwareScanner;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.test.TestImages;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 문서 올리기: 1차 검사, 악성프로그램 검사, 저장.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = {"kasl.files.document-max-size=64KB",
        "kasl.ops-alert.recipients=ops@example.org,client@example.org"})
class FileUploadsTest {

    @Autowired
    private FileUploads uploads;

    @Autowired
    private StoredFiles files;

    @Autowired
    private FileStore store;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private FakeMalwareScanner scanner;

    @Autowired
    private MutableClock clock;

    @Autowired
    private FakeImageProcessor imaging;

    @Autowired
    private ImageIngest imageIngest;

    @Autowired
    private FileRepository repository;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private UploadBlockAlerts blockAlerts;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MailComposer composer;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void cleanUp() {
        FileTestSupport.cleanUp();
        clock.reset();
        scanner.reset();
        imaging.reset();
    }

    /** OLE2 복합 문서의 머리만 있는 내용. 형식 검사를 지나 검사기로 간다. */
    private static final byte[] OLE2_DOCUMENT = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1,
            0x1A, (byte) 0xE1, 0, 0, 0, 0};

    private static byte[] createEicarDocument() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.writeBytes("%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII));
        bytes.writeBytes(FakeMalwareScanner.eicar());
        return bytes.toByteArray();
    }

    private static byte[] createZip() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("a.txt"));
            zip.write('a');
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }

    /** 검사기가 불리면 업로드 임시 폴더({@code .tmp/})의 파일에 무엇인가를 하고, 다 읽고 깨끗하다고 답하는 검사기(서버 백신이 끼어드는 상황). */
    private MalwareScanner createInterferingScanner(Consumer<Path> action) {
        Path temp = ((LocalFileStore) store).root()
                .resolve(LocalFileStore.TEMP_DIRECTORY);
        return content -> {
            action.accept(temp);
            try {
                content.transferTo(OutputStream.nullOutputStream());
            } catch (IOException e) {
                return ScanResult.unavailable("내용을 읽을 수 없음");
            }
            return ScanResult.clean();
        };
    }

    /** 앱의 빈으로 만들되 검사기만 바꾼 업로드 서비스. */
    private FileUploads createUploads(MalwareScanner malwareScanner) {
        return new FileUploads(store, malwareScanner, imageIngest, repository, auditLog, blockAlerts,
                transactionManager, clock,
                new DocumentRules(List.of(), new FileOwnerTypes(List.of()), 64 * 1024, false), 64 * 1024,
                () -> null);
    }

    /** 운영 알림을 받는 사람이 없는 사이트의 업로드 서비스. */
    private FileUploads createUploadsWithoutRecipients() {
        UploadBlockAlerts noRecipients = new UploadBlockAlerts(jdbcClient, new OpsAlerts(outbox, composer, List.of()),
                auditLog, transactionManager, clock);
        return new FileUploads(store, scanner, imageIngest, repository, auditLog, noRecipients, transactionManager,
                clock, new DocumentRules(List.of(), new FileOwnerTypes(List.of()), 64 * 1024, false), 64 * 1024,
                () -> null);
    }

    /** 알림 대기열에 쌓인 업로드 차단의 탐지한 곳, 원인, 탐지 이름, 임시 파일 이름을 넣은 순서로. */
    private static List<String> pendingAlerts() {
        return FileTestSupport.db()
                .sql("""
                        SELECT detected_by || ' ' || coalesce(cause, '-') || ' ' || coalesce(signature, '-') || ' '
                               || coalesce(temp_name, '-')
                          FROM kasl.file_upload_block_alert ORDER BY id
                        """)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    private static void deleteTempFiles(Path directory) {
        forEachTempFile(directory, Files::delete);
    }

    private static void overwriteTempFiles(Path directory) {
        forEachTempFile(directory, file -> Files.write(file, new byte[(int) Files.size(
                file)]));
    }

    private interface FileAction {

        void apply(Path file) throws IOException;
    }

    private static void forEachTempFile(Path directory, FileAction action) {
        try (Stream<Path> entries = Files.list(directory)) {
            for (Path file : entries.toList()) {
                action.apply(file);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Reason rejectionOf(FileUploads target, String name, byte[] content) {
        try {
            target.uploadDocument(FileUploads.Upload.of(name, content, 7L));
        } catch (UploadRejectedException e) {
            return e.reason();
        }
        throw new AssertionError("업로드가 거부되지 않았습니다. 거부돼야 합니다");
    }

    /** 저장소에 있는 파일의 저장 경로 전부. */
    private List<String> storedKeys() throws IOException {
        List<String> keys = new ArrayList<>();
        store.forEach(object -> keys.add(object.key()));
        return keys;
    }

    private Reason rejectionOf(String name, byte[] content) {
        try {
            testFiles.uploadDocument(name, content, 7L);
        } catch (UploadRejectedException e) {
            return e.reason();
        }
        throw new AssertionError("업로드가 거부되지 않았습니다. 거부돼야 합니다");
    }

    @Nested
    @DisplayName("uploadDocument 테스트")
    class UploadDocumentTest {

        @Test
        @DisplayName("검사를 통과한 문서는 임시 상태(비공개, 연결 없음)로 저장된다")
        void uploadDocument_cleanPdf_storesPrivateTemporaryFile() {
            // Given
            byte[] content = testFiles.pdf();

            // When
            StoredFile file = testFiles.uploadDocument("2026년 안내문.pdf", content, 7L);

            // Then
            assertThat(files.find(file.id())).get()
                    .extracting(StoredFile::kind, StoredFile::originalName, StoredFile::contentType,
                            StoredFile::sizeBytes, StoredFile::visibility, StoredFile::uploadedBy)
                    .containsExactly(FileKind.DOCUMENT, "2026년 안내문.pdf", "application/pdf", (long) content.length,
                            FileVisibility.PRIVATE, 7L);
        }

        @Test
        @DisplayName("저장 경로는 yyyy/mm/{파일 id}/file.pdf이고 원래 파일명이 들어가지 않는다")
        void uploadDocument_cleanPdf_usesStorageKeyWithoutOriginalName() {
            // Given
            byte[] content = testFiles.pdf();

            // When
            StoredFile file = testFiles.uploadDocument("../../급여 명세.pdf", content, 7L);

            // Then
            assertThat(file.storageKey()).isEqualTo("2026/01/" + file.id() + "/file.pdf");
        }

        @Test
        @DisplayName("올린 내용이 저장소에 그대로 들어간다")
        void uploadDocument_cleanPdf_writesContentToStore() throws IOException {
            // Given
            byte[] content = testFiles.pdf();

            // When
            StoredFile file = testFiles.uploadDocument("안내문.pdf", content, 7L);

            // Then
            try (InputStream stored = store.open(file.storageKey())) {
                assertThat(stored.readAllBytes()).isEqualTo(content);
            }
        }

        @Test
        @DisplayName("파일 이름에 붙어 온 경로는 떼고 이름만 남긴다")
        void uploadDocument_nameWithPath_keepsBaseName() {
            // Given
            byte[] content = testFiles.pdf();

            // When
            StoredFile file = testFiles.uploadDocument("C:\\Users\\kim\\Desktop\\안내문.pdf", content, 7L);

            // Then
            assertThat(file.originalName()).isEqualTo("안내문.pdf");
        }

        @Test
        @DisplayName("올리기는 감사 로그에 남는다")
        void uploadDocument_cleanPdf_recordsAudit() {
            // Given
            byte[] content = testFiles.pdf();

            // When
            testFiles.uploadDocument("안내문.pdf", content, 7L);

            // Then
            assertThat(FileTestSupport.auditDetails(FileAuditAction.UPLOAD, "kind")).containsExactly("DOCUMENT");
        }

        @Test
        @DisplayName("EICAR 테스트 문자열이 든 파일은 차단으로 거부한다")
        void uploadDocument_eicar_rejectsAsBlocked() {
            // Given
            byte[] content = createEicarDocument();

            // When
            Reason reason = rejectionOf("안내문.pdf", content);

            // Then
            assertThat(reason).isEqualTo(Reason.BLOCKED);
        }

        @Test
        @DisplayName("탐지된 파일은 저장소와 DB 어디에도 남지 않는다")
        void uploadDocument_eicar_storesNothing() throws IOException {
            // Given
            byte[] content = createEicarDocument();
            List<String> before = storedKeys();

            // When
            rejectionOf("안내문.pdf", content);

            // Then
            assertThat(List.of(storedKeys().equals(before), FileTestSupport.fileCount() == 0))
                    .containsExactly(true, true);
        }

        @Test
        @DisplayName("탐지는 탐지 이름과 함께 감사 로그에 남는다")
        void uploadDocument_eicar_recordsAuditWithSignature() {
            // Given
            byte[] content = createEicarDocument();

            // When
            rejectionOf("안내문.pdf", content);

            // Then
            assertThat(FileTestSupport.auditDetails(FileAuditAction.UPLOAD_BLOCKED, "signature"))
                    .containsExactly(EicarOnlyScanner.SIGNATURE);
        }

        @Test
        @DisplayName("검사기의 탐지는 감사 로그에 검사기가 탐지한 것으로 남는다")
        void uploadDocument_eicar_recordsDetectedByScanner() {
            // Given
            byte[] content = createEicarDocument();

            // When
            rejectionOf("안내문.pdf", content);

            // Then
            assertThat(FileTestSupport.auditDetails(FileAuditAction.UPLOAD_BLOCKED, "detected_by"))
                    .containsExactly("scanner");
        }

        @Test
        @DisplayName("탐지되면 운영 알림 메일을 바로 보내지 않고 알림 차례에 한 건을 넣는다: 메일은 예약 작업이 묶어 보낸다")
        void uploadDocument_eicar_queuesAlertWithoutMail() {
            // Given
            byte[] content = createEicarDocument();

            // When
            rejectionOf("안내문.pdf", content);

            // Then
            assertThat(List.of(FileTestSupport.outboxCount("ops.malware-upload"), pendingAlerts().size(),
                    FileTestSupport.auditCount(FileAuditAction.UPLOAD_BLOCKED))).containsExactly(0, 1, 1);
        }

        @Test
        @DisplayName("알림 차례에는 검사기와 탐지 이름만 있고 파일 이름과 올린 사람은 없다")
        void uploadDocument_eicar_queuedAlertHasSignatureOnly() {
            // Given
            byte[] content = createEicarDocument();

            // When
            rejectionOf("안내문.pdf", content);

            // Then
            assertThat(pendingAlerts()).containsExactly("scanner - " + EicarOnlyScanner.SIGNATURE + " -");
        }

        @Test
        @DisplayName("묶어 보낸 운영 알림 메일에는 탐지 이름만 있고 파일 내용, 파일 이름, 올린 사람은 없다")
        void uploadDocument_eicar_sentAlertHasSignatureButNoContent() {
            // Given
            rejectionOf("안내문.pdf", createEicarDocument());

            // When
            blockAlerts.sendPending();

            // Then
            assertThat(FileTestSupport.outboxBodies("ops.malware-upload")
                    .getFirst()).contains(EicarOnlyScanner.SIGNATURE)
                    .doesNotContain("EICAR-STANDARD")
                    .doesNotContain("안내문.pdf")
                    .doesNotContain("업로드한 관리자 ID");
        }

        @Test
        @DisplayName("운영 알림을 받는 사람이 없으면 알림 차례에 넣지 않는다(감사 로그는 남는다)")
        void uploadDocument_eicarWithoutRecipients_queuesNothing() {
            // Given
            FileUploads uploadsWithoutRecipients = createUploadsWithoutRecipients();

            // When
            rejectionOf(uploadsWithoutRecipients, "안내문.pdf", createEicarDocument());

            // Then
            assertThat(List.of(pendingAlerts().size(), FileTestSupport.auditCount(FileAuditAction.UPLOAD_BLOCKED)))
                    .containsExactly(0, 1);
        }

        @Test
        @DisplayName("clamd가 매크로가 든 옛 형식 문서로 알리면 매크로로 거부한다")
        void uploadDocument_ole2Macro_rejectsAsMacro() {
            // Given
            scanner.ole2Macro(true);

            // When
            Reason reason = rejectionOf("회의록.doc", OLE2_DOCUMENT);

            // Then
            assertThat(reason).isEqualTo(Reason.MACRO);
        }

        @Test
        @DisplayName("매크로로 거부한 옛 형식 문서는 차단 감사 로그를 남기지 않는다(악성프로그램 탐지가 아니다)")
        void uploadDocument_ole2Macro_recordsNoBlockedAudit() {
            // Given
            scanner.ole2Macro(true);

            // When
            rejectionOf("회의록.doc", OLE2_DOCUMENT);

            // Then
            assertThat(FileTestSupport.auditDetails(FileAuditAction.UPLOAD_BLOCKED, "signature")).isEmpty();
        }

        @Test
        @DisplayName("매크로로 거부한 옛 형식 문서는 운영 알림 메일을 보내지 않는다")
        void uploadDocument_ole2Macro_enqueuesNoOpsAlert() {
            // Given
            scanner.ole2Macro(true);

            // When
            rejectionOf("회의록.doc", OLE2_DOCUMENT);

            // Then
            assertThat(List.of(FileTestSupport.outboxCount("ops.malware-upload"), pendingAlerts().size()))
                    .containsExactly(0, 0);
        }

        @Test
        @DisplayName("검사기가 응답하지 않으면 검사 불가로 거부한다: 검사 없이 저장하지 않는다")
        void uploadDocument_scannerUnavailable_rejectsAsScanUnavailable() {
            // Given
            scanner.unavailable(true);

            // When
            Reason reason = rejectionOf("안내문.pdf", testFiles.pdf());

            // Then
            assertThat(reason).isEqualTo(Reason.SCAN_UNAVAILABLE);
        }

        @Test
        @DisplayName("검사 불가로 거부한 파일은 저장소와 DB 어디에도 남지 않는다")
        void uploadDocument_scannerUnavailable_storesNothing() throws IOException {
            // Given
            scanner.unavailable(true);
            List<String> before = storedKeys();

            // When
            rejectionOf("안내문.pdf", testFiles.pdf());

            // Then
            assertThat(List.of(storedKeys().equals(before), FileTestSupport.fileCount() == 0))
                    .containsExactly(true, true);
        }

        @Test
        @DisplayName("암호가 걸렸거나 한도를 넘어 검사할 수 없는 파일은 그 사유로 거부한다")
        void uploadDocument_unscannable_rejectsAsUnscannable() {
            // Given
            scanner.unscannable(true);

            // When
            Reason reason = rejectionOf("안내문.pdf", testFiles.pdf());

            // Then
            assertThat(reason).isEqualTo(Reason.UNSCANNABLE);
        }

        @Test
        @DisplayName("용량 한도를 넘는 문서는 거부한다")
        void uploadDocument_overSizeLimit_rejectsAsTooLarge() {
            // Given
            byte[] content = new byte[64 * 1024 + 1];
            System.arraycopy("%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII), 0, content, 0, 9);

            // When
            Reason reason = rejectionOf("큰 문서.pdf", content);

            // Then
            assertThat(reason).isEqualTo(Reason.TOO_LARGE);
        }

        @Test
        @DisplayName("확장자만 PDF로 바꾼 실행 파일은 검사한 뒤 형식 검사에서 거부한다(확장자 위장, 검사가 먼저)")
        void uploadDocument_disguisedExecutable_rejectedAfterScan() {
            // Given
            byte[] content = {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0};

            // When
            Reason reason = rejectionOf("안내문.pdf", content);

            // Then
            assertThat(List.of(reason.code(), String.valueOf(scanner.scanned()))).containsExactly("unsupported", "1");
        }

        @Test
        @DisplayName("HTML 파일은 거부한다")
        void uploadDocument_html_rejectsAsUnsupported() {
            // Given
            byte[] content = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);

            // When
            Reason reason = rejectionOf("page.html", content);

            // Then
            assertThat(reason).isEqualTo(Reason.UNSUPPORTED);
        }

        @Test
        @DisplayName("ZIP은 기본 설정에서 거부한다")
        void uploadDocument_zip_rejectsAsUnsupported() throws IOException {
            // Given
            byte[] content = createZip();

            // When
            Reason reason = rejectionOf("자료.zip", content);

            // Then
            assertThat(reason).isEqualTo(Reason.UNSUPPORTED);
        }

        @Test
        @DisplayName("빈 파일은 거부한다")
        void uploadDocument_empty_rejectsAsUnsupported() {
            // Given
            byte[] content = new byte[0];

            // When
            Reason reason = rejectionOf("빈 문서.pdf", content);

            // Then
            assertThat(reason).isEqualTo(Reason.UNSUPPORTED);
        }
    }

    @Nested
    @DisplayName("uploadDocument 서버 백신 테스트")
    class UploadDocumentHostAntivirusTest {

        @Test
        @DisplayName("검사 중에 서버 백신이 임시 파일을 지우면 500이 아니라 차단으로 거부한다")
        void uploadDocument_tempRemoved_rejectsAsBlocked() {
            // Given
            FileUploads interfered = createUploads(createInterferingScanner(FileUploadsTest::deleteTempFiles));

            // When
            Reason reason = rejectionOf(interfered, "안내문.pdf", testFiles.pdf());

            // Then
            assertThat(reason).isEqualTo(Reason.BLOCKED);
        }

        @Test
        @DisplayName("서버 백신이 지운 업로드는 감사 로그에 서버 백신, 원인, 임시 파일 이름으로 남는다")
        void uploadDocument_tempRemoved_recordsHostAudit() {
            // Given
            FileUploads interfered = createUploads(createInterferingScanner(FileUploadsTest::deleteTempFiles));

            // When
            rejectionOf(interfered, "안내문.pdf", testFiles.pdf());

            // Then
            assertThat(List.of(FileTestSupport.auditDetails(FileAuditAction.UPLOAD_BLOCKED, "detected_by"),
                    FileTestSupport.auditDetails(FileAuditAction.UPLOAD_BLOCKED, "cause"), FileTestSupport
                            .auditDetails(FileAuditAction.UPLOAD_BLOCKED, "temp_name")
                            .stream()
                            .map(name -> String.valueOf(name)
                                    .matches("upload-.*\\.part"))
                            .toList()))
                    .containsExactly(List.of("host-antivirus"), List.of("removed"), List.of(true));
        }

        @Test
        @DisplayName("검사 중에 서버 백신이 임시 파일의 내용을 바꾸면 원인 modified로 차단한다")
        void uploadDocument_tempOverwritten_recordsModified() {
            // Given
            FileUploads interfered = createUploads(createInterferingScanner(FileUploadsTest::overwriteTempFiles));

            // When
            Reason reason = rejectionOf(interfered, "안내문.pdf", testFiles.pdf());

            // Then
            assertThat(List.of(reason.code(), FileTestSupport.auditDetails(FileAuditAction.UPLOAD_BLOCKED, "cause")
                    .toString())).containsExactly("blocked", "[modified]");
        }

        @Test
        @DisplayName("서버 백신이 막은 업로드는 원인과 임시 파일 이름으로 알림 차례에 들어간다")
        void uploadDocument_tempRemoved_queuesHostAlert() {
            // Given
            FileUploads interfered = createUploads(createInterferingScanner(FileUploadsTest::deleteTempFiles));

            // When
            rejectionOf(interfered, "안내문.pdf", testFiles.pdf());

            // Then
            assertThat(pendingAlerts()).singleElement()
                    .asString()
                    .matches("host-antivirus removed - upload-.*\\.part");
        }

        @Test
        @DisplayName("서버 백신이 막은 업로드의 묶음 메일은 서버 백신의 기록을 보라고 안내하고 내용은 넣지 않는다")
        void uploadDocument_tempRemoved_sendsHostAlert() {
            // Given
            FileUploads interfered = createUploads(createInterferingScanner(FileUploadsTest::deleteTempFiles));
            rejectionOf(interfered, "안내문.pdf", testFiles.pdf());

            // When
            blockAlerts.sendPending();

            // Then
            assertThat(FileTestSupport.outboxBodies("ops.malware-upload")
                    .getFirst()).contains("서버 백신의 기록에서")
                    .contains("임시 파일 upload-")
                    .doesNotContain("%PDF");
        }

        @Test
        @DisplayName("서버 백신이 막은 업로드는 저장소와 DB 어디에도 남지 않는다")
        void uploadDocument_tempRemoved_storesNothing() throws IOException {
            // Given
            FileUploads interfered = createUploads(createInterferingScanner(FileUploadsTest::deleteTempFiles));
            List<String> before = storedKeys();

            // When
            rejectionOf(interfered, "안내문.pdf", testFiles.pdf());

            // Then
            assertThat(List.of(storedKeys().equals(before), FileTestSupport.fileCount() == 0))
                    .containsExactly(true, true);
        }

        @Test
        @DisplayName("형식이 틀린 문서여도 서버 백신이 지웠으면 unsupported가 아니라 차단이다(검사 뒤에 형식을 본다)")
        void uploadDocument_unsupportedAndRemoved_rejectsAsBlocked() {
            // Given
            FileUploads interfered = createUploads(createInterferingScanner(FileUploadsTest::deleteTempFiles));
            byte[] content = {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0};

            // When
            Reason reason = rejectionOf(interfered, "안내문.pdf", content);

            // Then
            assertThat(reason).isEqualTo(Reason.BLOCKED);
        }

        @Test
        @DisplayName("임시 파일이 그대로면 원래 이유로 거부하고 차단 기록을 남기지 않는다")
        void uploadDocument_unsupportedIntact_keepsReason() {
            // Given
            byte[] content = {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0};

            // When
            Reason reason = rejectionOf("안내문.pdf", content);

            // Then
            assertThat(List.of(reason.code(), String.valueOf(FileTestSupport.auditCount(
                    FileAuditAction.UPLOAD_BLOCKED)))).containsExactly("unsupported", "0");
        }
    }

    @Nested
    @DisplayName("uploadImage 테스트")
    class UploadImageTest {

        @Test
        @DisplayName("imaging 설정이 없는 서버는 이미지 업로드를 받지 않고 이유를 알린다")
        void uploadImage_imagingUnavailable_rejectsWithReason() {
            // Given
            imaging.unavailable(true);
            FileUploads.Upload upload = FileUploads.Upload.of("photo.jpg", TestImages.jpeg(64, 48), 7L);

            // When & Then
            assertThatThrownBy(() -> uploads.uploadImage(upload, "content", null))
                    .isInstanceOfSatisfying(UploadRejectedException.class,
                            e -> assertThat(List.of(e.reason()
                                    .code(), e.messageKey())).containsExactly("unsupported",
                                            "kasl.files.upload.error.image-not-available"));
        }
    }
}
