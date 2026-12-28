package dev.isaacwell.kasl.security;

/**
 * 메뉴 권한의 동작. 역할은 메뉴마다 이 동작들을 켜고 끈다.
 */
public enum PermissionAction {

    /** 목록과 상세 보기. */
    VIEW,

    /** 새로 만들기. */
    CREATE,

    /** 고치기(공개 상태 변경 포함). */
    UPDATE,

    /** 휴지통으로 보내기와 복구. */
    DELETE,

    /** 내려받기. */
    EXPORT
}
