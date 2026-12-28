package dev.isaacwell.kasl.repotools.checkall;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.RunningProc;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.repotools.taskqueue.TaskHandle;

/**
 * 단계 하나의 실행 환경. 단계의 일({@link StageJob})은 이것으로 하위 명령을 띄우고 기록에 쓴다.
 *
 * <ul>
 * <li>하위 명령은 저장소 루트에서, 물려받은 {@code KASL_*} 환경 변수를 지운 채로, 새 세션에서({@link Proc#newSession()}) 돈다. 출력은 단계의 기록 끝에 붙는다.
 * <li>{@link #terminate(boolean)}(중단 신호): 돌고 있는 명령과 그 하위 프로세스에 TERM을 보낸다. 그 뒤로는 새 명령을 띄우지 않는다.
 * <li>{@link #kill()}: 아는 프로세스를 모두 KILL한다(정리를 더 기다리지 않을 때).
 * </ul>
 */
final class StageIo implements TaskHandle, AutoCloseable {

    private final Path root;
    private final Path log;
    private final Map<String, String> env;
    private final Set<String> removedEnv;
    private final Map<String, String> stageEnv;
    private final Cleanups cleanups;
    private final PrintStream out;
    private final Set<ProcessHandle> known = new LinkedHashSet<>();
    private @Nullable RunningProc current;
    private boolean terminated;

    /**
     * @param env
     *            물려받은 환경 변수(지우기 전)
     * @param removedEnv
     *            하위 명령에 넘기지 않을 환경 변수
     */
    StageIo(Path root, Path log, Map<String, String> env, Set<String> removedEnv, Cleanups cleanups) {
        this(root, log, env, removedEnv, Map.of(), cleanups);
    }

    /**
     * @param stageEnv
     *            이 단계의 모든 명령에 더할 환경 변수
     */
    StageIo(Path root, Path log, Map<String, String> env, Set<String> removedEnv, Map<String, String> stageEnv,
            Cleanups cleanups) {
        this.root = root;
        this.log = log;
        this.env = env;
        this.removedEnv = Set.copyOf(removedEnv);
        this.stageEnv = Map.copyOf(stageEnv);
        this.cleanups = cleanups;
        try {
            Files.createDirectories(log.toAbsolutePath()
                    .getParent());
            // 하위 명령도 같은 파일 끝에 붙이므로 이어 쓰기로 연다(비우는 것은 따로)
            Files.write(log, new byte[0]);
            OutputStream file = Files.newOutputStream(log, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            this.out = new PrintStream(file, true, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    Path root() {
        return root;
    }

    /** 단계의 기록 파일. */
    Path logFile() {
        return log;
    }

    /** 기록에 쓴다(단계 안의 Java 일이 찍는 줄). */
    PrintStream log() {
        return out;
    }

    /** 하위 명령이 받는 환경 변수(지운 것을 빼고 단계의 것을 더한 것). */
    Map<String, String> childEnv() {
        Map<String, String> result = new HashMap<>(env);
        result.keySet()
                .removeAll(removedEnv);
        result.putAll(stageEnv);
        return result;
    }

    /** 중단 신호를 받았는가. 단계 안의 Java 일은 이것을 보고 멈춘다. */
    synchronized boolean terminated() {
        return terminated;
    }

    /** 명령을 돌리고 끝날 때까지 기다린다. 출력은 기록 끝에 붙는다. */
    int exec(List<String> command) {
        return exec(command, Map.of(), log);
    }

    /** 환경 변수를 더해 돌린다(예: {@code KASL_E2E_SKIP_BUILD=1}). 이 단계의 명령에만 준다. */
    int exec(List<String> command, Map<String, String> extraEnv) {
        return exec(command, extraEnv, log);
    }

    /**
     * 명령을 돌리고 끝날 때까지 기다린다.
     *
     * @param output
     *            출력을 붙일 파일(표준 출력과 표준 오류)
     * @return 종료 코드. 중단 신호를 받은 뒤라 띄우지 않았으면 143
     */
    int exec(List<String> command, Map<String, String> extraEnv, Path output) {
        Proc proc = Proc.of(command)
                .dir(root)
                .stdout(Sink.append(output))
                .mergeStderr()
                .newSession()
                .cleanups(cleanups);
        for (String name : removedEnv) {
            proc.envRemove(name);
        }
        proc.env(stageEnv);
        proc.env(extraEnv);
        RunningProc running;
        synchronized (this) {
            if (terminated) {
                return Exit.signal(15);
            }
            out.flush();
            try {
                running = proc.start();
            } catch (DevToolException e) {
                out.println(e.getMessage());
                return e.exitCode();
            }
            current = running;
            known.add(running.handle());
        }
        int code = running.waitFor()
                .exitCode();
        synchronized (this) {
            current = null;
        }
        return code;
    }

    /**
     * 중단: 돌고 있는 명령과 하위 프로세스에 TERM을 보낸다. 다음 명령은 띄우지 않는다.
     *
     * @param sendSignal
     *            TERM을 보내는가. 아니면(같은 신호를 이미 받았다) 기다리기만 한다
     */
    @Override
    public synchronized void terminate(boolean sendSignal) {
        terminated = true;
        RunningProc running = current;
        if (running == null) {
            return;
        }
        List<ProcessHandle> tree = new ArrayList<>();
        running.handle()
                .descendants()
                .forEach(tree::add);
        tree.add(running.handle());
        known.addAll(tree);
        if (!sendSignal) {
            return;
        }
        for (ProcessHandle process : tree) {
            process.destroy();
        }
    }

    /** 아는 프로세스(돌고 있는 명령과 그 하위)가 하나라도 살아 있는가. 살아 있는 것의 하위를 아는 목록에 더한다(정리가 새로 띄운 것). */
    @Override
    public synchronized boolean processesAlive() {
        boolean alive = false;
        for (ProcessHandle process : List.copyOf(known)) {
            if (process.isAlive()) {
                alive = true;
                process.descendants()
                        .forEach(known::add);
            }
        }
        return alive;
    }

    /** 돌고 있는 명령과 그 하위 프로세스의 pid. 자원 기록이 브라우저 컨테이너(이름에 띄운 프로세스의 pid가 든다)를 단계에 맞출 때 쓴다. */
    @Override
    public synchronized Set<Long> processIds() {
        RunningProc running = current;
        if (running == null) {
            return Set.of();
        }
        Set<Long> pids = new LinkedHashSet<>();
        pids.add(running.handle()
                .pid());
        running.handle()
                .descendants()
                .forEach(process -> pids.add(process.pid()));
        return pids;
    }

    /** 아는 프로세스를 모두 KILL한다. */
    @Override
    public synchronized void kill() {
        terminated = true;
        for (ProcessHandle process : List.copyOf(known)) {
            process.descendants()
                    .forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
        }
    }

    @Override
    public void close() {
        out.close();
    }
}
