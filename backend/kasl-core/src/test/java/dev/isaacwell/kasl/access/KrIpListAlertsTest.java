package dev.isaacwell.kasl.access;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.AccessAuditAction;
import dev.isaacwell.kasl.access.internal.AccessSettings;
import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.access.internal.KrIpListAlerts;
import dev.isaacwell.kasl.access.internal.KrIpRanges;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.status.OpsAlerts;
import dev.isaacwell.kasl.status.internal.HostJobStatusReader;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 국내 IP 목록의 운영 알림: 갱신 거부, 60일 넘은 실패, 목록 없음의 발송 조건과 중복 방지 ({@code docs/manual/operator/08-alerts-incidents.md} "운영 알림
 * 이메일 (앱)").
 */
@KaslIntegrationTest(classes = TestApplication.class)
class KrIpListAlertsTest {

    private static final String REJECTED = """
            {"schema": 1, "job": "kr-ip-ranges", "started_at": "2026-01-01T03:00:00Z",
             "finished_at": "FINISHED_AT", "result": "rejected",
             "message": "대역 수가 5% 넘게 달라 목록을 바꾸지 않았다(3000 → 2000)",
             "next_expected_by": "2026-01-09T03:00:00Z", "details": {"ranges": 2000, "previous_ranges": 3000}}
            """;

    private static final String FAILED = """
            {"schema": 1, "job": "kr-ip-ranges", "started_at": "2026-01-01T03:00:00Z",
             "finished_at": "2026-01-01T03:00:10Z", "result": "failed", "message": "할당 통계 파일을 받지 못했다"}
            """;

    private static final String OK = """
            {"schema": 1, "job": "kr-ip-ranges", "started_at": "2026-01-01T03:00:00Z",
             "finished_at": "2026-01-01T03:00:10Z", "result": "ok", "message": "국내 IP 대역 3000개",
             "next_expected_by": "2026-01-09T03:00:00Z", "details": {"ranges": 3000, "previous_ranges": 2990}}
            """;

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private KrIpRanges krIpRanges;

    @Autowired
    private Settings settings;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MailComposer composer;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private MutableClock clock;

    @TempDir
    private Path statusDir;

    @BeforeEach
    void cleanUp() {
        AccessTestSupport.cleanUp(ipAccess, krIpRanges, settings);
        clock.reset();
    }

    @AfterEach
    void cleanUpAfter() {
        AccessTestSupport.cleanUp(ipAccess, krIpRanges, settings);
        clock.reset();
    }

    /** 결과 파일 폴더와 받는 사람을 테스트용으로 준 알림. 통합 테스트의 앱에는 두 설정이 없어 같은 부품으로 따로 만든다. */
    private KrIpListAlerts createAlerts() {
        return new KrIpListAlerts(krIpRanges, ipAccess, new HostJobStatusReader(statusDir),
                new OpsAlerts(outbox, composer, List.of("ops@example.org")), auditLog, transactionManager, clock);
    }

    private void createStatus(String json) {
        try {
            Files.writeString(statusDir.resolve("kr-ip-ranges.json"), json);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 국내 IP 목록이 있는 상태(목록 없음 알림이 섞이지 않게). */
    private void createLoadedList() {
        AccessTestSupport.createKrList(krIpRanges, AccessTestSupport.KR_LIST);
    }

    private static int outboxCount(String kind) {
        return AccessTestSupport.db()
                .sql("SELECT count(*) FROM kasl.mail_outbox WHERE kind = :kind")
                .param("kind", kind)
                .query(Integer.class)
                .single();
    }

    @Nested
    @DisplayName("check 테스트")
    class CheckTest {

        @Test
        @DisplayName("갱신이 거부됐으면 운영 알림 메일을 발송 대기에 넣는다")
        void check_updateRejected_sendsAlert() {
            // Given
            createLoadedList();
            createStatus(REJECTED.replace("FINISHED_AT", "2026-01-01T03:00:10Z"));

            // When
            createAlerts().check();

            // Then
            assertThat(outboxCount("ops.kr-ip-rejected")).isEqualTo(1);
        }

        @Test
        @DisplayName("같은 거부 결과는 다시 확인해도 한 번만 알린다")
        void check_sameRejectionTwice_sendsOnce() {
            // Given
            createLoadedList();
            createStatus(REJECTED.replace("FINISHED_AT", "2026-01-01T03:00:10Z"));
            createAlerts().check();

            // When
            createAlerts().check();

            // Then
            assertThat(outboxCount("ops.kr-ip-rejected")).isEqualTo(1);
        }

        @Test
        @DisplayName("다음 주의 갱신도 거부되면(새 결과) 다시 알린다")
        void check_newRejection_sendsAgain() {
            // Given
            createLoadedList();
            createStatus(REJECTED.replace("FINISHED_AT", "2026-01-01T03:00:10Z"));
            createAlerts().check();
            createStatus(REJECTED.replace("FINISHED_AT", "2026-01-08T03:00:10Z"));

            // When
            createAlerts().check();

            // Then
            assertThat(outboxCount("ops.kr-ip-rejected")).isEqualTo(2);
        }

        @Test
        @DisplayName("결과가 실패이면(서버 작업은 60일이 지나야 실패로 적는다) 알린다")
        void check_updateFailed_sendsAlert() {
            // Given
            createLoadedList();
            createStatus(FAILED);

            // When
            createAlerts().check();

            // Then
            assertThat(outboxCount("ops.kr-ip-failed")).isEqualTo(1);
        }

        @Test
        @DisplayName("결과가 성공이고 목록이 있으면 아무것도 알리지 않는다")
        void check_updateOk_sendsNothing() {
            // Given
            createLoadedList();
            createStatus(OK);

            // When
            int sent = createAlerts().check();

            // Then
            assertThat(sent).isZero();
        }

        @Test
        @DisplayName("알린 것은 받는 사람 수와 함께 감사 로그에 남는다")
        void check_updateRejected_recordsAudit() {
            // Given
            createLoadedList();
            createStatus(REJECTED.replace("FINISHED_AT", "2026-01-01T03:00:10Z"));

            // When
            createAlerts().check();

            // Then
            assertThat(AccessTestSupport.auditDetails(AccessAuditAction.KR_LIST_ALERT, "recipients"))
                    .containsExactly("1");
        }

        @Test
        @DisplayName("'국내만'이 켜져 있는데 목록이 없으면 규칙이 적용되지 않고 있다고 알린다")
        void check_listMissingWhileDomesticOnly_sendsAlert() {
            // Given: 목록 파일이 없고 설정은 켠 상태(기본값)
            KrIpListAlerts alerts = createAlerts();

            // When
            alerts.check();

            // Then
            assertThat(outboxCount("ops.kr-ip-unavailable")).isEqualTo(1);
        }

        @Test
        @DisplayName("목록 없음은 같은 날에는 한 번만 알린다")
        void check_listMissingSameDay_sendsOnce() {
            // Given
            createAlerts().check();
            clock.advance(Duration.ofHours(2));

            // When
            createAlerts().check();

            // Then
            assertThat(outboxCount("ops.kr-ip-unavailable")).isEqualTo(1);
        }

        @Test
        @DisplayName("다음 날에도 목록이 없으면 다시 알린다")
        void check_listMissingNextDay_sendsAgain() {
            // Given
            createAlerts().check();
            clock.advance(Duration.ofDays(1));

            // When
            createAlerts().check();

            // Then
            assertThat(outboxCount("ops.kr-ip-unavailable")).isEqualTo(2);
        }

        @Test
        @DisplayName("'국내만'을 꺼 두었으면 목록이 없어도 알리지 않는다")
        void check_listMissingButDomesticOnlyOff_sendsNothing() {
            // Given
            settings.set(AccessSettings.ADMIN_DOMESTIC_ONLY, false, SettingChange.because("시험"));

            // When
            int sent = createAlerts().check();

            // Then
            assertThat(sent).isZero();
        }
    }
}
