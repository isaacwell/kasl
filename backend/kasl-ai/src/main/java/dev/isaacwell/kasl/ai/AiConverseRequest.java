package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 대화 엔진이 게이트웨이에 맡기는 모델 호출 한 번.
 *
 * @param profile
 *            프로필
 * @param admin
 *            관리자 챗봇이면 그 관리자(방문자 AI는 {@code null})
 * @param promptVersion
 *            프롬프트의 버전(감사 기록과 사용량에 남는다)
 * @param system
 *            시스템 프롬프트
 * @param messages
 *            대화
 * @param tools
 *            모델에게 주는 도구
 * @param continuation
 *            같은 질문의 도구 호출 반복에서 이어진 호출
 * @param conversationId
 *            대화 식별자(감사 기록에 남는다)
 */
public record AiConverseRequest(AiProfile profile, @Nullable AdminPrincipal admin, String promptVersion,
        String system, List<AiMessage> messages, List<AiToolSpec> tools, boolean continuation,
        String conversationId) {

    public AiConverseRequest {
        messages = List.copyOf(messages);
        tools = List.copyOf(tools);
        if ((profile == AiProfile.ADMIN_ASSISTANT) != (admin != null)) {
            throw new IllegalArgumentException("admin은 관리자 챗봇(ADMIN_ASSISTANT)의 호출에만 넣고, 그 호출에는 꼭 넣어야 합니다");
        }
    }
}
