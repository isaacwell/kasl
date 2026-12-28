package dev.isaacwell.kasl.forms.internal;

import dev.isaacwell.kasl.forms.PublicForm;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailResultHandler;
import dev.isaacwell.kasl.mail.MailTemplate;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.springframework.context.MessageSource;

/**
 * 공개 폼의 메일. <b>제출 내용과 답변 본문은 넣지 않는다</b>: 메일은 서버 밖으로 나가고 받은 편지함에 오래 남는다.
 *
 * <ul>
 * <li><b>접수 알림</b>(담당자에게): 폼 이름과 받은 시각만 알리고 내용은 관리자 화면에서 보게 한다. 발송 대기에 넣는다.
 * <li><b>답변 알림</b>(문의자에게): 회원에게는 "내 정보의 내 문의에서 보세요"만 알린다(로그인 링크를 넣지 않는다, 발송 대기). 비회원에게는 기한 있는 링크를 보낸다. 링크가 든 메일은 저장하지
 * 않고 커밋 뒤 바로 보내고, 보내지 못하면 결과 처리기가 토큰을 버린다.
 * </ul>
 */
public class FormMails {

    /** 발송 대기의 메일 종류: 접수 알림. */
    public static final String KIND = "form.received";

    /** 메일 종류: 회원에게 보내는 답변 알림. */
    public static final String REPLY_KIND = "form.reply";

    /** 메일 종류: 비회원에게 보내는 답변 링크. */
    public static final String REPLY_LINK_KIND = "form.reply-link";

    /** 메일 종류: 다시 받은 답변 링크. */
    public static final String REPLY_LINKS_KIND = "form.reply-links";

    private static final String KEY = "kasl.forms.mail.";

    private final MailOutbox outbox;

    private final MailComposer composer;

    private final MessageSource messages;

    private final KaslLocales locales;

    private final String baseUrl;

    /**
     * 다시 받은 링크 메일의 문의 하나.
     *
     * @param form
     *            폼의 이름(메일의 언어로 푼 글)
     * @param receivedAt
     *            받은 시각
     * @param token
     *            링크의 토큰 원문
     */
    public record LinkItem(String form, Instant receivedAt, String token) {
    }

    /**
     * @param outbox
     *            발송 대기
     * @param composer
     *            메일 본문 만들기
     * @param messages
     *            문구 사전(폼의 이름)
     * @param locales
     *            켠 언어(링크의 언어 접두어)
     * @param baseUrl
     *            사이트의 주소(끝의 빗금 없음). 링크는 항상 이 주소로만 간다
     */
    public FormMails(MailOutbox outbox, MailComposer composer, MessageSource messages, KaslLocales locales,
            String baseUrl) {
        this.outbox = outbox;
        this.composer = composer;
        this.messages = messages;
        this.locales = locales;
        this.baseUrl = baseUrl;
    }

    /**
     * 제출을 받은 트랜잭션 안에서 알림 메일을 발송 대기에 넣는다. 받는 사람이 없는 폼이면 아무것도 하지 않는다.
     */
    public void notifyReceived(PublicForm form, Instant receivedAt) {
        Locale locale = KaslLocales.ADMIN_LOCALE;
        String name = formName(form, locale);
        MailTemplate template = MailTemplate.builder("kasl.forms.mail.received.subject", name)
                .paragraph("kasl.forms.mail.received.body", name)
                .fact("kasl.forms.mail.received.at", KstTime.format(receivedAt, locale))
                .build();
        for (String recipient : form.notifyRecipients()) {
            outbox.enqueue(KIND, composer.compose(recipient, locale, template));
        }
    }

    /**
     * 회원에게 답변이 등록되었다고 알린다(발송 대기). 링크 없이 내 정보의 "내 문의"를 안내한다.
     */
    public void notifyMemberReply(PublicForm form, Instant receivedAt, String address, Locale locale) {
        String name = formName(form, locale);
        MailTemplate template = MailTemplate.builder(KEY + "reply.subject")
                .paragraph(KEY + "reply.body", name)
                .fact(KEY + "reply.received-at", KstTime.format(receivedAt, locale))
                .paragraph(KEY + "reply.member", composer.siteLabel(locale))
                .paragraph(KEY + "reply.no-body")
                .build();
        outbox.enqueue(REPLY_KIND, composer.compose(address, locale, template));
    }

    /**
     * 비회원에게 답변을 보는 링크를 보낸다(커밋 뒤 바로).
     */
    public void sendReplyLink(PublicForm form, Instant receivedAt, String address, Locale locale, String token,
            Instant expiresAt, MailResultHandler resultHandler) {
        String name = formName(form, locale);
        MailTemplate template = MailTemplate.builder(KEY + "reply.subject")
                .paragraph(KEY + "reply.body", name)
                .fact(KEY + "reply.received-at", KstTime.format(receivedAt, locale))
                .link(KEY + "reply.link", link(locale, token))
                .paragraph(KEY + "reply.expires", KstTime.format(expiresAt, locale))
                .paragraph(KEY + "reply.no-body")
                .paragraph(KEY + "reply.link-warning")
                .build();
        outbox.sendLink(REPLY_LINK_KIND, composer.compose(address, locale, template), resultHandler);
    }

    /**
     * 링크를 다시 보내는 일을 요청 처리 밖에서 한다({@link MailOutbox#runOutsideRequest}). 문의가 있을 때만 하는 일을 옮겨 응답 시간으로 문의가 있는지 드러나지 않게 한다.
     */
    public void outsideRequest(Runnable task) {
        outbox.runOutsideRequest(REPLY_LINKS_KIND, task);
    }

    /**
     * 다시 요청한 사람에게 그 주소로 낸 답변 있는 문의의 링크를 모아 보낸다(커밋 뒤 바로).
     */
    public void sendReplyLinks(String address, Locale locale, List<LinkItem> items, Instant expiresAt,
            MailResultHandler resultHandler) {
        MailTemplate.Builder builder = MailTemplate.builder(KEY + "reply-links.subject")
                .paragraph(KEY + "reply-links.body");
        for (LinkItem item : items) {
            builder.paragraph(KEY + "reply-links.item", item.form(), KstTime.format(item.receivedAt(), locale))
                    .link(KEY + "reply.link", link(locale, item.token()));
        }
        MailTemplate template = builder.paragraph(KEY + "reply.expires", KstTime.format(expiresAt, locale))
                .paragraph(KEY + "reply-links.not-requested")
                .build();
        outbox.sendLink(REPLY_LINKS_KIND, composer.compose(address, locale, template), resultHandler);
    }

    /** 폼의 이름(그 언어로 푼 글). */
    public String formName(PublicForm form, Locale locale) {
        String label = messages.getMessage(form.labelKey(), null, form.labelKey(), locale);
        return label == null ? form.labelKey() : label;
    }

    /** 답변을 보는 화면의 링크. 토큰은 {@code #} 뒤에 두어 서버 로그와 Referer에 남지 않게 한다. */
    private String link(Locale locale, String token) {
        return baseUrl + locales.pathPrefix(locale) + PublicForm.REPLY_PAGE + "#" + token;
    }
}
