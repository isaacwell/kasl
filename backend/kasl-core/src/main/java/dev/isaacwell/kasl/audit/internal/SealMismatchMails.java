package dev.isaacwell.kasl.audit.internal;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailTemplate;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * 값이 다른 봉인을 최고관리자에게 알리는 이메일. 받는 사람은 중지되지 않은 최고관리자 가운데 이메일을 확인한 계정이다.
 *
 * <p>
 * 보안 알림 메일처럼 로그인 링크를 넣지 않는다. 본문에는 봉인 번호와 시각만 넣고 감사 기록의 내용은 넣지 않는다. 발송 대기에 넣으므로 부른 쪽의 트랜잭션이 되돌려지면 나가지 않는다.
 */
public class SealMismatchMails {

    /** 메일 종류. */
    public static final String KIND = "admin.audit-seal-mismatch";

    private static final Locale LOCALE = KaslLocales.ADMIN_LOCALE;

    private static final String KEY = "kasl.mail.audit.seal-mismatch.";

    private final MailComposer composer;

    private final MailOutbox outbox;

    private final Supplier<List<String>> recipients;

    /**
     * @param composer
     *            메일을 만드는 곳
     * @param outbox
     *            발송 대기
     * @param recipients
     *            받는 사람(최고관리자의 확인된 이메일 주소)
     */
    public SealMismatchMails(MailComposer composer, MailOutbox outbox, Supplier<List<String>> recipients) {
        this.composer = composer;
        this.outbox = outbox;
        this.recipients = recipients;
    }

    /**
     * 받는 사람마다 발송 대기에 넣는다.
     *
     * @param seqs
     *            값이 다른 봉인의 순번
     * @param at
     *            확인한 시각
     * @return 넣은 메일 수
     */
    public int send(List<Long> seqs, Instant at) {
        MailTemplate template = MailTemplate.builder(KEY + "subject")
                .paragraph(KEY + "body", composer.siteLabel(LOCALE))
                .fact(KEY + "seals", seqs.stream()
                        .map(String::valueOf)
                        .collect(Collectors.joining(", ")))
                .fact(KEY + "at", KstTime.format(at, LOCALE))
                .paragraph(KEY + "no-link")
                .build();
        List<String> addresses = recipients.get();
        for (String address : addresses) {
            outbox.enqueue(KIND, composer.compose(address, LOCALE, template));
        }
        return addresses.size();
    }
}
