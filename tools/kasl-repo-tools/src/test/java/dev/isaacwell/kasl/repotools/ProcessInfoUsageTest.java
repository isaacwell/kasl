package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.devtools.core.OwnedProcess;

/**
 * 개발 도구가 "이 도구가 띄운 프로세스인가"를 다른 프로세스의 명령줄로 판단하지 않게 막는다. Windows의 JDK는 다른 프로세스의
 * {@code ProcessHandle.Info.commandLine()}·{@code arguments()}를 주지 않는다. 그 값으로 판단하면 Windows에서는 자기가 띄운 앱도 알아보지 못해, 실행 중이
 * 아니라고 알리고 끄지도 못한다. 자기 프로세스는 {@link OwnedProcess}(시작 시각)로 알아본다.
 *
 * <p>
 * 대상은 운영 코드({@code tools/}·{@code infra/}·{@code backend/}의 {@code src/main/java})의
 * {@code .commandLine()}·{@code .arguments()} 호출과 {@code ::commandLine}·{@code ::arguments} 메소드 참조다.
 * {@link OwnedProcess} 밖에서는 그 줄에 {@code // process-info-allowed: <이유>}가 있어야 한다. 이유에는 Windows에서 그 값이 비어도 안전한 까닭(끄지 않는다,
 * 세기만 한다 등)을 적는다.
 *
 * <p>
 * {@code RunningProc.handle().info()}처럼 다른 부품에서 받은 핸들도 있으므로 {@code ProcessHandle}을 직접 쓰지 않는 파일도 본다. 다만
 * {@code backend/}에는 AI 도구 호출·메시지 인자의 {@code arguments()}가 많아, 거기서는 {@code ProcessHandle}을 쓰는 파일의 {@code arguments}만
 * 본다({@code commandLine}은 늘 본다). 앱은 다른 프로세스를 띄우지 않는다.
 */
class ProcessInfoUsageTest {

    private static final Pattern COMMAND_LINE = Pattern.compile("\\.commandLine\\s*\\(\\s*\\)|::commandLine\\b");
    private static final Pattern ARGUMENTS = Pattern.compile("\\.arguments\\s*\\(\\s*\\)|::arguments\\b");
    private static final Pattern ALLOWED = Pattern.compile(Pattern.quote(OwnedProcess.ALLOW_COMMENT) + "\\s*\\S");

    @Nested
    @DisplayName("violations 테스트")
    class ViolationsTest {

        @Test
        @DisplayName("운영 코드에서 OwnedProcess 밖의 명령줄 읽기는 이유를 적은 허용 표시가 있어야 한다")
        void violations_repository_none() throws IOException, InterruptedException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();
            List<String> files = TrackedFiles.list(root, "tools/*/src/main/java/*.java",
                    "infra/*/src/main/java/*.java", "backend/*/src/main/java/*.java");

            // When
            List<String> found = new ArrayList<>();
            for (String file : files) {
                Path path = root.resolve(file);
                if (Files.isRegularFile(path)) {
                    found.addAll(violations(file, Files.readString(path, StandardCharsets.UTF_8)));
                }
            }

            // Then
            assertThat(files).as("검사할 파일을 찾지 못했습니다")
                    .anyMatch(file -> file.startsWith("backend/"))
                    .anyMatch(file -> file.startsWith("tools/"));
            assertThat(found).as("명령줄로 자기 프로세스를 가리지 말고 OwnedProcess를 쓰세요. 꼭 필요하면 그 줄에 // %s <이유>",
                    OwnedProcess.ALLOW_COMMENT)
                    .isEmpty();
        }

        @Test
        @DisplayName("호출·공백 낀 호출·메소드 참조를 잡고, ProcessHandle을 쓰지 않는 개발 도구 파일도 본다")
        void violations_toolsSamples_flagged() {
            // Given
            String chained = "h.info()\n        .commandLine()\n";
            String spaced = "info.arguments ( )\n";
            String reference = "info().map(ProcessHandle.Info::commandLine);\nx.map(Info::arguments);\n";

            // When
            List<String> found = new ArrayList<>();
            found.addAll(violations("tools/a/A.java", chained));
            found.addAll(violations("tools/a/B.java", spaced));
            found.addAll(violations("infra/a/C.java", reference));

            // Then
            assertThat(found).containsExactly("tools/a/A.java:2: .commandLine()",
                    "tools/a/B.java:1: info.arguments ( )",
                    "infra/a/C.java:1: info().map(ProcessHandle.Info::commandLine);",
                    "infra/a/C.java:2: x.map(Info::arguments);");
        }

        @Test
        @DisplayName("이유를 적은 허용 표시와 OwnedProcess는 넘기고, 이유가 빈 허용 표시는 잡는다")
        void violations_allowComment_respected() {
            // Given
            String empty = "h.info().arguments() // process-info-allowed:\n";
            String reason = "h.info().commandLine() // process-info-allowed: 세기만 한다\n";

            // When
            List<String> found = new ArrayList<>();
            found.addAll(violations("tools/a/A.java", empty));
            found.addAll(violations("tools/a/B.java", reason));
            found.addAll(violations("tools/x/OwnedProcess.java", "info.commandLine()\n"));

            // Then
            assertThat(found).containsExactly("tools/a/A.java:1: h.info().arguments() // process-info-allowed:");
        }

        @Test
        @DisplayName("backend는 commandLine을 늘 보고, arguments는 ProcessHandle을 쓰는 파일에서만 본다(AI 도구 호출의 인자)")
        void violations_backendSamples_argumentsOnlyWithProcessHandle() {
            // Given
            String toolCall = "String a = call.arguments();\n";
            String process = "ProcessHandle h;\nh.info().arguments();\n";
            String commandLine = "x.commandLine();\n";

            // When
            List<String> found = new ArrayList<>();
            found.addAll(violations("backend/a/A.java", toolCall));
            found.addAll(violations("backend/a/B.java", process));
            found.addAll(violations("backend/a/C.java", commandLine));

            // Then
            assertThat(found).containsExactly("backend/a/B.java:2: h.info().arguments();",
                    "backend/a/C.java:1: x.commandLine();");
        }
    }

    /** 한 파일에서 허용 표시 없이 명령줄을 읽는 줄. */
    static List<String> violations(String file, String text) {
        List<String> found = new ArrayList<>();
        if (file.endsWith("/OwnedProcess.java")) {
            return found;
        }
        boolean checkArguments = !file.startsWith("backend/") || text.contains("ProcessHandle");
        List<String> lines = text.lines()
                .toList();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            boolean call = COMMAND_LINE.matcher(line)
                    .find()
                    || (checkArguments && ARGUMENTS.matcher(line)
                            .find());
            if (call && !ALLOWED.matcher(line)
                    .find()) {
                found.add(file + ":" + (i + 1) + ": " + line.strip());
            }
        }
        return found;
    }
}
