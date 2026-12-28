package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 테스트가 저장소를 {@code Files.walk}로 직접 걷지 않게 막는다. 동시에 도는 다른 테스트가 임시 폴더를 지우면 {@code NoSuchFileException}으로 가끔 실패하기 때문이다.
 * 저장소를 걷는 테스트는 {@link RepoTree}를 쓴다.
 *
 * <p>
 * 테스트 소스({@code backend/}·{@code tools/}·{@code infra/}·{@code examples/}의 {@code src/test})에서
 * {@code Files.walk}·{@code Files.find}·{@code Files.walkFileTree}를 부르는 줄은 그 줄이나 바로 윗줄에
 * {@code // repo-walk-allowed: <이유>}가 있어야 한다. 이유에는 그 폴더에 아무도 동시에 파일을 만들지 않는 까닭(테스트의 임시 폴더, 생성물이 생기지 않는 소스 폴더 등)을 적는다.
 */
class RepoTreeUsageTest {

    private static final Pattern WALK = Pattern.compile("\\bFiles\\s*\\.\\s*(?:walk|find|walkFileTree)\\s*\\(");
    private static final Pattern ALLOWED = Pattern.compile(Pattern.quote(RepoTree.ALLOW_COMMENT) + "\\s*\\S");

    @Nested
    @DisplayName("violations 테스트")
    class ViolationsTest {

        @Test
        @DisplayName("테스트 소스에서 Files.walk 등으로 직접 걷는 줄은 이유를 적은 허용 표시가 있어야 한다")
        void violations_repository_none() throws IOException, InterruptedException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();
            List<String> files = TrackedFiles.list(root, "backend/*/src/test/*.java", "backend/*/src/test/*.kt",
                    "tools/*/src/test/*.java", "infra/*/src/test/*.java", "examples/*/src/test/*.java");

            // When
            List<String> found = new ArrayList<>();
            for (String file : files) {
                Path path = root.resolve(file);
                if (Files.isRegularFile(path)) {
                    found.addAll(violations(file, Files.readString(path, StandardCharsets.UTF_8)));
                }
            }

            // Then
            assertThat(files).as("검사할 파일을 찾지 못했습니다")
                    .anyMatch(file -> file.startsWith("backend/"))
                    .anyMatch(file -> file.startsWith("tools/"));
            assertThat(found).as("저장소를 걷는 테스트는 RepoTree.files를 쓰세요. 임시 폴더처럼 동시에 바뀌지 않는 폴더면 그 줄이나 윗줄에 // %s <이유>",
                    RepoTree.ALLOW_COMMENT)
                    .isEmpty();
        }

        @Test
        @DisplayName("Files.walk·Files.find·Files.walkFileTree 호출과 공백 낀 호출을 잡고 다른 이름은 넘긴다")
        void violations_samples_flagged() {
            // Given
            String text = """
                    try (Stream<Path> s = Files.walk(dir)) {
                    Files.find(dir, 3, (p, a) -> true);
                    Files.walkFileTree(dir, visitor);
                    Files .walk (dir);
                    MyFiles.walk(dir);
                    Files.walker(dir);
                    """;

            // When
            List<String> found = violations("tools/a/src/test/A.java", text);

            // Then
            assertThat(found).containsExactly("tools/a/src/test/A.java:1: try (Stream<Path> s = Files.walk(dir)) {",
                    "tools/a/src/test/A.java:2: Files.find(dir, 3, (p, a) -> true);",
                    "tools/a/src/test/A.java:3: Files.walkFileTree(dir, visitor);",
                    "tools/a/src/test/A.java:4: Files .walk (dir);");
        }

        @Test
        @DisplayName("이유를 적은 허용 표시는 그 줄과 바로 윗줄에서 받고, 이유가 빈 표시와 두 줄 위의 표시는 받지 않는다")
        void violations_allowComment_respected() {
            // Given
            String sameLine = "Files.walk(tmp); // repo-walk-allowed: 임시 폴더\n";
            String lineAbove = "// repo-walk-allowed: 임시 폴더\nFiles.walk(tmp);\n";
            String empty = "Files.walk(tmp); // repo-walk-allowed:\n";
            String twoAbove = "// repo-walk-allowed: 임시 폴더\n\nFiles.walk(tmp);\n";

            // When
            List<String> found = new ArrayList<>();
            found.addAll(violations("tools/a/A.java", sameLine));
            found.addAll(violations("tools/a/B.java", lineAbove));
            found.addAll(violations("tools/a/C.java", empty));
            found.addAll(violations("tools/a/D.java", twoAbove));

            // Then
            assertThat(found).containsExactly("tools/a/C.java:1: Files.walk(tmp); // repo-walk-allowed:",
                    "tools/a/D.java:3: Files.walk(tmp);");
        }

        @Test
        @DisplayName("RepoTree 자신과 견본을 담은 이 테스트는 보지 않는다")
        void violations_repoTree_skipped() {
            // Given
            String text = "Files.walkFileTree(base, visitor);\n";

            // When
            List<String> found = violations(
                    "tools/kasl-repo-tools/src/test/java/dev/isaacwell/kasl/repotools/RepoTree.java",
                    text);

            // Then
            assertThat(found).isEmpty();
        }
    }

    @Nested
    @DisplayName("RepoTree.files 테스트")
    class FilesTest {

        @Test
        @DisplayName("생성물 폴더와 고른 폴더에는 내려가지 않고 나머지 일반 파일을 정렬해 준다")
        void files_skippedDirs_pruned(@TempDir Path dir) throws IOException {
            // Given
            for (String file : List.of("b.txt", "a/c.txt", "build/x.txt", "a/node_modules/y.txt", "a/generated/z.txt",
                    ".git/config")) {
                Files.createDirectories(dir.resolve(file)
                        .getParent());
                Files.writeString(dir.resolve(file), "");
            }

            // When
            List<String> found = RepoTree.files(dir, Set.of("generated"))
                    .stream()
                    .map(path -> dir.relativize(path)
                            .toString()
                            .replace('\\', '/'))
                    .toList();

            // Then
            assertThat(found).containsExactly("a/c.txt", "b.txt");
        }

        @Test
        @DisplayName("걷는 폴더 자신의 이름이 생성물 폴더와 같아도 그 안을 걷는다")
        void files_baseNamedBuild_walked(@TempDir Path dir) throws IOException {
            // Given
            Path base = Files.createDirectories(dir.resolve("build"));
            Files.writeString(base.resolve("a.txt"), "");

            // When
            List<Path> found = RepoTree.files(base);

            // Then
            assertThat(found).containsExactly(base.resolve("a.txt"));
        }

        @Test
        @DisplayName("없는 폴더는 빈 목록이다")
        void files_missingBase_empty(@TempDir Path dir) throws IOException {
            // When
            List<Path> found = RepoTree.files(dir.resolve("none"));

            // Then
            assertThat(found).isEmpty();
        }
    }

    @Nested
    @DisplayName("RepoTree.readUnlessVanished 테스트")
    class ReadUnlessVanishedTest {

        @Test
        @DisplayName("찾은 뒤 읽기 전에 사라진 파일은 null이고, 남아 있는 파일은 내용을 준다")
        void readUnlessVanished_deletedAfterWalk_null(@TempDir Path dir) throws IOException {
            // Given
            Files.writeString(dir.resolve(".attach_pid1"), "");
            Files.writeString(dir.resolve("a.txt"), "내용");
            List<Path> files = RepoTree.files(dir);
            Files.delete(dir.resolve(".attach_pid1"));

            // When
            List<byte[]> read = new ArrayList<>();
            for (Path file : files) {
                read.add(RepoTree.readUnlessVanished(file));
            }

            // Then
            assertThat(files).hasSize(2);
            assertThat(read).containsExactly(null, "내용".getBytes(StandardCharsets.UTF_8));
        }

        @Test
        @DisplayName("있는데 읽지 못하면(파일이 아닌 것) 넘기지 않고 예외를 던진다")
        void readUnlessVanished_unreadable_throws(@TempDir Path dir) throws IOException {
            // Given
            Path unreadable = Files.createDirectory(dir.resolve("folder"));

            // When
            IOException thrown = catchThrowableOfType(IOException.class, () -> RepoTree.readUnlessVanished(unreadable));

            // Then
            assertThat(thrown).isNotNull();
        }
    }

    /** 한 파일에서 허용 표시 없이 직접 걷는 줄. */
    static List<String> violations(String file, String text) {
        List<String> found = new ArrayList<>();
        if (file.endsWith("/RepoTree.java") || file.endsWith("/RepoTreeUsageTest.java")) {
            return found;
        }
        List<String> lines = text.lines()
                .toList();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (!WALK.matcher(line)
                    .find()) {
                continue;
            }
            boolean allowed = ALLOWED.matcher(line)
                    .find()
                    || (i > 0 && ALLOWED.matcher(lines.get(i - 1))
                            .find());
            if (!allowed) {
                found.add(file + ":" + (i + 1) + ": " + line.strip());
            }
        }
        return found;
    }
}
