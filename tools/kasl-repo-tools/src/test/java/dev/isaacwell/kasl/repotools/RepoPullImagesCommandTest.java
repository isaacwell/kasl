package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.site.pullimages.PullImages;

/** KASL 저장소의 {@code pull images}. 받는 일은 kasl-devtools의 {@code PullImagesTest}가 가짜 podman으로 본다. */
class RepoPullImagesCommandTest {

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    @Nested
    @DisplayName("checks 테스트")
    class ChecksTest {

        @Test
        @DisplayName("checks는 gitleaks·shellcheck·Caddy·HAProxy·semgrep·hadolint·actionlint의 고정 이미지(다이제스트)이고, 이 PC에서 빌드하는 이미지는 알림 줄로만 적는다")
        void checks_repo_pinnedImagesAndBuiltNotes() {
            // When
            PullImages.Group group = RepoPullImagesCommand.checks(repoRoot());
            List<String> images = group.images()
                    .get();

            // Then
            assertThat(images).hasSize(7)
                    .allSatisfy(image -> assertThat(image).matches("[a-z0-9./-]+@sha256:[0-9a-f]{64}"));
            assertThat(images.get(0)).startsWith("docker.io/zricethezav/gitleaks@");
            assertThat(images.get(1)).startsWith("docker.io/koalaman/shellcheck@");
            assertThat(images.get(2)).startsWith("docker.io/library/caddy@");
            assertThat(images.get(3)).startsWith("docker.io/library/haproxy@");
            assertThat(images.get(4)).startsWith("docker.io/semgrep/semgrep@");
            assertThat(images.get(5)).startsWith("docker.io/hadolint/hadolint@");
            assertThat(images.get(6)).startsWith("docker.io/rhysd/actionlint@");
            assertThat(String.join("\n", group.notes())).contains("localhost/kasl-dev-linux-check",
                    "localhost/kasl-dev-manual-browsers", "받지 않습니다");
        }

        @Test
        @DisplayName("KASL 저장소의 묶음은 browsers·checks·services이고 KASL 작업 트리에서만 쓴다")
        void command_groupsAndWorkspace() {
            // When
            RepoPullImagesCommand command = new RepoPullImagesCommand();

            // Then
            assertThat(command.usage()).contains("./kasl-repo pull images [browsers | checks | services]");
            assertThat(command.workspaces()).containsExactly(Workspace.Kind.KASL);
        }
    }
}
