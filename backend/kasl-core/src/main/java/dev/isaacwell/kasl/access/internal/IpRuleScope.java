package dev.isaacwell.kasl.access.internal;

/**
 * 차단 규칙의 적용 범위. 허용 규칙은 관리자 영역에만 뜻이 있어 항상 {@link #ADMIN}이다.
 */
public enum IpRuleScope {

    /** 관리자 영역(관리자 화면 주소와 {@code /api/admin/**})만. 막힌 요청은 404다. */
    ADMIN,

    /** 사이트 전체(공개 화면과 공개 API 포함). 막힌 요청은 403 안내다. 글 도배 IP처럼 공개 화면에서 막을 때 쓴다. */
    SITE
}
