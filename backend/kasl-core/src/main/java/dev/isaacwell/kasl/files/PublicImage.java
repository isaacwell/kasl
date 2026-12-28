package dev.isaacwell.kasl.files;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 공개 API가 이미지를 내보내는 모양. 기능마다 따로 정하지 않고 이 타입 하나를 쓴다. 프론트의 {@code PublicImage}
 * ({@code frontend/packages/kasl/src/headless/Image.tsx})와 같은 모양이고
 * {@code <Image file={…}>}({@code src/site/Image.tsx})에 그대로 넘긴다.
 *
 * <p>
 * 기능은 {@link StoredFiles#publicImages(Owner, String)}로 값을 얻어 응답에 넣는다. 주소는 서버가 media 도메인까지 채운다.
 *
 * @param url
 *            보관본의 주소
 * @param width
 *            보관본의 가로(px). {@code <img width>}에 넣어 레이아웃 이동을 막는다
 * @param height
 *            보관본의 세로(px)
 * @param variants
 *            크기별 사본(폭 오름차순). 보관본과 공유 이미지({@code og}) 사본은 들어 있지 않다
 * @param alt
 *            대체 텍스트. 장식용 이미지는 빈 문자열이다
 * @param longDescription
 *            이미지 내용을 옮긴 글(글자나 도표가 있는 이미지). 없으면 {@code null}
 * @param focalPoint
 *            잘라 보여 줄 때의 기준점. 정하지 않았으면 {@code null}(가운데)
 */
public record PublicImage(String url, int width, int height, List<Variant> variants, String alt,
        @Nullable String longDescription, @Nullable FocalPoint focalPoint) {

    /**
     * 목록을 고칠 수 없게 복사한다.
     */
    public PublicImage {
        variants = List.copyOf(variants);
    }

    /**
     * 보관본에서 만든 사본 하나.
     *
     * @param width
     *            사본의 폭(px)
     * @param url
     *            주소
     */
    public record Variant(int width, String url) {
    }

    /**
     * 잘라 보여 줄 때의 기준점. 가로·세로 각각 0(왼쪽·위)~1(오른쪽·아래)의 비율이다. 화면은 {@code object-position}으로 쓴다.
     *
     * @param x
     *            가로 위치(0~1)
     * @param y
     *            세로 위치(0~1)
     */
    public record FocalPoint(double x, double y) {
    }
}
