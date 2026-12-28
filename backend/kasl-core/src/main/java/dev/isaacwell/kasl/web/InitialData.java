package dev.isaacwell.kasl.web;

/**
 * 초기 데이터 한 건: 어느 공개 API 주소의 응답인지와 그 내용.
 *
 * @param url
 *            공개 API 주소. {@link PublicPageRequest#apiUrl}로 만든다
 * @param data
 *            그 API가 돌려주는 것과 <b>같은 응답 객체</b>. 관리자용 값이나 비공개 글을 넣지 않는다(첫 HTML은 모든 방문자에게 같다)
 */
public record InitialData(String url, Object data) {

    /**
     * 공개 API의 응답만 싣는다.
     */
    public InitialData {
        if (!url.startsWith("/api/public/")) {
            throw new IllegalArgumentException("초기 데이터는 공개 API(/api/public/**)의 응답만 넣을 수 있습니다: " + url);
        }
    }
}
