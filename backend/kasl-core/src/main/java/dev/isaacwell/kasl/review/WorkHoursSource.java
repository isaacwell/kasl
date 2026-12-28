package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 기관 근무 시간 기준을 넣은 곳.
 */
@ModuleApi
public enum WorkHoursSource {

    /** 처음 값. 앱이 처음 뜰 때 설정 파일({@code kasl.review.anomaly.*})의 값으로 넣었다. */
    CONFIG,

    /** 최고관리자가 화면에서 더했다. */
    ADMIN
}
