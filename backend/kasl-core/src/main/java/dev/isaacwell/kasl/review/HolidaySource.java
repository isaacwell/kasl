package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 휴일을 넣은 곳.
 */
@ModuleApi
public enum HolidaySource {

    /** KASL이 「관공서의 공휴일에 관한 규정」의 규칙으로 계산해 자동으로 넣었다. 화면에서 지울 수 없다. */
    KASL,

    /** 최고관리자가 화면에서 더했다. */
    ADMIN
}
