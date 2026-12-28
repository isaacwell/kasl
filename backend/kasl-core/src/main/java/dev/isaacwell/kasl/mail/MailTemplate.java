package dev.isaacwell.kasl.mail;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 메일 한 통의 내용을 메시지 키로 적은 것. {@link MailComposer}가 받는 사람의 언어로 풀어 {@link MailMessage}를 만든다.
 *
 * <p>
 * 템플릿 엔진을 쓰지 않는다. 메일은 문단, "이름: 값" 줄, 링크 하나로 충분하고, 문구는 화면과 같은 메시지 사전에 둔다.
 *
 * <pre>
 * MailTemplate template = MailTemplate.builder("kasl.mail.auth.passkey-registered.subject")
 *         .paragraph("kasl.mail.auth.passkey-registered.body", username)
 *         .fact("kasl.mail.common.at", KstTime.format(at, locale))
 *         .paragraph("kasl.mail.common.not-you")
 *         .build();
 * </pre>
 *
 * @param subjectKey
 *            제목의 메시지 키
 * @param subjectArguments
 *            제목 문구에 넣을 값
 * @param parts
 *            본문을 이루는 조각(적은 순서대로)
 */
public record MailTemplate(String subjectKey, List<Object> subjectArguments, List<Part> parts) {

    /**
     * 목록을 고칠 수 없게 복사한다.
     */
    public MailTemplate {
        subjectArguments = List.copyOf(subjectArguments);
        parts = List.copyOf(parts);
    }

    /**
     * 템플릿을 만들기 시작한다.
     */
    public static Builder builder(String subjectKey, Object... subjectArguments) {
        return new Builder(subjectKey, List.of(subjectArguments));
    }

    /**
     * 본문 조각의 종류.
     */
    public enum PartKind {

        /** 문단. */
        PARAGRAPH,

        /** "이름: 값" 한 줄. */
        FACT,

        /** 링크. */
        LINK
    }

    /**
     * 본문 조각 하나.
     *
     * @param kind
     *            종류
     * @param messageKey
     *            문단의 문구, 값의 이름, 링크의 이름의 메시지 키
     * @param arguments
     *            문구에 넣을 값
     * @param value
     *            {@link PartKind#FACT}의 값이나 {@link PartKind#LINK}의 주소. 문단이면 {@code null}
     */
    public record Part(PartKind kind, String messageKey, List<Object> arguments, @Nullable String value) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public Part {
            arguments = List.copyOf(arguments);
        }

        /**
         * 링크 주소(토큰이 들어 있다)가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "Part[kind=" + kind + ", messageKey=" + messageKey + "]";
        }
    }

    /**
     * {@link MailTemplate}을 만든다.
     */
    public static final class Builder {

        private final String subjectKey;

        private final List<Object> subjectArguments;

        private final List<Part> parts = new ArrayList<>();

        private Builder(String subjectKey, List<Object> subjectArguments) {
            this.subjectKey = subjectKey;
            this.subjectArguments = subjectArguments;
        }

        /**
         * 문단을 더한다.
         */
        public Builder paragraph(String messageKey, Object... arguments) {
            parts.add(new Part(PartKind.PARAGRAPH, messageKey, List.of(arguments), null));
            return this;
        }

        /**
         * "이름: 값" 줄을 더한다(시각, IP 주소 등). 값이 {@code null}이면 더하지 않는다.
         */
        public Builder fact(String labelKey, @Nullable String value) {
            if (value != null) {
                parts.add(new Part(PartKind.FACT, labelKey, List.of(), value));
            }
            return this;
        }

        /**
         * 링크를 더한다. 링크는 본인이 방금 요청한 메일에만 넣는다.
         */
        public Builder link(String labelKey, String url) {
            parts.add(new Part(PartKind.LINK, labelKey, List.of(), url));
            return this;
        }

        /**
         * 템플릿을 만든다.
         */
        public MailTemplate build() {
            return new MailTemplate(subjectKey, subjectArguments, parts);
        }
    }
}
