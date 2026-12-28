package dev.isaacwell.kasl.exposure.internal;

import dev.isaacwell.kasl.exposure.ExposureFeature;

/**
 * 숨긴 글·댓글을 처리 기한으로 거르는 값. 휴지통에 있는 대상은 어느 쪽에도 들지 않는다.
 */
public enum ExposureHideDeadline {

    /** 기한이 {@value ExposureFeature#HIDE_DEADLINE_ALERT_DAYS}일 안으로 다가왔다. */
    SOON,

    /** 기한이 지났다. */
    OVERDUE
}
