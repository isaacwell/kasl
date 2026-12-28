package dev.isaacwell.kasl.sales.internal;

/** 사업자 정보를 얼마나 채웠는지. 공개 준비 단계, 점검 알림, 관리자 화면의 상태 줄이 같은 판정을 쓴다. */
public enum BusinessInfoState {

    /** 표시해야 하는데 비어 있는 칸이 있다. */
    MISSING,

    /** 다른 칸은 채웠고 통신판매업 신고만 아직 하지 않았다. */
    NOT_REPORTED,

    /** 모두 채웠다. */
    COMPLETE
}
