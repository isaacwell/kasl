package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

/**
 * 초안 작성 도우미의 미리보기 요청. 저장하지 않고, 보낸 답으로 질문마다 초안에 들어갈 문장을 만든다.
 *
 * @param kind
 *            문서의 종류
 * @param answers
 *            질문 이름마다의 답(화면에서 고치는 중인 답). 보내지 않은 질문은 저장한 답을 쓴다
 * @param full
 *            문서 전체의 초안(정화한 HTML)도 만들지
 */
@ModuleApi
public record PolicyPreviewRequest(@NotNull PolicyKind kind, @NotNull Map<String, PolicyAnswer> answers,
        boolean full) {

    /** 답을 고칠 수 없게 복사한다. */
    public PolicyPreviewRequest {
        answers = Map.copyOf(answers);
    }
}
