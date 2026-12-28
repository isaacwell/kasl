package dev.isaacwell.kasl.review.internal;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 정기 점검의 예약 작업: 악성프로그램 검사 요약 쌓기, 장기 미사용 계정의 자동 중지, 점검 기록 파기, 이행 점검 미흡 항목의 조치 기한 이메일.
 */
public class ReviewScheduledJobs {

    private static final String ZONE = "Asia/Seoul";

    private final MalwareScanLog malwareScanLog;

    private final DormantAccounts dormantAccounts;

    private final ReviewRecords records;

    private final PlanActionAlerts planActionAlerts;

    /**
     * @param malwareScanLog
     *            악성프로그램 검사 요약
     * @param dormantAccounts
     *            장기 미사용 계정
     * @param records
     *            점검 기록의 파기
     * @param planActionAlerts
     *            이행 점검 미흡 항목의 조치 기한 이메일
     */
    public ReviewScheduledJobs(MalwareScanLog malwareScanLog, DormantAccounts dormantAccounts,
            ReviewRecords records, PlanActionAlerts planActionAlerts) {
        this.malwareScanLog = malwareScanLog;
        this.dormantAccounts = dormantAccounts;
        this.records = records;
        this.planActionAlerts = planActionAlerts;
    }

    /**
     * 5분마다: 서버의 전체 검사와 서명 업데이트 결과를 요약 표에 쌓는다. 파일 영역의 격리 작업(2분 30초부터 5분마다)과 겹치지 않게 4분 45초부터 돈다.
     */
    @Scheduled(cron = "45 4/5 * * * *", zone = ZONE)
    @SchedulerLock(name = "kasl.review.malware-scan-log", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void syncMalwareScanLog() {
        malwareScanLog.sync();
    }

    /**
     * 매일 00:45(한국 시간): 종류마다 정한 보관 기간이 지난 점검 기록을 지운다. 감사 로그 파기(00:40) 다음이다.
     */
    @Scheduled(cron = "0 45 0 * * *", zone = ZONE)
    @SchedulerLock(name = "kasl.review.purge", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void purgeExpired() {
        records.purgeExpired();
    }

    /**
     * 매일 01:20(한국 시간): 설정이 켜져 있으면 장기 미사용 계정을 중지한다. 꺼져 있으면(기본) 아무것도 하지 않는다.
     */
    @Scheduled(cron = "0 20 1 * * *", zone = ZONE)
    @SchedulerLock(name = "kasl.review.dormant-auto-suspend", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void autoSuspendDormantAccounts() {
        dormantAccounts.autoSuspend();
    }

    /**
     * 매일 08:30(한국 시간): 이행 점검 미흡 항목의 조치 기한이 지났거나 14일 안이면 최고관리자에게 이메일로 알린다(처음 한 번, 남아 있는 동안 7일마다).
     */
    @Scheduled(cron = "0 30 8 * * *", zone = ZONE)
    @SchedulerLock(name = "kasl.review.plan-action-alert", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void alertPlanActions() {
        planActionAlerts.alert();
    }
}
