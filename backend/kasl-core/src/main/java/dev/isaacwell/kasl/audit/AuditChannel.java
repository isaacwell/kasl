package dev.isaacwell.kasl.audit;

/**
 * 작업이 들어온 경로. DB의 {@code channel} 열에 이름 그대로 들어간다.
 */
public enum AuditChannel {

    /** 사람이 화면에서 한 작업. */
    UI,

    /** AI 도우미가 사람 대신 부른 작업. */
    AI_ASSISTANT,

    /** 예약 작업과 서버 명령. */
    SYSTEM
}
