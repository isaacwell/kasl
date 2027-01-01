package dev.isaacwell.kasl.commerce.internal;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 주문의 주기 작업.
 */
public class OrderJobs {

    private final OrderCompletion completion;

    /**
     * @param completion
     *            주문의 확인과 기한 경과
     */
    public OrderJobs(OrderCompletion completion) {
        this.completion = completion;
    }

    /** 1분마다: 결제되었지만 확인하지 않은 주문을 다시 처리한다. */
    @Scheduled(cron = "20 * * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.commerce.order-followup", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")
    public void runFollowup() {
        completion.retryPaidOrders();
    }

    /** 1분마다: 결제 기한이 지난 주문을 무효로 한다. */
    @Scheduled(cron = "40 * * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.commerce.order-expiry", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")
    public void runExpiry() {
        completion.expireOverdueOrders();
    }
}
