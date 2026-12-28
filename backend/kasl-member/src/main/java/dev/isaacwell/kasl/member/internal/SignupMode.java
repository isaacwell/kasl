package dev.isaacwell.kasl.member.internal;

/**
 * 가입 방식 ({@code kasl.member.signup-mode}).
 */
public enum SignupMode {

    /** 이메일 확인 뒤 바로 활성. */
    OPEN,

    /** 이메일 확인 → 관리자 승인 대기 → 활성. */
    APPROVAL,

    /** 관리자가 보낸 초대 메일로만 가입. */
    INVITE,

    /** 가입을 받지 않는다. 기존 회원만 로그인한다. */
    CLOSED
}
