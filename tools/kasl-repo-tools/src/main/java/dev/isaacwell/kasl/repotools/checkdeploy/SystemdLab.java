package dev.isaacwell.kasl.repotools.checkdeploy;

import java.util.ArrayList;
import java.util.List;

import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxPath;

/**
 * 리눅스 검사 이미지를 systemd로 띄운 한 번 쓰는 컨테이너(네트워크 없음)에서 시나리오 하나를 root로 돌리고 결과 줄을 받는다. sshd·PAM·sudo-rs·logind·journald가 모두
 * 진짜다. 시나리오가 내는 줄은 {@link LabReport}가 읽는다.
 *
 * @param step
 *            건너뛴 검사 앞에 붙이는 단계 번호
 * @param label
 *            실패와 결과 앞에 붙이는 이름
 * @param scenario
 *            시나리오 파일(저장소 루트 기준)
 * @param folder
 *            작업 폴더 아래의 폴더. 컨테이너의 {@code /lab}이고 {@code out/}에 단계별 출력이 남는다
 */
record SystemdLab(Checker c, String step, String label, String scenario, BoxPath folder) {

    /**
     * @param container
     *            컨테이너 이름
     * @param runOptions
     *            {@code podman run}에 더할 옵션
     * @param env
     *            시나리오에 줄 환경 변수({@code 이름=값})
     * @param passedMessage
     *            모두 통과했을 때의 글. {@code %d}에 확인한 수가 들어간다
     */
    void run(String container, List<String> runOptions, List<String> env, String passedMessage) {
        c.writeScript(folder.resolve("scenario.sh"),
                String.join("\n", Checker.lines(c.root()
                        .resolve(scenario))) + "\n");
        try {
            ProcResult started = start(container, runOptions);
            if (!started.ok()) {
                c.print(started);
                c.fail(label + ": 점검할 컨테이너를 실행하지 못했습니다");
                return;
            }
            // 부팅이 끝나기를 기다린다. 컨테이너에서 되지 않는 유닛이 있으면 degraded(1)로 끝나지만 시나리오에는 지장이 없다
            c.podman("exec", container, "systemctl", "is-system-running", "--wait")
                    .capture()
                    .run();
            List<String> args = new ArrayList<>(List.of("exec"));
            env.forEach(value -> args.addAll(List.of("--env", value)));
            args.addAll(List.of(container, "bash", "/lab/scenario.sh"));
            LabReport.read(c, step, label, "작업 폴더의 " + folder.name() + "/out", c.podman(args)
                    .capture()
                    .mergeStderr()
                    .run(), passedMessage);
        } finally {
            c.podman("rm", "--force", "--volumes", container)
                    .capture()
                    .run();
        }
    }

    private ProcResult start(String container, List<String> runOptions) {
        // NET_ADMIN: 컨테이너 자신의 네트워크(wg0, nftables). AUDIT_*: PAM의 로그인 세션
        List<String> args = new ArrayList<>(List.of("run", "--detach", "--name", container, "--systemd=always",
                "--cap-add", "NET_ADMIN,AUDIT_CONTROL,AUDIT_WRITE", "--network", "none", "--security-opt",
                "label=disable"));
        args.addAll(runOptions);
        args.addAll(c.mountArgs(folder, "/lab", false));
        args.addAll(c.mountArgs(c.src("infra/server"), "/src", true));
        args.addAll(List.of(c.linuxImage(), "/sbin/init"));
        return c.podman(args)
                .capture()
                .mergeStderr()
                .run();
    }
}
