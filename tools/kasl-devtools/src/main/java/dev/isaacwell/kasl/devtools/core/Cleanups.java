package dev.isaacwell.kasl.devtools.core;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.jspecify.annotations.Nullable;

/**
 * 끝날 때 할 정리. bash의 {@code trap cleanup EXIT INT TERM HUP}에 해당한다.
 *
 * <p>
 * 정리는 두 가지다. ① {@link Proc#start()}로 띄워 아직 돌고 있는 프로세스(하위 프로세스까지 통째로 끈다) ② {@link #register}로 등록한 일(컨테이너 내리기, 임시 폴더 지우기
 * 등). 끝날 때 ①을 먼저 끄고 ②를 등록의 역순으로 돌린다. 정상 종료면 디스패처가 명령이 끝난 뒤 {@link #runAll()}을 부르고, Ctrl+C·TERM·HUP이면 JVM의 종료 훅이 같은 일을
 * 한다(종료 코드는 JVM이 128+신호 번호로 정한다). 한 번만 돈다.
 *
 * <p>
 * 프로세스 끄기는 {@link #processGrace()}가 지나면 KILL로 바꾼다. 정리 중에 신호를 한 번 더 받으면 {@link Signals}가 {@link #forceKill()}로 바로
 * KILL한다.
 */
public final class Cleanups {

    private static final Cleanups GLOBAL = new Cleanups();
    private static final AtomicBoolean HOOK_INSTALLED = new AtomicBoolean();

    private final List<Entry> tasks = new ArrayList<>();
    private final List<Tracked> processes = new ArrayList<>();
    private final List<ProcessHandle> stopping = new ArrayList<>();
    private final AtomicBoolean done = new AtomicBoolean();
    private Duration processGrace = Duration.ofSeconds(10);

    /** 등록 취소용 핸들. */
    public interface Registration extends AutoCloseable {

        /** 등록을 지운다(정리할 필요가 없어졌을 때). */
        @Override
        void close();
    }

    private record Entry(String label, Runnable task) {
    }

    /** 끝날 때 끌 프로세스와 그 기다림(null이면 {@link #processGrace()}). */
    private record Tracked(ProcessHandle process, @Nullable Duration grace) {
    }

    /** 프로세스 전체가 함께 쓰는 정리 목록. */
    public static Cleanups global() {
        return GLOBAL;
    }

    /** 종료 훅을 건다. 디스패처가 시작할 때 한 번 부른다. */
    public static void installShutdownHook() {
        if (HOOK_INSTALLED.compareAndSet(false, true)) {
            Runtime.getRuntime()
                    .addShutdownHook(Thread.ofPlatform()
                            .name("kasl-dev-cleanup")
                            .unstarted(GLOBAL::runAll));
        }
    }

    /** 끌 때 TERM을 보낸 뒤 KILL까지 기다리는 시간. 기본 10초. */
    public synchronized Duration processGrace() {
        return processGrace;
    }

    public synchronized void processGrace(Duration grace) {
        this.processGrace = grace;
    }

    /**
     * 정리할 일을 등록한다. 등록의 역순으로 돈다. 정리 안의 예외는 표준 오류에 알리고 다음 정리를 이어 간다.
     *
     * @param label
     *            실패했을 때 알림에 쓸 이름
     */
    public synchronized Registration register(String label, Runnable task) {
        Entry entry = new Entry(label, task);
        tasks.add(entry);
        return () -> {
            synchronized (this) {
                tasks.remove(entry);
            }
        };
    }

    /** 끝날 때 하위 프로세스까지 끌 프로세스를 등록한다. {@link Proc#start()}가 부른다. 기다림은 {@link #processGrace()}다. */
    public Registration track(ProcessHandle process) {
        return track(process, null);
    }

    /**
     * 끝날 때 하위 프로세스까지 끌 프로세스를 그 프로세스만의 기다림과 함께 등록한다(예: 종료에 시간이 드는 앱).
     *
     * @param grace
     *            TERM 뒤 KILL까지 기다리는 시간. null이면 {@link #processGrace()}
     */
    public synchronized Registration track(ProcessHandle process, @Nullable Duration grace) {
        Tracked tracked = new Tracked(process, grace);
        processes.add(tracked);
        return () -> {
            synchronized (this) {
                processes.remove(tracked);
            }
        };
    }

    /** 끄는 중이거나 돌고 있는 프로세스를 하위까지 바로 KILL한다(두 번째 신호). */
    public void forceKill() {
        List<ProcessHandle> all;
        synchronized (this) {
            all = new ArrayList<>(stopping);
            processes.forEach(tracked -> all.add(tracked.process()));
        }
        for (ProcessHandle process : all) {
            process.descendants()
                    .forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
        }
    }

    /** 정리를 모두 돌린다. 두 번째 부름부터는 아무것도 하지 않는다. */
    public void runAll() {
        if (!done.compareAndSet(false, true)) {
            return;
        }
        List<Tracked> running;
        List<Entry> work;
        Duration grace;
        synchronized (this) {
            running = new ArrayList<>(processes);
            processes.clear();
            running.forEach(tracked -> stopping.add(tracked.process()));
            work = new ArrayList<>(tasks);
            tasks.clear();
            grace = processGrace;
        }
        for (Tracked tracked : running.reversed()) {
            if (tracked.process()
                    .isAlive()) {
                Duration own = tracked.grace();
                ProcessTree.kill(tracked.process(), own == null ? grace : own);
            }
        }
        for (Entry entry : work.reversed()) {
            try {
                entry.task()
                        .run();
            } catch (RuntimeException e) {
                System.err.println("정리 실패(" + entry.label() + "): " + e.getMessage());
            }
        }
    }
}
