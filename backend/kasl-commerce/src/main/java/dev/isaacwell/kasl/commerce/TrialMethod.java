package dev.isaacwell.kasl.commerce;

/**
 * 제공을 시작하면 청약철회가 제한되는 디지털 콘텐츠를 미리 사용해 보는 방법(전자상거래법 시행령 제21조의2). 값이 추가될 수 있다.
 */
public enum TrialMethod {

    /** 일부를 미리 보거나 들을 수 있다(제1호). */
    PARTIAL_USE,

    /** 정해진 기간 사용해 볼 수 있다(제2호). */
    LIMITED_PERIOD,

    /** 기능이 제한된 체험용 콘텐츠를 제공한다(제3호). */
    TRIAL_VERSION,

    /** 앞의 방법으로 제공하기 곤란해 콘텐츠의 정보를 제공한다(제4호). */
    INFORMATION
}
