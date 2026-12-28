package dev.isaacwell.kasl.ai;

import java.util.List;

/**
 * 변경 도구의 [실행] 카드에 보이는 한 줄 설명. 문구는 메시지 키로 둔다.
 *
 * @param messageKey
 *            메시지 키
 * @param arguments
 *            메시지의 인자
 */
public record AiToolSummary(String messageKey, List<Object> arguments) {

    public AiToolSummary {
        arguments = List.copyOf(arguments);
    }
}
