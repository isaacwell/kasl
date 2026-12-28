package dev.isaacwell.kasl.devtools.release;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Tools;

/**
 * 이미지 빌드·저장·불러오기. 실제로는 {@code podman}을 부른다({@link #podman()}). 테스트가 가짜로 바꿔 끼운다.
 *
 * <p>
 * macOS·Windows의 podman은 podman machine의 원격 클라이언트다: 빌드 문맥과 Containerfile, {@code save}의 결과, {@code load}의 입력을 클라이언트가
 * API로 주고받으므로 이 PC의 경로를 그대로 준다(머신이 나눠 받은 폴더일 필요가 없다).
 */
public interface Containers {

    /** 도구가 있는가({@code command -v podman}). */
    boolean available();

    /**
     * {@code podman build --platform <CPU 종류> [--no-cache] [--build-arg APP_JAR=<jar>] --tag <이름> --file <파일> <문맥>}.
     * 실패하면 그 종료 코드로 멈춘다.
     */
    void build(String platform, boolean noCache, @Nullable String appJar, String tag, Path file, Path context);

    /** {@code podman save --format docker-archive --output <파일> <이미지>}. */
    void save(String image, Path archive);

    /** {@code podman load --input <파일>}. 표준 출력은 버린다. */
    void load(Path archive);

    /** 이미지의 id(64자리). 없거나 읽지 못하면 빈 문자열. */
    String imageId(String image);

    /**
     * {@code podman <인자…>}로 도구 컨테이너를 돌린다({@link Trivy}). 환경 변수 {@code DOCKER_HOST}는 넘기지 않는다. 표준 출력은 {@code stdout}
     * 파일(null이면 화면)로, 표준 오류는 화면으로 보낸다.
     *
     * @return 종료 코드
     */
    int run(List<String> args, @Nullable Path stdout);

    static Containers podman() {
        return new Containers() {

            @Override
            public boolean available() {
                return Tools.has("podman");
            }

            @Override
            public void build(String platform, boolean noCache, @Nullable String appJar, String tag, Path file,
                    Path context) {
                List<String> command = new ArrayList<>(List.of("podman", "build", "--platform", platform));
                if (noCache) {
                    command.add("--no-cache");
                }
                if (appJar != null) {
                    command.add("--build-arg");
                    command.add("APP_JAR=" + appJar);
                }
                command.addAll(List.of("--tag", tag, "--file", file.toString(), context.toString()));
                orExit(Proc.of(command)
                        .run());
            }

            @Override
            public void save(String image, Path archive) {
                orExit(Proc.of("podman", "save", "--format", "docker-archive", "--output", archive.toString(), image)
                        .run());
            }

            @Override
            public void load(Path archive) {
                orExit(Proc.of("podman", "load", "--input", archive.toString())
                        .stdout(Sink.discard())
                        .run());
            }

            @Override
            public String imageId(String image) {
                ProcResult result = Proc.of("podman", "image", "inspect", "--format", "{{.Id}}", image)
                        .capture()
                        .stderr(Sink.discard())
                        .run();
                return result.ok()
                        ? result.out()
                                .strip()
                        : "";
            }

            @Override
            public int run(List<String> args, @Nullable Path stdout) {
                // 도구 컨테이너(trivy)에는 컨테이너 소켓을 넘기지 않는다: 사이트 CI가 빌드 작업에만 준 DOCKER_HOST가 검사 단계로 새지 않게 한다
                Proc proc = Proc.of(withPodman(args))
                        .envRemove("DOCKER_HOST");
                if (stdout != null) {
                    proc.stdout(Sink.file(stdout));
                }
                return proc.run()
                        .exitCode();
            }
        };
    }

    private static List<String> withPodman(List<String> args) {
        List<String> command = new ArrayList<>();
        command.add("podman");
        command.addAll(args);
        return command;
    }

    /** 하위 명령이 실패하면 그 종료 코드로 멈춘다. 하위 명령이 이미 오류를 찍었으므로 덧붙이지 않는다. */
    static void orExit(ProcResult result) {
        if (!result.ok()) {
            throw new DevToolException(result.exitCode(), "");
        }
    }
}
