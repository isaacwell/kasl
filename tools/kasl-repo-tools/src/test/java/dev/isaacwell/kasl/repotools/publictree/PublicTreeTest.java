package dev.isaacwell.kasl.repotools.publictree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.repotools.ExecutableBits;

/**
 * 공개 트리를 꺼내는 확인({@link PublicTree}). 가짜 저장소에서 돌린다. 검사용 낱말과 자리 표시는 지어낸 것이고, 이 파일 자체가 검사에 걸리지 않게 둘로 나눠 적는다.
 */
class PublicTreeTest {

    private static final String WORD = "금지낱말" + "시험용";
    /** 자리 표시. 이 파일이 공개 트리의 자리 표시 검사에 걸리지 않게 나눠 적는다. */
    private static final String PLACEHOLDER = "<시험용 " + "자리 표시>";

    private record Result(int code, String out) {
    }

    /** 멀쩡한 가짜 저장소: 내부 문서에만 금지 단어가 있고, 자리 표시 목록과 NOTICE가 있다. 모두 커밋했다. */
    private static Path createRepo(Path root) throws IOException {
        assumeTrue(Tools.has("git"), "git이 없습니다");
        Files.createDirectories(root.resolve("scripts/public"));
        Files.createDirectories(root.resolve("internal-docs/design"));
        Files.createDirectories(root.resolve("src"));
        Proc.of("git", "init", "--quiet", "--initial-branch=main", root.toString())
                .quiet()
                .check();
        Files.writeString(root.resolve("scripts/public/allow.txt"), "# 허용 목록\n");
        Files.writeString(root.resolve("scripts/public/exclude.txt"), "# 빼는 경로\ninternal-docs/\nspikes/\n");
        Files.writeString(root.resolve("scripts/public/placeholders.txt"), "# 자리 표시\n" + PLACEHOLDER + "\n");
        Files.writeString(root.resolve("internal-docs/forbidden-words.txt"), WORD + "\n");
        Files.writeString(root.resolve("internal-docs/design/note.md"), "내부 문서: " + WORD + " " + PLACEHOLDER + "\n");
        Files.writeString(root.resolve("NOTICE"), "KASL\nCopyright 2026 시험 저작권자\n");
        Files.writeString(root.resolve("src/readme.md"), "공개하는 파일\n");
        Files.writeString(root.resolve("run.sh"), "#!/bin/sh\necho hi\n");
        if (ExecutableBits.posix(root)) {
            Files.setPosixFilePermissions(root.resolve("run.sh"),
                    PosixFilePermissions.fromString("rwxr-xr-x"));
        }
        commit(root);
        return root;
    }

    /**
     * 가짜 저장소에 커밋한다. 이 PC의 git 설정(사용자 이름, 서명 키 등)에 기대지 않게 전역·시스템 설정을 읽지 않는 git으로 한다: 커밋은 테스트가 만든 임시 저장소에만 생긴다.
     */
    private static void commit(Path root) throws IOException {
        Path emptyConfig = root.resolveSibling("empty-gitconfig");
        Files.writeString(emptyConfig, "");
        for (List<String> args : List.of(List.of("add", "-A"),
                List.of("-c", "user.name=test", "-c", "user.email=test@example.com", "commit", "--quiet", "-m",
                        "test"))) {
            List<String> command = new ArrayList<>(List.of("git", "-C", root.toString()));
            command.addAll(args);
            Proc.of(command)
                    .env("GIT_CONFIG_GLOBAL", emptyConfig.toString())
                    .env("GIT_CONFIG_NOSYSTEM", "1")
                    .quiet()
                    .check();
        }
    }

    private static Result export(Path root, Path dest, @Nullable Path message) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(buffer, true, StandardCharsets.UTF_8);
        int code = new PublicTree(root, out).export(dest, message);
        return new Result(code, buffer.toString(StandardCharsets.UTF_8));
    }

    @Nested
    @DisplayName("export 테스트")
    class ExportTest {

        @Test
        @DisplayName("지금 커밋을 꺼내고 공개하지 않는 경로와 추적하지 않는 파일은 넣지 않는다(실행 권한은 그대로)")
        void export_healthyRepo_writesTreeWithoutExcluded(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp.resolve("repo"));
            Files.writeString(root.resolve("untracked.txt"), "추적하지 않는 파일\n");
            Path dest = temp.resolve("out");

            // When
            Result result = export(root, dest, null);

            // Then
            assertThat(result.code()).as(result.out())
                    .isZero();
            assertThat(PublicTree.files(dest)).containsExactly("NOTICE", "run.sh", "scripts/public/allow.txt",
                    "scripts/public/exclude.txt", "scripts/public/placeholders.txt", "src/readme.md");
            assertThat(dest.resolveSibling("out.partial")).doesNotExist();
            if (ExecutableBits.posix(dest)) {
                assertThat(Files.isExecutable(dest.resolve("run.sh"))).isTrue();
                assertThat(Files.isExecutable(dest.resolve("src/readme.md"))).isFalse();
            }
        }

        @Test
        @DisplayName("커밋하지 않은 변경이 있으면 꺼내지 않는다")
        void export_uncommittedChange_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp.resolve("repo"));
            Files.writeString(root.resolve("src/readme.md"), "고쳤지만 커밋하지 않음\n");
            Path dest = temp.resolve("out");

            // When
            Result result = export(root, dest, null);

            // Then
            assertThat(result.code()).isEqualTo(Exit.FAIL);
            assertThat(result.out()).contains("커밋하지 않은 변경");
            assertThat(dest).doesNotExist();
        }

        @Test
        @DisplayName("공개할 파일에 금지 단어가 있으면 꺼내지 않고 낱말은 찍지 않는다")
        void export_forbiddenWordInPublicFile_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp.resolve("repo"));
            Files.writeString(root.resolve("src/leak.md"), "여기에 " + WORD + "\n");
            commit(root);
            Path dest = temp.resolve("out");

            // When
            Result result = export(root, dest, null);

            // Then
            assertThat(result.code()).isEqualTo(Exit.FAIL);
            assertThat(result.out()).contains("forbidden-word: 1곳", "src/leak.md:1")
                    .doesNotContain(WORD);
            assertThat(dest).doesNotExist();
        }

        @Test
        @DisplayName("공개 커밋 메시지 파일에 금지 단어가 있으면 꺼내지 않는다")
        void export_forbiddenWordInMessage_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp.resolve("repo"));
            Path message = temp.resolve("message.txt");
            Files.writeString(message, "첫 공개\n\n" + WORD + " 관련\n");
            Path dest = temp.resolve("out");

            // When
            Result result = export(root, dest, message);

            // Then
            assertThat(result.code()).isEqualTo(Exit.FAIL);
            assertThat(result.out()).contains("forbidden-word(커밋 메시지): 1곳", "message.txt:3")
                    .doesNotContain(WORD);
            assertThat(dest).doesNotExist();
        }

        @Test
        @DisplayName("자리 표시가 남아 있으면 꺼내던 폴더를 지우고 결과 폴더를 만들지 않는다")
        void export_placeholderLeft_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp.resolve("repo"));
            Files.writeString(root.resolve("src/readme.md"), "저장소: " + PLACEHOLDER + "\n");
            commit(root);
            Path dest = temp.resolve("out");

            // When
            Result result = export(root, dest, null);

            // Then
            assertThat(result.code()).isEqualTo(Exit.FAIL);
            assertThat(result.out()).contains("자리 표시가 남았습니다: src/readme.md:1: " + PLACEHOLDER);
            assertThat(dest).doesNotExist();
            assertThat(temp.resolve("out.partial")).doesNotExist();
        }

        @Test
        @DisplayName("NOTICE가 없거나 저작권자 줄의 연도·이름이 비면 꺼내지 않는다")
        void export_noticeWithoutCopyright_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp.resolve("repo"));
            Files.writeString(root.resolve("NOTICE"), "KASL\nCopyright 연도 이름\n");
            commit(root);

            // When
            Result result = export(root, temp.resolve("out"), null);
            Files.delete(root.resolve("NOTICE"));
            commit(root);
            Result missing = export(root, temp.resolve("out2"), null);

            // Then
            assertThat(result.code()).isEqualTo(Exit.FAIL);
            assertThat(result.out()).contains("NOTICE에 저작권자 줄");
            assertThat(missing.code()).isEqualTo(Exit.FAIL);
            assertThat(missing.out()).contains("NOTICE가 없습니다");
        }

        @Test
        @DisplayName("자리 표시 목록이 없으면 꺼내지 않는다(목록 없이 통과하지 않는다)")
        void export_noPlaceholderList_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp.resolve("repo"));
            Files.delete(root.resolve("scripts/public/placeholders.txt"));
            commit(root);

            // When
            Result result = export(root, temp.resolve("out"), null);

            // Then
            assertThat(result.code()).isEqualTo(Exit.FAIL);
            assertThat(result.out()).contains("자리 표시 목록");
        }
    }

    @Nested
    @DisplayName("excludedLeft 테스트")
    class ExcludedLeftTest {

        @Test
        @DisplayName("제외 경로 아래의 파일과 git 폴더를 찾는다(이름이 비슷한 다른 경로는 아니다)")
        void excludedLeft_findsExcludedAndGit() {
            // Given
            List<String> files = List.of("internal-docs/design/a.md", "internal-docs-public/b.md", ".git/HEAD",
                    "src/a.md");

            // When
            List<String> problems = PublicTree.excludedLeft(files, List.of("internal-docs/"));

            // Then
            assertThat(problems).containsExactly("공개하지 않는 경로가 남았습니다: internal-docs/design/a.md",
                    "git 폴더가 들어 있습니다: .git/HEAD");
        }
    }

    @Nested
    @DisplayName("refuse 테스트")
    class RefuseTest {

        @Test
        @DisplayName("저장소 안은 build/ 아래만, 비어 있지 않은 다른 폴더는 받지 않는다")
        void refuse_folders(@TempDir Path temp) throws IOException {
            // Given
            Path root = temp.resolve("repo");
            Files.createDirectories(root);
            Path full = temp.resolve("full");
            Files.createDirectories(full);
            Files.writeString(full.resolve("a.txt"), "a");

            // When, Then
            assertThat(BuildPublicTreeCommand.refuse(root, root.resolve("build/public-tree"), true)).isNull();
            assertThat(BuildPublicTreeCommand.refuse(root, root.resolve("docs/out"), false)).contains("build/ 아래");
            assertThat(BuildPublicTreeCommand.refuse(root, root.resolve("build"), false)).contains("build/ 아래");
            assertThat(BuildPublicTreeCommand.refuse(root, temp, false)).contains("저장소를 담은 폴더");
            assertThat(BuildPublicTreeCommand.refuse(root, full, false)).contains("비어 있지 않습니다");
            assertThat(BuildPublicTreeCommand.refuse(root, temp.resolve("new"), false)).isNull();
        }
    }
}
