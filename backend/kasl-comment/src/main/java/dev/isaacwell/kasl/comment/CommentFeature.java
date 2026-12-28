package dev.isaacwell.kasl.comment;

/**
 * 댓글 모듈의 이름들.
 */
public final class CommentFeature {

    /** 관리자 메뉴 "댓글"(승인 대기 큐, 모든 댓글, 글별 댓글). 콘텐츠 구역. */
    public static final String MENU = "comments";

    /** 관리자 메뉴 "댓글 설정"(댓글을 쓸 수 있는 사람·검토 방식, 금지어, 막은 방문자). */
    public static final String SETTINGS_MENU = "comment-settings";

    /** 신고 기능에 등록하는 콘텐츠 종류이자 감사 기록의 대상 종류. */
    public static final String TYPE = "comment";

    /** 공개 API의 바탕 주소. */
    public static final String PUBLIC_API = "/api/public/comments";

    /** 회원 API의 바탕 주소(회원 모듈이 있을 때). */
    public static final String MEMBER_API = "/api/member/comments";

    /** 관리자 API의 바탕 주소. */
    public static final String ADMIN_API = "/api/admin/comments";

    /** 원 댓글 한 쪽의 수. */
    public static final int PAGE_SIZE = 20;

    /** 원 댓글 하나가 받을 수 있는 답글의 수. 넘으면 답글을 쓸 수 없다(409). */
    public static final int REPLY_LIMIT = 100;

    /** 금지어의 최대 수. */
    public static final int BANNED_WORD_LIMIT = 500;

    /** 관리자 일괄 처리 한 번의 최대 건수. */
    public static final int BULK_LIMIT = 100;

    private CommentFeature() {
    }
}
