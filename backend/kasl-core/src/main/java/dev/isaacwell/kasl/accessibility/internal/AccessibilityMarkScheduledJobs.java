package dev.isaacwell.kasl.accessibility.internal;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 인증마크의 예약 작업: 만료된 마크 그림을 공개에서 내리기(매시), 만료가 다가왔거나 지난 인증의 운영 알림 메일(매일).
 */
public class AccessibilityMarkScheduledJobs {

    private final AccessibilityMarks marks;

    /**
     * @param marks
     *            인증마크
     */
    public AccessibilityMarkScheduledJobs(AccessibilityMarks marks) {
        this.marks = marks;
    }

    /**
     * 매일 08:20: 만료가 60일 안으로 다가왔거나 지난 지 30일이 안 됐으면 운영 알림 메일로 갱신을 알린다(남아 있는 동안 7일마다).
     */
    @Scheduled(cron = "0 20 8 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.accessibility.mark-expiry-alert", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void alertExpiring() {
        marks.alert();
    }

    /**
     * 매시 1분: 만료일이 지난 마크 그림이 아직 공개면 내린다. 날이 바뀐 뒤 한 시간 안에 내리고, 서버가 멈춰 있던 동안 놓친 것도 다음 실행 때 내린다.
     */
    @Scheduled(cron = "0 1 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.accessibility.mark-unpublish-expired", lockAtMostFor = "PT10M", lockAtLeastFor = "PT20S")
    public void unpublishExpired() {
        marks.unpublishExpired();
    }
}
