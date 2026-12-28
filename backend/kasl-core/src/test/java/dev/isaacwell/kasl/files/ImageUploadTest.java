package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import dev.isaacwell.kasl.files.UploadRejectedException.Reason;
import dev.isaacwell.kasl.test.FakeImageProcessor;
import dev.isaacwell.kasl.test.FakeMalwareScanner;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.test.TestImages;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 이미지 올리기의 처리 단계: 머리 검사, 형식별 원본 한도, 슬롯 규칙, 보관본과 사본.
 *
 * <p>
 * imaging 자리에는 테스트용 처리기를 둔다(디코딩 없이 원본을 그대로 결과로 삼는다). 실제 축소와 메타데이터 제거는 {@link ImgproxyContainerTest}가 본다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class ImageUploadTest {

    @Autowired
    private StoredFileOperations files;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private FakeImageProcessor imaging;

    @Autowired
    private FakeMalwareScanner scanner;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        FileTestSupport.cleanUp();
        clock.reset();
        scanner.reset();
        imaging.reset();
    }

    private StoredFile upload(byte[] content, String slot) {
        return testFiles.uploadImage("행사 사진.jpg", content, slot, null, 7L);
    }

    private Reason rejection(byte[] content, String slot) {
        try {
            upload(content, slot);
        } catch (UploadRejectedException e) {
            return e.reason();
        }
        throw new AssertionError("업로드가 거부되지 않았습니다. 거부돼야 합니다");
    }

    @Nested
    @DisplayName("uploadImage 테스트")
    class UploadImageTest {

        @Test
        @DisplayName("보관본은 슬롯의 보관 폭으로 줄인 크기와 슬롯의 형식으로 저장된다")
        void uploadImage_largeJpeg_storesArchiveAtStoreWidth() {
            // Given
            byte[] original = TestImages.jpeg(3000, 2000);

            // When
            StoredFile file = upload(original, "content");

            // Then
            assertThat(files.find(file.id())).get()
                    .extracting(StoredFile::kind, StoredFile::contentType, StoredFile::width, StoredFile::height)
                    .containsExactly(FileKind.IMAGE, "image/jpeg", 1520, 1013);
        }

        @Test
        @DisplayName("사본은 슬롯의 사본 폭 가운데 보관본보다 좁은 것만 만든다")
        void uploadImage_largeJpeg_createsNarrowerVariants() {
            // Given
            byte[] original = TestImages.jpeg(3000, 2000);

            // When
            StoredFile file = upload(original, "content");

            // Then
            assertThat(files.variants(file.id())).extracting(FileVariant::name, FileVariant::width, FileVariant::height)
                    .containsExactly(tuple("480", 480, 320),
                            tuple("960", 960, 640),
                            tuple("1440", 1440, 960));
        }

        @Test
        @DisplayName("보관 폭과 같은 폭의 사본은 따로 만들지 않는다")
        void uploadImage_heroAtStoreWidth_skipsSameWidthVariant() {
            // Given
            byte[] original = TestImages.jpeg(2560, 1440);

            // When
            StoredFile file = upload(original, "hero");

            // Then
            assertThat(files.variants(file.id())).extracting(FileVariant::name)
                    .containsExactly("960", "1440", "1920");
        }

        @Test
        @DisplayName("작은 이미지는 확대하지 않고, 그보다 넓은 사본도 만들지 않는다")
        void uploadImage_smallJpeg_keepsSizeWithoutWiderVariants() {
            // Given
            byte[] original = TestImages.jpeg(600, 400);

            // When
            StoredFile file = upload(original, "content");

            // Then
            assertThat(List.of(String.valueOf(file.width()), files.variants(file.id())
                    .stream()
                    .map(FileVariant::name)
                    .toList()
                    .toString())).containsExactly("600", "[480]");
        }

        @Test
        @DisplayName("보관본을 먼저 만들고 사본은 그 뒤에 만든다")
        void uploadImage_largeJpeg_rendersArchiveFirst() {
            // Given
            byte[] original = TestImages.jpeg(3000, 2000);

            // When
            upload(original, "content");

            // Then
            assertThat(imaging.rendered()).containsExactly(ImageTransform.fit(1520, 4096, ImageFormat.JPEG),
                    ImageTransform.fit(480, 0, ImageFormat.JPEG), ImageTransform.fit(960, 0, ImageFormat.JPEG),
                    ImageTransform.fit(1440, 0, ImageFormat.JPEG));
        }

        @Test
        @DisplayName("logo 슬롯은 PNG로 800×800 상자 안에 보관한다")
        void uploadImage_logoSlot_storesPngInBox() {
            // Given
            byte[] original = TestImages.png(1000, 2000);

            // When
            StoredFile file = upload(original, "logo");

            // Then
            assertThat(List.of(file.contentType(), file.width() + "x" + file.height(), file.storageKey()
                    .substring(file.storageKey()
                            .lastIndexOf('/') + 1)))
                    .containsExactly("image/png", "400x800", "image.png");
        }

        @Test
        @DisplayName("돌려 찍은 사진은 방향을 바로잡은 뒤의 가로·세로로 보관 크기를 정한다")
        void uploadImage_rotatedPhoto_usesDisplaySize() {
            // Given
            byte[] original = TestImages.jpegWithExif(2000, 1000, 6);

            // When
            StoredFile file = upload(original, "content");

            // Then
            assertThat(file.width() + "x" + file.height()).isEqualTo("1000x2000");
        }

        @Test
        @DisplayName("올릴 때의 슬롯 이름을 파일에 적는다(사본 다시 만들기의 대상을 고르는 값)")
        void uploadImage_stored_recordsSlot() {
            // Given
            byte[] original = TestImages.jpeg(600, 400);

            // When
            StoredFile file = upload(original, "gallery");

            // Then
            assertThat(FileTestSupport.db()
                    .sql("SELECT slot FROM kasl.file WHERE public_id = :id")
                    .param("id", file.id())
                    .query(String.class)
                    .single()).isEqualTo("gallery");
        }

        @Test
        @DisplayName("확장자만 이미지인 파일(PDF)은 받지 않는다")
        void uploadImage_pdfNamedJpg_rejectsAsUnsupported() {
            // Given
            byte[] disguised = "%PDF-1.7\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);

            // When
            Reason reason = rejection(disguised, "content");

            // Then
            assertThat(reason).isEqualTo(Reason.UNSUPPORTED);
        }

        @Test
        @DisplayName("JPEG·PNG가 아닌 파일은 imaging에 넘기지 않는다")
        void uploadImage_gif_isNotSentToImaging() {
            // Given
            byte[] gif = "GIF89a\u0001\u0000\u0001\u0000".getBytes(StandardCharsets.ISO_8859_1);

            // When
            rejection(gif, "content");

            // Then
            assertThat(imaging.rendered()).isEmpty();
        }

        @Test
        @DisplayName("스크립트가 든 SVG는 받지 않는다")
        void uploadImage_svg_rejectsAsUnsupported() {
            // Given
            byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>"
                    .getBytes(StandardCharsets.UTF_8);

            // When
            Reason reason = rejection(svg, "content");

            // Then
            assertThat(reason).isEqualTo(Reason.UNSUPPORTED);
        }

        @Test
        @DisplayName("5,000만 화소를 넘는 일반 JPEG는 한도 초과로 거부한다")
        void uploadImage_jpegOverPixelLimit_rejectsAsOverLimit() {
            // Given
            byte[] original = TestImages.jpegHeaderOnly(9000, 6000, false);

            // When
            Reason reason = rejection(original, "content");

            // Then
            assertThat(reason).isEqualTo(Reason.OVER_LIMIT);
        }

        @Test
        @DisplayName("1,600만 화소를 넘는 점진적 JPEG는 한도 초과로 거부한다")
        void uploadImage_progressiveJpegOverPixelLimit_rejectsAsOverLimit() {
            // Given
            byte[] original = TestImages.jpegHeaderOnly(6000, 4000, true);

            // When
            Reason reason = rejection(original, "content");

            // Then
            assertThat(reason).isEqualTo(Reason.OVER_LIMIT);
        }

        @Test
        @DisplayName("1,600만 화소를 넘는 PNG는 한도 초과로 거부한다")
        void uploadImage_pngOverPixelLimit_rejectsAsOverLimit() {
            // Given
            byte[] original = TestImages.pngHeaderOnly(5000, 4000, false);

            // When
            Reason reason = rejection(original, "logo");

            // Then
            assertThat(reason).isEqualTo(Reason.OVER_LIMIT);
        }

        @Test
        @DisplayName("한도를 넘는 원본은 imaging에 넘기지 않는다")
        void uploadImage_overPixelLimit_isNotSentToImaging() {
            // Given
            byte[] original = TestImages.jpegHeaderOnly(9000, 6000, false);

            // When
            rejection(original, "content");

            // Then
            assertThat(imaging.rendered()).isEmpty();
        }

        @Test
        @DisplayName("인터레이스 PNG는 거부한다")
        void uploadImage_interlacedPng_rejectsAsInterlaced() {
            // Given
            byte[] original = TestImages.interlacedPng(200, 100);

            // When
            Reason reason = rejection(original, "logo");

            // Then
            assertThat(reason).isEqualTo(Reason.INTERLACED);
        }

        @Test
        @DisplayName("보관 폭으로 줄인 뒤의 세로가 슬롯 상한을 넘으면 거부한다")
        void uploadImage_tooTallForContent_rejectsAsTooTall() {
            // Given
            byte[] original = TestImages.jpegHeaderOnly(1000, 5000, false);

            // When
            Reason reason = rejection(original, "content");

            // Then
            assertThat(reason).isEqualTo(Reason.TOO_TALL);
        }

        @Test
        @DisplayName("용량 한도(25MB)를 넘는 원본은 한도 초과로 거부한다")
        void uploadImage_overByteLimit_rejectsAsOverLimit() {
            // Given
            byte[] header = TestImages.jpegHeaderOnly(600, 400, false);
            byte[] original = Arrays.copyOf(header, 25 * 1024 * 1024 + 1);

            // When
            Reason reason = rejection(original, "content");

            // Then
            assertThat(reason).isEqualTo(Reason.OVER_LIMIT);
        }

        @Test
        @DisplayName("imaging이 실패하면 올리기는 실패로 끝난다")
        void uploadImage_imagingFails_rejectsAsFailed() {
            // Given
            imaging.failWith(ImageProcessingException.Reason.FAILED);

            // When
            Reason reason = rejection(TestImages.jpeg(600, 400), "content");

            // Then
            assertThat(reason).isEqualTo(Reason.FAILED);
        }

        @Test
        @DisplayName("imaging이 실패한 올리기는 파일을 남기지 않는다")
        void uploadImage_imagingFails_storesNothing() {
            // Given
            imaging.failWith(ImageProcessingException.Reason.FAILED);

            // When
            rejection(TestImages.jpeg(600, 400), "content");

            // Then
            assertThat(FileTestSupport.fileCount()).isZero();
        }

        @Test
        @DisplayName("imaging이 처리할 수 없다고 답한 이미지는 받지 않는 형식으로 거부한다")
        void uploadImage_imagingRejects_rejectsAsUnsupported() {
            // Given
            imaging.failWith(ImageProcessingException.Reason.REJECTED);

            // When & Then
            assertThatThrownBy(() -> upload(TestImages.jpeg(600, 400), "content"))
                    .isInstanceOfSatisfying(UploadRejectedException.class,
                            e -> assertThat(List.of(e.reason()
                                    .code(), e.messageKey())).containsExactly("unsupported",
                                            "kasl.files.upload.error.image-unprocessable"));
        }

        @Test
        @DisplayName("악성프로그램 검사는 imaging보다 먼저 한다")
        void uploadImage_eicar_isBlockedBeforeImaging() {
            // Given
            byte[] infected = FakeMalwareScanner.eicar();

            // When
            Reason reason = rejection(infected, "content");

            // Then
            assertThat(List.of(reason.code(), String.valueOf(imaging.rendered()
                    .size()))).containsExactly("blocked", "0");
        }
    }
}
