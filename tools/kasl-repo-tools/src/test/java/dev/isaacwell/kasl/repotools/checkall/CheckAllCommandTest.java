package dev.isaacwell.kasl.repotools.checkall;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.repotools.CheckoutId;

/**
 * {@code check all}의 옵션과 환경 변수: 남은 컨테이너 고르기, 가짜 단계의 거부, 물려받은 환경 변수, {@code --list}, 생성 파일의 변경 찾기.
 */
class CheckAllCommandTest {

    record Outcome(int code, String out, String err) {
    }

    private static Outcome run(Path root, Map<String, String> env, String... args) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        Context context = new Context(new Workspace(root, Workspace.Kind.KASL), root, env,
                new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8),
                new Cleanups());
        int code = new CheckAllCommand().run(context, List.of(args));
        // 출력은 println이라 OS의 줄바꿈(Windows는 CRLF)으로 끝나므로 비교하기 전에 \n으로 맞춘다
        return new Outcome(code, out.toString(StandardCharsets.UTF_8)
                .replace(System.lineSeparator(), "\n"),
                err.toString(StandardCharsets.UTF_8)
                        .replace(System.lineSeparator(), "\n"));
    }

    @Nested
    @DisplayName("containerPrefixes 테스트")
    class ContainerPrefixesTest {

        @Test
        @DisplayName("test e2e demo·test upgrade의 남은 컨테이너는 이 작업 트리의 것만 본다")
        void containerPrefixes_root_includesCheckoutId(@TempDir Path root) {
            // Given
            String id = CheckoutId.of(root);

            // When
            List<String> prefixes = CheckAllCommand.containerPrefixes(root);

            // Then
            assertThat(prefixes).containsExactly("demoe2e-" + id + "-", "demoupg-" + id + "-", "tplchk", "kasl-dev-");
        }
    }

    @Nested
    @DisplayName("leftovers 테스트")
    class LeftoversTest {

        @Test
        @DisplayName("남은 컨테이너와 check deploy의 볼륨을 고르고, 일부러 남겨 두는 볼륨(데모 DB, Trivy 캐시)은 고르지 않는다")
        void leftovers_containersAndVolumes_picksRunScoped(@TempDir Path root) {
            // Given
            List<String> containers = List.of("kasl-dev-linuxbox-00abc1", "other");
            List<String> volumes = List.of("kasl-dev-linuxbox-00abc1", "kasl-dev-db-data", "kasl-dev-trivy-cache");

            // When
            List<String> leftovers = CheckAllCommand.leftovers(containers, volumes,
                    CheckAllCommand.containerPrefixes(root), CheckAllCommand.volumePrefixes(root));

            // Then
            assertThat(leftovers).containsExactly("컨테이너 kasl-dev-linuxbox-00abc1", "볼륨 kasl-dev-linuxbox-00abc1");
        }

        @Test
        @DisplayName("check deploy가 남긴 것은 demo reset이 아니라 다음 check deploy가 지운다고 알린다")
        void leftoverAdvice_linuxBox_pointsToCheckDeploy() {
            // When
            String advice = CheckAllCommand
                    .leftoverAdvice(List.of("컨테이너 kasl-dev-linuxbox-00abc1", "볼륨 kasl-dev-linuxbox-00abc1"));

            // Then
            assertThat(advice).contains("다음 ./kasl-repo check deploy가 지웁니다")
                    .doesNotContain("demo reset");
        }

        @Test
        @DisplayName("섞여 있으면 남긴 명령마다 지우는 법을 모두 알린다")
        void leftoverAdvice_mixed_listsEach() {
            // When
            String advice = CheckAllCommand.leftoverAdvice(List.of("컨테이너 kasl-dev-db", "컨테이너 tplchk00abc1-app",
                    "컨테이너 kasl-dev-chk-caddy", "컨테이너 demoupg-x-db"));

            // Then
            assertThat(advice).contains("demo reset", "test new-site", "check deploy", "test upgrade");
        }
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("자기 검사용 환경 변수만 남아 있으면 아무것도 돌리지 않고 거부한다(2)")
        void run_leftoverFakeEnv_isRefused(@TempDir Path root) throws Exception {
            // Given
            Map<String, String> env = Map.of(CheckAllCommand.FAKE_ENV, root.toString());

            // When
            Outcome outcome = run(root, env, "--only", "leaks");

            // Then
            assertThat(outcome.code()).isEqualTo(2);
            assertThat(outcome.err()).contains("KASL_CHECK_ALL_FAKE_DIR가 남아 있습니다");
            assertThat(outcome.out()).doesNotContain("통과");
        }

        @Test
        @DisplayName("자기 검사용 환경 변수가 남아 있으면 --strict도 거부한다(2)")
        void run_leftoverFakeEnvWithStrict_isRefused(@TempDir Path root) throws Exception {
            // Given
            Map<String, String> env = Map.of(CheckAllCommand.FAKE_ENV, root.toString());

            // When
            Outcome outcome = run(root, env, "--strict");

            // Then
            assertThat(outcome.code()).isEqualTo(2);
            assertThat(outcome.err()).contains("KASL_CHECK_ALL_FAKE_DIR가 남아 있습니다");
        }

        @Test
        @DisplayName("--selftest-fake는 환경 변수 없이는 거부한다(2)")
        void run_selftestFakeWithoutEnv_isRefused(@TempDir Path root) throws Exception {
            // Given
            Map<String, String> env = Map.of();

            // When
            Outcome outcome = run(root, env, "--selftest-fake");

            // Then
            assertThat(outcome.code()).isEqualTo(2);
            assertThat(outcome.err()).contains("KASL_CHECK_ALL_FAKE_DIR=<가짜 단계 폴더>와 함께");
        }

        @Test
        @DisplayName("--selftest-fake와 --clean-clone은 함께 쓰지 않는다(2)")
        void run_selftestFakeWithCleanClone_isRefused(@TempDir Path root) throws Exception {
            // Given
            Map<String, String> env = Map.of(CheckAllCommand.FAKE_ENV, root.toString());

            // When
            Outcome outcome = run(root, env, "--selftest-fake", "--clean-clone");

            // Then
            assertThat(outcome.code()).isEqualTo(2);
            assertThat(outcome.err()).contains("함께 쓰지 않습니다");
        }

        @Test
        @DisplayName("모르는 옵션은 사용법과 함께 거부한다(2)")
        void run_unknownOption_printsUsage(@TempDir Path root) throws Exception {
            // Given
            Map<String, String> env = Map.of();

            // When
            Outcome outcome = run(root, env, "--nosuch");

            // Then
            assertThat(outcome.code()).isEqualTo(2);
            assertThat(outcome.err()).startsWith("사용법: ./kasl-repo check all");
        }

        @Test
        @DisplayName("--list는 단계 이름을 요약의 순서대로 찍는다")
        void run_list_printsSteps(@TempDir Path root) throws Exception {
            // Given
            Map<String, String> env = Map.of();

            // When
            Outcome outcome = run(root, env, "--list");

            // Then
            assertThat(outcome.out()
                    .lines()).containsExactlyElementsOf(Stages.ALL);
        }

        @Test
        @EnabledOnOs({OS.LINUX, OS.MAC})
        @DisplayName("가짜 단계 폴더의 스크립트를 단계로 돌리고 물려받은 KASL_* 변수를 알린 뒤 단계에서 지운다")
        void run_fakeDir_runsScriptsWithClearedEnv(@TempDir Path root) throws Exception {
            // Given
            Path fake = Files.createDirectories(root.resolve("fake"));
            Path script = Files.writeString(fake.resolve("schema-sql"),
                    "#!/bin/sh\necho \"SKIPPED: 기준선: 없음\"\nenv | grep '^KASL_' || true\n");
            FileOps.makeExecutable(script);
            Map<String, String> env = Map.of(CheckAllCommand.FAKE_ENV, fake.toString(), "KASL_PUBLIC_ROOT", "/nowhere");

            // When
            Outcome outcome = run(root, env, "--selftest-fake", "--jobs", "2");

            // Then
            assertThat(outcome.code()).isZero();
            assertThat(outcome.out())
                    .startsWith("알림: 물려받은 환경 변수 2개를 지우고 실행합니다: KASL_CHECK_ALL_FAKE_DIR KASL_PUBLIC_ROOT\n")
                    .endsWith("가짜 단계 검사 통과(건너뛴 검사 1건: schema-sql)\n");
        }
    }

    @Nested
    @DisplayName("clearedEnv 테스트")
    class ClearedEnvTest {

        @Test
        @DisplayName("KASL_로 시작하는 변수를 지우고 포트·컨테이너 도구·실행 스크립트 변수는 남긴다")
        void clearedEnv_kaslVariables_keepsPortsAndLauncher() {
            // Given
            Map<String, String> env = Map.of("KASL_MIGRATIONS_ROOT", "x", "KASL_E2E_SKIP_BUILD", "1",
                    "KASL_E2E_PORT", "5999", "KASL_CONTAINER", "podman", "KASL_DEV_ROOT", "/r", "KASL_DEV_LAUNCHED",
                    "/r", "PATH", "/bin");

            // When
            Set<String> cleared = CheckAllCommand.clearedEnv(env);

            // Then
            assertThat(cleared).containsExactly("KASL_E2E_SKIP_BUILD", "KASL_MIGRATIONS_ROOT");
        }
    }

    @Nested
    @DisplayName("generatedLines 테스트")
    class GeneratedLinesTest {

        @Test
        @DisplayName("git status의 줄에서 생성 폴더 아래 경로만 고른다(바뀐 것과 새 파일 모두)")
        void generatedLines_porcelain_keepsGeneratedPaths() {
            // Given
            String porcelain = """
                     M frontend/packages/kasl/src/api/generated/schema.ts
                    ?? examples/demo-site/frontend/src/generated/build-settings.ts
                     M frontend/packages/kasl/src/board/types.ts
                    """;

            // When
            List<String> lines = CheckAllCommand.generatedLines(porcelain, true);

            // Then
            assertThat(lines).containsExactly("frontend/packages/kasl/src/api/generated/schema.ts",
                    "examples/demo-site/frontend/src/generated/build-settings.ts");
        }

        @Test
        @DisplayName("커밋이 없는 저장소(git init 뒤 git add -A)에서는 add한 그대로인 파일은 빼고 add한 뒤 바뀌거나 새로 생긴 파일만 고른다")
        void generatedLines_noCommit_keepsOnlyChangesAgainstIndex() {
            // Given
            String porcelain = """
                    A  frontend/packages/kasl/src/api/generated/schema.ts
                    AM examples/demo-site/frontend/src/generated/site-api.ts
                    ?? examples/demo-site/frontend/src/generated/build-settings.ts
                    A  tools/kasl-new-site/src/main/site-template/frontend/src/generated/site-api.ts
                    """;

            // When
            List<String> lines = CheckAllCommand.generatedLines(porcelain, false);

            // Then
            assertThat(lines).containsExactly("examples/demo-site/frontend/src/generated/site-api.ts",
                    "examples/demo-site/frontend/src/generated/build-settings.ts");
        }
    }
}
