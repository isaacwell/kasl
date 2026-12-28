package dev.isaacwell.kasl.repotools.manual;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;

/**
 * 운영자 설명서의 원고 검사({@code check manual operator}). 테스트용 원고({@code frontend/scripts/manual/fixtures/sample})를 복사하고, 틀린 내용을
 * 담은 셋째 장을 더해 검사가 잡는지 본다. node나 {@code frontend/node_modules}가 없으면 건너뛴다.
 */
class ManualPdfCommandTest {

    private static Path repoRoot() {
        return Workspace.detect(Map.of(), Path.of("")
                .toAbsolutePath())
                .root();
    }

    private static Path createManual(Path dir, @Nullable String broken) throws IOException {
        Path root = repoRoot();
        assumeTrue(Tools.has("node") && Files.isDirectory(root.resolve("frontend/node_modules/markdown-it")),
                "node와 frontend/node_modules가 있어야 합니다(npm --prefix frontend ci)");
        Path fixture = root.resolve("frontend/scripts/manual/fixtures/sample");
        Path manual = dir.resolve("manual");
        // repo-walk-allowed: 테스트용 원고 폴더라 빌드·테스트가 그 안에 파일을 만들지 않는다. 폴더째 복사하려고 폴더도 받는다
        try (Stream<Path> files = Files.walk(fixture)) {
            for (Path source : files.toList()) {
                Path target = manual.resolve(fixture.relativize(source)
                        .toString());
                if (Files.isDirectory(source)) {
                    Files.createDirectories(target);
                } else {
                    Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
        if (broken != null) {
            Files.writeString(manual.resolve("operator/03-broken.md"),
                    "---\ntitle: 깨뜨린 장\n---\n\n## 절\n\n" + broken + "\n");
        }
        return manual;
    }

    private static ProcResult check(Path manual, String... extra) {
        List<String> args = new ArrayList<>(List.of("--check", ManualPdfCommand.OPERATOR, "--root", manual.toString()));
        args.addAll(List.of(extra));
        return ManualPdfCommand.proc(repoRoot(), args)
                .capture()
                .mergeStderr()
                .run();
    }

    @Nested
    @DisplayName("run 테스트 (--check)")
    class RunTest {

        @Test
        @DisplayName("테스트용 원고는 경고 없이 통과한다")
        void run_sampleManual_passes(@TempDir Path dir) throws IOException {
            // Given
            Path manual = createManual(dir, null);

            // When
            ProcResult result = check(manual);

            // Then
            assertThat(result.exitCode()).isZero();
            assertThat(result.stdout()).contains("원고 검사 통과: operator")
                    .doesNotContain("경고:");
        }

        @Test
        @DisplayName("모르는 변수는 실패한다")
        void run_unknownVariable_fails(@TempDir Path dir) throws IOException {
            // Given
            Path manual = createManual(dir, "{{site_nam}}의 화면입니다.");

            // When
            ProcResult result = check(manual);

            // Then
            assertThat(result.exitCode()).isEqualTo(1);
            assertThat(result.stdout()).contains("모르는 변수 {{site_nam}}");
        }

        @Test
        @DisplayName("모르는 조건은 실패한다")
        void run_unknownCondition_fails(@TempDir Path dir) throws IOException {
            // Given
            Path manual = createManual(dir, "<!-- if modul:member -->\n문단\n<!-- endif -->");

            // When
            ProcResult result = check(manual);

            // Then
            assertThat(result.exitCode()).isEqualTo(1);
            assertThat(result.stdout()).contains("모르는 조건 modul");
        }

        @Test
        @DisplayName("모르는 모듈 값은 실패한다")
        void run_unknownModuleValue_fails(@TempDir Path dir) throws IOException {
            // Given
            Path manual = createManual(dir, "<!-- if module:forum -->\n문단\n<!-- endif -->");

            // When
            ProcResult result = check(manual);

            // Then
            assertThat(result.exitCode()).isEqualTo(1);
            assertThat(result.stdout()).contains("module의 값은");
        }

        @Test
        @DisplayName("닫히지 않은 조건은 실패한다")
        void run_unclosedCondition_fails(@TempDir Path dir) throws IOException {
            // Given
            Path manual = createManual(dir, "<!-- if signup:invite -->\n닫지 않은 문단");

            // When
            ProcResult result = check(manual);

            // Then
            assertThat(result.exitCode()).isEqualTo(1);
            assertThat(result.stdout()).contains("닫히지 않았습니다");
        }

        @Test
        @DisplayName("여는 표시 없는 endif는 실패한다")
        void run_strayEndif_fails(@TempDir Path dir) throws IOException {
            // Given
            Path manual = createManual(dir, "문단\n<!-- endif -->");

            // When
            ProcResult result = check(manual);

            // Then
            assertThat(result.exitCode()).isEqualTo(1);
            assertThat(result.stdout()).contains("없이 <!-- endif -->");
        }

        @Test
        @DisplayName("줄 가운데의 조건 표시는 실패한다")
        void run_inlineCondition_fails(@TempDir Path dir) throws IOException {
            // Given
            Path manual = createManual(dir, "문단 <!-- if module:ai --> 안의 표시");

            // When
            ProcResult result = check(manual);

            // Then
            assertThat(result.exitCode()).isEqualTo(1);
            assertThat(result.stdout()).contains("줄에 혼자 두세요");
        }

        @Test
        @DisplayName("머리말의 모르는 모듈은 실패한다")
        void run_unknownFrontMatterModule_fails(@TempDir Path dir) throws IOException {
            // Given
            Path manual = createManual(dir, null);
            Files.writeString(manual.resolve("operator/03-broken.md"),
                    "---\ntitle: 모르는 모듈의 장\nmodules: [forum]\n---\n\n문단\n");

            // When
            ProcResult result = check(manual);

            // Then
            assertThat(result.exitCode()).isEqualTo(1);
            assertThat(result.stdout()).contains("머리말의 모르는 모듈 forum");
        }

        @Test
        @DisplayName("모듈 없는 사이트에서 빠지는 장을 가리키는 링크는 실패한다")
        void run_linkToExcludedChapter_fails(@TempDir Path dir) throws IOException {
            // Given
            Path manual = createManual(dir, "회원 데이터는 [회원 데이터](02-members.md) 장을 봅니다.");

            // When
            ProcResult result = check(manual, "--site", manual.resolve("core-only.yaml")
                    .toString());

            // Then
            assertThat(result.exitCode()).isEqualTo(1);
            assertThat(result.stdout()).contains("빠지는 장(02-members.md)");
        }

        @Test
        @DisplayName("이미지를 쓰면 실패한다(운영자 설명서는 터미널 출력만 쓴다)")
        void run_image_fails(@TempDir Path dir) throws IOException {
            // Given
            Path manual = createManual(dir, "![서버 화면](../images/operator/server.png)");

            // When
            ProcResult result = check(manual);

            // Then
            assertThat(result.exitCode()).isEqualTo(1);
            assertThat(result.stdout()).contains("operator/03-broken.md:7: 이미지를 쓰지 마세요");
        }

        @Test
        @DisplayName("운영자 설명서는 서버의 KASL 명령을 다루므로 KASL을 써도 통과한다")
        void run_productNameInOperator_passes(@TempDir Path dir) throws IOException {
            // Given
            Path manual = createManual(dir, "KASL 서버 도구를 새 버전으로 바꿉니다.");

            // When
            ProcResult result = check(manual);

            // Then
            assertThat(result.exitCode()).isZero();
        }

        @Test
        @DisplayName("설명서의 권(operator)을 적지 않으면 사용법 오류(2)로 멈춘다")
        void run_withoutVolume_usageError() {
            // Given
            Path root = repoRoot();
            assumeTrue(Tools.has("node") && Files.isDirectory(root.resolve("frontend/node_modules/markdown-it")),
                    "node와 frontend/node_modules가 있어야 합니다(npm --prefix frontend ci)");

            // When
            ProcResult result = ManualPdfCommand.proc(root, List.of("--check"))
                    .capture()
                    .mergeStderr()
                    .run();

            // Then
            assertThat(result.exitCode()).isEqualTo(2);
            assertThat(result.stdout()).contains("설명서의 권을 지정하세요: operator");
        }

        @Test
        @DisplayName("저장소의 운영자 설명서는 경고 없이 통과한다")
        void run_repositoryManual_passes() {
            // Given
            Path root = repoRoot();
            assumeTrue(Tools.has("node") && Files.isDirectory(root.resolve("frontend/node_modules/markdown-it")),
                    "node와 frontend/node_modules가 있어야 합니다(npm --prefix frontend ci)");

            // When
            ProcResult result = check(root.resolve("docs/manual"));

            // Then
            assertThat(result.exitCode()).isZero();
            assertThat(result.stdout()).contains("원고 검사 통과: operator")
                    .doesNotContain("경고:");
        }
    }

    @Nested
    @DisplayName("commands 테스트")
    class CommandsTest {

        @Test
        @DisplayName("등록 경로는 권을 적은 build manual operator와 check manual operator뿐이다(권은 생략할 수 없다)")
        void commands_paths_requireVolume() {
            // When
            List<Command> commands = ManualPdfCommand.commands();

            // Then
            assertThat(commands).extracting(Command::name)
                    .containsExactly("build manual operator", "check manual operator");
        }
    }
}
