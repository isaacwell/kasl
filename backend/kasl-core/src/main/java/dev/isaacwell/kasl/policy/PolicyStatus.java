package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 버전의 상태. {@code DRAFT → SCHEDULED → CURRENT → ARCHIVED}로만 나아간다(시행 예정은 취소하면 초안으로 돌아간다).
 */
@ModuleApi
public enum PolicyStatus {

    /** 초안. 고치고 지울 수 있다. */
    DRAFT,

    /** 시행 예정(예고 중). 시행일이 되면 예약 작업이 시행한다. 고칠 수 없다. */
    SCHEDULED,

    /** 시행 중. 종류마다 하나다. 고칠 수 없다. */
    CURRENT,

    /** 이전 버전. 적용 기간과 함께 남는다. */
    ARCHIVED
}
