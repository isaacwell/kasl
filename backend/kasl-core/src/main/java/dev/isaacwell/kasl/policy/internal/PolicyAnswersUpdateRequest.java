package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.policy.PolicyAnswer;
import dev.isaacwell.kasl.policy.PolicyKind;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

/**
 * 초안 작성 도우미의 답을 저장하는 요청. 이 문서 종류에 해당하는 질문의 답만 받는다. 빈 답(선택·글·행이 모두 없음)은 저장한 답을 지운다(초안에 작성할 자리로 남는다). 다른 종류의 질문에 저장한 답은
 * 그대로 둔다.
 *
 * @param kind
 *            문서의 종류
 * @param answers
 *            질문 이름마다의 답
 * @param version
 *            화면이 읽은 값의 표시({@link PolicyQuestionsView#version()}). 다르면 409다
 */
public record PolicyAnswersUpdateRequest(@NotNull PolicyKind kind, @NotNull Map<String, PolicyAnswer> answers,
        long version) {

    /** 답을 고칠 수 없게 복사한다. */
    public PolicyAnswersUpdateRequest {
        answers = Map.copyOf(answers);
    }
}
