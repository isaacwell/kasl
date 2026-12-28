package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.ImageFormat;
import dev.isaacwell.kasl.files.UploadRejectedException.Reason;
import dev.isaacwell.kasl.files.UploadRejectedException;

/**
 * 이미지 원본의 형식별 화소 한도 ({@code docs/environment/roles/imaging.md}).
 *
 * <p>
 * imaging(메모리 256MB, {@code standard})이 한 장을 처리하다 메모리 초과로 죽지 않게 하는 값이다. 일반 JPEG는 조금씩 읽어 처리하지만, 점진적 JPEG와 PNG는 통째로 메모리에
 * 올라가므로 한도가 낮다. 인터레이스 PNG는 받지 않는다. imgproxy의 화소 한도 하나로는 이 구분을 할 수 없어 앱이 머리에서 읽어 검사한다. 용량 한도(25MB)는 올리는 중에 따로 검사한다.
 *
 * @param jpegPixels
 *            일반 JPEG의 화소 한도
 * @param progressiveJpegPixels
 *            점진적 JPEG의 화소 한도
 * @param pngPixels
 *            PNG의 화소 한도
 */
public record ImageLimits(long jpegPixels, long progressiveJpegPixels, long pngPixels) {

    /** {@code standard}(imaging 256MB)의 한도: 일반 JPEG 5,000만, 점진적 JPEG와 PNG 1,600만 화소. */
    public static final ImageLimits STANDARD = new ImageLimits(50_000_000L, 16_000_000L, 16_000_000L);

    /**
     * 값을 검증한다.
     */
    public ImageLimits {
        if (jpegPixels <= 0 || progressiveJpegPixels <= 0 || pngPixels <= 0) {
            throw new IllegalArgumentException("이미지 화소 한도는 0보다 커야 합니다");
        }
    }

    /**
     * 그 머리의 원본에 적용되는 화소 한도.
     */
    public long pixelLimit(ImageHeader header) {
        if (header.format() == ImageFormat.PNG) {
            return pngPixels;
        }
        return header.progressive() ? progressiveJpegPixels : jpegPixels;
    }

    /**
     * 원본이 한도 안인지 확인한다.
     *
     * @throws UploadRejectedException
     *             인터레이스 PNG이거나({@code interlaced}) 화소 한도를 넘을 때({@code overLimit})
     */
    public void require(ImageHeader header) {
        if (header.interlaced()) {
            throw new UploadRejectedException(Reason.INTERLACED);
        }
        if (header.pixels() > pixelLimit(header)) {
            throw new UploadRejectedException(Reason.OVER_LIMIT);
        }
    }
}
