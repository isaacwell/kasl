package dev.isaacwell.kasl.replay.internal;

import java.time.Clock;
import java.time.Instant;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 앱이 일반(웹) 모드로 가동을 시작하면 그 시각을 DB에 적는다 ({@code kasl.app_start}).
 *
 * <p>
 * 복원한 DB로 앱이 돌기 시작하면 백업 뒤에 쓰였던 id를 새 대상이 받는다. 그 뒤에 옛 다시 적용 기록을 적용하면 다른 대상을 지우게 되므로, {@code replay}는 이 시각보다 앞선 기록을 적용하지
 * 않는다. 스키마 변경 모드와 서버 명령 모드에서는 이 빈이 없다: 그 모드는 새 대상을 만들지 않는다.
 *
 * <p>
 * 적지 못하면 앱이 시작하지 않는다: 표시 없이 가동하면 그 뒤의 다시 적용이 막히지 않는다.
 */
public class ReplayAppStartMarker implements ApplicationListener<ApplicationReadyEvent> {

    private final ReplayRuns runs;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param runs
     *            표시를 두는 곳
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public ReplayAppStartMarker(ReplayRuns runs, TransactionTemplate transaction, Clock clock) {
        this.runs = runs;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> runs.markAppStarted(now));
    }
}
