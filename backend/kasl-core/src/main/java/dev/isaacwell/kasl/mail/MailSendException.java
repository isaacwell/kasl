package dev.isaacwell.kasl.mail;

import org.jspecify.annotations.Nullable;

/**
 * 메일을 보내지 못했다. 이 종류 그대로면 발송 서비스나 설정의 문제(연결, 인증, 보내는 주소, 본문)로 보고, 받는 주소만의 문제는 {@link MailRecipientRejectedException}으로
 * 나눈다. 설명에는 메일 본문과 받는 사람을 넣지 않는다(로그와 {@code mail_outbox.last_error}에 남는다).
 */
public class MailSendException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * @param message
     *            개발자용 설명
     * @param cause
     *            원인
     */
    public MailSendException(String message, @Nullable Throwable cause) {
        super(message, cause);
    }
}
