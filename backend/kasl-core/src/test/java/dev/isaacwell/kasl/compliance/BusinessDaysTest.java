package dev.isaacwell.kasl.compliance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.compliance.BusinessDays.Saturday;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BusinessDaysTest {

    private static BusinessDays createDays(LocalDate... declared) {
        return new BusinessDays(year -> List.of(declared)
                .stream()
                .filter(day -> day.getYear() == year)
                .toList());
    }

    @Nested
    @DisplayName("add 테스트")
    class AddTest {

        @ParameterizedTest(name = "{0}부터 {1}영업일, 토요일 {2}: {3}")
        @CsvSource({
                // 월요일에 돌려받으면 화요일이 1영업일이다
                "2026-12-07, 3, DAY_OFF, 2026-12-10",
                // 금요일(기독탄신일)과 주말을 건너뛴다
                "2026-12-23, 3, DAY_OFF, 2026-12-29",
                // 토요일을 영업일로 세면 하루 이르다
                "2026-12-23, 3, BUSINESS_DAY, 2026-12-28",
                // 말일이 토요일이어도 옮기지 않는다
                "2026-12-10, 2, BUSINESS_DAY, 2026-12-12",
                // 기준일이 휴일이어도 다음 날부터 센다
                "2026-12-25, 1, DAY_OFF, 2026-12-28",
                // 대체공휴일: 2027-10-03(개천절, 일) → 10-04(월)
                "2027-10-01, 1, DAY_OFF, 2027-10-05",
                // 해를 넘겨 1월 1일을 건너뛴다. 기준일의 해는 계산할 수 없어도 된다
                "2025-12-31, 1, DAY_OFF, 2026-01-02"})
        @DisplayName("기준일을 넣지 않고 세며 일요일과 공휴일·대체공휴일을 건너뛴다. 토요일은 부르는 쪽이 정한다")
        void add_calendar_skipsHolidays(LocalDate start, int days, Saturday saturday, LocalDate expected) {
            // When
            LocalDate last = createDays().add(start, days, saturday);

            // Then
            assertThat(last).isEqualTo(expected);
        }

        @Test
        @DisplayName("관리자가 등록한 임시공휴일을 건너뛴다")
        void add_declaredHoliday_isSkipped() {
            // When
            LocalDate last = createDays(LocalDate.of(2026, 12, 8)).add(LocalDate.of(2026, 12, 7), 3, Saturday.DAY_OFF);

            // Then
            assertThat(last).isEqualTo(LocalDate.of(2026, 12, 11));
        }

        @Test
        @DisplayName("세는 동안 공휴일을 계산할 수 없는 해에 닿으면 그 해와 계산할 수 있는 범위를 알리고 실패한다")
        void add_uncoveredYear_isRejected() {
            // When / Then
            assertThatThrownBy(() -> createDays().add(LocalDate.of(2050, 12, 30), 3, Saturday.DAY_OFF))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("2051")
                    .hasMessageContaining("2026~2050년");
        }

        @Test
        @DisplayName("날수가 1보다 작으면 실패한다")
        void add_nonPositiveDays_isRejected() {
            // When / Then
            assertThatThrownBy(() -> createDays().add(LocalDate.of(2026, 12, 7), 0, Saturday.DAY_OFF))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("1 이상");
        }
    }

    @Nested
    @DisplayName("isBusinessDay 테스트")
    class IsBusinessDayTest {

        @ParameterizedTest(name = "{0}, 토요일 {1}: {2}")
        @CsvSource({"2026-12-07, DAY_OFF, true", "2026-12-12, DAY_OFF, false", "2026-12-12, BUSINESS_DAY, true",
                "2026-12-13, BUSINESS_DAY, false", "2026-12-25, BUSINESS_DAY, false",
                "2026-06-03, DAY_OFF, false"})
        @DisplayName("일요일, 공휴일, 선거일은 영업일이 아니고 토요일은 부르는 쪽이 정한다")
        void isBusinessDay_eachDay_followsRules(LocalDate day, Saturday saturday, boolean expected) {
            // When
            boolean business = createDays().isBusinessDay(day, saturday);

            // Then
            assertThat(business).isEqualTo(expected);
        }
    }
}
