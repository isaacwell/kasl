package dev.isaacwell.kasl.devtools.core;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * 명령이 도는 환경. 명령은 {@link System#getenv()}, {@link System#out} 대신 이것을 쓴다: 테스트가 환경 변수와 출력을 바꿔 끼운다.
 *
 * @param workspace
 *            저장소(루트와 종류)
 * @param cwd
 *            작업 폴더. 환경 변수로 받은 상대 경로는 이것에 대해 푼다
 * @param env
 *            환경 변수
 * @param out
 *            표준 출력
 * @param err
 *            표준 오류
 * @param cleanups
 *            끝날 때 할 정리
 */
public record Context(Workspace workspace, Path cwd, Map<String, String> env, PrintStream out, PrintStream err,
        Cleanups cleanups) {

    /** 실제 프로세스의 환경. */
    public static Context system() {
        Path cwd = Path.of("")
                .toAbsolutePath();
        Map<String, String> env = System.getenv();
        return new Context(Workspace.detect(env, cwd), cwd, env, System.out, System.err, Cleanups.global());
    }

    public Path root() {
        return workspace.root();
    }

    /** 환경 변수. 없거나 비었으면 null({@code ${NAME:-}}). */
    public @Nullable String env(String name) {
        String value = env.get(name);
        return value == null || value.isEmpty() ? null : value;
    }

    /** 환경 변수. 없거나 비었으면 {@code fallback}({@code ${NAME:-fallback}}). */
    public String env(String name, String fallback) {
        String value = env(name);
        return value == null ? fallback : value;
    }

    /** 환경 변수의 경로. 없으면 {@code fallback}. 상대 경로는 작업 폴더에 대해 푼다. */
    public Path envPath(String name, Path fallback) {
        String value = env(name);
        return value == null ? fallback : cwd.resolve(value);
    }

    /** 환경 변수가 {@code 1}인가({@code [[ "${NAME:-0}" == 1 ]]}). */
    public boolean flag(String name) {
        return "1".equals(env(name));
    }
}
