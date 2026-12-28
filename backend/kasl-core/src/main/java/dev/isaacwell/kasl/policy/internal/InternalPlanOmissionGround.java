package dev.isaacwell.kasl.policy.internal;

/**
 * 내부 관리계획을 생략하는 사이트가 고른 자기 구분. 안전성 확보조치 기준 제4조 ① 단서의 "소상공인ㆍ개인ㆍ단체"다. 사이트가 단서에 해당하는지 KASL이 판정하지 않고, 최고관리자가 고른 것을 기록한다(법의
 * 빈틈은 고객이 고른다).
 */
public enum InternalPlanOmissionGround {

    /** 소상공인. */
    SMALL_BUSINESS,

    /** 개인. */
    INDIVIDUAL,

    /** 단체. */
    ORGANIZATION
}
