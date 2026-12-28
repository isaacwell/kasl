package dev.isaacwell.kasl.mail.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import dev.isaacwell.kasl.mail.MailAttachment;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailRecipientRejectedException;
import dev.isaacwell.kasl.mail.MailSendException;
import jakarta.mail.BodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.internet.MimeUtility;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/**
 * SMTP 발송: 받는 사람은 주소 하나(addr-spec)여야 하고, 받는 주소만의 거절과 서비스의 문제를 나눈다.
 */
class SmtpMailSenderTest {

    private static MailMessage createMessage(String to) {
        return new MailMessage(to, Locale.KOREAN, "제목", "본문", "<p>본문</p>");
    }

    @Nested
    @DisplayName("send 테스트")
    class SendTest {

        @Test
        @DisplayName("주소 하나인 받는 사람에게는 보낸다")
        void send_plainAddress_sends() throws Exception {
            // Given
            RecordingSender recording = new RecordingSender();

            // When
            new SmtpMailSender(recording, "noreply@example.org").send(createMessage("someone@example.org"));

            // Then
            assertThat(recording.sent.getFirst()
                    .getAllRecipients()[0].toString()).isEqualTo("someone@example.org");
        }

        @Test
        @DisplayName("표시 이름이 붙은 받는 사람은 보내지 않고 MailSendException을 던진다")
        void send_displayNameRecipient_throws() {
            // Given
            RecordingSender recording = new RecordingSender();

            // When
            Throwable thrown = catchThrowable(() -> new SmtpMailSender(recording, "noreply@example.org")
                    .send(createMessage("1<victim@example.org>")));

            // Then
            assertThat(List.of(String.valueOf(thrown instanceof MailSendException), String.valueOf(recording.sent
                    .size()))).containsExactly("true", "0");
        }

        @Test
        @DisplayName("주석이 붙은 받는 사람은 보내지 않는다")
        void send_commentRecipient_throws() {
            // Given
            RecordingSender recording = new RecordingSender();

            // When
            Throwable thrown = catchThrowable(() -> new SmtpMailSender(recording, "noreply@example.org")
                    .send(createMessage("(3)victim@example.org")));

            // Then
            assertThat(thrown).isInstanceOf(MailSendException.class);
        }

        @Test
        @DisplayName("붙일 파일이 있으면 이름과 형식을 지닌 첨부로 넣는다")
        void send_withAttachment_addsMimePart() throws Exception {
            // Given
            RecordingSender recording = new RecordingSender();
            MailMessage message = createMessage("someone@example.org").withAttachments(List.of(new MailAttachment(
                    "요청서.pdf", "application/pdf", "%PDF-1.4".getBytes(StandardCharsets.US_ASCII))));

            // When
            new SmtpMailSender(recording, "noreply@example.org").send(message);

            // Then
            MimeMultipart mixed = (MimeMultipart) recording.sent.getFirst()
                    .getContent();
            BodyPart last = mixed.getBodyPart(mixed.getCount() - 1);
            assertThat(List.of(String.valueOf(MimeUtility.decodeText(last.getFileName())), String.valueOf(last
                    .getDataHandler()
                    .getContentType()
                    .startsWith("application/pdf")))).containsExactly("요청서.pdf", "true");
        }
    }

    @Nested
    @DisplayName("send의 거절 구분 테스트 (실제 SMTP 응답)")
    class SendRejectionTest {

        private static final String RECIPIENT = "relay@example.org";

        /** 그 명령에 그 응답을 하는 서버로 보낸 결과: 받는 주소의 거절이면 영구인지, 아니면 서비스의 문제. */
        private static String send(String command, String reply) throws Exception {
            try (FakeSmtpServer server = new FakeSmtpServer().reply(command, reply)) {
                Throwable thrown = catchThrowable(() -> new SmtpMailSender(server.createSender(), "noreply@example.org")
                        .send(createMessage(RECIPIENT)));
                if (thrown instanceof MailRecipientRejectedException rejected) {
                    return rejected.permanent() ? "영구 거절" : "일시 거절";
                }
                return thrown instanceof MailSendException ? "서비스" : String.valueOf(thrown);
            }
        }

        @ParameterizedTest
        @ValueSource(strings = {"550 5.1.1 <relay@example.org>: Recipient address rejected: User unknown",
                "550 No such user relay@example.org", "553 5.1.3 Bad recipient address syntax",
                "552 5.2.2 Mailbox full", "552 5.2.2 Mailbox quota exceeded"})
        @DisplayName("RCPT TO가 주소나 메일함을 이유로 5xx로 거절되면 영구 거절이다")
        void send_recipientPermanentlyRejected_isPermanent(String reply) throws Exception {
            // When
            String result = send("RCPT TO", reply);

            // Then
            assertThat(result).isEqualTo("영구 거절");
        }

        @ParameterizedTest
        @ValueSource(strings = {"450 4.2.0 Greylisted, try again later", "451 4.7.1 Greylisting in action",
                "451 Please try again later", "452 4.2.2 Mailbox full"})
        @DisplayName("RCPT TO가 4xx로 거절되면 일시 거절이다")
        void send_recipientTemporarilyRejected_isTemporary(String reply) throws Exception {
            // When
            String result = send("RCPT TO", reply);

            // Then
            assertThat(result).isEqualTo("일시 거절");
        }

        @ParameterizedTest
        @ValueSource(strings = {"554 5.7.1 <relay@example.org>: Relay access denied", "550 relay not permitted",
                "454 4.7.1 Relay access denied", "530 5.7.0 Authentication required",
                "550 5.1.8 Sender address rejected: Domain not found", "451 4.3.0 Temporary lookup failure",
                "421 4.3.2 Service shutting down", "503 5.5.1 Bad sequence of commands",
                "550 Daily sending quota exceeded", "550 5.4.5 Daily user sending limit exceeded",
                "550 5.1.90 Your message can't be sent because you've reached your daily limit for message recipients",
                "452 4.2.0 Too many messages, try again later", "451 4.7.1 Sending rate limit reached",
                "454 Throttling failure: Maximum sending rate exceeded"})
        @DisplayName("RCPT TO에서 거절됐어도 중계·인증·보내는 주소·서버·발송 한도의 문제면 서비스의 문제다")
        void send_serviceFaultAtRecipient_isServiceFailure(String reply) throws Exception {
            // When
            String result = send("RCPT TO", reply);

            // Then
            assertThat(result).isEqualTo("서비스");
        }

        @ParameterizedTest
        @CsvSource({"AUTH, 535 5.7.8 Authentication failed", "MAIL FROM, 550 5.1.1 Sender rejected",
                "MAIL FROM, 451 4.1.8 Sender domain lookup failed", "., 554 5.6.0 Message rejected",
                "., 454 Throttling failure: Daily message quota exceeded"})
        @DisplayName("인증, 보내는 주소, 본문이 거절되면 서비스의 문제다")
        void send_otherCommandRejected_isServiceFailure(String command, String reply) throws Exception {
            // When
            String result = send(command, reply);

            // Then
            assertThat(result).isEqualTo("서비스");
        }

        @Test
        @DisplayName("거절의 설명에는 응답 코드만 있고 받는 사람 주소가 없다")
        void send_recipientRejected_messageHasOnlyCodes() throws Exception {
            try (FakeSmtpServer server = new FakeSmtpServer().reply("RCPT TO", "550 5.1.1 <relay@example.org>: no")) {
                // When
                Throwable thrown = catchThrowable(() -> new SmtpMailSender(server.createSender(), "noreply@example.org")
                        .send(createMessage(RECIPIENT)));

                // Then
                assertThat(thrown).hasMessageContaining("550 5.1.1")
                        .hasMessageNotContaining("example.org");
            }
        }
    }

    /** 실제로 접속하지 않고 보낼 메시지를 모은다. */
    private static final class RecordingSender extends JavaMailSenderImpl {

        private final List<MimeMessage> sent = new ArrayList<>();

        @Override
        protected void doSend(MimeMessage[] mimeMessages, Object @Nullable [] originalMessages) {
            sent.addAll(List.of(mimeMessages));
        }
    }
}
