package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 개인정보 이용·제공 내역 통지(개인정보 보호법 제20조의2)의 대상인지. 통지 화면에서 해마다 기본값 없이 고른다. 기준은 시행령 제15조의3 ①: 전년도 말 기준 직전 3개월 간 일일평균으로 100만 명
 * 이상의 개인정보를 처리하거나, 5만 명 이상의 민감정보·고유식별정보를 처리하는 개인정보처리자.
 */
@ModuleApi
public enum UsageNoticeTarget {

    /** 대상이다: 연 1회 이상 통지하고 통지 기록을 남긴다. */
    TARGET,

    /** 대상이 아니다. */
    NOT_TARGET
}
