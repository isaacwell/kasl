package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.NoConsentAction;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentStatus;
import org.jspecify.annotations.Nullable;

/**
 * 다음 회차에 적용할 금액. 구매자가 동의하지 않은 인상은 적용하지 않는다(전자상거래법 제13조 제6항). DB의 트리거가 같은 조건을 다시 검사한다.
 *
 * @param end
 *            결제하지 않고 종료하는지
 * @param amountWon
 *            결제할 금액. 종료하면 0이다
 */
record CyclePrice(boolean end, long amountWon) {

    /**
     * 금액을 정한다.
     *
     * @param currentWon
     *            지금 적용되는 금액
     * @param change
     *            그 회차에 적용할 금액 변경. 없으면 {@code null}
     */
    static CyclePrice of(long currentWon, @Nullable PriceConsent change) {
        if (change == null) {
            return new CyclePrice(false, currentWon);
        }
        if (change.status() == PriceConsentStatus.CONSENTED || change.status() == PriceConsentStatus.NOT_REQUIRED) {
            return new CyclePrice(false, change.newWon());
        }
        return change.withoutConsent() == NoConsentAction.END
                ? new CyclePrice(true, 0)
                : new CyclePrice(false, currentWon);
    }
}
