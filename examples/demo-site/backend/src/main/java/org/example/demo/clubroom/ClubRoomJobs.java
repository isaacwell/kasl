package org.example.demo.clubroom;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 모임방의 예약 작업. 예약된 시각에 실행되는 메소드는 void로 선언한다. {@code int} 같은 기본형을 반환하면 ShedLock이 예외를 던져 작업이 실행되지 않는다. 하는 일은 서비스에 두고 테스트도
 * 서비스를 호출한다. 작업의 등록과 잠금은 {@code ClubRoomJobsTest}가 스케줄러를 활성화해 확인한다.
 */
public class ClubRoomJobs {

    private static final Logger log = LoggerFactory.getLogger(ClubRoomJobs.class);

    private final ClubRoomCodes codes;

    ClubRoomJobs(ClubRoomCodes codes) {
        this.codes = codes;
    }

    /**
     * 매일 04:50(한국 시간): 기간이 지난 출입 번호를 삭제한다. 앱이 여럿이면 잠금을 잡은 하나만 실행한다. 잠금은 작업이 끝나면 풀리고, 앱이 도중에 종료되면 {@code lockAtMostFor}
     * 뒤에 풀린다. {@code lockAtLeastFor}는 시계가 조금 다른 앱이 바로 이어 실행하지 않게 한다.
     */
    @Scheduled(cron = "0 50 4 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "site.club-room.purge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void deleteExpired() {
        int deleted = codes.deleteExpired();
        if (deleted > 0) {
            log.info("기간이 지난 모임방 출입 번호 {}개를 삭제했습니다", deleted);
        }
    }
}
