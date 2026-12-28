package dev.isaacwell.kasl.repotools.newsite;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.Workspace;

class NewSiteCommandTest {

    private static final NewSiteCommand.Preparer NO_PREPARE = (context, gradle, npm) -> {
        throw new AssertionError("준비하지 않아야 하는데 준비했습니다");
    };

    private static final List<String> REQUIRED = List.of("--set", "site_code=church", "--set",
            "site_domain=example.org",
            "--set", "legal_organization_type=nonprofit", "--set", "legal_processor_name=데모교회", "--set", "ci=github",
            "--set", "legal_child_protection=none", "--set", "legal_sensitive_membership=no", "--set",
            "legal_telecom_business=no", "--set", "legal_damage_guarantee=below", "--set", "legal_ciso=designate",
            "--set",
            "legal_records_retention_years=3", "--set", "legal_records_retention_reason=분쟁에 답하기 위해", "--set",
            "legal_request_documents_retention_months=later", "--set", "legal_review_records_retention_years=3",
            "--set",
            "legal_review_records_retention_reason=이행을 보이기 위해", "--yes", "--no-git");

    private static List<String> args(String... head) {
        List<String> args = new ArrayList<>(List.of(head));
        args.addAll(REQUIRED);
        return args;
    }

    private static Context createContext(Path root, ByteArrayOutputStream out) {
        PrintStream stream = new PrintStream(out, true, StandardCharsets.UTF_8);
        return new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(), stream, stream, new Cleanups());
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("기본값으로 이 저장소의 build/repo와 build/npm을 가리키는 사이트를 만든다")
        void run_defaults_pointToRepoBuild(@TempDir Path root) throws Exception {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            List<String> prepared = new ArrayList<>();
            NewSiteCommand command = new NewSiteCommand(new ByteArrayInputStream(new byte[0]), (context, gradle,
                    npm) -> {
                prepared.add(gradle + "/" + npm);
                return 0;
            });

            // When
            int code = command.run(createContext(root, out), args("site"));

            // Then: npm의 file: 경로는 Windows에서도 /로 적는다(C:/Users/...)
            assertThat(code).as(out.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(Files.readString(root.resolve("site/gradle.properties"))).contains("kaslRepo=" + root.resolve(
                    "build/repo")
                    .toUri());
            assertThat(Files.readString(root.resolve("site/frontend/package.json")))
                    .contains("file:" + root.resolve("build/npm")
                            .toString()
                            .replace('\\', '/') + "/isaacwell-kasl-");
            assertThat(prepared).containsExactly("true/true");
            assertThat(out.toString(StandardCharsets.UTF_8)).doesNotContain("아직 없습니다");
        }

        @Test
        @DisplayName("--kasl-repo를 주면 npm 패키지만 만들고, 준비가 실패하면 사이트를 쓰지 않는다")
        void run_givenRepoAndPrepareFails_writesNothing(@TempDir Path root) {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            List<String> prepared = new ArrayList<>();
            NewSiteCommand command = new NewSiteCommand(new ByteArrayInputStream(new byte[0]), (context, gradle,
                    npm) -> {
                prepared.add(gradle + "/" + npm);
                return 1;
            });

            // When
            int code = command.run(createContext(root, out), args("site", "--kasl-repo", "r"));

            // Then
            assertThat(code).isEqualTo(1);
            assertThat(prepared).containsExactly("false/true");
            assertThat(root.resolve("site")).doesNotExist();
        }

        @Test
        @DisplayName("--skip-build면 만들지 않고, 기본 폴더가 없으면 질문 전에 멈춘다")
        void run_skipBuildWithoutRepo_stops(@TempDir Path root) throws Exception {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            NewSiteCommand command = new NewSiteCommand(new ByteArrayInputStream(new byte[0]), NO_PREPARE);
            Files.createDirectories(root.resolve("build/npm"));

            // When
            int missing = command.run(createContext(root, out), args("missing", "--skip-build"));
            Files.createDirectories(root.resolve("build/repo"));
            int present = command.run(createContext(root, out), args("present", "--skip-build"));

            // Then
            assertThat(List.of(missing, present)).containsExactly(1, 0);
            assertThat(out.toString(StandardCharsets.UTF_8)).contains(
                    "build/repo가 없습니다.\n  --skip-build 없이 실행하거나 ./kasl-repo build packages를 먼저 실행하세요");
            assertThat(root.resolve("missing")).doesNotExist();
            assertThat(root.resolve("present/gradle.properties")).exists();
        }

        @Test
        @DisplayName("준 --kasl-repo, --npm-dir는 바꾸지 않는다")
        void withDefaults_givenOptions_kept(@TempDir Path root) {
            // When
            List<String> args = NewSiteCommand.withDefaults(createContext(root, new ByteArrayOutputStream()),
                    List.of("x", "--kasl-repo", "r", "--npm-dir", "n"));

            // Then
            assertThat(args).containsExactly("x", "--kasl-repo", "r", "--npm-dir", "n");
        }

        @Test
        @DisplayName("--answers-template이면 폴더 저장소 인자를 더하지 않고 견본만 쓴다")
        void run_answersTemplate_writesTemplateOnly(@TempDir Path root) throws Exception {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            NewSiteCommand command = new NewSiteCommand(new ByteArrayInputStream(new byte[0]), NO_PREPARE);

            // When
            int code = command.run(createContext(root, out), List.of("--answers-template", "answers.txt"));

            // Then
            assertThat(code).as(out.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(Files.readString(root.resolve("answers.txt"))).contains("#site_code=");
        }
    }
}
