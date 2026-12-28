package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.devtools.core.WindowsCommandLine;

/**
 * 프로세스를 띄우는 운영 코드({@code new ProcessBuilder})가 모두 {@link WindowsCommandLine#requirePortable}을 지나게 막는다. Windows의 Java는
 * 인자 안의 큰따옴표를 이스케이프하지 않아 {@code bash -c "<큰따옴표가 든 스크립트>"}가 여러 인자로 쪼개진다. {@code requirePortable}은 모든 OS에서 돌므로 리눅스의
 * 빌드·검사도 같은 잘못을 잡는다. 이것을 거치지 않는 파일은 {@link #ALLOWED}에 이유와 함께 둔다.
 */
class ProcessLaunchUsageTest {

    private static final String LAUNCH = "new ProcessBuilder(";
    private static final String GUARD = "WindowsCommandLine.requirePortable(";

    /** 막는 장치를 부르지 않아도 되는 파일(저장소 루트에 대한 경로) → 이유. */
    private static final Map<String, String> ALLOWED = Map.of(
            "tools/kasl-new-site/src/main/java/dev/isaacwell/kasl/newsite/SiteWriter.java",
            "kasl-new-site는 kasl-devtools에 기대지 않는다(생성기 jar 하나로 돈다). 같은 큰따옴표 검사를 git 인자에 그 자리에서 한다");

    @Nested
    @DisplayName("violations 테스트")
    class ViolationsTest {

        @Test
        @DisplayName("운영 코드에서 new ProcessBuilder를 쓰는 파일은 WindowsCommandLine.requirePortable을 부르거나 이유와 함께 허용 목록에 있다")
        void violations_repository_none() throws IOException, InterruptedException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();
            List<String> files = TrackedFiles.list(root, "tools/*/src/main/java/*.java",
                    "infra/*/src/main/java/*.java", "backend/*/src/main/java/*.java");

            // When
            List<String> found = new ArrayList<>();
            List<String> launching = new ArrayList<>();
            for (String file : files) {
                Path path = root.resolve(file);
                if (Files.isRegularFile(path)) {
                    String text = Files.readString(path, StandardCharsets.UTF_8);
                    if (text.contains(LAUNCH)) {
                        launching.add(file);
                    }
                    if (violates(file, text)) {
                        found.add(file);
                    }
                }
            }

            // Then
            assertThat(launching).as("검사할 파일을 찾지 못했습니다")
                    .contains("tools/kasl-devtools/src/main/java/dev/isaacwell/kasl/devtools/core/Proc.java");
            assertThat(found)
                    .as("프로세스를 띄우기 전에 WindowsCommandLine.requirePortable로 인자를 보세요. 꼭 필요하면 ALLOWED에 이유와 함께")
                    .isEmpty();
            assertThat(ALLOWED.keySet()).as("쓰이지 않는 허용 항목")
                    .allSatisfy(file -> assertThat(launching).contains(file));
        }

        @Test
        @DisplayName("ProcessBuilder를 띄우면서 막는 장치를 부르지 않는 파일만 잡는다")
        void violates_samples_onlyUnguardedLaunch() {
            // Given
            String unguarded = "Process p = new ProcessBuilder(command).start();\n";
            String guarded = "WindowsCommandLine.requirePortable(command);\nProcess p = new ProcessBuilder(command).start();\n";
            String noLaunch = "Proc.of(\"git\").run();\n";

            // When, Then
            assertThat(violates("tools/a/A.java", unguarded)).isTrue();
            assertThat(violates("tools/a/A.java", guarded)).isFalse();
            assertThat(violates("tools/a/A.java", noLaunch)).isFalse();
        }
    }

    private static boolean violates(String file, String text) {
        return text.contains(LAUNCH) && !text.contains(GUARD) && !ALLOWED.containsKey(file);
    }
}
