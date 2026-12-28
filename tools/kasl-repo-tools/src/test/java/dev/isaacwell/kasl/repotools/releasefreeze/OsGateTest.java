package dev.isaacwell.kasl.repotools.releasefreeze;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class OsGateTest {

    private static final String WINDOWS_COMMIT = "a".repeat(40);
    private static final String MACOS_COMMIT = "b".repeat(40);

    private static String createLine(String os, String commit) {
        return "kasl-os-check version=0.1.0 os=" + os + " arch=amd64 commit=" + commit + " date=2026-12-22";
    }

    /** 커밋마다 그 뒤로 바뀐 파일을 돌려주는 가짜. 모르는 커밋은 없는 커밋이다. */
    private static OsGate.Git createGit(Map<String, List<String>> changes) {
        return commit -> Optional.ofNullable(changes.get(commit));
    }

    @Nested
    @DisplayName("SENSITIVE_PATHS 테스트")
    class SensitivePathsTest {

        @Test
        @DisplayName("OS에 따라 달라지는 경로는 모두 저장소에 있다(폴더는 폴더로, 파일은 파일로)")
        void sensitivePaths_allExist() {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();

            // When, Then
            for (String entry : OsGate.SENSITIVE_PATHS) {
                Path path = root.resolve(entry);
                if (entry.endsWith("/")) {
                    assertThat(path).as(entry)
                            .isDirectory();
                } else {
                    assertThat(Files.isRegularFile(path)).as(entry)
                            .isTrue();
                }
            }
        }

        @Test
        @DisplayName("폴더 항목은 그 아래 전부를, 파일 항목은 그 파일만 잡는다")
        void sensitive_matchesDirectoriesAndFiles() {
            // When, Then
            assertThat(OsGate.sensitive("tools/kasl-new-site/src/main/site-template/kasl.cmd")).isTrue();
            assertThat(OsGate.sensitive("gradlew.bat")).isTrue();
            assertThat(OsGate.sensitive("gradlew.bat.orig")).isFalse();
            assertThat(OsGate.sensitive("backend/kasl-core/src/main/java/A.java")).isFalse();
            assertThat(OsGate.sensitive("docs/dev-setup/windows.md")).isFalse();
        }
    }

    @Nested
    @DisplayName("problems 테스트")
    class ProblemsTest {

        @Test
        @DisplayName("두 OS의 마지막 기록 뒤로 OS에 따라 달라지는 파일이 바뀌지 않았으면 문제가 없다")
        void problems_recordsWithoutSensitiveChanges_isEmpty() {
            // Given
            List<String> lines = List.of("# 주석", "", createLine("windows", WINDOWS_COMMIT), createLine("macos",
                    MACOS_COMMIT));
            OsGate.Git git = createGit(Map.of(WINDOWS_COMMIT, List.of("docs/dev-setup/windows.md"), MACOS_COMMIT,
                    List.of()));

            // When
            List<String> problems = OsGate.problems(lines, git);

            // Then
            assertThat(problems).isEmpty();
        }

        @Test
        @DisplayName("기록이 하나도 없으면 Windows와 macOS를 모두 요구한다")
        void problems_noRecords_requiresBoth() {
            // When
            List<String> problems = OsGate.problems(List.of("# 주석만"), createGit(Map.of()));

            // Then
            assertThat(problems).hasSize(2);
            assertThat(problems.get(0)).startsWith("Windows의 OS 확인 기록이 없습니다.");
            assertThat(problems.get(1)).startsWith("macOS의 OS 확인 기록이 없습니다.");
        }

        @Test
        @DisplayName("리눅스 기록은 Windows·macOS 기록을 대신하지 않는다")
        void problems_linuxOnly_requiresBoth() {
            // When
            List<String> problems = OsGate.problems(List.of(createLine("linux", WINDOWS_COMMIT)), createGit(Map.of(
                    WINDOWS_COMMIT, List.of())));

            // Then
            assertThat(problems).hasSize(2);
        }

        @Test
        @DisplayName("기록 뒤로 OS에 따라 달라지는 파일이 바뀌었으면 그 OS를 다시 요구하고 바뀐 파일을 보인다")
        void problems_sensitiveChange_requiresRecheck() {
            // Given
            List<String> lines = List.of(createLine("windows", WINDOWS_COMMIT), createLine("macos", MACOS_COMMIT));
            OsGate.Git git = createGit(Map.of(WINDOWS_COMMIT, List.of("kasl-repo.cmd", "docs/README.md"), MACOS_COMMIT,
                    List.of()));

            // When
            List<String> problems = OsGate.problems(lines, git);

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .startsWith(
                            "Windows의 마지막 기록(2026-12-22, aaaaaaaaaaaa) 뒤로 OS에 따라 달라지는 파일 1개가 바뀌었습니다: kasl-repo.cmd.");
        }

        @Test
        @DisplayName("같은 OS의 줄이 여럿이면 마지막 줄을 읽는다")
        void problems_severalLines_usesLast() {
            // Given
            String old = "c".repeat(40);
            List<String> lines = List.of(createLine("windows", old), createLine("windows", WINDOWS_COMMIT),
                    createLine("macos", MACOS_COMMIT));
            OsGate.Git git = createGit(Map.of(old, List.of("tools/x.java"), WINDOWS_COMMIT, List.of(), MACOS_COMMIT,
                    List.of()));

            // When
            List<String> problems = OsGate.problems(lines, git);

            // Then
            assertThat(problems).isEmpty();
        }

        @Test
        @DisplayName("커밋하지 않은 트리의 기록, 찾지 못한 커밋, 모양이 다른 줄은 문제다")
        void problems_dirtyUnknownAndMalformed_areProblems() {
            // Given
            List<String> lines = List.of(createLine("windows", WINDOWS_COMMIT + "-dirty"), createLine("macos",
                    MACOS_COMMIT), "kasl-os-check os=windows");

            // When
            List<String> problems = OsGate.problems(lines, createGit(Map.of()));

            // Then
            assertThat(problems).hasSize(3);
            assertThat(problems.get(0)).contains("모양이 다른 줄");
            assertThat(problems.get(1)).contains("커밋하지 않은 트리");
            assertThat(problems.get(2)).contains("커밋을 이 저장소에서 찾지 못했습니다");
        }
    }
}
