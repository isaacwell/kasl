package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 개발 도구가 하위 JVM을 {@code Proc.javaJar}·{@code Proc.java}로만 띄우는지 본다. 이 둘은 하위 JVM의 표준 출력·오류를 UTF-8로 정한다. 한국어 Windows의
 * Java는 출력이 파일이나 파이프면 MS949로 쓰므로, 다른 곳에서 {@code java -jar}를 직접 실행하면 기록과 화면의 한글이 깨진다.
 *
 * <p>
 * 실행 스크립트로 개발용 명령을 다시 부를 때는 {@code Proc}이 {@code KASL_DEV_OPTS}로 같은 설정을 넘긴다({@code ProcTest}가 본다).
 */
class ChildJvmOutputTest {

    /** 하위 JVM을 직접 짜는 표시. */
    static final List<String> DIRECT = List.of("\"-jar\"", "javaExecutable()", "\"java.home\"");

    /** 하위 JVM을 띄우는 단 한 곳. */
    static final String PROC = "tools/kasl-devtools/src/main/java/dev/isaacwell/kasl/devtools/core/Proc.java";

    /** 개발 도구 모듈의 소스 폴더(저장소 루트에 대해). */
    static final List<String> SOURCES = List.of("tools/kasl-devtools/src/main", "tools/kasl-repo-tools/src/main",
            "tools/kasl-new-site/src/main/java", "infra/kasl-infra-tools/src/main");

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    @Test
    @DisplayName("개발 도구의 소스에서 하위 JVM은 Proc의 javaJar·java로만 띄운다(UTF-8 출력 옵션이 빠지지 않게)")
    void sources_childJvm_onlyThroughProc() throws IOException {
        // Given
        Path root = repoRoot();

        // When
        List<String> violations = new ArrayList<>();
        int scanned = 0;
        for (String source : SOURCES) {
            for (Path file : RepoTree.files(root.resolve(source))) {
                String path = root.relativize(file)
                        .toString()
                        .replace('\\', '/');
                if (!path.endsWith(".java") || path.equals(PROC)) {
                    continue;
                }
                scanned++;
                String text = Files.readString(file, StandardCharsets.UTF_8);
                for (String term : DIRECT) {
                    if (text.contains(term)) {
                        violations.add(path + ": " + term);
                    }
                }
            }
        }

        // Then
        assertThat(violations).as("하위 JVM은 Proc.javaJar(jar, 인자)나 Proc.java(클래스, 인자)로 띄웁니다")
                .isEmpty();
        assertThat(scanned).as("소스 파일을 실제로 봤는지")
                .isGreaterThan(100);
        assertThat(Files.readString(root.resolve(PROC), StandardCharsets.UTF_8))
                .contains("\"-Dstdout.encoding=UTF-8\", \"-Dstderr.encoding=UTF-8\"");
    }
}
