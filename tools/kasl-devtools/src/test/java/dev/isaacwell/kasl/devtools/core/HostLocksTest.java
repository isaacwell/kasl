package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 이 PC의 잠금: 같은 JVM 안의 스레드끼리, 같은 스레드의 겹친 잡기, 다른 프로세스(다른 JVM)가 쥔 잠금. */
class HostLocksTest {

    @Nested
    @DisplayName("call 테스트")
    class CallTest {

        @Test
        @DisplayName("같은 JVM의 두 스레드가 같은 이름을 잡으면 OverlappingFileLockException 없이 뒤의 것이 앞의 것이 끝나기를 기다린다")
        void call_twoThreadsSameName_secondWaits(@TempDir Path dir) throws Exception {
            // Given
            List<String> events = new CopyOnWriteArrayList<>();
            AtomicReference<Throwable> secondError = new AtomicReference<>();
            CountDownLatch firstEntered = new CountDownLatch(1);
            CountDownLatch releaseFirst = new CountDownLatch(1);
            Thread first = new Thread(() -> HostLocks.call(dir, "shared", () -> {
                events.add("first");
                firstEntered.countDown();
                await(releaseFirst);
                events.add("first done");
                return Boolean.TRUE;
            }));
            Thread second = new Thread(() -> {
                try {
                    HostLocks.call(dir, "shared", () -> events.add("second"));
                } catch (Throwable e) {
                    secondError.set(e);
                }
            });

            // When
            first.start();
            assertThat(firstEntered.await(30, TimeUnit.SECONDS)).isTrue();
            second.start();
            boolean secondBlocked = waitUntilBlocked(second);
            List<String> whileFirstHeld = List.copyOf(events);
            releaseFirst.countDown();
            first.join(30_000);
            second.join(30_000);

            // Then
            assertThat(secondError.get()).isNull();
            assertThat(secondBlocked).isTrue();
            assertThat(whileFirstHeld).containsExactly("first");
            assertThat(events).containsExactly("first", "first done", "second");
        }

        @Test
        @DisplayName("같은 스레드가 잡은 채로 같은 이름을 다시 잡으면 이미 쥔 잠금으로 body를 돌린다")
        void call_nestedSameThread_runsInnerBody(@TempDir Path dir) {
            // When
            String result = HostLocks.call(dir, "nested", () -> HostLocks.call(dir, "nested", () -> "inner"));

            // Then
            assertThat(result).isEqualTo("inner");
        }

        @Test
        @DisplayName("body가 예외로 끝나도 잠금이 풀려 다른 스레드가 같은 이름을 잡을 수 있다")
        void call_bodyThrows_releasesLock(@TempDir Path dir) throws Exception {
            // Given
            assertThatThrownBy(() -> HostLocks.call(dir, "failing", () -> {
                throw new IllegalStateException("실패");
            })).isInstanceOf(IllegalStateException.class);
            AtomicReference<String> result = new AtomicReference<>();

            // When
            Thread other = new Thread(() -> result.set(HostLocks.call(dir, "failing", () -> "ok")));
            other.start();
            other.join(30_000);

            // Then
            assertThat(result.get()).isEqualTo("ok");
        }
    }

    @Nested
    @DisplayName("tryCall 테스트")
    class TryCallTest {

        @Test
        @DisplayName("아무도 쥐지 않았으면 잡아 body를 돌리고 그 값을 돌려준 뒤 푼다")
        void tryCall_free_runsBody(@TempDir Path dir) {
            // When
            Optional<String> first = HostLocks.tryCall(dir, "packages", () -> "ran");
            Optional<String> second = HostLocks.tryCall(dir, "packages", () -> "again");

            // Then
            assertThat(first).contains("ran");
            assertThat(second).contains("again");
        }

        @Test
        @DisplayName("다른 스레드가 call로 쥐고 있으면 기다리지 않고 body를 돌리지 않은 채 빈 값이다")
        void tryCall_heldByOther_returnsEmptyWithoutWaiting(@TempDir Path dir) throws Exception {
            // Given
            CountDownLatch held = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            Thread holder = new Thread(() -> HostLocks.call(dir, "packages", () -> {
                held.countDown();
                await(release);
                return Boolean.TRUE;
            }));
            holder.start();
            await(held);
            List<String> ran = new CopyOnWriteArrayList<>();

            // When
            Optional<Boolean> result = HostLocks.tryCall(dir, "packages", () -> ran.add("body"));
            release.countDown();
            holder.join(30_000);

            // Then
            assertThat(result).isEmpty();
            assertThat(ran).isEmpty();
        }

        @Test
        @DisplayName("tryCall이 쥐고 있는 동안 call은 풀릴 때까지 기다린다")
        void call_whileTryCallHolds_waits(@TempDir Path dir) throws Exception {
            // Given
            CountDownLatch held = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            List<String> events = new CopyOnWriteArrayList<>();
            Thread holder = new Thread(() -> HostLocks.tryCall(dir, "packages", () -> {
                held.countDown();
                await(release);
                events.add("tryCall 끝");
                return Boolean.TRUE;
            }));
            holder.start();
            await(held);

            // When
            Thread waiter = new Thread(() -> HostLocks.call(dir, "packages", () -> events.add("call")));
            waiter.start();
            Thread.sleep(200);
            events.add("풀기 전");
            release.countDown();
            waiter.join(30_000);
            holder.join(30_000);

            // Then
            assertThat(events).containsExactly("풀기 전", "tryCall 끝", "call");
        }
    }

    @Nested
    @DisplayName("다른 프로세스가 쥔 잠금 테스트")
    class OtherProcessTest {

        @Test
        @DisplayName("tryCall은 다른 프로세스가 holdUntilExit로 쥔 잠금이면 body를 돌리지 않고 빈 값이다")
        void tryCall_heldByOtherProcess_returnsEmpty(@TempDir Path dir) throws Exception {
            // Given
            Holder holder = Holder.start(dir, "packages");
            try {
                List<String> ran = new CopyOnWriteArrayList<>();

                // When
                Optional<Boolean> result = HostLocks.tryCall(dir, "packages", () -> ran.add("body"));

                // Then
                assertThat(holder.held()).isTrue();
                assertThat(result).isEmpty();
                assertThat(ran).isEmpty();
            } finally {
                holder.stop();
            }
        }

        @Test
        @DisplayName("holdUntilExit은 다른 프로세스가 쥔 이름이면 거짓이다")
        void holdUntilExit_heldByOtherProcess_otherFails(@TempDir Path dir) throws Exception {
            // Given
            Holder first = Holder.start(dir, "run-dev");
            try {
                // When
                Holder second = Holder.start(dir, "run-dev");
                second.stop();

                // Then
                assertThat(first.held()).isTrue();
                assertThat(second.held()).isFalse();
            } finally {
                first.stop();
            }
        }
    }

    @Nested
    @DisplayName("heldElsewhere 테스트")
    class HeldElsewhereTest {

        @Test
        @DisplayName("잠금 파일이 없으면 거짓이고 파일을 만들지 않는다")
        void heldElsewhere_noLockFile_falseWithoutCreating(@TempDir Path dir) {
            // When
            boolean held = HostLocks.heldElsewhere(dir, "run-dev");

            // Then
            assertThat(held).isFalse();
            assertThat(dir.resolve("run-dev.lock")).doesNotExist();
        }

        @Test
        @DisplayName("다른 프로세스가 쥐고 있으면 참이고, 물어본 뒤에도 그 프로세스가 계속 쥐고 있다")
        void heldElsewhere_heldByOtherProcess_trueAndKeepsHolding(@TempDir Path dir) throws Exception {
            // Given
            Holder holder = Holder.start(dir, "run-dev");
            try {
                // When
                boolean first = HostLocks.heldElsewhere(dir, "run-dev");
                boolean second = HostLocks.heldElsewhere(dir, "run-dev");

                // Then
                assertThat(holder.held()).isTrue();
                assertThat(first).isTrue();
                assertThat(second).isTrue();
                assertThat(HostLocks.tryCall(dir, "run-dev", () -> Boolean.TRUE)).isEmpty();
            } finally {
                holder.stop();
            }
        }

        @Test
        @DisplayName("쥔 프로세스가 끝나 파일만 남은 잠금은 거짓이다")
        void heldElsewhere_holderExited_staleFileIsFalse(@TempDir Path dir) throws Exception {
            // Given
            Holder holder = Holder.start(dir, "run-dev");
            holder.stop();

            // When
            boolean held = HostLocks.heldElsewhere(dir, "run-dev");

            // Then
            assertThat(holder.held()).isTrue();
            assertThat(dir.resolve("run-dev.lock")).exists();
            assertThat(held).isFalse();
        }

        @Test
        @DisplayName("쥐지 않은 잠금을 물어본 뒤에는 잠금이 남지 않아 다른 프로세스가 잡을 수 있다")
        void heldElsewhere_free_releasesAfterProbe(@TempDir Path dir) throws Exception {
            // Given
            Holder previous = Holder.start(dir, "run-dev");
            previous.stop();
            assertThat(HostLocks.heldElsewhere(dir, "run-dev")).isFalse();

            // When
            Holder next = Holder.start(dir, "run-dev");
            next.stop();

            // Then
            assertThat(next.held()).isTrue();
        }

        @Test
        @DisplayName("이 프로세스가 holdUntilExit로 쥔 잠금은 거짓이다")
        void heldElsewhere_heldBySelf_false(@TempDir Path dir) throws Exception {
            // Given, When: 쥔 프로세스가 스스로 묻는다(이 JVM이 쥐면 프로세스가 끝날 때까지 풀리지 않아 다른 JVM에서 본다)
            Holder holder = Holder.start(dir, "run-dev");
            holder.stop();

            // Then
            assertThat(holder.held()).isTrue();
            assertThat(holder.selfSeesElsewhere()).isFalse();
        }
    }

    /** 다른 JVM({@link Helper} hold-lock)이 holdUntilExit로 쥔 잠금. 표준 입력을 닫으면 끝난다. */
    private record Holder(Process process, boolean held, boolean selfSeesElsewhere) {

        static Holder start(Path dir, String name) throws IOException {
            Process process = new ProcessBuilder(Helper.command("hold-lock", dir.toString(), name))
                    .redirectError(ProcessBuilder.Redirect.INHERIT)
                    .start();
            BufferedReader out = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
            String first = out.readLine();
            String second = out.readLine();
            assertThat(first).isIn("held", "busy");
            assertThat(second).isIn("self true", "self false");
            return new Holder(process, "held".equals(first), "self true".equals(second));
        }

        /** 표준 입력을 닫아 끝내고 끝날 때까지 기다린다. */
        void stop() throws IOException, InterruptedException {
            process.getOutputStream()
                    .close();
            if (!process.waitFor(30, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                        .waitFor();
                throw new IllegalStateException("잠금을 쥔 프로세스가 끝나지 않았습니다");
            }
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(30, TimeUnit.SECONDS)) {
                throw new IllegalStateException("기다림이 끝나지 않았습니다");
            }
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            throw new IllegalStateException(e);
        }
    }

    /** 스레드가 잠금을 기다리며 멈출 때까지(30초까지) 본다. 끝나 버렸으면 거짓. */
    private static boolean waitUntilBlocked(Thread thread) throws InterruptedException {
        Instant deadline = Instant.now()
                .plus(Duration.ofSeconds(30));
        while (Instant.now()
                .isBefore(deadline)) {
            Thread.State state = thread.getState();
            if (state == Thread.State.WAITING || state == Thread.State.BLOCKED) {
                return true;
            }
            if (state == Thread.State.TERMINATED) {
                return false;
            }
            Thread.onSpinWait();
            Thread.sleep(10);
        }
        return false;
    }
}
