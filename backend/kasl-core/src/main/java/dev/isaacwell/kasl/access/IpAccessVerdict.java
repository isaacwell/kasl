package dev.isaacwell.kasl.access;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * IP 접근 제어의 판정 결과.
 */
@ModuleApi
public enum IpAccessVerdict {

    /** 통과. */
    ALLOWED,

    /** 차단 규칙에 걸렸다. */
    BLOCKED,

    /** 전용 허용 목록이 있는데 그 안에 없다(관리자 영역). */
    NOT_ALLOW_LISTED,

    /** "관리자 접속은 국내 IP만"인데 국내 IP도 아니고 예외 허용 목록에도 없다(관리자 영역). */
    NOT_DOMESTIC
}
