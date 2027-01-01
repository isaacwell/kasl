package dev.isaacwell.kasl.commerce.internal.withdrawal;

import dev.isaacwell.kasl.compliance.BusinessDays;
import dev.isaacwell.kasl.compliance.PublicHolidays;
import java.time.LocalDate;
import java.util.Optional;

/**
 * 공휴일을 아는 해에서만 영업일을 계산한다. 공휴일 표의 마지막 해를 넘어가면 예외 대신 정할 수 없다고 알린다: 조회하는 화면이나 주문의 확인이 달력 때문에 실패하지 않게 한다.
 */
final class CoveredDays {

    private CoveredDays() {
    }

    /** 다음 날부터 계산해 그 영업일째가 되는 날. 계산하는 동안 공휴일을 알 수 없는 해에 도달하면 비어 있다. */
    static Optional<LocalDate> add(BusinessDays days, LocalDate start, int count, BusinessDays.Saturday saturday) {
        LocalDate day = start;
        for (int counted = 0; counted < count;) {
            day = day.plusDays(1);
            if (!PublicHolidays.covers(day.getYear())) {
                return Optional.empty();
            }
            if (days.isBusinessDay(day, saturday)) {
                counted++;
            }
        }
        return Optional.of(day);
    }
}
