package dev.isaacwell.kasl.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.audit.internal.AuditExporter;
import dev.isaacwell.kasl.audit.internal.AuditScheduledJobs;
import dev.isaacwell.kasl.audit.internal.AuditSeals;
import dev.isaacwell.kasl.audit.internal.CoreAuditAction;
import dev.isaacwell.kasl.audit.internal.SealCheckRepository;
import dev.isaacwell.kasl.audit.internal.SealChecks;
import dev.isaacwell.kasl.audit.internal.SealMismatchMails;
import dev.isaacwell.kasl.audit.internal.SealVerification;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.db.KaslSchema;
import dev.isaacwell.kasl.review.ReviewAlerts;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.SimpleLock;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 봉인 전체 검증: 매일 검증과 화면의 [전체 봉인 검증], 실행마다의 감사 기록, 봉인마다의 마지막 결과, 결과가 다른 봉인의 알림, 겹쳐 돌지 않게 하는 잠금.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class SealChecksTest {

    private static final String SEALS = "/api/admin/audit-logs/seals";

    @Autowired
    private SealChecks sealChecks;

    @Autowired
    private AuditSeals seals;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private ReviewAlerts reviewAlerts;

    @Autowired
    private AdminTestClient admins;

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
        // ShedLock은 한 번 만든 잠금 행을 기억하고 그 뒤로는 고치기만 한다. 표를 비운 테스트에서는 행을 되살려 둔다(운영에서는 행을 지우지 않는다)
        superuser().sql("""
                INSERT INTO kasl.shedlock (name, lock_until, locked_at, locked_by)
                VALUES (:name, TIMESTAMP '2000-01-01 00:00:00', TIMESTAMP '2000-01-01 00:00:00', 'test')
                """)
                .param("name", SealChecks.LOCK_NAME)
                .update();
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    /** 기록 하나를 남기고 봉인한다. */
    private long createSeal(String label) {
        auditLog.recordInNewTransaction(AuditEntry.builder(CoreAuditAction.SETTING_CHANGE)
                .target("setting", label, label)
                .build());
        return seals.seal()
                .orElseThrow()
                .seq();
    }

    /** 봉인한 기록의 내용을 봉인 뒤에 고친다. */
    private static void tamper(String label) {
        superuser().sql("UPDATE kasl_audit.audit_log SET target_label = '고친 이름' WHERE target_id = :label")
                .param("label", label)
                .update();
    }

    /** 실행 기록 한 행의 대상 번호와 상세(jsonb 글 그대로). */
    private record RunRecord(@Nullable String targetId, @Nullable String fromSeq, @Nullable String toSeq,
            String checked, String results, String mismatched, @Nullable String skipped) {
    }

    private static List<RunRecord> runRecords(String run) {
        return superuser().sql("""
                SELECT target_id, detail ->> 'fromSeq', detail ->> 'toSeq', detail ->> 'verified',
                       detail -> 'results', detail -> 'mismatched', detail -> 'skipped'
                  FROM kasl_audit.audit_log
                 WHERE action = 'audit.seal.verify' AND detail ->> 'run' = :run ORDER BY id
                """)
                .param("run", run)
                .query((row, rowNumber) -> new RunRecord(row.getString(1), row.getString(2), row.getString(3),
                        String.valueOf(row.getString(4)), String.valueOf(row.getString(5)), String.valueOf(row
                                .getString(6)),
                        row.getString(7)))
                .list();
    }

    private SealCheckRepository.LastCheck lastCheck(long seq) {
        return sealChecks.lastChecks()
                .stream()
                .filter(check -> check.seq() == seq)
                .findFirst()
                .orElseThrow();
    }

    private static void purge(long seq) {
        superuser().sql("UPDATE kasl_audit.audit_seal SET purged_at = now() WHERE seq = :seq")
                .param("seq", seq)
                .update();
    }

    /** {@link #tamper(String)}로 고친 기록을 되돌린다. */
    private static void restore(String label) {
        superuser().sql("UPDATE kasl_audit.audit_log SET target_label = :label WHERE target_id = :label")
                .param("label", label)
                .update();
    }

    private static int countMismatchMails() {
        return superuser().sql("SELECT count(*) FROM kasl.mail_outbox WHERE kind = :kind")
                .param("kind", SealMismatchMails.KIND)
                .query(Integer.class)
                .single();
    }

    private Optional<SimpleLock> holdLock() {
        JdbcTemplateLockProvider provider = new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration
                .builder()
                .withJdbcTemplate(new JdbcTemplate(KaslPostgres.shared()
                        .database()
                        .superuserDataSource()))
                .withTableName(KaslSchema.KASL + ".shedlock")
                .usingDbTime()
                .build());
        return provider.lock(new LockConfiguration(Instant.now(), SealChecks.LOCK_NAME, Duration.ofMinutes(5),
                Duration.ZERO));
    }

    @Nested
    @DisplayName("verifyAllDaily 테스트")
    class VerifyAllDailyTest {

        @Test
        @DisplayName("파기하지 않은 봉인을 모두 검증하고 실행마다 감사 로그 한 행에 범위·검증한 수·결과별 수·기록이 변경된 봉인을 남긴다")
        void verifyAllDaily_seals_recordsOneRunRow() {
            // Given
            long first = createSeal("a");
            long second = createSeal("b");

            // When
            Optional<SealChecks.Summary> summary = sealChecks.verifyAllDaily();

            // Then
            assertThat(summary).hasValueSatisfying(result -> {
                assertThat(result.total()).isEqualTo(2);
                assertThat(result.mismatched()).isEmpty();
            });
            assertThat(runRecords("daily")).containsExactly(new RunRecord(null, String.valueOf(first), String
                    .valueOf(second), "2", "{\"OK\": 2}", "[]", null));
        }

        @Test
        @DisplayName("기록이 변경된 봉인은 실행 기록의 불일치 목록에 들고 결과별 수에 따로 세며, 봉인 목록의 마지막 결과가 된다")
        void verifyAllDaily_tamperedSeal_listsMismatch() {
            // Given
            long first = createSeal("a");
            long tampered = createSeal("b");
            tamper("b");

            // When
            sealChecks.verifyAllDaily();

            // Then
            assertThat(runRecords("daily")).containsExactly(new RunRecord(null, String.valueOf(first), String
                    .valueOf(tampered), "2", "{\"OK\": 1, \"MISMATCH\": 1}", "[" + tampered + "]", null));
            assertThat(lastCheck(first).result()).isEqualTo(SealVerification.OK);
            assertThat(lastCheck(tampered).result()).isEqualTo(SealVerification.MISMATCH);
        }

        @Test
        @DisplayName("앞쪽의 파기한 봉인은 범위에 들지 않는다")
        void verifyAllDaily_purgedSeal_isSkipped() {
            // Given
            long purged = createSeal("a");
            long kept = createSeal("b");
            purge(purged);

            // When
            sealChecks.verifyAllDaily();

            // Then
            assertThat(runRecords("daily")).containsExactly(new RunRecord(null, String.valueOf(kept), String
                    .valueOf(kept), "1", "{\"OK\": 1}", "[]", null));
            assertThat(lastCheck(purged).result()).isNull();
        }

        @Test
        @DisplayName("범위 중간의 파기한 봉인은 검증하지 않은 봉인으로 적히고, 그 봉인의 마지막 결과는 이전 검증에서 바뀌지 않는다")
        void verifyAllDaily_purgedSealInRange_keepsEarlierResult() {
            // Given
            long first = createSeal("a");
            long middle = createSeal("b");
            long last = createSeal("c");
            sealChecks.verifyAllDaily();
            Instant earlier = lastCheck(middle).checkedAt();
            purge(middle);

            // When
            sealChecks.verifyAllDaily();

            // Then
            assertThat(runRecords("daily").getLast()).isEqualTo(new RunRecord(null, String.valueOf(first), String
                    .valueOf(last), "2", "{\"OK\": 2}", "[]", "[" + middle + "]"));
            assertThat(lastCheck(middle).checkedAt()).isEqualTo(earlier);
            assertThat(lastCheck(last).checkedAt()).isAfter(earlier);
        }

        @Test
        @DisplayName("봉인마다의 마지막 결과는 행마다의 [검증] 기록과 실행 기록 가운데 최근 것이다")
        void lastChecks_rowAndRunRecords_newestWins() {
            // Given
            long seq = createSeal("a");
            tamper("a");
            sealChecks.verifyAllDaily();
            restore("a");
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            browser.post(SEALS + "/" + seq + "/verify");
            SealCheckRepository.LastCheck afterRow = lastCheck(seq);
            tamper("a");
            sealChecks.verifyAllDaily();

            // Then
            assertThat(afterRow.result()).isEqualTo(SealVerification.OK);
            assertThat(lastCheck(seq).result()).isEqualTo(SealVerification.MISMATCH);
            assertThat(lastCheck(seq).checkedAt()).isAfter(afterRow.checkedAt());
        }

        @Test
        @DisplayName("기록을 고친 봉인을 찾으면 최고관리자에게 이메일을 보내고 같은 봉인은 다음 날 다시 보내지 않는다")
        void verifyAllDaily_tamperedSeal_mailsSuperAdminsOnce() {
            // Given
            admins.createSuperAdmin();
            createSeal("a");
            long tampered = createSeal("b");
            tamper("b");

            // When
            Optional<SealChecks.Summary> firstDay = sealChecks.verifyAllDaily();
            sealChecks.verifyAllDaily();

            // Then
            assertThat(firstDay).hasValueSatisfying(result -> assertThat(result.mismatched()).containsExactly(
                    tampered));
            assertThat(countMismatchMails()).isGreaterThanOrEqualTo(1);
            int afterFirst = countMismatchMails();
            sealChecks.verifyAllDaily();
            assertThat(countMismatchMails()).isEqualTo(afterFirst);
            assertThat(superuser().sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                    .param("action", CoreAuditAction.AUDIT_SEAL_MISMATCH_ALERT.code())
                    .query(Integer.class)
                    .single()).isEqualTo(1);
        }

        @Test
        @DisplayName("결과가 다른 봉인이 있으면 대시보드 점검 알림에 그 봉인 번호가 나온다")
        void verifyAllDaily_tamperedSeal_raisesReviewAlert() {
            // Given
            long tampered = createSeal("a");
            tamper("a");

            // When
            sealChecks.verifyAllDaily();

            // Then
            assertThat(reviewAlerts.current())
                    .anySatisfy(alert -> {
                        assertThat(alert.type()
                                .code()).isEqualTo("audit-seal-mismatch");
                        assertThat(alert.messageArguments()).containsExactly(String.valueOf(tampered));
                    });
        }

        @Test
        @DisplayName("결과가 다른 봉인이 없으면 점검 알림이 없다")
        void verifyAllDaily_untouchedSeals_noReviewAlert() {
            // Given
            createSeal("a");

            // When
            sealChecks.verifyAllDaily();

            // Then
            assertThat(reviewAlerts.current()).noneSatisfy(alert -> assertThat(alert.type()
                    .code()).isEqualTo("audit-seal-mismatch"));
        }

        @Test
        @DisplayName("다른 전체 검증이 잠금을 쥐고 있으면 건너뛰고 화면의 시작도 거절한다")
        void verifyAllDaily_lockHeld_skipsAndRejectsStart() {
            // Given
            createSeal("a");
            SimpleLock lock = holdLock().orElseThrow();
            try {
                // When
                Optional<SealChecks.Summary> summary = sealChecks.verifyAllDaily();

                // Then
                assertThat(summary).isEmpty();
                assertThat(runRecords("daily")).isEmpty();
                assertThatThrownBy(() -> sealChecks.start(AuditActor.admin(1, "admin")))
                        .isInstanceOf(ConflictException.class);
                assertThat(sealChecks.status()
                        .running()).isTrue();
            } finally {
                lock.unlock();
            }
            assertThat(sealChecks.status()
                    .running()).isFalse();
        }

        @Test
        @DisplayName("매일 봉인 작업이 봉인한 뒤 새 봉인까지 검증한다")
        void sealAndExport_afterSeal_verifiesAllSeals() {
            // Given
            long earlier = createSeal("a");
            auditLog.recordInNewTransaction(AuditEntry.builder(CoreAuditAction.SETTING_CHANGE)
                    .target("setting", "b", "b")
                    .build());
            AuditScheduledJobs jobs = new AuditScheduledJobs(seals, new AuditExporter(jdbcClient, seals, clock,
                    "kasltest", exportDir), auditLog, null, sealChecks);

            // When
            jobs.sealAndExport();

            // Then
            assertThat(runRecords("daily")).singleElement()
                    .satisfies(run -> {
                        assertThat(run.fromSeq()).isEqualTo(String.valueOf(earlier));
                        assertThat(run.toSeq()).isEqualTo(String.valueOf(earlier + 1));
                    });
        }
    }

    @Nested
    @DisplayName("verifyAll API 테스트")
    class VerifyAllApiTest {

        private JsonNode waitUntilFinished(AdminBrowser browser) throws InterruptedException {
            long deadline = System.nanoTime() + Duration.ofSeconds(30)
                    .toNanos();
            JsonNode status = browser.json(browser.get(SEALS + "/verify-all"));
            while (status.path("running")
                    .asBoolean() && System.nanoTime() < deadline) {
                Thread.sleep(50);
                status = browser.json(browser.get(SEALS + "/verify-all"));
            }
            return status;
        }

        @Test
        @DisplayName("[전체 봉인 검증]은 뒤에서 돌고, 끝나면 봉인 목록에 봉인마다 마지막 결과와 시각이 남는다")
        void verifyAll_started_listShowsLastResults() throws InterruptedException {
            // Given
            createSeal("a");
            long tampered = createSeal("b");
            tamper("b");
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse started = browser.post(SEALS + "/verify-all");
            JsonNode finished = waitUntilFinished(browser);

            // Then
            assertThat(started.getStatus()).isEqualTo(200);
            assertThat(browser.json(started)
                    .path("total")
                    .asInt()).isEqualTo(2);
            assertThat(finished.path("running")
                    .asBoolean()).isFalse();
            JsonNode items = browser.json(browser.get(SEALS))
                    .path("items");
            assertThat(items.get(0)
                    .path("seq")
                    .asLong()).isEqualTo(tampered);
            assertThat(items.get(0)
                    .path("lastResult")
                    .asString()).isEqualTo("MISMATCH");
            assertThat(items.get(1)
                    .path("lastResult")
                    .asString()).isEqualTo("OK");
            assertThat(items.get(1)
                    .path("lastCheckedAt")
                    .isNull()).isFalse();
            assertThat(runRecords("all")).singleElement()
                    .satisfies(run -> {
                        assertThat(run.checked()).isEqualTo("2");
                        assertThat(run.mismatched()).isEqualTo("[" + tampered + "]");
                    });
        }

        @Test
        @DisplayName("감사 로그 목록에서 실행 기록은 범위·결과별 수·기록이 변경된 봉인 번호를 이름표와 함께 보인다")
        void auditLogs_runRecord_showsLabelledDetails() {
            // Given
            long first = createSeal("a");
            long tampered = createSeal("b");
            tamper("b");
            sealChecks.verifyAllDaily();
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode item = browser.json(browser.get("/api/admin/audit-logs?action=audit.seal.verify"))
                    .path("items")
                    .get(0);

            // Then
            assertThat(item.path("targetType")
                    .asString()).isEqualTo("audit-seal");
            assertThat(item.path("targetId")
                    .isNull()).isTrue();
            List<String> details = new ArrayList<>();
            item.path("details")
                    .forEach(detail -> details.add(detail.path("label")
                            .asString() + "="
                            + detail.path("text")
                                    .asString()));
            assertThat(details).contains("처음 일일 기록 번호=" + first, "마지막 일일 기록 번호=" + tampered, "검증한 일일 기록 수=2",
                    "결과별 일일 기록 수=이상 없음 1, 기록이 변경됨 1", "내용이 변경된 일일 기록 번호=" + tampered, "검증 방식=매일 검증");
        }

        @Test
        @DisplayName("검증하지 않은 봉인은 마지막 결과가 비어 있다")
        void seals_neverVerified_hasNoLastResult() {
            // Given
            createSeal("a");
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode item = browser.json(browser.get(SEALS))
                    .path("items")
                    .get(0);

            // Then
            assertThat(item.path("lastResult")
                    .isNull()).isTrue();
            assertThat(item.path("lastCheckedAt")
                    .isNull()).isTrue();
        }

        @Test
        @DisplayName("전체 검증이 돌고 있으면 다시 시작하지 않고 409를 준다")
        void verifyAll_lockHeld_isConflict() {
            // Given
            createSeal("a");
            AdminBrowser browser = admins.loginAsSuperAdmin();
            SimpleLock lock = holdLock().orElseThrow();
            try {
                // When
                MockHttpServletResponse response = browser.post(SEALS + "/verify-all");

                // Then
                assertThat(response.getStatus()).isEqualTo(409);
                assertThat(browser.json(browser.get(SEALS + "/verify-all"))
                        .path("running")
                        .asBoolean()).isTrue();
            } finally {
                lock.unlock();
            }
        }

        @Test
        @DisplayName("최고관리자가 아니면 시작할 수 없다")
        void verifyAll_notSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            MockHttpServletResponse response = browser.post(SEALS + "/verify-all");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("행마다의 [검증]도 결과가 목록의 마지막 결과로 남는다")
        void verify_row_isLastResult() {
            // Given
            long seq = createSeal("a");
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            browser.post(SEALS + "/" + seq + "/verify");

            // Then
            assertThat(browser.json(browser.get(SEALS))
                    .path("items")
                    .get(0)
                    .path("lastResult")
                    .asString()).isEqualTo("OK");
        }
    }
}
