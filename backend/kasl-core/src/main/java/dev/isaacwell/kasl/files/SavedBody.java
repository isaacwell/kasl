package dev.isaacwell.kasl.files;

/**
 * 저장할 본문. 기능은 이 값을 엔티티의 본문 열과 {@code html_sanitizer_version} 열에 적는다.
 *
 * @param html
 *            정화된 저장본
 * @param sanitizerVersion
 *            정화 규칙 버전
 */
public record SavedBody(String html, int sanitizerVersion) {

    /**
     * 읽을 것이 없는 본문인지: 글자도 이미지도 동영상도 없다. 빈 문단이나 구분선만 있어도 빈 본문이다.
     */
    public boolean isEmpty() {
        return !html.contains("<img ") && !html.contains("<div data-kasl-video=") && html.replaceAll("<[^>]*>", "")
                .replace("&nbsp;", " ")
                .replace('\u00a0', ' ')
                .isBlank();
    }
}
