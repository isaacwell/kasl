package dev.isaacwell.kasl.access.internal;

/**
 * IP 규칙의 종류. 판정 순서는 {@link #BLOCK} → {@link #ALLOW_ONLY} → "국내만"({@link #ALLOW_EXCEPTION}은 이 규칙의 예외)이다.
 */
public enum IpRuleKind {

    /** 전용 허용. 적용 중인 규칙이 하나라도 있으면 관리자 영역은 그 안의 IP만 들어온다. 고정 IP 사무실용. */
    ALLOW_ONLY,

    /** 예외 허용. "관리자 접속은 국내 IP만" 규칙만 통과시킨다(해외 출장용). 만료일이 꼭 있다. 전용 허용이나 차단은 통과시키지 않는다. */
    ALLOW_EXCEPTION,

    /** 차단. 가장 먼저 본다. 넓은 허용 대역 안의 IP도 막는다. */
    BLOCK
}
