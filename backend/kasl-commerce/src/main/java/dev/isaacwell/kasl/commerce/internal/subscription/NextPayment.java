package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.NoConsentAction;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentStatus;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 대금을 실제로 결제하는 다음 날과 그 금액. 무료인 회차에는 결제하는 대금이 없으므로 다음 회차의 날짜와 다를 수 있다.
 *
 * @param on
 *            결제하는 날
 * @param amountWon
 *            결제하는 금액
 */
record NextPayment(LocalDate on, long amountWon) {

    /**
     * 지금 정해진 것으로 계산한다.
     *
     * @param currentWon
     *            지금 적용되는 금액
     * @param nextCycleOn
     *            다음 회차의 날짜. 더 결제하지 않거나 결제하는 중이면 {@code null}
     * @param changes
     *            지금 회차의 뒤에 적용할 금액 변경. 적용하는 순서다
     * @param today
     *            오늘
     * @return 정해진 결제가 없으면 {@code null}. 결제 예정일이 지나 구매자의 응답을 기다리는 중일 때도 없다
     */
    static @Nullable NextPayment of(long currentWon, @Nullable LocalDate nextCycleOn, List<PriceConsent> changes,
            LocalDate today) {
        if (nextCycleOn == null) {
            return null;
        }
        long amount = currentWon;
        for (PriceConsent change : changes) {
            if (amount > 0 && change.appliesOn()
                    .isAfter(nextCycleOn)) {
                break;
            }
            boolean waiting = change.status() == PriceConsentStatus.PENDING && change.introEnded() && change.appliesOn()
                    .isBefore(today);
            boolean ending = change.status() == PriceConsentStatus.DECLINED && change
                    .withoutConsent() == NoConsentAction.END;
            if (waiting || ending) {
                return null;
            }
            amount = expected(amount, change);
            if (amount > 0) {
                return new NextPayment(change.appliesOn(), amount);
            }
        }
        return amount == 0 ? null : new NextPayment(nextCycleOn, amount);
    }

    /** 응답하기 전이면, 동의하지 않아도 지금 금액으로 결제하는 변경만 지금 금액이다. */
    private static long expected(long amount, PriceConsent change) {
        return switch (change.status()) {
            case PENDING -> change.withoutConsent() == NoConsentAction.KEEP_PRICE && amount > 0
                    ? amount
                    : change.newWon();
            case CONSENTED, NOT_REQUIRED -> change.newWon();
            case DECLINED, LAPSED -> amount;
        };
    }
}
