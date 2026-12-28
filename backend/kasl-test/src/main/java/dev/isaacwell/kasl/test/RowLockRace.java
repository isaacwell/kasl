package dev.isaacwell.kasl.test;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.LockSupport;
import javax.sql.DataSource;

/**
 * "고르고 나서 지우는" 작업의 경합을 <b>정해진 순서로</b> 다시 만드는 도우미.
 *
 * <p>
 * 예약 작업이 대상의 목록을 읽은 뒤, 지우기 전에 다른 요청이 그 행을 바꾸는 순서를 만든다. 시간에 기대지 않는다:
 *
 * <ol>
 * <li>다른 요청의 변경({@code changeSql})을 따로 연 트랜잭션에서 실행하고 <b>커밋하지 않은 채</b> 둔다. 그 행은 잠겨 있고, 작업은 아직 옛 값을 본다.
 * <li>작업을 다른 스레드에서 시작한다. 작업은 옛 값으로 대상을 고르고, 그 행을 건드리는 문장에서 잠금을 기다린다.
 * <li>DB가 "잠금을 기다리는 연결이 있다"고 답할 때까지 기다린 뒤 변경을 커밋한다. 작업이 이어서 돈다.
 * </ol>
 *
 * <p>
 * 조건을 다시 보지 않는 작업은 이 순서에서 바뀐 행을 지운다. 작업이 그 행에서 기다리지 않고 끝나면 테스트가 보려던 순서가 아니므로 실패로 알린다.
 */
public final class RowLockRace {

    private static final Duration LIMIT = Duration.ofSeconds(30);

    private static final String WAITING_SQL = """
            SELECT count(*) FROM pg_stat_activity
             WHERE datname = current_database() AND wait_event_type = 'Lock'
            """;

    private RowLockRace() {
    }

    /**
     * 변경을 커밋하지 않은 채 작업을 시작하고, 작업이 그 행의 잠금을 기다리기 시작하면 변경을 커밋한다.
     *
     * @param superuser
     *            변경을 실행하고 잠금 대기를 확인할 연결의 출처({@code KaslTestDatabase.superuserDataSource()})
     * @param changeSql
     *            다른 요청이 한 변경(그 행을 잠그는 UPDATE나 DELETE 한 문장)
     * @param job
     *            테스트할 작업
     * @return 작업이 돌려준 값
     */
    public static <T> T commitWhileBlocked(DataSource superuser, String changeSql, Callable<T> job) {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try (Connection change = superuser.getConnection(); Connection watcher = superuser.getConnection()) {
            change.setAutoCommit(false);
            try (Statement statement = change.createStatement()) {
                // nosemgrep: kasl-sql-string-concat -- 테스트 도우미다: 테스트가 만든 변경 SQL을 그대로 실행하는 것이 할 일이고 운영 코드는 부르지 않는다
                if (statement.executeUpdate(changeSql) == 0) {
                    throw new AssertionError("변경(changeSql)이 아무 행도 바꾸지 않았습니다. 대상 행이 있는지 확인하세요: " + changeSql);
                }
            }
            CountDownLatch started = new CountDownLatch(1);
            Future<T> running = executor.submit(() -> {
                started.countDown();
                return job.call();
            });
            if (!started.await(LIMIT.toSeconds(), TimeUnit.SECONDS)) {
                throw new AssertionError("작업이 제한 시간 안에 시작하지 않았습니다");
            }
            awaitBlocked(watcher, running);
            change.commit();
            return running.get(LIMIT.toSeconds(), TimeUnit.SECONDS);
        } catch (SQLException | TimeoutException e) {
            throw new AssertionError("경합을 만들지 못했습니다. 원인 예외(SQL 오류나 시간 초과)를 확인하세요", e);
        } catch (ExecutionException e) {
            throw new AssertionError("경합 중에 작업이 예외로 끝났습니다. 원인 예외를 확인하세요", e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            throw new AssertionError("작업을 기다리는 중에 중단됐습니다", e);
        } finally {
            executor.shutdownNow();
        }
    }

    private static void awaitBlocked(Connection watcher, Future<?> running) throws SQLException {
        long deadline = System.nanoTime() + LIMIT.toNanos();
        while (!isAnyoneWaiting(watcher)) {
            if (running.isDone()) {
                throw new AssertionError(
                        "작업이 변경 중인 행의 잠금을 기다리지 않고 끝나 테스트하려던 순서가 만들어지지 않았습니다. 작업이 그 행을 잠그거나 고치는지 확인하세요");
            }
            if (System.nanoTime() > deadline) {
                throw new AssertionError("작업이 제한 시간 안에 잠금을 기다리는 상태가 되지 않았습니다. 작업이 변경 중인 행을 잠그거나 고치는지 확인하세요");
            }
            LockSupport.parkNanos(Duration.ofMillis(20)
                    .toNanos());
        }
    }

    private static boolean isAnyoneWaiting(Connection watcher) throws SQLException {
        try (Statement statement = watcher.createStatement(); ResultSet result = statement.executeQuery(WAITING_SQL)) {
            result.next();
            return result.getLong(1) > 0;
        }
    }
}
