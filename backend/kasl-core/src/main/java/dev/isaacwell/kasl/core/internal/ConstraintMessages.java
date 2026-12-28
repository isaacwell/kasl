package dev.isaacwell.kasl.core.internal;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.lang.annotation.Annotation;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.context.support.DefaultMessageSourceResolvable;

/**
 * Bean Validation의 검증 오류를 화면에 보일 글로 바꾼다.
 *
 * <p>
 * 검증 라이브러리의 기본 문구("공백일 수 없습니다", 정규식을 그대로 적은 문구)는 개발자의 말이라 쓰지 않고 문구 사전의 {@code kasl.validation.*}로 바꾼다. 코드가 직접 정한 문구
 * ({@code @NotBlank(message = …)})와 사이트가 문구 사전에 둔 검증 코드({@code NotBlank.form.title})는 그대로 쓴다.
 */
final class ConstraintMessages {

    private static final String PREFIX = "kasl.validation.";

    private final MessageSource messages;

    ConstraintMessages(MessageSource messages) {
        this.messages = messages;
    }

    /**
     * Spring이 모은 검증 오류의 글.
     *
     * @param error
     *            검증 오류
     * @param violation
     *            그 오류를 낸 Bean Validation 결과. 다른 검증기가 낸 오류면 {@code null}
     */
    String message(MessageSourceResolvable error, @Nullable ConstraintViolation<?> violation, Locale locale) {
        if (violation == null || !usesLibraryMessage(violation)) {
            return messages.getMessage(error, locale);
        }
        return messages.getMessage(new DefaultMessageSourceResolvable(error.getCodes(), error.getArguments(),
                describe(violation, locale)), locale);
    }

    /**
     * 검증 결과의 글.
     */
    String message(ConstraintViolation<?> violation, Locale locale) {
        return usesLibraryMessage(violation) ? describe(violation, locale) : violation.getMessage();
    }

    private static boolean usesLibraryMessage(ConstraintViolation<?> violation) {
        String template = violation.getMessageTemplate();
        return template.startsWith("{jakarta.validation.") || template.startsWith("{org.hibernate.validator.");
    }

    private String describe(ConstraintViolation<?> violation, Locale locale) {
        Class<? extends Annotation> type = violation.getConstraintDescriptor()
                .getAnnotation()
                .annotationType();
        if (type == NotBlank.class || type == NotNull.class || type == NotEmpty.class) {
            return text("required", locale);
        }
        if (type == Email.class) {
            return text("email", locale);
        }
        if (type == Size.class) {
            Map<String, Object> attributes = violation.getConstraintDescriptor()
                    .getAttributes();
            return size(attributes.get("min") instanceof Integer min ? min : 0,
                    attributes.get("max") instanceof Integer max ? max : Integer.MAX_VALUE,
                    violation.getInvalidValue() instanceof CharSequence, locale);
        }
        return text("invalid", locale);
    }

    private String size(int min, int max, boolean characters, Locale locale) {
        String unit = characters ? "length" : "items";
        if (min <= 0) {
            return text(unit + ".max", locale, max);
        }
        if (max == Integer.MAX_VALUE) {
            return text(unit + ".min", locale, min);
        }
        return text(unit + ".range", locale, min, max);
    }

    private String text(String name, Locale locale, Object... arguments) {
        return messages.getMessage(PREFIX + name, arguments, locale);
    }
}
