package dev.isaacwell.kasl.replay.internal;

import java.sql.Timestamp;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 이 DB에서 다시 적용을 끝낸 시각 ({@code kasl.replay_run}).
 *
 * <p>
 * 다시 적용 기록은 대상을 DB의 id로 가리킨다. 복원하면 id를 매기는 순번도 백업 시점으로 돌아가므로, 복원 뒤 앱이 다시 돌면 백업 뒤에 만들었다가 사라진 대상의 id를 새 대상이 받는다. 그 뒤에 옛
 * 기록을 또 적용하면 다른 글을 지우거나 다른 계정을 중지할 수 있다. 그래서 다시 적용을 깨끗하게 끝낸 시각을 <b>DB 안에</b> 적어 두고, 그보다 앞선 기록은 다시 적용하지 않는다. DB 안에 두는
 * 까닭: 다시 복원하면 이 표시도 그 백업 시점의 값으로 돌아가, 그 DB에 맞는 기록이 다시 적용 대상이 된다.
 *
 * <p>
 * 끝낸 시각은 깨끗하게 끝낸 실행이 있을 때만 생긴다. 다시 적용을 건너뛰었거나 실패한 채로 앱을 띄운 경우에도 막을 수 있게, 앱이 일반(웹) 모드로 가동을 시작한 시각도 같은 DB에
 * 적는다({@code kasl.app_start}).
 */
public class ReplayRuns {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            앱의 DB 연결
     */
    public ReplayRuns(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 마지막으로 다시 적용을 끝낸 시각. 한 번도 없으면 {@code null}.
     */
    public @Nullable Instant lastCompletedAt() {
        Timestamp last = jdbcClient.sql("SELECT max(completed_at) FROM kasl.replay_run")
                .query(Timestamp.class)
                .optional()
                .orElse(null);
        return last == null ? null : last.toInstant();
    }

    /**
     * 다시 적용을 끝냈다고 적는다.
     */
    public void complete(Instant since, Instant completedAt) {
        jdbcClient.sql("INSERT INTO kasl.replay_run (since, completed_at) VALUES (:since, :completedAt)")
                .param("since", Timestamp.from(since))
                .param("completedAt", Timestamp.from(completedAt))
                .update();
    }

    /**
     * 이 DB로 앱이 일반(웹) 모드로 가동을 시작한 가장 최근 시각. 한 번도 없으면 {@code null}.
     */
    public @Nullable Instant lastAppStartedAt() {
        Timestamp last = jdbcClient.sql("SELECT max(started_at) FROM kasl.app_start")
                .query(Timestamp.class)
                .optional()
                .orElse(null);
        return last == null ? null : last.toInstant();
    }

    /**
     * 앱이 가동을 시작했다고 적는다. 앞선 값보다 이른 시각으로는 되돌리지 않는다(앱 여러 개가 함께 뜰 때).
     */
    public void markAppStarted(Instant startedAt) {
        jdbcClient.sql("""
                INSERT INTO kasl.app_start (id, started_at) VALUES (true, :startedAt)
                ON CONFLICT (id) DO UPDATE SET started_at = GREATEST(kasl.app_start.started_at, EXCLUDED.started_at)
                """)
                .param("startedAt", Timestamp.from(startedAt))
                .update();
    }
}
