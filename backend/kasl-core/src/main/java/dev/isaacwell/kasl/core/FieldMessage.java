package dev.isaacwell.kasl.core;

import java.util.List;

/**
 * 필드 하나의 오류: 필드 이름과 메시지 키. 응답을 만들 때 요청의 언어로 풀어 {@code errors: [{ field, message }]}에 넣는다.
 *
 * @param field
 *            요청 본문의 필드 이름(예: {@code title}, {@code items[0].name}). 특정 필드의 오류가 아니면 빈 글자
 * @param messageKey
 *            메시지 키
 * @param arguments
 *            메시지에 끼워 넣을 값
 */
public record FieldMessage(String field, String messageKey, List<Object> arguments) {

    /**
     * 목록을 바뀌지 않게 복사한다.
     */
    public FieldMessage {
        arguments = List.copyOf(arguments);
    }

    /**
     * 필드 오류 하나를 만든다.
     */
    public static FieldMessage of(String field, String messageKey, Object... arguments) {
        return new FieldMessage(field, messageKey, List.of(arguments));
    }
}
