package dev.isaacwell.kasl.comment;

/**
 * 댓글을 쓸 수 있는 사람. 기능마다(게시판은 게시판마다) 고른다. 회원 모듈이 없는 사이트는 {@link #OFF}와 {@link #GUESTS}만 쓸 수 있다.
 */
public enum CommentAudience {

    /** 받지 않는다(목록도 없다). */
    OFF,

    /** 로그인한 회원만. */
    MEMBERS,

    /** 비회원만(닉네임·비밀번호). */
    GUESTS,

    /** 회원과 비회원. */
    BOTH;

    /** 회원 댓글을 받는지. */
    public boolean members() {
        return this == MEMBERS || this == BOTH;
    }

    /** 비회원 댓글을 받는지. */
    public boolean guests() {
        return this == GUESTS || this == BOTH;
    }
}
