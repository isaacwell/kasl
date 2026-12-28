package dev.isaacwell.kasl.mail;

import dev.isaacwell.kasl.mail.MailTemplate.Part;
import dev.isaacwell.kasl.mail.MailTemplate.PartKind;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;

/**
 * {@link MailTemplate}을 받는 사람의 언어로 풀어 메일 한 통을 만든다.
 *
 * <p>
 * 본문은 일반 텍스트와 단순 HTML 두 가지로 만든다. HTML은 문단과 표, 링크뿐이고 그림, 외부 자원, 스타일시트를 쓰지 않는다. 스타일은 좁은 화면에서 글이 넘치지 않게 하는 줄바꿈만 태그에 적는다.
 * 값은 모두 HTML로 바꿔 넣으므로 표시 이름 같은 입력 값이 태그로 해석되지 않는다. 제목 앞에는 사이트 표시({@code [사이트 이름]})를 붙여 메일 앱에서 사이트별로 가를 수 있게 한다.
 *
 * <p>
 * 사이트 표시는 받는 사람이 아는 사이트 이름이고, 이름을 정하지 않은 사이트는 호스트다. 이름은 관리자가 언제든 바꾸므로 메일을 만들 때마다 읽는다.
 */
public class MailComposer {

    private static final Logger log = LoggerFactory.getLogger(MailComposer.class);

    private static final String FOOTER_KEY = "kasl.mail.common.footer";

    /** 사이트 이름을 정하지 않은 사이트의 맺음말. */
    private static final String FOOTER_HOST_KEY = "kasl.mail.common.footer-host";

    /** 한글은 낱말 사이에서만 줄을 바꾸고, 한 줄보다 긴 낱말(주소, 영문)은 넘치기 전에 끊는다. */
    private static final String BODY_STYLE = "word-break:keep-all;overflow-wrap:anywhere";

    private static final String BODY_OPEN = "<body style=\"" + BODY_STYLE + "\">";

    /** 표의 이름. 값이 길어도 이름의 칸이 한 글자 폭으로 눌려 낱말이 끊기지 않게 한다. */
    private static final String NAME_STYLE = "overflow-wrap:normal";

    /** 링크의 주소는 토큰이 붙어 길다. 어디서든 끊는다. */
    private static final String URL_STYLE = "word-break:break-all";

    private final MessageSource messages;

    private final String host;

    private final Function<Locale, String> siteName;

    /**
     * @param messages
     *            문구 사전
     * @param host
     *            사이트 주소의 호스트
     * @param siteName
     *            그 언어의 사이트 이름을 지금 값으로 읽는 곳. 정하지 않았으면 빈 글자를 준다
     */
    public MailComposer(MessageSource messages, String host, Function<Locale, String> siteName) {
        this.messages = messages;
        this.host = host;
        this.siteName = siteName;
    }

    /**
     * 메일에 적는 사이트의 이름: 그 언어의 사이트 이름, 정하지 않았으면 호스트. 한 줄이다(제어 문자와 줄바꿈이 없다).
     *
     * @param locale
     *            받는 사람의 언어
     */
    public String siteLabel(Locale locale) {
        String name = currentSiteName(locale);
        return name.isEmpty() ? host : name;
    }

    /**
     * 사이트 주소의 호스트. 사람에게 보일 이름이 아니라 주소가 필요한 곳(비밀번호 정책 등)이 쓴다.
     */
    public String siteHost() {
        return host;
    }

    /**
     * 메일을 만든다.
     *
     * @param to
     *            받는 사람의 주소
     * @param locale
     *            메일의 언어. 그 언어의 문구가 없으면 기본 문구(한국어)를 쓴다
     * @param template
     *            내용
     */
    public MailMessage compose(String to, Locale locale, MailTemplate template) {
        String name = currentSiteName(locale);
        String label = name.isEmpty() ? host : name;
        // 제목은 메일 헤더라 문구의 인자에 줄바꿈이 있어도 한 줄로 만든다
        String subject = singleLine("[" + label + "] " + text(template.subjectKey(), template.subjectArguments(),
                locale));
        StringBuilder plain = new StringBuilder();
        StringBuilder html = new StringBuilder();
        html.append("<!doctype html>\n<html lang=\"")
                .append(escape(locale.toLanguageTag()))
                .append("\">\n")
                .append(BODY_OPEN)
                .append('\n');
        boolean inFacts = false;
        for (Part part : template.parts()) {
            if (inFacts && part.kind() != PartKind.FACT) {
                html.append("</table>\n");
                plain.append('\n');
                inFacts = false;
            }
            String partText = text(part.messageKey(), part.arguments(), locale);
            String value = part.value() == null ? "" : part.value();
            switch (part.kind()) {
                case PARAGRAPH -> {
                    plain.append(partText)
                            .append("\n\n");
                    html.append("<p>")
                            .append(lines(partText))
                            .append("</p>\n");
                }
                case FACT -> {
                    if (!inFacts) {
                        html.append("<table style=\"max-width:100%\">\n");
                        inFacts = true;
                    }
                    plain.append(partText)
                            .append(": ")
                            .append(value)
                            .append('\n');
                    html.append("<tr><th align=\"left\" style=\"")
                            .append(NAME_STYLE)
                            .append("\">")
                            .append(escape(partText))
                            .append("</th><td>")
                            .append(lines(value))
                            .append("</td></tr>\n");
                }
                case LINK -> {
                    plain.append(partText)
                            .append(":\n")
                            .append(value)
                            .append("\n\n");
                    html.append("<p><a href=\"")
                            .append(escape(value))
                            .append("\">")
                            .append(escape(partText))
                            .append("</a></p>\n<p style=\"")
                            .append(URL_STYLE)
                            .append("\">")
                            .append(escape(value))
                            .append("</p>\n");
                }
            }
        }
        if (inFacts) {
            html.append("</table>\n");
            plain.append('\n');
        }
        String footer = name.isEmpty()
                ? text(FOOTER_HOST_KEY, List.of(host), locale)
                : text(FOOTER_KEY, List.of(name, host), locale);
        plain.append("--\n")
                .append(footer)
                .append('\n');
        html.append("<hr>\n<p><small>")
                .append(escape(footer))
                .append("</small></p>\n</body>\n</html>\n");
        return new MailMessage(to, locale, subject, plain.toString(), html.toString());
    }

    /**
     * 테스트 발송으로 보낼 사본: 제목 앞에 테스트 발송 표시를 붙이고 본문 맨 앞에 테스트 발송이라는 안내를 넣는다. 그 밖의 글은 원래 메일과 같다.
     *
     * @param message
     *            실제로 보낼 메일과 같은 코드가 만든 메일
     */
    public MailMessage testCopy(MailMessage message) {
        Locale locale = message.locale();
        String banner = text("kasl.mail.test.banner", List.of(), locale);
        String body = BODY_OPEN + "\n";
        return new MailMessage(message.to(), locale,
                text("kasl.mail.test.marked-subject", List.of(message.subject()), locale),
                banner + "\n\n" + message.text(), message.html()
                        .replace(body, body + "<p><strong>" + escape(banner) + "</strong></p>\n<hr>\n"));
    }

    /** 지금의 사이트 이름. 정하지 않았거나 읽지 못하면 빈 글자다: 이름 때문에 보안 알림 같은 메일을 못 보내면 안 된다. */
    private String currentSiteName(Locale locale) {
        try {
            return singleLine(siteName.apply(locale));
        } catch (RuntimeException e) {
            log.warn("사이트 이름을 읽지 못해 메일에 호스트를 적습니다", e);
            return "";
        }
    }

    /** 공백(줄바꿈 포함)은 한 칸으로 줄이고 그 밖의 제어 문자는 뺀다. */
    private static String singleLine(String value) {
        return value.replaceAll("[\\p{Cc}&&[^\\s\\u0085]]", "")
                .replaceAll("[\\s\\u0085\\p{Z}]+", " ")
                .strip();
    }

    private String text(String key, List<Object> arguments, Locale locale) {
        String found = messages.getMessage(key, arguments.toArray(), key, locale);
        return found == null ? key : found;
    }

    /**
     * 글을 HTML로 바꾸고 줄바꿈을 {@code <br>
     * }로 남긴다. HTML에서는 줄바꿈이 빈칸으로 보여 일반 텍스트 본문과 달라진다.
     */
    private static String lines(String value) {
        return escape(value).replace("\n", "<br>\n");
    }

    private static String escape(String value) {
        StringBuilder escaped = new StringBuilder(value.length() + 16);
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '&' -> escaped.append("&amp;");
                case '<' -> escaped.append("&lt;");
                case '>' -> escaped.append("&gt;");
                case '"' -> escaped.append("&quot;");
                case '\'' -> escaped.append("&#39;");
                default -> escaped.append(character);
            }
        }
        return escaped.toString();
    }
}
