package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 이행 점검 미흡 항목의 조치 상태. 저장하지 않고 조치 기록, 오늘 날짜, 더 최근 점검이 있는지로 계산한다.
 */
@ModuleApi
public enum PlanFollowUpState {
    /** 조치 완료: 완료·완료 취소 기록 가운데 마지막이 완료다. */
    DONE,
    /** 조치 중: 가장 최근 점검의 항목이고 지금 기한이 오늘이거나 그 뒤다. */
    IN_PROGRESS,
    /** 기한 지남: 가장 최근 점검의 항목이고 지금 기한이 오늘보다 앞이다. */
    OVERDUE,
    /** 다음 점검에서 다시 판단함: 완료가 아닌데 더 최근 점검이 있다. 알림에서 빠진다. */
    CARRIED
}
