package dev.isaacwell.kasl.repotools.checkdeploy;

import static dev.isaacwell.kasl.repotools.checkdeploy.Checker.SITE;

import java.util.List;

import dev.isaacwell.kasl.devtools.core.RunId;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxPath;

/**
 * ⑫ 운영자 계정({@code user-data.sh}, {@code server-operators})을 실제로 써 본다.
 *
 * <p>
 * 리눅스 검사 이미지를 systemd로 띄운 한 번 쓰는 컨테이너(네트워크 없음)에서 시나리오 {@value #SCENARIO}를 root로 돌린다. sshd·PAM·sudo-rs·logind·journald와
 * (커널에 있으면) WireGuard가 모두 진짜라, 추가한 사람이 접속되고 제외한 사람의 root 셸까지 끊기는지, OTP 방식의 운영자가 키와 번호를 모두 요구받는지, Lightsail의 비상 접속이 정한
 * 만큼만 열리는지를 본다. 결과는 시나리오가 내는 줄로 받는다: {@code ok}, {@code FAIL}, {@code skip}, 끝까지 갔으면 {@code done}.
 */
final class OperatorChecks {

    /** 컨테이너 이름 접두어. */
    static final String CONTAINER_PREFIX = "kasl-dev-operators-";
    /** 터미널의 물음에 답하는 도구. 컨테이너의 {@code /lab/drive.py}다. */
    static final String DRIVE = "tools/kasl-repo-tools/src/main/linux-check/drive.py";
    private static final String SCENARIO = "tools/kasl-repo-tools/src/main/linux-check/operators-lab.sh";

    private final Checker c;
    private final BoxPath lab;

    OperatorChecks(Checker checker) {
        this.c = checker;
        this.lab = checker.work()
                .resolve("operators");
    }

    void run() {
        c.step("⑫ 운영자 계정: 서버 생성, 추가, 접속, 변경, 제외 (systemd 컨테이너)");
        if (!c.linux()) {
            c.skipLinuxOnly("운영자 계정의 추가·접속·제외를 실제로 해 보기(⑫)");
            return;
        }
        c.delete(lab);
        c.mkdirs(lab.resolve("out"), lab.resolve("conf/deploy"));
        BoxPath site = c.work()
                .resolve("site/" + SITE);
        c.copy(site.resolve("deploy/site.conf"), lab.resolve("conf/deploy/site.conf"));
        c.copy(site.resolve("server.conf"), lab.resolve("conf/server.conf"));
        c.copy(c.src(DRIVE), lab.resolve("drive.py"));
        new SystemdLab(c, "⑫", "운영자 계정", SCENARIO, lab).run(CONTAINER_PREFIX + RunId.current(), List.of(),
                List.of("LAB_SITE=" + SITE), "생성 스크립트부터 추가·접속·거부·변경·중단 뒤 재실행·제외·기록, OTP 방식, 비상 접속까지 %d가지를 확인했습니다");
    }
}
