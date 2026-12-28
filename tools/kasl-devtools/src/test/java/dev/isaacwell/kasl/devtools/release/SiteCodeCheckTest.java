package dev.isaacwell.kasl.devtools.release;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 사이트 정적 분석의 대상 고르기. 도구를 실제로 돌리는 것은 check code가 한다. */
class SiteCodeCheckTest {

    @Nested
    @DisplayName("workflowGroups 테스트")
    class WorkflowGroupsTest {

        @Test
        @DisplayName("kaslCi와 관계없이 .github·.forgejo의 워크플로를 모두 고르고, 폴더에 actionlint 설정이 있을 때만 그것을 준다")
        void workflowGroups_bothPlatforms_configWhenPresent(@TempDir Path tree) throws IOException {
            // Given
            Files.createDirectories(tree.resolve(".forgejo"));
            Files.writeString(tree.resolve(".forgejo/actionlint.yaml"), "self-hosted-runner: {}\n");
            List<String> files = List.of(".github/workflows/ci.yml", ".github/workflows/nightly.yaml",
                    ".github/ISSUE_TEMPLATE/bug.yml", ".forgejo/workflows/ci.yml", ".forgejo/actionlint.yaml",
                    "docs/workflows/a.yml");

            // When
            List<SiteCodeCheck.WorkflowGroup> groups = SiteCodeCheck.workflowGroups(tree, files);

            // Then
            assertThat(groups).containsExactly(
                    new SiteCodeCheck.WorkflowGroup(".github", List.of(),
                            List.of(".github/workflows/ci.yml", ".github/workflows/nightly.yaml")),
                    new SiteCodeCheck.WorkflowGroup(".forgejo", List.of("-config-file", ".forgejo/actionlint.yaml"),
                            List.of(".forgejo/workflows/ci.yml")));
        }

        @Test
        @DisplayName("사이트가 .github/actionlint.yaml을 두면 복사본의 그 파일로 고정하고, 워크플로가 없으면 고르지 않는다")
        void workflowGroups_githubConfig_fixed(@TempDir Path tree) throws IOException {
            // Given
            Files.createDirectories(tree.resolve(".github"));
            Files.writeString(tree.resolve(".github/actionlint.yaml"), "self-hosted-runner: {}\n");

            // When
            List<SiteCodeCheck.WorkflowGroup> withWorkflow = SiteCodeCheck.workflowGroups(tree, List.of(
                    ".github/workflows/ci.yml", ".github/actionlint.yaml"));
            List<SiteCodeCheck.WorkflowGroup> none = SiteCodeCheck.workflowGroups(tree, List.of(
                    ".github/actionlint.yaml"));

            // Then
            assertThat(withWorkflow).extracting(SiteCodeCheck.WorkflowGroup::options)
                    .containsExactly(List.of("-config-file", ".github/actionlint.yaml"));
            assertThat(none).isEmpty();
        }
    }
}
