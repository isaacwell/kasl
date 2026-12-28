package dev.isaacwell.kasl.web;

/**
 * 페이지의 종류. 구조화된 데이터(JSON-LD)와 {@code og:type}을 정한다.
 */
public enum PageKind {

    /** 목록, 소개 같은 보통 페이지. 경로({@code BreadcrumbList})만 싣는다. */
    WEB_PAGE,

    /** 게시물형의 글. {@code Article}을 싣는다. */
    ARTICLE
}
