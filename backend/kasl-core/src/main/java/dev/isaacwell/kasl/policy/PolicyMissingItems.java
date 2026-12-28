package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 답으로 초안을 만들거나 초안에 넣기 전에 채워야 하는 것. 둘 다 비었으면 만들 수 있다. 서버 설정 파일이나 편집기에서만 채울 수 있는 자리는 여기에 없고 초안에 {@code [작성 필요: …]}로 남는다.
 *
 * @param questions
 *            답이 없거나 일부만 답했거나 확인이 필요한 질문(질문 목록의 차례)
 * @param settings
 *            다른 관리 화면에서 채울 값
 */
@ModuleApi
public record PolicyMissingItems(List<PolicyMissingQuestion> questions, List<PolicyMissingSetting> settings) {

    /** 목록을 고칠 수 없게 복사한다. */
    public PolicyMissingItems {
        questions = List.copyOf(questions);
        settings = List.copyOf(settings);
    }

    /** 채울 것이 하나도 없는지. */
    boolean none() {
        return questions.isEmpty() && settings.isEmpty();
    }

    /**
     * 답해야 하는 질문 하나.
     *
     * @param id
     *            질문 이름
     * @param kind
     *            이 질문에 답하는 문서의 도우미. 아동용 안내에 쓰는 처리방침의 답이면 처리방침이다
     * @param state
     *            답의 상태: "unanswered"(답하지 않음), "incomplete"(일부만 답함), "confirm"(질문이 바뀌어 확인 필요)
     * @param field
     *            첫 빈 칸의 이름(저장 오류의 칸 이름에서 {@code answers.<질문>.}을 뺀 것. 되풀이 목록의 행이면 {@code rows[1].name}). 확인이 필요한 답이면
     *            {@code null}
     */
    public record PolicyMissingQuestion(String id, PolicyKind kind, String state, @Nullable String field) {
    }
}
