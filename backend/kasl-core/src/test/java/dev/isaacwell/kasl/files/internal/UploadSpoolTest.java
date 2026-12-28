package dev.isaacwell.kasl.files.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.isaacwell.kasl.files.FileStore;
import dev.isaacwell.kasl.files.MalwareScanner;
import dev.isaacwell.kasl.files.ScanResult;
import dev.isaacwell.kasl.files.UploadRejectedException.Reason;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 업로드 임시 파일의 판별. 받은 뒤 그 파일에만 이상(없어짐, 읽을 수 없음, 내용이 바뀜)이 생기면 서버 백신이 막은 것으로 본다. 쓰기의 실패와 저장소 전체의 문제는 그렇게 보지 않는다. 실제 로컬 저장소에
 * 받은 뒤 테스트가 임시 파일을 직접 지우거나 바꾼다.
 */
class UploadSpoolTest {

    private static final byte[] CONTENT = "%PDF-1.7\n시험 문서\n".getBytes(StandardCharsets.UTF_8);

    @TempDir
    private Path root;

    private LocalFileStore createStore() {
        return new LocalFileStore(root);
    }

    private static ReceivedPart createSource(byte[] content) {
        return ReceivedPart.of(new ByteArrayInputStream(content));
    }

    private UploadSpool createReceived(FileStore target) throws IOException {
        UploadSpool spool = UploadSpool.create(target);
        spool.receive(createSource(CONTENT), 1024, Reason.TOO_LARGE);
        return spool;
    }

    /** 검사하는 동안 임시 파일에 무엇인가를 하고, 다 읽고 깨끗하다고 답하는 검사기(서버 백신이 끼어드는 상황). */
    private static MalwareScanner createInterferingScanner(Path file, Consumer<Path> action) {
        return content -> {
            action.accept(file);
            try {
                content.transferTo(OutputStream.nullOutputStream());
            } catch (IOException e) {
                return ScanResult.unavailable("내용을 읽을 수 없음");
            }
            return ScanResult.clean();
        };
    }

    private static void overwrite(Path file, byte[] content) {
        try {
            Files.write(file, content);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void delete(Path file) {
        try {
            Files.delete(file);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean posix() {
        return FileSystems.getDefault()
                .supportedFileAttributeViews()
                .contains("posix");
    }

    /** 두 번째부터 임시 파일을 만들지 못하는 저장소(확인 파일이 실패하는 상황). */
    private static FileStore createFailingProbeStore(FileStore delegate) {
        AtomicInteger created = new AtomicInteger();
        return new FileStore() {

            @Override
            public Path createTempFile() throws IOException {
                if (created.incrementAndGet() > 1) {
                    throw new IOException("가득 참");
                }
                return delegate.createTempFile();
            }

            @Override
            public void store(String key, Path source) throws IOException {
                delegate.store(key, source);
            }

            @Override
            public InputStream open(String key) throws IOException {
                return delegate.open(key);
            }

            @Override
            public boolean exists(String key) {
                return delegate.exists(key);
            }

            @Override
            public boolean delete(String key) throws IOException {
                return delegate.delete(key);
            }

            @Override
            public void forEach(Consumer<StoredObject> consumer) throws IOException {
                delegate.forEach(consumer);
            }

            @Override
            public int purgeStaleTempFiles(Instant olderThan) throws IOException {
                return delegate.purgeStaleTempFiles(olderThan);
            }
        };
    }

    /** 처음 몇 번은 잠겨 있다가(AccessDeniedException) 풀리는 열기. 연 횟수를 센다(백신이 잠깐 잠근 상황, 시간에 기대지 않는다). */
    private static UploadSpool.Opener createBrieflyLockedOpener(int lockedTimes, AtomicInteger opened) {
        return file -> {
            if (opened.incrementAndGet() <= lockedTimes) {
                throw new AccessDeniedException(file.toString());
            }
            return Files.newInputStream(file);
        };
    }

    /** 업로드 임시 폴더에 남은 파일(확인 파일이 지워졌는지 본다). */
    private List<Path> leftovers() throws IOException {
        try (Stream<Path> entries = Files.list(root.resolve(LocalFileStore.TEMP_DIRECTORY))) {
            return entries.toList();
        }
    }

    @Nested
    @DisplayName("interference 테스트")
    class InterferenceTest {

        @Test
        @DisplayName("받은 뒤 임시 파일이 지워지면 removed다")
        void interference_deleted_isRemoved() throws IOException {
            // Given
            try (UploadSpool spool = createReceived(createStore())) {
                Files.delete(spool.path());

                // When
                UploadSpool.Diagnosis diagnosis = spool.interference();

                // Then
                assertThat(diagnosis.cause()).isEqualTo("removed");
            }
        }

        @Test
        @DisplayName("같은 크기의 다른 내용으로 덮어쓰면 modified다")
        void interference_overwrittenSameSize_isModified() throws IOException {
            // Given
            try (UploadSpool spool = createReceived(createStore())) {
                Files.write(spool.path(), new byte[CONTENT.length]);

                // When
                UploadSpool.Diagnosis diagnosis = spool.interference();

                // Then
                assertThat(diagnosis.cause()).isEqualTo("modified");
            }
        }

        @Test
        @DisplayName("0바이트로 잘라 내면 modified다")
        void interference_truncated_isModified() throws IOException {
            // Given
            try (UploadSpool spool = createReceived(createStore())) {
                Files.write(spool.path(), new byte[0]);

                // When
                UploadSpool.Diagnosis diagnosis = spool.interference();

                // Then
                assertThat(diagnosis.cause()).isEqualTo("modified");
            }
        }

        @Test
        @DisplayName("다시 해 봐도 읽을 수 없으면 unreadable이다")
        void interference_unreadable_isUnreadable() throws IOException {
            // Given
            assumeTrue(posix(), "POSIX 권한이 있는 파일시스템에서만 읽기를 막을 수 있습니다");
            try (UploadSpool spool = createReceived(createStore())) {
                Files.setPosixFilePermissions(spool.path(), PosixFilePermissions.fromString("---------"));
                assumeTrue(!Files.isReadable(spool.path()), "root는 권한을 무시하고 읽습니다");

                // When
                UploadSpool.Diagnosis diagnosis = spool.interference();

                // Then
                assertThat(diagnosis.cause()).isEqualTo("unreadable");
            }
        }

        @Test
        @DisplayName("다시 읽는 동안 잠깐 잠겼다가 풀리면 간섭이 없다(읽을 수 없음으로 보지 않는다)")
        void interference_briefLock_isNone() throws IOException {
            // Given
            AtomicInteger opened = new AtomicInteger();
            try (UploadSpool spool = UploadSpool.create(createStore(), createBrieflyLockedOpener(2, opened))) {
                spool.receive(createSource(CONTENT), 1024, Reason.TOO_LARGE);

                // When
                UploadSpool.Diagnosis diagnosis = spool.interference();

                // Then
                assertThat(diagnosis).isEqualTo(UploadSpool.Diagnosis.NONE);
            }
        }

        @Test
        @DisplayName("그대로 있으면 간섭이 없다")
        void interference_intact_isNone() throws IOException {
            // Given
            try (UploadSpool spool = createReceived(createStore())) {

                // When
                UploadSpool.Diagnosis diagnosis = spool.interference();

                // Then
                assertThat(diagnosis).isEqualTo(UploadSpool.Diagnosis.NONE);
            }
        }

        @Test
        @DisplayName("지워졌어도 같은 폴더의 확인 파일이 실패하면 저장소의 문제로 본다(차단이 아니다)")
        void interference_deletedButProbeFails_isStorageFault() throws IOException {
            // Given
            try (UploadSpool spool = createReceived(createFailingProbeStore(createStore()))) {
                Files.delete(spool.path());

                // When
                UploadSpool.Diagnosis diagnosis = spool.interference();

                // Then
                assertThat(List.of(diagnosis, diagnosis.blocked())).containsExactly(
                        UploadSpool.Diagnosis.STORAGE_FAULT, false);
            }
        }

        @Test
        @DisplayName("저장 자리로 옮긴 뒤에는 간섭이 없다(임시 파일이 없는 것이 정상)")
        void interference_afterMove_isNone() throws IOException {
            // Given
            try (UploadSpool spool = createReceived(createStore())) {
                spool.moveTo("2026/01/0190a4d2-0000-7000-8000-000000000001/file.pdf");

                // When
                UploadSpool.Diagnosis diagnosis = spool.interference();

                // Then
                assertThat(diagnosis).isEqualTo(UploadSpool.Diagnosis.NONE);
            }
        }

        @Test
        @DisplayName("판별이 쓴 확인 파일은 남지 않는다")
        void interference_probe_isDeleted() throws IOException {
            // Given
            try (UploadSpool spool = createReceived(createStore())) {
                Files.delete(spool.path());

                // When
                spool.interference();

                // Then
                assertThat(leftovers()).isEmpty();
            }
        }
    }

    @Nested
    @DisplayName("scan 테스트")
    class ScanTest {

        @Test
        @DisplayName("검사 중에 같은 크기의 다른 내용으로 바뀌면 깨끗하다는 답을 받지 않고 modified로 판별한다")
        void scan_overwrittenDuringScan_isModified() throws IOException {
            // Given
            try (UploadSpool spool = createReceived(createStore())) {
                MalwareScanner scanner = createInterferingScanner(spool.path(),
                        file -> overwrite(file, new byte[CONTENT.length]));

                // When
                assertThatThrownBy(() -> spool.scan(scanner)).isInstanceOf(IOException.class);

                // Then
                assertThat(spool.interference()
                        .cause()).isEqualTo("modified");
            }
        }

        @Test
        @DisplayName("검사 중에 지워지면(열린 파일은 끝까지 읽힌다) 깨끗하다는 답을 받지 않고 removed로 판별한다")
        void scan_deletedDuringScan_isRemoved() throws IOException {
            // Given
            assumeTrue(posix(), "열린 파일을 지울 수 있는 파일시스템에서만 흉내 낼 수 있습니다");
            try (UploadSpool spool = createReceived(createStore())) {
                MalwareScanner scanner = createInterferingScanner(spool.path(), UploadSpoolTest::delete);

                // When
                assertThatThrownBy(() -> spool.scan(scanner)).isInstanceOf(IOException.class);

                // Then
                assertThat(spool.interference()
                        .cause()).isEqualTo("removed");
            }
        }

        @Test
        @DisplayName("읽을 수 없게 막히면 검사 불가(503)가 아니라 실패로 끝나고 unreadable로 판별한다")
        void scan_unreadable_failsInsteadOfUnavailable() throws IOException {
            // Given
            assumeTrue(posix(), "POSIX 권한이 있는 파일시스템에서만 읽기를 막을 수 있습니다");
            try (UploadSpool spool = createReceived(createStore())) {
                Files.setPosixFilePermissions(spool.path(), PosixFilePermissions.fromString("---------"));
                assumeTrue(!Files.isReadable(spool.path()), "root는 권한을 무시하고 읽습니다");

                // When
                assertThatThrownBy(() -> spool.scan(content -> ScanResult.clean())).isInstanceOf(IOException.class);

                // Then
                assertThat(spool.interference()
                        .cause()).isEqualTo("unreadable");
            }
        }

        @Test
        @DisplayName("열 때 잠깐 잠겨 있다가 풀리면 다시 열어 그대로 검사한다(실패로 끝나지 않는다)")
        void scan_briefLockOnOpen_proceeds() throws IOException {
            // Given
            AtomicInteger opened = new AtomicInteger();
            try (UploadSpool spool = UploadSpool.create(createStore(), createBrieflyLockedOpener(2, opened))) {
                spool.receive(createSource(CONTENT), 1024, Reason.TOO_LARGE);

                // When
                ScanResult result = spool.scan(content -> {
                    try {
                        content.transferTo(OutputStream.nullOutputStream());
                    } catch (IOException e) {
                        return ScanResult.unavailable("내용을 읽을 수 없음");
                    }
                    return ScanResult.clean();
                });

                // Then
                assertThat(List.of(result.status()
                        .name(), String.valueOf(opened.get()))).containsExactly("CLEAN", "3");
            }
        }

        @Test
        @DisplayName("깨끗함이 아닌 답은 내용을 맞춰 보지 않고 그대로 돌려준다(판별이 다시 본다)")
        void scan_unavailable_returnsResultWithoutCheck() throws IOException {
            // Given
            try (UploadSpool spool = createReceived(createStore())) {
                MalwareScanner scanner = content -> {
                    delete(spool.path());
                    return ScanResult.unavailable("시간 초과");
                };

                // When
                ScanResult result = spool.scan(scanner);

                // Then
                assertThat(result.status()).isEqualTo(ScanResult.Status.UNAVAILABLE);
            }
        }

        @Test
        @DisplayName("그대로면 검사기의 답을 돌려준다")
        void scan_intact_returnsResult() throws IOException {
            // Given
            try (UploadSpool spool = createReceived(createStore())) {

                // When
                ScanResult result = spool.scan(createInterferingScanner(spool.path(), file -> {
                }));

                // Then
                assertThat(result.status()).isEqualTo(ScanResult.Status.CLEAN);
            }
        }

        @Test
        @DisplayName("검사기가 탐지하면 내용을 맞춰 보지 않고 그 답을 돌려준다(검사기의 탐지가 먼저다)")
        void scan_infected_returnsDetection() throws IOException {
            // Given
            try (UploadSpool spool = createReceived(createStore())) {
                MalwareScanner scanner = content -> {
                    delete(spool.path());
                    return ScanResult.infected("Eicar-Test-Signature");
                };

                // When
                ScanResult result = spool.scan(scanner);

                // Then
                assertThat(result.signature()).isEqualTo("Eicar-Test-Signature");
            }
        }
    }

    @Nested
    @DisplayName("receive 테스트")
    class ReceiveTest {

        @Test
        @DisplayName("임시 파일에 쓰지 못하면 원본 읽기 실패가 아닌 쓰기 실패로 던진다(판별하지 않는다)")
        void receive_targetMissing_throwsWriteFailure() throws IOException {
            // Given
            UploadSpool spool = UploadSpool.create(createStore());
            Files.delete(spool.path());
            Files.delete(root.resolve(LocalFileStore.TEMP_DIRECTORY));

            // When & Then
            assertThatThrownBy(() -> spool.receive(createSource(CONTENT), 1024, Reason.TOO_LARGE))
                    .isInstanceOf(IOException.class)
                    .isNotInstanceOf(ReceivedPart.SourceReadException.class);
        }

        @Test
        @DisplayName("받은 크기와 SHA-256을 쥐고 있다")
        void receive_content_recordsSizeAndHash() throws IOException {
            // Given
            try (UploadSpool spool = UploadSpool.create(createStore())) {

                // When
                spool.receive(createSource(CONTENT), 1024, Reason.TOO_LARGE);

                // Then
                assertThat(List.of(String.valueOf(spool.size()), spool.sha256()
                        .length())).containsExactly(String.valueOf(CONTENT.length), 64);
            }
        }
    }
}
