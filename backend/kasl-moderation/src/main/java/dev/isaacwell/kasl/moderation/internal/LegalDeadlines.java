package dev.isaacwell.kasl.moderation.internal;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.function.Predicate;

/**
 * 기관 등의 요청과 저작권 게시중단의 기한 계산.
 *
 * <ul>
 * <li>기간은 일로 정했으므로 초일을 넣지 않는다(민법 제157조): 받은 날이 12월 1일이고 3일이면 말일은 12월 4일이다.
 * <li>법이 숫자로 정한 기한은 모두 역일이다(영업일이 아니다).
 * <li><b>권장 처리일</b>은 말일 그대로다. 사이트가 지킬 기한(결과 통보, 정보 제출, 통보)의 알림은 이 날로 띄운다.
 * <li><b>법정 기한</b>은 말일이 토요일·공휴일이면 그 다음 날(그다음 날도 그렇다면 또 다음 날)이다(민법 제161조). 남의 권리(이의신청, 재개 요청)를 기다리는 기한은 이 날이 지날 때까지
 * 기다린다.
 * </ul>
 */
public final class LegalDeadlines {

    private final Predicate<LocalDate> holiday;

    /**
     * @param holiday
     *            그날이 공휴일(휴일 표의 공휴일·대체공휴일·선거일·임시공휴일)인지. 토요일·일요일은 여기서 따로 본다
     */
    public LegalDeadlines(Predicate<LocalDate> holiday) {
        this.holiday = holiday;
    }

    /**
     * 그날부터 일수로 센 기한.
     *
     * @param start
     *            기산의 기준일(받은 날, 가린 날 등). 이 날은 넣지 않는다
     * @param days
     *            일수
     */
    public Deadline of(LocalDate start, int days) {
        LocalDate last = start.plusDays(days);
        return new Deadline(last, extend(last));
    }

    /**
     * 말일이 토요일·일요일·공휴일이면 그 다음 첫 평일 (민법 제161조).
     */
    public LocalDate extend(LocalDate last) {
        LocalDate day = last;
        while (closed(day)) {
            day = day.plusDays(1);
        }
        return day;
    }

    private boolean closed(LocalDate day) {
        return day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY || holiday.test(
                day);
    }

    /**
     * 기한 하나.
     *
     * @param recommended
     *            권장 처리일(말일을 늘리지 않은 날)
     * @param statutory
     *            법정 기한(말일이 토요일·공휴일이면 다음 날)
     */
    public record Deadline(LocalDate recommended, LocalDate statutory) {
    }
}
