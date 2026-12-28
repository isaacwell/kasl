package dev.isaacwell.kasl.access.internal;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * IP 접근 제어의 예약 작업: 국내 IP 목록의 문제 알림, 전용 허용의 만료 알림, 만료된 규칙 정리.
 */
public class AccessScheduledJobs {

    private final KrIpListAlerts alerts;

    private final AllowOnlyAlerts allowOnlyAlerts;

    private final IpAccess ipAccess;

    /**
     * @param alerts
     *            국내 IP 목록 알림
     * @param allowOnlyAlerts
     *            전용 허용의 만료 알림
     * @param ipAccess
     *            IP 규칙
     */
    public AccessScheduledJobs(KrIpListAlerts alerts, AllowOnlyAlerts allowOnlyAlerts, IpAccess ipAccess) {
        this.alerts = alerts;
        this.allowOnlyAlerts = allowOnlyAlerts;
        this.ipAccess = ipAccess;
    }

    /**
     * 10분마다: 국내 IP 목록 갱신의 거부·60일 넘은 실패와 목록 없음을 확인해 아직 알리지 않은 것을 알린다.
     */
    @Scheduled(cron = "0 5/10 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.access.kr-ip-list-check", lockAtMostFor = "PT5M", lockAtLeastFor = "PT30S")
    public void checkKrIpList() {
        alerts.check();
    }

    /**
     * 10분마다: 관리자 화면의 전용 허용이 곧 모두 만료되거나 이미 만료로 풀렸으면 알린다.
     */
    @Scheduled(cron = "30 5/10 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.access.allow-only-check", lockAtMostFor = "PT5M", lockAtLeastFor = "PT30S")
    public void checkAllowOnly() {
        allowOnlyAlerts.check();
    }

    /**
     * 매일 00:20(한국 시간): 만료된 IP 규칙을 지운다. 만료일을 날짜로 정한 규칙은 그날 자정에 만료되므로 곧 지워진다.
     */
    @Scheduled(cron = "0 20 0 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.access.rule-purge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void purgeExpiredRules() {
        // 지우면 만료로 풀린 것을 알 수 없으므로 먼저 알린다(앱이 멈춰 있던 동안 만료된 경우)
        allowOnlyAlerts.check();
        ipAccess.purgeExpired();
    }
}
