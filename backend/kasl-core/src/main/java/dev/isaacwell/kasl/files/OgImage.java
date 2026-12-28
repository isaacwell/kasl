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
 */
public record OgImage(String url, int width, int height, boolean cropped) {
}
