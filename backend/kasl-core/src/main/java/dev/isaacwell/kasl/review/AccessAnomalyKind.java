package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 접속기록 점검의 이상 징후 종류.
 */
@ModuleApi
public enum AccessAnomalyKind {

    /** 근무 시간 외 로그인: 근무 시간 밖, 주말, 공휴일과 사이트의 휴무일(한국 시간)의 로그인 성공. 건수는 로그인 수다. */
    OFF_HOURS_LOGIN,

    /** 근무 시간 외 개인정보 열람·내려받기: 같은 기준의 시각에 관리자가 개인정보를 열람하거나 내려받았다. 건수는 기록 수다. */
    OFF_HOURS_PERSONAL_DATA,

    /** 반복 실패: 같은 IP에서 하루(한국 시간)에 인증 실패가 기준 횟수 이상. 건수는 (IP, 날짜) 묶음의 수다. */
    REPEATED_FAILURE,

    /** 대량 조회: 한 관리자가 하루(한국 시간)에 열람·내려받은 정보주체 수가 기준 이상. 건수는 (관리자, 날짜) 묶음의 수다. */
    BULK_VIEW,

    /** 새 IP: 다른 IP로 로그인한 적 있는 계정이 처음 보는 IP에서 로그인했다. 건수는 (계정, IP)의 수다. */
    NEW_IP,

    /** 해외 IP: 국내 IP 목록에 없는 공인 주소에서의 로그인이나 인증 실패. 건수는 IP의 수다. 목록이 없으면 판정하지 않는다. */
    FOREIGN_IP,

    /** 개인정보 내려받기. 건수는 내려받기 수다. */
    PERSONAL_DATA_EXPORT,

    /** 패스키 이상: 서명 횟수가 되감겼다(복제 의심). 건수는 기록 수다. */
    PASSKEY_ANOMALY
}
