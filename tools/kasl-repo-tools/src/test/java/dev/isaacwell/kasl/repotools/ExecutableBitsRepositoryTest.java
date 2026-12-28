package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

/**
 * 저장소의 실행 비트가 Windows에서 쓰는 내용 규칙({@link ExecutableBits#byContent})과 같은지 본다. git의 권한이 100755인 파일과 "첫 줄이 {@code #!}이고 예외
 * 목록에 없는" 파일이 정확히 같아야, Windows에서 만든 서버 도구 번들과 리눅스 검사 컨테이너의 권한이 리눅스·macOS와 같아진다. 새 스크립트에 실행 권한을 빠뜨리거나 예외 목록에 쓰이지 않는 항목이
 * 남으면 실패한다.
 */
@DisabledOnOs(value = OS.WINDOWS, disabledReason = "zip으로 받아 git init한 Windows 저장소는 모든 파일이 100644입니다. 그 PC에서도 번들은 내용 규칙으로 맞게 만들어지므로 이 검사는 리눅스·macOS에서 합니다")
class ExecutableBitsRepositoryTest {

    /** 첫 줄의 {@code #!}을 빌드 결과(npm 패키지의 명령)로 넘기는 TypeScript 원본. 원본 자체는 실행하지 않는다. */
    private static boolean typeScriptSource(String path) {
        return path.startsWith("frontend/") && path.endsWith(".ts");
    }

    @Test
    @DisplayName("git의 100755 ⇔ 첫 줄이 #!이고 예외 목록에 없다(TypeScript 원본은 늘 100644)")
    void trackedFiles_executableBit_matchesContentRule() throws IOException, InterruptedException {
        // Given
        Path root = repoRoot();
        Map<String, String> modes = TrackedFiles.modes(root);

        // When
        List<String> wrong = new ArrayList<>();
        for (Map.Entry<String, String> entry : modes.entrySet()) {
            String path = entry.getKey();
            String mode = entry.getValue();
            Path file = root.resolve(path);
            if (!mode.startsWith("100") || !Files.isRegularFile(file)) {
                // 링크·하위 모듈, 지운 채 아직 커밋하지 않은 파일
                continue;
            }
            boolean expected = !typeScriptSource(path) && ExecutableBits.byContent(root, file);
            if (mode.equals("100755") != expected) {
                wrong.add(path + " (git " + mode + ", 내용 규칙으로는 " + (expected ? "100755" : "100644") + ")");
            }
        }

        // Then
        assertThat(wrong).as("""
                실행 비트가 내용 규칙과 다릅니다. 스크립트면 `git add --chmod=+x <파일>`(또는 chmod +x 뒤 git add),
                실행하지 않는 파일이면 첫 줄의 #!을 없애거나 이유와 함께 ExecutableBits.NOT_EXECUTABLE에 더합니다""")
                .isEmpty();
    }

    @Test
    @DisplayName("예외 목록의 항목은 모두 추적하는 100644 파일이고 첫 줄이 #!이다(쓰이지 않는 예외 없음)")
    void notExecutable_entries_areUsed() throws IOException, InterruptedException {
        // Given
        Path root = repoRoot();
        Map<String, String> modes = TrackedFiles.modes(root);

        // When
        List<String> stale = new ArrayList<>();
        for (String path : ExecutableBits.NOT_EXECUTABLE.keySet()) {
            Path file = root.resolve(path);
            if (!"100644".equals(modes.get(path)) || !Files.isRegularFile(file)
                    || !ExecutableBits.startsWithShebang(file)) {
                stale.add(path + " (git " + modes.get(path) + ")");
            }
        }

        // Then
        assertThat(stale).as("쓰이지 않는 예외입니다. ExecutableBits.NOT_EXECUTABLE에서 뺍니다")
                .isEmpty();
    }

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }
}
