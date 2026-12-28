package dev.isaacwell.kasl.auth.internal;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 관리자 복구 코드 저장소 ({@code kasl.admin_recovery_code}). 코드 만들기와 대조는 {@code AdminRecoveryCodes}가 한다.
 */
public class AdminRecoveryCodeRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public AdminRecoveryCodeRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 계정의 쓰지 않은 코드 수. */
    public int countUnused(long adminUserId) {
        return jdbcClient
                .sql("SELECT count(*) FROM kasl.admin_recovery_code WHERE admin_user_id = :id AND used_at IS NULL")
                .param("id", adminUserId)
                .query(Integer.class)
                .single();
    }

    /** 계정의 쓰지 않은 코드. */
    public List<StoredCode> unused(long adminUserId) {
        return jdbcClient.sql("""
                SELECT id, batch_id, code_sealed FROM kasl.admin_recovery_code
                 WHERE admin_user_id = :id AND used_at IS NULL
                """)
                .param("id", adminUserId)
                .query((result, rowNumber) -> new StoredCode(result.getLong(1), result.getObject(2, UUID.class), result
                        .getString(3)))
                .list();
    }

    /**
     * 계정의 코드를 모두 지운다.
     *
     * @return 지운 수
     */
    public int deleteAll(long adminUserId) {
        return jdbcClient.sql("DELETE FROM kasl.admin_recovery_code WHERE admin_user_id = :id")
                .param("id", adminUserId)
                .update();
    }

    /** 코드 하나를 넣는다. */
    public void insert(long adminUserId, String sealed, UUID batch, Timestamp now) {
        jdbcClient.sql("""
                INSERT INTO kasl.admin_recovery_code (admin_user_id, code_sealed, batch_id, created_at)
                VALUES (:userId, :sealed, :batch, :now)
                """)
                .param("userId", adminUserId)
                .param("sealed", sealed)
                .param("batch", batch)
                .param("now", now)
                .update();
    }

    /**
     * 쓰지 않은 코드 하나를 사용 처리한다.
     *
     * @return 바꾼 행 수(0이면 이미 썼거나 무효가 된 코드)
     */
    public int markUsed(long adminUserId, long codeId, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.admin_recovery_code
                   SET used_at = :now
                 WHERE id = :id AND admin_user_id = :userId AND used_at IS NULL
                """)
                .param("now", Timestamp.from(now))
                .param("id", codeId)
                .param("userId", adminUserId)
                .update();
    }

    /**
     * 저장된 코드.
     *
     * @param batch
     *            함께 발급한 묶음
     * @param sealed
     *            코드의 해시를 잠근 값
     */
    public record StoredCode(long id, UUID batch, String sealed) {
    }
}
