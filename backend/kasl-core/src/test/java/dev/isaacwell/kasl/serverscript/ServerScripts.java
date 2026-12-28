package dev.isaacwell.kasl.serverscript;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.condition.OS;

/**
 * 서버 스크립트({@code infra/server/})를 이 PC에서 직접 돌리는 테스트의 단 한 입구.
 *
 * <p>
 * 서버 스크립트는 운영 서버(Ubuntu LTS)에서만 돈다. GNU coreutils({@code stat -c}, {@code date -d} 등)와 리눅스 경로에 기대므로 macOS·Windows
 * 호스트에서는 그대로 돌지 않는다. 그래서 리눅스 호스트가 아니면 이유를 적고 테스트를 건너뛴다(Gradle 테스트 로그에 SKIPPED로 남는다). 스크립트 자체는
 * {@code ./kasl-repo check deploy}가 모든 OS에서 리눅스 검사 컨테이너로 본다.
 *
 * <p>
 * 테스트가 {@code ProcessBuilder}로 {@code sh}·{@code bash}를 직접 띄우지 않고 이 클래스를 거치게 하는 것은 {@code kasl-repo-tools}의
 * {@code HostShellTestsTest}가 저장소 전체에서 본다. 그래서 새 테스트가 같은 실수를 해도 리눅스 PC에서 드러난다.
 */
public final class ServerScripts {

    private ServerScripts() {
    }

    /**
     * 서버 스크립트를 {@code sh}로 돌릴 준비를 한다. 리눅스 호스트가 아니면 테스트를 건너뛴다.
     *
     * @param script
     *            저장소 루트에 대한 스크립트 경로(예: {@code infra/server/container/audit-upload.sh})
     */
    public static ProcessBuilder sh(String script) {
        assumeLinuxHost(script);
        return new ProcessBuilder("sh", repositoryRoot(script).resolve(script)
                .toString());
    }

    /** 리눅스 호스트가 아니면 이유를 적고 테스트를 건너뛴다. */
    public static void assumeLinuxHost(String script) {
        assumeTrue(OS.current() == OS.LINUX, () -> "서버 스크립트(" + script
                + ")는 운영 서버(Ubuntu LTS)의 GNU 도구에 기대므로 리눅스 호스트에서만 실행합니다. 이 OS(" + System.getProperty("os.name")
                + ")에서는 건너뜁니다. 스크립트 자체는 check deploy가 리눅스 검사 컨테이너에서 확인합니다");
    }

    private static Path repositoryRoot(String script) {
        Path current = Path.of("")
                .toAbsolutePath();
        while (current != null && !Files.exists(current.resolve(script))) {
            current = current.getParent();
        }
        if (current == null) {
            throw new IllegalStateException("저장소의 " + script + "를 찾지 못했습니다");
        }
        return current;
    }
}
