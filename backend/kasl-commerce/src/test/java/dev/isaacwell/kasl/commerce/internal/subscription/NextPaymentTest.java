package dev.isaacwell.kasl.commerce.internal.subscription;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.NoConsentAction;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentStatus;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 대금을 결제하는 다음 날. 다음 회차는 2월 1일이고 오늘은 1월 10일이다. */
class NextPaymentTest {

    private static final LocalDate NEXT_CYCLE = LocalDate.of(2026, 2, 1);

    private static final LocalDate TODAY = LocalDate.of(2026, 1, 10);

    private static PriceConsent change(int cycleNo, String on, long oldWon, long newWon, NoConsentAction action,
            PriceConsentStatus status) {
        return new PriceConsent(1, 1, 1, true, oldWon, newWon, action, null, cycleNo, LocalDate.parse(on), status, null,
                null, null);
    }

    private static @Nullable String shown(@Nullable NextPayment next) {
        return next == null ? null : next.on() + " " + next.amountWon();
    }

    @ParameterizedTest(name = "지금 {0}원, {1}부터 9,900원, {2}, {3} → {4}")
    @DisplayName("무료이면 정상 금액을 처음 결제하는 날이고, 할인이면 다음 회차의 날짜와 할인 금액이다")
    @CsvSource(nullValues = "없음", value = {"0, 2026-04-01, END, PENDING, 2026-04-01 9900",
            "0, 2026-02-01, END, CONSENTED, 2026-02-01 9900", "0, 2026-02-01, END, DECLINED, 없음",
            "0, 2026-02-01, KEEP_PRICE, PENDING, 2026-02-01 9900", "0, 2026-02-01, KEEP_PRICE, DECLINED, 없음",
            "4900, 2026-04-01, END, PENDING, 2026-02-01 4900", "4900, 2026-02-01, END, PENDING, 2026-02-01 9900",
            "4900, 2026-02-01, KEEP_PRICE, PENDING, 2026-02-01 4900",
            "4900, 2026-02-01, KEEP_PRICE, CONSENTED, 2026-02-01 9900"})
    void of_introEnd_returnsDayThatCharges(long currentWon, String on, NoConsentAction action,
            PriceConsentStatus status, @Nullable String expected) {
        // Given
        List<PriceConsent> changes = List.of(change(on.startsWith("2026-02") ? 2 : 4, on, currentWon, 9_900, action,
                status));

        // When
        NextPayment next = NextPayment.of(currentWon, NEXT_CYCLE, changes, TODAY);

        // Then
        assertThat(shown(next)).isEqualTo(expected);
    }

    @Test
    @DisplayName("결제 예정일이 지나 구매자의 응답을 기다리거나 더 결제하지 않으면 정해진 결제가 없다")
    void of_waitingOrStopped_isNull() {
        // Given
        List<PriceConsent> pending = List.of(change(2, "2026-02-01", 0, 9_900, NoConsentAction.END,
                PriceConsentStatus.PENDING));

        // When & Then
        assertThat(NextPayment.of(0, NEXT_CYCLE, pending, LocalDate.of(2026, 2, 3))).isNull();
        assertThat(NextPayment.of(9_900, null, List.of(), TODAY)).isNull();
    }
}
