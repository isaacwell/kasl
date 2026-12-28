package dev.isaacwell.kasl.web;

/**
 * 첫 HTML 본문의 링크 하나, 또는 경로(빵부스러기)의 한 단계.
 *
 * @param href
 *            사이트 안의 주소(언어 접두어 제외, 예: {@code /notices/12}). 코어가 언어 접두어를 붙인다
 * @param text
 *            보이는 글
 */
public record PageLink(String href, String text) {

    /**
     * 사이트 안의 주소만 받는다. 다른 사이트나 스크립트 주소가 첫 HTML에 실리지 않게 한다.
     */
    public PageLink {
        if (!href.startsWith("/") || href.startsWith("//") || href.contains("\\")) {
            throw new IllegalArgumentException("링크는 /로 시작하는 사이트 안의 주소여야 합니다: " + href);
        }
    }
}
