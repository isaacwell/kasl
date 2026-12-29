package dev.isaacwell.kasl.repotools.hostshell;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.repotools.RepoTree;

/**
 * 테스트가 이 PC의 셸·GNU 도구·리눅스 경로에 기대지 않는지 본다. {@code ./gradlew build}는 리눅스·macOS·Windows에서 같이 돌아야 한다.
 *
 * <p>
 * 서버 스크립트({@code infra/server/})는 운영 서버(Ubuntu LTS)의 GNU 도구를 쓴다. 테스트가 그것을 이 PC에서 {@code sh}·{@code bash}로 직접 띄우면 리눅스
 * PC에서는 통과하고 macOS·Windows에서만 깨진다(macOS의 BSD {@code stat}에는 {@code -c}가 없다). 그래서 셸은 리눅스가 아니면 건너뛰는 단 한 입구
 * ({@value #KASL_CORE_HELPER})로만 띄우고, 나머지는 리눅스 검사 컨테이너({@code check deploy})나 Testcontainers 컨테이너 안에서 돌린다. 이 검사는 정적이라
 * 리눅스 PC에서도 새 테스트의 같은 실수가 드러난다.
 *
 * <p>
 * 허용 목록({@link #ALLOWED})에는 까닭을 함께 적는다. 쓰이지 않는 허용 항목도 실패로 본다.
 */
class HostShellTestsTest {

    /** 리눅스 호스트가 아니면 건너뛰는, 서버 스크립트 실행의 단 한 입구. */
    static final String KASL_CORE_HELPER = "backend/kasl-core/src/test/java/dev/isaacwell/kasl/serverscript/ServerScripts.java";

    /** 테스트 소스를 둔 위쪽 폴더(저장소 루트에 대해). 그 아래의 모든 {@code src/test}를 본다. */
    static final List<String> ROOTS = List.of("backend", "tools", "infra", "examples");

    /** 이 PC에서 돌면 리눅스에서만 성립하는 모양. 이름과 정규식. */
    static final List<Rule> RULES = List.of(
            new Rule("이 PC의 셸 실행", Pattern.compile("(?:new ProcessBuilder|Proc\\.of)\\(\\s*\"(?:ba)?sh\"")),
            new Rule("GNU 전용 옵션", Pattern.compile(
                    "\"(?:stat\",\\s*\"-c|date\",\\s*\"-d|touch\",\\s*\"-d|readlink\",\\s*\"-f|sed\",\\s*\"-i|-printf)\"")),
            new Rule("systemd", Pattern.compile("\"(?:systemctl|systemd-analyze|journalctl)\"")),
            new Rule("리눅스 전용 경로", Pattern.compile("Path\\.of\\(\\s*\"/(?:proc|sys|run)/")));

    /** 검사의 한 모양. */
    record Rule(String name, Pattern pattern) {
    }

    /**
     * 허용 항목.
     *
     * @param path
     *            파일 경로(저장소 루트에 대해)
     * @param rule
     *            허용하는 모양의 이름
     * @param reason
     *            까닭
     */
    record Allowed(String path, String rule, String reason) {
    }

    static final List<Allowed> ALLOWED = List.of(
            new Allowed(KASL_CORE_HELPER, "이 PC의 셸 실행", "단 한 입구: 리눅스 호스트가 아니면 이유를 적고 건너뛴다"),
            new Allowed(
                    "tools/kasl-repo-tools/src/test/java/dev/isaacwell/kasl/repotools/checktemplate/CheckTemplateTest.java",
                    "이 PC의 셸 실행",
                    "쓸 수 있는 폴더 탐색 스크립트(POSIX sh 문법, find -xdev)를 지어낸 마운트 표로 돌린다. 리눅스·macOS에서만 돈다(@EnabledOnOs)"),
            new Allowed(
                    "tools/kasl-repo-tools/src/test/java/dev/isaacwell/kasl/repotools/checkall/ReleaseWorkflowShellTest.java",
                    "이 PC의 셸 실행",
                    "릴리스 워크플로의 단계를 가짜 npm·curl·gh로 돌린다. 리눅스에서만 돈다(@EnabledOnOs)"),
            new Allowed(
                    "tools/kasl-repo-tools/src/test/java/dev/isaacwell/kasl/repotools/checkall/CiWorkflowTest.java",
                    "이 PC의 셸 실행",
                    "CI가 받은 Gradle 캐시의 파일을 확인하는 단계를 임시 폴더에서 돌린다. 리눅스에서만 돈다(@EnabledOnOs)"),
            new Allowed("tools/kasl-devtools/src/test/java/dev/isaacwell/kasl/devtools/core/ProcTest.java",
                    "이 PC의 셸 실행",
                    "Launcher로 바꾼 명령만 본다. bash는 이 PC에서 돌지 않는다"),
            new Allowed("backend/gradle-plugin/src/test/kotlin/dev/isaacwell/kasl/gradle/KaslBasePluginTestTmpTest.kt",
                    "리눅스 전용 경로",
                    "불러온 네이티브 라이브러리(JNA, zstd-jni)가 풀린 곳을 /proc/self/maps로 본다. 읽을 수 없으면(리눅스가 아니면) 그 확인만 건너뛴다"),
            new Allowed("infra/kasl-infra-tools/src/test/java/dev/isaacwell/kasl/infra/deploy/ZstdStreamsTest.java",
                    "리눅스 전용 경로",
                    "zstd-jni가 라이브러리를 정한 폴더에 풀었는지 /proc/self/maps로 본다. 읽을 수 없으면(리눅스가 아니면) 그 확인만 건너뛴다"));

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    /** {@link RepoTree#GENERATED_DIRS}에 더해 내려가지 않는 IDE의 컴파일 결과 폴더. */
    static final Set<String> SKIPPED_DIRS = Set.of("bin", "out");

    private static List<Path> testSources(Path root) throws IOException {
        List<Path> files = new ArrayList<>();
        for (String top : ROOTS) {
            for (Path file : RepoTree.files(root.resolve(top), SKIPPED_DIRS)) {
                String text = file.toString()
                        .replace('\\', '/');
                if (text.contains("/src/test/") && (text.endsWith(".java") || text.endsWith(".kt"))) {
                    files.add(file);
                }
            }
        }
        files.sort(Comparator.naturalOrder());
        return files;
    }

    @Nested
    @DisplayName("testSources 테스트")
    class TestSourcesTest {

        @Test
        @DisplayName("테스트는 이 PC의 셸·GNU 전용 옵션·systemd·리눅스 전용 경로를 정해진 입구 밖에서 쓰지 않는다")
        void testSources_allModules_noHostLinuxDependence() throws IOException {
            // Given
            Path root = repoRoot();
            List<String> violations = new ArrayList<>();
            Set<Allowed> used = new LinkedHashSet<>();
            assertThat(root.resolve(KASL_CORE_HELPER)).isRegularFile();

            // When
            for (Path file : testSources(root)) {
                String path = root.relativize(file)
                        .toString()
                        .replace('\\', '/');
                String text = Files.readString(file, StandardCharsets.UTF_8);
                for (Rule rule : RULES) {
                    Matcher matcher = rule.pattern()
                            .matcher(text);
                    if (!matcher.find()) {
                        continue;
                    }
                    Allowed allowed = ALLOWED.stream()
                            .filter(entry -> entry.path()
                                    .equals(path)
                                    && entry.rule()
                                            .equals(rule.name()))
                            .findFirst()
                            .orElse(null);
                    if (allowed == null) {
                        violations.add(path + ": " + rule.name() + " (" + matcher.group() + ")");
                    } else {
                        used.add(allowed);
                    }
                }
            }

            // Then
            assertThat(violations).as("리눅스에서만 성립하는 테스트입니다. 서버 스크립트는 " + KASL_CORE_HELPER
                    + "로 실행하거나(리눅스가 아니면 건너뜀) 리눅스 검사 컨테이너·Testcontainers 안에서 실행하세요")
                    .isEmpty();
            assertThat(used).as("쓰는 허용 항목")
                    .containsExactlyInAnyOrderElementsOf(ALLOWED);
        }
    }
}
