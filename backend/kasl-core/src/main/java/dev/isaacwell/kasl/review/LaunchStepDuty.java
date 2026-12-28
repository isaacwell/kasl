package dev.isaacwell.kasl.review;

/**
 * 사이트 공개 준비 단계의 구분. 화면에 글 배지로 보인다.
 */
public enum LaunchStepDuty {

    /** 법이 정한 일. 미룰 수 없고, 조문 근거({@link LaunchStep#basisKey()})가 꼭 있다. */
    REQUIRED,

    /**
     * 법이 정한 일이지만 법이 생략을 허용하거나 대상이 없는 곳이 있다(예: 내부 관리계획, 안전성 확보조치 기준 제4조 ① 단서). 사이트가 단서에 해당하는지 판정하지 않으므로 미룰 수 있다. 조문 근거가
     * 꼭 있다.
     */
    REQUIRED_UNLESS_EXEMPT,

    /** 법 근거는 없지만 공개 전에 해 두기를 권하는 일. 미룰 수 있다. */
    RECOMMENDED;

    /** 조문 근거가 꼭 있어야 하는지(법정 의무). */
    public boolean statutory() {
        return this != RECOMMENDED;
    }

    /** [나중에 하기]로 미룰 수 있는지. 미룰 수 없는 것은 법정(생략 단서 없음)뿐이다. */
    public boolean deferrable() {
        return this != REQUIRED;
    }
}
