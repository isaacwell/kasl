package dev.isaacwell.kasl.files;

/**
 * imaging에 시키는 변환 하나 ({@code docs/environment/roles/imaging.md}).
 *
 * <p>
 * 두 가지뿐이다. 어느 쪽도 확대하지 않고, 출력 형식을 항상 명시한다.
 *
 * <ul>
 * <li>{@link Mode#FIT}: 상자 안에 들어가게 줄인다(자르지 않는다). 보관본과 크기별 사본.
 * <li>{@link Mode#FILL_DOWN}: 기준점을 중심으로 그 비율이 되게 잘라 줄인다. 공유 이미지({@code og}) 사본만 쓴다.
 * </ul>
 *
 * @param mode
 *            방식
 * @param width
 *            결과의 최대 가로(px)
 * @param height
 *            결과의 최대 세로(px). {@link Mode#FIT}에서 0이면 세로를 제한하지 않는다
 * @param format
 *            출력 형식
 * @param focalX
 *            자를 때의 기준점 가로 위치(0~1). {@link Mode#FIT}에서는 쓰지 않는다
 * @param focalY
 *            기준점 세로 위치(0~1)
 */
public record ImageTransform(Mode mode, int width, int height, ImageFormat format, double focalX, double focalY) {

    /** 공유 이미지 사본의 가로(px). */
    public static final int OG_WIDTH = 1200;

    /** 공유 이미지 사본의 세로(px). */
    public static final int OG_HEIGHT = 630;

    /**
     * 변환의 방식.
     */
    public enum Mode {

        /** 상자 안에 들어가게 줄인다. */
        FIT,

        /** 기준점 중심으로 잘라 줄인다. 원본이 작으면 확대하지 않고 비율만 맞춘다. */
        FILL_DOWN
    }

    /**
     * 값을 검증한다.
     */
    public ImageTransform {
        if (width <= 0 || height < 0 || (mode == Mode.FILL_DOWN && height == 0)) {
            throw new IllegalArgumentException("변환 크기가 잘못됐습니다: " + width + "x" + height);
        }
        if (focalX < 0 || focalX > 1 || focalY < 0 || focalY > 1) {
            throw new IllegalArgumentException("기준점은 0~1 사이여야 합니다");
        }
    }

    /**
     * 상자 안에 들어가게 줄이는 변환.
     *
     * @param height
     *            최대 세로. 0이면 제한하지 않는다
     */
    public static ImageTransform fit(int width, int height, ImageFormat format) {
        return new ImageTransform(Mode.FIT, width, height, format, 0.5, 0.5);
    }

    /**
     * 공유 이미지({@code og}) 사본을 만드는 변환: 기준점 중심으로 1200×630 비율이 되게 자른다. 형식은 JPEG다(투명한 곳은 흰색으로 채운다).
     */
    public static ImageTransform og(double focalX, double focalY) {
        return new ImageTransform(Mode.FILL_DOWN, OG_WIDTH, OG_HEIGHT, ImageFormat.JPEG, focalX, focalY);
    }

    /**
     * 이 변환을 그 크기의 이미지에 적용했을 때의 결과 크기. imaging의 반올림과 1px 다를 수 있으므로 실제 값은 결과의 머리에서 읽는다. 테스트용 처리기와 화면 안내가 쓴다.
     */
    public Size resultSize(int sourceWidth, int sourceHeight) {
        if (mode == Mode.FIT) {
            double scale = Math.min(1.0, (double) width / sourceWidth);
            if (height > 0) {
                scale = Math.min(scale, (double) height / sourceHeight);
            }
            return new Size(scaled(sourceWidth, scale), scaled(sourceHeight, scale));
        }
        if (sourceWidth >= width && sourceHeight >= height) {
            return new Size(width, height);
        }
        // 확대하지 않고 비율만 맞춘다.
        double scale = Math.min((double) sourceWidth / width, (double) sourceHeight / height);
        return new Size(scaled(width, scale), scaled(height, scale));
    }

    private static int scaled(int value, double scale) {
        return (int) Math.max(1, Math.round(value * scale));
    }

    /**
     * 이미지의 크기.
     *
     * @param width
     *            가로(px)
     * @param height
     *            세로(px)
     */
    public record Size(int width, int height) {
    }
}
