package dev.isaacwell.kasl.mail;

/**
 * 메일 한 통을 실제로 내보내는 수단.
 *
 * <p>
 * 기본 구현은 SMTP다(AWS SES도 SES의 SMTP 접속으로 쓴다). 개발 환경은 보내지 않고 메모리에 쌓는 구현을 쓰고, 테스트는 {@code kasl-test}의
 * {@code CapturedMails}를 쓴다. 기능 코드는 이 인터페이스를 직접 부르지 않고 {@link MailOutbox}를 거친다. 재시도, 메일 장애 상태, 실패 기록을
 * {@link MailOutbox}가 맡기 때문이다.
 *
 * <p>
 * 직접 구현할 때는 실패의 종류를 예외로 나눈다. {@link MailOutbox}가 그것으로 다음 할 일을 정한다.
 *
 * <ul>
 * <li>받는 주소만 거절됐다: {@link MailRecipientRejectedException}. 다시 보내도 거절되면(없는 주소) {@code permanent}를 참으로, 나중에 될 수
 * 있으면(그레이리스팅) 거짓으로 한다. 메일 장애로 세지 않고 다음 메일을 계속 보낸다.
 * <li>그 밖의 실패(연결, 인증, 보내는 주소, 본문, 발송 한도): {@link MailSendException}. 메일 장애로 세고 그 차례의 발송을 멈춘 뒤 나중에 다시 시도한다. 다른 실행 시 예외도
 * 이렇게 다룬다.
 * </ul>
 */
@FunctionalInterface
public interface MailSender {

    /**
     * 메일을 보낸다. 돌아오면 발송 서비스가 받아들인 것이다.
     *
     * @throws MailRecipientRejectedException
     *             이 받는 주소만 거절됐을 때
     * @throws MailSendException
     *             발송 서비스나 설정의 문제로 보내지 못했을 때
     */
    void send(MailMessage message);
}
