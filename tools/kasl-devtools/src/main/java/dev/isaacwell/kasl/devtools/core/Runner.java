package dev.isaacwell.kasl.devtools.core;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * 짧게 돌고 끝나는 확인용 명령({@code java -version}, {@code podman info} 등)을 부르고 출력을 받는다. 환경 점검({@code doctor})이 쓴다. 테스트는 가짜 실행기를
 * 끼워 명령의 출력을 흉내 낸다.
 */
@FunctionalInterface
public interface Runner {

    /** 명령이 없을 때의 종료 코드({@code command not found}와 같다). */
    int NOT_FOUND = 127;

    /**
     * 명령을 돌려 표준 출력과 표준 오류를 합친 출력({@link ProcResult#stdout()})과 종료 코드를 받는다. 명령이 없으면 종료 코드 {@link #NOT_FOUND}.
     *
     * @param env
     *            더할 환경 변수
     */
    ProcResult run(List<String> command, Map<String, String> env);

    default ProcResult run(String... command) {
        return run(List.of(command), Map.of());
    }

    /** 실제로 부른다. 표준 입력은 비우고, 한 명령에 1분까지 기다린다. */
    static Runner system() {
        return (command, env) -> {
            try {
                return Proc.of(command)
                        .env(env)
                        .capture()
                        .mergeStderr()
                        .timeout(Duration.ofMinutes(1))
                        .run();
            } catch (DevToolException e) {
                if (e.exitCode() == NOT_FOUND) {
                    return new ProcResult(String.join(" ", command), NOT_FOUND, "", "", false);
                }
                throw e;
            }
        };
    }
}
