package dev.isaacwell.kasl.member.internal;

/**
 * 바뀐 이용약관에 다시 동의한 것의 취소를 요청한 사람. 미성년자가 법정대리인의 동의 없이 한 법률행위는 본인도 법정대리인도 취소할 수 있다(민법 제5조, 제140조).
 */
public enum MemberTermsCancelRequester {

    /** 회원 본인. */
    MEMBER,

    /** 회원의 법정대리인(보호자). */
    GUARDIAN
}
