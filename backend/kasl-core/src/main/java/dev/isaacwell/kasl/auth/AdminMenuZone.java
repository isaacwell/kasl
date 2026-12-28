package dev.isaacwell.kasl.auth;

/**
 * 관리자 메뉴의 구역. 사이트 기능의 메뉴는 코어 메뉴 사이에 끼울 수 없다: 관리자 화면의 업무 묶음 안에서 언제나 코어 메뉴 뒤에 오고, 역할 편집 화면의 권한 표도 같은 묶음 안에서 코어 메뉴 뒤에 둔다.
 */
public enum AdminMenuZone {

    /** 코어와 선택 모듈의 메뉴. */
    CORE,

    /** 사이트 기능의 메뉴. */
    SITE
}
