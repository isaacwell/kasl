package dev.isaacwell.kasl.publishing.internal;

import dev.isaacwell.kasl.publishing.ContentPurges;
import dev.isaacwell.kasl.trash.TrashOperations;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 콘텐츠의 예약 작업: 예약 공개(매분), 휴지통의 보관 기간이 지난 글 영구 삭제(매일), 남겨 둔 글의 영구 삭제 마무리(매시).
 */
public class ContentScheduledJobs {

    private final ScheduledPublisher publisher;

    private final TrashOperations trash;

    private final ContentPurges purges;

    public ContentScheduledJobs(ScheduledPublisher publisher, TrashOperations trash, ContentPurges purges) {
        this.publisher = publisher;
        this.trash = trash;
        this.purges = purges;
    }

    /** 예약 시각이 된 글을 공개한다. 매분 5초. */
    @Scheduled(cron = "5 * * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.publishing.scheduled-publish", lockAtMostFor = "PT10M", lockAtLeastFor = "PT20S")
    public void publishDue() {
        publisher.publishDue();
    }

    /** 휴지통에서 보관 기간이 지난 글을 영구 삭제한다. 매일 01:20 한국 시간. */
    @Scheduled(cron = "0 20 1 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.trash.purge-expired", lockAtMostFor = "PT1H", lockAtLeastFor = "PT1M")
    public void purgeExpiredTrash() {
        trash.purgeExpired();
    }

    /**
     * 영구 삭제를 요청했지만 확인 장치가 막아 남겨 둔 글을 다시 물어, 풀린 것의 영구 삭제를 마무리한다. 매시 50분. 보통은 장치의 알림으로 그 자리에서 마무리되고, 이 작업은 놓친 알림을 줍는다.
     */
    @Scheduled(cron = "0 50 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.trash.release-held", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void releaseHeldPurges() {
        purges.releaseSettled();
    }
}
