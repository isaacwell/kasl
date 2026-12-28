package dev.isaacwell.kasl.mail.internal;

import dev.isaacwell.kasl.mail.EmailAddresses;
import dev.isaacwell.kasl.mail.MailAttachment;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailRecipientRejectedException;
import dev.isaacwell.kasl.mail.MailSendException;
import dev.isaacwell.kasl.mail.MailSender;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.jspecify.annotations.Nullable;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.core.io.ByteArrayResource;

/**
 * SMTP로 메일을 보낸다. 운영의 기본 구현이다.
 *
 * <p>
 * AWS SES도 SES의 SMTP 접속(SMTP 자격 증명)으로 쓴다. AWS SDK를 넣으면 jar와 메모리가 커지고, SMTP는 어느 발송 서비스로도 바꿀 수 있기 때문이다. 접속 정보는 표준
 * {@code spring.mail.*}에서 온다. 본문은 일반 텍스트와 HTML을 함께 싣는다.
 *
 * <p>
 * 받는 사람은 주소 하나({@link EmailAddresses#isAddrSpec})여야 한다. 표시 이름이나 주석이 붙은 값은 보내지 않는다: 기능 코드가 검사를 빠뜨려도 메일 라이브러리가 그 값을 풀어
 * 입력과 다른 사람에게 보내지 않게 하는 마지막 한 겹이다.
 *
 * <p>
 * 받는 주소만 거절된 것({@link MailRecipientRejectedException})은 {@code RCPT TO}의 응답으로만 본다. 그 응답도 모두 받는 주소의 탓은 아니다: 메일 서버는 인증이
 * 없거나 중계를 허용하지 않거나 보내는 주소가 틀린 것도 흔히 이 단계에서 거절한다. 그런 응답은 응답 코드와 확장 상태 코드(RFC 3463)로 가려 서비스의 문제로 둔다. 보내는 쪽의 발송 한도를 넘었다는
 * 응답도 서비스의 문제다: 주소의 거절에 쓰는 코드({@code 550}, {@code 5.1.90})로 오는 서비스가 있어 응답의 글로 가린다. 받는 사람의 탓으로 보면 멀쩡한 주소의 메일이 다시 시도되지 않고
 * 끝난다.
 */
public class SmtpMailSender implements MailSender {

    /** 응답 앞의 확장 상태 코드({@code 550 5.1.1 …}): 종류, 주제, 세부. */
    private static final Pattern ENHANCED_STATUS = Pattern
            .compile("^\\d{3}[ -]([45])\\.(\\d{1,3})\\.(\\d{1,3})(?!\\S)");

    /** 받는 주소에 관한 것이 아닌 응답 코드: 서비스 종료, 명령 순서, 인증, TLS. 확장 상태 코드가 있어도 이것이 먼저다. */
    private static final Set<Integer> SERVICE_CODES = Set.of(421, 454, 500, 502, 503, 504, 530, 534, 535, 538);

    /** 확장 상태 코드가 없을 때 받는 주소의 거절로 보는 응답 코드(RFC 5321의 메일함 응답과 주소 문법 오류). */
    private static final Set<Integer> MAILBOX_CODES = Set.of(450, 451, 452, 501, 550, 551, 552, 553);

    /** 확장 상태 코드 없이 중계·인증을 거절하는 서버의 글(Exim의 {@code 550 relay not permitted} 등). */
    private static final Pattern RELAY_DENIED = Pattern.compile("\\brelay|\\bauthenticat", Pattern.CASE_INSENSITIVE);

    /**
     * 보내는 쪽의 발송 한도를 넘었다는 응답의 글(예: {@code Daily message quota exceeded}, {@code Maximum sending rate exceeded},
     * {@code reached your daily limit for message recipients}). 받는 사람의 메일함 용량({@code mailbox quota exceeded})과 가르려고
     * 보내기나 기간을 뜻하는 말이 함께 있을 때만 본다.
     */
    private static final Pattern SENDING_LIMIT = Pattern.compile(
            "throttl|too many (?:e-?mails|messages|recipients)|\\brate[- ]limit|"
                    + "\\b(?:daily|hourly|sending|outgoing|outbound|submission)\\b[^.;]{0,40}\\b(?:limit|quota|rate)\\b|"
                    + "\\b(?:limit|quota)\\b[^.;]{0,40}\\b(?:daily|hourly|per (?:day|hour|minute)|sending|outgoing|outbound)\\b",
            Pattern.CASE_INSENSITIVE);

    private final JavaMailSender mailSender;

    private final String from;

    /**
     * @param mailSender
     *            SMTP 접속({@code spring.mail.*})
     * @param from
     *            발신 주소
     */
    public SmtpMailSender(JavaMailSender mailSender, String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    @Override
    public void send(MailMessage message) {
        if (!EmailAddresses.isAddrSpec(message.to())) {
            throw new MailRecipientRejectedException("받는 사람은 이메일 주소 하나여야 합니다", true, null);
        }
        try {
            MimeMessage mime = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mime, true, StandardCharsets.UTF_8.name());
            helper.setFrom(from);
            helper.setTo(message.to());
            helper.setSubject(message.subject());
            helper.setText(message.text(), message.html());
            for (MailAttachment attachment : message.attachments()) {
                helper.addAttachment(attachment.filename(), new ByteArrayResource(attachment.content()), attachment
                        .contentType());
            }
            mailSender.send(mime);
        } catch (MailException | MessagingException e) {
            SMTPAddressFailedException rejected = findRejectedRecipient(e);
            if (rejected != null && isRecipientFault(rejected, message.to())) {
                // 응답의 글에는 받는 사람 주소가 들어 있을 수 있어 코드만 남긴다
                throw new MailRecipientRejectedException("메일 서버가 받는 주소를 거절했습니다: " + rejected.getReturnCode()
                        + enhancedStatus(rejected).map(status -> " " + status.group(1) + "." + status.group(2) + "."
                                + status.group(3))
                                .orElse(""),
                        rejected.getReturnCode() >= 500, e);
            }
            // 원인의 설명에 받는 사람 주소가 들어 있을 수 있어 종류만 남긴다.
            throw new MailSendException("SMTP 발송 실패: " + e.getClass()
                    .getSimpleName(), e);
        }
    }

    /** {@code RCPT TO}가 거절된 응답. 그 밖의 실패(연결, 인증, {@code MAIL FROM}, 본문)면 {@code null}. */
    private static @Nullable SMTPAddressFailedException findRejectedRecipient(Exception e) {
        if (!(e instanceof org.springframework.mail.MailSendException failed)) {
            return null;
        }
        for (Exception found : failed.getMessageExceptions()) {
            Exception current = found;
            while (current instanceof MessagingException messaging) {
                if (messaging instanceof SMTPAddressFailedException rejected) {
                    return rejected;
                }
                current = messaging.getNextException();
            }
        }
        return null;
    }

    /** 거절이 이 받는 주소의 탓인지. 서비스나 설정의 탓이거나 확실하지 않으면 거짓. */
    private static boolean isRecipientFault(SMTPAddressFailedException rejected, String recipient) {
        int code = rejected.getReturnCode();
        if (code < 400 || code > 599 || SERVICE_CODES.contains(code)) {
            return false;
        }
        // 받는 주소는 사람이 넣은 값이라 글을 보기 전에 뺀다
        String text = reply(rejected).replace(recipient, "");
        if (SENDING_LIMIT.matcher(text)
                .find()) {
            return false;
        }
        Optional<Matcher> enhanced = enhancedStatus(rejected);
        if (enhanced.isEmpty()) {
            return MAILBOX_CODES.contains(code) && !RELAY_DENIED.matcher(text)
                    .find();
        }
        int detail = Integer.parseInt(enhanced.get()
                .group(3));
        return switch (Integer.parseInt(enhanced.get()
                .group(2))) {
            // 주소의 상태. 7과 8은 보내는 주소의 문제다
            case 1 -> detail != 7 && detail != 8;
            // 메일함의 상태, 그 밖
            case 0, 2 -> true;
            // 정책. 5.7.x는 중계·인증 거절에 쓰여 받는 주소의 탓인지 가릴 수 없다. 4.7.x는 그레이리스팅이 쓴다
            case 7 -> code < 500;
            // 메일 시스템, 네트워크, 프로토콜, 본문
            default -> false;
        };
    }

    private static Optional<Matcher> enhancedStatus(SMTPAddressFailedException rejected) {
        Matcher matcher = ENHANCED_STATUS.matcher(reply(rejected));
        return matcher.find() ? Optional.of(matcher) : Optional.empty();
    }

    private static String reply(SMTPAddressFailedException rejected) {
        String text = rejected.getMessage();
        return text == null ? "" : text;
    }
}
