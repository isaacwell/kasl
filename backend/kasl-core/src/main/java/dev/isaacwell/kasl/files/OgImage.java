package dev.isaacwell.kasl.files;

/**
 * 글의 공유 이미지({@code og:image})로 낼 이미지. {@link StoredFiles#ogImage(Owner)}가 돌려준다.
 *
 * @param url
 *            주소(media 도메인 포함)
 * @param width
 *            가로(px)
 * @param height
 *            세로(px)
 * @param cropped
 *            기준점 중심으로 자른 {@code og} 사본(1200×630 비율)인지. 아직 만들어지지 않아 폭이 1200에 가장 가까운 보관본이나 사본을 대신 냈으면 {@code false}
 * @param alt
 *            대체 텍스트({@code og:image:alt}). 없거나 장식용이면 빈 글자다
 */
public record OgImage(String url, int width, int height, boolean cropped, String alt) {

    /** 대체 텍스트가 없는 이미지. */
    public OgImage(String url, int width, int height, boolean cropped) {
        this(url, width, height, cropped, "");
    }
}
