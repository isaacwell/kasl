package dev.isaacwell.kasl.review.internal;

/**
 * 교육 방법. 여러 개를 고를 수 있다.
 */
public enum PrivacyTrainingMethod {

    /** 개인정보보호위원회 개인정보배움터의 온라인 강의. 기본값. */
    ONLINE,

    /** 자료 회람. */
    HANDOUT,

    /** 모여서 하는 교육. */
    IN_PERSON,

    /** 외부 교육. */
    EXTERNAL
}
