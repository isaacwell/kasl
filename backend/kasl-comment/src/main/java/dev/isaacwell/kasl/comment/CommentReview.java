package dev.isaacwell.kasl.comment;

/**
 * 댓글의 검토 방식. 회원과 비회원에 따로 고른다(기본: 회원은 바로 공개, 비회원은 승인 뒤).
 */
public enum CommentReview {

    /** 바로 공개한다. 도배 방지 검사에 걸리면 승인 대기로 보낸다. */
    IMMEDIATE,

    /** 관리자가 승인한 뒤 공개한다. */
    APPROVAL
}
