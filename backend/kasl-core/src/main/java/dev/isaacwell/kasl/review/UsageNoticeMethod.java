package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 개인정보 이용·제공 내역을 알린 방법 (시행령 제15조의3 ④).
 */
@ModuleApi
public enum UsageNoticeMethod {

    /** 서면. */
    WRITTEN,

    /** 전자우편. 회원 메일 경로로 보낸 통지도 이것이다. */
    EMAIL,

    /** 전화. */
    PHONE,

    /** 문자전송. */
    SMS,

    /** 서비스를 제공하는 과정의 알림창(이용·제공 내역을 확인할 수 있는 정보시스템에 접속하는 방법을 알릴 때만, 제4항 제2호). */
    POPUP,

    /** 그 밖에 정보주체가 통지 내용을 쉽게 확인할 수 있는 방법(제4항 제1호의 "등"). 내용 요약에 방법을 적는다. */
    OTHER
}
