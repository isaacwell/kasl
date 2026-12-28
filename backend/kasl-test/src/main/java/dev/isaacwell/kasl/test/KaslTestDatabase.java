package dev.isaacwell.kasl.test;

import dev.isaacwell.kasl.db.DbRoles;
import dev.isaacwell.kasl.db.KaslMigrator;
import dev.isaacwell.kasl.db.KaslSchema;
import dev.isaacwell.kasl.db.MigrationReport;
import dev.isaacwell.kasl.db.MigrationSettings;
import dev.isaacwell.kasl.db.ModuleMigration;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * 테스트 컨테이너 안의 DB 하나. 계정(superuser, {@code migrator}, {@code app}, {@code backup}, {@code ops}. 접두어를 붙인 이름일 수 있다)의 연결과
 * 준비·정리 도우미를 준다.
 */
public final class KaslTestDatabase {

    private static final String TABLES_SQL = """
            SELECT quote_ident(schemaname) || '.' || quote_ident(tablename)
              FROM pg_catalog.pg_tables
             WHERE schemaname IN (:schemas)
               AND tablename NOT LIKE :coreHistory
               AND tablename <> :siteHistory
               AND NOT (schemaname = 'kasl' AND tablename = :backupExclusion)
             ORDER BY 1
            """;

    private final KaslPostgres postgres;

    private final String name;

    private final DbRoles roles;

    KaslTestDatabase(KaslPostgres postgres, String name, DbRoles roles) {
        this.postgres = postgres;
        this.name = name;
        this.roles = roles;
    }

    /**
     * DB 이름. 테스트 앱의 사이트 코드로 쓴다.
     */
    public String name() {
        return name;
    }

    /**
     * 이 DB의 역할 이름. 기본 DB와 {@link KaslPostgres#createEmptyDatabase()}는 기본 이름이고, 한 PostgreSQL에 사이트가 여럿인 경우를 테스트하는 DB는
     * 접두어를 붙인 이름이다({@link KaslPostgres#createEmptyDatabase(DbRoles)}).
     */
    public DbRoles roles() {
        return roles;
    }

    /**
     * JDBC 주소.
     */
    public String jdbcUrl() {
        return postgres.jdbcUrl(name);
    }

    /**
     * superuser 연결. 부트스트랩과 테스트 데이터 정리에만 쓴다.
     */
    public DataSource superuserDataSource() {
        return postgres.superuserDataSource(name);
    }

    /**
     * {@code migrator} 계정 연결. 스키마 변경과, 테스트에서 임시 테이블·함수를 만들 때 쓴다.
     */
    public DataSource migratorDataSource() {
        return new DriverManagerDataSource(jdbcUrl(), roles.migrator(), postgres.migratorPassword());
    }

    /**
     * {@code app} 계정 연결. 테스트 앱이 쓰는 것과 같은 권한이다.
     */
    public DataSource appDataSource() {
        return new DriverManagerDataSource(jdbcUrl(), roles.app(), postgres.appPassword());
    }

    /**
     * {@code backup} 계정 연결. 덤프 계정의 읽기 범위를 테스트할 때 쓴다.
     */
    public DataSource backupDataSource() {
        return new DriverManagerDataSource(jdbcUrl(), roles.backup(), postgres.backupPassword());
    }

    /**
     * {@code ops} 계정 연결. 운영자 직접 접속의 읽기 범위를 테스트할 때 쓴다.
     */
    public DataSource opsDataSource() {
        return new DriverManagerDataSource(jdbcUrl(), roles.ops(), postgres.opsPassword());
    }

    /**
     * {@code migrator} 계정의 비밀번호. {@code migrate} 모드를 실제 인자로 실행해 보는 테스트가 쓴다. JVM마다 새로 만든 값이다.
     */
    public String migratorPassword() {
        return postgres.migratorPassword();
    }

    /**
     * {@code ops} 계정의 비밀번호. 다른 DB에 접속해 보는 테스트가 쓴다. JVM마다 새로 만든 값이다.
     */
    public String opsPassword() {
        return postgres.opsPassword();
    }

    /**
     * 테스트 앱에 줄 설정. DB는 {@code app} 계정으로 접속한다. 실행 환경은 개발로 둔다(서버 폴더 설정이 없어도 뜬다). 서버 폴더가 필요한 테스트는
     * {@code kasl.replay.dir}이나 {@code kasl.audit.export-dir}을 따로 준다.
     */
    public Map<String, String> appProperties() {
        return Map.of("spring.datasource.url", jdbcUrl(), "spring.datasource.username", roles.app(),
                "spring.datasource.password", postgres.appPassword(), "kasl.site.code", name, "kasl.environment",
                "development", "kasl.db.role-prefix", roles.prefix(),
                // 패스키 서명의 origin과 RP ID. TestAuthenticator의 기본값과 같다. RP ID는 상위 도메인으로 둔다(하위 도메인 origin 거부 테스트).
                "kasl.site.base-url", TestAuthenticator.DEFAULT_ORIGIN, "kasl.auth.rp-id",
                TestAuthenticator.DEFAULT_RP_ID,
                // 앱을 실제로 띄우는 테스트가 고정 포트(8080)를 잡지 않게 한다(같은 PC에서 다른 테스트가 함께 돈다).
                "server.port", "0");
    }

    /**
     * 앱을 명령줄 인자로 직접 띄우는 테스트(서버 명령 모드 {@code KaslApplication.ops}, {@code SpringApplicationBuilder})의 인자.
     * {@link #appProperties()}를 {@code --이름=값}으로 바꾸고, 업로드 폴더({@code kasl.files.dir})와 내장 Tomcat의 작업
     * 폴더({@code server.tomcat.basedir})를 {@code tempDir} 아래로 둔다. 주지 않으면 앱이 개발 환경 기본값대로 임시 폴더에
     * {@code kasl-uploads/<사이트 코드>}와 {@code tomcat.<포트>.*}를 만들고 남겨 임시 폴더 검사가 실패한다. {@code tempDir}은 JUnit의
     * {@code @TempDir}로 받는다. SMTP 주소({@code spring.mail.host})는 없는 서버다: 이 앱에는 {@link CapturedMails}가 없을 수 있고, 주소가 없으면
     * 앱이 시작하지 않는다.
     */
    public List<String> commandLineArgs(Path tempDir) {
        List<String> args = new ArrayList<>();
        for (Map.Entry<String, String> entry : appProperties().entrySet()) {
            args.add("--" + entry.getKey() + "=" + entry.getValue());
        }
        args.add("--kasl.files.dir=" + tempDir.resolve("uploads"));
        args.add("--server.tomcat.basedir=" + tempDir.resolve("tomcat"));
        args.add("--spring.mail.host=smtp.invalid");
        return args;
    }

    /**
     * 부트스트랩 SQL을 superuser로 실행하고 테스트용 비밀번호를 정한다. 운영의 사이트 설치 스크립트와 같은 파일을 쓴다.
     */
    public void bootstrap() {
        try (Connection connection = superuserDataSource().getConnection();
                Statement statement = connection.createStatement()) {
            // nosemgrep: kasl-sql-string-concat -- 테스트 DB의 부트스트랩(역할 이름은 이 테스트가 정한다)
            statement.execute(roles.bootstrapPreamble() + readResource(KaslSchema.BOOTSTRAP_SQL));
            // nosemgrep: kasl-sql-string-concat -- 테스트 DB의 역할 비밀번호(이 테스트가 만든 값이다)
            statement.execute("ALTER ROLE " + roles.migrator() + " PASSWORD '" + postgres.migratorPassword() + "'");
            // nosemgrep: kasl-sql-string-concat -- 테스트 DB의 역할 비밀번호(이 테스트가 만든 값이다)
            statement.execute("ALTER ROLE " + roles.app() + " PASSWORD '" + postgres.appPassword() + "'");
            // nosemgrep: kasl-sql-string-concat -- 테스트 DB의 역할 비밀번호(이 테스트가 만든 값이다)
            statement.execute("ALTER ROLE " + roles.backup() + " PASSWORD '" + postgres.backupPassword() + "'");
            // nosemgrep: kasl-sql-string-concat -- 테스트 DB의 역할 비밀번호(이 테스트가 만든 값이다)
            statement.execute("ALTER ROLE " + roles.ops() + " PASSWORD '" + postgres.opsPassword() + "'");
        } catch (SQLException e) {
            throw new IllegalStateException("부트스트랩 SQL 실행 실패: " + name, e);
        }
    }

    /**
     * 스키마 변경을 {@code migrator}로 적용한다: 코어, 클래스패스에 등록된 선택 모듈, 사이트.
     */
    public MigrationReport migrate() {
        MigrationSettings defaults = MigrationSettings.defaults();
        return migrate(KaslMigrator.discoverModules(),
                new MigrationSettings(defaults.lockTimeout(), defaults.statementTimeout(),
                        defaults.concurrentStatementTimeout(), defaults.allowMaintenance(), defaults.expectedDatabase(),
                        roles));
    }

    /**
     * 선택 모듈과 설정을 직접 정해 스키마 변경을 적용한다. 역할 이름은 설정의 것을 쓴다({@link MigrationSettings#roles()}).
     */
    public MigrationReport migrate(List<ModuleMigration> modules, MigrationSettings settings) {
        return new KaslMigrator(migratorDataSource(), modules, settings).migrate();
    }

    /**
     * {@code kasl}, {@code kasl_audit}, {@code site}, {@code kasl_retained}의 모든 테이블을 비우고 id를 처음부터 다시 매긴다. 스키마 변경 이력
     * 테이블과 스키마 변경이 채우는 덤프 제외 목록({@code kasl.backup_exclusion})은 건드리지 않는다.
     *
     * <p>
     * 테스트끼리 데이터가 섞이지 않게 테스트 앞에서 부른다. {@code app}은 감사 테이블을 지울 수 없으므로 superuser로 실행한다.
     *
     * @param keepTables
     *            비우지 않을 테이블(스키마 이름 포함, 예: {@code kasl.setting}). 스키마 변경이 넣은 기본 데이터가 있는 테이블에 쓴다
     */
    public void truncateAll(String... keepTables) {
        Set<String> keep = Set.of(keepTables);
        JdbcClient jdbcClient = JdbcClient.create(superuserDataSource());
        List<String> tables = jdbcClient.sql(TABLES_SQL)
                .param("schemas", List.of(KaslSchema.KASL, KaslSchema.KASL_AUDIT, KaslSchema.SITE,
                        KaslSchema.KASL_RETAINED))
                .param("coreHistory", KaslSchema.CORE_HISTORY_TABLE + "%")
                .param("siteHistory", KaslSchema.SITE_HISTORY_TABLE)
                .param("backupExclusion", KaslSchema.BACKUP_EXCLUSION_TABLE)
                .query((result, rowNumber) -> result.getString(1))
                .list()
                .stream()
                .filter(table -> !keep.contains(table))
                .toList();
        if (tables.isEmpty()) {
            return;
        }
        jdbcClient.sql("TRUNCATE TABLE " + tables.stream()
                .collect(Collectors.joining(", ")) + " RESTART IDENTITY CASCADE")
                .update();
    }

    private static String readResource(String location) {
        try (InputStream input = KaslSchema.class.getClassLoader()
                .getResourceAsStream(location)) {
            if (input == null) {
                throw new IllegalStateException("클래스패스에 파일이 없습니다: " + location);
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("파일을 읽을 수 없습니다: " + location, e);
        }
    }
}
