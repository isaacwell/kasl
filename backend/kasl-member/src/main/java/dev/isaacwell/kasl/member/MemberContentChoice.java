package dev.isaacwell.kasl.member;

/**
 * 탈퇴할 때 그 회원의 게시물을 어떻게 할지. 탈퇴 화면에서 반드시 하나를 고른다(기본 선택 없음).
 */
public enum MemberContentChoice {

    /** 게시물을 남긴다. 작성자만 "탈퇴한 회원"으로 보인다. */
    KEEP,

    /** 게시물을 지운다. 바로 공개 API에서 빠지고 야간 작업이 내용을 바꾸고 파일을 지운다. */
    DELETE
}
