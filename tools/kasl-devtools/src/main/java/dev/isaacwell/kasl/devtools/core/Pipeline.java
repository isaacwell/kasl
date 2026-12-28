package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 명령을 파이프로 잇는다. bash의 {@code a | b | c}에 {@code set -o pipefail}을 더한 것에 해당한다.
 *
 * <pre>{@code
 * // podman save "$image" | zstd -T0 -3 | ssh "$target" "…load…"
 * Pipeline.of(List.of(List.of("podman", "save", image), List.of("zstd", "-T0", "-3"), List.of("ssh", target, remote)))
 *         .run()
 *         .orThrow();
 * }</pre>
 *
 * <ul>
 * <li>단계 사이의 데이터는 바이트 그대로 흐른다(줄바꿈을 바꾸지 않는다). 첫 단계의 표준 입력과 모든 단계의 표준 오류, 마지막 단계의 표준 출력은 이 프로세스의 것을 그대로 쓴다: 비밀번호·보안 키 입력을
 * 묻는 도구가 터미널을 쓸 수 있다.
 * <li>모든 단계의 종료 코드를 본다. 하나라도 0이 아니면 실패이고, 결과의 종료 코드는 0이 아닌 마지막 단계의 것이다(pipefail).
 * <li>도는 동안은 {@link Cleanups}에 올라가 Ctrl+C면 모두 꺼진다.
 * </ul>
 */
public final class Pipeline {

    private final List<List<String>> stages;
    private boolean stdinInherit = true;

    private Pipeline(List<List<String>> stages) {
        if (stages.size() < 2) {
            throw new IllegalArgumentException("파이프에는 명령이 둘 이상 있어야 합니다");
        }
        this.stages = List.copyOf(stages);
    }

    /** 단계들(앞에서 뒤로). 단계마다 명령과 인자다. */
    public static Pipeline of(List<List<String>> stages) {
        return new Pipeline(stages);
    }

    /** 첫 단계의 표준 입력을 비운다({@code </dev/null}). 기본은 이 프로세스의 표준 입력을 넘긴다. */
    public Pipeline noStdin() {
        this.stdinInherit = false;
        return this;
    }

    /** 결과. */
    public record Result(String display, List<Integer> exitCodes) {

        public boolean ok() {
            return exitCodes.stream()
                    .allMatch(code -> code == 0);
        }

        /** pipefail의 종료 코드: 0이 아닌 마지막 값, 모두 0이면 0. */
        public int exitCode() {
            int result = 0;
            for (int code : exitCodes) {
                if (code != 0) {
                    result = code;
                }
            }
            return result;
        }

        /** 실패면 {@link DevToolException}(그 종료 코드). */
        public Result orThrow() {
            if (!ok()) {
                throw new DevToolException(exitCode(), "명령이 실패했습니다(종료 코드 " + exitCodes + "): " + display);
            }
            return this;
        }
    }

    public Result run() {
        List<ProcessBuilder> builders = new ArrayList<>();
        for (int i = 0; i < stages.size(); i++) {
            WindowsCommandLine.requirePortable(stages.get(i));
            ProcessBuilder builder = new ProcessBuilder(Tools.resolveCommand(stages.get(i)));
            builder.redirectError(ProcessBuilder.Redirect.INHERIT);
            if (i == 0 && stdinInherit) {
                builder.redirectInput(ProcessBuilder.Redirect.INHERIT);
            }
            if (i == stages.size() - 1) {
                builder.redirectOutput(ProcessBuilder.Redirect.INHERIT);
            }
            builders.add(builder);
        }
        List<Process> processes;
        try {
            processes = ProcessBuilder.startPipeline(builders);
        } catch (IOException e) {
            throw new DevToolException(127, "명령을 실행하지 못했습니다: " + display() + " (" + e.getMessage() + ")");
        }
        List<Cleanups.Registration> registrations = new ArrayList<>();
        for (Process process : processes) {
            registrations.add(Cleanups.global()
                    .track(process.toHandle()));
        }
        if (!stdinInherit) {
            closeQuietly(processes.getFirst());
        }
        List<Integer> codes = new ArrayList<>();
        try {
            for (Process process : processes) {
                codes.add(process.waitFor());
            }
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            throw new DevToolException(Exit.FAIL, "기다리는 중에 중단되었습니다: " + display());
        } finally {
            registrations.forEach(Cleanups.Registration::close);
        }
        return new Result(display(), List.copyOf(codes));
    }

    private static void closeQuietly(Process process) {
        try {
            process.getOutputStream()
                    .close();
        } catch (IOException e) {
            // 이미 끝난 프로세스
        }
    }

    private String display() {
        List<String> parts = new ArrayList<>();
        for (List<String> stage : stages) {
            parts.add(String.join(" ", stage));
        }
        return String.join(" | ", parts);
    }
}
