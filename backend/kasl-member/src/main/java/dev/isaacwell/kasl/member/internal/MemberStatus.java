package dev.isaacwell.kasl.member.internal;

/**
 * 회원 계정의 상태. 탈퇴한 회원은 상태가 아니라 행이 없다.
 */
public enum MemberStatus {

    /**
     * 관리자의 승인을 기다린다(가입 방식 {@code approval}). 이메일은 가입할 때 인증 코드로 확인했다. {@code kasl.member.approval-retention}(기본 30일) 안에
     * 처리하지 않으면 파기한다. 백업에서 복원하면 이 기간을 새로 잰다.
     */
    APPROVAL_PENDING,

    /** 쓸 수 있는 계정. */
    ACTIVE,

    /** 관리자가 정지한 계정. 로그인할 수 없다. */
    SUSPENDED,

    /**
     * 관리자가 "만 14세 미만 확인됨"으로 표시해 법정대리인의 동의가 필요한 계정. 나이를 속이고 가입한 경우다. 정지처럼 쓸 수 없고, 비밀번호로 로그인하면 보호자 동의 화면만 쓸 수 있다(세션은 열지
     * 않는다). 보호자가 그 자리에서 본인인증으로 동의하면 {@link #ACTIVE}로 돌아오고 "아동 가입" 표시가 붙는다. 기한(기본이자 상한 5일)이 지나면 계정째 파기한다. 관리자는 기한 안에 표시를
     * 되돌릴 수 있다.
     */
    GUARDIAN_REQUIRED
}
