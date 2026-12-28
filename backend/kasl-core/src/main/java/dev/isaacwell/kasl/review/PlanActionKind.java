package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 이행 점검의 미흡 항목에 덧붙이는 조치 기록의 종류. 기록은 고치거나 지우지 않는다.
 */
@ModuleApi
public enum PlanActionKind {
    /** 조치 완료: 완료일, 한 일, 조치한 사람이나 부서, 증빙이 있는 곳. */
    DONE,
    /** 기한 변경: 새 기한과 사유. */
    DUE_CHANGED,
    /** 완료 취소: 사유. 상태가 조치 중이나 기한 지남으로 돌아간다. */
    REOPENED
}
