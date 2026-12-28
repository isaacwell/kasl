package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 릴리스 버전은 늘 세 자리다. 버전을 받는 명령과, 버전이 이름이나 줄에 드는 파일(업그레이드 기준선, 템플릿 지문, 업그레이드 안내, 릴리스 태그 패턴)과, 문서에 적힌
 * {@code release freeze <버전>}이 모두 세 자리인지 본다. 두 자리를 받으면 같은 릴리스가 두 이름으로 갈라진다.
 */
class ReleaseVersionsTest {

    /** 문서·코드에 적힌 {@code release freeze <두 자리>}. */
    private static final Pattern TWO_PART_FREEZE = Pattern.compile("release freeze\\s+v?[0-9]+\\.[0-9]+(?![.0-9])");

    /** 검사하는 글 파일의 확장자. */
    private static final List<String> TEXT_SUFFIXES = List.of(".md", ".txt", ".java", ".kts", ".yml", ".yaml", ".ts",
            ".tsx", ".js", ".sh", ".cmd", ".properties", ".env");

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    @Nested
    @DisplayName("valid 테스트")
    class ValidTest {

        @Test
        @DisplayName("세 자리 버전만 받는다")
        void valid_onlyThreeParts() {
            // When, Then
            assertThat(ReleaseVersions.valid("0.1.0")).isTrue();
            assertThat(ReleaseVersions.valid("10.20.30")).isTrue();
            assertThat(ReleaseVersions.valid("0.1")).isFalse();
            assertThat(ReleaseVersions.valid("0.1.0.1")).isFalse();
            assertThat(ReleaseVersions.valid("v0.1.0")).isFalse();
            assertThat(ReleaseVersions.valid("0.1.0-SNAPSHOT")).isFalse();
        }
    }

    @Nested
    @DisplayName("patch 테스트")
    class PatchTest {

        @Test
        @DisplayName("셋째 자리가 0이 아니면 패치 릴리스다")
        void patch_thirdPartNonZero_isPatch() {
            // When, Then
            assertThat(ReleaseVersions.patch("0.1.1")).isTrue();
            assertThat(ReleaseVersions.patch("1.2.10")).isTrue();
            assertThat(ReleaseVersions.patch("0.1.0")).isFalse();
            assertThat(ReleaseVersions.patch("1.0.00")).isFalse();
        }

        @Test
        @DisplayName("세 자리가 아니면 예외다")
        void patch_notThreeParts_throws() {
            // When, Then
            assertThatThrownBy(() -> ReleaseVersions.patch("0.1")).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("저장소 파일 테스트")
    class RepositoryTest {

        @Test
        @DisplayName("업그레이드 기준선 파일 이름은 세 자리 버전이다")
        void baselines_areThreeParts() throws IOException {
            // Given
            Path dir = repoRoot().resolve("scripts/upgrade/baselines");

            // When
            List<String> names = fileNames(dir, ".sql");

            // Then
            assertThat(names).allMatch(ReleaseVersions::valid);
        }

        @Test
        @DisplayName("업그레이드 안내 파일 이름은 세 자리 버전이다")
        void upgradeNotes_areThreeParts() throws IOException {
            // Given
            Path dir = repoRoot().resolve("tools/kasl-devtools/src/main/resources/kasl/upgrade");

            // When
            List<String> names = fileNames(dir, ".txt");

            // Then
            assertThat(names).isNotEmpty()
                    .allMatch(ReleaseVersions::valid);
        }

        @Test
        @DisplayName("템플릿 지문 줄의 버전은 세 자리다")
        void skeletonLines_areThreeParts() throws IOException {
            // Given
            List<String> lines = Files.readAllLines(repoRoot().resolve("scripts/skeleton-released.txt"),
                    StandardCharsets.UTF_8);

            // When
            List<String> versions = lines.stream()
                    .map(String::strip)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .map(line -> line.split("\\s+", 2)[0])
                    .toList();

            // Then
            assertThat(versions).allMatch(ReleaseVersions::valid);
        }

        @Test
        @DisplayName("릴리스 워크플로의 태그 패턴은 세 자리 버전만 받는다")
        void releaseWorkflowTags_areThreeParts() throws IOException {
            // Given
            String workflow = Files.readString(repoRoot().resolve(".github/workflows/release.yml"),
                    StandardCharsets.UTF_8);

            // When
            Matcher matcher = Pattern.compile("(?m)^\\s*tags:\\s*(.+)$")
                    .matcher(workflow);
            List<String> tags = new ArrayList<>();
            while (matcher.find()) {
                tags.add(matcher.group(1)
                        .strip());
            }

            // Then
            assertThat(tags).containsExactly("[\"v[0-9]+.[0-9]+.[0-9]+\"]");
        }

        @Test
        @DisplayName("gradle.properties의 version은 세 자리로 시작한다")
        void gradleVersion_startsWithThreeParts() throws IOException {
            // Given
            List<String> lines = Files.readAllLines(repoRoot().resolve("gradle.properties"), StandardCharsets.UTF_8);

            // When
            String version = lines.stream()
                    .filter(line -> line.startsWith("version="))
                    .map(line -> line.substring("version=".length())
                            .strip())
                    .findFirst()
                    .orElse("");

            // Then
            assertThat(ReleaseVersions.valid(version.replaceFirst("-.*$", ""))).as(version)
                    .isTrue();
        }

        @Test
        @DisplayName("문서와 코드에 release freeze 뒤의 버전을 두 자리로 적은 곳이 없다")
        void trackedText_hasNoTwoPartFreeze() throws Exception {
            // Given
            Path root = repoRoot();
            List<String> files = TrackedFiles.list(root);

            // When
            List<String> found = new ArrayList<>();
            for (String file : files) {
                if (TEXT_SUFFIXES.stream()
                        .noneMatch(file::endsWith)) {
                    continue;
                }
                Path path = root.resolve(file);
                if (!Files.isRegularFile(path)) {
                    continue;
                }
                String text = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
                Matcher matcher = TWO_PART_FREEZE.matcher(text);
                while (matcher.find()) {
                    found.add(file + ": " + matcher.group());
                }
            }

            // Then
            assertThat(found).as("버전은 세 자리로 적습니다(예: release freeze 0.1.0)")
                    .isEmpty();
        }
    }

    private static List<String> fileNames(Path dir, String suffix) throws IOException {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            return files.map(path -> path.getFileName()
                    .toString())
                    .filter(name -> name.endsWith(suffix))
                    .map(name -> name.substring(0, name.length() - suffix.length()))
                    .toList();
        }
    }
}
