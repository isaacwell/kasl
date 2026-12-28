package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 감사 기록의 확인 이력 한 줄의 종류.
 */
@ModuleApi
public enum AuditCheckKind {

    /** 확인 결과: 판단, 확인한 내용, 후속 조치. */
    RESULT,

    /** 사유 확인(소명) 요청: 당사자 관리자에게 보낸 요청. */
    REQUEST,

    /** 소명: 요청받은 관리자가 적은 답. */
    EXPLANATION
}
