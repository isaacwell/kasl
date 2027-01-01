package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import java.time.Clock;
import org.jspecify.annotations.Nullable;

/** 회차의 금액을 정하고 회차 주문을 만든다. 새로 결제할 때와, 복원한 뒤 업체에서 발견한 결제를 반영할 때 함께 사용한다. 정기 결제를 잠근 트랜잭션에서 호출한다. */
class CycleCharging {

    private final PriceConsentStore consents;

    private final CycleOrders cycles;

    private final ConsentTiming timing;

    private final SubscriptionAddresses addresses;

    private final Clock clock;

    CycleCharging(PriceConsentStore consents, CycleOrders cycles, ConsentTiming timing,
            SubscriptionAddresses addresses, Clock clock) {
        this.consents = consents;
        this.cycles = cycles;
        this.timing = timing;
        this.addresses = addresses;
        this.clock = clock;
    }

    /**
     * 회차의 금액.
     *
     * @param change
     *            그 회차에 적용할 금액 변경
     * @param late
     *            응답할 시간이 모자라 다음 회차로 옮길 변경인지
     */
    record Terms(@Nullable PriceConsent change, boolean late, CyclePrice price) {

        /** 결제할 금액. 결제하지 않고 종료할 회차이면 {@code null}이다. */
        @Nullable
        Long amountOrNull() {
            return price.end() ? null : Long.valueOf(price.amountWon());
        }
    }

    /**
     * 지금 결제할 금액을 정한다.
     *
     * @param postpone
     *            응답할 시간이 모자란 변경을 다음 회차로 옮기는지. 개발 환경에서 바로 결제할 때는 옮기지 않는다
     */
    Terms terms(StoredSubscription subscription, int cycleNo, boolean postpone) {
        PriceConsent change = consents.ofCycle(subscription.id(), cycleNo)
                .orElse(null);
        boolean late = postpone && change != null && timing.late(change);
        return new Terms(change, late, CyclePrice.of(subscription.amountWon(), late ? null : change));
    }

    /** 응답할 시간이 모자란 변경을 다음 회차로 옮기고, 이번 회차의 금액을 돌려준다. */
    Terms postponed(StoredSubscription subscription, Terms terms) {
        PriceConsent change = terms.change();
        if (change == null || !terms.late()) {
            return terms;
        }
        timing.postpone(subscription, change);
        return new Terms(null, false, terms.price());
    }

    /** 회차 주문을 만든다. 응답하지 않은 변경은 끝내고, 뒤에 적용할 변경의 "변경 전 금액"을 다시 맞춘다. */
    StoredOrder open(StoredSubscription subscription, int cycleNo, Terms terms) {
        PriceConsent change = terms.change();
        if (change != null) {
            consents.lapse(change.id());
        }
        long amountWon = terms.price()
                .amountWon();
        rebaseLater(subscription.id(), cycleNo, amountWon);
        BuyerAddress address = addresses.of(subscription)
                .orElseThrow(() -> new IllegalStateException("정기 결제의 구매자에게 알릴 주소가 없습니다: 정기 결제 " + subscription
                        .id()));
        return cycles.insert(subscription, cycleNo, amountWon, address, clock.instant());
    }

    /** 이 회차의 금액이 정해졌으므로 뒤에 적용할 변경의 "변경 전 금액"을 다시 맞춘다. */
    private void rebaseLater(long subscriptionId, int cycleNo, long amountWon) {
        long before = amountWon;
        for (PriceConsent later : consents.after(subscriptionId, cycleNo)) {
            consents.rebase(later.id(), before);
            before = consents.ofCycle(subscriptionId, later.appliesCycleNo())
                    .orElseThrow()
                    .expectedWon();
        }
    }
}
