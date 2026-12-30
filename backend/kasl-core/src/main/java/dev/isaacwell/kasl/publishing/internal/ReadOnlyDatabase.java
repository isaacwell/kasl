package dev.isaacwell.kasl.publishing.internal;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * 지금 스레드가 <b>DB에 쓰지 않기로 한 처리</b>를 하는 중인지. 받은 값을 저장하지 않는다고 선언한 비회원 쓰기 API({@code @PublicWrite}의 {@code NOT_STORED})의
 * 처리기를 감싼다. 이 동안 꺼낸 연결에서는 PostgreSQL이 쓰기를 거절한다(SQLSTATE {@value #SQL_STATE}).
 *
 * <p>
 * Spring의 읽기 전용 트랜잭션으로 감싸지 않는 이유는 셋이다. 안에서 새 트랜잭션({@code REQUIRES_NEW})이나 {@code @Async}로 쓰면 그대로 저장된다. JPA는 읽기 전용이면 변경을
 * DB로 보내지 않아 오류 없이 조용히 사라진다. DB를 쓰지 않는 처리도 끝날 때까지 연결 하나를 잡고 있는다. 연결을 꺼내는 곳({@link MembersOnlyDataSource})에서 막으면 어떤
 * 트랜잭션이든 같은 스레드와 이어진 작업 ({@link #propagate})에서 꺼낸 연결이 모두 걸리고, DB를 쓰지 않으면 아무 비용이 없다.
 */
public final class ReadOnlyDatabase {

    /** 읽기 전용이라 거절했다는 PostgreSQL의 상태 코드({@code read_only_sql_transaction}). */
    public static final String SQL_STATE = "25006";

    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    private ReadOnlyDatabase() {
    }

    /**
     * 범위를 한 겹 연다. 연 쪽이 {@code finally}에서 닫는다.
     */
    public static void enter() {
        DEPTH.get()[0]++;
    }

    /**
     * 연 범위를 한 겹 닫는다.
     */
    public static void exit() {
        int[] depth = DEPTH.get();
        depth[0]--;
        if (depth[0] <= 0) {
            DEPTH.remove();
        }
    }

    /**
     * 지금 스레드가 범위 안에 있는지.
     */
    public static boolean active() {
        return DEPTH.get()[0] > 0;
    }

    /**
     * 다른 스레드로 넘길 일에 지금의 범위를 잇는다(Spring의 {@code TaskDecorator}).
     */
    public static Runnable propagate(Runnable task) {
        if (!active()) {
            return task;
        }
        return () -> {
            enter();
            try {
                task.run();
            } finally {
                exit();
            }
        };
    }

    /** 연결에서 시작하는 모든 트랜잭션(자동 커밋의 문장 하나도 트랜잭션이다)을 읽기 전용으로 바꾼다. */
    static void restrict(Connection connection) throws SQLException {
        outsideTransaction(connection, "SET default_transaction_read_only = on");
    }

    /** 연결을 풀에 돌려주기 전에 되돌린다. */
    static void release(Connection connection) throws SQLException {
        if (!connection.getAutoCommit()) {
            // 끝내지 않은 트랜잭션에서 되돌리면 그 트랜잭션과 함께 취소된다
            connection.rollback();
        }
        outsideTransaction(connection, "RESET default_transaction_read_only");
    }

    /** 세션 설정은 트랜잭션 안에서 바꾸면 롤백과 함께 되돌아가고 이미 시작한 그 트랜잭션에는 듣지 않으므로, 자동 커밋으로 실행한다. */
    private static void outsideTransaction(Connection connection, String sql) throws SQLException {
        boolean autoCommit = connection.getAutoCommit();
        if (!autoCommit) {
            connection.setAutoCommit(true);
        }
        try (Statement statement = connection.createStatement()) {
            // nosemgrep: kasl-sql-string-concat -- 이 클래스의 상수 문장 둘만 넘긴다
            statement.execute(sql);
        }
        if (!autoCommit) {
            connection.setAutoCommit(false);
        }
    }
}
