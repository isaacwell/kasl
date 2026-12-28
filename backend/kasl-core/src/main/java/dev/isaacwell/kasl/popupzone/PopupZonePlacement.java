package dev.isaacwell.kasl.popupzone;

/**
 * 팝업존의 위치. 어느 위치를 쓰는지와 그 모양은 사이트 디자인이 정하고 설정({@code kasl.popup-zone.placements})에 적는다. 관리자는 공지마다 그 가운데 어느 위치에 낼지 고른다.
 */
public enum PopupZonePlacement {

    /** 상단. */
    TOP,

    /** 좌측(작은 화면에서는 본문 위나 아래로 내려온다). */
    LEFT,

    /** 우측. */
    RIGHT,

    /** 메인 본문 안. */
    CONTENT
}
