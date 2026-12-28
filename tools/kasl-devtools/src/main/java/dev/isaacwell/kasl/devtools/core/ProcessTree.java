package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.LongConsumer;

/**
 * 프로세스와 그 하위 프로세스를 통째로 끈다.
 *
 * <p>
 * 끄기 전에 하위 프로세스 목록({@link ProcessHandle#descendants()})을 먼저 잡아 둔다: 부모가 먼저 끝나면 자식이 다른 부모에게 넘어가 목록에서 빠지기 때문이다.
 * 리눅스·macOS에서 {@link ProcessHandle#destroy()}는 TERM이고 {@code destroyForcibly()}는 KILL이다. Windows에서는 둘 다 바로 끝낸다(정리 기회가
 * 없다). 그래서 Windows에서는 먼저 {@code taskkill /T /F /PID <pid>}로 하위 프로세스까지 한 번에 끈다: Windows가 부모·자식 관계를 따라 끄는 방법이고 TERM이 없어
 * 잃는 것이 없다. 그 뒤 잡아 둔 목록을 하나씩 끄는 것은 리눅스와 같다(taskkill이 없거나 놓친 것).
 *
 * <p>
 * 스스로 데몬이 된 프로세스(부모를 떠난 것, 예: Podman의 conmon)는 목록에 없으므로 끄지 않는다. 컨테이너는 이름으로 내린다.
 */
public final class ProcessTree {

    private ProcessTree() {
    }

    /**
     * TERM을 보내고 {@code grace}만큼 기다린 뒤 남은 것을 KILL한다.
     *
     * @return 모두 끝났으면 {@code true}
     */
    public static boolean kill(ProcessHandle root, Duration grace) {
        return kill(root, grace, Os.isWindows() ? ProcessTree::taskkill : pid -> {
        });
    }

    /**
     * @param treeKill
     *            목록을 하나씩 끄기 전에 하위 프로세스까지 한 번에 끄는 OS의 방법(Windows는 {@code taskkill /T /F}). 테스트가 바꿔 끼운다
     */
    static boolean kill(ProcessHandle root, Duration grace, LongConsumer treeKill) {
        List<ProcessHandle> all = new ArrayList<>();
        root.descendants()
                .forEach(all::add);
        all.add(root);
        if (root.isAlive()) {
            treeKill.accept(root.pid());
        }
        // 자식부터 보낸다: 부모가 먼저 끝나며 자식을 새로 띄우는 일(재시작 감시자)을 줄인다
        for (ProcessHandle process : all) {
            process.destroy();
        }
        if (waitAll(all, grace)) {
            return true;
        }
        for (ProcessHandle process : all) {
            if (process.isAlive()) {
                process.destroyForcibly();
            }
        }
        return waitAll(all, Duration.ofSeconds(5));
    }

    /** Windows: {@code taskkill /T /F /PID <pid>}. 실패해도 넘어간다(뒤에서 하나씩 끈다). */
    private static void taskkill(long pid) {
        try {
            List<String> command = List.of("taskkill", "/T", "/F", "/PID", Long.toString(pid));
            WindowsCommandLine.requirePortable(command);
            Process taskkill = new ProcessBuilder(command)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            if (!taskkill.waitFor(10, TimeUnit.SECONDS)) {
                taskkill.destroyForcibly();
            }
        } catch (IOException e) {
            // taskkill을 찾지 못했다. 하나씩 끄는 것으로 넘어간다
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
        }
    }

    private static boolean waitAll(List<ProcessHandle> processes, Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        for (ProcessHandle process : processes) {
            long left = deadline - System.nanoTime();
            CompletableFuture<ProcessHandle> exit = process.onExit();
            try {
                exit.get(Math.max(left, 0), TimeUnit.NANOSECONDS);
            } catch (TimeoutException e) {
                return false;
            } catch (InterruptedException e) {
                Thread.currentThread()
                        .interrupt();
                return false;
            } catch (ExecutionException e) {
                // onExit는 실패로 끝나지 않는다. 혹시 그러면 살아 있는지로 판단한다
                if (process.isAlive()) {
                    return false;
                }
            }
        }
        return true;
    }
}
