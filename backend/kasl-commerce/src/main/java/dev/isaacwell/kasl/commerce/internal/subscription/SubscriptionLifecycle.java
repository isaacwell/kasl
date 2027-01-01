package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.EndReason;
import dev.isaacwell.kasl.commerce.RecurringTerms;
import dev.isaacwell.kasl.commerce.internal.OrderLifecycleStep;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

/** 주문의 확인과 무효에 이어지는 정기 결제의 처리: 첫 주문이면 정기 결제를 시작하고, 회차 주문이면 다음 기간으로 넘어간다. */
class SubscriptionLifecycle implements OrderLifecycleStep {

    private final SubscriptionStore store;

    private final CredentialStore credentials;

    private final PriceConsentStore consents;

    private final CycleOrders cycles;

    private final SubscriptionNotices notices;

    private final SubscriptionEnding ending;

    private final OrderStore orders;

    private final Clock clock;

    SubscriptionLifecycle(SubscriptionStore store, CredentialStore credentials, PriceConsentStore consents,
            CycleOrders cycles, SubscriptionNotices notices, SubscriptionEnding ending, OrderStore orders,
            Clock clock) {
        this.store = store;
        this.credentials = credentials;
        this.consents = consents;
        this.cycles = cycles;
        this.notices = notices;
        this.ending = ending;
        this.orders = orders;
        this.clock = clock;
    }

    @Override
    public void confirmed(StoredOrder order) {
        RecurringTerms terms = order.recurringOrNull();
        Long subscriptionId = order.subscriptionIdOrNull();
        Integer cycleNo = order.cycleNoOrNull();
        if (subscriptionId != null && cycleNo != null) {
            renewed(order, subscriptionId, cycleNo);
        } else if (terms != null) {
            start(order, terms);
        }
    }

    private void start(StoredOrder order, RecurringTerms terms) {
        Instant now = clock.instant();
        LocalDate today = KstTime.toDate(now);
        long credentialId = store.paidCredential(order.id())
                .or(() -> credentials.findUnlinked(order.id())
                        .map(Credential::id))
                .orElseThrow(() -> new IllegalStateException("정기 결제에 사용할 결제 수단이 등록되지 않았습니다: 주문 " + order.id()));
        long id = store.insert(order.id(), terms, order.totalWon(), today, credentialId, now);
        store.linkFirstOrder(order.id(), id);
        credentials.link(credentialId, id);
        credentials.closePending(order.id());
        StoredSubscription started = store.require(id);
        if (terms.introCycles() > 0) {
            // 할인·무료 기간이 끝나는 회차는 처음부터 정해져 있다. 그 회차의 30일 전부터 구매자에게 동의를 요청한다
            int cycleNo = terms.introCycles() + 1;
            LocalDate on = started.periods()
                    .startOf(cycleNo);
            long change = consents.insertChange(true, terms.regularPriceWon(), on, terms.introEndAction(), null, null,
                    null, now);
            consents.insertConsent(change, id, cycleNo, on, order.totalWon());
        }
        cycles.recordSupply(started, orders.require(order.id()), now);
    }

    private void renewed(StoredOrder order, long subscriptionId, int cycleNo) {
        StoredSubscription subscription = store.lockRow(subscriptionId);
        boolean replayed = subscription.endedByReplay();
        if ((subscription.ended() && !replayed) || cycleNo != subscription.currentCycleNo() + 1) {
            // 주문을 확인하지 않는다. 결제는 종료된 정기 결제의 결제를 찾는 주기 작업이 취소한다
            throw new IllegalStateException("종료된 정기 결제의 회차이거나 다음 회차가 아니어서 확인할 수 없습니다: 주문 " + order.id());
        }
        if (replayed) {
            // 백업할 때 결제 중이던 회차다. 구매자는 그 뒤에 이용하고 종료했으므로 결제를 취소하지 않고, 환급할지는 관리자가 정한다
            store.advanceEnded(subscription, cycleNo, order.totalWon());
            store.requireRefundCheck(subscriptionId, clock.instant());
        } else {
            store.advance(subscription, cycleNo, order.totalWon());
        }
        StoredSubscription renewed = store.require(subscriptionId);
        cycles.recordSupply(renewed, orders.require(order.id()), clock.instant());
        // 복원한 뒤 반영한 결제는 구매자가 이미 결제 완료 이메일을 받았다
        if (order.totalWon() > 0 && !replayed && !store.restoredPayment(order.id())) {
            notices.paid(renewed, order, renewed.periods()
                    .of(cycleNo));
        }
    }

    @Override
    public void voided(StoredOrder order) {
        Long subscriptionId = order.subscriptionIdOrNull();
        if (subscriptionId == null) {
            if (order.recurringOrNull() != null) {
                credentials.closePending(order.id());
                credentials.requestRevokeOfOrder(order.id(), clock.instant());
            }
            return;
        }
        StoredSubscription subscription = store.lockRow(subscriptionId);
        if (subscription.renewing()) {
            // 관리자가 회차의 결제를 취소했다. 다음 회차를 결제하지 않은 채 남겨 두지 않고 종료한다
            ending.end(subscription, SubscriptionEnding.Ending.automatic(EndReason.SELLER));
        }
    }
}
