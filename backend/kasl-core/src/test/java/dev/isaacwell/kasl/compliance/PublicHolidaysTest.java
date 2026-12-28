package dev.isaacwell.kasl.compliance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.compliance.PublicHolidays.Holiday;
import dev.isaacwell.kasl.compliance.PublicHolidays.Kind;
import dev.isaacwell.kasl.compliance.PublicHolidays.LunarDates;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 「관공서의 공휴일에 관한 규정」의 규칙 계산과 음력 날짜 표.
 */
class PublicHolidaysTest {

    /** 2026·2027년 월력요항으로 확인한 공휴일(날짜, 종류, 이름 키). */
    private static final String[][] CONFIRMED_2026_2027 = {{"2026-01-01", "PUBLIC", "new-year"},
            {"2026-02-16", "PUBLIC", "seollal"}, {"2026-02-17", "PUBLIC", "seollal"},
            {"2026-02-18", "PUBLIC", "seollal"}, {"2026-03-01", "PUBLIC", "independence"},
            {"2026-03-02", "SUBSTITUTE", "independence"}, {"2026-05-01", "PUBLIC", "labor"},
            {"2026-05-05", "PUBLIC", "children"}, {"2026-05-24", "PUBLIC", "buddha"},
            {"2026-05-25", "SUBSTITUTE", "buddha"}, {"2026-06-03", "ELECTION", "local-election"},
            {"2026-06-06", "PUBLIC", "memorial"}, {"2026-07-17", "PUBLIC", "constitution"},
            {"2026-08-15", "PUBLIC", "liberation"}, {"2026-08-17", "SUBSTITUTE", "liberation"},
            {"2026-09-24", "PUBLIC", "chuseok"}, {"2026-09-25", "PUBLIC", "chuseok"},
            {"2026-09-26", "PUBLIC", "chuseok"}, {"2026-10-03", "PUBLIC", "foundation"},
            {"2026-10-05", "SUBSTITUTE", "foundation"}, {"2026-10-09", "PUBLIC", "hangul"},
            {"2026-12-25", "PUBLIC", "christmas"}, {"2027-01-01", "PUBLIC", "new-year"},
            {"2027-02-06", "PUBLIC", "seollal"}, {"2027-02-07", "PUBLIC", "seollal"},
            {"2027-02-08", "PUBLIC", "seollal"}, {"2027-02-09", "SUBSTITUTE", "seollal"},
            {"2027-03-01", "PUBLIC", "independence"}, {"2027-05-01", "PUBLIC", "labor"},
            {"2027-05-03", "SUBSTITUTE", "labor"}, {"2027-05-05", "PUBLIC", "children"},
            {"2027-05-13", "PUBLIC", "buddha"}, {"2027-06-06", "PUBLIC", "memorial"},
            {"2027-07-17", "PUBLIC", "constitution"}, {"2027-07-19", "SUBSTITUTE", "constitution"},
            {"2027-08-15", "PUBLIC", "liberation"}, {"2027-08-16", "SUBSTITUTE", "liberation"},
            {"2027-09-14", "PUBLIC", "chuseok"}, {"2027-09-15", "PUBLIC", "chuseok"},
            {"2027-09-16", "PUBLIC", "chuseok"}, {"2027-10-03", "PUBLIC", "foundation"},
            {"2027-10-04", "SUBSTITUTE", "foundation"}, {"2027-10-09", "PUBLIC", "hangul"},
            {"2027-10-11", "SUBSTITUTE", "hangul"}, {"2027-12-25", "PUBLIC", "christmas"},
            {"2027-12-27", "SUBSTITUTE", "christmas"}};

    private static Holiday holiday(String date, Kind kind, String key) {
        return new Holiday(LocalDate.parse(date), kind, key);
    }

    private static List<Holiday> substitutes(int year) {
        return PublicHolidays.of(year, List.of())
                .stream()
                .filter(holiday -> holiday.kind() == Kind.SUBSTITUTE)
                .toList();
    }

    @Nested
    @DisplayName("of 테스트")
    class OfTest {

        @Test
        @DisplayName("2026·2027년은 월력요항으로 확인한 날짜·종류와 모두 같다")
        void of_2026And2027_matchesConfirmedCalendar() {
            // Given
            List<Holiday> expected = new ArrayList<>();
            for (String[] row : CONFIRMED_2026_2027) {
                expected.add(holiday(row[0], Kind.valueOf(row[1]), row[2]));
            }

            // When
            List<Holiday> computed = new ArrayList<>(PublicHolidays.of(2026, List.of()));
            computed.addAll(PublicHolidays.of(2027, List.of()));

            // Then
            assertThat(computed).containsExactlyElementsOf(expected);
        }

        @Test
        @DisplayName("설 연휴가 일요일과 겹치면 연휴 뒤 첫 평일이 대체공휴일이다(2030년 2월 3일 일요일)")
        void of_seollalOnSunday_addsSubstituteAfterHolidays() {
            // When
            List<Holiday> found = substitutes(2030);

            // Then
            assertThat(found).contains(holiday("2030-02-05", Kind.SUBSTITUTE, "seollal"));
        }

        @Test
        @DisplayName("설날 전날이 일요일이면 연휴가 끝난 다음 날이 대체공휴일이다(2033년 1월 30일)")
        void of_seollalEveOnSunday_addsSubstituteAfterHolidays() {
            // When
            List<Holiday> found = substitutes(2033);

            // Then
            assertThat(found).contains(holiday("2033-02-02", Kind.SUBSTITUTE, "seollal"));
        }

        @Test
        @DisplayName("추석 연휴의 토요일은 대체공휴일이 없고 일요일만 있다(2029년 9월 22일 토, 23일 일)")
        void of_chuseokOnSaturdayAndSunday_substitutesOnlySunday() {
            // When
            List<Holiday> found = substitutes(2029).stream()
                    .filter(holiday -> holiday.key()
                            .equals("chuseok"))
                    .toList();

            // Then
            assertThat(found).containsExactly(holiday("2029-09-24", Kind.SUBSTITUTE, "chuseok"));
        }

        @Test
        @DisplayName("추석과 개천절이 평일에 겹치면 이름을 잇고 대체공휴일이 하루 생긴다(2028년 10월 3일)")
        void of_chuseokOverlapsFoundationDay_addsOneSubstitute() {
            // When
            List<Holiday> all = PublicHolidays.of(2028, List.of());

            // Then
            assertThat(all).contains(holiday("2028-10-03", Kind.PUBLIC, "chuseok+foundation"), holiday("2028-10-05",
                    Kind.SUBSTITUTE, "chuseok+foundation"));
        }

        @Test
        @DisplayName("어린이날과 부처님오신날이 평일에 겹치면 다음 날 하루가 대체공휴일이다(2044년 5월 5일)")
        void of_childrensDayOverlapsBuddhasBirthday_addsOneSubstitute() {
            // When
            List<Holiday> found = substitutes(2044).stream()
                    .filter(holiday -> holiday.key()
                            .contains("children"))
                    .toList();

            // Then
            assertThat(found).containsExactly(holiday("2044-05-06", Kind.SUBSTITUTE, "children+buddha"));
        }

        @Test
        @DisplayName("어린이날이 토요일이면 다음 월요일이 대체공휴일이다(2029년)")
        void of_childrensDayOnSaturday_addsMonday() {
            // When
            List<Holiday> found = substitutes(2029);

            // Then
            assertThat(found).contains(holiday("2029-05-07", Kind.SUBSTITUTE, "children"));
        }

        @Test
        @DisplayName("기독탄신일이 일요일이면 다음 날이 대체공휴일이다(2033년)")
        void of_christmasOnSunday_addsMonday() {
            // When
            List<Holiday> found = substitutes(2033);

            // Then
            assertThat(found).contains(holiday("2033-12-26", Kind.SUBSTITUTE, "christmas"));
        }

        @Test
        @DisplayName("대체공휴일이 같은 날에 겹치면 그 다음 비공휴일까지 대체공휴일이다(2036년 개천절·추석 연휴, 제3조 ②)")
        void of_substitutesCollide_movesToNextDay() {
            // When
            List<Holiday> found = substitutes(2036).stream()
                    .filter(holiday -> holiday.date()
                            .getMonthValue() == 10)
                    .toList();

            // Then
            assertThat(found).containsExactly(holiday("2036-10-06", Kind.SUBSTITUTE, "chuseok+foundation"),
                    holiday("2036-10-07", Kind.SUBSTITUTE, "chuseok"));
        }

        @Test
        @DisplayName("현충일과 1월 1일은 주말과 겹쳐도 대체공휴일이 없다")
        void of_memorialDayOnWeekend_hasNoSubstitute() {
            // When
            List<Holiday> found = substitutes(2026);

            // Then
            assertThat(found).extracting(Holiday::key)
                    .doesNotContain("memorial", "new-year");
        }

        @Test
        @DisplayName("사이트가 더한 임시공휴일·선거일에는 대체공휴일이 오지 않고 그 다음 비공휴일로 간다")
        void of_otherHolidayOnSubstitute_skipsIt() {
            // When
            List<Holiday> found = PublicHolidays.of(2027, List.of(LocalDate.of(2027, 12, 27)))
                    .stream()
                    .filter(holiday -> holiday.key()
                            .equals("christmas") && holiday.kind() == Kind.SUBSTITUTE)
                    .toList();

            // Then
            assertThat(found).containsExactly(holiday("2027-12-28", Kind.SUBSTITUTE, "christmas"));
        }

        @Test
        @DisplayName("음력 날짜 표에 없는 해는 계산하지 않는다")
        void of_yearOutsideTable_throws() {
            // When / Then
            assertThatThrownBy(() -> PublicHolidays.of(2051, List.of())).isInstanceOf(
                    IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("LUNAR_HOLIDAY_DATES 테스트")
    class LunarHolidayDatesTest {

        @Test
        @DisplayName("표는 2026년부터 2050년까지 빠진 해 없이 있다")
        void lunarHolidayDates_covers2026To2050() {
            // When
            List<Integer> years = new ArrayList<>(ComplianceDefaults.LUNAR_HOLIDAY_DATES.keySet());

            // Then
            assertThat(years).hasSize(25)
                    .startsWith(2026)
                    .endsWith(2050);
            assertThat(List.of(PublicHolidays.covers(2025), PublicHolidays.covers(2050), PublicHolidays.covers(
                    2051))).containsExactly(false, true, false);
        }

        @Test
        @DisplayName("해마다 설날·부처님오신날·추석이 그 해 안의 음력으로 맞는 자리에 있다")
        void lunarHolidayDates_datesAreInLunarRange() {
            // Given
            List<String> wrong = new ArrayList<>();

            // When
            for (Map.Entry<Integer, LunarDates> entry : ComplianceDefaults.LUNAR_HOLIDAY_DATES.entrySet()) {
                LunarDates dates = entry.getValue();
                long buddha = ChronoUnit.DAYS.between(dates.seollal(), dates.buddhasBirthday());
                long chuseok = ChronoUnit.DAYS.between(dates.seollal(), dates.chuseok());
                boolean sameYear = dates.seollal()
                        .getYear() == entry.getKey()
                        && dates.chuseok()
                                .getYear() == entry.getKey();
                // 설날은 양력 1월 21일~2월 20일, 음력 4월 8일은 설날 뒤 3개월 7일(윤달이면 한 달 더), 8월 15일은 7개월 14일(윤달이면 한 달 더)
                boolean seollalRange = !dates.seollal()
                        .isBefore(LocalDate.of(entry.getKey(), 1, 21))
                        && !dates.seollal()
                                .isAfter(LocalDate.of(entry.getKey(), 2, 20));
                if (!sameYear || !seollalRange || buddha < 94 || buddha > 127 || chuseok < 217 || chuseok > 254) {
                    wrong.add(entry.getKey() + ": " + dates);
                }
            }

            // Then
            assertThat(wrong).isEmpty();
        }
    }
}
