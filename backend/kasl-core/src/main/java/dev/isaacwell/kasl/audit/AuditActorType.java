package dev.isaacwell.kasl.audit;

/**
 * 감사 기록의 행위자 종류. DB의 {@code actor_type} 열에 이름 그대로 들어간다.
 */
public enum AuditActorType {

    /** 관리자 계정. */
    ADMIN,

    /** 회원 계정(회원 모듈). */
    MEMBER,

    /** 사람이 아닌 실행: 예약 작업, 서버 명령, 시작할 때 도는 코드. */
    SYSTEM
}
