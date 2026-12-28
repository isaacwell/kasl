package dev.isaacwell.kasl.auth;

/**
 * 링크에 담는 토큰의 종류 ({@code kasl.admin_token.kind}).
 */
public enum AdminTokenKind {

    /** 초대 링크: 새 계정의 첫 패스키 등록. */
    INVITE,

    /** 재설정 링크: 기존 패스키를 모두 무효로 한 뒤의 패스키 등록. */
    RESET,

    /** 기기 추가 링크. */
    ADD_DEVICE,

    /** 이메일 확인 링크. */
    EMAIL_VERIFY,

    /** 복구 코드 확인 링크. */
    RECOVERY_CONFIRM
}
