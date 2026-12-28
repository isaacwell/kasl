package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 초안의 항목이 지금의 템플릿(지금의 사실과 도우미의 답으로 만든 본문)과 어떤 사이인지.
 */
@ModuleApi
public enum PolicySectionState {

    /** 초안과 템플릿에 모두 있다. 다시 만들 수 있다. */
    PRESENT,

    /** 템플릿에는 있는데 초안에 없다: 사이트 설정이 바뀌어 새로 생겼거나, 관리자가 지웠거나 제목을 바꿨다. 템플릿 차례의 자리에 넣을 수 있다. */
    MISSING,

    /** 도우미가 만든 항목인데 지금의 템플릿에는 없다: 설정이 바뀌어 필요하지 않게 되었을 수 있다. 저절로 지우지 않는다. */
    RETIRED,

    /** 도우미가 만들지 않은 항목(직접 더했거나 제목을 바꾼 것). */
    OWN
}
