package dev.isaacwell.kasl.retention.internal;

import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 자동 삭제 보류의 예약 작업: 만료가 다가온 보류의 운영 알림 메일, 끝난 보류의 사본과 기록의 파기, 방문자 접속 로그 보전 요청 파일의 갱신, 기능이 선언한 기한 삭제.
 */
public class RetentionScheduledJobs {

    private final RetentionHoldOperations holds;

    private final RetentionSchedules schedules;

    /**
     * @param holds
     *            자동 삭제 보류
     * @param schedules
     *            기한 삭제 선언의 실행
     */
    public RetentionScheduledJobs(RetentionHoldOperations holds, RetentionSchedules schedules) {
        this.holds = holds;
        this.schedules = schedules;
    }

    /**
     * 매일 08:10: 만료가 7일 안으로 다가온 보류가 있으면 운영 알림 메일로 알린다(남아 있는 동안 3일마다).
     */
    @Scheduled(cron = "0 10 8 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.retention.expiry-alert", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void alertExpiring() {
        holds.alert();
    }

    /**
     * 매시 15분: 백업에서 복원한 뒤 자동 삭제를 쉬는 동안, 사라진 보류를 다시 등록하라고 운영 알림 메일로 알린다(하루에 한 번). 복원한 뒤 처음 돌면 쉬는 날을 세기 시작한다.
     */
    @Scheduled(cron = "0 15 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.retention.restored-alert", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void alertRestored() {
        holds.alertRestored();
    }

    /**
     * 매시 40분: 끝난(만료, 해제) 보류에 남은 사본을 지운다. 보관할 근거가 이미 사라졌으므로 기다리지 않는다. 이어서 끝난 지 7일이 지나고 남은 일이 없는 보류의 기록을 지운다(사본이 먼저 지워져야
     * 한다).
     */
    @Scheduled(cron = "0 40 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.retention.snapshot-destroy", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void destroyEndedSnapshots() {
        holds.destroyEndedSnapshots();
        holds.purgeEnded();
    }

    /**
     * 매시 25분: 방문자 접속 로그 보전 요청 파일을 다시 쓴다. 등록·연장·해제 때에도 쓰지만, 만료로 빠진 보전과 쓰기에 실패한 경우를 서버 작업(매시 35분)보다 먼저 바로잡는다. 요청 파일을 정하지
     * 않은 사이트에서는 아무것도 하지 않는다.
     */
    @Scheduled(cron = "0 25 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.retention.access-log-requests", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void writeAccessLogRequests() {
        holds.writeAccessLogRequests();
    }

    /**
     * 매시 50분: 기능이 선언한 기한 삭제({@code RetentionSchedule})를 모두 실행한다. 보관 기간의 상한은 이 간격(1시간)만큼 앞당겨 계산하므로 간격을 변경하면
     * {@link RetentionSchedules#INTERVAL}도 함께 변경한다.
     */
    @Scheduled(cron = "0 50 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.retention.schedules", lockAtMostFor = "PT50M", lockAtLeastFor = "PT1M")
    public void purgeExpired() {
        schedules.purge();
    }
}
