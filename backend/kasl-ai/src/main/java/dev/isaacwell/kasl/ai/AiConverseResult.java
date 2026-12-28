package dev.isaacwell.kasl.ai;

import java.util.List;

/**
 * 모델 호출 한 번의 결과. 도구는 게이트웨이가 아니라 대화 엔진이 실행한다.
 *
 * @param text
 *            답한 글(도구를 부르는 응답이면 비어 있을 수 있다)
 * @param stopReason
 *            끝난 이유. {@code TOOL_USE}가 아니면 {@code toolCalls}는 비어 있다
 * @param toolCalls
 *            모델이 부르겠다는 도구(병렬 호출이면 여럿)
 * @param provider
 *            공급자
 * @param model
 *            모델
 */
public record AiConverseResult(String text, AiStopReason stopReason, List<AiToolCall> toolCalls, String provider,
        String model) {

    public AiConverseResult {
        toolCalls = List.copyOf(toolCalls);
    }
}
