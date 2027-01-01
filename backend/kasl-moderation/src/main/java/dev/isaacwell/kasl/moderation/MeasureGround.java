package dev.isaacwell.kasl.moderation;

/**
 * 조치가 어디에서 시작되었는지. 출처만 구분한다: 불법촬영물등에 대한 조치인지는 {@link ReportMeasureContext#illegalFilming()}으로 확인한다(어느 출처의 조치든 불법촬영물등일 수
 * 있다).
 */
public enum MeasureGround {

    /** 방문자나 회원의 신고. */
    REPORT,

    /** 관리자가 대신 등록한 기관·단체나 개인의 삭제 요청. */
    REQUEST,

    /** 신고나 요청 없이 운영자가 직접 한 조치. */
    OPERATOR,

    /** 선거관리위원회 등 기관의 법적 요청과 저작권 게시중단. 근거는 {@link ReportMeasureContext#legalBasis()}에 있다. */
    LEGAL_REQUEST
}
