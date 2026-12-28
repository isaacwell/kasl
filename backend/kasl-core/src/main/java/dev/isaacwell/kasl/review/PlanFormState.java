package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 이행 점검을 할 수 있는지. 이행 점검은 시행 중인 내부 관리계획이 지켜지는지를 보는 일이라 계획이 없으면 할 것이 없다.
 */
@ModuleApi
public enum PlanFormState {

    /** 시행 중인 내부 관리계획이 있다. */
    READY,

    /** 시행 중인 계획이 없고, 안전성 확보조치 기준 제4조 ① 단서로 생략한다고 기록했다. */
    OMITTED,

    /** 시행 중인 계획도 생략 기록도 없다. */
    NO_PLAN
}
