package dev.isaacwell.kasl.audit;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 확인 결과에 따른 후속 조치. 내부 관리계획 견본의 제8호 "보고, 사유 확인(소명), 후속 조치"의 후속 조치다. 여럿을 고를 수 있고, {@link #NONE}은 혼자만 고른다.
 */
@ModuleApi
public enum AuditCheckFollowUp {

    /** 없음. */
    NONE,

    /** 교육. */
    TRAINING,

    /** 권한 회수. */
    REVOKE_PERMISSION,

    /** 계정 중지. */
    SUSPEND_ACCOUNT,

    /** 신고(수사기관, 개인정보 보호위원회 등). */
    REPORT,

    /** 기타: 내용을 따로 적는다. */
    OTHER
}
