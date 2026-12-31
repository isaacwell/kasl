package dev.isaacwell.kasl.inbound.internal;

import java.time.Clock;
import java.time.Duration;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 외부 서버의 요청을 받는 기능의 예약 작업: 보관 기간이 지난 이벤트 번호의 삭제와 실패 알림.
 */
public class InboundScheduledJobs {

    private final InboundEventRepository events;

    private final InboundFailureAlerts alerts;

    private final Duration retention;

    private final Clock clock;

    /**
     * @param events
     *            처리한 이벤트의 저장소
     * @param alerts
     *            실패 알림
     * @param retention
     *            이벤트 번호의 보관 기간
     * @param clock
     *            현재 시각의 출처
     */
    public InboundScheduledJobs(InboundEventRepository events, InboundFailureAlerts alerts, Duration retention,
            Clock clock) {
        this.events = events;
        this.alerts = alerts;
        this.retention = retention;
        this.clock = clock;
    }

    /**
     * 매일 4시 47분: 보관 기간이 지난 이벤트 번호를 삭제한다.
     */
    @Scheduled(cron = "0 47 4 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.inbound.purge", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void purgeExpired() {
        events.deleteBefore(clock.instant()
                .minus(retention));
    }

    /**
     * 매시 37분: 요청이 계속 실패하는 호출자를 알린다.
     */
    @Scheduled(cron = "0 37 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.inbound.failure-alert", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void alertFailures() {
        alerts.alert();
    }
}
