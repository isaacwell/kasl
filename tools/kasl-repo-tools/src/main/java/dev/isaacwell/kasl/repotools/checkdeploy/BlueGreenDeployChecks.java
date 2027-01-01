package dev.isaacwell.kasl.repotools.checkdeploy;

import static dev.isaacwell.kasl.repotools.checkdeploy.Checker.SITE;

import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxPath;

/**
 * ⑮ 무중단 배포의 흐름. 시나리오 {@value #SCENARIO}가 서버의 {@code kasl-deploy}·{@code kasl-render}·{@code maint}를 그대로 실행하고 systemctl과
 * podman만 가짜로 바꾼다. 단계마다 실패와 강제 종료를 일으켜, 이전 앱이 계속 운영되고 다시 시작한 서버가 표시 파일의 색만 실행하는지 확인한다.
 */
final class BlueGreenDeployChecks {

    private static final String SCENARIO = "tools/kasl-repo-tools/src/main/linux-check/blue-green-lab.sh";

    private final Checker c;

    BlueGreenDeployChecks(Checker checker) {
        this.c = checker;
    }

    void run() {
        c.step("⑮ 무중단 배포의 흐름: 단계별 실패, 강제 종료, 되돌리기, 배포 방식의 변경");
        if (!c.linux()) {
            c.skipLinuxOnly("무중단 배포의 흐름을 가짜 서비스로 실행해 보기(⑮)");
            return;
        }
        BoxPath lab = c.work()
                .resolve("blue-green-lab");
        c.delete(lab);
        c.mkdirs(lab);
        BoxPath scenario = lab.resolve("scenario.sh");
        c.write(scenario, Checker.read(c.root()
                .resolve(SCENARIO)));
        ProcResult result = c.proc("bash", scenario.toString(), c.src("infra/server")
                .toString(),
                c.work()
                        .resolve("site/" + SITE)
                        .toString(),
                lab.toString())
                .capture()
                .run();
        LabReport.read(c, "⑮", "무중단 배포", lab.toString(), result,
                "단계별 실패와 호출마다의 강제 종료에도 요청을 받는 앱이 유지되고, 기록과 되돌리기가 맞는지 %d가지를 확인했습니다");
    }
}
