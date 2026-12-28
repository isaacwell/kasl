package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.files.ImageTransform.Size;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 이미지 슬롯의 크기 규칙 계산과 변환의 결과 크기.
 */
class ImageSlotTest {

    private static ImageSlot createContentSlot() {
        return ImageSlot.ofMaxHeight("content", 760, 4096, ImageFormat.JPEG, null);
    }

    @Nested
    @DisplayName("ofAspect 테스트")
    class OfAspectTest {

        @Test
        @DisplayName("보관 최대 폭은 최대 표시 폭의 두 배다")
        void ofAspect_displayWidth320_storesUpTo640() {
            // Given & When
            ImageSlot slot = ImageSlot.ofAspect("portrait", 320, "3:4", ImageFormat.JPEG, null);

            // Then
            assertThat(slot.storeWidth()).isEqualTo(640);
        }

        @Test
        @DisplayName("보관 최대 폭은 2560을 넘지 않는다")
        void ofAspect_displayWidth1440_capsStoreWidthAt2560() {
            // Given & When
            ImageSlot slot = ImageSlot.ofAspect("wide", 1440, "16:9", ImageFormat.JPEG, null);

            // Then
            assertThat(slot.storeWidth()).isEqualTo(2560);
        }

        @Test
        @DisplayName("사본 폭은 코어 단계 가운데 보관 최대 폭 이하인 것이다")
        void ofAspect_storeWidth1520_hasVariantsUpTo1440() {
            // Given & When
            ImageSlot slot = ImageSlot.ofAspect("banner", 760, "2:1", ImageFormat.JPEG, null);

            // Then
            assertThat(slot.variantWidths()).containsExactly(480, 960, 1440);
        }

        @Test
        @DisplayName("비율 범위는 양 끝으로 나눠 갖고 고정 비율은 없다")
        void ofAspect_range_hasMinAndMaxWithoutFixedAspect() {
            // Given & When
            ImageSlot slot = ImageSlot.ofAspect("hero", 1280, "16:9~3:1", ImageFormat.JPEG, null);

            // Then
            assertThat(List.of(String.valueOf(slot.aspect()), String.valueOf(slot.aspectMin()),
                    String.valueOf(slot.aspectMax()))).containsExactly("null", "16:9", "3:1");
        }

        @Test
        @DisplayName("모양이 틀린 비율은 거부한다")
        void ofAspect_malformedRatio_throws() {
            // Given
            String aspect = "wide";

            // When & Then
            assertThatThrownBy(() -> ImageSlot.ofAspect("hero", 1280, aspect, ImageFormat.JPEG, null))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("코어 단계에 없는 사본 폭은 거부한다")
        void ofAspect_variantOutsideCoreWidths_throws() {
            // Given
            List<Integer> variants = List.of(480, 800);

            // When & Then
            assertThatThrownBy(() -> ImageSlot.ofAspect("hero", 1280, "16:9", ImageFormat.JPEG, variants))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("보관 최대 폭보다 넓은 사본 폭은 거부한다")
        void ofAspect_variantWiderThanStoreWidth_throws() {
            // Given
            List<Integer> variants = List.of(480, 960);

            // When & Then
            assertThatThrownBy(() -> ImageSlot.ofAspect("portrait", 320, "3:4", ImageFormat.JPEG, variants))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("ofFit 테스트")
    class OfFitTest {

        @Test
        @DisplayName("보관 최대 폭은 표시 폭의 두 배와 상자의 가로 가운데 작은 쪽이다")
        void ofFit_boxNarrowerThanDoubleWidth_usesBoxWidth() {
            // Given & When
            ImageSlot slot = ImageSlot.ofFit("logo", 600, 800, 800, ImageFormat.PNG, null);

            // Then
            assertThat(new Size(slot.storeWidth(), slot.storeHeight())).isEqualTo(new Size(800, 800));
        }

        @Test
        @DisplayName("세로가 4096을 넘는 상자는 거부한다")
        void ofFit_boxTallerThanCoreLimit_throws() {
            // Given
            int boxHeight = 8192;

            // When & Then
            assertThatThrownBy(() -> ImageSlot.ofFit("long", 760, 1520, boxHeight, ImageFormat.JPEG, null))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("ofMaxHeight 테스트")
    class OfMaxHeightTest {

        @Test
        @DisplayName("세로 상한이 4096을 넘으면 거부한다")
        void ofMaxHeight_over4096_throws() {
            // Given
            int maxHeight = 4097;

            // When & Then
            assertThatThrownBy(() -> ImageSlot.ofMaxHeight("content", 760, maxHeight, ImageFormat.JPEG, null))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("requireStorePixels 테스트")
    class RequireStorePixelsTest {

        @Test
        @DisplayName("보관 최대 화소 수가 1,600만을 넘는 슬롯은 만들 수 없다")
        void requireStorePixels_over16Megapixels_throws() {
            // Given
            int storeWidth = 2560;
            int storeHeight = 8192;

            // When & Then
            assertThatThrownBy(() -> ImageSlot.requireStorePixels("long", storeWidth, storeHeight))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("의 보관 최대 화소 수(");
        }

        @Test
        @DisplayName("코어 상한(2560×4096)은 한도 안이다")
        void requireStorePixels_coreLimits_passes() {
            // Given
            long pixels = (long) ImageSlot.MAX_STORE_WIDTH * ImageSlot.MAX_STORE_HEIGHT;

            // When
            ImageSlot.requireStorePixels("hero", ImageSlot.MAX_STORE_WIDTH, ImageSlot.MAX_STORE_HEIGHT);

            // Then
            assertThat(pixels).isLessThanOrEqualTo(ImageSlot.MAX_STORE_PIXELS);
        }
    }

    @Nested
    @DisplayName("tooTall 테스트")
    class TooTallTest {

        @Test
        @DisplayName("보관 폭으로 줄인 뒤의 세로가 상한 안이면 받는다(원본 세로가 상한보다 길어도)")
        void tooTall_tallButShrinksUnderLimit_isFalse() {
            // Given
            ImageSlot slot = createContentSlot();

            // When
            boolean tooTall = slot.tooTall(3040, 8000);

            // Then
            assertThat(tooTall).isFalse();
        }

        @Test
        @DisplayName("보관 폭으로 줄인 뒤의 세로가 상한을 넘으면 너무 길다")
        void tooTall_storedHeightOverLimit_isTrue() {
            // Given
            ImageSlot slot = createContentSlot();

            // When
            boolean tooTall = slot.tooTall(3040, 8194);

            // Then
            assertThat(tooTall).isTrue();
        }

        @Test
        @DisplayName("보관 폭보다 좁은 이미지는 원본 세로로 판단한다")
        void tooTall_narrowImageOverLimit_isTrue() {
            // Given
            ImageSlot slot = createContentSlot();

            // When
            boolean tooTall = slot.tooTall(800, 4097);

            // Then
            assertThat(tooTall).isTrue();
        }

        @Test
        @DisplayName("상자 안에 맞추는 슬롯은 길어도 거부하지 않는다(줄인다)")
        void tooTall_fitSlot_isFalse() {
            // Given
            ImageSlot slot = ImageSlot.ofFit("gallery", 1024, 2048, 2048, ImageFormat.JPEG, null);

            // When
            boolean tooTall = slot.tooTall(1000, 9000);

            // Then
            assertThat(tooTall).isFalse();
        }
    }

    @Nested
    @DisplayName("variantWidthsFor 테스트")
    class VariantWidthsForTest {

        @Test
        @DisplayName("보관본과 같은 폭의 사본은 만들지 않는다")
        void variantWidthsFor_archiveAtStoreWidth_skipsSameWidth() {
            // Given
            ImageSlot slot = ImageSlot.ofAspect("hero", 1280, "16:9~3:1", ImageFormat.JPEG,
                    List.of(960, 1440, 1920, 2560));

            // When
            List<Integer> widths = slot.variantWidthsFor(2560);

            // Then
            assertThat(widths).containsExactly(960, 1440, 1920);
        }

        @Test
        @DisplayName("보관본보다 넓은 사본은 만들지 않는다(확대하지 않는다)")
        void variantWidthsFor_smallArchive_onlyNarrowerVariants() {
            // Given
            ImageSlot slot = createContentSlot();

            // When
            List<Integer> widths = slot.variantWidthsFor(1000);

            // Then
            assertThat(widths).containsExactly(480, 960);
        }
    }

    @Nested
    @DisplayName("archiveTransform 테스트")
    class ArchiveTransformTest {

        @Test
        @DisplayName("보관본은 슬롯의 보관 상자 안에 슬롯의 형식으로 만든다")
        void archiveTransform_logoSlot_fitsBoxAsPng() {
            // Given
            ImageSlot slot = ImageSlot.ofFit("logo", 400, 800, 800, ImageFormat.PNG, null);

            // When
            ImageTransform transform = slot.archiveTransform();

            // Then
            assertThat(transform).isEqualTo(ImageTransform.fit(800, 800, ImageFormat.PNG));
        }
    }

    @Nested
    @DisplayName("resultSize 테스트")
    class ResultSizeTest {

        @Test
        @DisplayName("상자보다 큰 이미지는 비율을 지켜 줄인다")
        void resultSize_fitLargerSource_scalesDown() {
            // Given
            ImageTransform transform = ImageTransform.fit(1520, 4096, ImageFormat.JPEG);

            // When
            Size size = transform.resultSize(3000, 2000);

            // Then
            assertThat(size).isEqualTo(new Size(1520, 1013));
        }

        @Test
        @DisplayName("상자보다 작은 이미지는 그대로다")
        void resultSize_fitSmallerSource_keepsSize() {
            // Given
            ImageTransform transform = ImageTransform.fit(1520, 4096, ImageFormat.JPEG);

            // When
            Size size = transform.resultSize(400, 300);

            // Then
            assertThat(size).isEqualTo(new Size(400, 300));
        }

        @Test
        @DisplayName("og 변환은 큰 원본에서 1200×630이 된다")
        void resultSize_ogLargeSource_is1200x630() {
            // Given
            ImageTransform transform = ImageTransform.og(0.5, 0.5);

            // When
            Size size = transform.resultSize(2400, 1600);

            // Then
            assertThat(size).isEqualTo(new Size(1200, 630));
        }

        @Test
        @DisplayName("og 변환은 작은 원본에서 확대하지 않고 비율만 맞춘다")
        void resultSize_ogSmallSource_keepsRatioWithoutEnlarging() {
            // Given
            ImageTransform transform = ImageTransform.og(0.5, 0.5);

            // When
            Size size = transform.resultSize(600, 400);

            // Then
            assertThat(size).isEqualTo(new Size(600, 315));
        }
    }
}
