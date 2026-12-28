package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 시행할 때 시스템이 판정하지 못해 관리자에게 물은 것의 답.
 */
@ModuleApi
public enum PolicyEnforceAnswer {

    /** 물은 문장대로라고 확인했다. */
    CONFIRMED,

    /** 필수 항목을 본문의 다른 곳에 적었다. */
    ELSEWHERE,

    /** 이 사이트는 그 필수 항목에 해당하지 않는다. */
    NOT_APPLICABLE
}
