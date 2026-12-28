package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 이용약관이 누구에게 적용되는 문서인지. 초안의 구성, 시행 전 확인의 항목, 관리 화면과 공개 화면의 문구가 이것을 따른다.
 */
@ModuleApi
public enum TermsAudience {

    /** 회원. 비회원이 게시물을 올리는 곳이 없다. */
    MEMBERS,

    /** 가입하지 않고 게시물(댓글)을 올리는 방문자. 회원 모듈이 없어 약관에 동의하는 사람도 다시 동의를 받을 사람도 없다. */
    GUESTS,

    /** 물건이나 유료 서비스를 사는 사람만. 회원 모듈도 게시물을 올리는 곳도 없는 판매 사이트다. 다른 값의 사이트도 팔면 그 약관에 구매자의 조항이 함께 있다. */
    BUYERS,

    /** 회원과, 가입하지 않고 댓글을 쓰는 방문자. */
    BOTH;

    /** 약관에 동의하는 회원이 있는 사이트인지. */
    public boolean members() {
        return this == MEMBERS || this == BOTH;
    }
}
