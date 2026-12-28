package dev.isaacwell.kasl.test;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailSendException;
import dev.isaacwell.kasl.mail.MailSender;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 테스트용 메일 발송 수단: 실제로 보내지 않고 받은 메일을 모아 둔다. {@code @KaslIntegrationTest}가 {@link MailSender} 빈으로 등록한다.
 *
 * <p>
 * 메일 발송은 외부 서비스 경계라 테스트가 대신 세워도 되는 곳이다({@code docs/recipes/README.md} "테스트"). 코어의 발송 대기, 재시도, 메일 장애 상태는 실제 코드가 그대로 돈다.
 *
 * <pre>
 * &#64;Autowired
 * CapturedMails mails;
 *
 * mails.clear();
 * // … 초대 API를 부른다 …
 * String token = mails.tokenOf(mails.lastTo("new@example.org"));
 * </pre>
 *
 * <p>
 * 알림 메일은 발송 대기에 들어가 예약 작업이 보낸다. 테스트에서는 예약 작업이 꺼져 있으므로 {@code MailOutbox.deliverPending()}을 직접 부른 뒤에 여기서 보인다. 링크가 든 메일은
 * 요청이 끝나면 바로 보인다(테스트에서는 같은 스레드에서 보낸다).
 */
public final class CapturedMails implements MailSender {

    private static final Pattern CODE_LINE = Pattern.compile("(?i)(코드|code)\\D{0,20}(\\d{6})(?!\\d)");

    private static final Pattern LINK_TOKEN = Pattern.compile("https?://\\S+#([A-Za-z0-9_-]+)");

    private final List<MailMessage> mails = new ArrayList<>();

    private boolean failing;

    @Override
    public synchronized void send(MailMessage message) {
        if (failing) {
            throw new MailSendException("테스트가 메일 발송을 실패하게 했습니다", null);
        }
        mails.add(message);
    }

    /**
     * 발송을 실패하게 하거나 다시 되게 한다(메일 서비스 장애 테스트).
     */
    public synchronized CapturedMails failing(boolean fail) {
        this.failing = fail;
        return this;
    }

    /**
     * 받은 메일을 모두 지우고 발송이 다시 되게 한다.
     */
    public synchronized void clear() {
        mails.clear();
        failing = false;
    }

    /**
     * 받은 메일 전부(받은 순서).
     */
    public synchronized List<MailMessage> all() {
        return List.copyOf(mails);
    }

    /**
     * 그 주소로 간 메일(받은 순서).
     */
    public synchronized List<MailMessage> to(String address) {
        return mails.stream()
                .filter(mail -> mail.to()
                        .equals(address))
                .toList();
    }

    /**
     * 그 주소로 간 마지막 메일.
     *
     * @throws IllegalStateException
     *             그 주소로 간 메일이 없을 때
     */
    public synchronized MailMessage lastTo(String address) {
        List<MailMessage> found = to(address);
        if (found.isEmpty()) {
            throw new IllegalStateException("그 주소로 간 메일이 없습니다: " + address);
        }
        return found.getLast();
    }

    /**
     * 메일 본문의 링크에서 토큰(주소의 {@code #} 뒤)을 꺼낸다.
     *
     * @throws IllegalStateException
     *             본문에 토큰이 든 링크가 없을 때
     */
    public String tokenOf(MailMessage message) {
        Matcher matcher = LINK_TOKEN.matcher(message.text());
        if (!matcher.find()) {
            throw new IllegalStateException("메일 본문에 토큰이 든 링크가 없습니다: " + message.subject());
        }
        return matcher.group(1);
    }

    /**
     * 메일 본문의 6자리 인증 코드를 꺼낸다(회원 가입·이메일 변경). "코드"(또는 "code")라는 말 뒤에 오는 6자리 숫자다.
     *
     * @throws IllegalStateException
     *             본문에 코드가 없을 때
     */
    public String codeOf(MailMessage message) {
        Matcher matcher = CODE_LINE.matcher(message.text());
        if (!matcher.find()) {
            throw new IllegalStateException("메일 본문에 인증 코드가 없습니다: " + message.subject());
        }
        return matcher.group(2);
    }
}
