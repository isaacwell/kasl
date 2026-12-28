package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.audit.internal.SealChecks;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 예약 작업이 어느 인스턴스에서든 돌고 있는지를 잠금 테이블({@code kasl.shedlock})로 본다.
 */
public class ScheduledJobRunRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            앱의 DB 연결
     */
    public ScheduledJobRunRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 최근 15분 동안 예약 작업이 한 번도 시작하지 않았는지. 1분마다 도는 코어 작업이 여럿이라 한 인스턴스라도 예약 작업을 돌리면 거짓이다. 잠금 시각은 DB 시각(UTC)으로 적힌다. 봉인 검증의
     * 잠금은 관리자가 화면에서 눌러도 쥐므로 세지 않는다.
     */
    public boolean stopped() {
        return jdbcClient.sql("""
                SELECT COALESCE(max(locked_at) < (CURRENT_TIMESTAMP AT TIME ZONE 'UTC') - INTERVAL '15 minutes', true)
                  FROM kasl.shedlock
                 WHERE name <> :manualLock
                """)
                .param("manualLock", SealChecks.LOCK_NAME)
                .query(Boolean.class)
                .single();
    }
}
