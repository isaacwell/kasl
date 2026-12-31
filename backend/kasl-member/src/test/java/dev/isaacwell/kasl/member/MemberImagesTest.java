package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.files.AltState;
import dev.isaacwell.kasl.files.ImageDescriptionRequest;
import dev.isaacwell.kasl.files.ImageDescriptionView;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.OwnerVisibility;
import dev.isaacwell.kasl.files.PublicImage;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestImages;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;

/**
 * 회원이 본문 밖에 붙이는 이미지: 자리마다 다른 설명, 남의 이미지와 설명 없는 이미지의 거부, 파일 id로 찾는 공개 이미지.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = "kasl.member.upload.enabled=true")
class MemberImagesTest {

    private static final Owner OWNER = Owner.of(MemberTestApplication.MEMBER_BODY, 2L);

    private static final String COVER = "cover";

    private static final String PHOTO = "photo";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MemberImages images;

    @Autowired
    private StoredFiles files;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.superuser()
                .sql("DELETE FROM kasl.file_link WHERE owner_type = :type")
                .param("type", MemberTestApplication.MEMBER_BODY)
                .update();
        MemberFixtures.cleanUp(mails, admins);
    }

    private AdminBrowser createMember(String name) {
        return MemberFixtures.activeMember(admins, mails, MemberFixtures.email(name), "회원 " + name);
    }

    private static MemberPrincipal principal(String name) {
        return new MemberPrincipal(MemberFixtures.memberId(MemberFixtures.email(name)), "회원", Locale.KOREAN, 0L,
                Instant.EPOCH, Instant.EPOCH, false);
    }

    private static String upload(AdminBrowser browser) {
        MockHttpServletResponse response = browser.perform(multipart("/api/member/uploads/images").file(
                new MockMultipartFile("file", "행사.jpg", "image/jpeg", TestImages.jpeg(320, 240)))
                .param("slot", "content"));
        return browser.json(response)
                .get("fileId")
                .asString();
    }

    private static ImageDescriptionRequest described(String fileId, String alt) {
        return new ImageDescriptionRequest(fileId, AltState.DESCRIBED, alt, null);
    }

    private static void assertRejected(Runnable save, String messageKey) {
        assertThatThrownBy(save::run).isInstanceOfSatisfying(InvalidInputException.class, error -> assertThat(error
                .fieldMessages()).singleElement()
                .satisfies(field -> {
                    assertThat(field.field()).isEqualTo("photos");
                    assertThat(field.messageKey()).isEqualTo(messageKey);
                }));
    }

    @Nested
    @DisplayName("save 테스트")
    class SaveTest {

        @Test
        @DisplayName("같은 사진을 두 자리에 붙이면 설명을 자리마다 따로 저장하고 감사 로그에 파일 이름을 남기지 않는다")
        void save_sameImageInTwoRoles_keepsDescriptionPerRole() {
            // Given
            String fileId = upload(createMember("writer"));

            // When
            images.save(principal("writer"), OWNER, COVER, "cover", List.of(described(fileId, "행사장 입구의 현수막")));
            images.save(principal("writer"), OWNER, PHOTO, "photos", List.of(described(fileId, "현수막 앞에 모인 회원들")));

            // Then
            assertThat(images.forEdit(OWNER, COVER)).extracting(ImageDescriptionView::alt)
                    .containsExactly("행사장 입구의 현수막");
            assertThat(images.forEdit(OWNER, PHOTO)).extracting(ImageDescriptionView::alt)
                    .containsExactly("현수막 앞에 모인 회원들");
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'file.description.change'")
                    .query(Long.class)
                    .single()).isZero();
        }

        @Test
        @DisplayName("다른 회원이 올린 이미지와 없는 이미지는 같은 문구로 거부한다")
        void save_imageOfOtherMember_isRejectedLikeUnknown() {
            // Given
            String fileId = upload(createMember("owner"));
            createMember("thief");
            MemberPrincipal thief = principal("thief");

            // When, Then
            assertRejected(() -> images.save(thief, OWNER, PHOTO, "photos", List.of(described(fileId, "설명"))),
                    "kasl.files.error.unknown-file");
            assertRejected(() -> images.save(thief, OWNER, PHOTO, "photos", List.of(described(
                    "0123456789abcdefghijkl", "설명"))), "kasl.files.error.unknown-file");
        }

        @Test
        @DisplayName("이미 붙어 있는 다른 회원의 이미지는 유지한 채 설명을 수정할 수 있다")
        void save_existingImageOfOtherMember_isKept() {
            // Given
            String fileId = upload(createMember("owner"));
            images.save(principal("owner"), OWNER, PHOTO, "photos", List.of(described(fileId, "처음 설명")));
            createMember("colleague");

            // When
            images.save(principal("colleague"), OWNER, PHOTO, "photos", List.of(described(fileId, "수정한 설명")));

            // Then
            assertThat(images.forEdit(OWNER, PHOTO)).extracting(ImageDescriptionView::alt)
                    .containsExactly("수정한 설명");
        }

        @Test
        @DisplayName("설명 요청과 빈 대체 텍스트는 거부하고 장식용은 받는다")
        void save_imageWithoutDescription_isRejected() {
            // Given
            String fileId = upload(createMember("writer"));
            MemberPrincipal writer = principal("writer");

            // When, Then
            assertRejected(() -> images.save(writer, OWNER, PHOTO, "photos", List.of(new ImageDescriptionRequest(
                    fileId, AltState.REQUESTED, null, null))), "kasl.html.error.image-description-required-member");
            assertRejected(() -> images.save(writer, OWNER, PHOTO, "photos", List.of(described(fileId, " "))),
                    "kasl.html.error.alt-required");
            images.save(writer, OWNER, PHOTO, "photos", List.of(new ImageDescriptionRequest(fileId,
                    AltState.DECORATIVE, null, null)));
            assertThat(images.forEdit(OWNER, PHOTO)).extracting(ImageDescriptionView::altState)
                    .containsExactly(AltState.DECORATIVE);
        }

        @Test
        @DisplayName("본문의 자리는 본문과 함께 저장해야 하므로 받지 않는다")
        void save_bodyRole_isRejected() {
            // Given
            createMember("writer");

            // When, Then
            assertThatIllegalArgumentException().isThrownBy(() -> images.save(principal("writer"), OWNER,
                    StoredFiles.BODY_ROLE, "photos", List.of()));
        }
    }

    @Nested
    @DisplayName("forEdit 테스트")
    class ForEditTest {

        @Test
        @DisplayName("설명 없이 연결한 이미지도 설명이 필요한 상태로 순서대로 돌려준다")
        void forEdit_linkedWithoutDescription_isIncluded() {
            // Given
            AdminBrowser browser = createMember("writer");
            String plain = upload(browser);
            String described = upload(browser);
            files.link(OWNER, PHOTO, List.of(described));
            images.save(principal("writer"), OWNER, PHOTO, "photos", List.of(described(described, "강가")));
            files.link(OWNER, PHOTO, List.of(plain, described));

            // When
            List<ImageDescriptionView> found = images.forEdit(OWNER, PHOTO);

            // Then
            assertThat(found).extracting(ImageDescriptionView::fileId, ImageDescriptionView::altState)
                    .containsExactly(tuple(plain, AltState.REQUESTED), tuple(described, AltState.DESCRIBED));
        }

        @Test
        @DisplayName("빈 목록을 저장하면 자리를 비운다")
        void forEdit_afterSavingEmptyList_isEmpty() {
            // Given
            String fileId = upload(createMember("writer"));
            images.save(principal("writer"), OWNER, COVER, "cover", List.of(described(fileId, "강가")));

            // When
            images.save(principal("writer"), OWNER, COVER, "cover", List.of());

            // Then
            assertThat(images.forEdit(OWNER, COVER)).isEmpty();
        }
    }

    @Nested
    @DisplayName("publicImagesByFile 테스트")
    class PublicImagesByFileTest {

        @Test
        @DisplayName("연결한 순서대로 파일 id와 이미지를 돌려주고 격리한 이미지는 제외한다")
        void publicImagesByFile_linkedImages_keepsOrderWithoutQuarantined() {
            // Given
            AdminBrowser browser = createMember("writer");
            String first = upload(browser);
            String second = upload(browser);
            String third = upload(browser);
            files.setOwnerVisibility(OWNER, OwnerVisibility.PUBLIC);
            images.save(principal("writer"), OWNER, PHOTO, "photos", List.of(described(third, "셋째"), described(first,
                    "첫째"), described(second, "둘째")));
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.file SET quarantined_at = now(), visibility = 'PRIVATE' WHERE public_id = :id")
                    .param("id", first)
                    .update();

            // When
            Map<String, PublicImage> found = files.publicImagesByFile(OWNER, PHOTO);

            // Then
            assertThat(found.keySet()).containsExactly(third, second);
            assertThat(found.values()).containsExactlyElementsOf(files.publicImages(OWNER, PHOTO))
                    .extracting(PublicImage::alt)
                    .containsExactly("셋째", "둘째");
        }
    }
}
