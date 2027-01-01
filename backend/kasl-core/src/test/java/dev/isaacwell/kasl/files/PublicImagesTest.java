package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.internal.OgImageJobs;
import dev.isaacwell.kasl.test.FakeImageProcessor;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RecordingCachePurger;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.test.TestImages;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestFileFeatures;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 공개 응답에 넣는 이미지({@code PublicImage})와 공유 이미지({@code og}) 사본.
 *
 * <p>
 * 테스트용 사이트의 글({@code test-post})은 {@code cover} 자리가 대표 이미지다. imaging 자리에는 테스트용 처리기를 둔다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PublicImagesTest {

    private static final Owner POST = Owner.of(TestFileFeatures.POST, 11);

    private static final String GALLERY = "gallery";

    @Autowired
    private StoredFileOperations files;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private OgImageJobs ogJobs;

    @Autowired
    private FakeImageProcessor imaging;

    @Autowired
    private RecordingCachePurger purger;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        FileTestSupport.cleanUp();
        clock.reset();
        imaging.reset();
        purger.clear();
    }

    private StoredFile uploadDescribed(int width, int height) {
        return testFiles.uploadImage("사진.jpg", TestImages.jpeg(width, height), "content", "행사장 전경", null);
    }

    private StoredFile linkPublic(String role, StoredFile file) {
        files.setOwnerVisibility(POST, OwnerVisibility.PUBLIC);
        files.link(POST, role, List.of(file.id()));
        return testFiles.reload(file);
    }

    private List<String> variantNames(StoredFile file) {
        return files.variants(file.id())
                .stream()
                .map(FileVariant::name)
                .toList();
    }

    private static int ogJobCount() {
        return FileTestSupport.db()
                .sql("SELECT count(*) FROM kasl.file_og_job")
                .query(Integer.class)
                .single();
    }

    @Nested
    @DisplayName("publicImages 테스트")
    class PublicImagesMethodTest {

        @Test
        @DisplayName("보관본의 주소와 가로·세로를 준다")
        void publicImages_linkedImage_hasArchiveUrlAndSize() {
            // Given
            StoredFile file = linkPublic(GALLERY, uploadDescribed(3000, 2000));

            // When
            List<PublicImage> images = files.publicImages(POST, GALLERY);

            // Then
            assertThat(images).singleElement()
                    .extracting(PublicImage::url, PublicImage::width, PublicImage::height)
                    .containsExactly("/uploads/" + file.storageKey(), 1520, 1013);
        }

        @Test
        @DisplayName("사본은 폭 오름차순의 (폭, 주소) 목록이다")
        void publicImages_linkedImage_hasVariantsByWidth() {
            // Given
            StoredFile file = linkPublic(GALLERY, uploadDescribed(3000, 2000));
            String directory = "/uploads/" + file.storageKey()
                    .substring(0, file.storageKey()
                            .lastIndexOf('/'));

            // When
            List<PublicImage> images = files.publicImages(POST, GALLERY);

            // Then
            assertThat(images.get(0)
                    .variants()).containsExactly(new PublicImage.Variant(480, directory + "/480.jpg"),
                            new PublicImage.Variant(960, directory + "/960.jpg"),
                            new PublicImage.Variant(1440, directory + "/1440.jpg"));
        }

        @Test
        @DisplayName("대체 텍스트는 그 글의 연결에 적힌 값이다")
        void publicImages_described_hasAltOfLink() {
            // Given
            StoredFile file = linkPublic(GALLERY, uploadDescribed(600, 400));
            files.describe(POST, GALLERY, file.id(), new ImageDescription(AltState.DESCRIBED, "개회식 장면", "긴 설명"));

            // When
            List<PublicImage> images = files.publicImages(POST, GALLERY);

            // Then
            assertThat(images).singleElement()
                    .extracting(PublicImage::alt, PublicImage::longDescription)
                    .containsExactly("개회식 장면", "긴 설명");
        }

        @Test
        @DisplayName("장식용 이미지의 대체 텍스트는 빈 글자다")
        void publicImages_decorative_hasEmptyAlt() {
            // Given
            StoredFile file = linkPublic(GALLERY, uploadDescribed(600, 400));
            files.describe(POST, GALLERY, file.id(), ImageDescription.decorative());

            // When
            List<PublicImage> images = files.publicImages(POST, GALLERY);

            // Then
            assertThat(images).singleElement()
                    .extracting(PublicImage::alt)
                    .isEqualTo("");
        }

        @Test
        @DisplayName("기준점을 정하지 않았으면 null이다")
        void publicImages_noFocalPoint_isNull() {
            // Given
            linkPublic(GALLERY, uploadDescribed(600, 400));

            // When
            List<PublicImage> images = files.publicImages(POST, GALLERY);

            // Then
            assertThat(images.get(0)
                    .focalPoint()).isNull();
        }

        @Test
        @DisplayName("기준점은 0~1의 비율로 준다")
        void publicImages_withFocalPoint_hasRatio() {
            // Given
            StoredFile file = linkPublic(GALLERY, uploadDescribed(600, 400));
            files.setFocalPoint(POST, GALLERY, file.id(), new BigDecimal("0.8"), new BigDecimal("0.25"));

            // When
            List<PublicImage> images = files.publicImages(POST, GALLERY);

            // Then
            assertThat(images.get(0)
                    .focalPoint()).isEqualTo(new PublicImage.FocalPoint(0.8, 0.25));
        }

        @Test
        @DisplayName("설명이 정해지지 않은 이미지는 내보내지 않는다")
        void publicImages_undescribed_isExcluded() {
            // Given
            StoredFile file = testFiles.uploadImage("사진.jpg", TestImages.jpeg(600, 400), "content", null, null);
            files.link(POST, GALLERY, List.of(file.id()));

            // When
            List<PublicImage> images = files.publicImages(POST, GALLERY);

            // Then
            assertThat(images).isEmpty();
        }

        @Test
        @DisplayName("설명 요청 상태의 이미지는 내보내지 않는다")
        void publicImages_requested_isExcluded() {
            // Given
            StoredFile file = uploadDescribed(600, 400);
            files.link(POST, GALLERY, List.of(file.id()));
            files.describe(POST, GALLERY, file.id(), ImageDescription.requested());

            // When
            List<PublicImage> images = files.publicImages(POST, GALLERY);

            // Then
            assertThat(images).isEmpty();
        }

        @Test
        @DisplayName("문서는 이미지 목록에 들어가지 않는다")
        void publicImages_document_isExcluded() {
            // Given
            testFiles.uploadPublic(POST, GALLERY);

            // When
            List<PublicImage> images = files.publicImages(POST, GALLERY);

            // Then
            assertThat(images).isEmpty();
        }

        @Test
        @DisplayName("og 사본은 사본 목록에 넣지 않는다")
        void publicImages_coverWithOgVariant_excludesOg() {
            // Given
            linkPublic(TestFileFeatures.COVER, uploadDescribed(3000, 2000));

            // When
            List<PublicImage> images = files.publicImages(POST, TestFileFeatures.COVER);

            // Then
            assertThat(images.get(0)
                    .variants()).extracting(PublicImage.Variant::width)
                    .containsExactly(480, 960, 1440);
        }

        @Test
        @DisplayName("여러 글을 한 번에 읽으면 준 순서대로, 글마다의 결과가 하나씩 읽은 것과 같다")
        void publicImages_owners_sameAsEachOwner() {
            // Given
            Owner other = Owner.of(TestFileFeatures.ARCHIVE, 11);
            Owner empty = Owner.of(TestFileFeatures.POST, 12);
            StoredFile first = uploadDescribed(3000, 2000);
            StoredFile second = uploadDescribed(600, 400);
            files.setOwnerVisibility(POST, OwnerVisibility.PUBLIC);
            files.link(POST, GALLERY, List.of(second.id(), first.id()));
            files.setOwnerVisibility(other, OwnerVisibility.PUBLIC);
            files.link(other, GALLERY, List.of(first.id()));

            // When
            Map<Owner, List<PublicImage>> images = files.publicImages(List.of(empty, other, POST, other), GALLERY);

            // Then
            assertThat(images).containsExactly(Map.entry(empty, List.of()),
                    Map.entry(other, files.publicImages(other, GALLERY)),
                    Map.entry(POST, files.publicImages(POST, GALLERY)));
            assertThat(images.get(POST)).hasSize(2);
        }

        @Test
        @DisplayName("다른 자리와 설명이 정해지지 않은 이미지는 여러 글을 읽을 때도 내보내지 않는다")
        void publicImages_ownersOtherRoleOrUndescribed_isExcluded() {
            // Given
            files.link(POST, TestFileFeatures.COVER, List.of(uploadDescribed(600, 400).id()));
            StoredFile undescribed = testFiles.uploadImage("사진.jpg", TestImages.jpeg(600, 400), "content", null,
                    null);
            files.link(POST, GALLERY, List.of(undescribed.id()));

            // When
            Map<Owner, List<PublicImage>> images = files.publicImages(List.of(POST), GALLERY);

            // Then
            assertThat(images).containsExactly(Map.entry(POST, List.of()));
        }

        @Test
        @DisplayName("글을 하나도 주지 않으면 빈 결과다")
        void publicImages_noOwners_isEmpty() {
            // Given & When
            Map<Owner, List<PublicImage>> images = files.publicImages(List.of(), GALLERY);

            // Then
            assertThat(images).isEmpty();
        }
    }

    @Nested
    @DisplayName("link 테스트 (대표 이미지)")
    class LinkRepresentativeTest {

        @Test
        @DisplayName("대표 이미지 자리에 연결하면 커밋 뒤에 가운데 기준의 og 사본이 생긴다")
        void link_coverImage_createsCenteredOgVariant() {
            // Given
            StoredFile file = uploadDescribed(3000, 2000);

            // When
            files.link(POST, TestFileFeatures.COVER, List.of(file.id()));

            // Then
            assertThat(variantNames(file)).contains("og-500-500");
        }

        @Test
        @DisplayName("og 사본은 보관본에서 1200×630으로 만든다")
        void link_coverImage_rendersOgFromArchive() {
            // Given
            StoredFile file = uploadDescribed(3000, 2000);
            imaging.reset();

            // When
            files.link(POST, TestFileFeatures.COVER, List.of(file.id()));

            // Then
            assertThat(imaging.rendered()).containsExactly(ImageTransform.og(0.5, 0.5));
        }

        @Test
        @DisplayName("대표 이미지가 아닌 자리에 연결하면 og 사본을 만들지 않는다")
        void link_otherRole_doesNotCreateOg() {
            // Given
            StoredFile file = uploadDescribed(3000, 2000);

            // When
            files.link(POST, GALLERY, List.of(file.id()));

            // Then
            assertThat(variantNames(file)).containsExactly("480", "960", "1440");
        }

        @Test
        @DisplayName("imaging이 멈춰 있어도 대표 이미지 연결(글 저장)은 된다")
        void link_imagingDown_stillLinks() {
            // Given
            StoredFile file = uploadDescribed(3000, 2000);
            imaging.failWith(ImageProcessingException.Reason.UNAVAILABLE);

            // When
            files.link(POST, TestFileFeatures.COVER, List.of(file.id()));

            // Then
            assertThat(files.links(POST, TestFileFeatures.COVER)).hasSize(1);
        }

        @Test
        @DisplayName("imaging이 멈춰 만들지 못한 og 사본은 할 일로 남는다")
        void link_imagingDown_keepsOgJob() {
            // Given
            StoredFile file = uploadDescribed(3000, 2000);
            imaging.failWith(ImageProcessingException.Reason.UNAVAILABLE);

            // When
            files.link(POST, TestFileFeatures.COVER, List.of(file.id()));

            // Then
            assertThat(ogJobCount()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("setFocalPoint 테스트 (대표 이미지)")
    class SetFocalPointTest {

        @Test
        @DisplayName("대표 이미지의 기준점을 바꾸면 그 기준점의 og 사본이 생기고 옛 사본은 사라진다")
        void setFocalPoint_coverImage_replacesOgVariant() {
            // Given
            StoredFile file = uploadDescribed(3000, 2000);
            files.link(POST, TestFileFeatures.COVER, List.of(file.id()));

            // When
            files.setFocalPoint(POST, TestFileFeatures.COVER, file.id(), new BigDecimal("0.8"),
                    new BigDecimal("0.25"));

            // Then
            assertThat(variantNames(file)).contains("og-800-250")
                    .doesNotContain("og-500-500");
        }

        @Test
        @DisplayName("옛 og 사본의 파일은 저장소에서 지운다")
        void setFocalPoint_coverImage_deletesOldOgObject() {
            // Given
            StoredFile file = uploadDescribed(3000, 2000);
            files.link(POST, TestFileFeatures.COVER, List.of(file.id()));
            String oldKey = files.variants(file.id())
                    .stream()
                    .filter(variant -> variant.name()
                            .equals("og-500-500"))
                    .map(FileVariant::storageKey)
                    .findFirst()
                    .orElseThrow();

            // When
            files.setFocalPoint(POST, TestFileFeatures.COVER, file.id(), new BigDecimal("0.8"),
                    new BigDecimal("0.25"));

            // Then
            assertThat(FileTestSupport.db()
                    .sql("SELECT count(*) FROM kasl.file_variant WHERE storage_key = :key")
                    .param("key", oldKey)
                    .query(Integer.class)
                    .single() + FileTestSupport.purgeJobCount()).isZero();
        }
    }

    @Nested
    @DisplayName("runPending 테스트")
    class RunPendingTest {

        @Test
        @DisplayName("imaging이 돌아오면 1분 뒤의 재시도에서 og 사본을 만든다")
        void runPending_imagingBack_createsOgVariant() {
            // Given
            StoredFile file = uploadDescribed(3000, 2000);
            imaging.failWith(ImageProcessingException.Reason.UNAVAILABLE);
            files.link(POST, TestFileFeatures.COVER, List.of(file.id()));
            imaging.failWith(null);
            clock.advance(Duration.ofMinutes(1));

            // When
            ogJobs.runPending();

            // Then
            assertThat(variantNames(file)).contains("og-500-500");
        }

        @Test
        @DisplayName("다시 시도할 때가 되기 전에는 실행하지 않는다")
        void runPending_beforeRetryTime_doesNothing() {
            // Given
            StoredFile file = uploadDescribed(3000, 2000);
            imaging.failWith(ImageProcessingException.Reason.UNAVAILABLE);
            files.link(POST, TestFileFeatures.COVER, List.of(file.id()));
            imaging.failWith(null);
            clock.advance(Duration.ofSeconds(30));

            // When
            int made = ogJobs.runPending();

            // Then
            assertThat(made).isZero();
        }

        @Test
        @DisplayName("그 사이 파일이 지워졌으면 할 일도 사라진다")
        void runPending_fileDeleted_dropsJob() {
            // Given
            StoredFile file = uploadDescribed(3000, 2000);
            imaging.failWith(ImageProcessingException.Reason.UNAVAILABLE);
            files.link(POST, TestFileFeatures.COVER, List.of(file.id()));
            files.unlinkAll(POST);
            clock.advance(Duration.ofMinutes(1));

            // When
            ogJobs.runPending();

            // Then
            assertThat(ogJobCount()).isZero();
        }
    }

    @Nested
    @DisplayName("ogImage 테스트")
    class OgImageTest {

        @Test
        @DisplayName("og 사본이 있으면 그 주소와 크기를 준다")
        void ogImage_ogVariantExists_returnsCropped() {
            // Given
            StoredFile file = linkPublic(TestFileFeatures.COVER, uploadDescribed(3000, 2000));
            String directory = "/uploads/" + file.storageKey()
                    .substring(0, file.storageKey()
                            .lastIndexOf('/'));

            // When
            Optional<OgImage> og = files.ogImage(POST);

            // Then
            assertThat(og).contains(new OgImage(directory + "/og-500-500.jpg", 1200, 630, true, "행사장 전경"));
        }

        @Test
        @DisplayName("og 사본이 아직 없으면 폭이 1200에 가장 가까운 사본을 대신 준다(차이가 같으면 넓은 쪽)")
        void ogImage_ogVariantMissing_returnsNearestWidth() {
            // Given
            StoredFile uploaded = uploadDescribed(3000, 2000);
            imaging.failWith(ImageProcessingException.Reason.UNAVAILABLE);
            linkPublic(TestFileFeatures.COVER, uploaded);

            // When
            Optional<OgImage> og = files.ogImage(POST);

            // Then
            assertThat(og).get()
                    .extracting(OgImage::width, OgImage::cropped)
                    .containsExactly(1440, false);
        }

        @Test
        @DisplayName("대표 이미지 자리에 이미지가 없으면 빈 값이다")
        void ogImage_noCover_isEmpty() {
            // Given
            linkPublic(GALLERY, uploadDescribed(600, 400));

            // When
            Optional<OgImage> og = files.ogImage(POST);

            // Then
            assertThat(og).isEmpty();
        }

        @Test
        @DisplayName("대표 이미지 자리가 없는 종류의 글은 빈 값이다")
        void ogImage_ownerTypeWithoutRepresentativeRole_isEmpty() {
            // Given
            Owner archive = Owner.of(TestFileFeatures.ARCHIVE, 5);
            StoredFile file = uploadDescribed(600, 400);
            files.link(archive, TestFileFeatures.COVER, List.of(file.id()));

            // When
            Optional<OgImage> og = files.ogImage(archive);

            // Then
            assertThat(og).isEmpty();
        }
    }

    @Nested
    @DisplayName("variantName 테스트")
    class VariantNameTest {

        @Test
        @DisplayName("기준점을 천분율로 적는다")
        void variantName_focalPoint_usesPermille() {
            // Given
            BigDecimal x = new BigDecimal("0.125");
            BigDecimal y = new BigDecimal("1");

            // When
            String name = OgImageJobs.variantName(x, y);

            // Then
            assertThat(name).isEqualTo("og-125-1000");
        }

        @Test
        @DisplayName("기준점이 없으면 가운데다")
        void variantName_noFocalPoint_isCenter() {
            // Given & When
            String name = OgImageJobs.variantName(null, null);

            // Then
            assertThat(name).isEqualTo("og-500-500");
        }
    }
}
