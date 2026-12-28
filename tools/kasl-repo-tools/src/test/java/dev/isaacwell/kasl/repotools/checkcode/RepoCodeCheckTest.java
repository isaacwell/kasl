package dev.isaacwell.kasl.repotools.checkcode;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** KASL 저장소의 정적 분석 검사: 대상 고르기와 견본의 기대. 도구를 실제로 돌리는 것은 check code가 한다. */
class RepoCodeCheckTest {

    @Nested
    @DisplayName("expectedSampleFindings 테스트")
    class ExpectedSampleFindingsTest {

        @Test
        @DisplayName("ruleid 주석의 다음 줄을 그 규칙의 기대로 모으고 ok 주석은 기대에 넣지 않는다")
        void expectedSampleFindings_annotations_nextLines() {
            // Given
            Map<String, String> files = Map.of("Sample.java",
                    "class S {\n// ruleid: kasl-a\nbad();\n// ok: kasl-a\ngood();\n}\n");

            // When / Then
            assertThat(RepoCodeCheck.expectedSampleFindings(files)).containsExactly("Sample.java:3:kasl-a");
        }
    }

    @Nested
    @DisplayName("containerFiles 테스트")
    class ContainerFilesTest {

        @Test
        @DisplayName("이름이 Containerfile·Dockerfile인 파일만 고른다")
        void containerFiles_mixed_picksByName() {
            // When / Then
            assertThat(RepoCodeCheck.containerFiles(List.of("a/Containerfile", "Dockerfile", "a/Containerfile.md",
                    "b/x.java"))).containsExactly("a/Containerfile", "Dockerfile");
        }
    }

    @Nested
    @DisplayName("templateWorkflows 테스트")
    class TemplateWorkflowsTest {

        @Test
        @DisplayName("사이트 템플릿의 워크플로를 플랫폼 폴더(.github, .forgejo의 차례)마다 템플릿 루트에 대한 경로로 고른다")
        void templateWorkflows_templateFiles_groupedByPlatform() {
            // Given
            String template = "tools/kasl-new-site/src/main/site-template/";

            // When
            Map<String, List<String>> workflows = RepoCodeCheck.templateWorkflows(List.of(template
                    + ".forgejo/workflows/ci.yml", template + ".forgejo/actionlint.yaml",
                    template + ".github/workflows/ci.yml", ".forgejo/ISSUE_TEMPLATE/bug.yml",
                    ".github/workflows/ci.yml"));

            // Then
            assertThat(workflows).containsExactly(Map.entry(".github", List.of(".github/workflows/ci.yml")),
                    Map.entry(".forgejo", List.of(".forgejo/workflows/ci.yml")));
        }

        @Test
        @DisplayName("워크플로가 없는 플랫폼 폴더는 넣지 않는다")
        void templateWorkflows_onlyForgejo_noGithubEntry() {
            // When
            Map<String, List<String>> workflows = RepoCodeCheck.templateWorkflows(List.of(
                    "tools/kasl-new-site/src/main/site-template/.forgejo/workflows/ci.yml"));

            // Then
            assertThat(workflows).containsOnlyKeys(".forgejo");
        }
    }

    @Nested
    @DisplayName("actionlintOptions 테스트")
    class ActionlintOptionsTest {

        @Test
        @DisplayName("Forgejo는 러너 라벨을 등록한 설정 파일을 주고, GitHub은 설정 없이 돌린다")
        void actionlintOptions_platforms_configOnlyForForgejo() {
            // When / Then
            assertThat(RepoCodeCheck.actionlintOptions(".forgejo")).containsExactly("-config-file",
                    ".forgejo/actionlint.yaml");
            assertThat(RepoCodeCheck.actionlintOptions(".github")).isEmpty();
        }
    }

    @Nested
    @DisplayName("repoWorkflows 테스트")
    class RepoWorkflowsTest {

        @Test
        @DisplayName("저장소의 .github/workflows 아래 YAML만 저장소 루트에 대한 경로로 고르고 템플릿의 워크플로와 이슈 양식은 고르지 않는다")
        void repoWorkflows_mixedFiles_onlyRepoWorkflows() {
            // Given
            String template = "tools/kasl-new-site/src/main/site-template/";

            // When
            List<String> workflows = RepoCodeCheck.repoWorkflows(List.of(".github/workflows/ci.yml",
                    ".github/workflows/release.yaml", ".github/ISSUE_TEMPLATE/bug.yml", template
                            + ".forgejo/workflows/ci.yml",
                    ".github/workflows/README.md"));

            // Then
            assertThat(workflows).containsExactly(".github/workflows/ci.yml", ".github/workflows/release.yaml");
        }
    }

    @Nested
    @DisplayName("zizmorTargets 테스트")
    class ZizmorTargetsTest {

        @Test
        @DisplayName("저장소의 워크플로에 Dependabot 설정을 더하고, 설정이 없으면 워크플로만 고른다")
        void zizmorTargets_workflowsAndDependabot() {
            // When
            List<String> withConfig = RepoCodeCheck.zizmorTargets(List.of(".github/workflows/ci.yml",
                    ".github/dependabot.yml", ".github/ISSUE_TEMPLATE/bug.yml"));
            List<String> without = RepoCodeCheck.zizmorTargets(List.of(".github/workflows/ci.yml"));

            // Then
            assertThat(withConfig).containsExactly(".github/workflows/ci.yml", ".github/dependabot.yml");
            assertThat(without).containsExactly(".github/workflows/ci.yml");
        }
    }

    @Nested
    @DisplayName("PATH_EXCEPTIONS 테스트")
    class PathExceptionsTest {

        @Test
        @DisplayName("경로 예외는 개발·운영자 도구의 외부 명령 실행뿐이고 까닭이 있다")
        void pathExceptions_onlyToolsProcessExec() {
            // When / Then
            assertThat(RepoCodeCheck.PATH_EXCEPTIONS).allSatisfy(exception -> {
                assertThat(exception.ruleId()).isEqualTo("kasl-java-process-exec");
                assertThat(exception.reason()).isNotBlank();
            })
                    .extracting(exception -> exception.pathPrefix())
                    .containsExactly("tools/", "infra/kasl-infra-tools/");
        }
    }
}
