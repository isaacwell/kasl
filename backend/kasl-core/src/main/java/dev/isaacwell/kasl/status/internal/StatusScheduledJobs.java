package dev.isaacwell.kasl.status.internal;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 서버 작업 결과의 예약 작업: 백업·감사 반출·서버 접속기록 내보내기·{@code clamd} 복구의 운영 알림 메일과 운영자 정기 작업의 결과 없음 기준 시각.
 */
public class StatusScheduledJobs {

    private final HostJobAlerts alerts;

    private final OperatorTasks operatorTasks;

    /**
     * @param alerts
     *            서버 작업 알림
     * @param operatorTasks
     *            운영자 정기 작업(결과 없음의 기준 시각)
     */
    public StatusScheduledJobs(HostJobAlerts alerts, OperatorTasks operatorTasks) {
        this.alerts = alerts;
        this.operatorTasks = operatorTasks;
    }

    /**
     * 10분마다: 결과 파일을 읽어 아직 알리지 않은 문제와 복구를 알린다.
     */
    @Scheduled(cron = "0 7/10 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.status.host-job-check", lockAtMostFor = "PT5M", lockAtLeastFor = "PT30S")
    public void checkHostJobs() {
        alerts.check();
        operatorTasks.recordMissing();
    }
}
