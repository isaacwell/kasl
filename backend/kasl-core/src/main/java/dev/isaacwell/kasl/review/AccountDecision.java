package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 정기 권한 점검에서 계정마다 내리는 결정.
 */
@ModuleApi
public enum AccountDecision {

    /** 그대로 둔다. */
    KEEP,

    /** 역할을 바꾼다. 그 계정의 세션이 모두 끝난다. */
    CHANGE_ROLE,

    /** 계정을 중지한다. */
    SUSPEND
}
