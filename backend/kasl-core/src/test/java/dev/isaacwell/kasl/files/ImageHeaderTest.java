package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.internal.ImageHeader;
import dev.isaacwell.kasl.test.TestImages;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 이미지 머리 읽기. 앱은 픽셀을 디코딩하지 않고 바이트만 읽는다. 잘린 파일과 위장한 파일은 읽지 못한 것으로 본다.
 */
class ImageHeaderTest {

    /** SOI 뒤에 그 표식의 프레임 머리 하나만 있는 JPEG. */
    private static byte[] createJpegWithFrame(int marker, int width, int height) {
        byte[] bytes = TestImages.jpegHeaderOnly(width, height, false);
        for (int index = 0; index < bytes.length - 1; index++) {
            if ((bytes[index] & 0xFF) == 0xFF && (bytes[index + 1] & 0xFF) == 0xC0) {
                bytes[index + 1] = (byte) marker;
            }
        }
        return bytes;
    }

    /** 프레임 머리 앞에 64KB 가까운 구획을 여러 개 둔 JPEG(색 프로파일과 미리보기가 큰 사진). */
    private static byte[] createJpegWithLargeSegments(int width, int height) {
        byte[] plain = TestImages.jpegHeaderOnly(width, height, false);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.write(plain, 0, 2);
        byte[] filler = new byte[65_000];
        for (int count = 0; count < 20; count++) {
            bytes.write(0xFF);
            bytes.write(0xE2);
            bytes.write((filler.length + 2) >> 8);
            bytes.write((filler.length + 2) & 0xFF);
            bytes.writeBytes(filler);
        }
        bytes.write(plain, 2, plain.length - 2);
        return bytes.toByteArray();
    }

    /**
     * 프레임 머리(성분 {@code frameComponents}개)와 첫 스캔 머리(성분 {@code scanComponents}개)만 있는 JPEG. 압축 자료는 없다(머리만으로 판정되는지 볼 때 쓴다).
     */
    private static byte[] createJpegWithScan(int marker, int width, int height, int frameComponents,
            int scanComponents) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.write(0xFF);
        bytes.write(0xD8);
        bytes.write(0xFF);
        bytes.write(marker);
        int frameLength = 8 + 3 * frameComponents;
        bytes.write(frameLength >> 8);
        bytes.write(frameLength & 0xFF);
        bytes.write(8);
        bytes.write(height >> 8);
        bytes.write(height & 0xFF);
        bytes.write(width >> 8);
        bytes.write(width & 0xFF);
        bytes.write(frameComponents);
        for (int component = 1; component <= frameComponents; component++) {
            bytes.writeBytes(new byte[]{(byte) component, 0x11, 0});
        }
        // 프레임과 스캔 사이의 양자화 표(DQT) 하나
        bytes.writeBytes(new byte[]{(byte) 0xFF, (byte) 0xDB, 0, 67, 0});
        bytes.writeBytes(new byte[64]);
        bytes.write(0xFF);
        bytes.write(0xDA);
        int scanLength = 6 + 2 * scanComponents;
        bytes.write(scanLength >> 8);
        bytes.write(scanLength & 0xFF);
        bytes.write(scanComponents);
        for (int component = 1; component <= scanComponents; component++) {
            bytes.writeBytes(new byte[]{(byte) component, 0});
        }
        bytes.writeBytes(new byte[]{0, 63, 0});
        bytes.write(0xFF);
        bytes.write(0xD9);
        return bytes.toByteArray();
    }

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("일반 JPEG의 형식과 가로·세로를 읽는다")
        void parse_baselineJpeg_readsFormatAndSize() {
            // Given
            byte[] content = TestImages.jpeg(320, 200);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).contains(new ImageHeader(ImageFormat.JPEG, 320, 200, false, false, 1));
        }

        @Test
        @DisplayName("점진적 JPEG를 알아본다")
        void parse_progressiveJpeg_marksProgressive() {
            // Given
            byte[] content = TestImages.progressiveJpeg(320, 200);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).get()
                    .extracting(ImageHeader::progressive)
                    .isEqualTo(true);
        }

        @Test
        @DisplayName("EXIF의 방향 값을 읽는다")
        void parse_jpegWithExifOrientation_readsOrientation() {
            // Given
            byte[] content = TestImages.jpegWithExif(600, 400, 6);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).get()
                    .extracting(ImageHeader::orientation)
                    .isEqualTo(6);
        }

        @Test
        @DisplayName("일반 PNG의 형식과 가로·세로를 읽는다")
        void parse_png_readsFormatAndSize() {
            // Given
            byte[] content = TestImages.png(120, 80);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).contains(new ImageHeader(ImageFormat.PNG, 120, 80, false, false, 1));
        }

        @Test
        @DisplayName("인터레이스 PNG를 알아본다")
        void parse_interlacedPng_marksInterlaced() {
            // Given
            byte[] content = TestImages.interlacedPng(120, 80);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).get()
                    .extracting(ImageHeader::interlaced)
                    .isEqualTo(true);
        }

        @Test
        @DisplayName("65535보다 큰 PNG의 가로·세로도 읽는다")
        void parse_hugePng_readsSize() {
            // Given
            byte[] content = TestImages.pngHeaderOnly(100_000, 70_000, false);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).get()
                    .extracting(ImageHeader::pixels)
                    .isEqualTo(7_000_000_000L);
        }

        @Test
        @DisplayName("성분마다 스캔을 나눈 기본 방식 JPEG(첫 스캔의 성분이 프레임보다 적음)는 통째로 메모리에 올라가는 것으로 본다")
        void parse_baselineJpegWithSeparateScans_marksProgressive() {
            // Given
            byte[] content = createJpegWithScan(0xC0, 8000, 6250, 3, 1);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).contains(new ImageHeader(ImageFormat.JPEG, 8000, 6250, true, false, 1));
        }

        @Test
        @DisplayName("첫 스캔이 모든 성분을 담은 기본 방식 JPEG는 일반 JPEG로 본다")
        void parse_baselineJpegWithInterleavedScan_isNotProgressive() {
            // Given
            byte[] content = createJpegWithScan(0xC0, 8000, 6000, 3, 3);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).contains(new ImageHeader(ImageFormat.JPEG, 8000, 6000, false, false, 1));
        }

        @Test
        @DisplayName("성분마다 스캔을 나눈 확장 순차 JPEG(SOF1)도 통째로 메모리에 올라가는 것으로 본다")
        void parse_extendedJpegWithSeparateScans_marksProgressive() {
            // Given
            byte[] content = createJpegWithScan(0xC1, 4000, 3000, 3, 2);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).get()
                    .extracting(ImageHeader::progressive)
                    .isEqualTo(true);
        }

        @Test
        @DisplayName("회색조 기본 방식 JPEG(성분 하나)는 일반 JPEG로 본다")
        void parse_grayscaleBaselineJpeg_isNotProgressive() {
            // Given
            byte[] content = createJpegWithScan(0xC0, 4000, 3000, 1, 1);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).contains(new ImageHeader(ImageFormat.JPEG, 4000, 3000, false, false, 1));
        }

        @Test
        @DisplayName("성분이 여럿인 기본 방식 JPEG에서 첫 스캔 머리를 찾지 못하면 읽지 못한다")
        void parse_colorBaselineJpegWithoutScan_isEmpty() {
            // Given
            byte[] whole = createJpegWithScan(0xC0, 4000, 3000, 3, 3);
            byte[] content = Arrays.copyOf(whole, whole.length - 16);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).isEmpty();
        }

        @Test
        @DisplayName("첫 스캔 앞에 프레임 머리가 또 있는 JPEG는 읽지 못한다")
        void parse_jpegWithSecondFrameBeforeScan_isEmpty() {
            // Given
            byte[] first = createJpegWithScan(0xC0, 100, 100, 3, 3);
            byte[] second = createJpegWithScan(0xC0, 8000, 6250, 3, 1);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            // 첫 파일의 SOI·SOF0(2 + 2 + 17)과 둘째 파일의 SOI 뒤 전부
            bytes.write(first, 0, 21);
            bytes.write(second, 2, second.length - 2);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(bytes.toByteArray());

            // Then
            assertThat(header).isEmpty();
        }

        @Test
        @DisplayName("확장자만 이미지인 PDF는 읽지 못한다")
        void parse_pdfContent_isEmpty() {
            // Given
            byte[] content = "%PDF-1.7\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).isEmpty();
        }

        @Test
        @DisplayName("GIF는 읽지 못한다(imaging은 받지만 앱이 넘기지 않는다)")
        void parse_gif_isEmpty() {
            // Given
            byte[] content = "GIF89a\u0001\u0000\u0001\u0000".getBytes(StandardCharsets.ISO_8859_1);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).isEmpty();
        }

        @Test
        @DisplayName("SVG는 읽지 못한다")
        void parse_svg_isEmpty() {
            // Given
            byte[] content = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>"
                    .getBytes(StandardCharsets.UTF_8);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).isEmpty();
        }

        @Test
        @DisplayName("빈 내용은 읽지 못한다")
        void parse_empty_isEmpty() {
            // Given
            byte[] content = new byte[0];

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).isEmpty();
        }

        @Test
        @DisplayName("프레임 머리 앞에서 잘린 JPEG는 읽지 못한다")
        void parse_truncatedJpeg_isEmpty() {
            // Given
            byte[] content = Arrays.copyOf(TestImages.jpegWithExif(600, 400, 6), 60);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).isEmpty();
        }

        @Test
        @DisplayName("프레임 머리 중간에서 잘린 JPEG는 읽지 못한다")
        void parse_jpegCutInsideFrame_isEmpty() {
            // Given
            byte[] whole = TestImages.jpegHeaderOnly(600, 400, false);
            byte[] content = Arrays.copyOf(whole, whole.length - 8);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).isEmpty();
        }

        @Test
        @DisplayName("매직 바이트만 JPEG이고 뒤가 쓰레기인 파일은 읽지 못한다")
        void parse_jpegMagicThenGarbage_isEmpty() {
            // Given
            byte[] content = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4};

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).isEmpty();
        }

        @Test
        @DisplayName("무손실 JPEG(SOF3)는 받지 않는다")
        void parse_losslessJpeg_isEmpty() {
            // Given
            byte[] content = createJpegWithFrame(0xC3, 600, 400);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).isEmpty();
        }

        @Test
        @DisplayName("산술 부호화 JPEG(SOF9)는 받지 않는다")
        void parse_arithmeticJpeg_isEmpty() {
            // Given
            byte[] content = createJpegWithFrame(0xC9, 600, 400);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).isEmpty();
        }

        @Test
        @DisplayName("세로가 0으로 적힌 JPEG는 읽지 못한다")
        void parse_jpegWithZeroHeight_isEmpty() {
            // Given
            byte[] content = TestImages.jpegHeaderOnly(600, 0, false);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).isEmpty();
        }

        @Test
        @DisplayName("IHDR이 첫 조각이 아닌 PNG는 읽지 못한다")
        void parse_pngWithoutLeadingIhdr_isEmpty() {
            // Given
            byte[] content = TestImages.pngHeaderOnly(120, 80, false);
            content[12] = 'X';

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).isEmpty();
        }

        @Test
        @DisplayName("서명 뒤에서 잘린 PNG는 읽지 못한다")
        void parse_truncatedPng_isEmpty() {
            // Given
            byte[] content = Arrays.copyOf(TestImages.png(120, 80), 20);

            // When
            Optional<ImageHeader> header = ImageHeader.parse(content);

            // Then
            assertThat(header).isEmpty();
        }
    }

    @Nested
    @DisplayName("read 테스트")
    class ReadTest {

        @TempDir
        private Path temp;

        @Test
        @DisplayName("프레임 머리가 1MB 넘게 뒤에 있어도 파일에서 찾아 읽는다")
        void read_frameAfterLargeSegments_readsSize() throws IOException {
            // Given
            Path file = Files.write(temp.resolve("large-header.jpg"), createJpegWithLargeSegments(4000, 3000));

            // When
            Optional<ImageHeader> header = ImageHeader.read(file);

            // Then
            assertThat(header).contains(new ImageHeader(ImageFormat.JPEG, 4000, 3000, false, false, 1));
        }
    }

    @Nested
    @DisplayName("displayWidth 테스트")
    class DisplayWidthTest {

        @Test
        @DisplayName("돌려 찍은 사진(방향 6)은 가로와 세로를 바꿔 본다")
        void displayWidth_rotated_swapsWidthAndHeight() {
            // Given
            ImageHeader header = new ImageHeader(ImageFormat.JPEG, 4000, 3000, false, false, 6);

            // When
            int[] size = {header.displayWidth(), header.displayHeight()};

            // Then
            assertThat(size).containsExactly(3000, 4000);
        }

        @Test
        @DisplayName("뒤집기만 한 사진(방향 3)은 그대로다")
        void displayWidth_upsideDown_keepsWidthAndHeight() {
            // Given
            ImageHeader header = new ImageHeader(ImageFormat.JPEG, 4000, 3000, false, false, 3);

            // When
            int[] size = {header.displayWidth(), header.displayHeight()};

            // Then
            assertThat(size).containsExactly(4000, 3000);
        }
    }
}
