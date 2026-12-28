package dev.isaacwell.kasl.status;

import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailTemplate;
import java.util.List;
import java.util.Locale;

/**
 * 운영 알림 메일 ({@code docs/manual/operator/08-alerts-incidents.md} "운영 알림 이메일 (앱)").
 *
 * <p>
 * 관리자 화면이나 PC를 열지 않아도 문제를 알 수 있게 운영자(와 고객사 담당자)에게 메일을 보낸다. 받는 사람은 {@code kasl.ops-alert.recipients}다. 메일은 발송 대기에
 * 넣으므로(재시도는 메일 영역이 한다) 부른 쪽의 트랜잭션이 되돌려지면 나가지 않는다. 본문에는 시각과 요약(탐지 이름, 파일 id)만 넣고 <b>파일 내용과 개인정보는 넣지 않는다.</b>
 *
 * <p>
 * "같은 문제는 처음 한 번"은 부르는 쪽이 지킨다: 이미 알린 상태(이미 격리한 파일 등)에서는 다시 부르지 않는다. 이 클래스는 묶거나 횟수를 제한하지 않는다. 잇달아 생길 수 있는 알림은 부르는 쪽이
 * 묶는다: 업로드 차단({@code malware-upload})은 DB에 쌓아 두었다가 5분마다 한 통으로 보낸다(파일 영역의 {@code UploadBlockAlerts}).
 */
public class OpsAlerts {

    private static final Locale LOCALE = Locale.KOREAN;

    private final MailOutbox outbox;

    private final MailComposer composer;

    private final List<String> recipients;

    /**
     * @param outbox
     *            발송 대기
     * @param composer
     *            메일 본문을 만드는 도구
     * @param recipients
     *            받는 사람의 주소
     */
    public OpsAlerts(MailOutbox outbox, MailComposer composer, List<String> recipients) {
        this.outbox = outbox;
        this.composer = composer;
        this.recipients = List.copyOf(recipients);
    }

    /**
     * 알림 메일을 받는 사람마다 발송 대기에 넣는다.
     *
     * @param kind
     *            알림의 종류(예: {@code malware-upload}). 메일 종류는 {@code ops.<kind>}가 된다
     * @param template
     *            내용. 제목은 {@code [사이트] 종류} 모양이 된다
     * @return 넣은 메일 수. 받는 사람이 없으면 0
     */
    public int send(String kind, MailTemplate template) {
        for (String recipient : recipients) {
            outbox.enqueue("ops." + kind, composer.compose(recipient, LOCALE, template));
        }
        return recipients.size();
    }

    /**
     * 받는 사람의 수.
     */
    public int recipientCount() {
        return recipients.size();
    }
}
