package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.internal.CyclePeriods;
import dev.isaacwell.kasl.commerce.CancellationQuote;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RefundCalculation;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import tools.jackson.databind.json.JsonMapper;

/**
 * 바로 종료할 때의 환급액: 결제 금액 − 결제 금액 × 이용한 일수 ÷ 기간의 일수 − 이미 환급한 금액. 0보다 작으면 0이다. 실제로 공급한 대가를 넘는 대금은 환급해야 한다(방문판매법 제32조
 * 제1항·제3항).
 */
record UsageRefund(long paidWon, long refundedWon, int periodDays, int usedDays, boolean cancelDayUsed,
        boolean roundedUp, long refundWon) implements CancellationQuote.Calculation {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    /**
     * 환급액을 계산한다. 나눗셈은 한 번만 하고 그 결과를 올리거나 버린다: 이용한 금액을 먼저 반올림하면 환급액이 선택한 방향과 반대로 달라진다.
     *
     * @param paidWon
     *            이번 회차의 결제 금액
     * @param refundedWon
     *            이미 환급했거나 환급을 요청한 금액
     * @param period
     *            이번 회차의 기간
     * @param cancelOn
     *            해지하는 날
     * @param cancelDayUsed
     *            해지하는 날을 이용한 날에 포함하는지
     * @param roundUp
     *            1원 미만의 환급액을 올리는지
     */
    static UsageRefund of(long paidWon, long refundedWon, CyclePeriods.Period period, LocalDate cancelOn,
            boolean cancelDayUsed, boolean roundUp) {
        int days = period.days();
        long elapsed = ChronoUnit.DAYS.between(period.start(), cancelOn) + (cancelDayUsed ? 1 : 0);
        int used = Math.toIntExact(Math.clamp(elapsed, 0L, days));
        BigInteger[] unused = BigInteger.valueOf(paidWon)
                .multiply(BigInteger.valueOf((long) days - used))
                .divideAndRemainder(BigInteger.valueOf(days));
        long amount = unused[0].longValueExact() + (roundUp && unused[1].signum() > 0 ? 1 : 0);
        return new UsageRefund(paidWon, refundedWon, days, used, cancelDayUsed, roundUp, Math.max(0, amount
                - refundedWon));
    }

    /** 환급 행에 남기는 계산 내역. */
    String toJson() {
        return JSON.createObjectNode()
                .put("paidWon", paidWon)
                .put("refundedWon", refundedWon)
                .put("periodDays", periodDays)
                .put("usedDays", usedDays)
                .put("cancelDayUsed", cancelDayUsed)
                .put("roundedUp", roundedUp)
                .put("refundWon", refundWon)
                .toString();
    }

    RefundCalculation toDto() {
        return new RefundCalculation(paidWon, refundedWon, periodDays, usedDays, cancelDayUsed, roundedUp);
    }
}
