package dev.isaacwell.kasl.review;

/**
 * 사이트 공개 준비 단계 하나의 지금 상태. 저장하지 않고 조회할 때마다 실제 값에서 센다.
 */
public enum LaunchStepState {

    /** 끝냈다. */
    DONE,

    /** 할 일이다. */
    OPEN,

    /** 할 일은 했고 때를 기다린다(시행 예정인 처리방침, 첫 백업). 완료로 세지 않는다. */
    WAITING,

    /** 판정하다 오류가 났다. 완료로 세지 않는다(오류 때문에 법정 단계가 완료로 보이지 않게). */
    UNKNOWN
}
