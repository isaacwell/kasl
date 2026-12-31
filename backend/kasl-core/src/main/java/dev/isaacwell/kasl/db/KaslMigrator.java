package dev.isaacwell.kasl.db;

import com.google.errorprone.annotations.CompileTimeConstant;
import dev.isaacwell.kasl.audit.internal.CoreAuditAction;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.callback.Callback;
import org.flywaydb.core.api.callback.Context;
import org.flywaydb.core.api.callback.Event;
import org.flywaydb.core.api.output.MigrateResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.support.SpringFactoriesLoader;

/**
 * 스키마 변경을 코어 → 선택 모듈 → 사이트 순서로 실행한다.
 *
 * <p>
 * 앱이 시작할 때는 실행하지 않는다. 배포 스크립트가 {@code --kasl.mode=migrate}로 따로 실행하고, 테스트는 {@code kasl-test}가 직접 부른다. 접속 계정은 스키마 소유자인
 * {@code migrator}(사이트가 역할 이름의 접두어를 정했으면 {@code <접두어>migrator})여야 한다.
 *
 * <ul>
 * <li>단계마다 이력 테이블이 따로 있어 버전 번호 범위를 나눌 필요가 없다.
 * <li>모든 연결에 {@code lock_timeout}과 {@code statement_timeout}을 건다. 잠금을 못 얻거나 문장이 오래 걸리면 사이트를 멈춰 세우지 않고 실패한다.
 * <li>첫 줄에 {@code -- kasl:maintenance-required} 표시가 있는 파일을 적용해야 하면, 허용 설정이 없을 때는 아무것도 적용하지 않고 거부한다. 허용하면 잠금 대기 한도와 문장
 * 실행 한도를 풀고 실행한다.
 * <li>{@link MigrationSettings#requireCompatibilityMark()}이면(이전 앱을 중지하지 않는 무중단 배포) 적용할 파일마다 첫 줄에
 * {@code -- kasl:compatible-with-previous-app: <이유>} 표시가 있어야 한다. 하나라도 없으면 아무것도 적용하지 않고 거부한다.
 * <li>스키마 변경을 한 번도 적용하지 않은 DB(새 설치)에서는 두 표시를 확인하지 않는다.
 * <li>{@code CREATE INDEX CONCURRENTLY}만 들어 있는 파일은 Flyway가 트랜잭션 밖에서 실행한다. 이때 멈추지 않도록 Flyway의 잠금을 세션 단위로 둔다.
 * <li>{@code CONCURRENTLY}가 든 파일에는 문장 실행 한도를 따로(기본 30분) 건다. 읽기·쓰기를 막지 않는 문장이고, 중간에 취소되면 쓸 수 없는(INVALID) 색인이 남기 때문이다.
 * 그래도 실패해 남은 색인을 치우는 절차는 {@code docs/manual/operator/05-server-commands.md} "migrate-repair: 실패한 스키마 변경의 뒷정리"에 있다.
 * <li>이력 테이블은 {@code app}과 {@code ops}가 읽을 수만 있게 한다. 앱이 탈취되어도 적용 이력을 고칠 수 없다.
 * </ul>
 */
public final class KaslMigrator {

    /**
     * 점검 모드에서 적용해야 하는 변경 파일의 첫 줄에 작성하는 표시: 테이블을 오래 잠그는 변경이거나, 이전 버전의 앱이 변경된 스키마나 데이터에서 동작하지 못하는 변경.
     */
    public static final String MAINTENANCE_MARKER = "-- kasl:maintenance-required";

    /**
     * 적용한 뒤에도 이전 버전의 앱이 함께 동작하고 테이블을 오래 잠그지 않는다고 선언하는 표시. 파일의 첫 줄에 이유와 함께 작성한다
     * ({@code -- kasl:compatible-with-previous-app: <이유>}). 이유가 없으면 선언으로 보지 않는다.
     */
    public static final String COMPATIBLE_MARKER = "-- kasl:compatible-with-previous-app:";

    private static final String SCHEMA_OWNED_SQL = """
            SELECT EXISTS (SELECT FROM pg_catalog.pg_namespace n
                            WHERE n.nspname = ? AND pg_catalog.has_schema_privilege(n.oid, 'CREATE'))
            """;

    /** 이름. 따옴표 없는 이름은 PostgreSQL처럼 소문자로 읽는다. */
    private static final String NAME = "(\"(?:[^\"]|\"\")+\"|[A-Za-z_][A-Za-z0-9_$]*)";

    /** 색인을 동시 생성하는 문장(이름이 있든 없든). */
    private static final Pattern CREATE_INDEX_CONCURRENTLY = Pattern
            .compile("(?i)\\bCREATE\\s+(?:UNIQUE\\s+)?INDEX\\s+CONCURRENTLY\\b");

    /** 이름이 있는 색인 동시 생성 문장: 색인 이름, 테이블(스키마가 붙을 수 있다). */
    private static final Pattern NAMED_CONCURRENT_INDEX = Pattern
            .compile("(?i)\\bCREATE\\s+(?:UNIQUE\\s+)?INDEX\\s+CONCURRENTLY\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?" + NAME
                    + "\\s+ON\\s+(?:ONLY\\s+)?" + NAME + "(?:\\s*\\.\\s*" + NAME + ")?");

    private static final String INDEX_VALID_SQL = """
            SELECT i.indisvalid FROM pg_catalog.pg_index i
              JOIN pg_catalog.pg_class c ON c.oid = i.indexrelid
              JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = ? AND c.relname = ?
            """;

    private static final String INVALID_INDEXES_SQL = """
            SELECT n.nspname || '.' || c.relname FROM pg_catalog.pg_index i
              JOIN pg_catalog.pg_class c ON c.oid = i.indexrelid
              JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
             WHERE NOT i.indisvalid AND n.nspname IN ('kasl', 'kasl_audit', 'site', 'kasl_retained')
             ORDER BY 1
            """;

    /** 감사 로그에 남는 행위자 이름. 서버에서는 {@code kasl-cmd}가 부른다. */
    private static final String REPAIR_ACTOR = "kasl-cmd";

    /** 트랜잭션 밖에서 실행되는 문장의 표시. 줄 주석(--)에 적힌 것은 세지 않는다. */
    private static final Pattern CONCURRENTLY = Pattern.compile("(?im)^(?:(?!--).)*\\bCONCURRENTLY\\b");

    private static final Logger log = LoggerFactory.getLogger(KaslMigrator.class);

    private final DataSource dataSource;

    private final List<ModuleMigration> modules;

    private final MigrationSettings settings;

    private final ClassLoader classLoader;

    /**
     * @param dataSource
     *            {@code migrator} 계정의 연결
     * @param modules
     *            실행할 선택 모듈. 순서는 {@link ModuleMigration#order()}로 다시 정한다
     * @param settings
     *            실행 설정
     */
    public KaslMigrator(DataSource dataSource, List<ModuleMigration> modules, MigrationSettings settings) {
        this.dataSource = dataSource;
        this.modules = sortModules(modules);
        this.settings = settings;
        this.classLoader = KaslMigrator.class.getClassLoader();
    }

    /**
     * 클래스패스에 있는 선택 모듈의 등록 정보를 찾는다({@code META-INF/spring.factories}). 이 클래스패스에서 쓰지 않는
     * 등록({@link ModuleMigration#enabled()}이 거짓)은 뺀다.
     */
    public static List<ModuleMigration> discoverModules() {
        return SpringFactoriesLoader.forDefaultResourceLocation(KaslMigrator.class.getClassLoader())
                .load(ModuleMigration.class)
                .stream()
                .filter(ModuleMigration::enabled)
                .toList();
    }

    /**
     * 아직 적용하지 않은 변경을 모두 적용한다. 이미 최신이면 아무것도 하지 않는다.
     *
     * @return 단계별 결과
     * @throws MaintenanceRequiredException
     *             점검 표시가 있는 파일을 적용해야 하는데 허용 설정이 없을 때, 또는 이전 앱과 함께 동작한다는 표시를 요구하는데 그 표시가 없는 파일이 있을 때. 아무것도 적용하지 않는다
     * @throws IllegalStateException
     *             부트스트랩 SQL을 실행하지 않은 DB이거나 DB 이름이 사이트 코드와 다를 때
     */
    public MigrationReport migrate() {
        checkDatabase();
        List<StagePlan> stages = stages();

        // 적용한 것이 하나도 없는 DB에는 함께 동작할 이전 앱도, 오래 잠글 데이터도 없다. 표시를 확인하지 않아야 새 서버와 새 개발 DB에 설치할 수 있다
        List<PendingScript> pending = isUnused(stages) ? List.of() : findPendingScripts(stages);
        List<String> maintenanceScripts = pending.stream()
                .filter(PendingScript::maintenance)
                .map(PendingScript::resource)
                .toList();
        List<String> undeclaredScripts = !settings.requireCompatibilityMark()
                ? List.of()
                : pending.stream()
                        .filter(script -> !script.maintenance() && !script.compatible())
                        .map(PendingScript::resource)
                        .toList();
        boolean maintenance = !maintenanceScripts.isEmpty();
        if ((maintenance && !settings.allowMaintenance()) || !undeclaredScripts.isEmpty()) {
            throw new MaintenanceRequiredException(maintenanceScripts, undeclaredScripts);
        }
        Duration lockTimeout = settings.lockTimeout();
        Duration statementTimeout = settings.statementTimeout();
        if (maintenance) {
            log.warn("점검이 필요한 스키마 변경을 적용합니다. 잠금 대기 한도와 문장 실행 한도를 풉니다: {}", maintenanceScripts);
            lockTimeout = Duration.ZERO;
            statementTimeout = Duration.ZERO;
        }

        List<MigrationReport.Stage> results = new ArrayList<>();
        for (StagePlan stage : stages) {
            MigrateResult result = flyway(stage, lockTimeout, statementTimeout,
                    maintenance ? Duration.ZERO : settings.concurrentStatementTimeout()).migrate();
            protectHistoryTable(stage);
            log.info("스키마 변경 {}: {}개 적용, 버전 {}", stage.name(), result.migrationsExecuted,
                    result.targetSchemaVersion);
            results.add(new MigrationReport.Stage(stage.name(), stage.schema() + "." + stage.historyTable(),
                    result.migrationsExecuted, result.targetSchemaVersion));
        }
        return new MigrationReport(results, maintenance);
    }

    /**
     * 실패한 스키마 변경의 뒷정리 계획을 만든다. DB를 바꾸지 않는다 ({@code migrate-repair}).
     *
     * <p>
     * 대상은 이력 테이블의 실패 행({@code success = false})뿐이다. PostgreSQL에서 트랜잭션 안에서 실패한 파일은 행을 남기지 않으므로, 실패 행은 트랜잭션 밖에서 실행된 파일
     * ({@code CONCURRENTLY})이 중간에 끝난 것이다. 실패 행마다 그 파일을 읽어 {@code CREATE INDEX CONCURRENTLY}로 만들려던 색인을 찾고, 그중 INVALID로
     * 남은 것만 지울 대상으로 둔다. 쓸 수 있는(VALID) 색인과 다른 파일이 남긴 INVALID 색인은 손대지 않고 알리기만 한다.
     *
     * @return 계획. 실패 행이 없으면 비어 있다
     * @throws IllegalStateException
     *             실패한 파일을 클래스패스에서 찾을 수 없거나, 그 파일에 이름 없는 색인 동시 생성이 있어 어느 색인이 남았는지 알 수 없을 때(손으로 정리한다)
     */
    public MigrationRepairPlan planRepair() {
        checkDatabase();
        List<MigrationRepairPlan.Failure> failures = new ArrayList<>();
        Set<String> dropped = new LinkedHashSet<>();
        try (Connection connection = dataSource.getConnection()) {
            for (StagePlan stage : stages()) {
                String table = SqlFragment.quoteIdentifier(stage.schema()) + "."
                        + SqlFragment.quoteIdentifier(stage.historyTable());
                if (!queryBoolean(connection, "SELECT pg_catalog.to_regclass(?) IS NOT NULL", table)) {
                    continue;
                }
                try (Statement statement = connection.createStatement();
                        ResultSet rows = statement.executeQuery("""
                                SELECT installed_rank, version, script
                                  FROM %s
                                 WHERE NOT success
                                 ORDER BY installed_rank
                                """.formatted(table))) {
                    while (rows.next()) {
                        int rank = rows.getInt(1);
                        String version = String.valueOf(rows.getString(2));
                        String script = rows.getString(3);
                        failures.add(planFailure(connection, stage, rank, version, script, dropped));
                    }
                }
            }
            List<String> others = new ArrayList<>();
            try (Statement statement = connection.createStatement();
                    ResultSet rows = statement.executeQuery(INVALID_INDEXES_SQL)) {
                while (rows.next()) {
                    String index = rows.getString(1);
                    if (!dropped.contains(index)) {
                        others.add(index);
                    }
                }
            }
            return new MigrationRepairPlan(failures, others);
        } catch (SQLException e) {
            throw new IllegalStateException("실패한 스키마 변경을 읽을 수 없습니다", e);
        }
    }

    /**
     * 실패한 스키마 변경을 뒷정리한다 ({@code migrate-repair}). 지금 DB로 계획을 다시 만들고 그대로만 한다: 그 파일이 남긴 INVALID 색인을
     * {@code DROP INDEX CONCURRENTLY}로 지우고, 그 실패 행을 지운다. 체크섬은 고치지 않고(Flyway의 {@code repair}와 다르다) 다른 행과 색인에는 손대지 않는다.
     * 시작 전과 끝난 뒤에 감사 로그에 남긴다({@code migrator} 계정이 직접 쓴다). 시작 기록을 남기지 못하면 아무것도 하지 않는다.
     *
     * @param reason
     *            사유(감사 로그에 남는다)
     * @return 실행한 계획
     */
    public MigrationRepairPlan repair(String reason) {
        MigrationRepairPlan plan = planRepair();
        if (plan.isEmpty()) {
            return plan;
        }
        recordRepair(CoreAuditAction.MIGRATE_REPAIR_START, "{\"reason\":" + json(reason) + ",\"plan\":"
                + planJson(plan) + "}");
        List<String> done = new ArrayList<>();
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(true);
            try (Statement statement = connection.createStatement()) {
                SqlFragment lockTimeout = SqlFragment.of("SET lock_timeout = ")
                        .append(SqlFragment.number(settings.lockTimeout()
                                .toMillis()));
                statement.execute(lockTimeout.sql());
                SqlFragment statementTimeout = SqlFragment.of("SET statement_timeout = ")
                        .append(SqlFragment.number(settings.concurrentStatementTimeout()
                                .toMillis()));
                statement.execute(statementTimeout.sql());
            }
            for (MigrationRepairPlan.Failure failure : plan.failures()) {
                for (String index : failure.dropIndexes()) {
                    int dot = index.indexOf('.');
                    try (Statement statement = connection.createStatement()) {
                        statement.execute("DROP INDEX CONCURRENTLY IF EXISTS "
                                + SqlFragment.quoteIdentifier(index.substring(0, dot)) + "."
                                + SqlFragment.quoteIdentifier(index.substring(dot + 1)));
                    }
                    done.add("drop-index " + index);
                    log.info("쓸 수 없는 색인을 지웠습니다: {}", index);
                }
                int dot = failure.historyTable()
                        .indexOf('.');
                String table = SqlFragment.quoteIdentifier(failure.historyTable()
                        .substring(0, dot)) + "."
                        + SqlFragment.quoteIdentifier(failure.historyTable()
                                .substring(dot + 1));
                try (PreparedStatement statement = connection
                        .prepareStatement("DELETE FROM " + table + " WHERE installed_rank = ? AND NOT success")) {
                    statement.setInt(1, failure.installedRank());
                    if (statement.executeUpdate() != 1) {
                        throw new IllegalStateException("이력의 실패 행이 그사이 변경되었습니다: " + failure.historyTable() + " "
                                + failure.installedRank());
                    }
                }
                done.add("delete-failed-row " + failure.historyTable() + " " + failure.installedRank());
                log.info("이력의 실패 행을 지웠습니다: {} 버전 {} ({})", failure.historyTable(), failure.version(),
                        failure.script());
            }
        } catch (SQLException | RuntimeException e) {
            recordRepair(CoreAuditAction.MIGRATE_REPAIR_FINISH,
                    "{\"result\":\"failed\",\"error\":" + json(e.getClass()
                            .getSimpleName()) + ",\"done\":" + jsonArray(done) + "}");
            throw new IllegalStateException("실패한 스키마 변경을 정리하는 중에 중단되었습니다. 끝낸 작업: " + done, e);
        }
        recordRepair(CoreAuditAction.MIGRATE_REPAIR_FINISH,
                "{\"result\":\"done\",\"done\":" + jsonArray(done) + "}");
        return plan;
    }

    private MigrationRepairPlan.Failure planFailure(Connection connection, StagePlan stage, int rank, String version,
            String script, Set<String> dropped) throws SQLException {
        String resource = stage.location() + "/" + script;
        String sql;
        try (InputStream input = classLoader.getResourceAsStream(resource)) {
            if (input == null) {
                throw new IllegalStateException("실패한 스키마 변경 파일을 찾을 수 없습니다: " + resource
                        + " (이 앱의 버전이 실패한 배포의 버전과 같은지 확인하고 같은 버전으로 실행하세요)");
            }
            sql = withoutLineComments(new String(input.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("스키마 변경 파일을 읽을 수 없습니다: " + resource, e);
        }
        List<String> drop = new ArrayList<>();
        List<String> kept = new ArrayList<>();
        int all = 0;
        for (Matcher statement = CREATE_INDEX_CONCURRENTLY.matcher(sql); statement.find();) {
            all++;
        }
        int named = 0;
        for (Matcher statement = NAMED_CONCURRENT_INDEX.matcher(sql); statement.find();) {
            named++;
            String index = identifier(statement.group(1));
            String schema = statement.group(3) == null ? stage.schema() : identifier(statement.group(2));
            try (PreparedStatement query = connection.prepareStatement(INDEX_VALID_SQL)) {
                query.setString(1, schema);
                query.setString(2, index);
                try (ResultSet result = query.executeQuery()) {
                    if (!result.next()) {
                        continue;
                    }
                    if (result.getBoolean(1)) {
                        kept.add(schema + "." + index);
                    } else {
                        drop.add(schema + "." + index);
                        dropped.add(schema + "." + index);
                    }
                }
            }
        }
        if (all != named) {
            throw new IllegalStateException(
                    "실패한 파일에 이름 없는 CREATE INDEX CONCURRENTLY가 있어 남은 색인이 어느 것인지 알 수 없습니다: " + resource
                            + " (migrator 계정으로 그 색인을 DROP INDEX CONCURRENTLY IF EXISTS로 삭제하고 이력 테이블의 실패 행을 삭제한 뒤 다시 "
                            + "실행하세요. docs/recipes/README.md)");
        }
        return new MigrationRepairPlan.Failure(stage.name(), stage.schema() + "." + stage.historyTable(), rank,
                version, script, drop, kept);
    }

    private void recordRepair(CoreAuditAction action, String detailJson) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO kasl_audit.audit_log (actor_type, actor_name, channel, action, target_type, detail)
                        VALUES ('SYSTEM', ?, 'SYSTEM', ?, 'schema-migration', ?::jsonb)
                        """)) {
            statement.setString(1, REPAIR_ACTOR);
            statement.setString(2, action.code());
            statement.setString(3, detailJson);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("감사 로그에 남기지 못했습니다: " + action.code(), e);
        }
    }

    private static String withoutLineComments(String sql) {
        StringBuilder out = new StringBuilder(sql.length());
        for (String line : sql.split("\n", -1)) {
            int comment = line.indexOf("--");
            out.append(comment < 0 ? line : line.substring(0, comment))
                    .append('\n');
        }
        return out.toString();
    }

    /** 문장의 이름을 DB에 저장된 모양으로: 따옴표 이름은 그대로, 따옴표 없는 이름은 소문자로. */
    private static String identifier(String token) {
        if (token.startsWith("\"")) {
            return token.substring(1, token.length() - 1)
                    .replace("\"\"", "\"");
        }
        return token.toLowerCase(Locale.ROOT);
    }

    private static String planJson(MigrationRepairPlan plan) {
        List<String> failures = new ArrayList<>();
        for (MigrationRepairPlan.Failure failure : plan.failures()) {
            failures.add("{\"stage\":" + json(failure.stage()) + ",\"history_table\":" + json(failure.historyTable())
                    + ",\"installed_rank\":" + failure.installedRank() + ",\"version\":" + json(failure.version())
                    + ",\"script\":" + json(failure.script()) + ",\"drop_indexes\":" + jsonArray(failure.dropIndexes())
                    + ",\"kept_indexes\":" + jsonArray(failure.keptIndexes()) + "}");
        }
        return "{\"failures\":[" + String.join(",", failures) + "],\"other_invalid_indexes\":"
                + jsonArray(plan.otherInvalidIndexes()) + "}";
    }

    private static String jsonArray(List<String> values) {
        List<String> items = new ArrayList<>();
        for (String value : values) {
            items.add(json(value));
        }
        return "[" + String.join(",", items) + "]";
    }

    private static String json(String value) {
        StringBuilder out = new StringBuilder("\"");
        value.codePoints()
                .forEach(codePoint -> {
                    if (codePoint == '"' || codePoint == '\\') {
                        out.append('\\')
                                .appendCodePoint(codePoint);
                    } else if (codePoint < 0x20 || codePoint == 0x2028 || codePoint == 0x2029) {
                        out.append(String.format(Locale.ROOT, "\\u%04x", codePoint));
                    } else {
                        out.appendCodePoint(codePoint);
                    }
                });
        return out.append('"')
                .toString();
    }

    private static List<ModuleMigration> sortModules(List<ModuleMigration> modules) {
        Set<String> names = new HashSet<>();
        for (ModuleMigration module : modules) {
            if (!ModuleMigration.NAME_PATTERN.matcher(module.name())
                    .matches()) {
                throw new IllegalArgumentException("모듈 이름은 소문자로 시작하고 소문자·숫자·밑줄만 사용할 수 있습니다: " + module.name());
            }
            if (!KaslSchema.KASL.equals(module.schema()) && !KaslSchema.SITE.equals(module.schema())) {
                throw new IllegalArgumentException(
                        "모듈 " + module.name() + "의 스키마는 kasl이나 site여야 합니다: " + module.schema());
            }
            if (!names.add(module.name())) {
                throw new IllegalArgumentException("같은 이름의 모듈이 두 번 등록됐습니다: " + module.name());
            }
        }
        return modules.stream()
                .sorted(Comparator.comparingInt(ModuleMigration::order)
                        .thenComparing(ModuleMigration::name))
                .toList();
    }

    private List<StagePlan> stages() {
        List<StagePlan> stages = new ArrayList<>();
        stages.add(new StagePlan("core", KaslSchema.CORE_LOCATION, KaslSchema.KASL, KaslSchema.CORE_HISTORY_TABLE));
        for (ModuleMigration module : modules) {
            if (classLoader.getResource(module.location()) == null) {
                throw new IllegalStateException(
                        "모듈 " + module.name() + "의 스키마 변경 폴더가 클래스패스에 없습니다: " + module.location());
            }
            stages.add(new StagePlan(module.name(), module.location(), module.schema(), module.historyTable()));
        }
        // 사이트 변경이 없는 구성(코어 자체의 테스트)에서는 사이트 단계를 건너뛴다.
        if (classLoader.getResource(KaslSchema.SITE_LOCATION) != null) {
            stages.add(
                    new StagePlan("site", KaslSchema.SITE_LOCATION, KaslSchema.SITE, KaslSchema.SITE_HISTORY_TABLE));
        }
        return stages;
    }

    private Flyway flyway(StagePlan stage, Duration lockTimeout, Duration statementTimeout,
            Duration concurrentStatementTimeout) {
        return Flyway.configure(classLoader)
                // 파일마다 문장 실행 한도를 다시 건다: CONCURRENTLY가 든 파일은 따로 둔 한도, 그 밖은 기본 한도
                .callbacks(new StatementTimeoutCallback(stage, statementTimeout, concurrentStatementTimeout))
                // CREATE INDEX CONCURRENTLY는 다른 트랜잭션이 끝나기를 기다린다. Flyway가 잠금을 트랜잭션으로 잡고 있으면 서로 기다리며 멈춘다.
                .configuration(Map.of("flyway.postgresql.transactional.lock", "false"))
                .dataSource(dataSource)
                .locations("classpath:" + stage.location())
                .defaultSchema(stage.schema())
                .schemas(stage.schema())
                .table(stage.historyTable())
                // 스키마는 부트스트랩 SQL이 만든다. migrator는 DB에 스키마를 만들 권한이 없다.
                .createSchemas(false)
                // 모듈과 사이트는 다른 단계가 이미 테이블을 만든 스키마에서 시작한다. 버전 0을 기준으로 삼아 V1부터 모두 적용한다.
                .baselineOnMigrate(true)
                .baselineVersion("0")
                // 두 한도는 연결마다 건다(값은 밀리초, 0은 한도 없음). 스키마 변경 파일에 SET을 적지 않는다
                .initSql("SET lock_timeout = %d; SET statement_timeout = %d".formatted(lockTimeout.toMillis(),
                        statementTimeout.toMillis()))
                // 스키마 변경 파일은 역할 이름을 직접 쓰지 않고 ${app_role} 등으로 쓴다. 사이트마다 이름이 다를 수 있다
                .placeholders(settings.roles()
                        .placeholders())
                .load();
    }

    private void checkDatabase() {
        try (Connection connection = dataSource.getConnection()) {
            String database = queryString(connection, "SELECT current_database()");
            String expected = settings.expectedDatabase();
            if (expected != null && !expected.equals(database)) {
                throw new IllegalStateException("접속한 DB(" + database + ")가 사이트 코드(" + expected + ")와 다릅니다");
            }
            for (String schema : List.of(KaslSchema.KASL, KaslSchema.KASL_AUDIT, KaslSchema.SITE,
                    KaslSchema.KASL_RETAINED)) {
                if (!queryBoolean(connection, SCHEMA_OWNED_SQL, schema)) {
                    throw new IllegalStateException(
                            "스키마 " + schema + "가 없거나 만들 권한이 없습니다. " + KaslSchema.BOOTSTRAP_SQL + "을 먼저 실행하고 "
                                    + settings.roles()
                                            .migrator()
                                    + " 계정으로 접속하세요");
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("스키마 변경을 시작할 수 없습니다: DB 확인 실패", e);
        }
    }

    /** 스키마 변경을 한 번도 적용하지 않은 DB인지. 모듈만 새로 추가한 DB는 해당하지 않는다(기존 테이블을 변경할 수 있다). */
    private boolean isUnused(List<StagePlan> stages) {
        return stages.stream()
                .allMatch(stage -> flyway(stage, settings.lockTimeout(), settings.statementTimeout(),
                        settings.concurrentStatementTimeout()).info()
                        .applied().length == 0);
    }

    /** 아직 적용하지 않은 파일(클래스패스 위치)과 그 첫 줄. 적용할 순서대로 둔다. */
    private List<PendingScript> findPendingScripts(List<StagePlan> stages) {
        List<PendingScript> scripts = new ArrayList<>();
        for (StagePlan stage : stages) {
            for (MigrationInfo info : flyway(stage, settings.lockTimeout(), settings.statementTimeout(),
                    settings.concurrentStatementTimeout()).info()
                    .pending()) {
                String resource = stage.location() + "/" + info.getScript();
                scripts.add(new PendingScript(resource, firstLine(resource)));
            }
        }
        return scripts;
    }

    private String firstLine(String resource) {
        try (InputStream input = classLoader.getResourceAsStream(resource)) {
            if (input == null) {
                return "";
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
            String firstLine = reader.readLine();
            return firstLine == null ? "" : firstLine.strip();
        } catch (IOException e) {
            throw new UncheckedIOException("스키마 변경 파일을 읽을 수 없습니다: " + resource, e);
        }
    }

    private record PendingScript(String resource, String firstLine) {

        private boolean maintenance() {
            return firstLine.startsWith(MAINTENANCE_MARKER);
        }

        /** 이유까지 작성한 표시만 선언으로 본다. */
        private boolean compatible() {
            return firstLine.startsWith(COMPATIBLE_MARKER) && !firstLine.substring(COMPATIBLE_MARKER.length())
                    .isBlank();
        }
    }

    /**
     * 이력 테이블은 {@code kasl}·{@code site} 스키마에 있어 기본 권한으로 {@code app}에 쓰기 권한이 붙는다. {@code app}과 {@code ops}에 읽기만 남긴다.
     */
    private void protectHistoryTable(StagePlan stage) {
        String table = SqlFragment.quoteIdentifier(stage.schema()) + "."
                + SqlFragment.quoteIdentifier(stage.historyTable());
        String roles = SqlFragment.quoteIdentifier(settings.roles()
                .app()) + ", "
                + SqlFragment.quoteIdentifier(settings.roles()
                        .ops());
        try (Connection connection = dataSource.getConnection()) {
            if (!queryBoolean(connection, "SELECT pg_catalog.to_regclass(?) IS NOT NULL", table)) {
                return;
            }
            try (Statement statement = connection.createStatement()) {
                statement.execute(
                        "REVOKE ALL ON " + table + " FROM " + roles);
                statement.execute("GRANT SELECT ON " + table + " TO " + roles);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("이력 테이블 권한을 수정할 수 없습니다: " + table, e);
        }
    }

    private static String queryString(Connection connection, @CompileTimeConstant String sql) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(sql)) {
            result.next();
            return result.getString(1);
        }
    }

    private static boolean queryBoolean(Connection connection, @CompileTimeConstant String sql, String parameter)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, parameter);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() && result.getBoolean(1);
            }
        }
    }

    private boolean runsOutsideTransaction(String resource) {
        try (InputStream input = classLoader.getResourceAsStream(resource)) {
            return input != null && CONCURRENTLY.matcher(new String(input.readAllBytes(), StandardCharsets.UTF_8))
                    .find();
        } catch (IOException e) {
            throw new UncheckedIOException("스키마 변경 파일을 읽을 수 없습니다: " + resource, e);
        }
    }

    private record StagePlan(String name, String location, String schema, String historyTable) {
    }

    /**
     * 스키마 변경 파일 하나를 실행하기 직전에 그 연결의 {@code statement_timeout}을 다시 건다. {@code SET}은 세션 값이라 다음 파일까지 남으므로 파일마다 건다.
     */
    private final class StatementTimeoutCallback implements Callback {

        private final StagePlan stage;

        private final Duration statementTimeout;

        private final Duration concurrentStatementTimeout;

        private StatementTimeoutCallback(StagePlan stage, Duration statementTimeout,
                Duration concurrentStatementTimeout) {
            this.stage = stage;
            this.statementTimeout = statementTimeout;
            this.concurrentStatementTimeout = concurrentStatementTimeout;
        }

        @Override
        public boolean supports(Event event, Context context) {
            return event == Event.BEFORE_EACH_MIGRATE;
        }

        @Override
        public boolean canHandleInTransaction(Event event, Context context) {
            return true;
        }

        @Override
        public void handle(Event event, Context context) {
            MigrationInfo info = context.getMigrationInfo();
            boolean concurrent = info != null && runsOutsideTransaction(stage.location() + "/" + info.getScript());
            Duration timeout = concurrent ? concurrentStatementTimeout : statementTimeout;
            try (Statement statement = context.getConnection()
                    .createStatement()) {
                SqlFragment setTimeout = SqlFragment.of("SET statement_timeout = ")
                        .append(SqlFragment.number(timeout.toMillis()));
                statement.execute(setTimeout.sql());
            } catch (SQLException e) {
                throw new IllegalStateException("문장 실행 한도를 걸 수 없습니다", e);
            }
        }

        @Override
        public String getCallbackName() {
            return "kaslStatementTimeout";
        }
    }
}
