package dev.isaacwell.kasl.board;

import dev.isaacwell.kasl.board.internal.BoardPublicController;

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

    /**
     * 게시판 하나의 공개 글 목록을 내주는 공개 API의 주소({@code /api/public/board-posts?board=<slug>}). 첫 화면처럼 최근 글을 보이는 화면의
     * {@code PublicPageProvider}가 초기 데이터의 주소를 만들 때 사용한다. 값은 {@link BoardPosts#findPublished}에서 얻는다:
     * {@code request.apiUrl(BoardFeature.postsApiPath("notice"), "page", "1", "size", "5")}. 화면은 {@code boardPostsUrl}로
     * 같은 주소를 만든다.
     *
     * @param slug
     *            설정({@code kasl.board.boards})에 적은 게시판의 주소 이름
     */
    public static String postsApiPath(String slug) {
        if (!slug.matches(SLUG_PATTERN)) {
            throw new IllegalArgumentException("게시판의 주소 이름이 아닙니다: " + slug);
        }
        return BoardPublicController.POSTS + "?" + BoardPublicController.BOARD_PARAMETER + "=" + slug;
    }
}
