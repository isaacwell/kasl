package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 내부 관리계획 이행 점검의 항목 하나에 대한 답. 기본값이 없다.
 */
@ModuleApi
public enum PlanItemStatus {

    /** 지키고 있음. 메모는 선택이다. */
    COMPLIANT,

    /** 미흡. 모자란 점, 다음 조치, 기한(점검일부터 1년 안)이 필수다. */
    INSUFFICIENT,

    /** 해당 없음. 16호(위탁하는 경우)와 18호(그 밖에)에만 있고 사유가 필수다. */
    NOT_APPLICABLE
}
