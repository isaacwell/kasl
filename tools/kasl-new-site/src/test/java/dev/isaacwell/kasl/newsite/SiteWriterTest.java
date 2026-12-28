package dev.isaacwell.kasl.newsite;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** git 저장소를 만드는 일의 결과와 그 알림. */
class SiteWriterTest {

    @Nested
    @DisplayName("gitInit 테스트")
    class GitInitTest {

        @Test
        @DisplayName("git init이 실패하면 git이 없는 것과 구분해 알리고 git의 출력을 보인다")
        void gitInit_initFails_returnsFailedWithOutput(@TempDir Path target) throws Exception {
            // Given: .git이 폴더도 gitfile도 아니면 git init이 실패한다
            Files.writeString(target.resolve(".git"), "broken\n", StandardCharsets.UTF_8);
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            SiteWriter.GitInit result = SiteWriter.gitInit(target, List.of(),
                    new PrintStream(out, true, StandardCharsets.UTF_8));

            // Then
            assertThat(result).isEqualTo(SiteWriter.GitInit.FAILED);
            assertThat(out.toString(StandardCharsets.UTF_8)).contains(".git");
            assertThat(NewSiteCli.noRepositoryNotice(result, true)).contains("git init이 실패해")
                    .doesNotContain("git이 없어");
            assertThat(NewSiteCli.noRepositoryNotice(SiteWriter.GitInit.NO_GIT, true)).contains("git이 없어");
        }

        @Test
        @DisplayName("저장소를 만들고 파일을 스테이징하면 DONE이다")
        void gitInit_newFolder_returnsDone(@TempDir Path target) throws Exception {
            // Given
            Files.writeString(target.resolve("a.txt"), "a\n", StandardCharsets.UTF_8);

            // When
            SiteWriter.GitInit result = SiteWriter.gitInit(target, List.of(),
                    new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));

            // Then
            assertThat(result).isEqualTo(SiteWriter.GitInit.DONE);
            assertThat(target.resolve(".git/index")).isRegularFile();
        }
    }
}
