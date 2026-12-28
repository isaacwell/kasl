package dev.isaacwell.kasl.mail.internal;

import dev.isaacwell.kasl.mail.MailOutbox;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 메일의 예약 작업: 발송 대기의 알림 메일 보내기, 오래된 행 지우기.
 */
public class MailScheduledJobs {

    private final MailOutbox outbox;

    /**
     * @param outbox
     *            발송 대기
     */
    public MailScheduledJobs(MailOutbox outbox) {
        this.outbox = outbox;
    }

    /**
     * 20초마다: 보낼 때가 된 알림 메일을 보낸다. 앱 여러 개에서 한 번만 돈다.
     */
    @Scheduled(cron = "*/20 * * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.mail.deliver", lockAtMostFor = "PT10M", lockAtLeastFor = "PT5S")
    public void deliverPending() {
        outbox.deliverPending();
    }

    /**
     * 매일 04:23: 30일이 지난 발송 대기 행을 지운다(메일의 종류·제목과 받는 사람 키가 필요 이상 오래 남지 않게).
     */
    @Scheduled(cron = "0 23 4 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.mail.purge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void purgeOld() {
        outbox.purgeOld();
    }
}
