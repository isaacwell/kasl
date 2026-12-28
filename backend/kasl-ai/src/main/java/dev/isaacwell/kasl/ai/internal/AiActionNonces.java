package dev.isaacwell.kasl.ai.internal;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 확인 카드의 일회용 번호({@code kasl.ai_action_nonce}). 카드는 서명된 대화 안에 있으므로 브라우저가 지난 대화를 다시 보내면 같은 카드가 또 [실행]될 수 있다: 실행·거절할 때 번호를
 * 적어 두 번째부터는 받지 않는다. 줄은 카드의 유효 시간까지만 필요하다(그 뒤에는 카드 자체를 받지 않는다).
 */
public class AiActionNonces {

    private final JdbcClient jdbcClient;

    private final TransactionTemplate newTransaction;

    private final Clock clock;

    public AiActionNonces(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    /**
     * 번호를 쓴다.
     *
     * @param expiresAt
     *            카드의 유효 시간의 끝(이때까지 줄을 둔다)
     * @return 처음 쓰는 번호면 참, 이미 쓴 번호면 거짓
     */
    public boolean consume(String nonce, Instant expiresAt) {
        Integer inserted = newTransaction.execute(status -> jdbcClient.sql("""
                INSERT INTO kasl.ai_action_nonce (nonce, expires_at) VALUES (:nonce, :expiresAt)
                ON CONFLICT (nonce) DO NOTHING
                """)
                .param("nonce", nonce)
                .param("expiresAt", Timestamp.from(expiresAt))
                .update());
        return inserted != null && inserted == 1;
    }

    /**
     * 유효 시간이 지난 번호를 지운다.
     *
     * @return 지운 수
     */
    public int purgeExpired() {
        Integer purged = newTransaction.execute(status -> jdbcClient.sql(
                "DELETE FROM kasl.ai_action_nonce WHERE expires_at < :now")
                .param("now", Timestamp.from(clock.instant()))
                .update());
        return purged == null ? 0 : purged;
    }
}
