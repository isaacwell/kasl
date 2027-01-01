package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.internal.restore.RestoreGuard;
import dev.isaacwell.kasl.commerce.internal.FailureTexts;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.function.LongConsumer;
import java.util.function.Supplier;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 정기 결제의 주기 작업. 작업의 잠금은 겹치는 실행을 줄일 뿐이고, 한 회차가 한 번만 결제되는 것은 정기 결제마다의 잠금과 DB의 제약이 보장한다. 하나가 실패해도 나머지를 계속 처리한다.
 */
public class SubscriptionJobs {

    private static final int BATCH = 200;

    private static final Logger log = LoggerFactory.getLogger(SubscriptionJobs.class);

    private final SubscriptionStore store;

    private final PriceConsentStore consents;

    private final SubscriptionCycles cycles;

    private final SubscriptionEnding ending;

    private final SubscriptionNotices notices;

    private final Enrollments enrollments;

    private final RestoreGuard guard;

    private final Supplier<RefundOperations> refunds;

    private final TransactionTemplate transaction;

    private final Clock clock;

    SubscriptionJobs(SubscriptionStore store, PriceConsentStore consents, SubscriptionCycles cycles,
            SubscriptionEnding ending, SubscriptionNotices notices, Enrollments enrollments,
            RestoreGuard guard, Supplier<RefundOperations> refunds, TransactionTemplate transaction, Clock clock) {
        this.store = store;
        this.consents = consents;
        this.cycles = cycles;
        this.ending = ending;
        this.notices = notices;
        this.enrollments = enrollments;
        this.guard = guard;
        this.refunds = refunds;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** 1시간마다: 해지를 예약한 것의 종료, 실패한 결제의 재시도, 새 회차의 결제, 공급의 기록. */
    @Scheduled(cron = "0 10 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.commerce.subscription-charge", lockAtMostFor = "PT55M", lockAtLeastFor = "PT10S")
    public void runCharges() {
        boolean checked = checkRestore();
        // 구매자가 응답할 시간은 동의 요청을 발송한 때부터 계산한다
        notices.collectDeliveries();
        LocalDate today = KstTime.today(clock);
        each("해지를 예약한 정기 결제의 종료", store.findPeriodEnded(today, BATCH), cycles::endPeriod);
        if (checked) {
            each("정기 결제의 재시도", store.findRetryDue(today, BATCH), id -> cycles.retry(id, true));
            each("정기 결제의 회차 결제", store.findDue(today, BATCH), id -> cycles.charge(id, false));
        }
        each("정기 결제의 공급 기록", store.findSupplyDue(today, BATCH), cycles::recordSupply);
        transaction.executeWithoutResult(status -> consents.purgeOrphans());
    }

    /** 백업에서 복원한 DB인지 먼저 비교한다. 비교하지 못하면 이번 실행에서는 새로 결제하지 않는다. */
    private boolean checkRestore() {
        try {
            guard.check();
            return true;
        } catch (RuntimeException e) {
            log.error("DB와 다시 적용 기록을 비교하지 못해 정기 결제를 결제하지 않습니다. 다음 작업에서 다시 비교합니다", FailureTexts.loggable(e));
            return false;
        }
    }

    /** 5분마다: 뒤늦게 확인된 실패의 처리, 확인하지 못한 0원 회차, 종료한 뒤의 결제와 환급, 식별값의 폐기, 발송의 결과. */
    @Scheduled(cron = "30 */5 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.commerce.subscription-followup", lockAtMostFor = "PT30M", lockAtLeastFor = "PT10S")
    public void runFollowup() {
        each("정기 결제의 결제 실패 처리", store.findUnsettledFailures(BATCH), cycles::settleFailure);
        each("다시 적용한 뒤 결제되지 않은 회차의 종료", store.findUnpaidAfterReplay(BATCH), ending::closeUnpaidCycle);
        each("결제할 금액이 없는 회차의 확인", store.findUnconfirmedFreeOrders(BATCH), cycles::completeFree);
        each("종료된 정기 결제의 결제 취소", store.findPaidAfterEnd(BATCH), id -> refunds.get()
                .cancelPayment(id, "정기 결제가 종료됨"));
        each("정기 결제를 종료한 뒤의 환급", store.findRefundDeferred(BATCH), ending::requestDeferredRefund);
        enrollments.cleanUp();
        notices.collectDeliveries();
    }

    /** 낮 시간에 1시간마다: 결제 전 알림, 종료일 통지, 동의 요청. */
    @Scheduled(cron = "0 40 8-20 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.commerce.subscription-notice", lockAtMostFor = "PT55M", lockAtLeastFor = "PT10S")
    public void runNotices() {
        notices.sendDue();
    }

    private static void each(String work, List<Long> ids, LongConsumer action) {
        for (long id : ids) {
            try {
                action.accept(id);
            } catch (RuntimeException e) {
                log.error("{}에 실패했습니다. 다음 작업에서 다시 처리합니다: {}", work, id, FailureTexts.loggable(e));
            }
        }
    }
}
