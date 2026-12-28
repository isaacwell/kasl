package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 초안 작성 도우미의 미리보기.
 *
 * @param questions
 *            보낸 답의 질문마다(이 문서에 해당하는 질문만)
 * @param html
 *            문서 전체의 초안(정화한 HTML). 요청하지 않았으면 {@code null}
 */
@ModuleApi
public record PolicyPreviewView(List<PolicyQuestionPreview> questions, @Nullable String html) {

    /** 목록을 고칠 수 없게 복사한다. */
    public PolicyPreviewView {
        questions = List.copyOf(questions);
    }

    /**
     * 질문 하나의 미리보기.
     *
     * @param id
     *            질문 이름
     * @param fixed
     *            답과 관계없이 그 자리 앞에 늘 있는 문장(내부 관리계획 그 호의 KASL 문장). 없으면 빈 목록
     * @param paragraphs
     *            이 답으로 초안에 들어갈 문단(빈 필수 칸은 {@code [작성 필요: 칸 이름]}). 답이 자리를 지우거나 다른 곳의 문장을 고르기만 하거나 표의 행이 되면 빈 목록
     * @param missing
     *            보이는 칸 가운데 비어 있는 필수 칸의 이름
     */
    public record PolicyQuestionPreview(String id, List<String> fixed, List<String> paragraphs,
            List<String> missing) {

        /** 목록을 고칠 수 없게 복사한다. */
        public PolicyQuestionPreview {
            fixed = List.copyOf(fixed);
            paragraphs = List.copyOf(paragraphs);
            missing = List.copyOf(missing);
        }
    }
}
