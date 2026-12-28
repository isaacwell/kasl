package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Windows 실행 스크립트(저장소의 {@code kasl-repo.cmd}, 사이트 템플릿의 {@code kasl.cmd})가 지켜야 하는 형식을 글자로 검사한다. cmd.exe가 없는 리눅스·macOS의
 * 빌드에서도 잘못을 잡기 위해서다. 실행 스크립트 넷이 Node의 캐시 폴더를 주는지도 본다.
 */
class LauncherScriptsTest {

    @ParameterizedTest(name = "{0}")
    @DisplayName("Windows 실행 스크립트는 ASCII·CRLF이고 마지막 줄이 한 줄로 하위 스크립트의 종료 코드를 숫자로 넘긴다(맨 exit /b 없음)")
    @ValueSource(strings = {"kasl-repo.cmd", "tools/kasl-new-site/src/main/site-template/kasl.cmd"})
    void launcher_lastLine_passesExitCodeExplicitly(String path) throws IOException {
        // Given
        byte[] bytes = Files.readAllBytes(repoRoot().resolve(path));
        String text = new String(bytes, StandardCharsets.US_ASCII);

        // When
        List<String> lines = text.lines()
                .toList();
        String last = lines.getLast();

        // Then
        // cmd.exe는 배치 파일을 콘솔 코드 페이지로 읽는다: ASCII만 쓴다.
        for (byte b : bytes) {
            assertThat(b & 0xff).as("ASCII가 아닌 바이트").isLessThan(0x80);
        }
        assertThat(text).as("배치 파일은 CRLF")
                .endsWith("\r\n")
                .doesNotContainPattern("[^\r]\n");
        // 맨 "exit /b"는 ERRORLEVEL만 남기고 cmd /c(PowerShell, Git Bash)의 종료 코드는 0이 된다.
        // 한 줄로 두면서(실행 중에 파일이 바뀌어도 깨지지 않게) call로 실행할 때 ERRORLEVEL을 다시 펼친다.
        assertThat(last).startsWith("call \"%KASL_DEV_ROOT%\\")
                .endsWith("kasl-dev.bat\" %* & call exit /b %%ERRORLEVEL%%");
        assertThat(lines).noneMatch(line -> line.stripTrailing()
                .matches("(?i).*exit /b"));
    }

    @ParameterizedTest(name = "{0}")
    @DisplayName("실행 스크립트와 루트 빌드 스크립트는 Node의 컴파일 캐시와 Playwright의 변환 캐시를 공통 플러그인(NodeCaches)과 같은 build/ 아래 폴더로 준다")
    @ValueSource(strings = {"kasl-repo", "kasl-repo.cmd", "tools/kasl-new-site/src/main/site-template/kasl",
            "tools/kasl-new-site/src/main/site-template/kasl.cmd", "build.gradle.kts"})
    void launcher_nodeCaches_matchPlugin(String path) throws IOException {
        // Given
        String plugin = Files.readString(
                repoRoot().resolve("backend/gradle-plugin/src/main/kotlin/dev/isaacwell/kasl/gradle/NodeCaches.kt"));
        Map<String, String> expected = Map.of("NODE_COMPILE_CACHE", "build/node-compile-cache",
                "PLAYWRIGHT_TRANSFORM_CACHE_DIR", "build/playwright-transform-cache");
        String separator = path.endsWith(".cmd") ? "\\" : "/";

        // When
        String text = Files.readString(repoRoot().resolve(path));

        // Then
        // 플러그인의 값이 바뀌면 이 테스트의 기대도 함께 바꾸게 한다
        assertThat(plugin).contains("\"build/node-compile-cache\"", "\"build/playwright-transform-cache\"",
                "\"NODE_COMPILE_CACHE\"", "\"PLAYWRIGHT_TRANSFORM_CACHE_DIR\"");
        expected.forEach((name, dir) -> assertThat(text).as(name)
                .contains(name)
                .contains(dir.replace("/", separator)));
    }

    @ParameterizedTest(name = "update {0} {1}: 설치 {2}번")
    @DisplayName("잠금 파일에 막혀 도구를 설치하지 못하면 백엔드 잠금 파일을 고치는 명령만 새 잠금 파일과 느슨한 검증으로 다시 설치한다")
    @CsvSource({"dependency-locks,,2,0", "dependency-locks,backend,2,0", "dependency-locks,frontend,1,1",
            "public-api,,1,1"})
    @DisabledOnOs(OS.WINDOWS)
    void launcher_installBlockedByLocks_retriesOnlyForLockUpdate(String what, @Nullable String target, int installs,
            int exitCode, @TempDir Path root) throws IOException, InterruptedException {
        // Given: 잠금 파일을 새로 쓸 때만 성공하는 가짜 Gradle과, 인자를 적는 가짜 도구
        Files.copy(repoRoot().resolve("kasl-repo"), root.resolve("kasl-repo"));
        Path calls = root.resolve("gradle-calls.txt");
        script(root.resolve("gradlew"),
                "echo \"$*\" >> '" + calls + "'\ncase \"$*\" in *--write-locks*) exit 0 ;; *) exit 1 ;; esac");
        Path tool = root.resolve("tools/kasl-repo-tools/build/install/kasl-dev/bin/kasl-dev");
        Files.createDirectories(tool.getParent());
        script(tool, "exit 0");
        List<String> command = new ArrayList<>(List.of("sh", root.resolve("kasl-repo")
                .toString(), "update", what));
        if (target != null) {
            command.add(target);
        }
        ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true)
                .redirectOutput(root.resolve("output.txt")
                        .toFile());
        builder.environment()
                .remove("KASL_DEV_LAUNCHED");

        // When
        int code = builder.start()
                .waitFor();

        // Then
        assertThat(code).isEqualTo(exitCode);
        List<String> gradle = Files.readAllLines(calls);
        assertThat(gradle).hasSize(installs);
        // 처음에는 늘 엄격하게 설치해 본다
        assertThat(gradle.getFirst()).doesNotContain("--write-locks", "lenient");
        if (installs == 2) {
            assertThat(gradle.getLast()).contains("--dependency-verification lenient --write-locks");
        }
    }

    private static void script(Path file, String body) throws IOException {
        Files.writeString(file, "#!/bin/sh\n" + body + "\n");
        assertThat(file.toFile()
                .setExecutable(true)).isTrue();
    }

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }
}
