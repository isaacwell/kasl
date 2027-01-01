package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.internal.CyclePeriods;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.CycleUnit;
import dev.isaacwell.kasl.commerce.internal.CyclePeriods.Period;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 회차마다의 기간과 결제 예정일. */
class CyclePeriodsTest {

    private static List<String> starts(String anchor, CycleUnit unit, int count, int cycles) {
        CyclePeriods periods = new CyclePeriods(LocalDate.parse(anchor), unit, count);
        return IntStream.rangeClosed(1, cycles)
                .mapToObj(cycle -> periods.startOf(cycle)
                        .toString())
                .toList();
    }

    @Test
    @DisplayName("31일에 시작한 월간 정기 결제는 31일이 없는 달에만 마지막 날에 결제하고, 다음 달에는 31일로 돌아온다")
    void startOf_monthlyFrom31st_returnsTo31stAfterShortMonth() {
        assertThat(starts("2027-01-31", CycleUnit.MONTH, 1, 5)).containsExactly("2027-01-31", "2027-02-28",
                "2027-03-31", "2027-04-30", "2027-05-31");
    }

    @Test
    @DisplayName("30일에 시작한 월간 정기 결제는 윤년의 2월에 29일에 결제한다")
    void startOf_monthlyFrom30thInLeapYear_chargesOnFeb29() {
        assertThat(starts("2028-01-30", CycleUnit.MONTH, 1, 3)).containsExactly("2028-01-30", "2028-02-29",
                "2028-03-30");
    }

    @Test
    @DisplayName("2월 29일에 시작한 연간 정기 결제는 평년에 2월 28일, 다음 윤년에 2월 29일에 결제한다")
    void startOf_yearlyFromFeb29_returnsToFeb29InNextLeapYear() {
        assertThat(starts("2028-02-29", CycleUnit.YEAR, 1, 5)).containsExactly("2028-02-29", "2029-02-28",
                "2030-02-28", "2031-02-28", "2032-02-29");
    }

    @Test
    @DisplayName("3개월마다 결제하는 정기 결제는 해를 넘겨도 첫날을 기준으로 계산한다")
    void startOf_everyThreeMonths_crossesYear() {
        assertThat(starts("2027-11-30", CycleUnit.MONTH, 3, 3)).containsExactly("2027-11-30", "2028-02-29",
                "2028-05-30");
    }

    @Test
    @DisplayName("기간의 일수는 그 달의 길이를 따르고, 연간 기간은 윤일이 있으면 366일이다")
    void of_monthlyAndYearly_countsBothEnds() {
        // Given
        CyclePeriods monthly = new CyclePeriods(LocalDate.of(2027, 2, 1), CycleUnit.MONTH, 1);
        CyclePeriods yearly = new CyclePeriods(LocalDate.of(2027, 3, 1), CycleUnit.YEAR, 1);

        // When & Then
        assertThat(monthly.of(1)).isEqualTo(new Period(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28)));
        assertThat(monthly.of(1)
                .days()).isEqualTo(28);
        assertThat(yearly.of(1)
                .days()).isEqualTo(366);
        assertThat(yearly.of(2)
                .days()).isEqualTo(365);
    }

    @Test
    @DisplayName("어느 날에 시작해도 앞 회차의 마지막 날 다음 날에 다음 회차가 시작되어 겹치거나 빈 날이 없다")
    void of_everyAnchorInTwoYears_periodsAreContiguous() {
        LocalDate first = LocalDate.of(2027, 1, 1);
        for (LocalDate anchor = first; anchor.isBefore(first.plusYears(2)); anchor = anchor.plusDays(1)) {
            CyclePeriods periods = new CyclePeriods(anchor, CycleUnit.MONTH, 1);
            for (int cycle = 1; cycle < 26; cycle++) {
                assertThat(periods.of(cycle + 1)
                        .start()).as("%s에 시작한 정기 결제의 %d회차 다음 날", anchor, cycle)
                        .isEqualTo(periods.of(cycle)
                                .end()
                                .plusDays(1));
            }
        }
    }

    @ParameterizedTest(name = "{0}회차부터 {1} 이후 → {2}회차")
    @CsvSource({"2, 2027-02-28, 2", "2, 2027-03-01, 3", "2, 2027-03-31, 3", "4, 2027-02-01, 4"})
    @DisplayName("적용 시작일이거나 그 뒤에 결제하는 첫 회차를 선택하고, 이미 지난 회차는 선택하지 않는다")
    void firstCycleFrom_date_selectsFirstChargeOnOrAfter(int from, LocalDate date, int expected) {
        assertThat(new CyclePeriods(LocalDate.of(2027, 1, 31), CycleUnit.MONTH, 1).firstCycleFrom(from, date))
                .isEqualTo(expected);
    }

    @ParameterizedTest(name = "{1}{0} → {2}")
    @CsvSource({"MONTH, 1, false", "MONTH, 2, false", "MONTH, 3, true", "YEAR, 1, true"})
    @DisplayName("종료일은 주기가 2개월을 넘는 정기 결제에만 알린다")
    void endDateNoticeRequired_cycleLength_exemptsTwoMonthsOrLess(CycleUnit unit, int count, boolean expected) {
        assertThat(new CyclePeriods(LocalDate.of(2027, 1, 1), unit, count).endDateNoticeRequired()).isEqualTo(
                expected);
    }
}
