package dev.isaacwell.kasl.repotools.taskqueue;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import dev.isaacwell.kasl.devtools.core.Exit;

/** 프로세스 없이 가짜 작업(스레드가 기다리는 것)으로 실행기를 본다. 실제 하위 프로세스와 신호는 CheckAllRunTest가 본다. */
@Timeout(30)
class QueueRunnerTest {

    /** 끝나라는 말을 받을 때까지 기다리는 가짜 작업. */
    private static final class FakeTask implements TaskHandle {

        private final CountDownLatch release = new CountDownLatch(1);
        private final List<Boolean> terminations = Collections.synchronizedList(new ArrayList<>());
        private final boolean ignoresTerm;
        private volatile boolean killed;

        FakeTask(boolean ignoresTerm) {
            this.ignoresTerm = ignoresTerm;
        }

        int body(int status) {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread()
                        .interrupt();
            }
            return status;
        }

        @Override
        public void terminate(boolean sendSignal) {
            terminations.add(sendSignal);
            if (sendSignal && !ignoresTerm) {
                release.countDown();
            }
        }

        @Override
        public boolean processesAlive() {
            return false;
        }

        @Override
        public void kill() {
            killed = true;
            release.countDown();
        }

        @Override
        public Set<Long> processIds() {
            return Set.of(42L);
        }
    }

    private static final class Recorder implements QueueRunner.Listener {

        final List<String> events = Collections.synchronizedList(new ArrayList<>());

        @Override
        public void finished(String task, int status, boolean interrupted) {
            events.add(task + " " + status + (interrupted ? " 중단" : ""));
        }

        @Override
        public void interrupting(String signal, int running) {
            events.add("신호 " + signal + " " + running);
        }

        @Override
        public void killing() {
            events.add("KILL");
        }
    }

    @Test
    @DisplayName("fill이 시작한 작업이 모두 끝날 때까지 돌고, 실패한 작업 뒤에도 다음 작업을 시작한다")
    void runUntilIdle_failureInMiddle_continues() throws InterruptedException {
        // Given
        Recorder recorder = new Recorder();
        QueueRunner runner = new QueueRunner(Duration.ofSeconds(5), true, "test-", recorder);
        List<String> queue = new ArrayList<>(List.of("a", "b", "c"));

        // When: 한 번에 하나씩, b는 실패
        runner.runUntilIdle(() -> {
            if (runner.runningTasks()
                    .isEmpty() && !queue.isEmpty()) {
                String task = queue.removeFirst();
                FakeTask fake = new FakeTask(false);
                fake.release.countDown();
                runner.start(task, fake, () -> fake.body(task.equals("b") ? Exit.FAIL : 0));
            }
        });

        // Then
        assertThat(recorder.events).containsExactly("a 0", "b " + Exit.FAIL, "c 0");
        assertThat(runner.interrupted()).isNull();
    }

    @Test
    @DisplayName("중단 신호를 받으면 돌고 있는 작업에 TERM을 보내고 정리를 기다린 뒤 중단으로 적는다")
    void signal_running_terminatesAndRecordsInterrupted() throws InterruptedException {
        // Given
        Recorder recorder = new Recorder();
        QueueRunner runner = new QueueRunner(Duration.ofSeconds(5), true, "test-", recorder);
        FakeTask fake = new FakeTask(false);
        CountDownLatch started = new CountDownLatch(1);

        // When
        boolean[] launched = {false};
        Thread signaller = Thread.ofPlatform()
                .start(() -> {
                    try {
                        started.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread()
                                .interrupt();
                    }
                    runner.signal("TERM");
                });
        runner.runUntilIdle(() -> {
            if (!launched[0]) {
                launched[0] = true;
                runner.start("a", fake, () -> {
                    started.countDown();
                    return fake.body(0);
                });
                assertThat(runner.liveProcesses()).containsEntry("a", Set.of(42L));
            }
        });
        signaller.join();

        // Then
        assertThat(recorder.events).containsExactly("신호 TERM 1", "a " + Exit.FAIL + " 중단");
        assertThat(fake.terminations).containsExactly(true);
        assertThat(runner.interrupted()).isEqualTo("TERM");
        assertThat(runner.liveProcesses()).isEmpty();
    }

    @Test
    @DisplayName("작업이 자기 세션에서 돌지 않으면 INT에는 TERM을 더 보내지 않고, 두 번째 신호에 KILL한다")
    void signal_notDetachedSecondInt_killsWithoutTerm() throws InterruptedException {
        // Given
        Recorder recorder = new Recorder();
        QueueRunner runner = new QueueRunner(Duration.ofSeconds(20), false, "test-", recorder);
        FakeTask fake = new FakeTask(true);
        CountDownLatch started = new CountDownLatch(1);

        // When
        boolean[] launched = {false};
        Thread signaller = Thread.ofPlatform()
                .start(() -> {
                    try {
                        started.await(5, TimeUnit.SECONDS);
                        runner.signal("INT");
                        Thread.sleep(500);
                        runner.signal("INT");
                    } catch (InterruptedException e) {
                        Thread.currentThread()
                                .interrupt();
                    }
                });
        runner.runUntilIdle(() -> {
            if (!launched[0]) {
                launched[0] = true;
                runner.start("a", fake, () -> {
                    started.countDown();
                    return fake.body(0);
                });
            }
        });
        signaller.join();

        // Then
        assertThat(fake.terminations).containsExactly(false);
        assertThat(fake.killed).isTrue();
        assertThat(recorder.events).containsExactly("신호 INT 1", "KILL", "a " + Exit.FAIL + " 중단");
    }

    @Test
    @DisplayName("작업이 던지면 실패로 적는다")
    void start_bodyThrows_recordsFailure() throws InterruptedException {
        // Given
        Recorder recorder = new Recorder();
        QueueRunner runner = new QueueRunner(Duration.ofSeconds(5), true, "test-", recorder);
        boolean[] launched = {false};

        // When
        runner.runUntilIdle(() -> {
            if (!launched[0]) {
                launched[0] = true;
                runner.start("a", new FakeTask(false), () -> {
                    throw new IllegalStateException("깨짐");
                });
            }
        });

        // Then
        assertThat(recorder.events).containsExactly("a " + Exit.FAIL);
    }
}
