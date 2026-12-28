package dev.isaacwell.kasl.test;

import dev.isaacwell.kasl.db.DbRoles;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.Container;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 테스트용 PostgreSQL 18 컨테이너. JVM마다 하나만 띄우고 모든 테스트가 함께 쓴다.
 *
 * <p>
 * 운영과 같은 순서로 준비한다: superuser가 부트스트랩 SQL로 역할과 스키마를 만들고, {@code migrator}가 스키마 변경을 적용하고, 테스트 앱은 {@code app} 계정으로 접속한다.
 * 그래서 테스트가 운영과 같은 권한 제한 아래에서 돈다.
 *
 * <p>
 * 고정 포트와 컨테이너 재사용은 쓰지 않는다(같은 PC에서 다른 프로젝트의 테스트가 함께 돈다). 컨테이너는 JVM이 끝날 때 Testcontainers가 지운다.
 */
public final class KaslPostgres {

    /** Podman은 짧은 이미지 이름을 풀지 못할 수 있어 레지스트리까지 적는다. */
    private static final DockerImageName IMAGE = DockerImageName.parse("docker.io/library/postgres:18")
            .asCompatibleSubstituteFor("postgres");

    /** 기본 DB 이름. 테스트 앱의 사이트 코드({@code kasl.site.code})와 같다. */
    public static final String DEFAULT_DATABASE = "kasltest";

    private static @Nullable KaslPostgres shared;

    /** 테스트 DB의 연결 한도. */
    private static final int MAX_CONNECTIONS = 400;

    private final PostgreSQLContainer container;

    private final KaslTestDatabase database;

    private final String migratorPassword = UUID.randomUUID()
            .toString();

    private final String appPassword = UUID.randomUUID()
            .toString();

    private final String backupPassword = UUID.randomUUID()
            .toString();

    private final String opsPassword = UUID.randomUUID()
            .toString();

    private final AtomicInteger databaseCounter = new AtomicInteger();

    private KaslPostgres() {
        // 연결 한도를 넉넉히 둔다. 설정이 다른 통합 테스트마다 앱 컨텍스트(연결 풀 하나)가 따로 떠서 캐시에 남으므로, 기본값(100)으로는 설정
        // 조합이 열 개쯤일 때 "남은 연결이 없다"로 어느 테스트인가가 실패한다(실행 순서에 따라 달라진다). fsync는 이미지의 기본 명령대로 끈다.
        this.container = new PostgreSQLContainer(IMAGE).withDatabaseName(DEFAULT_DATABASE)
                .withCommand("postgres", "-c", "fsync=off", "-c", "max_connections=" + MAX_CONNECTIONS);
        ContainerStarts.start(this.container);
        this.database = new KaslTestDatabase(this, DEFAULT_DATABASE, DbRoles.defaults());
        this.database.bootstrap();
        this.database.migrate();
    }

    /**
     * JVM이 함께 쓰는 컨테이너. 처음 부를 때 띄우고 기본 DB를 준비한다(부트스트랩과 스키마 변경 적용).
     */
    public static synchronized KaslPostgres shared() {
        if (shared == null) {
            shared = new KaslPostgres();
        }
        return shared;
    }

    /**
     * 기본 DB. 부트스트랩과 스키마 변경(코어, 클래스패스의 선택 모듈, 사이트)이 적용돼 있다.
     */
    public KaslTestDatabase database() {
        return database;
    }

    /**
     * 같은 컨테이너에 빈 DB를 새로 만든다. 부트스트랩도 하지 않은 상태다. 스키마 변경 자체를 테스트하거나 권한을 일부러 망가뜨려 보는 테스트가 쓴다.
     */
    public KaslTestDatabase createEmptyDatabase() {
        return createEmptyDatabase(DbRoles.defaults());
    }

    /**
     * 같은 컨테이너에 빈 DB를 새로 만들고, 그 DB의 역할 이름을 정한다. 한 PostgreSQL 인스턴스에 사이트가 여럿인 경우를 테스트한다: 접두어가 다른 DB는 역할을 함께 쓰지 않는다. 부트스트랩도
     * 하지 않은 상태다.
     */
    public KaslTestDatabase createEmptyDatabase(DbRoles roles) {
        String name = "kasltest" + databaseCounter.incrementAndGet();
        DataSource superuser = database.superuserDataSource();
        try (Connection connection = superuser.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE " + name);
        } catch (SQLException e) {
            throw new IllegalStateException("테스트 DB를 만들 수 없습니다: " + name, e);
        }
        return new KaslTestDatabase(this, name, roles);
    }

    /**
     * 컨테이너 안에서 명령을 실행한다(이미지의 {@code pg_dump}·{@code pg_restore}·{@code psql} 등). 덤프와 복원을 테스트할 때 쓴다.
     *
     * @param command
     *            명령과 인자
     */
    public CommandResult exec(String... command) {
        try {
            EngineConnection.dropClosedIdle();
            Container.ExecResult result = container.execInContainer(command);
            return new CommandResult(result.getExitCode(), result.getStdout(), result.getStderr());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            throw new IllegalStateException("컨테이너 명령을 기다리는 중에 중단됐습니다", e);
        }
    }

    /**
     * 글 내용을 컨테이너 안의 파일로 쓴다(테스트할 스크립트, 비밀 값 파일).
     *
     * @param content
     *            파일 내용
     * @param containerPath
     *            컨테이너 안의 경로
     */
    public void copyToContainer(String content, String containerPath) {
        EngineConnection.dropClosedIdle();
        container.copyFileToContainer(Transferable.of(content), containerPath);
    }

    /**
     * 컨테이너의 superuser 이름. 컨테이너 안에서 {@code pg_restore --username=…}처럼 쓴다(소켓 접속은 비밀번호를 묻지 않는다).
     */
    public String superuserName() {
        return container.getUsername();
    }

    /**
     * {@code backup} 계정의 비밀번호. 덤프 스크립트를 테스트할 때 쓴다. JVM마다 새로 만든 값이다.
     */
    public String backupPassword() {
        return backupPassword;
    }

    String jdbcUrl(String databaseName) {
        return "jdbc:postgresql://" + container.getHost() + ":"
                + container.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT)
                + "/" + databaseName;
    }

    DataSource superuserDataSource(String databaseName) {
        return new DriverManagerDataSource(jdbcUrl(databaseName), container.getUsername(), container.getPassword());
    }

    String migratorPassword() {
        return migratorPassword;
    }

    String appPassword() {
        return appPassword;
    }

    String opsPassword() {
        return opsPassword;
    }

    /**
     * 컨테이너 안에서 실행한 명령의 결과.
     *
     * @param exitCode
     *            종료 코드
     * @param stdout
     *            표준 출력
     * @param stderr
     *            표준 오류
     */
    public record CommandResult(int exitCode, String stdout, String stderr) {
    }
}
