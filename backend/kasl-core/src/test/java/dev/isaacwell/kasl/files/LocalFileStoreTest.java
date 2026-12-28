package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.hostos.SymbolicLinks;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.files.FileStore.StoredObject;
import dev.isaacwell.kasl.files.internal.LocalFileStore;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LocalFileStoreTest {

    private static final String KEY = "2026/11/0b6d3c2e-8f1a-4c57-9e0d-2a4b6c8d0e1f/file.pdf";

    /**
     * 업로드 폴더의 부모. 업로드 폴더 밖을 가리키는 경로의 테스트가 폴더 옆(형제)에 파일을 두므로, 그 파일까지 JUnit이 지우도록 업로드 폴더를 이 안에 둔다.
     */
    @TempDir
    private Path base;

    private Path root() throws IOException {
        return Files.createDirectories(base.resolve("uploads"));
    }

    private static Path createTemp(LocalFileStore store, String content) throws IOException {
        Path temp = store.createTempFile();
        Files.writeString(temp, content);
        return temp;
    }

    private static String read(LocalFileStore store, String key) throws IOException {
        try (InputStream input = store.open(key)) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Nested
    @DisplayName("store 테스트")
    class StoreTest {

        @Test
        @DisplayName("임시 파일을 저장 경로로 옮기면 그 내용을 읽을 수 있다")
        void store_tempFile_movesToKey() throws IOException {
            // Given
            LocalFileStore store = new LocalFileStore(root());
            Path temp = createTemp(store, "내용");

            // When
            store.store(KEY, temp);

            // Then
            assertThat(read(store, KEY)).isEqualTo("내용");
        }

        @Test
        @DisplayName("옮긴 뒤에는 임시 파일이 남지 않는다(복사가 아니라 이름 바꾸기)")
        void store_tempFile_leavesNoTempFile() throws IOException {
            // Given
            LocalFileStore store = new LocalFileStore(root());
            Path temp = createTemp(store, "내용");

            // When
            store.store(KEY, temp);

            // Then
            assertThat(temp).doesNotExist();
        }

        @Test
        @DisplayName("이미 파일이 있는 저장 경로에는 덮어쓰지 않는다")
        void store_existingKey_fails() throws IOException {
            // Given
            LocalFileStore store = new LocalFileStore(root());
            store.store(KEY, createTemp(store, "처음"));
            Path second = createTemp(store, "다음");

            // When & Then
            assertThatThrownBy(() -> store.store(KEY, second)).isInstanceOf(FileAlreadyExistsException.class);
        }

        @ParameterizedTest
        @ValueSource(strings = {"../outside.pdf", "2026/11/../../outside.pdf", "/etc/cron.d/x", "보고서.pdf",
                "2026/11/0b6d3c2e-8f1a-4c57-9e0d-2a4b6c8d0e1f/../../../outside.pdf"})
        @DisplayName("업로드 폴더 밖을 가리키는 경로에는 쓰지 않는다")
        void store_keyOutsideRoot_fails(String key) throws IOException {
            // Given
            LocalFileStore store = new LocalFileStore(root());
            Path temp = createTemp(store, "내용");

            // When & Then
            assertThatThrownBy(() -> store.store(key, temp)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("open 테스트")
    class OpenTest {

        @ParameterizedTest
        @ValueSource(strings = {"../outside.pdf", "2026/11/../../outside.pdf", "/etc/passwd"})
        @DisplayName("업로드 폴더 밖을 가리키는 경로는 읽지 않는다")
        void open_keyOutsideRoot_fails(String key) throws IOException {
            // Given
            Files.writeString(root().resolveSibling("outside.pdf"), "밖의 파일");
            LocalFileStore store = new LocalFileStore(root());

            // When & Then
            assertThatThrownBy(() -> store.open(key)).isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("저장 경로에 놓인 심볼릭 링크는 따라가지 않는다")
        void open_symbolicLink_fails() throws IOException {
            // Given
            LocalFileStore store = new LocalFileStore(root());
            Path outside = Files.writeString(root().resolveSibling("secret.txt"), "밖의 파일");
            Path link = root().resolve(KEY);
            Files.createDirectories(link.getParent());
            SymbolicLinks.create(link, outside);

            // When & Then
            assertThatThrownBy(() -> store.open(KEY)).isInstanceOf(NoSuchFileException.class);
        }

        @Test
        @DisplayName("없는 파일을 읽으려 하면 없다고 알린다")
        void open_missingKey_fails() throws IOException {
            // Given
            LocalFileStore store = new LocalFileStore(root());

            // When & Then
            assertThatThrownBy(() -> store.open(KEY)).isInstanceOf(NoSuchFileException.class);
        }
    }

    @Nested
    @DisplayName("delete 테스트")
    class DeleteTest {

        @Test
        @DisplayName("파일을 지우고 비게 된 파일 폴더도 치운다")
        void delete_storedFile_removesFileAndEmptyDirectory() throws IOException {
            // Given
            LocalFileStore store = new LocalFileStore(root());
            store.store(KEY, createTemp(store, "내용"));

            // When
            store.delete(KEY);

            // Then
            assertThat(root().resolve(KEY)
                    .getParent()).doesNotExist();
        }

        @Test
        @DisplayName("이미 없는 파일을 지워도 실패하지 않는다(여러 번 불러도 된다)")
        void delete_missingFile_returnsFalse() throws IOException {
            // Given
            LocalFileStore store = new LocalFileStore(root());

            // When
            boolean deleted = store.delete(KEY);

            // Then
            assertThat(deleted).isFalse();
        }

        @Test
        @DisplayName("업로드 폴더 밖을 가리키는 경로는 지우지 않는다")
        void delete_keyOutsideRoot_fails() throws IOException {
            // Given
            Path outside = Files.writeString(root().resolveSibling("keep.txt"), "밖의 파일");
            LocalFileStore store = new LocalFileStore(root());

            // When & Then
            assertThatThrownBy(() -> store.delete("../" + outside.getFileName()))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("purgeStaleTempFiles 테스트")
    class PurgeStaleTempFilesTest {

        @Test
        @DisplayName("기준 시각보다 오래된 임시 파일만 지우고 방금 만든 것(다른 앱이 올리는 중)은 둔다")
        void purgeStaleTempFiles_oldAndNewFiles_deletesOnlyOld() throws IOException {
            // Given
            LocalFileStore store = new LocalFileStore(root());
            Path old = createTemp(store, "죽은 앱이 남긴 것");
            Files.setLastModifiedTime(old, FileTime.from(Instant.now()
                    .minus(Duration.ofDays(2))));
            Path fresh = createTemp(store, "올리는 중");

            // When
            int deleted = store.purgeStaleTempFiles(Instant.now()
                    .minus(Duration.ofDays(1)));

            // Then
            assertThat(List.of(deleted == 1, Files.exists(old), Files.exists(fresh))).containsExactly(true, false,
                    true);
        }

        @Test
        @DisplayName("임시 폴더 밖의 파일과 임시 폴더 안의 링크가 가리키는 파일은 건드리지 않는다")
        void purgeStaleTempFiles_storedFileAndLink_keepsThem() throws IOException {
            // Given
            LocalFileStore store = new LocalFileStore(root());
            store.store(KEY, createTemp(store, "저장된 파일"));
            Path stored = root().toRealPath()
                    .resolve(KEY);
            Files.setLastModifiedTime(stored, FileTime.from(Instant.parse("2020-01-01T00:00:00Z")));
            Path link = root().resolve(LocalFileStore.TEMP_DIRECTORY)
                    .resolve("link.part");
            SymbolicLinks.create(link, stored);

            // When
            store.purgeStaleTempFiles(Instant.now());

            // Then
            assertThat(Files.exists(stored)).isTrue();
        }
    }

    @Nested
    @DisplayName("forEach 테스트")
    class ForEachTest {

        @Test
        @DisplayName("저장된 파일만 훑고 임시 파일은 넘기지 않는다")
        void forEach_storedAndTempFiles_visitsOnlyStored() throws IOException {
            // Given
            LocalFileStore store = new LocalFileStore(root());
            store.store(KEY, createTemp(store, "내용"));
            createTemp(store, "올리는 중");
            List<String> keys = new ArrayList<>();

            // When
            store.forEach((StoredObject object) -> keys.add(object.key()));

            // Then
            assertThat(keys).containsExactly(KEY);
        }
    }
}
