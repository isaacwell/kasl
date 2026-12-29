package dev.isaacwell.kasl.devtools.core;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Podman 부르기. 이 도구가 만든 컨테이너·볼륨·네트워크만 이름으로 다룬다: 전체 정리 명령({@code prune})은 없다.
 *
 * <p>
 * 이름 접두어: 사이트 저장소의 개발용 컨테이너 {@code <사이트>-dev-*}, KASL 저장소의 개발용 컨테이너 {@code <사이트>-<작업 트리 id>-dev-*}(예:
 * {@code demo-1a2b3c4d-dev-db}, 검사용 {@code demoe2e-<id>-}, {@code demoupg-<id>-}. 같은 PC의 다른 작업 트리와 겹치지 않게), 새 사이트 검사
 * {@code tplchk<실행 id>}, 검사 도구의 컨테이너 {@code kasl-dev-*}. {@code check all}이 중단 뒤 이 작업 트리의
 * {@code demoe2e-<id>-}·{@code demoupg-<id>-}와 {@code tplchk}·{@code kasl-dev-}로 남은 것을 찾는다.
 *
 * <p>
 * macOS·Windows에서는 Podman이 가상 머신(podman machine) 안에서 돈다. {@code podman} 명령은 그대로 쓰지만 ① 컨테이너에 주는 호스트
 * 경로({@code --volume})는 머신과 공유하는 폴더(macOS는 기본 {@code /Users}, Windows는 드라이브) 안이어야 하고 ② 게시한 포트는 호스트의 127.0.0.1로 넘어온다 ③
 * SELinux 레이블({@code :Z})는 머신 안에서 처리된다.
 */
public final class Podman {

    private final String executable;

    public Podman(String executable) {
        this.executable = executable;
    }

    /** {@code podman}. 없으면 {@code 도구가 없습니다: podman}으로 끝낸다. */
    public static Podman require() {
        Tools.require("podman");
        return new Podman("podman");
    }

    /** 다른 컨테이너 도구({@code $KASL_CONTAINER})를 쓸 때. */
    public static Podman using(String executable) {
        return new Podman(executable);
    }

    /** {@code podman <인자…>}의 {@link Proc}. */
    public Proc command(String... args) {
        List<String> command = new ArrayList<>();
        command.add(executable);
        command.addAll(Arrays.asList(args));
        return Proc.of(command);
    }

    public Proc command(List<String> args) {
        List<String> command = new ArrayList<>();
        command.add(executable);
        command.addAll(args);
        return Proc.of(command);
    }

    /** 컨테이너가 돌고 있는가({@code podman container inspect --format '{{.State.Running}}'}). */
    public boolean running(String container) {
        ProcResult result = command("container", "inspect", "--format", "{{.State.Running}}", container).capture()
                .stderr(Sink.discard())
                .run();
        return result.ok() && result.out()
                .equals("true");
    }

    /** 컨테이너가 있는가(돌지 않아도). */
    public boolean exists(String container) {
        return command("container", "exists", container).quiet()
                .run()
                .ok();
    }

    /**
     * {@code podman rm --force --ignore --volumes <이름…>}. 실패면 멈춘다. {@code --volumes}는 이미지의 {@code VOLUME} 때문에 생긴 이름 없는
     * 볼륨만 함께 지운다. 이름 있는 볼륨은 {@link #removeVolumeQuietly}로 따로 지운다.
     */
    public void removeContainers(String... containers) {
        List<String> args = new ArrayList<>(List.of("rm", "--force", "--ignore", "--volumes"));
        args.addAll(Arrays.asList(containers));
        command(args).stdout(Sink.discard())
                .check();
    }

    /** {@code podman rm --force --ignore --volumes --time <초> <이름…>}. 실패면 멈춘다. */
    public void removeContainers(int stopTimeoutSeconds, String... containers) {
        List<String> args = new ArrayList<>(
                List.of("rm", "--force", "--ignore", "--volumes", "--time", Integer.toString(stopTimeoutSeconds)));
        args.addAll(Arrays.asList(containers));
        command(args).stdout(Sink.discard())
                .check();
    }

    public boolean volumeExists(String volume) {
        return command("volume", "exists", volume).quiet()
                .run()
                .ok();
    }

    /** {@code podman volume create --label k=v … <이름>}. */
    public void createVolume(String volume, Map<String, String> labels) {
        List<String> args = new ArrayList<>(List.of("volume", "create"));
        labels.forEach((key, value) -> {
            args.add("--label");
            args.add(key + "=" + value);
        });
        args.add(volume);
        command(args).stdout(Sink.discard())
                .check();
    }

    /** {@code podman volume rm --force <이름> >/dev/null 2>&1 || true}. */
    public void removeVolumeQuietly(String volume) {
        command("volume", "rm", "--force", volume).quiet()
                .run();
    }

    public boolean networkExists(String network) {
        return command("network", "exists", network).quiet()
                .run()
                .ok();
    }

    /** {@code podman network rm --force <이름> >/dev/null 2>&1 || true}. */
    public void removeNetworkQuietly(String network) {
        command("network", "rm", "--force", network).quiet()
                .run();
    }

    public boolean imageExists(String image) {
        return command("image", "exists", image).quiet()
                .run()
                .ok();
    }

    /** 게시한 포트들({@code podman port <이름>}의 줄들, 예: {@code 5432/tcp -> 127.0.0.1:15432}). */
    public List<String> ports(String container) {
        return command("port", container).capture()
                .stderr(Sink.discard())
                .run()
                .lines();
    }

    /** 컨테이너 포트가 게시된 호스트 포트({@code podman port <이름> 5432/tcp | head -n 1 | sed 's/.*://'}). 없으면 빈 문자열. */
    public String hostPort(String container, String containerPort) {
        String line = command("port", container, containerPort).capture()
                .stderr(Sink.discard())
                .run()
                .firstLine();
        return line == null ? "" : afterLastColon(line);
    }

    static String afterLastColon(String line) {
        int colon = line.lastIndexOf(':');
        return colon < 0 ? line : line.substring(colon + 1);
    }

    /** {@code podman exec <이름> <명령…>}의 {@link Proc}. 표준 입력을 넘기려면 {@link #execInteractive}. */
    public Proc exec(String container, String... args) {
        List<String> command = new ArrayList<>(List.of("exec", container));
        command.addAll(Arrays.asList(args));
        return command(command);
    }

    /**
     * {@code podman exec -i <이름> <명령…>}의 {@link Proc}. {@link Proc#stdin(String)}이나 {@link Proc#stdinFile(Path)}와 함께
     * 쓴다.
     */
    public Proc execInteractive(String container, String... args) {
        List<String> command = new ArrayList<>(List.of("exec", "-i", container));
        command.addAll(Arrays.asList(args));
        return command(command);
    }

    /**
     * 컨테이너 안에서 셸 스크립트를 돌리는 {@link Proc}({@code podman exec -i <이름> <셸> -s -- <인자…>}, 스크립트는 표준 입력). 스크립트를
     * {@code <셸> -c}의 인자로 넘기지 않는다: Windows에서는 인자 안의 큰따옴표가 명령줄을 지나며 깨진다({@link WindowsCommandLine}). 스크립트 안의 명령은 표준 입력을
     * 읽지 않게 쓴다(셸이 스크립트를 읽는 통로다. 필요하면 {@code </dev/null}이나 파일에서 읽는다).
     *
     * @param shell
     *            컨테이너 안의 셸({@code /bin/bash}, {@code sh} 등)
     * @param args
     *            스크립트의 {@code $1…}. 큰따옴표를 넣지 않는다
     */
    public Proc execScript(String container, String shell, String script, String... args) {
        List<String> command = new ArrayList<>(List.of("exec", "-i", container, shell, "-s", "--"));
        command.addAll(Arrays.asList(args));
        return command(command)
                .stdin(script);
    }

    /** 이름이 접두어로 시작하는 컨테이너({@code podman ps -a --format '{{.Names}}' | grep '^<접두어>'}). */
    public List<String> containersWithPrefix(String prefix) {
        List<String> names = new ArrayList<>();
        for (String name : command("ps", "-a", "--format", "{{.Names}}").capture()
                .stderr(Sink.discard())
                .run()
                .lines()) {
            if (name.startsWith(prefix)) {
                names.add(name);
            }
        }
        return names;
    }

    /**
     * {@code <저장소>:<태그>@sha256:<다이제스트>}에서 태그를 떼고 다이제스트로만 고른다. 첫 콜론에서 자르므로 포트가 붙은 저장소 주소는 쓸 수 없다. 다이제스트가 없으면 그대로.
     */
    public static String imageByDigest(String reference) {
        if (!reference.contains("@sha256:")) {
            return reference;
        }
        String repository = reference.substring(0, reference.indexOf(':'));
        String digest = reference.substring(reference.lastIndexOf('@') + 1);
        return repository + "@" + digest;
    }
}
