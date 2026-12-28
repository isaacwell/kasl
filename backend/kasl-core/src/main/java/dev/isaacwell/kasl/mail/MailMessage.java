package dev.isaacwell.kasl.mail;

import java.util.List;
import java.util.Locale;

/**
 * 보낼 메일 한 통. 본문은 일반 텍스트와 단순 HTML을 함께 담는다(메일 앱이 고른다).
 *
 * <p>
 * {@link MailComposer}가 메시지 사전의 문구로 만든다. 링크가 든 메일은 본문에 토큰이 있으므로 이 값을 로그나 DB에 남기지 않는다.
 *
 * @param to
 *            받는 사람의 주소
 * @param locale
 *            메일의 언어
 * @param subject
 *            제목
 * @param text
 *            일반 텍스트 본문
 * @param html
 *            HTML 본문
 * @param attachments
 *            붙인 파일(없으면 빈 목록). 발송 대기에는 넣지 않는다({@link MailAttachment})
 */
public record MailMessage(String to, Locale locale, String subject, String text, String html,
        List<MailAttachment> attachments) {

    /** 목록을 바뀌지 않게 복사한다. */
    public MailMessage {
        attachments = List.copyOf(attachments);
    }

    /** 붙인 파일이 없는 메일. */
    public MailMessage(String to, Locale locale, String subject, String text, String html) {
        this(to, locale, subject, text, html, List.of());
    }

    /** 같은 메일에 파일을 붙인 것. */
    public MailMessage withAttachments(List<MailAttachment> files) {
        return new MailMessage(to, locale, subject, text, html, files);
    }

    /**
     * 본문과 받는 사람이 로그에 찍히지 않게 가린다.
     */
    @Override
    public String toString() {
        return "MailMessage[to=****, locale=" + locale + ", subject=" + subject + ", text=****, html=****, attachments="
                + attachments.size() + "]";
    }
}
