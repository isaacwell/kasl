package dev.isaacwell.kasl.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.audit.internal.AuditSeal;
import dev.isaacwell.kasl.audit.internal.AuditSealFailedException;
import dev.isaacwell.kasl.audit.internal.AuditSeals;
import dev.isaacwell.kasl.audit.internal.CoreAuditAction;
import dev.isaacwell.kasl.audit.internal.SealVerification;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.db.SchemaInspector;
import dev.isaacwell.kasl.db.SchemaViolation;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

@KaslIntegrationTest(classes = TestApplication.class)
class AuditSealsTest {

    private static final String PERMISSION_DENIED = "42501";

    private static final String INVALID_PARAMETER = "22023";

    private static final String INSERT_SQL = """
            INSERT INTO kasl_audit.audit_log (actor_type, channel, action, target_id)
            VALUES ('SYSTEM', 'SYSTEM', 'test.action', :targetId)
            """;

    @Autowired
    private AuditSeals seals;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void cleanUp() {
        database().truncateAll();
    }

    private static KaslTestDatabase database() {
        return KaslPostgres.shared()
                .database();
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(database().superuserDataSource());
    }

    private void insertRow(String targetId) {
        jdbcClient.sql(INSERT_SQL)
                .param("targetId", targetId)
                .update();
    }

    /** 잠금을 0.2초만 기다리는 봉인기. 기록 중인 트랜잭션이 있을 때의 동작을 빨리 확인한다. */
    private AuditSeals createImpatientSeals() {
        return new AuditSeals(jdbcClient, transactionManager, auditLog, Duration.ofMillis(200));
    }

    /** 커밋하지 않은 기록 한 행을 가진 연결. */
    private static Connection openConnectionWithUncommittedRow(String targetId) throws SQLException {
        Connection connection = database().appDataSource()
                .getConnection();
        connection.setAutoCommit(false);
        try (Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO kasl_audit.audit_log (actor_type, channel, action, target_id)"
                    + " VALUES ('SYSTEM', 'SYSTEM', 'test.action', '" + targetId + "')");
        }
        return connection;
    }

    /** 지금까지의 행을 4년 전 기록으로 바꾸고 봉인한 뒤, 봉인 시각도 4년 전으로 바꾼다. */
    private AuditSeal sealAsFourYearsOld() {
        superuser().sql("UPDATE kasl_audit.audit_log SET occurred_at = now() - interval '4 years'"
                + " WHERE id > (SELECT COALESCE(max(to_id), 0) FROM kasl_audit.audit_seal)")
                .update();
        AuditSeal seal = seals.seal()
                .orElseThrow();
        superuser().sql("UPDATE kasl_audit.audit_seal SET sealed_at = now() - interval '4 years' WHERE seq = :seq")
                .param("seq", seal.seq())
                .update();
        return seal;
    }

    private static String sqlState(DataSource dataSource, String sql) {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute(sql);
            return "00000";
        } catch (SQLException e) {
            return e.getSQLState();
        }
    }

    private static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(input);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Nested
    @DisplayName("seal 테스트")
    class SealTest {

        @Test
        @DisplayName("봉인할 기록이 없으면 아무것도 하지 않는다")
        void seal_noRows_returnsEmpty() {
            // Given
            // 감사 로그가 비어 있다.

            // When
            Optional<AuditSeal> seal = seals.seal();

            // Then
            assertThat(seal).isEmpty();
        }

        @Test
        @DisplayName("직전 봉인 이후 새 기록이 없으면 봉인을 더 만들지 않는다")
        void seal_noNewRowsSinceLastSeal_returnsEmpty() {
            // Given
            insertRow("a");
            seals.seal();

            // When
            Optional<AuditSeal> second = seals.seal();

            // Then
            assertThat(second).isEmpty();
        }

        @Test
        @DisplayName("첫 봉인은 처음부터 지금의 최대 id까지를 묶는다")
        void seal_firstSeal_coversAllRows() {
            // Given
            insertRow("a");
            insertRow("b");
            insertRow("c");

            // When
            AuditSeal seal = seals.seal()
                    .orElseThrow();

            // Then
            assertThat(seal).extracting(AuditSeal::fromId, AuditSeal::toId, AuditSeal::rowCount)
                    .containsExactly(1L, 3L, 3L);
        }

        @Test
        @DisplayName("다음 봉인은 직전 봉인의 마지막 id 바로 다음부터 묶는다")
        void seal_secondSeal_startsAfterPreviousSeal() {
            // Given
            insertRow("a");
            insertRow("b");
            seals.seal();
            insertRow("c");

            // When
            AuditSeal second = seals.seal()
                    .orElseThrow();

            // Then
            assertThat(second).extracting(AuditSeal::fromId, AuditSeal::toId, AuditSeal::rowCount)
                    .containsExactly(3L, 3L, 1L);
        }

        @Test
        @DisplayName("봉인 값은 문서에 적은 형식 버전 1의 직렬화로 계산한 SHA-256이다")
        void seal_singleRow_hashFollowsFormatVersionOne() {
            // Given
            superuser().sql("""
                    INSERT INTO kasl_audit.audit_log (actor_type, actor_id, actor_name, channel, action,
                                                      target_type, target_id, detail, ip, user_agent)
                    VALUES ('ADMIN', 7, 'admin1', 'UI', 'test.action', 'notice', '12',
                            '{"k": "v"}', '203.0.113.7', 'UA')
                    """)
                    .update();
            Timestamp occurredAt = superuser().sql("SELECT occurred_at FROM kasl_audit.audit_log WHERE id = 1")
                    .query(Timestamp.class)
                    .single();
            String time = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'")
                    .withZone(ZoneOffset.UTC)
                    .format(occurredAt.toInstant());
            String line = "[1, \"" + time + "\", \"ADMIN\", 7, \"admin1\", \"UI\", \"test.action\", \"notice\","
                    + " \"12\", null, null, {\"k\": \"v\"}, \"203.0.113.7/32\", \"UA\"]";
            String expected = HexFormat.of()
                    .formatHex(sha256(sha256(line.getBytes(StandardCharsets.UTF_8))));

            // When
            AuditSeal seal = seals.seal()
                    .orElseThrow();

            // Then
            assertThat(seal).extracting(AuditSeal::hash, AuditSeal::formatVersion)
                    .containsExactly(expected, 1);
        }

        @Test
        @DisplayName("커밋하지 않은 기록 트랜잭션이 있으면 그 행을 건너뛰어 봉인하지 않고 잠금 대기 한도 뒤에 실패한다")
        void seal_openTransactionHoldsUncommittedRow_failsInsteadOfSkipping() throws SQLException {
            // Given
            AuditSeals impatient = createImpatientSeals();
            try (Connection open = openConnectionWithUncommittedRow("slow")) {
                insertRow("fast");

                // When & Then
                assertThatThrownBy(impatient::seal).isInstanceOf(AuditSealFailedException.class);
                open.rollback();
            }
        }

        @Test
        @DisplayName("봉인이 실패한 동안에는 봉인 행이 만들어지지 않는다")
        void seal_openTransactionHoldsUncommittedRow_createsNoSeal() throws SQLException {
            // Given
            AuditSeals impatient = createImpatientSeals();
            try (Connection open = openConnectionWithUncommittedRow("slow")) {
                insertRow("fast");

                // When
                try {
                    impatient.seal();
                } catch (AuditSealFailedException e) {
                    // 기대한 실패
                }
                open.rollback();
            }

            // Then
            assertThat(seals.findAll()).isEmpty();
        }

        @Test
        @DisplayName("오래 열려 있던 트랜잭션이 커밋된 뒤의 봉인에는 먼저 받은 작은 id의 행도 들어간다")
        void seal_afterSlowTransactionCommits_includesEarlierId() throws SQLException {
            // Given
            AuditSeals impatient = createImpatientSeals();
            try (Connection open = openConnectionWithUncommittedRow("slow")) {
                insertRow("fast");
                try {
                    impatient.seal();
                } catch (AuditSealFailedException e) {
                    // 기대한 실패: 아직 커밋 전
                }
                open.commit();
            }

            // When
            AuditSeal seal = impatient.seal()
                    .orElseThrow();

            // Then
            assertThat(seal).extracting(AuditSeal::fromId, AuditSeal::toId, AuditSeal::rowCount)
                    .containsExactly(1L, 2L, 2L);
        }

        @Test
        @DisplayName("롤백으로 id가 비어도 범위는 빈틈없이 이어지고 행 수는 실제 행만 센다")
        void seal_rolledBackIdGap_countsOnlyExistingRows() throws SQLException {
            // Given
            try (Connection open = openConnectionWithUncommittedRow("rolled-back")) {
                open.rollback();
            }
            insertRow("kept");

            // When
            AuditSeal seal = seals.seal()
                    .orElseThrow();

            // Then
            assertThat(seal).extracting(AuditSeal::fromId, AuditSeal::toId, AuditSeal::rowCount)
                    .containsExactly(1L, 2L, 1L);
        }
    }

    @Nested
    @DisplayName("verify 테스트")
    class VerifyTest {

        @Test
        @DisplayName("봉인 뒤 고치지 않은 기록은 검증을 통과한다")
        void verify_untouchedRows_returnsOk() {
            // Given
            insertRow("a");
            insertRow("b");
            AuditSeal seal = seals.seal()
                    .orElseThrow();

            // When
            SealVerification result = seals.verify(seal.seq());

            // Then
            assertThat(result).isEqualTo(SealVerification.OK);
        }

        @ParameterizedTest
        @ValueSource(strings = {"UPDATE kasl_audit.audit_log SET target_id = 'changed' WHERE id = 1",
                "UPDATE kasl_audit.audit_log SET occurred_at = occurred_at - interval '1 day' WHERE id = 2",
                "UPDATE kasl_audit.audit_log SET detail = '{\"x\": 1}' WHERE id = 2",
                "DELETE FROM kasl_audit.audit_log WHERE id = 1",
                "INSERT INTO kasl_audit.audit_log (id, actor_type, channel, action) OVERRIDING SYSTEM VALUE"
                        + " VALUES (2, 'SYSTEM', 'SYSTEM', 'forged')"})
        @DisplayName("봉인 뒤 superuser가 행을 고치거나 지우거나 빈 id에 끼워 넣으면 검증이 잡아낸다")
        void verify_rowTamperedAfterSeal_returnsMismatch(String tamper) {
            // Given
            insertRow("a");
            if (tamper.startsWith("INSERT")) {
                superuser().sql("ALTER TABLE kasl_audit.audit_log ALTER COLUMN id RESTART WITH 3")
                        .update();
            } else {
                insertRow("b");
            }
            insertRow("c");
            AuditSeal seal = seals.seal()
                    .orElseThrow();
            superuser().sql(tamper)
                    .update();

            // When
            SealVerification result = seals.verify(seal.seq());

            // Then
            assertThat(result).isEqualTo(SealVerification.MISMATCH);
        }

        @Test
        @DisplayName("없는 순번을 검증하면 없다고 알려 준다")
        void verify_unknownSeq_returnsNotFound() {
            // Given
            long unknownSeq = 99;

            // When
            SealVerification result = seals.verify(unknownSeq);

            // Then
            assertThat(result).isEqualTo(SealVerification.NOT_FOUND);
        }

        @Test
        @DisplayName("파기한 봉인은 변조가 아니라 파기됨으로 알려 준다")
        void verify_purgedSeal_returnsPurged() {
            // Given
            insertRow("old");
            AuditSeal old = sealAsFourYearsOld();
            seals.purgeExpired();

            // When
            SealVerification result = seals.verify(old.seq());

            // Then
            assertThat(result).isEqualTo(SealVerification.PURGED);
        }
    }

    @Nested
    @DisplayName("findMismatched 테스트")
    class FindMismatchedTest {

        @Test
        @DisplayName("여러 봉인 가운데 값이 달라진 봉인의 순번만 돌려준다")
        void findMismatched_oneOfTwoSealsTampered_returnsThatSeq() {
            // Given
            insertRow("a");
            seals.seal();
            insertRow("b");
            AuditSeal second = seals.seal()
                    .orElseThrow();
            superuser().sql("UPDATE kasl_audit.audit_log SET action = 'changed' WHERE id = 2")
                    .update();

            // When
            List<Long> mismatched = seals.findMismatched();

            // Then
            assertThat(mismatched).containsExactly(second.seq());
        }
    }

    @Nested
    @DisplayName("purgeExpired 테스트")
    class PurgeExpiredTest {

        @Test
        @DisplayName("모든 행이 3년을 넘긴 봉인의 행만 지우고 최근 봉인의 행은 남긴다")
        void purgeExpired_oldAndRecentSeals_deletesOnlyOldSealRows() {
            // Given
            insertRow("old-1");
            insertRow("old-2");
            sealAsFourYearsOld();
            insertRow("recent");
            seals.seal();

            // When
            seals.purgeExpired();

            // Then
            List<@Nullable String> remaining = jdbcClient
                    .sql("SELECT target_id FROM kasl_audit.audit_log WHERE action = 'test.action' ORDER BY id")
                    .query(String.class)
                    .list();
            assertThat(remaining).containsExactly("recent");
        }

        @Test
        @DisplayName("파기한 봉인의 순번을 돌려주고 봉인 행에 파기 시각을 남긴다")
        void purgeExpired_oldSeal_marksSealPurged() {
            // Given
            insertRow("old");
            AuditSeal old = sealAsFourYearsOld();

            // When
            List<Long> purged = seals.purgeExpired();

            // Then
            assertThat(purged).containsExactly(old.seq());
            assertThat(seals.findBySeq(old.seq())
                    .orElseThrow()
                    .purgedAt()).isNotNull();
        }

        @Test
        @DisplayName("3년이 안 된 봉인은 건드리지 않는다")
        void purgeExpired_recentSeal_deletesNothing() {
            // Given
            insertRow("recent");
            seals.seal();

            // When
            List<Long> purged = seals.purgeExpired();

            // Then
            assertThat(purged).isEmpty();
        }

        @Test
        @DisplayName("봉인 단위에 3년이 안 된 행이 하나라도 있으면 그 단위는 통째로 남긴다")
        void purgeExpired_sealWithOneRecentRow_keepsWholeUnit() {
            // Given
            insertRow("old");
            superuser().sql("UPDATE kasl_audit.audit_log SET occurred_at = now() - interval '4 years'")
                    .update();
            insertRow("recent");
            AuditSeal mixed = seals.seal()
                    .orElseThrow();
            superuser().sql("UPDATE kasl_audit.audit_seal SET sealed_at = now() - interval '4 years'")
                    .update();

            // When
            seals.purgeExpired();

            // Then
            assertThat(seals.verify(mixed.seq())).isEqualTo(SealVerification.OK);
        }

        @Test
        @DisplayName("아직 봉인하지 않은 행은 3년을 넘겼어도 지우지 않는다")
        void purgeExpired_unsealedOldRows_deletesNothing() {
            // Given
            insertRow("old-unsealed");
            superuser().sql("UPDATE kasl_audit.audit_log SET occurred_at = now() - interval '4 years'")
                    .update();

            // When
            seals.purgeExpired();

            // Then
            assertThat(auditLog.count(AuditLogQuery.all())).isEqualTo(1);
        }

        @Test
        @DisplayName("파기한 사실이 감사 로그에 봉인 순번과 지운 행 수로 남는다")
        void purgeExpired_oldSeal_recordsPurgeInAuditLog() {
            // Given
            insertRow("old-1");
            insertRow("old-2");
            AuditSeal old = sealAsFourYearsOld();

            // When
            seals.purgeExpired();

            // Then
            AuditRecord record = auditLog.find(AuditLogQuery.builder()
                    .action(CoreAuditAction.AUDIT_PURGE)
                    .build(), Pageable.unpaged())
                    .getContent()
                    .get(0);
            assertThat(record.detail()).containsEntry("seals", List.of((int) old.seq()))
                    .containsEntry("rows", 2);
        }

        @Test
        @DisplayName("앱이 DB 함수를 직접 불러 3년보다 짧은 기간으로 파기하려 하면 함수가 거부한다")
        void purge_retentionShorterThanFloor_rejectedByFunction() {
            // Given
            insertRow("old");
            sealAsFourYearsOld();

            // When
            String state = sqlState(database().appDataSource(),
                    "SELECT * FROM kasl_audit.purge(interval '2 years 11 months')");

            // Then
            assertThat(state).isEqualTo(INVALID_PARAMETER);
        }

        @Test
        @DisplayName("기간을 비워(null) 불러도 함수가 거부한다")
        void purge_nullRetention_rejectedByFunction() {
            // Given
            String sql = "SELECT * FROM kasl_audit.purge(NULL)";

            // When
            String state = sqlState(database().appDataSource(), sql);

            // Then
            assertThat(state).isEqualTo(INVALID_PARAMETER);
        }

        @Test
        @DisplayName("DB 함수의 하한은 ComplianceDefaults의 감사 로그 보관 기간과 같다")
        void purge_retentionEqualToComplianceDefault_accepted() {
            // Given
            String sql = "SELECT * FROM kasl_audit.purge(interval '" + ComplianceDefaults.AUDIT_LOG_RETENTION + "')";

            // When
            String state = sqlState(database().appDataSource(), sql);

            // Then
            assertThat(state).isEqualTo("00000");
        }
    }

    @Nested
    @DisplayName("함수 권한 테스트")
    class FunctionPrivilegeTest {

        @ParameterizedTest
        @ValueSource(strings = {
                "CREATE OR REPLACE FUNCTION kasl_audit.seal(p_lock_timeout_ms integer DEFAULT 5000) RETURNS bigint"
                        + " LANGUAGE sql AS 'SELECT NULL::bigint'",
                "CREATE OR REPLACE FUNCTION kasl_audit.purge(p_retention interval)"
                        + " RETURNS TABLE (seal_seq bigint, deleted_rows bigint) LANGUAGE sql"
                        + " AS 'SELECT NULL::bigint, NULL::bigint'",
                "ALTER FUNCTION kasl_audit.purge(interval) RESET search_path",
                "ALTER FUNCTION kasl_audit.verify_seal(bigint) OWNER TO app",
                "DROP FUNCTION kasl_audit.seal(integer)"})
        @DisplayName("app은 봉인·파기·검증 함수의 본문이나 설정을 바꾸거나 지울 수 없다")
        void alterFunction_asApp_denied(String sql) {
            // Given
            DataSource app = database().appDataSource();

            // When
            String state = sqlState(app, sql);

            // Then
            assertThat(state).isEqualTo(PERMISSION_DENIED);
        }

        @Test
        @DisplayName("app은 봉인 값 계산 함수를 직접 부를 수 없다")
        void sealHash_asApp_denied() {
            // Given
            String sql = "SELECT * FROM kasl_audit.seal_hash(1, 10, 1)";

            // When
            String state = sqlState(database().appDataSource(), sql);

            // Then
            assertThat(state).isEqualTo(PERMISSION_DENIED);
        }

        @Test
        @DisplayName("봉인한 뒤에도 app은 봉인 테이블을 직접 고칠 수 없다")
        void updateSeal_asApp_denied() {
            // Given
            insertRow("a");
            seals.seal();

            // When
            String state = sqlState(database().appDataSource(), "UPDATE kasl_audit.audit_seal SET hash = '\\x00'");

            // Then
            assertThat(state).isEqualTo(PERMISSION_DENIED);
        }

        @Test
        @DisplayName("코어 스키마 변경을 모두 적용한 DB는 스키마 검사에서 위반이 없다")
        void inspect_afterCoreMigrations_noViolations() {
            // Given
            SchemaInspector inspector = new SchemaInspector(database().superuserDataSource());

            // When
            List<SchemaViolation> violations = inspector.inspect();

            // Then
            assertThat(violations).isEmpty();
        }
    }
}
