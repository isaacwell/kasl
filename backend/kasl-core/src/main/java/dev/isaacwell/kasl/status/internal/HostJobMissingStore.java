package dev.isaacwell.kasl.status.internal;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 서버 작업의 결과 파일이 없다는 것을 처음 본 시각 ({@code kasl.host_job_missing}). 앱이 다시 떠도 "결과 없음"(26시간)을 이어서 센다.
 */
public class HostJobMissingStore {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            앱의 DB 연결
     */
    public HostJobMissingStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 그 작업의 결과 파일이 없다는 것을 처음 본 시각. 적힌 것이 없으면 비어 있다.
     */
    public Optional<Instant> since(String job) {
        return jdbcClient.sql("SELECT since FROM kasl.host_job_missing WHERE job = :job")
                .param("job", job)
                .query(Timestamp.class)
                .optional()
                .map(Timestamp::toInstant);
    }

    /**
     * 결과 파일이 없다고 적는다. 이미 적혀 있으면 처음 본 시각을 그대로 두고 그 시각을 돌려준다.
     */
    public Instant markMissing(String job, Instant now) {
        jdbcClient.sql(
                "INSERT INTO kasl.host_job_missing (job, since) VALUES (:job, :since) ON CONFLICT (job) DO NOTHING")
                .param("job", job)
                .param("since", Timestamp.from(now))
                .update();
        return since(job).orElse(now);
    }

    /**
     * 결과 파일이 다시 생겼거나 없는 것이 정상이 되었으면 지운다.
     */
    public void clear(String job) {
        jdbcClient.sql("DELETE FROM kasl.host_job_missing WHERE job = :job")
                .param("job", job)
                .update();
    }
}
