package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 빌드 전후의 생성 파일 비교({@link GeneratedFiles}).
 */
class GeneratedFilesTest {

    private static void write(Path root, String path, String content) throws IOException {
        Files.createDirectories(root.resolve(path)
                .getParent());
        Files.writeString(root.resolve(path), content);
    }

    @Nested
    @DisplayName("changes 테스트")
    class ChangesTest {

        @Test
        @DisplayName("바뀐 것, 새로 생긴 것, 없어진 것을 경로 차례로 내고 같은 것은 내지 않는다")
        void changes_mixed_listsChangedAddedRemoved(@TempDir Path root) throws IOException {
            // Given
            List<String> dirs = List.of("frontend/src/generated");
            write(root, "frontend/src/generated/same.ts", "same");
            write(root, "frontend/src/generated/changed.ts", "old");
            write(root, "frontend/src/generated/removed.ts", "gone");
            GeneratedFiles.Snapshot before = GeneratedFiles.snapshot(root, dirs);
            write(root, "frontend/src/generated/changed.ts", "new");
            write(root, "frontend/src/generated/added.ts", "added");
            Files.delete(root.resolve("frontend/src/generated/removed.ts"));

            // When
            List<String> changed = GeneratedFiles.changes(before, GeneratedFiles.snapshot(root, dirs));

            // Then
            assertThat(changed).containsExactly("frontend/src/generated/added.ts", "frontend/src/generated/changed.ts",
                    "frontend/src/generated/removed.ts");
        }

        @Test
        @DisplayName("대상 폴더가 없으면 빈 것으로 보고, 한 단계의 *는 그 아래 폴더마다 펼친다")
        void snapshot_wildcardAndMissing_expands(@TempDir Path root) throws IOException {
            // Given
            write(root, "frontend/packages/kasl/src/api/generated/schema.ts", "a");
            write(root, "frontend/packages/kasl/src/board/generated/schema.ts", "b");
            write(root, "frontend/packages/kasl/src/board/types.ts", "not generated");

            // When
            GeneratedFiles.Snapshot snapshot = GeneratedFiles.snapshot(root,
                    List.of("frontend/packages/kasl/src/*/generated", "examples/none/generated"));

            // Then
            assertThat(snapshot.hashes()).containsOnlyKeys("frontend/packages/kasl/src/api/generated/schema.ts",
                    "frontend/packages/kasl/src/board/generated/schema.ts");
        }
    }

    @Nested
    @DisplayName("announce·failure 테스트")
    class MessagesTest {

        @Test
        @DisplayName("바뀐 파일이 있으면 커밋에 넣으라고 목록과 함께 알리고, 없으면 아무것도 찍지 않는다")
        void announce_changedOrNot_printsList() {
            // Given
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);

            // When
            GeneratedFiles.announce(out, List.of());
            String empty = bytes.toString(StandardCharsets.UTF_8);
            GeneratedFiles.announce(out, List.of("frontend/src/generated/site-api.ts"));

            // Then
            assertThat(empty).isEmpty();
            assertThat(bytes.toString(StandardCharsets.UTF_8)).isEqualTo("생성 파일이 변경되었습니다. 커밋에 추가하세요:"
                    + System.lineSeparator() + "  frontend/src/generated/site-api.ts" + System.lineSeparator());
        }

        @Test
        @DisplayName("엄격 모드의 실패 문구는 목록과 \"그대로 두었습니다\" 안내다")
        void failure_list_mentionsKeptFiles() {
            // When
            String text = GeneratedFiles.failure(List.of("a/b.ts"));

            // Then
            assertThat(text).isEqualTo("커밋된 생성 파일이 다시 만든 것과 다릅니다:\n  a/b.ts\n다시 만든 파일은 그대로 두었습니다. 확인한 뒤 커밋하세요");
        }
    }
}
