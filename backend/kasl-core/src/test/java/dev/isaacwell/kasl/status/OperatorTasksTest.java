package dev.isaacwell.kasl.status;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.isaacwell.kasl.status.internal.HostJobStatusReader;
import dev.isaacwell.kasl.status.internal.OperatorTaskStatus;
import dev.isaacwell.kasl.status.internal.OperatorTasks;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 운영자 정기 작업: 마지막 실시와 다음 기한, 기한 지남·문제 있음·기록 없음(한 주기 뒤), 자체 구성으로 바꾼 백업 역할의 복원 연습, 결과 파일 폴더가 없는 구성.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class OperatorTasksTest {

    /** 테스트 시계의 처음 시각(2026-01-01T00:00Z)보다 앞에 적은 점검. 다음 기한은 2026-01-31 끝(한국 시간). */
    private static final String REVIEW = """
            {"schema": 1, "job": "server-access-review", "started_at": "2025-12-05T01:00:00Z",
             "finished_at": "2025-12-05T01:00:00Z", "result": "RESULT", "message": "11월분 확인, 이상 없음",
             "next_expected_by": "2026-01-31T15:00:00Z"}
            """;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private MutableClock clock;

    @TempDir
    private Path statusDir;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    @AfterEach
    void cleanUpAfter() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private OperatorTasks createTasks(List<String> externalRoles) {
        return new OperatorTasks(new HostJobStatusReader(statusDir), true, externalRoles, jdbcClient, clock);
    }

    private void createReview(String result) {
        try {
            Files.writeString(statusDir.resolve(OperatorTasks.SERVER_ACCESS_REVIEW + ".json"), REVIEW.replace(
                    "RESULT", result));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static OperatorTaskStatus find(List<OperatorTaskStatus> statuses, String job) {
        return statuses.stream()
                .filter(status -> status.job()
                        .equals(job))
                .findFirst()
                .orElseThrow();
    }

    @Nested
    @DisplayName("current 테스트")
    class CurrentTest {

        @Test
        @DisplayName("적은 점검이 있으면 마지막 실시 시각과 서버가 적은 다음 기한을 보이고 문제는 없다")
        void current_recordedReview_showsLastAndDue() {
            // Given
            createReview("ok");

            // When
            OperatorTaskStatus review = find(createTasks(List.of()).current(), OperatorTasks.SERVER_ACCESS_REVIEW);

            // Then
            assertThat(review).extracting(OperatorTaskStatus::lastDoneAt, OperatorTaskStatus::dueBy,
                    OperatorTaskStatus::problem)
                    .containsExactly(Instant.parse("2025-12-05T01:00:00Z"), Instant.parse("2026-01-31T15:00:00Z"),
                            null);
        }

        @Test
        @DisplayName("다음 기한이 지나면 밀림으로 본다")
        void current_dueByPassed_isOverdue() {
            // Given
            createReview("ok");
            clock.advance(Duration.ofDays(31));

            // When
            OperatorTaskStatus review = find(createTasks(List.of()).current(), OperatorTasks.SERVER_ACCESS_REVIEW);

            // Then
            assertThat(review.problem()).isEqualTo(HostJobProblem.OVERDUE);
        }

        @Test
        @DisplayName("마지막 결과가 문제 있음이면 기한 안이어도 알린다")
        void current_failedResult_isFailed() {
            // Given
            createReview("failed");

            // When
            OperatorTaskStatus review = find(createTasks(List.of()).current(), OperatorTasks.SERVER_ACCESS_REVIEW);

            // Then
            assertThat(review.problem()).isEqualTo(HostJobProblem.FAILED);
        }

        @Test
        @DisplayName("기록이 없으면 처음 없던 달의 다음 달이 끝날 때까지는 알리지 않는다")
        void current_missingWithinInterval_isQuiet() {
            // Given
            OperatorTasks tasks = createTasks(List.of());
            tasks.recordMissing();
            clock.advance(Duration.ofDays(58));

            // When
            List<OperatorTaskStatus> issues = tasks.issues();

            // Then
            assertThat(issues).isEmpty();
        }

        @Test
        @DisplayName("처음 없던 달의 다음 달이 끝나도록 기록이 없으면 서버 접속기록 점검만 기록 없음으로 알린다(복원 연습은 1년)")
        void current_missingAfterMonth_isMissing() {
            // Given
            OperatorTasks tasks = createTasks(List.of());
            tasks.recordMissing();
            clock.advance(Duration.ofDays(59));

            // When
            List<OperatorTaskStatus> issues = tasks.issues();

            // Then
            assertThat(issues).extracting(OperatorTaskStatus::job, OperatorTaskStatus::problem)
                    .containsExactly(tuple(OperatorTasks.SERVER_ACCESS_REVIEW,
                            HostJobProblem.MISSING));
        }

        @Test
        @DisplayName("앱이 다시 떠도 기록 없음의 기준 시각은 DB에서 이어진다")
        void current_restartedApp_keepsMissingSince() {
            // Given
            createTasks(List.of()).recordMissing();
            clock.advance(Duration.ofDays(59));

            // When
            List<OperatorTaskStatus> issues = createTasks(List.of()).issues();

            // Then
            assertThat(issues).extracting(OperatorTaskStatus::job)
                    .containsExactly(OperatorTasks.SERVER_ACCESS_REVIEW);
        }

        @Test
        @DisplayName("백업 역할을 자체 구성으로 바꿨으면 기록이 없는 복원 연습은 보이지 않는다")
        void current_externalBackup_hidesRestoreDrill() {
            // Given
            OperatorTasks tasks = createTasks(List.of("backup"));

            // When
            List<OperatorTaskStatus> statuses = tasks.current();

            // Then
            assertThat(statuses).extracting(OperatorTaskStatus::job)
                    .containsExactly(OperatorTasks.SERVER_ACCESS_REVIEW);
        }

        @Test
        @DisplayName("결과 파일 폴더를 설정하지 않은 구성에서는 아무것도 보이지 않는다")
        void current_statusNotConfigured_isEmpty() {
            // Given
            OperatorTasks tasks = new OperatorTasks(new HostJobStatusReader(null), false, List.of(), jdbcClient,
                    clock);

            // When
            List<OperatorTaskStatus> statuses = tasks.current();

            // Then
            assertThat(statuses).isEmpty();
        }
    }
}
