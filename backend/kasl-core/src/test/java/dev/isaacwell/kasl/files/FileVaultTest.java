package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.files.internal.FileConsistency;
import dev.isaacwell.kasl.files.internal.LocalFileStore;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestFileFeatures;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 파일의 암호화 보관: 관리자가 받은 서류는 암호화해 암호화 보관 폴더에 두고 파기하면 키와 암호문이 사라진다. 보류 시점 사본의 파일은 원본을 건드리지 않고 암호화해 복사한다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class FileVaultTest {

    private static final Owner POST = Owner.of(TestFileFeatures.POST, 77);

    private static final String ROLE = "attachment";

    private static final Owner REQUEST = Owner.of("legal-request", 12);

    private static final byte[] DOCUMENT = "요청서 본문".getBytes(StandardCharsets.UTF_8);

    @Autowired
    private FileVault vault;

    @Autowired
    private FileConsistency consistency;

    @Autowired
    private FileStore store;

    @Autowired
    private TestFiles testFiles;

    @BeforeEach
    void cleanUp() throws IOException {
        FileTestSupport.cleanUp();
        for (Path path : vaultFiles()) {
            Files.delete(path);
        }
    }

    private Path vaultDirectory() {
        return ((LocalFileStore) store).root()
                .resolve(LocalFileStore.VAULT_DIRECTORY);
    }

    private List<Path> vaultFiles() throws IOException {
        if (!Files.isDirectory(vaultDirectory())) {
            return List.of();
        }
        try (Stream<Path> entries = Files.list(vaultDirectory())) {
            return entries.filter(path -> path.getFileName()
                    .toString()
                    .endsWith(".kv"))
                    .toList();
        }
    }

    private byte[] plain(StoredFile file) throws IOException {
        try (InputStream content = store.open(file.storageKey())) {
            return content.readAllBytes();
        }
    }

    private long createDocument() {
        return vault.storeDocument(REQUEST, "요청서.pdf", "application/pdf", DOCUMENT)
                .id();
    }

    @Nested
    @DisplayName("open 테스트")
    class OpenTest {

        @Test
        @DisplayName("보관한 서류의 암호문은 원본과 다르고, 풀어 연 내용은 원본과 같다")
        void open_storedDocument_returnsOriginal() throws IOException {
            // Given
            long id = createDocument();
            byte[] cipher = Files.readAllBytes(vaultFiles().get(0));

            // When
            FileVault.Opened opened = vault.open(id, Map.of());

            // Then
            assertThat(Arrays.equals(cipher, DOCUMENT) + " " + Arrays.equals(opened.content(), DOCUMENT))
                    .isEqualTo("false true");
        }
    }

    @Nested
    @DisplayName("destroy 테스트")
    class DestroyTest {

        @Test
        @DisplayName("파기하면 감싼 키와 암호문이 사라지고 결과가 남는다")
        void destroy_storedDocument_shredsKeyAndCipher() throws IOException {
            // Given
            long id = createDocument();

            // When
            vault.destroy(REQUEST, FileVault.DestroyCause.EXPIRED);

            // Then
            String row = FileTestSupport.db()
                    .sql("SELECT (wrapped_key IS NULL) || ' ' || destroy_result FROM kasl.file_vault WHERE id = :id")
                    .param("id", id)
                    .query(String.class)
                    .single();
            assertThat(row + " " + vaultFiles().size()).isEqualTo("true DESTROYED 0");
        }

        @Test
        @DisplayName("파기한 것은 열지 못한다")
        void destroy_storedDocument_openFails() {
            // Given
            long id = createDocument();
            vault.destroy(REQUEST, FileVault.DestroyCause.EXPIRED);

            // When / Then
            assertThatThrownBy(() -> vault.open(id, Map.of())).isInstanceOf(NotFoundException.class);
        }

        @Test
        @DisplayName("번호로 파기하면 그 서류만 사라지고 까닭과 함께 감사 로그에 남으며, 이미 파기한 것과 없는 것은 건너뛴다")
        void destroy_byId_shredsOnlyThatDocumentOnce() throws IOException {
            // Given
            long id = createDocument();
            long other = createDocument();

            // When
            List<Boolean> destroyed = List.of(vault.destroy(id, FileVault.DestroyCause.EXPIRED), vault.destroy(id,
                    FileVault.DestroyCause.EXPIRED), vault.destroy(other + 1000, FileVault.DestroyCause.EXPIRED));

            // Then
            List<String> audits = FileTestSupport.db()
                    .sql("""
                            SELECT (detail->>'vault_id') || ' ' || (detail->>'owner') || ' ' || (detail->>'result')
                                       || ' ' || (detail->>'reason')
                              FROM kasl_audit.audit_log WHERE action = 'file.vault.destroy' ORDER BY id
                            """)
                    .query((result, rowNumber) -> result.getString(1))
                    .list();
            assertThat(destroyed + " " + vaultFiles().size() + " " + vault.open(other, Map.of())
                    .content().length + " " + audits).isEqualTo("[true, false, false] 1 " + DOCUMENT.length + " [" + id
                            + " legal-request#12 DESTROYED expired]");
        }
    }

    @Nested
    @DisplayName("preserve 테스트 (보류 시점 사본)")
    class PreserveTest {

        @Test
        @DisplayName("복사하면 암호문이 암호화 보관 폴더에 생기고, 원본 파일은 그대로 남아 격리되지 않으며 풀면 원본과 같다")
        void preserve_linkedFile_copiesWithoutTouchingOriginal() throws IOException {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);
            byte[] original = plain(file);

            // When
            FileVault.Preserved preserved = vault.preserve(List.of(file.id(), file.id()))
                    .get(0);

            // Then
            byte[] cipher = Files.readAllBytes(vaultFiles().get(0));
            byte[] opened = vault.openPreserved(preserved.vaultName(), preserved.wrappedKey())
                    .orElseThrow();
            assertThat(vaultFiles().size() + " " + Arrays.equals(cipher, original) + " " + testFiles.stored(file)
                    + " " + testFiles.reload(file)
                            .quarantined()
                    + " " + Arrays.equals(opened, original) + " " + preserved.sha256()
                            .equals(FileVault.sha256(original)))
                    .isEqualTo("1 false true false true true");
        }

        @Test
        @DisplayName("복사한 파일은 일관성 점검에서 어긋난 것으로 잡히지 않는다")
        void preserve_linkedFile_consistencyStaysClean() {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);
            vault.preserve(List.of(file.id()));

            // When
            FileConsistency.Report report = consistency.check();

            // Then
            assertThat(report.consistent()).isTrue();
        }

        @Test
        @DisplayName("버리면 암호문이 지워져 더는 열 수 없다")
        void discardPreserved_preservedFile_deletesCipher() {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);
            FileVault.Preserved preserved = vault.preserve(List.of(file.id()))
                    .get(0);

            // When
            vault.discardPreserved(List.of(preserved.vaultName()));

            // Then
            assertThat(vault.preservedExists(preserved.vaultName()) + " " + vault.openPreserved(preserved
                    .vaultName(), preserved.wrappedKey())
                    .isPresent()).isEqualTo("false false");
        }

        @Test
        @DisplayName("없는 파일을 복사하라고 하면 실패하고 암호문을 남기지 않는다(사본이 빠진 보류를 만들지 않는다)")
        void preserve_unknownFile_throwsAndLeavesNothing() throws IOException {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);

            // When / Then
            assertThatThrownBy(() -> vault.preserve(List.of(file.id(), "f-없는-파일")))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(vaultFiles()).isEmpty();
        }
    }
}
