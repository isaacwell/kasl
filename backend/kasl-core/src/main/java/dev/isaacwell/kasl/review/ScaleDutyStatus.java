package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 규모에 따른 의무를 이행했는지: 손해배상책임 보장(개인정보 보호법 제39조의7)의 보험·공제 가입이나 준비금 적립, 정보보호 최고책임자의 지정·신고(정보통신망법 제45조의3). 운영 주체의 법적 성격 질문
 * 5·6의 답이 대상이면 "운영 주체의 법적 성격" 화면에서 기본값 없이 고른다.
 */
@ModuleApi
public enum ScaleDutyStatus {

    /** 했다(보험·공제 가입이나 준비금 적립, 또는 최고책임자의 지정·신고). */
    DONE,

    /** 아직 하지 않았다. */
    NOT_YET
}
