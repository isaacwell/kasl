package dev.isaacwell.kasl.repotools.taskqueue;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.IntSupplier;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Signals;

/**
 * 작업을 띄우고 끝나기를 기다리는 실행기. 무엇을 언제 시작할지는 부르는 쪽이 정한다({@link #runUntilIdle}의 {@code fill}, 대기열이면 {@link Scheduler#next()}).
 *
 * <ul>
 * <li>작업은 작업마다 스레드 하나에서 돌고({@link #start}), 끝나면 이벤트 큐에 결과를 넣는다. 중단 신호({@link #signal})도 같은 큐로 들어온다. 이벤트는 이 객체를 돌리는 스레드
 * 하나만 처리하므로 {@link Listener}는 동시에 불리지 않는다.
 * <li>중단 신호: 돌고 있는 모든 작업에 TERM을 보내고({@link TaskHandle#terminate}) 하위 명령의 정리가 끝날 때까지 기다린다. {@code cleanupLimit}이 지나거나
 * 신호를 한 번 더 받으면 남은 프로세스를 KILL한다. 작업이 자기 세션에서 돌지 않으면({@code tasksDetached}가 false: setsid가 없는 macOS·Windows) 터미널의
 * Ctrl+C(INT)가 작업에도 바로 닿으므로 INT에는 TERM을 더 보내지 않는다. 더 보내면 하위 명령이 두 번째 신호로 읽고 정리 없이 끝난다.
 * </ul>
 */
public final class QueueRunner {

    /** 실행기가 알리는 것. 모두 실행기를 돌리는 스레드에서 불린다. */
    public interface Listener {

        /**
         * 작업이 끝났다.
         *
         * @param status
         *            종료 코드. 중단되었으면 {@link Exit#FAIL}
         * @param interrupted
         *            중단 신호로 끝냈는가
         */
        void finished(String task, int status, boolean interrupted);

        /** 첫 중단 신호를 받았다. 이 뒤에 돌고 있는 작업 {@code running}개에 TERM을 보낸다. */
        void interrupting(String signal, int running);

        /** 정리를 더 기다리지 않는다: 남은 프로세스를 KILL한다. */
        void killing();
    }

    private sealed interface Event {
    }

    private record Done(String task, int status) implements Event {
    }

    private record Signal(String name) implements Event {
    }

    private record Running(Thread thread, TaskHandle handle) {
    }

    private final Duration cleanupLimit;
    private final boolean tasksDetached;
    private final String threadPrefix;
    private final Listener listener;
    private final BlockingQueue<Event> events = new LinkedBlockingQueue<>();
    private final Map<String, Running> running = new LinkedHashMap<>();
    /** 돌고 있는 작업(자원 기록 스레드가 읽는다). */
    private final Map<String, TaskHandle> live = new ConcurrentHashMap<>();
    private final Set<String> signaled = new LinkedHashSet<>();
    private @Nullable String interrupted;
    private boolean secondSignal;

    /**
     * 실행기를 만든다.
     *
     * @param cleanupLimit
     *            중단 신호 뒤 작업의 정리를 기다리는 시간
     * @param tasksDetached
     *            작업이 자기 세션에서 도는가({@code setsid})
     * @param threadPrefix
     *            작업 스레드 이름의 앞부분(예: {@code check-all-})
     */
    public QueueRunner(Duration cleanupLimit, boolean tasksDetached, String threadPrefix, Listener listener) {
        this.cleanupLimit = cleanupLimit;
        this.tasksDetached = tasksDetached;
        this.threadPrefix = threadPrefix;
        this.listener = listener;
    }

    /** 중단 신호(INT, TERM, HUP). 어느 스레드에서 불러도 된다(신호 처리 스레드). */
    public void signal(String name) {
        events.add(new Signal(name));
    }

    /** 이 프로세스가 받는 중단 신호를 이 실행기로 돌린다({@link Signals#intercept}). 끝나면 닫는다. */
    public Cleanups.Registration interceptSignals() {
        return Signals.intercept((name, number) -> signal(name));
    }

    /** 받은 첫 중단 신호의 이름. 받지 않았으면 null. */
    public @Nullable String interrupted() {
        return interrupted;
    }

    /**
     * 작업을 띄운다. {@code body}는 작업마다의 스레드에서 돌고 종료 코드를 돌려준다(던지면 실패로 적는다. 기록을 남기려면 body가 직접 잡는다).
     *
     * @param handle
     *            중단 신호 때 작업의 프로세스를 다룬다
     */
    public void start(String task, TaskHandle handle, IntSupplier body) {
        if (running.containsKey(task)) {
            throw new IllegalStateException("이미 돌고 있는 작업입니다: " + task);
        }
        Thread thread = Thread.ofPlatform()
                .name(threadPrefix + task)
                .unstarted(() -> {
                    int status;
                    try {
                        status = body.getAsInt();
                    } catch (RuntimeException e) {
                        status = Exit.FAIL;
                    }
                    events.add(new Done(task, status));
                });
        running.put(task, new Running(thread, handle));
        live.put(task, handle);
        thread.start();
    }

    /** 돌고 있는가. */
    public boolean isRunning(String task) {
        return running.containsKey(task);
    }

    /** 돌고 있는 작업의 이름(시작한 순서대로). */
    public List<String> runningTasks() {
        return List.copyOf(running.keySet());
    }

    /** 돌고 있는 작업마다 그 프로세스의 pid(자원 기록 스레드가 부른다). */
    public Map<String, Set<Long>> liveProcesses() {
        Map<String, Set<Long>> tasks = new TreeMap<>();
        for (Map.Entry<String, TaskHandle> task : live.entrySet()) {
            tasks.put(task.getKey(), task.getValue()
                    .processIds());
        }
        return tasks;
    }

    /**
     * 도는 작업이 없을 때까지 이벤트를 처리한다. 이벤트를 처리할 때마다(처음 한 번, 작업이 끝나거나 신호를 받을 때마다) {@code fill}을 불러 새 작업을 시작하게 한다. {@code fill}이
     * 작업을 시작하지 않았고 도는 것이 없으면 끝난다.
     */
    public void runUntilIdle(Runnable fill) throws InterruptedException {
        while (true) {
            drain();
            fill.run();
            if (running.isEmpty()) {
                break;
            }
            handle(events.take());
        }
    }

    /** 쌓인 이벤트를 모두 처리한다(새 이벤트를 기다리지 않는다). */
    public void drain() throws InterruptedException {
        Event event;
        while ((event = events.poll()) != null) {
            handle(event);
        }
    }

    private void handle(Event event) throws InterruptedException {
        switch (event) {
            case Done done -> {
                live.remove(done.task());
                if (running.remove(done.task()) != null) {
                    listener.finished(done.task(), done.status(), false);
                }
            }
            case Signal signal -> {
                onSignal(signal.name());
                shutdown();
            }
        }
    }

    // ---- 중단 ----

    private void onSignal(String name) {
        if (interrupted != null) {
            // 두 번째 신호: 정리를 더 기다리지 않는다(shutdown이 본다)
            secondSignal = true;
            return;
        }
        interrupted = name;
        listener.interrupting(name, running.size());
        for (Map.Entry<String, Running> entry : running.entrySet()) {
            terminate(entry.getKey(), entry.getValue());
        }
    }

    private void terminate(String task, Running stage) {
        if (signaled.add(task)) {
            stage.handle()
                    .terminate(tasksDetached || !"INT".equals(interrupted));
        }
    }

    /** TERM을 보낸 작업의 정리(하위 명령의 정리)가 끝날 때까지 기다린다. 시간이 넘거나 신호를 한 번 더 받으면 KILL한다. */
    private void shutdown() throws InterruptedException {
        long deadline = System.nanoTime() + cleanupLimit.toNanos();
        // 신호를 받는 사이에 시작한 작업이 있으면 그것에도 보낸다
        for (Map.Entry<String, Running> entry : running.entrySet()) {
            terminate(entry.getKey(), entry.getValue());
        }
        while (true) {
            boolean alive = false;
            for (Running task : running.values()) {
                // 작업의 첫 프로세스가 끝나도 정리하는 하위 프로세스가 남아 있을 수 있다
                if (task.thread()
                        .isAlive()
                        || task.handle()
                                .processesAlive()) {
                    alive = true;
                }
            }
            if (!alive) {
                break;
            }
            if (System.nanoTime() >= deadline || secondSignal) {
                listener.killing();
                for (Running task : running.values()) {
                    task.handle()
                            .kill();
                }
                for (Running task : running.values()) {
                    task.thread()
                            .join();
                }
                break;
            }
            Event event = events.poll(200, TimeUnit.MILLISECONDS);
            if (event instanceof Signal signal) {
                onSignal(signal.name());
            }
        }
        for (String task : List.copyOf(running.keySet())) {
            running.remove(task);
            live.remove(task);
            listener.finished(task, Exit.FAIL, true);
        }
    }
}
