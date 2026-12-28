package dev.isaacwell.kasl.board;

/**
 * 기본 게시판이 코어에 등록하는 이름들. 사이트 코드가 게시글에 닿을 때(권한 문자열, 파일 소유자, 휴지통 주소) 같은 값을 쓴다.
 */
public final class BoardFeature {

    /** 게시글의 종류 이름: 콘텐츠 종류, 파일 소유자 종류({@code Owner.of(POST_TYPE, id)}), 감사 기록의 대상 종류, 휴지통 주소. */
    public static final String POST_TYPE = "board-post";

    /** 게시판(설명과 분류)의 감사 기록 대상 종류. */
    public static final String BOARD_TYPE = "board";

    /** 글을 다루는 관리자 메뉴의 키(모든 게시판 공통). */
    public static final String MENU = "board";

    /** 게시판의 설명과 분류를 다루는 관리자 메뉴의 키. */
    public static final String SETTINGS_MENU = "board-settings";

    /** 첨부 문서가 연결되는 자리. */
    public static final String ATTACHMENT_ROLE = "attachment";

    /** 게시판 주소 이름의 모양. 공개 화면의 주소({@code /boards/<slug>})에 들어간다. */
    public static final String SLUG_PATTERN = "^[a-z][a-z0-9-]{0,49}$";

    /** 옛 주소 리다이렉트 규칙에 남기는 출처 이름. */
    public static final String REDIRECT_SOURCE = "board";

    private BoardFeature() {
    }
}
