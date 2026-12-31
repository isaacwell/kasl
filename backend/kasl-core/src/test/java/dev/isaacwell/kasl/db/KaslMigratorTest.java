package dev.isaacwell.kasl.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.tuple;

import dev.isaacwell.kasl.retention.internal.RetentionTableCatalog;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

class KaslMigratorTest {

    private static final ModuleMigration ZETA = ModuleMigration.of("zeta", 10);

    private static final ModuleMigration ALPHA = ModuleMigration.of("alpha", 20);

    private static final ModuleMigration MAINT = ModuleMigration.of("maint", 10);

    /** 이전 앱과 함께 동작한다는 표시와 이유가 있는 모듈. */
    private static final ModuleMigration COMPAT = ModuleMigration.of("compat", 10);

    /** 이전 앱과 함께 동작한다는 표시에 이유가 없는 모듈. */
    private static final ModuleMigration NOREASON = ModuleMigration.of("noreason", 10);

    /** 스키마 변경 없이 점검 표시만 있는 모듈. */
    private static final ModuleMigration DECLARED = ModuleMigration.of("declared", 10);

    private static final ModuleMigration PROBE = ModuleMigration.of("probe", 10);

    /** 테이블을 {@code schema} 스키마에 두는 묶음(변경 파일은 {@code db/test-sample}). */
    private static ModuleMigration createSample(String schema) {
        return new ModuleMigration() {

            @Override
            public String name() {
                return "test_sample";
            }

            @Override
            public int order() {
                return 30;
            }

            @Override
            public String location() {
                return "db/test-sample";
            }

            @Override
            public String schema() {
                return schema;
            }
        };
    }

    /** 색인 만들기(CONCURRENTLY)가 3초쯤 걸리는 테스트용 모듈. */
    private static final ModuleMigration SLOWIX = ModuleMigration.of("slowix", 10);

    private static final String SLOWIX_INDEX_VALID = "SELECT COALESCE((SELECT indisvalid::text FROM pg_index"
            + " WHERE indexrelid = to_regclass('kasl.slowix_item_wait_ix')), 'none')";

    /** 코어까지 적용한 DB. 뒤의 실행에서 테스트용 모듈의 파일만 좁은 한도로 돈다. */
    private KaslTestDatabase createCoreMigratedDatabase() {
        KaslTestDatabase database = createBootstrappedDatabase();
        database.migrate(List.of(), MigrationSettings.defaults());
        return database;
    }

    private static MigrationSettings createSettings(Duration statementTimeout, Duration concurrentStatementTimeout) {
        return new MigrationSettings(Duration.ofSeconds(5), statementTimeout, concurrentStatementTimeout, false, null);
    }

    private static MigrationSettings createCompatibleOnlySettings() {
        return new MigrationSettings(Duration.ofSeconds(5), Duration.ofSeconds(60), Duration.ofMinutes(30), false,
                null, DbRoles.defaults(), true);
    }

    private KaslTestDatabase createBootstrappedDatabase() {
        KaslTestDatabase database = KaslPostgres.shared()
                .createEmptyDatabase();
        database.bootstrap();
        return database;
    }

    private String queryString(KaslTestDatabase database, String sql) {
        return JdbcClient.create(database.superuserDataSource())
                .sql(sql)
                .query((result, rowNumber) -> String.valueOf(result.getObject(1)))
                .single();
    }

    @Nested
    @DisplayName("migrate 테스트")
    class MigrateTest {

        @Test
        @DisplayName("부트스트랩만 한 빈 DB에 코어, 사이트 순서로 스키마 변경을 적용한다")
        void migrate_bootstrappedEmptyDatabase_appliesCoreThenSite() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();

            // When
            MigrationReport report = database.migrate(List.of(), MigrationSettings.defaults());

            // Then
            assertThat(report.stages()).extracting(MigrationReport.Stage::name, MigrationReport.Stage::historyTable)
                    .containsExactly(tuple("core", "kasl.schema_history"), tuple("site", "site.flyway_schema_history"));
        }

        @Test
        @DisplayName("빈 DB에 처음 적용하면 코어의 첫 변경(V1)이 적용된 것으로 이력에 남는다")
        void migrate_bootstrappedEmptyDatabase_recordsCoreV1InHistory() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();

            // When
            database.migrate(List.of(), MigrationSettings.defaults());

            // Then
            String applied = queryString(database,
                    "SELECT count(*) FROM kasl.schema_history WHERE version = '1' AND success");
            assertThat(applied).isEqualTo("1");
        }

        @Test
        @DisplayName("이미 최신인 DB에 다시 실행하면 아무것도 적용하지 않고 성공한다")
        void migrate_calledTwice_appliesNothingSecondTime() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();
            database.migrate(List.of(), MigrationSettings.defaults());

            // When
            MigrationReport second = database.migrate(List.of(), MigrationSettings.defaults());

            // Then
            assertThat(second.migrationsExecuted()).isZero();
        }

        @Test
        @DisplayName("선택 모듈은 이름 순서가 아니라 등록한 순서 값대로 코어와 사이트 사이에서 실행한다")
        void migrate_modulesRegistered_runsBetweenCoreAndSiteInOrder() {
            // Given: alpha는 zeta의 테이블을 참조하므로 순서가 틀리면 실패한다
            KaslTestDatabase database = createBootstrappedDatabase();

            // When
            MigrationReport report = database.migrate(List.of(ALPHA, ZETA), MigrationSettings.defaults());

            // Then
            assertThat(report.stages()).extracting(MigrationReport.Stage::name)
                    .containsExactly("core", "zeta", "alpha", "site");
        }

        @Test
        @DisplayName("선택 모듈의 이력은 모듈마다 따로 kasl.schema_history_<모듈> 테이블에 남는다")
        void migrate_modulesRegistered_keepsHistoryPerModule() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();

            // When
            database.migrate(List.of(ALPHA, ZETA), MigrationSettings.defaults());

            // Then
            String alphaVersions = queryString(database,
                    "SELECT string_agg(version, ',' ORDER BY installed_rank) FROM kasl.schema_history_alpha"
                            + " WHERE success AND version <> '0'");
            assertThat(alphaVersions).isEqualTo("1,2");
        }

        @Test
        @DisplayName("site 스키마로 등록한 묶음은 테이블과 이력을 site 스키마에 두고, 이력 테이블은 보관 성격을 선언할 테이블로 세지 않는다")
        void migrate_siteSchemaModule_keepsTableAndHistoryInSite() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();

            // When
            MigrationReport report = database.migrate(List.of(createSample(KaslSchema.SITE)),
                    MigrationSettings.defaults());

            // Then
            assertThat(report.stages()).extracting(MigrationReport.Stage::name, MigrationReport.Stage::historyTable)
                    .containsExactly(tuple("core", "kasl.schema_history"),
                            tuple("test_sample", "site.schema_history_test_sample"),
                            tuple("site", "site.flyway_schema_history"));
            assertThat(RetentionTableCatalog.tables(JdbcClient.create(database.appDataSource())))
                    .contains("site.test_sample")
                    .noneMatch(table -> table.contains("schema_history"));
        }

        @Test
        @DisplayName("CREATE INDEX CONCURRENTLY만 든 파일은 트랜잭션 밖에서 실행돼 쓸 수 있는 인덱스가 만들어진다")
        void migrate_concurrentIndexScript_createsValidIndex() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();

            // When
            database.migrate(List.of(ALPHA, ZETA), MigrationSettings.defaults());

            // Then
            String valid = queryString(database,
                    "SELECT indisvalid FROM pg_index WHERE indexrelid = 'kasl.alpha_item_zeta_id_ix'::regclass");
            assertThat(valid).isEqualTo("true");
        }

        @Test
        @DisplayName("CONCURRENTLY가 든 파일은 문장 실행 한도보다 오래 걸려도 따로 둔 한도 안이면 색인을 끝까지 만든다")
        void migrate_concurrentIndexSlowerThanStatementTimeout_usesSeparateLimit() {
            // Given: 색인 만들기는 3초쯤 걸리고 문장 실행 한도는 1초다
            KaslTestDatabase database = createCoreMigratedDatabase();

            // When
            database.migrate(List.of(SLOWIX), createSettings(Duration.ofSeconds(1), Duration.ofSeconds(60)));

            // Then
            assertThat(queryString(database, SLOWIX_INDEX_VALID)).isEqualTo("true");
        }

        @Test
        @DisplayName("CONCURRENTLY가 든 파일이 한도에 걸려 취소되면 쓸 수 없는(INVALID) 색인과 이력의 실패 행이 남는다")
        void migrate_concurrentIndexCancelledByTimeout_leavesInvalidIndexAndFailedHistoryRow() {
            // Given
            KaslTestDatabase database = createCoreMigratedDatabase();

            // When
            assertThatThrownBy(
                    () -> database.migrate(List.of(SLOWIX),
                            createSettings(Duration.ofSeconds(60), Duration.ofSeconds(1))))
                    .hasStackTraceContaining("statement timeout");

            // Then
            assertThat(queryString(database, SLOWIX_INDEX_VALID)).isEqualTo("false");
            assertThat(queryString(database,
                    "SELECT string_agg(version || ':' || success, ',' ORDER BY installed_rank)"
                            + " FROM kasl.schema_history_slowix WHERE version <> '0'"))
                    .isEqualTo("1:true,2:false");
        }

        @Test
        @DisplayName("취소된 뒤에는 다시 실행해도 이력의 실패 행 때문에 거부되고, 남은 색인과 실패 행을 지우면 같은 파일이 그대로 적용된다")
        void migrate_afterDroppingInvalidIndexAndFailedRow_appliesSameScript() {
            // Given: 한도에 걸려 INVALID 색인이 남은 DB
            KaslTestDatabase database = createCoreMigratedDatabase();
            MigrationSettings enough = createSettings(Duration.ofSeconds(60), Duration.ofSeconds(60));
            assertThatThrownBy(
                    () -> database.migrate(List.of(SLOWIX),
                            createSettings(Duration.ofSeconds(60), Duration.ofSeconds(1))))
                    .hasStackTraceContaining("statement timeout");
            assertThatThrownBy(() -> database.migrate(List.of(SLOWIX), enough))
                    .hasStackTraceContaining("Detected failed migration to version 2");

            // When: 운영자가 migrator 계정으로 남은 색인과 이력의 실패 행을 지우고 다시 실행한다
            JdbcClient migrator = JdbcClient.create(database.migratorDataSource());
            migrator.sql("DROP INDEX CONCURRENTLY IF EXISTS kasl.slowix_item_wait_ix")
                    .update();
            migrator.sql("DELETE FROM kasl.schema_history_slowix WHERE NOT success")
                    .update();
            database.migrate(List.of(SLOWIX), enough);

            // Then
            assertThat(queryString(database, SLOWIX_INDEX_VALID)).isEqualTo("true");
        }

        @Test
        @DisplayName("스키마 변경을 실행하는 연결에는 잠금 대기 한도(기본 5초)가 걸려 있다")
        void migrate_defaultSettings_appliesLockTimeout() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();

            // When
            database.migrate(List.of(PROBE), MigrationSettings.defaults());

            // Then
            String lockTimeout = queryString(database, "SELECT lock_timeout FROM kasl.lock_probe");
            assertThat(lockTimeout).isEqualTo("5s");
        }

        @Test
        @DisplayName("스키마 변경을 실행하는 연결에는 문장 실행 한도(기본 60초)가 걸려 있다")
        void migrate_defaultSettings_appliesStatementTimeout() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();

            // When
            database.migrate(List.of(PROBE), MigrationSettings.defaults());

            // Then
            String statementTimeout = queryString(database, "SELECT statement_timeout FROM kasl.lock_probe");
            assertThat(statementTimeout).isEqualTo("1min");
        }

        @Test
        @DisplayName("점검 표시가 있는 변경을 허용하면 문장 실행 한도도 풀고 실행한다")
        void migrate_maintenanceScriptAllowed_runsWithoutStatementTimeout() {
            // Given
            KaslTestDatabase database = createCoreMigratedDatabase();
            MigrationSettings settings = new MigrationSettings(Duration.ofSeconds(5), Duration.ofSeconds(60), true,
                    null);

            // When
            database.migrate(List.of(MAINT), settings);

            // Then
            String statementTimeout = queryString(database, "SELECT statement_timeout FROM kasl.maint_probe");
            assertThat(statementTimeout).isEqualTo("0");
        }

        @Test
        @DisplayName("점검 표시가 있는 변경은 허용 설정이 없으면 거부하고 어느 파일인지 알린다")
        void migrate_maintenanceScriptNotAllowed_throwsWithScriptName() {
            // Given
            KaslTestDatabase database = createCoreMigratedDatabase();

            // When
            MaintenanceRequiredException exception = catchThrowableOfType(MaintenanceRequiredException.class,
                    () -> database.migrate(List.of(MAINT), MigrationSettings.defaults()));

            // Then
            assertThat(exception.scripts()).containsExactly("db/kasl-maint/V1__maint.sql");
        }

        @Test
        @DisplayName("점검 표시 때문에 거부할 때는 표시가 없는 변경도 적용하지 않는다")
        void migrate_maintenanceScriptNotAllowed_appliesNothing() {
            // Given
            KaslTestDatabase database = createCoreMigratedDatabase();

            // When
            MaintenanceRequiredException exception = catchThrowableOfType(MaintenanceRequiredException.class,
                    () -> database.migrate(List.of(PROBE, MAINT), MigrationSettings.defaults()));

            // Then
            String unapplied = queryString(database, "SELECT to_regclass('kasl.lock_probe') IS NULL");
            assertThat(exception).isNotNull();
            assertThat(unapplied).isEqualTo("true");
        }

        @Test
        @DisplayName("스키마 변경을 한 번도 적용하지 않은 DB에는 점검 표시가 있거나 표시가 없는 파일도 허용 설정 없이 적용하고, 잠금 대기 한도를 유지한다")
        void migrate_unusedDatabase_ignoresMarks() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();

            // When
            MigrationReport report = database.migrate(List.of(MAINT, NOREASON, PROBE), createCompatibleOnlySettings());

            // Then
            assertThat(report.maintenance()).isFalse();
            assertThat(queryString(database, "SELECT lock_timeout FROM kasl.maint_probe")).isEqualTo("5s");
        }

        @Test
        @DisplayName("점검 표시가 있는 변경을 허용하면 잠금 대기 한도를 풀고 실행한다")
        void migrate_maintenanceScriptAllowed_runsWithoutLockTimeout() {
            // Given
            KaslTestDatabase database = createCoreMigratedDatabase();
            MigrationSettings settings = new MigrationSettings(Duration.ofSeconds(5), Duration.ofSeconds(60), true,
                    null);

            // When
            database.migrate(List.of(MAINT), settings);

            // Then
            String lockTimeout = queryString(database, "SELECT lock_timeout FROM kasl.maint_probe");
            assertThat(lockTimeout).isEqualTo("0");
        }

        @Test
        @DisplayName("표시를 요구하면 이전 앱과 함께 동작한다는 표시와 이유가 있는 변경은 적용한다")
        void migrate_compatibilityMarkRequiredAndPresent_applies() {
            // Given
            KaslTestDatabase database = createCoreMigratedDatabase();

            // When
            MigrationReport report = database.migrate(List.of(COMPAT), createCompatibleOnlySettings());

            // Then
            assertThat(report.migrationsExecuted()).isEqualTo(1);
        }

        @Test
        @DisplayName("표시를 요구하면 표시가 없거나 이유가 없는 파일과 점검 표시가 있는 파일을 나누어 알리고, 표시가 있는 파일까지 아무것도 적용하지 않는다")
        void migrate_compatibilityMarkRequiredButMissing_appliesNothing() {
            // Given
            KaslTestDatabase database = createCoreMigratedDatabase();

            // When
            MaintenanceRequiredException exception = catchThrowableOfType(MaintenanceRequiredException.class,
                    () -> database.migrate(List.of(COMPAT, MAINT, NOREASON, PROBE), createCompatibleOnlySettings()));

            // Then
            assertThat(exception.scripts()).containsExactly("db/kasl-maint/V1__maint.sql");
            assertThat(exception.undeclaredScripts()).containsExactly("db/kasl-noreason/V1__noreason.sql",
                    "db/kasl-probe/V1__probe.sql");
            assertThat(exception).hasMessageContainingAll("V1__maint.sql", "V1__noreason.sql", "V1__probe.sql",
                    KaslMigrator.COMPATIBLE_MARKER);
            assertThat(queryString(database, "SELECT to_regclass('kasl.compat_probe') IS NULL")).isEqualTo("true");
        }

        @Test
        @DisplayName("표시를 요구해도 이미 적용한 파일의 표시는 확인하지 않는다")
        void migrate_compatibilityMarkRequiredNothingPending_succeeds() {
            // Given: 코어의 V1에는 표시가 없다
            KaslTestDatabase database = createCoreMigratedDatabase();

            // When
            MigrationReport report = database.migrate(List.of(), createCompatibleOnlySettings());

            // Then
            assertThat(report.migrationsExecuted()).isZero();
        }

        @Test
        @DisplayName("SELECT 1만 있는 선언 파일은 점검을 허용하면 적용한 것으로 이력에 남아 다음 실행부터 거부하지 않는다")
        void migrate_declarationOnlyScript_recordedOnce() {
            // Given
            KaslTestDatabase database = createCoreMigratedDatabase();
            assertThatThrownBy(() -> database.migrate(List.of(DECLARED), MigrationSettings.defaults()))
                    .isInstanceOf(MaintenanceRequiredException.class);

            // When
            database.migrate(List.of(DECLARED), new MigrationSettings(Duration.ofSeconds(5), Duration.ofSeconds(60),
                    true, null));

            // Then
            assertThat(database.migrate(List.of(DECLARED), createCompatibleOnlySettings())
                    .migrationsExecuted()).isZero();
            assertThat(queryString(database,
                    "SELECT count(*) FROM kasl.schema_history_declared WHERE version = '1' AND success"))
                    .isEqualTo("1");
        }

        @Test
        @DisplayName("부트스트랩 SQL을 실행하지 않은 DB에서는 무엇을 먼저 해야 하는지 알리고 실패한다")
        void migrate_notBootstrappedDatabase_throws() {
            // Given: 역할은 컨테이너 전체에 있지만 이 DB에는 스키마가 없다
            KaslTestDatabase database = KaslPostgres.shared()
                    .createEmptyDatabase();

            // When & Then
            assertThatThrownBy(() -> database.migrate(List.of(), MigrationSettings.defaults()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(KaslSchema.BOOTSTRAP_SQL);
        }

        @Test
        @DisplayName("접속한 DB 이름이 사이트 코드와 다르면 다른 사이트의 DB를 바꾸지 않도록 거부한다")
        void migrate_databaseNameDiffersFromSiteCode_throws() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();
            MigrationSettings settings = new MigrationSettings(Duration.ofSeconds(5), Duration.ofSeconds(60), false,
                    "othersite");

            // When & Then
            assertThatThrownBy(() -> database.migrate(List.of(), settings)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("othersite");
        }

        @Test
        @DisplayName("스키마 변경 뒤에도 app은 이력 테이블의 행을 지울 수 없다")
        void migrate_completed_appCannotWriteHistoryTable() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();
            database.migrate(List.of(), MigrationSettings.defaults());

            // When
            String state = Sql.state(database.appDataSource(), "DELETE FROM kasl.schema_history");

            // Then
            assertThat(state).isEqualTo(Sql.PERMISSION_DENIED);
        }

        @Test
        @DisplayName("app은 이력 테이블을 읽을 수는 있다")
        void migrate_completed_appCanReadHistoryTable() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();
            database.migrate(List.of(), MigrationSettings.defaults());

            // When
            String state = Sql.state(database.appDataSource(), "SELECT version FROM site.flyway_schema_history");

            // Then
            assertThat(state).isEqualTo(Sql.SUCCESS);
        }
    }

    /** 색인 동시 생성이 한도에 걸려 취소된 DB: INVALID 색인과 이력의 실패 행이 남아 있다. */
    private KaslTestDatabase createCancelledDatabase() {
        KaslTestDatabase database = createCoreMigratedDatabase();
        assertThatThrownBy(() -> database.migrate(List.of(SLOWIX),
                createSettings(Duration.ofSeconds(60), Duration.ofSeconds(1))))
                .hasStackTraceContaining("statement timeout");
        return database;
    }

    private static KaslMigrator createSlowixMigrator(KaslTestDatabase database) {
        return new KaslMigrator(database.migratorDataSource(), List.of(SLOWIX),
                createSettings(Duration.ofSeconds(60), Duration.ofSeconds(60)));
    }

    private static final String SLOWIX_FAILED_ROWS = "SELECT count(*) FROM kasl.schema_history_slowix WHERE NOT success";

    private static final String REPAIR_AUDIT_ROWS = "SELECT string_agg(action || ':' || COALESCE(detail ->> 'result', '-'),"
            + " ',' ORDER BY id) FROM kasl_audit.audit_log WHERE action LIKE 'db.migrate-repair.%'";

    @Nested
    @DisplayName("planRepair 테스트")
    class PlanRepairTest {

        @Test
        @DisplayName("취소된 색인 만들기의 계획은 실패 행 하나와 그 파일이 남긴 INVALID 색인을 지울 대상으로 둔다")
        void planRepair_cancelledConcurrentIndex_listsFailedRowAndInvalidIndex() {
            // Given
            KaslTestDatabase database = createCancelledDatabase();

            // When
            MigrationRepairPlan plan = createSlowixMigrator(database).planRepair();

            // Then
            assertThat(plan.failures()).extracting(MigrationRepairPlan.Failure::historyTable,
                    MigrationRepairPlan.Failure::version, MigrationRepairPlan.Failure::script,
                    MigrationRepairPlan.Failure::dropIndexes, MigrationRepairPlan.Failure::keptIndexes)
                    .containsExactly(tuple("kasl.schema_history_slowix", "2", "V2__slowix_index.sql",
                            List.of("kasl.slowix_item_wait_ix"), List.of()));
        }

        @Test
        @DisplayName("계획만 만들 때는 색인도 이력도 바꾸지 않는다")
        void planRepair_cancelledConcurrentIndex_changesNothing() {
            // Given
            KaslTestDatabase database = createCancelledDatabase();

            // When
            createSlowixMigrator(database).planRepair();

            // Then
            assertThat(List.of(queryString(database, SLOWIX_INDEX_VALID), queryString(database, SLOWIX_FAILED_ROWS)))
                    .containsExactly("false", "1");
        }

        @Test
        @DisplayName("실패한 파일이 만든 것이 아닌 INVALID 색인은 지울 대상에 넣지 않고 따로 알린다")
        void planRepair_otherInvalidIndex_reportedButNotDropped() {
            // Given
            KaslTestDatabase database = createCancelledDatabase();
            JdbcClient superuser = JdbcClient.create(database.superuserDataSource());
            superuser.sql("CREATE INDEX slowix_other_ix ON kasl.slowix_item (id)")
                    .update();
            superuser.sql("UPDATE pg_index SET indisvalid = false WHERE indexrelid = 'kasl.slowix_other_ix'::regclass")
                    .update();

            // When
            MigrationRepairPlan plan = createSlowixMigrator(database).planRepair();

            // Then
            assertThat(List.of(plan.otherInvalidIndexes(), plan.failures()
                    .get(0)
                    .dropIndexes()))
                    .containsExactly(List.of("kasl.slowix_other_ix"), List.of("kasl.slowix_item_wait_ix"));
        }

        @Test
        @DisplayName("실패 행이 없으면 계획이 비어 있다")
        void planRepair_noFailedRow_empty() {
            // Given
            KaslTestDatabase database = createCoreMigratedDatabase();

            // When
            MigrationRepairPlan plan = createSlowixMigrator(database).planRepair();

            // Then
            assertThat(plan.isEmpty()).isTrue();
        }
    }

    @Nested
    @DisplayName("repair 테스트")
    class RepairTest {

        @Test
        @DisplayName("정리하면 INVALID 색인과 실패 행이 지워지고, 같은 파일을 다시 실행해 쓸 수 있는 색인이 만들어진다")
        void repair_cancelledConcurrentIndex_allowsSameScriptAgain() {
            // Given
            KaslTestDatabase database = createCancelledDatabase();
            KaslMigrator migrator = createSlowixMigrator(database);

            // When
            migrator.repair("시험: 한도에 걸린 색인 만들기");
            String afterRepair = queryString(database, SLOWIX_INDEX_VALID) + "/"
                    + queryString(database, SLOWIX_FAILED_ROWS);
            migrator.migrate();

            // Then
            assertThat(List.of(afterRepair, queryString(database, SLOWIX_INDEX_VALID))).containsExactly("none/0",
                    "true");
        }

        @Test
        @DisplayName("정리의 시작과 끝을 감사 로그에 남긴다(시작에는 사유와 계획, 끝에는 결과)")
        void repair_cancelledConcurrentIndex_recordsStartAndFinish() {
            // Given
            KaslTestDatabase database = createCancelledDatabase();

            // When
            createSlowixMigrator(database).repair("시험: 감사 로그");

            // Then
            assertThat(List.of(queryString(database, REPAIR_AUDIT_ROWS), queryString(database,
                    "SELECT detail ->> 'reason' FROM kasl_audit.audit_log WHERE action = 'db.migrate-repair.start'")))
                    .containsExactly("db.migrate-repair.start:-,db.migrate-repair.finish:done", "시험: 감사 로그");
        }

        @Test
        @DisplayName("쓸 수 있는(VALID) 색인과 다른 파일의 INVALID 색인, 실패하지 않은 이력 행은 그대로 둔다")
        void repair_otherObjects_untouched() {
            // Given
            KaslTestDatabase database = createCancelledDatabase();
            JdbcClient superuser = JdbcClient.create(database.superuserDataSource());
            superuser.sql("CREATE INDEX slowix_other_ix ON kasl.slowix_item (id)")
                    .update();
            superuser.sql("UPDATE pg_index SET indisvalid = false WHERE indexrelid = 'kasl.slowix_other_ix'::regclass")
                    .update();

            // When
            createSlowixMigrator(database).repair("시험: 다른 것은 그대로");

            // Then
            assertThat(List.of(queryString(database,
                    "SELECT COALESCE((SELECT indisvalid::text FROM pg_index WHERE indexrelid = to_regclass('kasl.slowix_other_ix')), 'none')"),
                    queryString(database, "SELECT string_agg(version || ':' || success, ',' ORDER BY installed_rank)"
                            + " FROM kasl.schema_history_slowix WHERE version <> '0'")))
                    .containsExactly("false", "1:true");
        }

        @Test
        @DisplayName("실패 행이 없으면 아무것도 하지 않고 감사 로그에도 남기지 않는다")
        void repair_noFailedRow_recordsNothing() {
            // Given
            KaslTestDatabase database = createCoreMigratedDatabase();

            // When
            createSlowixMigrator(database).repair("시험: 할 일 없음");

            // Then
            assertThat(queryString(database, REPAIR_AUDIT_ROWS)).isEqualTo("null");
        }
    }

    @Nested
    @DisplayName("생성자 테스트")
    class ConstructorTest {

        @Test
        @DisplayName("이름이 같은 모듈이 두 번 등록되면 이력 테이블이 겹치므로 거부한다")
        void constructor_duplicateModuleName_throws() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();
            List<ModuleMigration> modules = List.of(ModuleMigration.of("board", 10), ModuleMigration.of("board", 20));

            // When & Then
            assertThatThrownBy(
                    () -> new KaslMigrator(database.migratorDataSource(), modules, MigrationSettings.defaults()))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("테이블 이름에 넣을 수 없는 모듈 이름은 거부한다")
        void constructor_invalidModuleName_throws() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();
            List<ModuleMigration> modules = List.of(ModuleMigration.of("Board; DROP", 10));

            // When & Then
            assertThatThrownBy(
                    () -> new KaslMigrator(database.migratorDataSource(), modules, MigrationSettings.defaults()))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("kasl과 site가 아닌 스키마로 등록한 모듈은 거부한다")
        void constructor_otherSchema_throws() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();
            List<ModuleMigration> modules = List.of(createSample(KaslSchema.KASL_AUDIT));

            // When & Then
            assertThatThrownBy(
                    () -> new KaslMigrator(database.migratorDataSource(), modules, MigrationSettings.defaults()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("test_sample");
        }
    }
}
