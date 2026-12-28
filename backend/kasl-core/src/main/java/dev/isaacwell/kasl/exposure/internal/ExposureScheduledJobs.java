package dev.isaacwell.kasl.exposure.internal;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 개인정보 노출 점검의 예약 작업.
 */
public class ExposureScheduledJobs {

    private final ExposureService exposures;

    /**
     * @param exposures
     *            노출 예방
     */
    public ExposureScheduledJobs(ExposureService exposures) {
        this.exposures = exposures;
    }

    /**
     * 매일 02:40: 공개 글과 모듈의 글(댓글 등)의 제목·본문을 다시 보고 "개인정보 노출 점검" 목록을 고친다. 첨부 파일은 보지 않는다.
     */
    @Scheduled(cron = "0 40 2 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.exposure.scan", lockAtMostFor = "PT2H", lockAtLeastFor = "PT1M")
    public void scan() {
        exposures.scan();
    }
}
