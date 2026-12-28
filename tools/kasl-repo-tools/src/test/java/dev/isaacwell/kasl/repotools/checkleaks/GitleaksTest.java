package dev.isaacwell.kasl.repotools.checkleaks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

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

import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.repotools.checkimages.CheckImages;

/**
 * gitleaks 설정의 자기 검사와 커밋 범위 검사. 같은 자기 검사를 {@code check leaks}도 gitleaks를 돌리기 전에 늘 한다.
 *
 * <p>
 * 고정 이미지를 준비하지 못하는 PC(Podman이 없거나 이미지를 받지 못함)에서는 이미지가 필요한 테스트를 건너뛴다. 그때는 {@code check leaks}의 gitleaks가 건너뛴 검사로 드러난다.
 */
class GitleaksTest {

    /** 출력을 모으는 자리. */
    private record BufferIo(Path root, PrintStream log, ByteArrayOutputStream buffer) implements Gitleaks.Io {

        static BufferIo of(Path root) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            return new BufferIo(root, new PrintStream(buffer, true, StandardCharsets.UTF_8), buffer);
        }

        @Override
        public int exec(List<String> command) {
            return Proc.of(command)
                    .dir(root)
                    .quiet()
                    .run()
                    .exitCode();
        }

        @Override
        public int exec(List<String> command, Path output) {
            return Proc.of(command)
                    .dir(root)
                    .stdout(Sink.append(output))
                    .mergeStderr()
                    .run()
                    .exitCode();
        }

        @Override
        public boolean terminated() {
            return false;
        }

        String text() {
            return buffer.toString(StandardCharsets.UTF_8);
        }
    }

    /** 저장소 루트(테스트의 작업 폴더는 tools/kasl-repo-tools다). */
    private static Path createRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    /** 저장소에 고정한 gitleaks 이미지. 준비하지 못하면 테스트를 건너뛴다. */
    private static String prepareImage() {
        String image = CheckImages.image(createRoot().resolve(CheckImages.FILE), "IMAGE_GITLEAKS");
        String missing = CheckImages.prepare(image, line -> {
        });
        assumeTrue(missing == null, "gitleaks 이미지를 준비하지 못했습니다: " + missing);
        return image;
    }

    @Nested
    @DisplayName("selfTest 테스트")
    class SelfTestTest {

        @Test
        @DisplayName("저장소의 .gitleaks.toml은 심어 둔 토큰을 잡고 허용한 줄만 지나보낸다")
        void selfTest_repositoryConfig_passes(@TempDir Path dir) throws Exception {
            // Given
            String image = prepareImage();
            Path root = createRoot();
            assumeTrue(Files.isRegularFile(root.resolve(".gitleaks.toml")));
            boolean passed;

            BufferIo io = BufferIo.of(root);

            // When
            passed = new Gitleaks(false, image).selfTest(io, dir.resolve("work"));

            // Then
            assertThat(passed).isTrue();
            assertThat(io.text()).contains(
                    "확인: gitleaks 설정의 자기 검사: 허용한 파일에 심은 다른 토큰도 잡습니다(허용이 파일 전체가 아닙니다)");
        }

        @Test
        @DisplayName("허용이 파일 전체로 번진 설정이면 자기 검사가 실패한다")
        void selfTest_fileWideAllowlist_fails(@TempDir Path dir) throws Exception {
            // Given
            String image = prepareImage();
            Files.writeString(dir.resolve(".gitleaks.toml"), """
                    [extend]
                    useDefault = true

                    [allowlist]
                    paths = ['''member\\.spec\\.ts$''']
                    """);
            boolean passed;

            BufferIo io = BufferIo.of(dir);

            // When
            passed = new Gitleaks(false, image).selfTest(io, dir.resolve("work"));

            // Then
            assertThat(passed).isFalse();
        }
    }

    /** 지어낸 토큰. 이 파일이 검사에 걸리지 않게 나눠 적는다. */
    private static final String FAKE_TOKEN = "ghp_" + "aB3dE5fG7hJ9kL1mN3" + "pQ5rS7tU9vW1xY3zA5";

    /** 저장소의 gitleaks 설정을 둔 임시 저장소에 커밋 둘(그림만 바꾼 커밋 하나 포함)을 만든다. */
    private static Path createHistory(Path dir) throws IOException {
        Path repo = TestGit.init(dir.resolve("repo"));
        Files.copy(createRoot().resolve(".gitleaks.toml"), repo.resolve(".gitleaks.toml"));
        Files.writeString(repo.resolve("a.ts"), "const name = \"example\";\n");
        TestGit.commitAll(repo, "첫 커밋");
        Files.write(repo.resolve("image.bin"), new byte[]{0, 1, 2, 3});
        TestGit.commitAll(repo, "그림만 더함");
        Files.writeString(repo.resolve("a.ts"), "const name = \"example2\";\n");
        TestGit.commitAll(repo, "글자를 고침");
        return repo;
    }

    @Nested
    @DisplayName("scanCommits 테스트")
    class ScanCommitsTest {

        @Test
        @DisplayName("깨끗한 범위는 통과하고, 훑은 커밋 수가 글자 차이가 있는 커밋 수와 같다(그림만 바꾼 커밋은 세지 않는다)")
        void scanCommits_cleanRange_passes(@TempDir Path dir) throws Exception {
            // Given
            String image = prepareImage();
            Path repo = createHistory(dir);
            BufferIo io = BufferIo.of(repo);

            // When
            int code = new Gitleaks(false, image).scanCommits(io, dir.resolve("work"), "HEAD");

            // Then
            assertThat(code).as(io.text())
                    .isZero();
            assertThat(io.text()).contains("커밋 범위의 커밋 2개");
        }

        @Test
        @DisplayName("지금 트리에서 지운 토큰도 범위의 커밋에 있으면 실패하고, 찾은 값은 찍지 않는다")
        void scanCommits_tokenInHistory_fails(@TempDir Path dir) throws Exception {
            // Given
            String image = prepareImage();
            Path repo = createHistory(dir);
            Files.writeString(repo.resolve("config.ts"), "const token = \"" + FAKE_TOKEN + "\";\n");
            TestGit.commitAll(repo, "토큰을 넣음");
            Files.delete(repo.resolve("config.ts"));
            TestGit.commitAll(repo, "토큰을 지움");
            BufferIo io = BufferIo.of(repo);

            // When
            int code = new Gitleaks(false, image).scanCommits(io, dir.resolve("work"), "HEAD~2..HEAD");

            // Then
            assertThat(code).isEqualTo(Exit.FAIL);
            assertThat(io.text()).contains("커밋 범위에서 비밀 값을 찾았습니다")
                    .doesNotContain(FAKE_TOKEN);
        }

        @Test
        @DisplayName("git worktree에서도 공통 git 폴더를 붙여 범위의 커밋을 모두 훑는다")
        void scanCommits_worktree_scansAllCommits(@TempDir Path dir) throws Exception {
            // Given
            String image = prepareImage();
            Path repo = createHistory(dir);
            Path worktree = dir.resolve("wt");
            TestGit.git(repo, "-C", repo.toString(), "worktree", "add", "--quiet", "-b", "side", worktree.toString());
            BufferIo io = BufferIo.of(worktree);

            // When
            int code = new Gitleaks(false, image).scanCommits(io, dir.resolve("work"), "HEAD~2..HEAD");

            // Then
            assertThat(code).as(io.text())
                    .isZero();
            assertThat(io.text()).contains("커밋 범위의 커밋 1개");
        }

        @Test
        @DisplayName("풀지 못하는 범위는 gitleaks를 돌리지 않고 실패한다")
        void scanCommits_unknownRange_fails(@TempDir Path dir) throws Exception {
            // Given
            Path repo = createHistory(dir);
            BufferIo io = BufferIo.of(repo);

            // When
            int code = new Gitleaks(false, "image", (image, say) -> null).scanCommits(io, dir.resolve("work"),
                    "nosuch..HEAD");

            // Then
            assertThat(code).isEqualTo(Exit.FAIL);
            assertThat(io.text()).contains("커밋 범위를 풀지 못했습니다");
        }
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("이미지를 준비하지 못하면 건너뛴 검사(77)로 끝내고 SKIPPED 줄을 낸다")
        void run_imageMissing_skipped(@TempDir Path dir) throws IOException {
            // Given
            BufferIo io = BufferIo.of(dir);
            Gitleaks gitleaks = new Gitleaks(false, "image", (image, say) -> "이미지를 받지 못했습니다");

            // When
            int code = gitleaks.run(io, dir.resolve("work"));

            // Then
            assertThat(code).isEqualTo(Exit.SKIPPED);
            assertThat(io.text()).contains("SKIPPED:");
        }

        @Test
        @DisplayName("--require-gitleaks면 이미지를 준비하지 못했을 때 건너뛰지 않고 실패(1)한다")
        void run_requireGitleaksImageMissing_fails(@TempDir Path dir) throws IOException {
            // Given
            BufferIo io = BufferIo.of(dir);
            Gitleaks gitleaks = new Gitleaks(true, "image", (image, say) -> "이미지를 받지 못했습니다");

            // When
            int code = gitleaks.run(io, dir.resolve("work"));

            // Then
            assertThat(code).isEqualTo(Exit.FAIL);
            assertThat(io.text()).doesNotContain("SKIPPED:");
        }
    }
}
