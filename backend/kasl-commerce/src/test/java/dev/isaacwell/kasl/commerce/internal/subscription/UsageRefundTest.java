package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.internal.CyclePeriods;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 바로 해지할 때의 환급액. 기간은 2027년 4월 1일부터 30일까지다. */
class UsageRefundTest {

    private static final CyclePeriods.Period APRIL = new CyclePeriods.Period(LocalDate.of(2027, 4, 1), LocalDate.of(
            2027, 4, 30));

    private static UsageRefund refund(long paidWon, long refundedWon, int day, boolean dayUsed, boolean roundUp) {
        return UsageRefund.of(paidWon, refundedWon, APRIL, LocalDate.of(2027, 4, day), dayUsed, roundUp);
    }

    @ParameterizedTest(name = "{0}원, {1}일째, 해지한 날 이용 {2}, 올림 {3} → {4}원")
    @CsvSource({
            // 나누어떨어지면 1원 미만의 처리와 관계없다
            "9900, 11, true, false, 6270", "9900, 11, true, true, 6270", "9900, 11, false, false, 6600",
            "9900, 11, false, true, 6600",
            // 나누어떨어지지 않으면 네 조합의 금액이 모두 다르다
            "10000, 11, true, false, 6333", "10000, 11, true, true, 6334", "10000, 11, false, false, 6666",
            "10000, 11, false, true, 6667",
            // 첫날
            "10000, 1, true, false, 9666", "10000, 1, false, false, 10000",
            // 마지막 날
            "10000, 30, true, true, 0", "10000, 30, false, false, 333", "10000, 30, false, true, 334",
            // 가장 작은 금액
            "1, 11, true, false, 0", "1, 11, true, true, 1"})
    @DisplayName("환급액은 이용하지 않은 일수의 비율이고, 해지한 날과 1원 미만의 금액은 운영 주체가 선택한 방법으로 계산한다")
    void of_settings_calculatesUnusedDays(long paidWon, int day, boolean dayUsed, boolean roundUp, long expected) {
        assertThat(refund(paidWon, 0, day, dayUsed, roundUp).refundWon()).isEqualTo(expected);
    }

    @ParameterizedTest(name = "이미 {0}원을 환급 → {1}원")
    @CsvSource({"0, 6270", "270, 6000", "6270, 0", "9900, 0"})
    @DisplayName("이미 환급한 금액은 제외하고, 더 많이 환급했어도 0원보다 작아지지 않는다")
    void of_alreadyRefunded_subtractsAndNeverNegative(long refundedWon, long expected) {
        assertThat(refund(9_900, refundedWon, 11, true, false).refundWon()).isEqualTo(expected);
    }

    @Test
    @DisplayName("기간이 끝난 뒤에 해지하면 환급할 금액이 없고, 기간이 시작되기 전이면 전액이다")
    void of_outsidePeriod_isClamped() {
        assertThat(UsageRefund.of(9_900, 0, APRIL, LocalDate.of(2027, 5, 3), true, true)
                .refundWon()).isZero();
        assertThat(UsageRefund.of(9_900, 0, APRIL, LocalDate.of(2027, 3, 30), true, true)
                .refundWon()).isEqualTo(9_900);
    }

    @Test
    @DisplayName("환급에 남기는 계산 내역에 금액, 일수, 선택한 방법이 모두 있다")
    void toJson_values_areComplete() {
        assertThat(refund(10_000, 1_000, 11, true, true).toJson()).isEqualTo(
                """
                        {"paidWon":10000,"refundedWon":1000,"periodDays":30,"usedDays":11,"cancelDayUsed":true,"roundedUp":true,\
                        "refundWon":5334}""");
    }
}
