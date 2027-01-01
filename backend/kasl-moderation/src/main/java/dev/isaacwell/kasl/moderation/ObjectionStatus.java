package dev.isaacwell.kasl.moderation;

/**
 * 조치에 대한 게시자의 의견 제출 상태.
 */
public enum ObjectionStatus {

    /** 의견을 제출할 수 있다. */
    AVAILABLE,

    /** 의견을 제출했고 운영자의 회신을 기다린다. */
    RECEIVED,

    /** 운영자가 회신했다. */
    ANSWERED
}
