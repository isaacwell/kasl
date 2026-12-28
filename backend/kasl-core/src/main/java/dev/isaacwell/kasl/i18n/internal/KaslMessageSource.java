package dev.isaacwell.kasl.i18n.internal;

import java.text.MessageFormat;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.context.support.ResourceBundleMessageSource;

/**
 * 코어의 문구 사전. {@link ResourceBundleMessageSource}에 한국어 조사 고르기를 더했다: 문구에 {@code {0}을(를)}처럼 자리 표시 바로 뒤의 조사 표기가 있으면 끼워 넣은
 * 값을 보고 하나만 남긴다({@link KoreanJosa}). 조사 표기는 한국어 문구에만 쓰므로 언어로 가리지 않는다: 영어 사전에 키가 없어 한국어 문구로 대신할 때도 고른다. 조사 표기가 없는 문구는
 * {@link MessageFormat}으로 그대로 만든다.
 */
public class KaslMessageSource extends ResourceBundleMessageSource {

    @Override
    protected MessageFormat createMessageFormat(String msg, @Nullable Locale locale) {
        return KoreanJosa.hasMarker(msg)
                ? new JosaMessageFormat(msg, locale)
                : super.createMessageFormat(msg, locale);
    }

    /**
     * 조사 표기가 있는 문구는 값을 끼워 넣은 뒤 조사를 고른다. {@link MessageFormat}의 {@code format}은 덮어쓸 수 없어(final) 여기서 나눈다. 그 밖의 문구와 사전에 없는
     * 키(공통 문구, 부모 사전)는 원래 순서대로 찾는다.
     */
    @Override
    protected @Nullable String getMessageInternal(@Nullable String code, Object @Nullable [] args,
            @Nullable Locale locale) {
        if (code != null && locale != null && args != null && args.length > 0) {
            MessageFormat format = resolveCode(code, locale);
            if (format instanceof JosaMessageFormat) {
                Object[] arguments = resolveArguments(args, locale);
                synchronized (format) {
                    return KoreanJosa.format(format, arguments);
                }
            }
        }
        return super.getMessageInternal(code, args, locale);
    }

    /** 기본 문구(사전에 없을 때 쓰는 글)에도 같은 규칙을 쓴다. */
    @Override
    protected String formatMessage(String msg, Object @Nullable [] args, @Nullable Locale locale) {
        if (args == null || args.length == 0 || !KoreanJosa.hasMarker(msg)) {
            return super.formatMessage(msg, args, locale);
        }
        return KoreanJosa.format(new MessageFormat(msg, locale), resolveArguments(args, locale));
    }

    /** 조사 표기가 있는 문구의 {@link MessageFormat}. 표시일 뿐 동작은 같고, {@link #getMessageInternal}이 이것을 보고 조사를 고른다. */
    static final class JosaMessageFormat extends MessageFormat {

        private static final long serialVersionUID = 1L;

        JosaMessageFormat(String pattern, @Nullable Locale locale) {
            super(pattern, locale);
        }
    }
}
