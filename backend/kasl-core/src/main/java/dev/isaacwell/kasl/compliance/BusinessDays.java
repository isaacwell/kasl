package dev.isaacwell.kasl.compliance;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;

/**
 * 법령이 "영업일"로 정한 기한의 계산. 예: 대금의 환급({@link ComplianceDefaults#REFUND_BUSINESS_DAYS}), 선지급식 통신판매의
 * 공급({@link ComplianceDefaults#PREPAID_SUPPLY_BUSINESS_DAYS}). 코어가 빈으로 내놓고, 관리자가 휴일 화면에 등록한 임시공휴일과 선거일을 반영한다.
 *
 * <ul>
 * <li><b>기산일</b>: 초일을 넣지 않는다(R-CIVIL 제157조. 다른 법령에 정한 것이 없으면 제155조에 따라 이 규정으로 계산한다). 상품을 돌려받은 날이 월요일이면 화요일이 1영업일이다.
 * <li><b>영업일이 아닌 날</b>: 일요일, 공휴일, 대체공휴일, 선거일, 임시공휴일(R-HOLIDAY 제2조·제3조).
 * <li><b>토요일</b>: 부르는 쪽이 {@link Saturday}로 정한다. R-ECOMM 법과 시행령은 "영업일"을 쓰면서 뜻을 정하지 않았고, 토요일은 R-HOLIDAY의 공휴일이 아니며,
 * R-CIVIL 제161조는 기간의 말일이 토요일일 때만 정한다.
 * <li><b>운영 주체의 자체 휴무일</b>(창립기념일 등)은 영업일로 센다: 법령에 근거가 없어, 빼면 스스로 정한 휴무로 법정 기한을 늘리게 된다.
 * </ul>
 */
public final class BusinessDays {

    /** 토요일을 영업일로 셀지. 법령이 정하지 않아 기본값이 없다. */
    public enum Saturday {

        /** 영업일로 센다. 기한이 더 이르다. 돌려준 날이 토요일일 수 있다. */
        BUSINESS_DAY,

        /** 영업일로 세지 않는다. */
        DAY_OFF
    }

    private final IntFunction<? extends Collection<LocalDate>> declaredHolidays;

    /**
     * 앱에서는 빈을 주입받는다. 직접 만드는 것은 DB 없이 도는 단위 테스트에서다.
     *
     * @param declaredHolidays
     *            한 해의, 규칙으로 계산할 수 없는 공휴일(임시공휴일, 관리자가 등록한 선거일). 자체 휴무일은 넣지 않는다
     */
    public BusinessDays(IntFunction<? extends Collection<LocalDate>> declaredHolidays) {
        this.declaredHolidays = declaredHolidays;
    }

    /**
     * 기준일의 다음 날부터 세어 그 영업일째가 되는 날. 그날이 끝날 때까지가 기한이다.
     *
     * @param start
     *            기준이 되는 일이 있었던 날(한국 시간). 이 날은 세지 않는다
     * @param days
     *            영업일의 수(1 이상)
     * @param saturday
     *            토요일을 영업일로 셀지
     * @throws IllegalArgumentException
     *             날수가 1보다 작을 때, 세는 동안 공휴일을 계산할 수 없는 해({@link PublicHolidays#covers(int)})에 닿을 때
     */
    public LocalDate add(LocalDate start, int days, Saturday saturday) {
        if (days < 1) {
            throw new IllegalArgumentException("영업일의 수는 1 이상이어야 합니다: " + days);
        }
        Map<Integer, Set<LocalDate>> holidays = new HashMap<>();
        LocalDate day = start;
        int counted = 0;
        while (counted < days) {
            day = day.plusDays(1);
            if (isBusinessDay(day, saturday, holidays)) {
                counted++;
            }
        }
        return day;
    }

    /**
     * 그날이 영업일인지.
     *
     * @param day
     *            날짜(한국 시간)
     * @param saturday
     *            토요일을 영업일로 셀지
     * @throws IllegalArgumentException
     *             공휴일을 계산할 수 없는 해일 때
     */
    public boolean isBusinessDay(LocalDate day, Saturday saturday) {
        return isBusinessDay(day, saturday, new HashMap<>());
    }

    private boolean isBusinessDay(LocalDate day, Saturday saturday, Map<Integer, Set<LocalDate>> holidays) {
        // 주말이라도 계산할 수 없는 해는 먼저 알린다: 같은 해의 날짜에 답이 있다가 없다가 하지 않게 한다
        Set<LocalDate> ofYear = holidays.computeIfAbsent(day.getYear(), this::holidaysOf);
        DayOfWeek dayOfWeek = day.getDayOfWeek();
        if (dayOfWeek == DayOfWeek.SUNDAY || (dayOfWeek == DayOfWeek.SATURDAY && saturday == Saturday.DAY_OFF)) {
            return false;
        }
        return !ofYear.contains(day);
    }

    private Set<LocalDate> holidaysOf(int year) {
        if (!PublicHolidays.covers(year)) {
            throw new IllegalArgumentException("공휴일을 계산할 수 없는 해라서 영업일을 셀 수 없습니다: " + year + ". 계산할 수 있는 해는 "
                    + ComplianceDefaults.LUNAR_HOLIDAY_DATES.firstKey() + "~" + ComplianceDefaults.LUNAR_HOLIDAY_DATES
                            .lastKey()
                    + "년입니다");
        }
        List<LocalDate> declared = List.copyOf(declaredHolidays.apply(year));
        Set<LocalDate> days = new HashSet<>(declared);
        for (PublicHolidays.Holiday holiday : PublicHolidays.of(year, declared)) {
            days.add(holiday.date());
        }
        return days;
    }
}
