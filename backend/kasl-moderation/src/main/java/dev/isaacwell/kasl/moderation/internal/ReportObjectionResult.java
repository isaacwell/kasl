package dev.isaacwell.kasl.moderation.internal;

/**
 * 게시자의 의견을 검토한 결과.
 */
public enum ReportObjectionResult {

    /** 조치를 유지한다. 이미 삭제한 글에는 이 결과만 있다(복구할 수 없다). */
    KEPT,

    /** 조치를 해제했다. */
    RELEASED,

    /** 삭제했다. */
    REMOVED
}
