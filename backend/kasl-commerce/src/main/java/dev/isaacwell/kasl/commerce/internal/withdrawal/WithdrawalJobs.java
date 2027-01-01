package dev.isaacwell.kasl.commerce.internal.withdrawal;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/** 청약철회의 주기 작업. */
public class WithdrawalJobs {

    private final WithdrawalDelivery delivery;

    /**
     * @param delivery
     *            사이트의 처리에 전달
     */
    public WithdrawalJobs(WithdrawalDelivery delivery) {
        this.delivery = delivery;
    }

    /** 전달하지 못한 청약철회를 1분마다 확인해 다시 전달한다. */
    @Scheduled(cron = "30 * * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.commerce.withdrawal-delivery", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")
    public void runDelivery() {
        delivery.retry();
    }
}
