package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * 이 PC의 kasl-dev 프로세스가 함께 보는 잠금(작업 트리와 상관없이 같은 사용자면 같다). 이름으로 나눌 수 없는 PC 전체의 자원(고정 서브넷의 Podman 네트워크, 고른 뒤 아직 열지 않은 포트)을
 * 동시에 도는 검사가 함께 쓰지 않게 한다.
 *
 * <p>
 * 폴더는 {@code ~/.cache/kasl-dev/locks}다. {@code TMPDIR}·{@code XDG_RUNTIME_DIR}은 쓰지 않는다: 띄운 곳(셸, Gradle 등)에 따라 달라 같은 PC의
 * 프로세스가 서로 다른 잠금을 볼 수 있다. 잠금은 OS의 파일 잠금이라 프로세스가 죽으면 저절로 풀린다(남은 잠금을 치울 일이 없다).
 */
public final class HostLocks {

    /** 이 JVM이 프로세스가 끝날 때까지 쥔 잠금 파일. 같은 파일을 다시 열고 닫으면 OS가 이 JVM의 잠금을 모두 풀 수 있어 다시 열지 않는다. */
    private static final Set<Path> HELD = new HashSet<>();

    /**
     * {@link #call}의 잠금 파일마다 이 JVM 안의 잠금. 파일 잠금은 프로세스끼리만 막고, 같은 JVM의 두 스레드가 같은 파일을 잡으면 기다리지 않고
     * {@code OverlappingFileLockException}이 난다(실제 서버 E2E가 스택마다 스레드로 브라우저 컨테이너를 띄울 때). 그래서 스레드끼리는 이것으로 먼저 줄을 세운다.
     */
    private static final ConcurrentMap<Path, ReentrantLock> LOCAL = new ConcurrentHashMap<>();

    private HostLocks() {
    }

    /** 잠금 폴더. */
    public static Path dir() {
        return Path.of(System.getProperty("user.home"), ".cache", "kasl-dev", "locks");
    }

    /**
     * 이름의 잠금을 잡고 {@code body}를 돌린 뒤 푼다. 다른 프로세스나 이 JVM의 다른 스레드가 잡고 있으면 풀릴 때까지 기다린다. 같은 스레드가 {@code body} 안에서 같은 이름을 다시
     * 잡으면 이미 쥔 잠금을 그대로 쓴다.
     */
    public static <T> T call(String name, Supplier<T> body) {
        return call(dir(), name, body);
    }

    /** {@link #call(String, Supplier)}에서 돌려받을 값이 없을 때. */
    public static void run(String name, Runnable body) {
        call(name, () -> {
            body.run();
            return Boolean.TRUE;
        });
    }

    /** {@link #call(String, Supplier)}의 잠금 폴더를 바꿔 끼운다(테스트용). */
    static <T> T call(Path lockDir, String name, Supplier<T> body) {
        Path file = lockDir.resolve(name + ".lock")
                .toAbsolutePath()
                .normalize();
        ReentrantLock local = LOCAL.computeIfAbsent(file, key -> new ReentrantLock());
        local.lock();
        try {
            if (local.getHoldCount() > 1) {
                // 같은 스레드가 이미 파일 잠금까지 쥐고 있다
                return body.get();
            }
            AutoCloseable lock = FileOps.lock(file);
            try (lock) {
                return body.get();
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                // 잠금을 푸는 데 실패한 경우뿐이다
                throw new IllegalStateException(e);
            }
        } finally {
            local.unlock();
        }
    }

    /**
     * 이름의 잠금을 기다리지 않고 잡아 {@code body}를 돌린 뒤 푼다. 다른 프로세스나 이 JVM의 다른 스레드가 쥐고 있으면 {@code body}를 돌리지 않고 빈 값이다(기다리는 쪽은
     * {@link #call}). 같은 스레드가 이미 쥐고 있으면 그대로 쓴다.
     */
    public static <T> Optional<T> tryCall(String name, Supplier<T> body) {
        return tryCall(dir(), name, body);
    }

    /** {@link #tryCall(String, Supplier)}의 잠금 폴더를 바꿔 끼운다(테스트용). */
    static <T> Optional<T> tryCall(Path lockDir, String name, Supplier<T> body) {
        Path file = lockDir.resolve(name + ".lock")
                .toAbsolutePath()
                .normalize();
        ReentrantLock local = LOCAL.computeIfAbsent(file, key -> new ReentrantLock());
        if (!local.tryLock()) {
            return Optional.empty();
        }
        try {
            if (local.getHoldCount() > 1) {
                return Optional.of(body.get());
            }
            Files.createDirectories(lockDir);
            try (FileChannel channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
                FileLock lock = channel.tryLock();
                if (lock == null) {
                    return Optional.empty();
                }
                try {
                    return Optional.of(body.get());
                } finally {
                    lock.release();
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            local.unlock();
        }
    }

    /** {@link #holdUntilExit(Path, String)}를 이 PC의 잠금 폴더에서. */
    public static boolean holdUntilExit(String name) {
        return holdUntilExit(dir(), name);
    }

    /**
     * 이름의 잠금을 기다리지 않고 잡아 프로세스가 끝날 때까지 쥔다(풀지 않는다). 잡았으면 참, 다른 프로세스나 이 프로세스가 이미 쥐고 있으면 거짓.
     */
    static synchronized boolean holdUntilExit(Path lockDir, String name) {
        Path file = lockDir.resolve(name + ".lock")
                .toAbsolutePath()
                .normalize();
        if (HELD.contains(file)) {
            return false;
        }
        try {
            Files.createDirectories(lockDir);
            FileChannel channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            FileLock lock = channel.tryLock();
            if (lock == null) {
                // 이 JVM은 이 파일의 잠금을 쥐고 있지 않으므로 닫아도 다른 잠금이 풀리지 않는다
                channel.close();
                return false;
            }
            // 채널을 닫지 않는다: 프로세스가 끝나면 OS가 푼다
            HELD.add(file);
            return true;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** {@link #heldElsewhere(Path, String)}를 이 PC의 잠금 폴더에서. */
    public static boolean heldElsewhere(String name) {
        return heldElsewhere(dir(), name);
    }

    /**
     * 다른 프로세스가 그 이름의 잠금을 쥐고 있는가. 잡아 보고 바로 푼다(쥐지 않는다). 이 프로세스가 {@link #holdUntilExit}로 쥔 것이면 거짓이다. 잠깐 잡는 사이에 다른 프로세스가
     * 잡으려 하면 그쪽이 실패할 수 있으므로 알림({@code status})에만 쓴다.
     */
    static synchronized boolean heldElsewhere(Path lockDir, String name) {
        Path file = lockDir.resolve(name + ".lock")
                .toAbsolutePath()
                .normalize();
        if (HELD.contains(file) || !Files.exists(file)) {
            return false;
        }
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.WRITE)) {
            FileLock lock = channel.tryLock();
            if (lock == null) {
                return true;
            }
            lock.release();
            return false;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
