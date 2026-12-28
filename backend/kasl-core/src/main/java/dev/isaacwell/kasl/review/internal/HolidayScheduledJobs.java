package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.review.WorkCalendar;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 법정 공휴일을 휴일 표에 넣는 예약 작업. 매일 00:02(한국 시간)와 앱이 뜬 뒤({@link HolidaySyncOnStart}) 돈다. 여러 인스턴스가 함께 떠도 잠금으로 한 곳에서만 돈다. 같은 날 두
 * 번 돌아도 이미 넣은 날은 넣지 않는다.
 */
public class HolidayScheduledJobs {

    private final WorkCalendar calendar;

    /**
     * @param calendar
     *            근무 시간 외 판정의 달력
     */
    public HolidayScheduledJobs(WorkCalendar calendar) {
        this.calendar = calendar;
    }

    /**
     * 올해와 내년의 법정 공휴일을 규칙으로 계산해 오늘 이후의 빠진 날을 넣고, 바뀐 규칙에 맞춰 오늘 이후의 KASL 행을 고친다. 자정 바로 뒤라 그날의 기록보다 먼저 넣는다.
     */
    @Scheduled(cron = "0 2 0 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.review.holiday-sync", lockAtMostFor = "PT10M", lockAtLeastFor = "PT20S")
    public void syncPublicHolidays() {
        calendar.syncPublicHolidays();
    }
}
