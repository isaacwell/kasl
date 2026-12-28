package dev.isaacwell.kasl.core;

import java.util.List;
import org.springframework.http.HttpStatus;

/**
 * 입력이 업무 규칙에 맞지 않을 때 던진다(400). Bean Validation 애너테이션으로 표현할 수 없는 검사(다른 필드나 DB 값에 따라 달라지는 것)에 쓴다. 응답은 애너테이션 검증 오류와 같은
 * 모양이다: {@code errors: [{ field, message }]}.
 *
 * <pre>
 * throw InvalidInputException.of("endsAt", "site.event.error.ends-before-start");
 * </pre>
 */
public class InvalidInputException extends ApiException {

    /** 응답 {@code detail}의 메시지 키. */
    public static final String MESSAGE_KEY = "kasl.error.validation";

    /** 응답의 {@code code}. */
    public static final String CODE = "validation";

    private final transient List<FieldMessage> fieldMessages;

    /**
     * @param fieldMessages
     *            필드별 오류
     */
    public InvalidInputException(List<FieldMessage> fieldMessages) {
        super(HttpStatus.BAD_REQUEST, CODE, MESSAGE_KEY);
        this.fieldMessages = List.copyOf(fieldMessages);
    }

    /**
     * 필드 하나의 오류로 만든다.
     */
    public static InvalidInputException of(String field, String messageKey, Object... arguments) {
        return new InvalidInputException(List.of(FieldMessage.of(field, messageKey, arguments)));
    }

    @Override
    public List<FieldMessage> fieldMessages() {
        return fieldMessages;
    }
}
