package dev.isaacwell.kasl.inbound.internal;

import dev.isaacwell.kasl.inbound.InboundMessage;
import dev.isaacwell.kasl.inbound.internal.InboundAdmission.Outcome;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 처리한 이벤트의 저장소({@code kasl.inbound_event}).
 */
public class InboundEventRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public InboundEventRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 이벤트를 기록한다. 처리와 같은 트랜잭션에서 호출한다. 같은 이벤트를 처리하는 중인 트랜잭션이 있으면 끝날 때까지 기다린다: 커밋되면 이미 처리한 것이고, 취소되면 이쪽이 처리한다.
     */
    Outcome record(InboundMessage message) {
        byte[] digest = sha256(message.body());
        int inserted = jdbcClient.sql("""
                INSERT INTO kasl.inbound_event (caller, event_id, body_sha256, received_at)
                VALUES (:caller, :eventId, :digest, :receivedAt)
                ON CONFLICT (caller, event_id) DO NOTHING
                """)
                .param("caller", message.caller())
                .param("eventId", message.eventId())
                .param("digest", digest)
                .param("receivedAt", Timestamp.from(message.receivedAt()))
                .update();
        if (inserted == 1) {
            return Outcome.PROCESSED;
        }
        byte[] stored = jdbcClient.sql("""
                SELECT body_sha256
                  FROM kasl.inbound_event
                 WHERE caller = :caller
                   AND event_id = :eventId
                """)
                .param("caller", message.caller())
                .param("eventId", message.eventId())
                .query(byte[].class)
                .single();
        return MessageDigest.isEqual(stored, digest) ? Outcome.DUPLICATE : Outcome.CONFLICT;
    }

    /** 그 시각 뒤에 처리한 이벤트가 있는지. */
    boolean hasProcessedSince(String caller, Instant since) {
        return jdbcClient.sql("""
                SELECT EXISTS (SELECT 1 FROM kasl.inbound_event WHERE received_at > :since AND caller = :caller)
                """)
                .param("since", Timestamp.from(since))
                .param("caller", caller)
                .query(Boolean.class)
                .single();
    }

    /**
     * 보관 기간이 지난 행을 삭제한다.
     *
     * @return 삭제한 행 수
     */
    public int deleteBefore(Instant cutoff) {
        return jdbcClient.sql("DELETE FROM kasl.inbound_event WHERE received_at < :cutoff")
                .param("cutoff", Timestamp.from(cutoff))
                .update();
    }

    private static byte[] sha256(byte[] bytes) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 사용할 수 없습니다", e);
        }
    }
}
