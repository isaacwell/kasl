package dev.isaacwell.kasl.commerce.internal.subscription;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.NoConsentAction;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentStatus;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 다음 회차의 금액을 정하는 표. 지금 금액은 9,900원, 새 금액은 12,900원이다. */
class CyclePriceTest {

    private static final long CURRENT = 9_900;

    @Test
    @DisplayName("변경이 없으면 지금 금액이다")
    void of_noChange_keepsCurrent() {
        assertThat(CyclePrice.of(CURRENT, null)).isEqualTo(new CyclePrice(false, CURRENT));
    }

    @ParameterizedTest(name = "{0}, 동의하지 않으면 {1} → 종료 {2}, {3}원")
    @CsvSource({"CONSENTED, KEEP_PRICE, false, 12900", "CONSENTED, END, false, 12900",
            "NOT_REQUIRED, KEEP_PRICE, false, 12900", "NOT_REQUIRED, END, false, 12900",
            "PENDING, KEEP_PRICE, false, 9900", "PENDING, END, true, 0", "DECLINED, KEEP_PRICE, false, 9900",
            "DECLINED, END, true, 0", "LAPSED, KEEP_PRICE, false, 9900", "LAPSED, END, true, 0"})
    @DisplayName("구매자가 동의했거나 동의가 필요 없는 변경만 새 금액이고, 나머지는 예고한 처리대로 지금 금액을 유지하거나 종료한다")
    void of_change_appliesNewPriceOnlyWithConsent(PriceConsentStatus status, NoConsentAction action, boolean end,
            long amountWon) {
        // Given
        PriceConsent change = new PriceConsent(1, 1, 1, false, CURRENT, 12_900, action, "비용 상승", 2, LocalDate.of(
                2027, 5, 1), status, null, null, null);

        // When & Then
        assertThat(CyclePrice.of(CURRENT, change)).isEqualTo(new CyclePrice(end, amountWon));
    }
}
