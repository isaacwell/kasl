package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.ai.AiProperties;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.Clock;
import java.time.Duration;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * AI 모듈의 예약 작업. {@code @Scheduled}·{@code @SchedulerLock}은 돌려주는 값이 없는 {@code run…}에 붙인다.
 */
public class AiJobs {

    /** 이보다 오래 PENDING이면 호출 중에 앱이 죽은 것으로 본다(시간 제한 × 재시도보다 넉넉히 길다). */
    static final Duration STALE_AFTER = Duration.ofHours(1);

    private final AiUsageRepository usage;

    private final AiActionNonces nonces;

    private final AiProperties properties;

    private final Clock clock;

    public AiJobs(AiUsageRepository usage, AiActionNonces nonces, AiProperties properties, Clock clock) {
        this.usage = usage;
        this.nonces = nonces;
        this.properties = properties;
        this.clock = clock;
    }

    /** 10분마다: 끝났다는 기록 없이 남은 호출을 닫는다. */
    @Scheduled(cron = "0 7/10 * * * *", zone = KstTime.ZONE_ID)
    @SchedulerLock(name = "kasl.ai.usage.close-stale", lockAtMostFor = "PT5M", lockAtLeastFor = "PT30S")
    public void runCloseStale() {
        closeStale();
    }

    /**
     * 끝났다는 기록 없이 오래 남은 호출을 실패로 닫는다.
     *
     * @return 닫은 수
     */
    public int closeStale() {
        return usage.closeStale(clock.instant()
                .minus(STALE_AFTER));
    }

    /** 30분마다: 유효 시간이 지난 확인 카드의 일회용 번호를 지운다. */
    @Scheduled(cron = "0 17/30 * * * *", zone = KstTime.ZONE_ID)
    @SchedulerLock(name = "kasl.ai.action-nonce.purge", lockAtMostFor = "PT5M", lockAtLeastFor = "PT30S")
    public void runPurgeActionNonces() {
        purgeActionNonces();
    }

    /**
     * 유효 시간이 지난 확인 카드의 일회용 번호를 지운다. 그 카드는 유효 시간이 지나 다시 받지 않으므로 번호도 더 필요 없다.
     *
     * @return 지운 수
     */
    public int purgeActionNonces() {
        return nonces.purgeExpired();
    }

    /** 매일 새벽: 보관 기간이 지난 사용량 기록을 지운다. */
    @Scheduled(cron = "0 40 4 * * *", zone = KstTime.ZONE_ID)
    @SchedulerLock(name = "kasl.ai.usage.purge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void runPurgeUsage() {
        purgeUsage();
    }

    /**
     * 보관 기간({@code kasl.ai.usage-retention})이 지난 사용량 기록을 지운다.
     *
     * @return 지운 수
     */
    public int purgeUsage() {
        return usage.purgeBefore(KstTime.startOfDay(KstTime.today(clock)
                .minus(properties.usageRetention())));
    }
}
