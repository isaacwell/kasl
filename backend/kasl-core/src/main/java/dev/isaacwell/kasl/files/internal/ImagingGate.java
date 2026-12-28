package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.ImageProcessingException;
import dev.isaacwell.kasl.files.ImageProcessingException.Reason;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * imaging 호출을 <b>한 번에 한 건</b>으로 줄 세운다 ({@code docs/environment/roles/imaging.md}).
 *
 * <p>
 * imgproxy의 작업자 수를 1로 두어도 큰 원본 두 건이 겹치면 메모리 초과로 종료된다. 그래서 앱이 호출을 직렬화한다. 두 단계로 한다.
 *
 * <ul>
 * <li>이 JVM 안: 공정한 세마포어 하나. 먼저 기다린 요청이 먼저 들어간다.
 * <li>앱 인스턴스 사이: imaging 컨테이너는 사이트에 하나이고 blue-green 전환 중에는 앱이 둘이므로, PostgreSQL의 세션 단위 권고 잠금으로 인스턴스끼리도 줄을 세운다. 세마포어를 먼저
 * 얻은 뒤에 잠그므로 인스턴스 하나가 이 일로 쥐는 DB 연결은 하나뿐이다. 연결이 끊기면 잠금도 풀린다.
 * </ul>
 *
 * <p>
 * 기다리는 시간에 한도가 있다. 넘으면 그 요청은 "바쁨"으로 끝난다(쌓인 요청이 스레드를 계속 쥐지 않게).
 */
public final class ImagingGate {

    /** 권고 잠금의 키. ASCII로 "kasl"과 "img"를 이은 고정 값이다. */
    static final long ADVISORY_LOCK_KEY = 0x6B61736C_696D6700L;

    private static final long POLL_MILLIS = 50;

    private static final Logger log = LoggerFactory.getLogger(ImagingGate.class);

    private final Semaphore local = new Semaphore(1, true);

    private final @Nullable DataSource dataSource;

    private final Duration waitTimeout;

    /**
     * @param dataSource
     *            인스턴스 사이의 잠금에 쓸 DB. {@code null}이면 이 JVM 안에서만 줄을 세운다
     * @param waitTimeout
     *            차례를 기다리는 한도
     */
    public ImagingGate(@Nullable DataSource dataSource, Duration waitTimeout) {
        this.dataSource = dataSource;
        this.waitTimeout = waitTimeout;
    }

    /**
     * 차례를 얻어 작업을 실행한다. 작업이 끝나면(예외로 끝나도) 다음 차례에 넘긴다.
     *
     * @throws ImageProcessingException
     *             한도 안에 차례가 오지 않았을 때({@link Reason#BUSY})
     */
    public <T> T run(Supplier<T> work) {
        long deadline = System.nanoTime() + waitTimeout.toNanos();
        boolean acquired;
        try {
            acquired = local.tryAcquire(waitTimeout.toNanos(), TimeUnit.NANOSECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            throw new ImageProcessingException(Reason.BUSY, "imaging 처리 차례를 기다리는 중에 중단됐습니다");
        }
        if (!acquired) {
            throw new ImageProcessingException(Reason.BUSY, "imaging 처리 차례가 대기 시간 한도 안에 오지 않았습니다");
        }
        try {
            if (dataSource == null) {
                return work.get();
            }
            return runWithDatabaseLock(dataSource, deadline, work);
        } finally {
            local.release();
        }
    }

    private <T> T runWithDatabaseLock(DataSource source, long deadline, Supplier<T> work) {
        Connection connection;
        try {
            connection = source.getConnection();
        } catch (SQLException e) {
            throw new ImageProcessingException(Reason.BUSY, "imaging 잠금에 쓸 DB 연결을 얻지 못했습니다");
        }
        try {
            lock(connection, deadline);
            try {
                return work.get();
            } finally {
                unlock(connection);
            }
        } finally {
            try {
                connection.close();
            } catch (SQLException e) {
                log.warn("imaging 잠금의 DB 연결을 닫지 못했습니다: {}", e.getClass()
                        .getSimpleName());
            }
        }
    }

    private static void lock(Connection connection, long deadline) {
        try (PreparedStatement statement = connection.prepareStatement("SELECT pg_try_advisory_lock(?)")) {
            statement.setLong(1, ADVISORY_LOCK_KEY);
            while (true) {
                try (ResultSet result = statement.executeQuery()) {
                    if (result.next() && result.getBoolean(1)) {
                        return;
                    }
                }
                if (System.nanoTime() >= deadline) {
                    throw new ImageProcessingException(Reason.BUSY, "다른 인스턴스의 imaging 처리가 한도 안에 끝나지 않았습니다");
                }
                Thread.sleep(POLL_MILLIS);
            }
        } catch (SQLException e) {
            throw new ImageProcessingException(Reason.BUSY, "imaging 잠금을 얻지 못했습니다");
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            throw new ImageProcessingException(Reason.BUSY, "imaging 처리 차례를 기다리는 중에 중단됐습니다");
        }
    }

    private static void unlock(Connection connection) {
        try (PreparedStatement statement = connection.prepareStatement("SELECT pg_advisory_unlock(?)")) {
            statement.setLong(1, ADVISORY_LOCK_KEY);
            statement.execute();
        } catch (SQLException e) {
            // 연결이 끊겼다면 세션이 끝나며 잠금도 풀린다.
            log.warn("imaging 잠금을 풀지 못했습니다(연결이 닫히면 풀립니다): {}", e.getClass()
                    .getSimpleName());
        }
    }
}
