package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 근무 시간 외 판정의 휴일 종류.
 */
@ModuleApi
public enum HolidayKind {

    /** 「관공서의 공휴일에 관한 규정」 제2조의 공휴일(KASL이 규칙으로 넣는다). */
    PUBLIC,

    /** 같은 규정 제3조의 대체공휴일(KASL이 규칙으로 넣는다). */
    SUBSTITUTE,

    /** 「공직선거법」 제34조의 선거일(제2조 제10호의2). 이미 정해진 날은 KASL이 넣고, 앞으로의 날은 최고관리자가 더한다. */
    ELECTION,

    /** 정부가 따로 정한 임시공휴일(제2조 제11호). 최고관리자가 더한다. */
    TEMPORARY,

    /** 기관 휴무일(창립기념일 등). 최고관리자가 더한다. */
    ORGANIZATION;

    /** 최고관리자가 화면에서 더할 수 있는 종류인지. */
    public boolean addableByAdmin() {
        return this == ELECTION || this == TEMPORARY || this == ORGANIZATION;
    }
}
