package dev.isaacwell.kasl.devtools.release;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import dev.isaacwell.kasl.devtools.core.codecheck.CheckSteps;
import dev.isaacwell.kasl.devtools.core.codecheck.CheckTools;
import dev.isaacwell.kasl.devtools.core.codecheck.ToolLaunch;

/**
 * 사이트의 비밀 값 유출 검사. 명령({@code check leaks}, {@link SiteScan})은 {@link #run}을 부르기만 한다. gitleaks는 고정 버전이고 방식은
 * {@link SiteCodeCheck}와 같다. git 이력 전체를 본다({@code gitleaks git}: CI의 정적 분석 작업은 이력 전체를 받는다).
 */
public final class SiteLeaksCheck {

    private SiteLeaksCheck() {
    }

    /**
     * 검사한다.
     *
     * @param root
     *            사이트 저장소 루트(컨테이너면 읽기 전용으로 붙인다. git 폴더가 그 안에 있어야 한다)
     * @return 종료 코드(통과 0, 실패 1, 도구를 준비하지 못해 건너뛰었으면 77)
     */
    public static int run(Path root, CheckSteps steps) {
        steps.begin("gitleaks");
        ToolLaunch launch = steps.launch("gitleaks", CheckTools.gitleaks(CheckTools.bundled()), root, "");
        if (launch != null) {
            steps.run("gitleaks", launch, List.of("git", "--no-banner", "--no-color", "--redact", "."), Map.of());
        }
        return steps.exit();
    }
}
