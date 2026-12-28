package dev.isaacwell.kasl.repotools.checkdeploy;

import java.nio.file.Path;

import dev.isaacwell.kasl.devtools.core.HostLocks;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.RunId;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.repotools.linuxcheck.LinuxBox;

/**
 * ⑭ 운영자의 DB 접속({@code kasl-db}): 자기 이름의 읽기 전용 역할로만 들어가고, 문장이 그 이름으로 기록되고, 제외하면 끊기는지.
 *
 * <p>
 * 시나리오 {@value #SCENARIO}가 운영과 같은 pgaudit DB 이미지를 DB 유닛의 옵션 그대로 실행해 본다. 접속 허용표(peer 인증)는 컨테이너의 사용자를 보므로 진짜
 * {@code podman exec}이 필요하고, 그래서 리눅스 검사 컨테이너가 아니라 이 PC에서 돈다. 다른 OS에서는 서버 스크립트의 bash가 달라 건너뛴다.
 */
final class DbOperatorChecks {

    /** 컨테이너 이름 접두어. */
    static final String CONTAINER_PREFIX = "kasl-dev-dbop-";
    private static final String IMAGE_NAME = "localhost/kasl-dev-pgaudit";
    private static final String SCENARIO = "tools/kasl-repo-tools/src/main/linux-check/db-operator-lab.sh";
    private static final String CONTAINERFILE = "infra/kasl-infra-tools/src/main/resources/dev/isaacwell/kasl/infra/dbimage/Containerfile";
    private static final String BOOTSTRAP = "backend/kasl-core/src/main/resources/db/bootstrap/bootstrap.sql";
    private static final String CHECK = "운영자의 DB 접속을 실제 PostgreSQL로 해 보기(⑭)";

    private final Checker c;

    DbOperatorChecks(Checker checker) {
        this.c = checker;
    }

    void run() {
        c.step("⑭ 운영자의 DB 접속: kasl-db (pgaudit이 든 PostgreSQL)");
        if (!c.linux()) {
            c.skipLinuxOnly(CHECK);
            return;
        }
        if (!Os.isLinux()) {
            c.skip(CHECK, "리눅스에서만 합니다");
            return;
        }
        Path work = c.hostWork()
                .toAbsolutePath()
                .resolve("db-operator");
        Checker.mkdirs(work);
        String text = String.join("\n", Checker.lines(c.root()
                .resolve(CONTAINERFILE))) + "\n";
        String image = IMAGE_NAME + ":" + LinuxBox.imageTag(text);
        Path log = work.resolve("image.log");
        if (!HostLocks.call("pgaudit-check-image", () -> build(image, text, log))) {
            c.skip(CHECK, "pgaudit이 든 DB 이미지를 만들지 못했습니다. 기록: " + log);
            return;
        }
        ProcResult result = Proc
                .of("bash", c.root()
                        .resolve(SCENARIO)
                        .toString(),
                        c.root()
                                .resolve("infra/server")
                                .toString(),
                        c.root()
                                .resolve(BOOTSTRAP)
                                .toString(),
                        image, CONTAINER_PREFIX + RunId.current(), work.toString())
                .capture()
                .mergeStderr()
                .run();
        LabReport.read(c, "⑭", "운영자의 DB 접속", work.resolve("out")
                .toString(), result,
                "자기 이름의 읽기 전용 역할로만 접속하고, 문장이 그 이름으로 기록되고, 제외하거나 15분 동안 쓰지 않으면 끊기는지 %d가지를 확인했습니다");
    }

    /** 이미지가 없으면 만든다. 정의가 다른 파일을 복사하지 않으므로 표준 입력으로만 준다. 운영은 x86_64이지만 이 검사는 이 PC의 구조로 만든다. */
    private boolean build(String image, String containerfile, Path log) {
        if (c.podman("image", "exists", image)
                .run()
                .ok()) {
            return true;
        }
        c.say("pgaudit이 든 DB 이미지를 만듭니다(이미지 정의를 고친 뒤 처음 한 번. 기록: " + log + ")");
        return c.podman("build", "--tag", image, "-")
                .stdin(containerfile)
                .stdout(Sink.file(log))
                .mergeStderr()
                .run()
                .ok();
    }
}
