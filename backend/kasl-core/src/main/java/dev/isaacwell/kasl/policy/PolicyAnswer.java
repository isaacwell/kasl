package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 초안 작성 도우미에서 받은 답 하나 ({@link PolicyQuestions}). 질문마다 칸의 정의({@link PolicyQuestionsView.PolicyField})가 있고, 답은 칸 이름마다의
 * 값이다. 답하지 않은 칸은 없다.
 *
 * @param fields
 *            칸 이름 → 값. 값의 모양은 칸의 종류를 따른다: 글과 고른 것({@code text}, {@code choice}, {@code select})은 글, 여러 개 고른
 *            것({@code checks})은 글의 목록, 행({@code rows})은 칸 이름 → 글의 목록이다. 선택지 {@code other}("그 밖에(직접 입력)")를 고르면
 *            {@code <칸>-other}에 적은 글이 있다
 * @param reason
 *            그렇게 정한 사유. 법령에 정해진 기준이 없는 질문은 꼭 적어야 모두 답한 것이다(비어도 저장은 된다)
 */
@ModuleApi
public record PolicyAnswer(Map<String, Object> fields, @Nullable String reason) {

    /** 칸을 고칠 수 없게 복사한다. 값이 없는 칸은 뺀다. */
    public PolicyAnswer {
        Map<String, Object> copy = new LinkedHashMap<>();
        if (fields != null) {
            fields.forEach((name, value) -> {
                if (value != null) {
                    copy.put(name, value);
                }
            });
        }
        fields = Collections.unmodifiableMap(copy);
    }

    /** 칸 하나만 있는 답. */
    public static PolicyAnswer of(Map<String, Object> fields) {
        return new PolicyAnswer(fields, null);
    }
}
