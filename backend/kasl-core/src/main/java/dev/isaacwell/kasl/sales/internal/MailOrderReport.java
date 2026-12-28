package dev.isaacwell.kasl.sales.internal;

/** 통신판매업 신고(전자상거래법 제12조 ①)의 상태. 관리자가 사업자 정보 화면에서 선택한다. */
public enum MailOrderReport {

    /** 신고했다. 신고번호와 신고를 받은 기관을 함께 적는다(같은 법 제13조 ① 3호). */
    REPORTED,

    /** 신고 면제 대상이다(통신판매업 신고 면제 기준에 대한 고시 제2조). */
    EXEMPT,

    /** 아직 신고하지 않았다. 저장은 되지만 공개 준비 단계와 점검 알림이 남는다. */
    NOT_YET
}
