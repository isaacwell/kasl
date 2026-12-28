package dev.isaacwell.kasl.popupzone;

/**
 * 공지의 게시 상태. 저장하는 값이 아니라 게시 기간과 지금 시각으로 정해진다.
 */
public enum PopupZoneState {

    /** 게시 시작 전. */
    SCHEDULED,

    /** 게시 중. 방문자에게 보인다. */
    ACTIVE,

    /** 게시 기간이 끝났다. 자동으로 내려갔다. */
    ENDED
}
