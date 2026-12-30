package dev.isaacwell.kasl.status;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.status.internal.HostJobAlerts;
import dev.isaacwell.kasl.status.internal.HostJobIssue;
import dev.isaacwell.kasl.status.internal.HostJobStatusReader;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 서버 작업 결과의 운영 알림과 점검 알림: 실패·지연·결과 없음·복구의 발송 조건, 중복 억제, 자체 구성으로 바꾼 역할에서 조용함, 앱이 다시 떠도 이어지는 결과 없음의 기준 시각
 * ({@code docs/manual/operator/08-alerts-incidents.md} "운영 알림 이메일 (앱)").
 */
@KaslIntegrationTest(classes = TestApplication.class)
class HostJobAlertsTest {

    /** 테스트 시계의 처음 시각(2026-01-01T00:00Z)보다 앞에 끝난 백업. 다음 결과는 26시간 뒤. */
    private static final String BACKUP = """
            {"schema": 1, "job": "backup", "started_at": "2025-12-31T18:00:00Z",
             "finished_at": "2025-12-31T18:10:00Z", "result": "RESULT", "message": "MESSAGE",
             "next_expected_by": "2026-01-01T20:10:00Z"}
            """;

    private static final String CLAMD_RECOVER = """
            {"schema": 1, "job": "clamd-recover", "started_at": "2025-12-31T23:00:00Z",
             "finished_at": "FINISHED_AT", "result": "RESULT", "message": "clamd 읽기 실패"}
            """;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MailComposer composer;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private PlatformTransactionManager transactionManager;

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

    /** 결과 파일 폴더와 받는 사람을 테스트용으로 준 알림. 통합 테스트의 앱에는 두 설정이 없어 같은 부품으로 따로 만든다. */
    private HostJobAlerts createAlerts(List<String> externalRoles) {
        return new HostJobAlerts(new HostJobStatusReader(statusDir), true, externalRoles, new OpsAlerts(outbox,
                composer, List.of("ops@example.org")), auditLog, jdbcClient, transactionManager, clock);
    }

    private HostJobAlerts createAlerts() {
        return createAlerts(List.of());
    }

    private void createStatus(String job, String json) {
        try {
            Files.writeString(statusDir.resolve(job + ".json"), json);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void createBackup(String result) {
        createStatus("backup", BACKUP.replace("RESULT", result)
                .replace("MESSAGE", "ok".equals(result) ? "백업 완료" : "restic 실패"));
    }

    private void createClamdRecover(String result, String finishedAt) {
        createStatus("clamd-recover", CLAMD_RECOVER.replace("RESULT", result)
                .replace("FINISHED_AT", finishedAt));
    }

    private void deleteStatus(String job) {
        try {
            Files.delete(statusDir.resolve(job + ".json"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static @Nullable Instant missingSince(String job) {
        return db().sql("SELECT since FROM kasl.host_job_missing WHERE job = :job")
                .param("job", job)
                .query(Timestamp.class)
                .optional()
                .map(Timestamp::toInstant)
                .orElse(null);
    }

    private static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private static List<@Nullable String> subjects(String kind) {
        return db().sql("SELECT subject FROM kasl.mail_outbox WHERE kind = :kind ORDER BY id")
                .param("kind", kind)
                .query(String.class)
                .list();
    }

    @Nested
    @DisplayName("check 테스트")
    class CheckTest {

        @Test
        @DisplayName("백업이 실패했으면 백업 실패를 운영 알림 메일로 알린다")
        void check_backupFailed_sendsFailure() {
            // Given
            createBackup("failed");

            // When
            createAlerts().check();

            // Then
            assertThat(subjects("ops.host-job-backup")).singleElement()
                    .asString()
                    .contains("백업 실패");
        }

        @Test
        @DisplayName("접속 로그 보전을 쓰는 사이트는 보전 작업이 실패하면 운영 알림 메일로 알린다")
        void check_logPreserveFailed_sendsFailure() {
            // Given
            createStatus("log-preserve", BACKUP.replace("\"backup\"", "\"log-preserve\"")
                    .replace("RESULT", "failed")
                    .replace("MESSAGE", "요청 파일을 읽지 못함"));
            HostJobAlerts alerts = new HostJobAlerts(new HostJobStatusReader(statusDir), true, List.of(), true,
                    new OpsAlerts(outbox, composer, List.of("ops@example.org")), auditLog, jdbcClient,
                    transactionManager, clock);

            // When
            alerts.check();

            // Then
            assertThat(subjects("ops.host-job-log-preserve")).singleElement()
                    .asString()
                    .contains("접속 로그 보전");
        }

        @Test
        @DisplayName("접속 로그 보전을 쓰지 않는 사이트는 보전 작업의 결과를 보지 않는다")
        void check_logPreserveNotConfigured_ignoresJob() {
            // Given
            createStatus("log-preserve", BACKUP.replace("\"backup\"", "\"log-preserve\"")
                    .replace("RESULT", "failed")
                    .replace("MESSAGE", "요청 파일을 읽지 못함"));

            // When
            createAlerts().check();

            // Then
            assertThat(subjects("ops.host-job-log-preserve")).isEmpty();
        }

        @Test
        @DisplayName("같은 실패는 하루 안에 다시 확인해도 한 번만 알린다")
        void check_sameFailureWithinDay_sendsOnce() {
            // Given
            createBackup("failed");
            createAlerts().check();
            clock.advance(Duration.ofHours(23));

            // When
            createAlerts().check();

            // Then
            assertThat(subjects("ops.host-job-backup")).hasSize(1);
        }

        @Test
        @DisplayName("실패가 24시간 넘게 풀리지 않으면 다시 알린다")
        void check_failureAfter24Hours_sendsAgain() {
            // Given
            createBackup("failed");
            createAlerts().check();
            clock.advance(Duration.ofHours(24));

            // When
            createAlerts().check();

            // Then
            assertThat(subjects("ops.host-job-backup")).hasSize(2);
        }

        @Test
        @DisplayName("다음 결과가 나와야 하는 시각이 지나도록 성공이 없으면 지연을 알린다")
        void check_backupOverdue_sendsOverdue() {
            // Given: 마지막 성공 뒤로 26시간이 지났다
            createBackup("ok");
            clock.advance(Duration.ofHours(21));

            // When
            createAlerts().check();

            // Then
            assertThat(subjects("ops.host-job-backup")).singleElement()
                    .asString()
                    .contains("백업 지연");
        }

        @Test
        @DisplayName("알린 문제가 풀리면(결과가 성공) 복구를 한 번 알린다")
        void check_okAfterFailure_sendsRecoveryOnce() {
            // Given
            createBackup("failed");
            createAlerts().check();
            createBackup("ok");
            createAlerts().check();

            // When
            createAlerts().check();

            // Then
            assertThat(subjects("ops.host-job-backup")).hasSize(2)
                    .last()
                    .asString()
                    .contains("백업 복구");
        }

        @Test
        @DisplayName("알린 문제가 없으면 성공 결과에 아무것도 보내지 않는다")
        void check_okWithoutProblem_sendsNothing() {
            // Given
            createBackup("ok");

            // When
            createAlerts().check();

            // Then
            assertThat(subjects("ops.host-job-backup")).isEmpty();
        }

        @Test
        @DisplayName("권장 인프라가 맡는 작업의 결과 파일이 26시간 넘게 없으면 결과 없음을 알린다")
        void check_recommendedBackupMissing_sendsMissing() {
            // Given: 처음 없음을 본 뒤 26시간
            HostJobAlerts alerts = createAlerts();
            alerts.check();
            clock.advance(Duration.ofHours(26));

            // When
            alerts.check();

            // Then
            assertThat(subjects("ops.host-job-backup")).singleElement()
                    .asString()
                    .contains("백업 결과 없음");
        }

        @Test
        @DisplayName("결과 파일이 없어도 26시간 전에는 알리지 않는다(첫 실행을 기다린다)")
        void check_missingWithinGrace_sendsNothing() {
            // Given
            HostJobAlerts alerts = createAlerts();
            alerts.check();
            clock.advance(Duration.ofHours(25));

            // When
            alerts.check();

            // Then
            assertThat(subjects("ops.host-job-backup")).isEmpty();
        }

        @Test
        @DisplayName("앱이 다시 떠도(새 인스턴스) 처음 없음을 본 시각을 이어서 26시간이 되면 결과 없음을 알린다")
        void check_missingAcrossRestart_sendsMissing() {
            // Given: 처음 없음을 본 앱이 내려가고, 25시간 뒤와 26시간 뒤에 새로 뜬 앱이 확인한다
            createAlerts().check();
            clock.advance(Duration.ofHours(25));
            createAlerts().check();
            clock.advance(Duration.ofHours(1));

            // When
            createAlerts().check();

            // Then
            assertThat(subjects("ops.host-job-backup")).singleElement()
                    .asString()
                    .contains("백업 결과 없음");
        }

        @Test
        @DisplayName("결과 파일이 다시 생기면 처음 없음을 본 시각을 지워, 다시 없어지면 26시간을 새로 센다")
        void check_resultReappeared_restartsMissingClock() {
            // Given: 20시간 없다가 성공 결과가 생기고, 다시 없어진 뒤 10시간(처음부터는 30시간)
            createAlerts().check();
            clock.advance(Duration.ofHours(20));
            createBackup("ok");
            createAlerts().check();
            deleteStatus("backup");
            createAlerts().check();
            clock.advance(Duration.ofHours(10));

            // When
            createAlerts().check();

            // Then
            assertThat(subjects("ops.host-job-backup")).isEmpty();
            assertThat(missingSince("backup")).isEqualTo(clock.instant()
                    .minus(Duration.ofHours(10)));
        }

        @Test
        @DisplayName("백업을 자체 구성으로 바꿨으면(BACKUP=external) 결과 파일이 없어도 알리지 않는다")
        void check_externalBackupMissing_sendsNothing() {
            // Given
            HostJobAlerts alerts = createAlerts(List.of("backup", "audit-upload"));
            alerts.check();
            clock.advance(Duration.ofDays(3));

            // When
            alerts.check();

            // Then
            assertThat(subjects("ops.host-job-backup")).isEmpty();
        }

        @Test
        @DisplayName("감사 반출을 자체 구성으로 바꿨으면(AUDIT_UPLOAD=external) 결과 파일이 없어도 알리지 않는다")
        void check_externalAuditUploadMissing_sendsNothing() {
            // Given
            HostJobAlerts alerts = createAlerts(List.of("audit-upload"));
            alerts.check();
            clock.advance(Duration.ofDays(3));

            // When
            alerts.check();

            // Then
            assertThat(subjects("ops.host-job-audit-upload")).isEmpty();
        }

        @Test
        @DisplayName("자체 구성으로 바꾼 역할도 자체 도구가 결과 파일을 쓰면 같은 규칙으로 실패를 알린다")
        void check_externalBackupFailed_sendsFailure() {
            // Given
            createBackup("failed");

            // When
            createAlerts(List.of("backup")).check();

            // Then
            assertThat(subjects("ops.host-job-backup")).hasSize(1);
        }

        @Test
        @DisplayName("서버 접속기록 내보내기는 역할 스위치가 없어 결과 파일이 없으면 알린다")
        void check_accessLogExportMissing_sendsMissing() {
            // Given
            HostJobAlerts alerts = createAlerts(List.of("backup", "audit-upload"));
            alerts.check();
            clock.advance(Duration.ofHours(26));

            // When
            alerts.check();

            // Then
            assertThat(subjects("ops.host-job-access-log-export")).hasSize(1);
        }

        @Test
        @DisplayName("결과 파일 폴더를 설정하지 않은 개발 환경에서는 아무것도 알리지 않는다")
        void check_statusNotConfigured_sendsNothing() {
            // Given
            HostJobAlerts alerts = new HostJobAlerts(new HostJobStatusReader(null), false, List.of(), new OpsAlerts(
                    outbox, composer, List.of("ops@example.org")), auditLog, jdbcClient, transactionManager, clock);
            alerts.check();
            clock.advance(Duration.ofDays(3));

            // When
            int sent = alerts.check();

            // Then
            assertThat(sent).isZero();
        }

        @Test
        @DisplayName("clamd 자동 복구가 성공하면 복구를 한 번 알린다")
        void check_clamdRecovered_sendsOnce() {
            // Given
            createClamdRecover("ok", "2025-12-31T23:05:00Z");
            createAlerts().check();

            // When
            createAlerts().check();

            // Then
            assertThat(subjects("ops.host-job-clamd-recover")).singleElement()
                    .asString()
                    .contains("자동 복구됨");
        }

        @Test
        @DisplayName("clamd 자동 복구가 실패하면 복구 실패를 알린다")
        void check_clamdRecoverFailed_sendsFailure() {
            // Given
            createClamdRecover("failed", "2025-12-31T23:05:00Z");

            // When
            createAlerts().check();

            // Then
            assertThat(subjects("ops.host-job-clamd-recover")).singleElement()
                    .asString()
                    .contains("자동 복구 실패");
        }

        @Test
        @DisplayName("26시간보다 오래된 clamd 복구 결과는 알리지 않는다")
        void check_oldClamdRecover_sendsNothing() {
            // Given
            createClamdRecover("failed", "2025-12-30T20:00:00Z");

            // When
            createAlerts().check();

            // Then
            assertThat(subjects("ops.host-job-clamd-recover")).isEmpty();
        }
    }

    @Nested
    @DisplayName("issues 테스트")
    class IssuesTest {

        @Test
        @DisplayName("실패한 백업은 점검 알림의 문제로 나온다")
        void issues_backupFailed_returnsFailure() {
            // Given
            createBackup("failed");

            // When
            List<HostJobIssue> issues = createAlerts(List.of("audit-upload")).issues();

            // Then
            assertThat(issues).containsExactly(new HostJobIssue("backup", HostJobProblem.FAILED));
        }

        @Test
        @DisplayName("자체 구성으로 바꾼 역할의 결과 파일이 없으면 점검 알림에도 나오지 않는다")
        void issues_externalRolesMissing_returnsNothingForThem() {
            // Given
            HostJobAlerts alerts = createAlerts(List.of("backup", "audit-upload"));
            alerts.check();
            clock.advance(Duration.ofDays(3));

            // When
            List<HostJobIssue> issues = alerts.issues();

            // Then
            assertThat(issues).containsExactly(new HostJobIssue("access-log-export", HostJobProblem.MISSING));
        }

        @Test
        @DisplayName("앱이 다시 떠도(새 인스턴스) 예약 작업이 적어 둔 시각으로 결과 없음을 점검 알림에 낸다")
        void issues_missingAcrossRestart_returnsMissing() {
            // Given
            createAlerts(List.of("audit-upload")).check();
            clock.advance(Duration.ofHours(26));

            // When
            List<HostJobIssue> issues = createAlerts(List.of("audit-upload")).issues();

            // Then
            assertThat(issues).containsExactly(new HostJobIssue("backup", HostJobProblem.MISSING), new HostJobIssue(
                    "access-log-export", HostJobProblem.MISSING));
        }

        @Test
        @DisplayName("점검 알림은 처음 없음을 본 시각을 적지 않는다(예약 작업만 적는다)")
        void issues_missingNotRecorded_returnsNothingAndWritesNothing() {
            // Given
            HostJobAlerts alerts = createAlerts(List.of("audit-upload"));

            // When
            List<HostJobIssue> issues = alerts.issues();

            // Then
            assertThat(issues).isEmpty();
            assertThat(missingSince("backup")).isNull();
        }

        @Test
        @DisplayName("26시간 안에 끝난 clamd 복구 실패는 점검 알림의 문제로 나온다")
        void issues_recentClamdRecoverFailed_returnsFailure() {
            // Given
            createClamdRecover("failed", "2025-12-31T23:05:00Z");

            // When
            List<HostJobIssue> issues = createAlerts().issues();

            // Then
            assertThat(issues).containsExactly(new HostJobIssue("clamd-recover", HostJobProblem.FAILED));
        }
    }
}
