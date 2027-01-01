package dev.isaacwell.kasl.publishing.internal;

import com.zaxxer.hikari.HikariDataSource;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.datasource.ConnectionProxy;
import org.springframework.jdbc.datasource.DelegatingDataSource;

/**
 * 회원만 보는 글의 테이블을 공개 노출 범위에서 읽지 못하게 JDBC 층에서 막는 데이터 소스. 앱의 {@link DataSource} 빈을 감싼다
 * ({@link MembersOnlyDataSourcePostProcessor}).
 *
 * <p>
 * SQL이 DB로 가는 길목을 본다: 연결의 {@code prepareStatement}·{@code prepareCall}과, {@code createStatement}로 만든 문장의
 * {@code execute*}· {@code addBatch}. JPA(엔티티 조회, JPQL, 네이티브 SQL), {@code JdbcClient}, {@code JdbcTemplate}이 모두 이 길을
 * 지난다. 공개 노출 범위 밖이면 SQL을 보지 않고 그대로 넘긴다({@link MembersOnlyTables#check}). 준비한 문장({@code PreparedStatement})의 SQL은 준비할 때
 * 이미 봤다(PostgreSQL 드라이버는 준비한 문장에 다른 SQL을 받지 않는다).
 *
 * <p>
 * 받은 값을 저장하지 않는다고 선언한 처리({@link ReadOnlyDatabase}) 안에서 꺼낸 연결은 읽기 전용으로 바꿔 주고, 풀에 돌려줄 때 되돌린다. 되돌리지 못한 연결은 풀에서 버린다.
 *
 * <p>
 * {@code unwrap}은 감싼 데이터 소스(Hikari)와 연결로 넘긴다: Spring Boot의 연결 풀 지표·상태 확인은 {@code DataSourceUnwrapper}로 Hikari를 찾는다.
 */
public final class MembersOnlyDataSource extends DelegatingDataSource {

    private static final Logger log = LoggerFactory.getLogger(MembersOnlyDataSource.class);

    private static final Set<String> STATEMENT_SQL_METHODS = Set.of("execute", "executeQuery", "executeUpdate",
            "executeLargeUpdate", "addBatch");

    private final ObjectProvider<MembersOnlyTables> tables;

    private final Consumer<String> checker = this::check;

    /**
     * @param target
     *            감쌀 데이터 소스
     * @param tables
     *            막을 테이블. 공개 노출 범위 안에서 처음 SQL을 볼 때 꺼낸다(없으면 막을 것이 없다)
     */
    public MembersOnlyDataSource(DataSource target, ObjectProvider<MembersOnlyTables> tables) {
        super(target);
        this.tables = tables;
    }

    private void check(String sql) {
        if (!PublicExposure.active()) {
            return;
        }
        MembersOnlyTables current = tables.getIfAvailable();
        if (current != null) {
            current.check(sql);
        }
    }

    @Override
    public Connection getConnection() throws SQLException {
        return open(obtainTargetDataSource().getConnection());
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return open(obtainTargetDataSource().getConnection(username, password));
    }

    private Connection open(Connection target) throws SQLException {
        if (!ReadOnlyDatabase.active()) {
            return wrap(target, null);
        }
        try {
            ReadOnlyDatabase.restrict(target);
        } catch (SQLException | RuntimeException e) {
            discard(target);
            throw e;
        }
        return wrap(target, this::closeRestricted);
    }

    private void closeRestricted(Connection target) throws SQLException {
        if (!target.isClosed()) {
            try {
                ReadOnlyDatabase.release(target);
            } catch (SQLException | RuntimeException e) {
                log.warn("읽기 전용으로 쓴 DB 연결을 되돌리지 못해 버립니다", e);
                discard(target);
                return;
            }
        }
        target.close();
    }

    /** 설정이 어떤 상태인지 모르는 연결을 다음 요청이 받지 않게 한다. */
    private void discard(Connection target) throws SQLException {
        DataSource pool = obtainTargetDataSource();
        if (pool.isWrapperFor(HikariDataSource.class)) {
            pool.unwrap(HikariDataSource.class)
                    .evictConnection(target);
        } else {
            target.abort(Runnable::run);
        }
        target.close();
    }

    private Connection wrap(Connection target, @Nullable Closer closer) {
        return (Connection) Proxy.newProxyInstance(MembersOnlyDataSource.class.getClassLoader(),
                new Class<?>[]{ConnectionProxy.class}, new ConnectionHandler(target, checker, closer));
    }

    private static @Nullable Object invoke(Object target, Method method, Object @Nullable [] args)
            throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getTargetException();
        }
    }

    /** 프록시끼리는 같은 객체일 때만 같다(감싼 연결의 {@code equals}에 프록시를 넘기면 늘 거짓이므로). */
    @SuppressWarnings("ReferenceEquality")
    private static boolean sameProxy(Object proxy, Object @Nullable [] args) {
        return args != null && args.length == 1 && proxy == args[0];
    }

    private static void checkFirstSql(Consumer<String> checker, Object @Nullable [] args) {
        if (args != null && args.length > 0 && args[0] instanceof String sql) {
            checker.accept(sql);
        }
    }

    @FunctionalInterface
    private interface Closer {

        void close(Connection target) throws SQLException;
    }

    private static final class ConnectionHandler implements InvocationHandler {

        private final Connection target;

        private final Consumer<String> checker;

        /** 돌려줄 때 되돌릴 것이 있으면 그 처리. 없으면 그대로 닫는다. */
        private final @Nullable Closer closer;

        ConnectionHandler(Connection target, Consumer<String> checker, @Nullable Closer closer) {
            this.target = target;
            this.checker = checker;
            this.closer = closer;
        }

        @Override
        public @Nullable Object invoke(Object proxy, Method method, Object @Nullable [] args) throws Throwable {
            return switch (method.getName()) {
                case "equals" -> sameProxy(proxy, args);
                case "hashCode" -> System.identityHashCode(proxy);
                case "getTargetConnection" -> target;
                case "prepareStatement", "prepareCall" -> {
                    checkFirstSql(checker, args);
                    yield MembersOnlyDataSource.invoke(target, method, args);
                }
                case "close" -> {
                    if (closer == null) {
                        target.close();
                    } else {
                        closer.close(target);
                    }
                    yield null;
                }
                case "createStatement" -> statement((Connection) proxy, method, args);
                default -> MembersOnlyDataSource.invoke(target, method, args);
            };
        }

        private Object statement(Connection proxy, Method method, Object @Nullable [] args) throws Throwable {
            Statement statement = (Statement) Objects.requireNonNull(MembersOnlyDataSource.invoke(target, method,
                    args));
            return Proxy.newProxyInstance(MembersOnlyDataSource.class.getClassLoader(),
                    new Class<?>[]{Statement.class}, new StatementHandler(statement, proxy, checker));
        }
    }

    private static final class StatementHandler implements InvocationHandler {

        private final Statement target;

        private final Connection connection;

        private final Consumer<String> checker;

        StatementHandler(Statement target, Connection connection, Consumer<String> checker) {
            this.target = target;
            this.connection = connection;
            this.checker = checker;
        }

        @Override
        public @Nullable Object invoke(Object proxy, Method method, Object @Nullable [] args) throws Throwable {
            String name = method.getName();
            return switch (name) {
                case "equals" -> sameProxy(proxy, args);
                case "hashCode" -> System.identityHashCode(proxy);
                case "getConnection" -> connection;
                default -> {
                    if (STATEMENT_SQL_METHODS.contains(name)) {
                        checkFirstSql(checker, args);
                    }
                    yield MembersOnlyDataSource.invoke(target, method, args);
                }
            };
        }
    }
}
