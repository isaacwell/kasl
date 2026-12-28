package dev.isaacwell.kasl.replay.internal;

import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.jspecify.annotations.Nullable;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 다시 적용 기록의 예약 작업: 오래된 파일 정리.
 *
 * <p>
 * 기록은 DB 백업이 남는 날수({@code kasl.replay.keep-days}, 기본 60일)만큼 서버에 둔다. 그보다 오래된 시점으로는 DB를 되돌릴 수 없으므로 그 전의 기록을 다시 적용할 일도 없다.
 * 외부 PostgreSQL이면 DBA의 백업이 60일보다 오래 남을 수 있어 서버가 그 날수를 넣는다. 서버 밖 사본은 서버 작업이 감사 버킷에 따로 올리고, 버킷의 규칙이 같은 날수 뒤에 지운다.
 */
public class ReplayScheduledJobs {

    private static final Logger log = LoggerFactory.getLogger(ReplayScheduledJobs.class);

    private final @Nullable Path dir;

    private final int keepDays;

    private final Clock clock;

    /**
     * @param dir
     *            기록 폴더. {@code null}이면(개발 환경) 아무것도 하지 않는다
     * @param keepDays
     *            기록 파일을 두는 날수
     * @param clock
     *            현재 시각의 출처
     */
    public ReplayScheduledJobs(@Nullable Path dir, int keepDays, Clock clock) {
        this.dir = dir;
        this.keepDays = keepDays;
        this.clock = clock;
    }

    /**
     * 매일 00:50(한국 시간): 파일 이름의 날짜(UTC)가 보관 기간보다 오래된 파일을 지운다.
     */
    @Scheduled(cron = "0 50 0 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.replay.cleanup", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void cleanUp() {
        Path directory = dir;
        if (directory == null) {
            return;
        }
        LocalDate before = LocalDate.now(clock.withZone(ZoneOffset.UTC))
                .minusDays(keepDays);
        int deleted = ReplayFiles.deleteOlderThan(directory, before);
        if (deleted > 0) {
            log.info("오래된 다시 적용 기록 파일 {}개를 지웠습니다", deleted);
        }
    }
}
