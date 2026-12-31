package org.example.demo.clubroom;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Instant;
import java.time.LocalDate;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTask;

/**
 * 예약 작업이 스케줄러에 등록되고 잠금을 거쳐 실행되는지 확인하는 견본. 통합 테스트의 기본은 스케줄러와 잠금이 비활성화된 상태라, 작업 메소드를 직접 호출하면 잠금에서 생기는 오류가 드러나지 않는다. 하는 일의
 * 경계는 {@code ClubRoomTest}가 서비스를 호출해 확인한다.
 */
@KaslIntegrationTest(classes = DemoApplication.class, properties = "kasl.scheduling.enabled=true")
class ClubRoomJobsTest {

    private static final LocalDate LAST_DAY = LocalDate.of(2026, 3, 8);

    @Autowired
    private ScheduledAnnotationBeanPostProcessor scheduler;

    @Autowired
    private ClubRoomCodes codes;

    @Autowired
    private Settings settings;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        settings.invalidate();
    }

    /** 스케줄러에 등록된 작업. 실행하면 예약된 시각과 같은 길(잠금 포함)로 실행되고, 예외는 테스트로 전달된다. */
    private CronTask scheduledTask(String method) {
        return scheduler.getScheduledTasks()
                .stream()
                .map(ScheduledTask::getTask)
                .filter(CronTask.class::isInstance)
                .map(CronTask.class::cast)
                .filter(task -> task.toString()
                        .contains(ClubRoomJobs.class.getName())
                        && task.toString()
                                .endsWith("." + method))
                .findFirst()
                .orElseThrow();
    }

    @Test
    @DisplayName("지난 출입 번호의 삭제는 매일 4시 50분에 등록되고, 잠금을 거쳐 실행된다")
    void deleteExpired_runByScheduler_deletesUnderLock() {
        // Given
        codes.register(LAST_DAY.minusDays(6), LAST_DAY, "482913");
        clock.set(Instant.parse(LAST_DAY.plusDays(60) + "T03:00:00Z"));
        CronTask task = scheduledTask("deleteExpired");

        // When
        task.getRunnable()
                .run();

        // Then
        assertThat(task.getExpression()).isEqualTo("0 50 4 * * *");
        assertThat(jdbcClient.sql("SELECT count(*) FROM site.club_room_code")
                .query(Integer.class)
                .single()).isZero();
        assertThat(jdbcClient.sql("SELECT count(*) FROM kasl.shedlock WHERE name = 'site.club-room.purge'")
                .query(Integer.class)
                .single()).isEqualTo(1);
    }
}
