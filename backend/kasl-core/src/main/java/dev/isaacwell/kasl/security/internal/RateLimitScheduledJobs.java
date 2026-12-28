package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.security.RateLimiter;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 횟수 제한의 예약 작업: 창이 끝난 행 정리.
 *
 * <p>
 * 창이 끝난 행은 같은 방문자가 다시 오면 새 창으로 덮어쓰지만, 다시 오지 않는 방문자의 행은 남는다. 방문자 IP가 필요 이상 오래 남지 않게 매시간 지운다.
 */
public class RateLimitScheduledJobs {

    private final RateLimiter rateLimiter;

    /**
     * @param rateLimiter
     *            횟수 제한기
     */
    public RateLimitScheduledJobs(RateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    /**
     * 매시 17분: 창이 끝난 행을 지운다.
     */
    @Scheduled(cron = "0 17 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.rate-limit.purge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void purgeExpired() {
        rateLimiter.purgeExpired();
    }
}
