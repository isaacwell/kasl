package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.SubscriptionStatus;
import java.util.Map;
import java.util.Set;

/**
 * 정기 결제의 상태를 변경할 수 있는 경우. 종료된 정기 결제는 다시 시작하지 않는다.
 */
final class SubscriptionTransitions {

    private static final Map<SubscriptionStatus, Set<SubscriptionStatus>> ALLOWED = Map.of(
            SubscriptionStatus.ACTIVE, Set.of(SubscriptionStatus.PAYMENT_FAILED, SubscriptionStatus.CANCEL_SCHEDULED,
                    SubscriptionStatus.ENDED),
            SubscriptionStatus.PAYMENT_FAILED, Set.of(SubscriptionStatus.ACTIVE, SubscriptionStatus.CANCEL_SCHEDULED,
                    SubscriptionStatus.ENDED),
            SubscriptionStatus.CANCEL_SCHEDULED, Set.of(SubscriptionStatus.ACTIVE, SubscriptionStatus.ENDED),
            SubscriptionStatus.ENDED, Set.of());

    private SubscriptionTransitions() {
    }

    static boolean allowed(SubscriptionStatus from, SubscriptionStatus to) {
        return (from == to && from != SubscriptionStatus.ENDED) || ALLOWED.getOrDefault(from, Set.of())
                .contains(to);
    }

    static void require(SubscriptionStatus from, SubscriptionStatus to) {
        if (!allowed(from, to)) {
            throw new IllegalStateException("정기 결제의 상태를 " + from + "에서 " + to + "로 변경할 수 없습니다");
        }
    }
}
