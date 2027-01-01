package dev.isaacwell.kasl.commerce.payment.internal;

import dev.isaacwell.kasl.commerce.internal.refund.RefundRunner;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/** 결제와 환급의 주기 작업. 응답을 받지 못했거나 앱이 종료되어 끝내지 못한 일을 이어서 처리한다. */
public class PaymentJobs {

    private final PaymentExecution payments;

    private final RefundRunner refunds;

    private final PaymentAlerts alerts;

    /**
     * @param payments
     *            결제의 조회
     * @param refunds
     *            환급의 요청과 반영
     * @param alerts
     *            운영자에게 보내는 알림
     */
    public PaymentJobs(PaymentExecution payments, RefundRunner refunds, PaymentAlerts alerts) {
        this.payments = payments;
        this.refunds = refunds;
        this.alerts = alerts;
    }

    /** 1분마다: 결과를 확인하지 못한 결제 시도를 조회한다. */
    @Scheduled(cron = "10 * * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.commerce.payment-check", lockAtMostFor = "PT30M", lockAtLeastFor = "PT10S")
    public void runPayments() {
        payments.runDue();
    }

    /** 1분마다: 끝나지 않은 환급을 확인하고, 끝난 환급을 주문에 반영한다. */
    @Scheduled(cron = "30 * * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.commerce.refund-check", lockAtMostFor = "PT30M", lockAtLeastFor = "PT10S")
    public void runRefunds() {
        refunds.runDue();
    }

    /** 5분마다: 취소하지 못한 결제를 운영자에게 알린다. */
    @Scheduled(cron = "50 */5 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.commerce.payment-alert", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")
    public void runAlerts() {
        alerts.runDue();
    }
}
