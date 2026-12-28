package dev.isaacwell.kasl.review.internal;

/**
 * 이행 점검 묶음 하나의 답.
 */
public enum PlanGroupAnswer {

    /** 확인할 것이 모두 사실이다. */
    ALL_TRUE,

    /** 사실이 아니거나 확인하지 못한 것이 있다. */
    SOME_NOT
}
