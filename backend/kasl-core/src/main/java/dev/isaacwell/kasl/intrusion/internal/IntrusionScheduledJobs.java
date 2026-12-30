package dev.isaacwell.kasl.intrusion.internal;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 침해사고 기록의 예약 작업: 보관 기간이 지난 기록의 자동 파기, 신고하지 않은 동안의 운영 알림 메일.
 */
public class IntrusionScheduledJobs {

    private static final String ZONE = "Asia/Seoul";

    private final IntrusionIncidents incidents;

    /**
     * @param incidents
     *            침해사고 기록
     */
    public IntrusionScheduledJobs(IntrusionIncidents incidents) {
        this.incidents = incidents;
    }

    /**
     * 매일 01:10(한국 시간): 종결한 뒤 사이트가 선택한 보관 기간이 지난 기록을 지운다. 연결한 유출 사고가 먼저 지워져야 하므로 유출 사고의 파기(00:55) 뒤에 돈다. 그날 지우지 못한 것은 다음
     * 날 지운다.
     */
    @Scheduled(cron = "0 10 1 * * *", zone = ZONE)
    @SchedulerLock(name = "kasl.intrusion.purge", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void purgeExpired() {
        incidents.purgeExpired();
    }

    /**
     * 매시 10분: 신고하지 않은 침해사고가 있으면 운영 알림 메일을 보낸다(남아 있는 동안 6시간마다).
     */
    @Scheduled(cron = "0 10 * * * *", zone = ZONE)
    @SchedulerLock(name = "kasl.intrusion.incident-alert", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void alertIncidents() {
        incidents.alert();
    }
}
