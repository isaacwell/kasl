package dev.isaacwell.kasl.commerce.internal.restore;

import dev.isaacwell.kasl.commerce.internal.FailureTexts;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * DB와 다시 적용 기록의 표시를 비교한다. 정기 결제를 제공하지 않는 사이트도 복원한 것을 알아야 같은 금액을 두 번 환급하지 않는다.
 *
 * <p>
 * 앱을 시작할 때는 요청을 받고 주기 작업을 실행하기 전에 비교한다: 그 전에 환급하면 새 표시를 남겨, 복원으로 기록이 사라진 기간을 알 수 없게 된다. 비교하지 못해도 앱은 시작한다.
 */
public class RestoreCheck implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(RestoreCheck.class);

    private final RestoreGuard guard;

    private volatile boolean running;

    /**
     * @param guard
     *            백업에서 복원한 것의 감지
     */
    public RestoreCheck(RestoreGuard guard) {
        this.guard = guard;
    }

    /** 1시간마다: 표시를 비교하고 새 표시를 남긴다. 표시의 시각이 백업한 때와 가까워야 사라진 환급의 범위를 좁힐 수 있다. */
    @Scheduled(cron = "0 5 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.commerce.restore-check", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")
    public void run() {
        check();
    }

    @Override
    public void start() {
        running = true;
        check();
    }

    private void check() {
        try {
            guard.check();
        } catch (RuntimeException e) {
            log.error("DB와 다시 적용 기록을 비교하지 못했습니다. 한 시간 안에 다시 비교합니다", FailureTexts.loggable(e));
        }
    }

    @Override
    public void stop() {
        running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    /** 웹 서버보다 먼저 시작한다. */
    @Override
    public int getPhase() {
        return 0;
    }
}
