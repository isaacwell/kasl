package dev.isaacwell.kasl.review.internal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;

/**
 * 앱이 뜬 뒤 법정 공휴일을 한 번 맞춘다. 새로 설치했거나 KASL을 업데이트해 규칙이 바뀐 사이트가 다음 날 00:02를 기다리지 않게 한다. 예약 작업의 빈을 거쳐 부르므로 같은 잠금을 쓴다. 실패해도 앱은
 * 뜨고 다음 예약 작업이 다시 한다.
 */
public class HolidaySyncOnStart implements ApplicationListener<ApplicationReadyEvent> {

    private static final Logger log = LoggerFactory.getLogger(HolidaySyncOnStart.class);

    private final HolidayScheduledJobs jobs;

    /**
     * @param jobs
     *            잠금이 걸린 예약 작업의 빈
     */
    public HolidaySyncOnStart(HolidayScheduledJobs jobs) {
        this.jobs = jobs;
    }

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        try {
            jobs.syncPublicHolidays();
        } catch (RuntimeException e) {
            log.warn("앱 시작 때 법정 공휴일을 넣지 못했습니다. 다음 예약 작업(00:02)이 다시 합니다", e);
        }
    }
}
