package dev.isaacwell.kasl.moderation;

/**
 * 조치의 상태.
 */
public enum MeasureState {

    /** 임시조치 중. 끝나는 시각이 있다. */
    TEMPORARY_BLOCK,

    /** 기한 없이 차단 중(판단 대기, 심의 중, 요청에 따른 차단). */
    BLOCK,

    /** 삭제했다. 되돌릴 수 없다. */
    REMOVED,

    /** 해제했다. 다른 조치가 남아 있으면 게시물은 계속 표시되지 않는다. */
    RELEASED
}
