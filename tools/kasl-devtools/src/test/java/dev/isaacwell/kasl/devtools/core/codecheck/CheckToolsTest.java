package dev.isaacwell.kasl.devtools.core.codecheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.EnvFile;

/** 검사 도구의 고정 버전 목록. */
class CheckToolsTest {

    @Nested
    @DisplayName("bundled 테스트")
    class BundledTest {

        @Test
        @DisplayName("리소스의 목록에서 모든 검사 도구를 버전과 함께 읽는다")
        void bundled_allTools_haveVersions() {
            // Given
            EnvFile pins = CheckTools.bundled();

            // When
            List<PinnedTool> tools = List.of(CheckTools.semgrep(pins), CheckTools.hadolint(pins),
                    CheckTools.actionlint(pins), CheckTools.shellcheck(pins), CheckTools.gitleaks(pins),
                    CheckTools.zizmor(pins), CheckTools.squawk(pins));

            // Then
            assertThat(tools).allSatisfy(tool -> assertThat(tool.version()).matches("[0-9]+(\\.[0-9]+)+"));
            assertThat(CheckTools.semgrep(pins)
                    .pypiPackage()).isEqualTo("semgrep=="
                            + CheckTools.semgrep(pins)
                                    .version());
            assertThat(CheckTools.semgrep(pins)
                    .image()).startsWith("docker.io/semgrep/semgrep@sha256:");
        }
    }

    @Nested
    @DisplayName("binary 테스트")
    class BinaryTest {

        @Test
        @DisplayName("리소스의 목록에는 이미지뿐인 도구마다 리눅스 x86_64·aarch64의 공식 릴리스가 https 주소와 sha256으로 있다")
        void binary_bundledImageOnlyTools_pinnedForBothLinuxArchitectures() {
            // Given
            EnvFile pins = CheckTools.bundled();

            // When / Then
            for (String tool : List.of("HADOLINT", "ACTIONLINT", "SHELLCHECK", "GITLEAKS")) {
                for (String arch : List.of("amd64", "arm64")) {
                    String key = Objects.requireNonNull(ReleaseBinary.key(tool, true, arch));
                    ReleaseBinary binary = ReleaseBinary.parse(key, pins.require(key));
                    assertThat(binary.url()).startsWith("https://github.com/");
                }
            }
        }
    }

    @Nested
    @DisplayName("pypiExcludeNewer 테스트")
    class PypiExcludeNewerTest {

        @Test
        @DisplayName("PyPI 도구는 uvx를 --exclude-newer 날짜와 함께 부른다")
        void pypiExcludeNewer_bundled_isPassedToUvx() {
            // Given
            EnvFile pins = CheckTools.bundled();

            // When
            PinnedTool zizmor = CheckTools.zizmor(pins);

            // Then
            assertThat(zizmor.pypiExcludeNewer()).matches("[0-9]{4}-[0-9]{2}-[0-9]{2}");
            assertThat(CheckTools.uvx("zizmor==1.33.1", "2026-12-09", "zizmor")).containsExactly("uv", "tool", "run",
                    "--isolated", "--exclude-newer", "2026-12-09", "--from", "zizmor==1.33.1", "zizmor");
        }

        @Test
        @DisplayName("날짜가 아닌 값은 받지 않는다")
        void pypiExcludeNewer_notDate_fails() {
            // Given
            EnvFile pins = EnvFile.parse(Path.of("x.env"), "PYPI_EXCLUDE_NEWER=latest\n");

            // When / Then
            assertThatThrownBy(() -> CheckTools.pypiExcludeNewer(pins)).isInstanceOf(DevToolException.class);
        }
    }

    @Nested
    @DisplayName("image 테스트")
    class ImageTest {

        @Test
        @DisplayName("태그의 앞 v를 떼어 버전으로 쓰고 이미지는 다이제스트로 고른다")
        void image_taggedWithV_stripsV() {
            // Given
            EnvFile pins = EnvFile.parse(Path.of("x.env"),
                    "IMAGE_HADOLINT=docker.io/hadolint/hadolint:v2.16.1@sha256:" + "a".repeat(64) + "\n");

            // When
            PinnedTool tool = CheckTools.hadolint(pins);

            // Then
            assertThat(tool.version()).isEqualTo("2.16.1");
            assertThat(tool.image()).isEqualTo("docker.io/hadolint/hadolint@sha256:" + "a".repeat(64));
        }

        @Test
        @DisplayName("다이제스트 없이 태그만 적은 값은 받지 않는다")
        void image_withoutDigest_fails() {
            // Given
            EnvFile pins = EnvFile.parse(Path.of("x.env"), "IMAGE_SEMGREP=docker.io/semgrep/semgrep:1.188.0\n");

            // When / Then
            assertThatThrownBy(() -> CheckTools.semgrep(pins)).isInstanceOf(DevToolException.class);
        }
    }

    @Nested
    @DisplayName("matchesVersion 테스트")
    class MatchesVersionTest {

        @Test
        @DisplayName("버전이 한 낱말로 있으면 같은 버전이고 더 긴 버전의 일부면 다른 버전이다")
        void matchesVersion_wordBoundary_comparesWholeVersion() {
            // Given
            PinnedTool tool = new PinnedTool("shellcheck", "shellcheck", List.of("--version"), "0.12.0", null,
                    List.of(), null, null, null);

            // When / Then
            assertThat(tool.matchesVersion("ShellCheck\nversion: 0.12.0\nlicense")).isTrue();
            assertThat(tool.matchesVersion("version: 0.12.01")).isFalse();
            assertThat(tool.matchesVersion("version: 10.12.0")).isFalse();
        }
    }

    @Nested
    @DisplayName("ToolMode.site 테스트")
    class SiteModeTest {

        @Test
        @DisplayName("CI=true면 CI 방식이고 아니면 개발 PC 방식이다")
        void site_ciVariable_selectsMode() {
            // When / Then
            assertThat(ToolMode.site(Map.of("CI", "true"))).isEqualTo(ToolMode.CI);
            assertThat(ToolMode.site(Map.of())).isEqualTo(ToolMode.LOCAL_OR_PINNED);
        }
    }
}
