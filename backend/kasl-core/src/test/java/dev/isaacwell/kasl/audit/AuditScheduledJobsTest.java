package dev.isaacwell.kasl.audit;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.audit.internal.AuditExporter;
import dev.isaacwell.kasl.audit.internal.AuditScheduledJobs;
import dev.isaacwell.kasl.audit.internal.AuditSealMismatchException;
import dev.isaacwell.kasl.audit.internal.AuditSeals;
import dev.isaacwell.kasl.audit.internal.CoreAuditAction;
import dev.isaacwell.kasl.status.OpsAlerts;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 감사 로그 예약 작업이 봉인 값 불일치를 알리는지. 예약 등록과 잠금은 {@code KaslSchedulingAutoConfigurationTest}가 본다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.ops-alert.recipients=ops@example.org")
class AuditScheduledJobsTest {

    @Autowired
    private AuditSeals seals;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private OpsAlerts opsAlerts;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private MutableClock clock;

    @TempDir
    private Path exportDir;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private AuditScheduledJobs createJobs() {
        return new AuditScheduledJobs(seals,
                new AuditExporter(jdbcClient, seals, clock, "kasltest", exportDir), auditLog, opsAlerts);
    }

    /** 봉인한 기록 하나의 내용을 봉인 뒤에 고쳐 둔다. */
    private void createTamperedSeal() {
        auditLog.recordInNewTransaction(AuditEntry.builder(CoreAuditAction.SETTING_CHANGE)
                .target("setting", "k1", "원래 이름")
                .build());
        assertThat(seals.seal()).isPresent();
        superuser().sql("UPDATE kasl_audit.audit_log SET target_label = '고친 이름' WHERE id = 1")
                .update();
    }

    /** 봉인 값 불일치로 끝나는 실행. 불일치 예외는 이 테스트들이 보려는 결과가 아니라 삼킨다. */
    private static void runExpectingMismatch(Runnable action) {
        try {
            action.run();
        } catch (AuditSealMismatchException expected) {
            // 불일치를 알린 뒤 던지는 것이 정상이다
        }
    }

    private static int countAlertMails() {
        return superuser().sql("SELECT count(*) FROM kasl.mail_outbox WHERE kind = 'ops.audit-seal-mismatch'")
                .query(Integer.class)
                .single();
    }

    @Nested
    @DisplayName("sealAndExport 테스트")
    class SealAndExportTest {

        @Test
        @DisplayName("내보내려는 봉인의 값이 맞지 않으면 운영 알림 메일을 보낸다")
        void sealAndExport_tamperedSeal_sendsOpsAlert() {
            // Given
            createTamperedSeal();

            // When
            runExpectingMismatch(() -> createJobs().sealAndExport());

            // Then
            assertThat(countAlertMails()).isEqualTo(1);
        }

        @Test
        @DisplayName("같은 봉인의 불일치는 다음 날 다시 알리지 않는다")
        void sealAndExport_sameMismatchNextDay_doesNotAlertAgain() {
            // Given
            createTamperedSeal();
            runExpectingMismatch(() -> createJobs().sealAndExport());

            // When
            runExpectingMismatch(() -> createJobs().sealAndExport());

            // Then
            assertThat(countAlertMails()).isEqualTo(1);
        }

        @Test
        @DisplayName("봉인 값 불일치로 내보내지 않은 사실을 감사 로그에 남긴다")
        void sealAndExport_tamperedSeal_recordsAudit() {
            // Given
            createTamperedSeal();

            // When
            runExpectingMismatch(() -> createJobs().sealAndExport());

            // Then
            assertThat(superuser().sql("""
                    SELECT count(*) FROM kasl_audit.audit_log
                     WHERE action = 'audit.seal.verify' AND detail->>'export' = 'blocked'
                    """)
                    .query(Integer.class)
                    .single()).isEqualTo(1);
        }
    }
}
