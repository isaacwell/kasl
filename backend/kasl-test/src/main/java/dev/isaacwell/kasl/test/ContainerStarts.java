package dev.isaacwell.kasl.test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;

/**
 * 테스트 컨테이너를 PC 전체에서 하나씩 띄운다.
 *
 * <p>
 * 루트 없는 Podman은 컨테이너의 빈 호스트 포트를 고른 뒤 실제로 열기 전까지 그 포트를 잡아 두지 않는다. 그래서 여러 테스트 JVM(모듈의 테스트를 동시에 돌리는 Gradle의
 * {@code --parallel}, 한 모듈을 여러 JVM으로 나누는 {@code maxParallelForks})이 동시에 컨테이너를 띄우면 둘이 같은 포트를 받아 한쪽이 {@code rootlessport
 * listen tcp …: bind: address already in use}로 실패한다(실행마다 달라진다). 그래서 띄우는 동안만 파일 잠금으로 차례를 지킨다. 포트는 고정하지 않고 Podman이 고른다.
 *
 * <p>
 * Testcontainers의 정리 컨테이너(Ryuk)도 JVM의 첫 컨테이너를 띄울 때 함께 뜨며 포트를 받으므로 같은 잠금 안에서 먼저 띄운다. 잠금 파일은
 * {@code ~/.cache/kasl-dev/locks/testcontainers-start.lock}이다(kasl-dev의 PC 전체 잠금과 같은 폴더). 그 폴더를 만들 수 없으면 잠금 없이 띄운다.
 *
 * <p>
 * 컨테이너 엔진의 API가 응답 없이 연결을 닫으면({@code NoHttpResponseException: localhost:2375 failed to respond}) 반쯤 만든 컨테이너를 정리하고 잠깐 쉰
 * 뒤 몇 번 다시 띄운다. podman machine의 소켓 전달이 순간 끊기거나 재사용한 keep-alive 연결이 이미 닫혔을 때 생긴다.
 *
 * <p>
 * Testcontainers의 {@code withStartupAttempts}는 쓰지 않는다: 그것은 대기 시간 초과·헬스체크 실패 등 모든 실패를 다시 해 테스트의 불안정함을 가린다. docker-java의
 * HTTP 클라이언트에는 재시도 설정이 드러나 있지 않고, 컨테이너 생성(POST)은 같은 요청을 다시 보내면 반쯤 만든 컨테이너가 남을 수 있어 연결 층에서 다시 보내는 것도 맞지 않다.
 */
public final class ContainerStarts {

    private static final Path LOCK_FILE = Path.of(System.getProperty("user.home"), ".cache", "kasl-dev", "locks",
            "testcontainers-start.lock");

    /** 같은 JVM의 스레드끼리는 파일 잠금이 겹침 예외를 내므로 먼저 이것으로 줄을 세운다. */
    private static final Object JVM_LOCK = new Object();

    /** 연결 수준 오류일 때 시작을 시도하는 최대 횟수(처음 한 번 포함). */
    private static final int MAX_ATTEMPTS = 3;

    /** 다시 하기 전에 쉬는 시간. 시도마다 이만큼 늘린다. */
    private static final Duration RETRY_PAUSE = Duration.ofSeconds(1);

    /** 엔진이 응답 없이 연결을 닫았을 때 Apache HttpCore 5가 내는 예외의 단순 이름. */
    private static final Set<String> CONNECTION_DROPS = Set.of("NoHttpResponseException", "ConnectionClosedException");

    private ContainerStarts() {
    }

    /**
     * 다른 테스트 JVM이 컨테이너를 띄우는 동안 기다렸다가 띄운다.
     *
     * @param container
     *            띄울 컨테이너
     */
    public static void start(GenericContainer<?> container) {
        synchronized (JVM_LOCK) {
            FileChannel channel = openLockFile();
            if (channel == null) {
                startWithReaper(container);
                return;
            }
            try (channel) {
                FileLock lock = channel.lock();
                try {
                    startWithReaper(container);
                } finally {
                    lock.release();
                }
            } catch (IOException e) {
                throw new UncheckedIOException("컨테이너 시작 잠금을 쓸 수 없습니다: " + LOCK_FILE, e);
            }
        }
    }

    private static void startWithReaper(GenericContainer<?> container) {
        for (int attempt = 1;; attempt++) {
            try {
                // Ryuk을 먼저 띄운다(이미 떠 있으면 아무것도 하지 않는다)
                DockerClientFactory.instance()
                        .client();
                // 앞 컨테이너를 띄운 뒤 엔진 API를 오래 쓰지 않았으면 풀의 연결이 닫혀 있다(EngineConnection)
                EngineConnection.dropClosedIdle();
                container.start();
                return;
            } catch (RuntimeException e) {
                if (attempt >= MAX_ATTEMPTS || !isConnectionDrop(e)) {
                    throw e;
                }
                Throwable drop = connectionDrop(e);
                System.err.println("[kasl-test] 컨테이너 엔진이 응답 없이 연결을 닫아 다시 시작합니다(시도 " + attempt + "/"
                        + MAX_ATTEMPTS + " 실패): " + container.getDockerImageName() + ": " + drop);
                stopQuietly(container);
                pause(RETRY_PAUSE.multipliedBy(attempt));
            }
        }
    }

    /**
     * 시작 실패의 원인 사슬에 연결 수준 오류(컨테이너 엔진이 HTTP 응답 없이 연결을 닫음)가 있는지 본다.
     *
     * <p>
     * docker-java의 HTTP 클라이언트는 전송 방식에 따라 다른 패키지로 셰이딩되어 들어온다(지금은
     * {@code com.github.dockerjava.zerodep.shaded.org.apache.hc.core5.http}). 패키지는 셰이딩 위치가 바뀌면 달라지므로 클래스의 단순 이름으로 판별한다.
     * 대기 시간 초과, 이미지 없음, 헬스체크 실패 등은 여기에 걸리지 않아 다시 하지 않는다(불안정함을 가리지 않는다).
     *
     * @param failure
     *            시작 실패
     * @return 연결 수준 오류가 원인 사슬에 있으면 {@code true}
     */
    static boolean isConnectionDrop(Throwable failure) {
        return connectionDrop(failure) != null;
    }

    private static @Nullable Throwable connectionDrop(Throwable failure) {
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable cause = failure; cause != null && seen.add(cause); cause = cause.getCause()) {
            if (CONNECTION_DROPS.contains(cause.getClass()
                    .getSimpleName())) {
                return cause;
            }
        }
        return null;
    }

    private static void stopQuietly(GenericContainer<?> container) {
        // 반쯤 만들어진 이 컨테이너만 지운다. 만든 컨테이너의 id를 받지 못했으면 아무것도 하지 않고, 그 컨테이너는 Ryuk이 세션 라벨로 지운다.
        try {
            container.stop();
        } catch (RuntimeException e) {
            System.err.println("[kasl-test] 실패한 컨테이너를 정리하지 못했습니다: " + e);
        }
    }

    private static void pause(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            throw new IllegalStateException("컨테이너 시작을 다시 하기 전에 중단되었습니다", e);
        }
    }

    private static @Nullable FileChannel openLockFile() {
        try {
            Files.createDirectories(LOCK_FILE.getParent());
            return FileChannel.open(LOCK_FILE, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        } catch (IOException e) {
            return null;
        }
    }
}
