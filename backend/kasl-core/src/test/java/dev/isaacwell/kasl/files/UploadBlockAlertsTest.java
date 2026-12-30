package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.files.internal.FileAuditAction;
import dev.isaacwell.kasl.files.internal.UploadBlockAlerts;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.status.OpsAlerts;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 업로드 차단의 운영 알림을 5분마다 묶어 보내기. 예약 작업이 부르는 {@link UploadBlockAlerts#sendPending()}을 직접 부른다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.ops-alert.recipients=ops@example.org,client@example.org")
class UploadBlockAlertsTest {

    private static final String KIND = "ops.malware-upload";

    @Autowired
    private UploadBlockAlerts alerts;

    @Autowired
    private MutableClock clock;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MailComposer composer;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private MessageSource messages;

    @BeforeEach
    void cleanUp() {
        FileTestSupport.cleanUp();
        clock.reset();
    }

    private static int pendingCount() {
        return FileTestSupport.db()
                .sql("SELECT count(*) FROM kasl.file_upload_block_alert")
                .query(Integer.class)
                .single();
    }

    private static List<String> subjects() {
        return FileTestSupport.db()
                .sql("SELECT subject FROM kasl.mail_outbox WHERE kind = :kind ORDER BY id")
                .param("kind", KIND)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    /** 검사기 탐지를 1초 간격으로 쌓는다. */
    private void recordScanner(int count) {
        for (int i = 0; i < count; i++) {
            alerts.recordScanner(clock.instant(), "Win.Test.EICAR_HDB-" + i);
            clock.advance(Duration.ofSeconds(1));
        }
    }

    private void recordHost(int count, String cause) {
        for (int i = 0; i < count; i++) {
            alerts.recordHost(clock.instant(), cause, "upload-" + cause + "-" + i + ".part");
            clock.advance(Duration.ofSeconds(1));
        }
    }

    private UploadBlockAlerts createAlerts(OpsAlerts opsAlerts) {
        return new UploadBlockAlerts(jdbcClient, opsAlerts, auditLog, transactionManager, clock);
    }

    @Nested
    @DisplayName("sendPending 테스트")
    class SendPendingTest {

        @Test
        @DisplayName("쌓인 차단이 여럿이어도 받는 사람마다 메일 한 통이고, 보낸 뒤 알림 차례는 빈다")
        void sendPending_manyBlocks_sendsOneMailPerRecipientAndEmpties() {
            // Given
            recordScanner(3);
            recordHost(2, "removed");

            // When
            int sent = alerts.sendPending();

            // Then
            assertThat(List.of(sent, FileTestSupport.outboxCount(KIND), pendingCount())).containsExactly(5, 2, 0);
        }

        @Test
        @DisplayName("제목에 건수가 들어간다")
        void sendPending_manyBlocks_subjectHasCount() {
            // Given
            recordScanner(3);

            // When
            alerts.sendPending();

            // Then
            assertThat(subjects()).allSatisfy(subject -> assertThat(subject).endsWith("악성프로그램 탐지(업로드 차단) 3건"));
        }

        @Test
        @DisplayName("본문에 탐지한 곳별, 서버 백신의 원인별 건수와 기간이 들어간다")
        void sendPending_mixedBlocks_bodyHasCountsByDetectorAndCause() {
            // Given
            clock.set(Instant.parse("2026-12-18T01:00:00Z"));
            recordScanner(3);
            recordHost(2, "removed");
            recordHost(1, "received-unreadable");

            // When
            alerts.sendPending();

            // Then
            assertThat(FileTestSupport.outboxBodies(KIND)
                    .getFirst()).contains("악성프로그램 검사기가 탐지한 건수: 3")
                    .contains("서버의 백신이 차단한 건수: 3")
                    .contains("└ 받은 직후 임시 파일이 없어짐: 2")
                    .contains("└ 웹 서버가 받아 둔 파일을 읽을 수 없음: 1")
                    .doesNotContain("└ 받은 임시 파일의 내용이 변경됨")
                    .contains("기간: 2026-12-18 10:00:00 ~ 2026-12-18 10:00:05");
        }

        @Test
        @DisplayName("차단마다 시각과 탐지 이름(검사기) 또는 원인과 임시 파일 이름(서버 백신)을 최근 것부터 적는다")
        void sendPending_mixedBlocks_listsNewestFirst() {
            // Given
            clock.set(Instant.parse("2026-12-18T01:00:00Z"));
            recordScanner(1);
            recordHost(1, "modified");

            // When
            alerts.sendPending();

            // Then
            String body = FileTestSupport.outboxBodies(KIND)
                    .getFirst();
            assertThat(List.of(
                    body.indexOf(
                            "2026-12-18 10:00:01 | 서버의 백신: 받은 임시 파일의 내용이 변경됨 | 임시 파일 upload-modified-0.part") < body
                                    .indexOf("2026-12-18 10:00:00 | 검사기 탐지 | 악성코드 이름 Win.Test.EICAR_HDB-0"),
                    body.contains("서버 백신의 기록에서"))).containsExactly(true, true);
        }

        @Test
        @DisplayName("21건이면 20건만 하나씩 적고 나머지는 \"외 1건\"으로 적는다")
        void sendPending_21Blocks_lists20AndRest() {
            // Given
            recordScanner(21);

            // When
            alerts.sendPending();

            // Then
            String body = FileTestSupport.outboxBodies(KIND)
                    .getFirst();
            assertThat(List.of(body.split("\\| 검사기 탐지 \\|", -1).length - 1, body.contains("외 1건"),
                    body.contains("EICAR_HDB-0\n"), body.contains("EICAR_HDB-20\n"))).containsExactly(20, true, false,
                            true);
        }

        @Test
        @DisplayName("감사 로그를 거르라는 안내는 감사 화면의 작업 이름을 그대로 쓴다(두 문구가 따로 바뀌어 어긋나지 않게)")
        void sendPending_anyBlock_auditGuideUsesAuditActionName() {
            // Given
            recordScanner(1);

            // When
            alerts.sendPending();

            // Then
            assertThat(FileTestSupport.outboxBodies(KIND)
                    .getFirst()).contains("\""
                            + messages.getMessage(FileAuditAction.UPLOAD_BLOCKED.messageKey(), null,
                                    Locale.KOREAN)
                            + "\"");
        }

        @Test
        @DisplayName("검사기 탐지만 있으면 서버 백신의 안내를 넣지 않는다")
        void sendPending_scannerOnly_hasNoHostGuide() {
            // Given
            recordScanner(2);

            // When
            alerts.sendPending();

            // Then
            assertThat(FileTestSupport.outboxBodies(KIND)
                    .getFirst()).doesNotContain("서버 백신의 기록에서")
                    .doesNotContain("예외 폴더");
        }

        @Test
        @DisplayName("서버의 백신이 한 번에 10건 넘게 막았으면 깨끗한 파일까지 막는지 보고 예외 폴더를 두라고 안내한다")
        void sendPending_manyHostBlocks_suggestsExceptionFolders() {
            // Given
            recordHost(10, "unreadable");

            // When
            alerts.sendPending();

            // Then
            assertThat(FileTestSupport.outboxBodies(KIND)
                    .getFirst()).contains("이번에 서버의 백신이 차단한 업로드가 10건입니다")
                    .contains("예외 폴더");
        }

        @Test
        @DisplayName("서버의 백신이 막은 것이 10건보다 적으면 예외 폴더를 안내하지 않는다")
        void sendPending_fewHostBlocks_hasNoExceptionFolderGuide() {
            // Given
            recordHost(9, "unreadable");

            // When
            alerts.sendPending();

            // Then
            assertThat(FileTestSupport.outboxBodies(KIND)
                    .getFirst()).doesNotContain("예외 폴더");
        }

        @Test
        @DisplayName("보낸 것을 감사 로그에 건수, 탐지한 곳별 건수, 받는 사람 수, 보낸 시각으로 남긴다")
        void sendPending_manyBlocks_recordsAudit() {
            // Given
            recordScanner(3);
            recordHost(2, "removed");
            clock.set(Instant.parse("2026-12-18T01:05:20Z"));

            // When
            alerts.sendPending();

            // Then
            assertThat(List.of(FileTestSupport.auditDetails(FileAuditAction.UPLOAD_BLOCKED_ALERT, "count"),
                    FileTestSupport.auditDetails(FileAuditAction.UPLOAD_BLOCKED_ALERT, "scanner"),
                    FileTestSupport.auditDetails(FileAuditAction.UPLOAD_BLOCKED_ALERT, "host"),
                    FileTestSupport.auditDetails(FileAuditAction.UPLOAD_BLOCKED_ALERT, "recipients"),
                    FileTestSupport.auditDetails(FileAuditAction.UPLOAD_BLOCKED_ALERT, "sent_at")))
                    .containsExactly(List.of("5"), List.of("3"), List.of("2"), List.of("2"),
                            List.of("2026-12-18T01:05:20Z"));
        }

        @Test
        @DisplayName("쌓인 것이 없으면 메일도 감사 기록도 남기지 않는다")
        void sendPending_nothingPending_sendsNothing() {
            // When
            int sent = alerts.sendPending();

            // Then
            assertThat(List.of(sent, FileTestSupport.outboxCount(KIND),
                    FileTestSupport.auditCount(FileAuditAction.UPLOAD_BLOCKED_ALERT))).containsExactly(0, 0, 0);
        }

        @Test
        @DisplayName("다시 부르면 보낸 것을 또 보내지 않는다")
        void sendPending_calledTwice_sendsOnce() {
            // Given
            recordScanner(2);
            alerts.sendPending();

            // When
            int second = alerts.sendPending();

            // Then
            assertThat(List.of(second, FileTestSupport.outboxCount(KIND),
                    FileTestSupport.auditCount(FileAuditAction.UPLOAD_BLOCKED_ALERT))).containsExactly(0, 2, 1);
        }

        @Test
        @DisplayName("보내다 실패하면 되돌려져 알림 차례가 남고 다음 실행에서 보낸다")
        void sendPending_sendFails_keepsPendingForNextRun() {
            // Given
            recordScanner(2);
            UploadBlockAlerts failing = createAlerts(new OpsAlerts(outbox, composer, List.of("ops@example.org")) {
                @Override
                public int send(String kind, MailTemplate template) {
                    throw new IllegalStateException("발송 대기에 넣지 못함");
                }
            });

            // When
            assertThatThrownBy(failing::sendPending).isInstanceOf(IllegalStateException.class);

            // Then
            assertThat(List.of(pendingCount(), FileTestSupport.outboxCount(KIND),
                    FileTestSupport.auditCount(FileAuditAction.UPLOAD_BLOCKED_ALERT))).containsExactly(2, 0, 0);
        }

        @Test
        @DisplayName("보낼 때 받는 사람이 없어졌으면 알림 차례를 지우기만 하고 메일은 보내지 않는다")
        void sendPending_noRecipients_deletesWithoutMail() {
            // Given
            recordScanner(2);
            UploadBlockAlerts withoutRecipients = createAlerts(new OpsAlerts(outbox, composer, List.of()));

            // When
            int sent = withoutRecipients.sendPending();

            // Then
            assertThat(List.of(sent, pendingCount(), FileTestSupport.outboxCount(KIND),
                    FileTestSupport.auditCount(FileAuditAction.UPLOAD_BLOCKED_ALERT))).containsExactly(0, 0, 0, 0);
        }
    }
}
