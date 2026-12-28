package dev.isaacwell.kasl.audit.internal;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 감사 로그 봉인 저장소 ({@code kasl_audit.audit_seal}과 {@code SECURITY DEFINER} 함수
 * {@code seal}·{@code verify_seal}·{@code purge}). 트랜잭션과 다시 시도는 {@code AuditSeals}가 한다.
 */
public class AuditSealRepository {

    /** 잠금을 얻지 못했을 때 PostgreSQL이 돌려주는 SQLSTATE(lock_not_available). */
    static final String LOCK_NOT_AVAILABLE = "55P03";

    private static final String SEAL_COLUMNS = """
            SELECT s.seq, s.from_id, s.to_id, s.row_count, s.hash, s.format_version, s.sealed_at, s.purged_at
              FROM kasl_audit.audit_seal s
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     */
    public AuditSealRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 직전 봉인 이후의 기록을 봉인한다({@code kasl_audit.seal}).
     *
     * @param lockTimeoutMs
     *            감사 테이블 잠금을 기다리는 한도(밀리초)
     * @return 새 봉인의 순번. 봉인할 기록이 없었으면 0
     */
    public long seal(int lockTimeoutMs) {
        Long seq = jdbcClient.sql("SELECT COALESCE(kasl_audit.seal(:lockTimeoutMs), 0)")
                .param("lockTimeoutMs", lockTimeoutMs)
                .query(Long.class)
                .single();
        return seq == null ? 0 : seq;
    }

    /** 봉인 하나의 값을 다시 계산해 본 결과({@code kasl_audit.verify_seal}, {@code SealVerification}의 이름). */
    public @Nullable String verify(long seq) {
        return jdbcClient.sql("SELECT kasl_audit.verify_seal(:seq)")
                .param("seq", seq)
                .query(String.class)
                .single();
    }

    /**
     * 보관 기간이 지난 기록을 봉인 단위로 파기한다({@code kasl_audit.purge}). 하한은 DB 함수가 강제한다.
     *
     * @param retention
     *            보관 기간(ISO-8601 기간 글)
     * @return 파기한 봉인마다 {@code [순번, 지운 행 수]}
     */
    public List<long[]> purge(String retention) {
        return jdbcClient.sql("SELECT seal_seq, deleted_rows FROM kasl_audit.purge(CAST(:retention AS interval))")
                .param("retention", retention)
                .query((result, rowNumber) -> new long[]{result.getLong(1), result.getLong(2)})
                .list();
    }

    /** 모든 봉인을 순번 순서로 읽는다(파기한 봉인 포함). */
    public List<AuditSeal> findAll() {
        return jdbcClient.sql(SEAL_COLUMNS + " ORDER BY s.seq")
                .query(AuditSealRepository::mapSeal)
                .list();
    }

    /** 순번으로 봉인을 찾는다. */
    public Optional<AuditSeal> findBySeq(long seq) {
        return jdbcClient.sql(SEAL_COLUMNS + " WHERE s.seq = :seq")
                .param("seq", seq)
                .query(AuditSealRepository::mapSeal)
                .optional();
    }

    /** 봉인이 한도 안에 잠금을 얻지 못해 실패했는지. */
    public static boolean isLockTimeout(DataAccessException e) {
        Throwable cause = e;
        while (cause != null) {
            if (cause instanceof SQLException sqlException
                    && LOCK_NOT_AVAILABLE.equals(sqlException.getSQLState())) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private static AuditSeal mapSeal(ResultSet result, int rowNumber) throws SQLException {
        Timestamp purgedAt = result.getTimestamp("purged_at");
        return new AuditSeal(result.getLong("seq"), result.getLong("from_id"), result.getLong("to_id"),
                result.getLong("row_count"), HexFormat.of()
                        .formatHex(result.getBytes("hash")),
                result.getInt("format_version"),
                result.getTimestamp("sealed_at")
                        .toInstant(),
                purgedAt == null ? null : purgedAt.toInstant());
    }
}
