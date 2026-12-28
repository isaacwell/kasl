package dev.isaacwell.kasl.mail;

import org.jspecify.annotations.Nullable;

/**
 * 발송 서비스는 정상인데 이 받는 주소만 거절했다. {@link MailSender}의 구현이 던지면 {@link MailOutbox}는 메일 장애로 세지 않고 다음 메일을 계속 보낸다.
 *
 * <ul>
 * <li>{@link #permanent()}가 참(없는 주소 등): 다시 보내도 결과가 같다. 그 메일만 바로 실패로 끝낸다.
 * <li>거짓(그레이리스팅, 가득 찬 메일함 등): 그 메일만 다음 시도로 미룬다.
 * </ul>
 *
 * <p>
 * 받는 주소의 탓인지 서비스나 설정의 탓(연결, 인증, 보내는 주소, 본문, 발송 한도)인지 확실하지 않으면 {@link MailSendException}을 던진다: 설정이 틀린 것을 받는 주소의 탓으로 보면
 * 모든 메일이 다시 시도되지 않고 사라진다.
 */
public class MailRecipientRejectedException extends MailSendException {

    private static final long serialVersionUID = 1L;

    private final boolean permanent;

    /**
     * @param message
     *            개발자용 설명. 받는 사람 주소를 넣지 않는다
     * @param permanent
     *            다시 보내도 거절될지
     * @param cause
     *            원인
     */
    public MailRecipientRejectedException(String message, boolean permanent, @Nullable Throwable cause) {
        super(message, cause);
        this.permanent = permanent;
    }

    /**
     * 다시 보내도 거절될지. 거짓이면 나중에 다시 보내 본다.
     */
    public boolean permanent() {
        return permanent;
    }
}
