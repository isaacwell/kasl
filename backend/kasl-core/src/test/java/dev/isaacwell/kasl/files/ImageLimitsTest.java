package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.files.UploadRejectedException.Reason;
import dev.isaacwell.kasl.files.internal.ImageHeader;
import dev.isaacwell.kasl.files.internal.ImageLimits;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 형식별 원본 한도의 판정.
 */
class ImageLimitsTest {

    private static ImageHeader createJpeg(int width, int height, boolean progressive) {
        return new ImageHeader(ImageFormat.JPEG, width, height, progressive, false, 1);
    }

    private static ImageHeader createPng(int width, int height, boolean interlaced) {
        return new ImageHeader(ImageFormat.PNG, width, height, false, interlaced, 1);
    }

    @Nested
    @DisplayName("require 테스트")
    class RequireTest {

        @Test
        @DisplayName("4,800만 화소의 일반 JPEG(휴대폰 원본)는 받는다")
        void require_baselineJpeg48Megapixels_passes() {
            // Given
            ImageHeader header = createJpeg(8000, 6000, false);

            // When & Then
            assertThatCode(() -> ImageLimits.STANDARD.require(header)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("5,000만 화소를 넘는 일반 JPEG는 한도 초과로 거부한다")
        void require_baselineJpegOver50Megapixels_rejectsAsOverLimit() {
            // Given
            ImageHeader header = createJpeg(8000, 6251, false);

            // When & Then
            assertThatThrownBy(() -> ImageLimits.STANDARD.require(header))
                    .isInstanceOfSatisfying(UploadRejectedException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.OVER_LIMIT));
        }

        @Test
        @DisplayName("점진적 JPEG는 일반 JPEG 한도 안이어도 1,600만 화소를 넘으면 거부한다")
        void require_progressiveJpegOver16Megapixels_rejectsAsOverLimit() {
            // Given
            ImageHeader header = createJpeg(6000, 4000, true);

            // When & Then
            assertThatThrownBy(() -> ImageLimits.STANDARD.require(header))
                    .isInstanceOfSatisfying(UploadRejectedException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.OVER_LIMIT));
        }

        @Test
        @DisplayName("정확히 1,600만 화소인 점진적 JPEG는 받는다")
        void require_progressiveJpegAtLimit_passes() {
            // Given
            ImageHeader header = createJpeg(4000, 4000, true);

            // When & Then
            assertThatCode(() -> ImageLimits.STANDARD.require(header)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("성분마다 스캔을 나눈 5,000만 화소 기본 방식 JPEG는 점진적 JPEG 한도로 거부한다")
        void require_baselineJpegWithSeparateScans50Megapixels_rejectsAsOverLimit() {
            // Given
            byte[] content = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xC0, 0, 17, 8, 0x18, 0x6A, 0x1F, 0x40, 3,
                    1, 0x11, 0, 2, 0x11, 0, 3, 0x11, 0, (byte) 0xFF, (byte) 0xDA, 0, 8, 1, 1, 0, 0, 63, 0};
            ImageHeader header = ImageHeader.parse(content)
                    .orElseThrow();

            // When & Then
            assertThatThrownBy(() -> ImageLimits.STANDARD.require(header))
                    .isInstanceOfSatisfying(UploadRejectedException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.OVER_LIMIT));
        }

        @Test
        @DisplayName("1,600만 화소를 넘는 PNG는 거부한다")
        void require_pngOver16Megapixels_rejectsAsOverLimit() {
            // Given
            ImageHeader header = createPng(4001, 4000, false);

            // When & Then
            assertThatThrownBy(() -> ImageLimits.STANDARD.require(header))
                    .isInstanceOfSatisfying(UploadRejectedException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.OVER_LIMIT));
        }

        @Test
        @DisplayName("인터레이스 PNG는 작아도 거부한다")
        void require_smallInterlacedPng_rejectsAsInterlaced() {
            // Given
            ImageHeader header = createPng(100, 100, true);

            // When & Then
            assertThatThrownBy(() -> ImageLimits.STANDARD.require(header))
                    .isInstanceOfSatisfying(UploadRejectedException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.INTERLACED));
        }

        @Test
        @DisplayName("한도를 올린 서버(large)는 2,400만 화소의 점진적 JPEG를 받는다")
        void require_progressiveJpegWithRaisedLimit_passes() {
            // Given
            ImageLimits large = new ImageLimits(50_000_000L, 32_000_000L, 16_000_000L);
            ImageHeader header = createJpeg(6000, 4000, true);

            // When & Then
            assertThatCode(() -> large.require(header)).doesNotThrowAnyException();
        }
    }
}
