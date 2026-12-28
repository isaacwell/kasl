package dev.isaacwell.kasl.ai;

/**
 * 공급자가 응답을 끝낸 이유. 두 공급자의 값을 이 넷으로 모은다.
 */
public enum AiStopReason {

    /** 끝까지 답했다. */
    COMPLETE,

    /** 도구를 부르려고 멈췄다. 결과를 돌려주면 이어진다. */
    TOOL_USE,

    /** 출력 토큰 상한에 닿아 잘렸다. 결과를 쓰지 않는다. */
    MAX_TOKENS,

    /** 공급자가 안전 정책으로 거절했다. 결과를 쓰지 않고 사용자에게 알린다. */
    REFUSAL,

    /** 그 밖의 이유. 결과를 쓰지 않는다. */
    OTHER
}
