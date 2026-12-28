package dev.isaacwell.kasl.accessibility.internal;

/**
 * 인증마크의 지금 상태. 한국 날짜로 정한다.
 */
public enum AccessibilityMarkStatus {

    /** 인증일 전이다. 공개 화면에 아직 보이지 않는다. */
    NOT_STARTED,

    /** 유효기간 안이다. 공개 화면에 보인다. */
    SHOWN,

    /** 유효기간 안이고 만료가 {@link AccessibilityMarks#ALERT_DAYS_BEFORE}일 안으로 다가왔다. 공개 화면에 보이고 관리자에게 갱신을 알린다. */
    EXPIRING,

    /** 만료일이 지났다. 공개 화면에서 빠졌고, 마크 그림 파일도 공개에서 내린다({@link AccessibilityMarks#unpublishExpired()}). */
    EXPIRED
}
