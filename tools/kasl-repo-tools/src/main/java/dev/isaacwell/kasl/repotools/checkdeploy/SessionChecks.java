package dev.isaacwell.kasl.repotools.checkdeploy;

import java.util.List;

import dev.isaacwell.kasl.devtools.core.RunId;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxPath;

/**
 * ⑬ 배포와 복구를 하는 동안 SSH 연결이 끊겨도 서버가 끝까지 하는지({@code kasl-deploy}, {@code restore}) 실제로 끊어 본다.
 *
 * <p>
 * systemd로 띄운 컨테이너의 진짜 sshd·sudo-rs로 접속해 시나리오 {@value #SCENARIO}가 단계마다 연결을 끊는다. 이미지와 DB(podman)만 가짜다. 쓰지 않는 접속을 끊는
 * 설정(host/etc/idle-timeout.sh)도 시간을 줄여 같은 곳에서 본다.
 */
final class SessionChecks {

    /** 컨테이너 이름 접두어. */
    static final String CONTAINER_PREFIX = "kasl-dev-session-";
    private static final String SCENARIO = "tools/kasl-repo-tools/src/main/linux-check/session-lab.sh";

    private final Checker c;

    SessionChecks(Checker checker) {
        this.c = checker;
    }

    void run() {
        c.step("⑬ SSH 연결: 끊긴 배포와 복구, 쓰지 않는 접속 (systemd 컨테이너)");
        if (!c.linux()) {
            c.skipLinuxOnly("배포·복구 중에 SSH 연결을 실제로 끊어 보기(⑬)");
            return;
        }
        BoxPath lab = c.work()
                .resolve("session");
        c.delete(lab);
        c.mkdirs(lab.resolve("out"));
        // tcp_retries2: 패킷이 사라진 연결을 서버가 포기하기까지의 재전송 횟수. 기본값(15분쯤)을 기다리지 않게 줄인다
        new SystemdLab(c, "⑬", "SSH 연결", SCENARIO, lab).run(CONTAINER_PREFIX + RunId.current(),
                List.of("--sysctl", "net.ipv4.tcp_retries2=3"), List.of(),
                "배포·되돌리기·복구를 단계마다 끊어도 끝까지 가고, 겹쳐 실행하지 못하고, 멈춘 복구를 다시 실행할 수 있는지, 쓰지 않는 셸만 닫히는지 %d가지를 확인했습니다");
    }
}
