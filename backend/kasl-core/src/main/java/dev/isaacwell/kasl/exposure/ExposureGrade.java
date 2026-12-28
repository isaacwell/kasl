package dev.isaacwell.kasl.exposure;

/**
 * 찾은 값의 등급.
 */
public enum ExposureGrade {

    /** 확실: 형식 검증에 더해 문맥어·표준 표기·발급사 앞자리 등이 맞거나, 명단으로 되풀이된다. */
    CERTAIN,

    /** 의심: 형식은 맞지만 그 밖의 근거가 없다. */
    SUSPECT
}
