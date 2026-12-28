package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;

/** 새 초안의 본문을 무엇으로 시작할지. */
@ModuleApi
public enum PolicyDraftSource {

    /** 시행 중인 버전의 본문을 복사한다. 시행 중인 버전이 없으면 빈 본문이다. */
    PREVIOUS,

    /** 시행 중인 버전이 있어도 빈 본문으로 시작한다. */
    BLANK,

    /**
     * 저장한 초안 작성 도우미의 답과 지금의 사실로 만든 본문으로 시작한다. 답하지 않은 질문이 있으면 만들지 않고({@link PolicyDraftIncompleteException}), 화면에서 채울 수
     * 없는 곳만 {@code [작성 필요: …]} 자리로 남는다.
     */
    ANSWERS
}
