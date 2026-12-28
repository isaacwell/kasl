package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Duration;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 공급자에 보내는 요청 하나. 두 공급자의 공통 기능만 담는다.
 *
 * @param model
 *            모델 이름(설정에서 온다. 코드에 고정하지 않는다)
 * @param system
 *            시스템 프롬프트
 * @param messages
 *            대화
 * @param outputSchema
 *            구조화 출력의 JSON 스키마(JSON 글자). 없으면 글로 답한다
 * @param maxOutputTokens
 *            출력 토큰 상한
 * @param effort
 *            공급자에 넘기는 추론 강도({@code low} 등). 없으면 공급자의 기본값
 * @param timeout
 *            시도 한 번의 시간 제한
 * @param tools
 *            모델이 부를 수 있는 도구. 없으면 도구 없이 답한다
 * @param keyScope
 *            이 호출이 쓰는 API 키(관리자 기능은 관리자 키, 방문자 AI는 방문자 키)
 */
@ModuleApi
public record AiProviderRequest(String model, @Nullable String system, List<AiMessage> messages,
        @Nullable String outputSchema, int maxOutputTokens, @Nullable String effort, Duration timeout,
        List<AiToolSpec> tools, AiKeyScope keyScope) {

    /** 도구 없는 요청(관리자 키). */
    public AiProviderRequest(String model, @Nullable String system, List<AiMessage> messages,
            @Nullable String outputSchema, int maxOutputTokens, @Nullable String effort, Duration timeout) {
        this(model, system, messages, outputSchema, maxOutputTokens, effort, timeout, List.of(), AiKeyScope.ADMIN);
    }

    public AiProviderRequest {
        messages = List.copyOf(messages);
        tools = List.copyOf(tools);
        if (messages.isEmpty()) {
            throw new IllegalArgumentException("메시지가 없습니다");
        }
        if (maxOutputTokens < 1) {
            throw new IllegalArgumentException("출력 토큰 상한은 1 이상이어야 합니다");
        }
    }
}
