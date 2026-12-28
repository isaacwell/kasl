package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.List;

/**
 * 공급자의 응답 하나.
 *
 * @param text
 *            답한 글(구조화 출력이면 JSON 글자). 거절이면 빈 글일 수 있다
 * @param stopReason
 *            끝난 이유
 * @param inputTokens
 *            입력 토큰 수(캐시에 쓰거나 캐시에서 읽은 토큰 포함)
 * @param outputTokens
 *            출력 토큰 수
 * @param toolCalls
 *            모델이 부르겠다는 도구(병렬 호출이면 여럿). {@code stopReason}이 {@code TOOL_USE}일 때만 있다
 */
@ModuleApi
public record AiProviderResponse(String text, AiStopReason stopReason, long inputTokens, long outputTokens,
        List<AiToolCall> toolCalls) {

    /** 도구 호출 없는 응답. */
    public AiProviderResponse(String text, AiStopReason stopReason, long inputTokens, long outputTokens) {
        this(text, stopReason, inputTokens, outputTokens, List.of());
    }

    public AiProviderResponse {
        toolCalls = List.copyOf(toolCalls);
        if (inputTokens < 0 || outputTokens < 0) {
            throw new IllegalArgumentException("토큰 수는 0 이상이어야 합니다");
        }
    }
}
