package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.files.internal.StorageKeys;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StorageKeysTest {

    private static final String FILE_ID = "0b6d3c2e-8f1a-4c57-9e0d-2a4b6c8d0e1f";

    @Nested
    @DisplayName("directory 테스트")
    class DirectoryTest {

        @Test
        @DisplayName("올린 시각(UTC)의 연·월과 파일 id로 폴더를 만든다")
        void directory_uploadedAt_usesYearMonthAndFileId() {
            // Given
            Instant uploadedAt = Instant.parse("2026-03-31T23:59:59Z");

            // When
            String directory = StorageKeys.directory(uploadedAt, FILE_ID);

            // Then
            assertThat(directory).isEqualTo("2026/03/" + FILE_ID);
        }
    }

    @Nested
    @DisplayName("key 테스트")
    class KeyTest {

        @Test
        @DisplayName("폴더와 코어가 정한 이름으로 저장 경로를 만든다")
        void key_directoryAndName_buildsStorageKey() {
            // Given
            String directory = "2026/11/" + FILE_ID;

            // When
            String key = StorageKeys.key(directory, "file.pdf");

            // Then
            assertThat(key).isEqualTo("2026/11/" + FILE_ID + "/file.pdf");
        }

        @ParameterizedTest
        @ValueSource(strings = {"../file.pdf", "a/b.pdf", "보고서.pdf", "File.PDF", ".hidden", ""})
        @DisplayName("원래 파일명처럼 코어가 정하지 않은 모양의 이름은 받지 않는다")
        void key_arbitraryName_fails(String name) {
            // Given
            String directory = "2026/11/" + FILE_ID;

            // When & Then
            assertThatThrownBy(() -> StorageKeys.key(directory, name)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("isValid 테스트")
    class IsValidTest {

        @Test
        @DisplayName("yyyy/mm/{uuid}/이름 모양이면 맞는 저장 경로다")
        void isValid_wellFormedKey_returnsTrue() {
            // Given
            String key = "2026/11/" + FILE_ID + "/960.jpg";

            // When
            boolean valid = StorageKeys.isValid(key);

            // Then
            assertThat(valid).isTrue();
        }

        @ParameterizedTest
        @ValueSource(strings = {"../../etc/passwd", "2026/11/../../etc/passwd", "/etc/passwd",
                "2026/11/" + FILE_ID + "/../x.pdf", "2026/13/" + FILE_ID + "/file.pdf", "2026/11/not-a-uuid/file.pdf",
                "2026/11/" + FILE_ID + "/a/b.pdf", "2026/11/" + FILE_ID, "2026/11/" + FILE_ID + "/file..pdf",
                "2026\\11\\" + FILE_ID + "\\file.pdf", ".tmp/upload-1.part"})
        @DisplayName("업로드 폴더 밖을 가리키거나 모양이 다른 경로는 저장 경로가 아니다")
        void isValid_malformedKey_returnsFalse(String key) {
            // Given & When
            boolean valid = StorageKeys.isValid(key);

            // Then
            assertThat(valid).isFalse();
        }
    }
}
