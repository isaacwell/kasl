package dev.isaacwell.kasl.core;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.lang.annotation.Annotation;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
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
@ModuleApi
public final class ConstraintMessages {

    private static final String PREFIX = "kasl.validation.";

    private final MessageSource messages;

    /**
     * @param messages
     *            문구 사전
     */
    public ConstraintMessages(MessageSource messages) {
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
    public String message(MessageSourceResolvable error, @Nullable ConstraintViolation<?> violation, Locale locale) {
        if (violation == null || !usesLibraryMessage(violation)) {
            return messages.getMessage(error, locale);
        }
        return messages.getMessage(new DefaultMessageSourceResolvable(error.getCodes(), error.getArguments(),
                describe(violation, locale)), locale);
    }

    /**
     * 검증 결과의 글.
     */
    public String message(ConstraintViolation<?> violation, Locale locale) {
        return usesLibraryMessage(violation) ? describe(violation, locale) : violation.getMessage();
    }

    private static boolean usesLibraryMessage(ConstraintViolation<?> violation) {
        String template = violation.getMessageTemplate();
        return template.startsWith("{jakarta.validation.") || template.startsWith("{org.hibernate.validator.");
    }

    /**
     * 요청의 언어를 아직 모르는 곳(서비스 계층)에서 {@link FieldMessage}로 넘길 오류. 사이트의 회원 부가 정보처럼 검증기를 직접 부르는 모듈이 쓴다.
     *
     * @param field
     *            요청 본문의 필드 이름
     * @param customKey
     *            코드가 직접 정한 문구를 그대로 보일 때의 메시지 키. {@code {0}}에 그 문구를 넣는다
     */
    public static FieldMessage fieldMessage(String field, ConstraintViolation<?> violation, String customKey) {
        if (!usesLibraryMessage(violation)) {
            return FieldMessage.of(field, customKey, violation.getMessage());
        }
        Text text = textOf(violation);
        return new FieldMessage(field, PREFIX + text.name(), text.arguments());
    }

    private String describe(ConstraintViolation<?> violation, Locale locale) {
        Text text = textOf(violation);
        return messages.getMessage(PREFIX + text.name(), text.arguments()
                .toArray(), locale);
    }

    /** 문구 사전의 키({@code kasl.validation.} 뒤)와 끼워 넣을 값. */
    private record Text(String name, List<Object> arguments) {

        static Text of(String name, Object... arguments) {
            return new Text(name, List.of(arguments));
        }
    }

    private static Text textOf(ConstraintViolation<?> violation) {
        Annotation constraint = violation.getConstraintDescriptor()
                .getAnnotation();
        return switch (constraint) {
            case NotBlank ignored -> Text.of("required");
            case NotNull ignored -> Text.of("required");
            case NotEmpty ignored -> Text.of("required");
            case Email ignored -> Text.of("email");
            case Size size -> size(size.min(), size.max(), violation.getInvalidValue() instanceof CharSequence);
            case Min min -> Text.of("number.min", min.value());
            case Max max -> Text.of("number.max", max.value());
            case PositiveOrZero ignored -> Text.of("number.min", 0);
            case Past ignored when isDate(violation) -> Text.of("date.past");
            case PastOrPresent ignored when isDate(violation) -> Text.of("date.past-or-present");
            case Future ignored when isDate(violation) -> Text.of("date.future");
            case FutureOrPresent ignored when isDate(violation) -> Text.of("date.future-or-present");
            default -> Text.of("invalid");
        };
    }

    /** 날짜의 문구는 "오늘"을 기준으로 말하므로 시각이 있는 값({@code Instant} 등)에는 맞지 않는다. */
    private static boolean isDate(ConstraintViolation<?> violation) {
        return violation.getInvalidValue() instanceof LocalDate;
    }

    private static Text size(int min, int max, boolean characters) {
        String unit = characters ? "length" : "items";
        if (min <= 0) {
            return Text.of(unit + ".max", max);
        }
        if (max == Integer.MAX_VALUE) {
            return Text.of(unit + ".min", min);
        }
        return Text.of(unit + ".range", min, max);
    }
}
