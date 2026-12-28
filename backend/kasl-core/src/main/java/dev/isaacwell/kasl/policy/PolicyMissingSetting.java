package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 초안을 만들기 전에 다른 관리 화면에서 채워야 하는 값. 초안 작성 도우미가 묻지 않는 작성할 자리({@code [작성 필요: …]}) 가운데 관리 화면에서 채울 수 있는 것이다. 어느 화면의 어느 자리인지와
 * 이름은 화면이 이 이름으로 정한다.
 */
@ModuleApi
public enum PolicyMissingSetting {

    /** 개인정보처리자의 이름(사이트 설정). */
    PROCESSOR_NAME,

    /** 사이트 이름(사이트 설정의 기본 정보, 이용약관만). */
    SITE_NAME,

    /** 구매자의 문의를 받는 연락처(사업자 정보, 물건이나 유료 서비스를 파는 사이트의 이용약관만). */
    BUSINESS_INFO,

    /** 개인정보 보호책임자의 성명이나 담당부서의 이름, 그리고 연락처(사이트 설정). */
    OFFICER,

    /** 개인정보 보호책임자나 담당부서의 전화번호 또는 이메일(사이트 설정). */
    OFFICER_CONTACT,

    /** 개인정보 보호책임자의 성명(사이트 설정). */
    OFFICER_NAME,

    /** 열람 요구에 답변할 때 넣는 안내 문구를 표시하는 방법(사이트 설정). */
    ACCESS_NOTICE,

    /** 제공받는 자의 보유·이용 기간(제공받는 자 목록). */
    RECIPIENT_RETENTION,

    /** 추가적인 제공의 고려 사항마다의 판단 기준(제공받는 자 목록). */
    RECIPIENT_FACTORS,

    /** 구매자의 정보를 넘겨받는 결제대행 업체(제공받는 자 목록, 물건이나 유료 서비스를 파는 사이트만). */
    PAYMENT_RECIPIENT
}
