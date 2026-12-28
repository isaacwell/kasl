package dev.isaacwell.kasl.viewcount.internal;

import dev.isaacwell.kasl.viewcount.ViewCounts;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 조회수의 예약 작업: 메모리에 모은 조회를 1분마다 DB에 반영한다.
 *
 * <p>
 * 다른 예약 작업과 달리 {@code @SchedulerLock}을 붙이지 않는다. 모은 값이 인스턴스마다 따로라서 앱 여러 개가 <b>저마다</b> 반영해야 한다(한 번만 돌면 다른 인스턴스의 값이 반영되지
 * 않는다). 더하기({@code count = count + n})라 여러 인스턴스가 함께 돌아도 값이 어긋나지 않는다.
 */
public class ViewCountScheduledJobs {

    private final ViewCounts viewCounts;

    /**
     * @param viewCounts
     *            조회수
     */
    public ViewCountScheduledJobs(ViewCounts viewCounts) {
        this.viewCounts = viewCounts;
    }

    /**
     * 1분마다: 모은 조회를 반영한다.
     */
    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT1M")
    public void flush() {
        viewCounts.flush();
    }
}
