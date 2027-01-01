package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.CycleUnit;
import dev.isaacwell.kasl.commerce.RecurringTerms;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import org.jspecify.annotations.Nullable;

/**
 * 회차마다의 이용 기간. 늘 첫 기간의 시작일에서 계산한다: 직전 회차에서 한 달씩 더하면 31일에 시작한 정기 결제가 2월을 지난 뒤 28일로 밀린다.
 *
 * @param anchorOn
 *            첫 기간의 시작일
 * @param unit
 *            주기의 단위
 * @param count
 *            주기의 개수
 */
public record CyclePeriods(LocalDate anchorOn, CycleUnit unit, int count) {

    private static final int MONTHS_PER_YEAR = 12;

    /** 그날 결제해 시작하는 정기 결제의 기간. */
    public static CyclePeriods starting(LocalDate day, RecurringTerms terms) {
        return new CyclePeriods(day, terms.cycleUnit(), terms.cycleCount());
    }

    /**
     * 그날 결제해 시작하면 정상 금액을 처음 결제하는 날. 구매자에게 동의를 받는 금액 변경의 적용일과 같다.
     *
     * @return 처음 회차의 할인·무료가 없으면 {@code null}. 첫 결제부터 정상 금액이다
     */
    public static @Nullable LocalDate regularChargeOn(LocalDate day, RecurringTerms terms) {
        return terms.introCycles() == 0 ? null : starting(day, terms).startOf(terms.introCycles() + 1);
    }

    /**
     * 이용 기간. 첫날과 마지막 날을 포함한다.
     */
    public record Period(LocalDate start, LocalDate end) {

        /** 기간의 일수. */
        public int days() {
            return Math.toIntExact(ChronoUnit.DAYS.between(start, end) + 1);
        }
    }

    /** 그 회차의 첫날. 결제 예정일이기도 하다. 그 달에 없는 날이면 그 달의 마지막 날이다. */
    public LocalDate startOf(int cycleNo) {
        long steps = Math.multiplyExact((long) count, cycleNo - 1L);
        return unit == CycleUnit.MONTH ? anchorOn.plusMonths(steps) : anchorOn.plusYears(steps);
    }

    /** 그 회차의 기간. */
    public Period of(int cycleNo) {
        return new Period(startOf(cycleNo), startOf(cycleNo + 1).minusDays(1));
    }

    /** 결제 예정일이 그날이거나 그 뒤인 첫 회차. {@code from}보다 앞선 회차는 고르지 않는다. */
    public int firstCycleFrom(int from, LocalDate date) {
        int cycleNo = from;
        while (startOf(cycleNo).isBefore(date)) {
            cycleNo++;
        }
        return cycleNo;
    }

    /** 자동으로 갱신되기 전에 종료일을 알려야 하는 주기인지. 거래 기간이 2개월 이내이면 알리지 않아도 된다(방문판매법 제30조 제3항 단서). */
    public boolean endDateNoticeRequired() {
        long months = (long) count * (unit == CycleUnit.YEAR ? MONTHS_PER_YEAR : 1);
        return months > ComplianceDefaults.CONTINUOUS_TRADE_EXPIRY_NOTICE_EXEMPT_MONTHS;
    }
}
