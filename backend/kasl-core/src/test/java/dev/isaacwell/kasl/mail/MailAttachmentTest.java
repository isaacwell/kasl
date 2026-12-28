package dev.isaacwell.kasl.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import dev.isaacwell.kasl.files.FileVault.VaultedFile;
import dev.isaacwell.kasl.files.FileVault;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.mail.internal.MailHealth;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 알림 메일의 첨부: 발송 대기에는 암호화 보관 번호만 두고 보낼 때 풀어 붙인다. 파기한 파일이면 다시 시도하지 않고 실패로 끝내고, 읽지 못한 파일이면 다음 시도로 미룬다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class MailAttachmentTest {

    private static final Owner REQUEST = Owner.of("legal-request", 31);

    private static final byte[] DOCUMENT = "%PDF-1.4 시험 요청서".getBytes(StandardCharsets.UTF_8);

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MailHealth health;

    @Autowired
    private FileVault vault;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TransactionTemplate transaction;

    @Value("${kasl.files.dir}")
    private String filesRoot;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        mails.clear();
    }

    private static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private static MailMessage createMessage() {
        return new MailMessage("claimant@example.org", Locale.KOREAN, "통보", "본문", "<p>본문</p>");
    }

    private VaultedFile createDocument() {
        VaultedFile stored = transaction.execute(status -> vault.storeDocument(REQUEST, "요청서.pdf",
                "application/pdf", DOCUMENT));
        assertThat(stored).isNotNull();
        return stored;
    }

    @Nested
    @DisplayName("enqueue 테스트")
    class EnqueueTest {

        @Test
        @DisplayName("보낼 때 암호화 보관의 파일을 풀어 붙이고, 보낸 뒤에는 번호도 지운다")
        void enqueue_withVaultAttachment_attachesOnDelivery() {
            // Given
            VaultedFile document = createDocument();
            long id = outbox.enqueue("legal-request", createMessage(), List.of(document.id()));

            // When
            outbox.deliverPending();

            // Then
            MailMessage sent = mails.lastTo("claimant@example.org");
            assertThat(sent.attachments()).containsExactly(new MailAttachment("요청서.pdf", "application/pdf",
                    DOCUMENT));
            assertThat(db().sql("SELECT attachment_vault_ids IS NULL FROM kasl.mail_outbox WHERE id = :id")
                    .param("id", id)
                    .query(Boolean.class)
                    .single()).isTrue();
        }

        @Test
        @DisplayName("파일 내용은 발송 대기에 넣지 않는다")
        void enqueue_withAttachmentContent_rejected() {
            // Given
            MailMessage message = createMessage().withAttachments(List.of(new MailAttachment("a.pdf",
                    "application/pdf", DOCUMENT)));

            // When
            Throwable thrown = catchThrowable(() -> outbox.enqueue("legal-request",
                    message));

            // Then
            assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("deliverPending 테스트")
    class DeliverPendingTest {

        @Test
        @DisplayName("붙일 파일을 파기했으면 다시 시도하지 않고 실패로 끝낸다")
        void deliverPending_destroyedAttachment_failsAtOnce() {
            // Given
            VaultedFile document = createDocument();
            long id = outbox.enqueue("legal-request", createMessage(), List.of(document.id()));
            transaction.executeWithoutResult(status -> vault.destroy(REQUEST, FileVault.DestroyCause.EXPIRED));

            // When
            outbox.deliverPending();

            // Then
            assertThat(db().sql("SELECT status FROM kasl.mail_outbox WHERE id = :id")
                    .param("id", id)
                    .query(String.class)
                    .single()).isEqualTo("FAILED");
            assertThat(mails.to("claimant@example.org")).isEmpty();
        }

        @Test
        @DisplayName("붙일 파일이 파기된 메일이 앞에 여럿 있어도 같은 차례에 다음 메일을 보내고, 메일 장애로 세지 않는다")
        void deliverPending_destroyedAttachmentsFirst_sendsNextWithoutOutage() {
            // Given
            VaultedFile document = createDocument();
            for (int count = 0; count < 3; count++) {
                outbox.enqueue("legal-request", createMessage(), List.of(document.id()));
            }
            transaction.executeWithoutResult(status -> vault.destroy(REQUEST, FileVault.DestroyCause.EXPIRED));
            outbox.enqueue("test.notice", new MailMessage("reader@example.org", Locale.KOREAN, "알림", "다음 본문",
                    "<p>다음 본문</p>"));

            // When
            int sent = outbox.deliverPending();

            // Then
            assertThat(List.of(String.valueOf(sent), String.valueOf(mails.to("reader@example.org")
                    .size()), String.valueOf(
                            health.status()
                                    .lastFailureAt())))
                    .containsExactly("1", "1", "null");
        }

        @Test
        @DisplayName("파기하지 않은 파일을 읽지 못하면 그 메일만 미루고 다음 메일을 보내며, 메일 장애로 세지 않는다")
        void deliverPending_unreadableAttachment_defersItAndSendsNext() throws Exception {
            // Given
            VaultedFile document = createDocument();
            long id = outbox.enqueue("legal-request", createMessage(), List.of(document.id()));
            outbox.enqueue("test.notice", new MailMessage("reader@example.org", Locale.KOREAN, "알림", "다음 본문",
                    "<p>다음 본문</p>"));
            Path sealed = sealedPath(document);
            byte[] content = Files.readAllBytes(sealed);
            // 같은 이름의 폴더는 읽을 때 입출력 오류가 난다
            Files.delete(sealed);
            Files.createDirectory(sealed);

            // When
            outbox.deliverPending();
            String whileBroken = describeRow(id) + " " + mails.to("reader@example.org")
                    .size() + " "
                    + health.status()
                            .lastFailureAt();
            Files.delete(sealed);
            Files.write(sealed, content);
            clock.advance(Duration.ofMinutes(1));
            outbox.deliverPending();

            // Then
            assertThat(List.of(whileBroken, describeRow(id))).containsExactly("PENDING 1 1 null", "SENT 2");
        }

        private Path sealedPath(VaultedFile document) {
            String name = db().sql("SELECT vault_name FROM kasl.file_vault WHERE id = :id")
                    .param("id", document.id())
                    .query(String.class)
                    .single();
            return Path.of(filesRoot, ".vault", name);
        }

        private static String describeRow(long id) {
            return db().sql("SELECT status || ' ' || attempts FROM kasl.mail_outbox WHERE id = :id")
                    .param("id", id)
                    .query(String.class)
                    .single();
        }
    }
}
