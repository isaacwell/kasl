package dev.isaacwell.kasl.forms;

/**
 * 국외 이전 근거를 계약({@link TransferBasis#CONTRACT})으로 둘 수 있는 폼의 분류. 이 밖의 폼(의견, 제보, 일반 문의, 이용 관계가 없는 사람의 민원)은 동의로 둔다.
 */
public enum ContractCategory {

    /** 단체와 이용 관계가 있는 사람(회원, 수강생, 시설 이용자)의 민원. */
    USER_COMPLAINT,

    /** 행사·수강 신청. */
    APPLICATION,

    /** 예약·대관. */
    RESERVATION,

    /** 뉴스레터 구독. */
    NEWSLETTER,

    /** 상담·견적. */
    CONSULTATION
}
