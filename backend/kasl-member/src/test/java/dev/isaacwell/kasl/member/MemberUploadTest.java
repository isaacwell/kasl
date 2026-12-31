package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.files.AltState;
import dev.isaacwell.kasl.files.FileLink;
import dev.isaacwell.kasl.files.ImageDescriptionRequest;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestImages;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * 회원 업로드: 이미지 올리기, 파일 하나의 한도, 회원당 총 용량, 남의 파일 붙이기 거부.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = {"kasl.member.upload.enabled=true",
        "kasl.member.upload.image-max-size=200KB", "kasl.member.upload.quota=1MB",
        // 총 용량 테스트는 한도에 닿을 때까지 여러 번 올린다. 횟수 제한은 MemberUploadRateLimitTest가 본다.
        "kasl.member.upload.rate.member-per-minute=10000", "kasl.member.upload.rate.ip-per-minute=10000"})
class MemberUploadTest {

    private static final String IMAGES = "/api/member/uploads/images";

    private static final String USAGE = "/api/member/uploads/usage";

    private static final long QUOTA = 1024L * 1024L;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MemberUploads uploads;

    @Autowired
    private StoredFileOperations files;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private AdminBrowser createMember(String name) {
        return MemberFixtures.activeMember(admins, mails, MemberFixtures.email(name), "회원 " + name);
    }

    private static MockHttpServletResponse upload(AdminBrowser browser, byte[] content, String slot) {
        return browser.perform(multipart(IMAGES).file(new MockMultipartFile("file", "사진.jpg", "image/jpeg", content))
                .param("slot", slot));
    }

    private static MemberPrincipal createPrincipal(String name) {
        return new MemberPrincipal(MemberFixtures.memberId(MemberFixtures.email(name)), "회원", Locale.KOREAN, 0L,
                Instant.EPOCH, Instant.EPOCH, false);
    }

    private static long usedBytes(AdminBrowser browser) {
        return browser.json(browser.get(USAGE))
                .get("usedBytes")
                .asLong();
    }

    @Nested
    @DisplayName("uploadImage 테스트")
    class UploadImageTest {

        @Test
        @DisplayName("회원이 이미지를 올리면 201이고 파일 id와 늘어난 사용량이 온다")
        void uploadImage_asMember_returnsFileAndUsage() {
            // Given
            AdminBrowser member = createMember("upload");

            // When
            MockHttpServletResponse response = upload(member, TestImages.jpeg(320, 240), "content");

            // Then
            JsonNode uploaded = member.json(response);
            assertThat(List.of(response.getStatus() == 201, !uploaded.get("fileId")
                    .asString()
                    .isBlank(),
                    uploaded.get("usedBytes")
                            .asLong() > 0,
                    uploaded.get("quotaBytes")
                            .asLong() == QUOTA))
                    .containsOnly(true);
        }

        @Test
        @DisplayName("올린 파일은 관리자가 올린 사람으로 적히지 않고 회원의 업로드 기록에 남는다")
        void uploadImage_asMember_recordsMemberUpload() {
            // Given
            AdminBrowser member = createMember("record");

            // When
            String fileId = member.json(upload(member, TestImages.jpeg(320, 240), "content"))
                    .get("fileId")
                    .asString();

            // Then
            Long owner = MemberFixtures.superuser()
                    .sql("""
                            SELECT u.member_id FROM kasl.member_upload u
                              JOIN kasl.file f ON f.public_id = u.file_public_id
                             WHERE u.file_public_id = :fileId AND f.uploaded_by IS NULL
                            """)
                    .param("fileId", fileId)
                    .query(Long.class)
                    .single();
            assertThat(owner).isEqualTo(MemberFixtures.memberId(MemberFixtures.email("record")));
        }

        @Test
        @DisplayName("로그인하지 않으면 올릴 수 없다(401)")
        void uploadImage_withoutLogin_isUnauthorized() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = upload(visitor, TestImages.jpeg(320, 240), "content");

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("파일 하나의 한도를 넘는 파일은 413 overLimit이고 사용량이 늘지 않는다")
        void uploadImage_overMaxFileSize_isRejected() {
            // Given
            AdminBrowser member = createMember("big");
            byte[] image = TestImages.jpeg(320, 240);
            byte[] padded = Arrays.copyOf(image, 200 * 1024 + 1);

            // When
            MockHttpServletResponse response = upload(member, padded, "content");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), member.json(response)
                    .get("code")
                    .asString(), Long.toString(usedBytes(member)))).containsExactly("413", "overLimit", "0");
        }

        @Test
        @DisplayName("회원에게 열지 않은 슬롯으로는 올릴 수 없다(400, 필드 slot)")
        void uploadImage_slotNotOpenToMembers_isBadRequest() {
            // Given
            AdminBrowser member = createMember("slot");

            // When
            MockHttpServletResponse response = upload(member, TestImages.jpeg(320, 240), "hero");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), member.json(response)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString())).containsExactly("400", "slot");
        }

        @Test
        @DisplayName("회원당 총 용량을 넘기는 올리기는 413 upload-quota-exceeded이고 사용량은 한도를 넘지 않는다")
        void uploadImage_beyondQuota_isRejectedAndUsageStaysWithinQuota() {
            // Given
            AdminBrowser member = createMember("quota");
            byte[] image = TestImages.jpeg(640, 480);
            MockHttpServletResponse response = upload(member, image, "content");
            for (int attempt = 0; attempt < 2000 && response.getStatus() == 201; attempt++) {
                // When
                response = upload(member, image, "content");
            }

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), member.json(response)
                    .get("code")
                    .asString(), Boolean.toString(usedBytes(member) <= QUOTA)))
                    .containsExactly("413", "upload-quota-exceeded", "true");
        }

        @Test
        @DisplayName("글에 붙이지 않은 파일이 지워지면 사용량에서 빠진다")
        void uploadImage_thenFileDeleted_freesUsage() {
            // Given
            AdminBrowser member = createMember("free");
            String fileId = member.json(upload(member, TestImages.jpeg(320, 240), "content"))
                    .get("fileId")
                    .asString();

            // When
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> files.deleteTemporary(fileId));

            // Then
            assertThat(usedBytes(member)).isZero();
        }
    }

    @Nested
    @DisplayName("requireLinkable 테스트")
    class RequireLinkableTest {

        @Test
        @DisplayName("자기가 올린 파일은 글에 붙일 수 있다")
        void requireLinkable_ownFile_passes() {
            // Given
            AdminBrowser member = createMember("own");
            String fileId = member.json(upload(member, TestImages.jpeg(320, 240), "content"))
                    .get("fileId")
                    .asString();
            MemberPrincipal principal = createPrincipal("own");

            // When
            uploads.requireLinkable(principal, List.of(fileId));

            // Then
            assertThat(uploads.usage(principal.id())
                    .usedBytes()).isPositive();
        }

        @Test
        @DisplayName("다른 회원이 올린 파일은 글에 붙일 수 없다")
        void requireLinkable_fileOfOtherMember_isRejected() {
            // Given
            AdminBrowser owner = createMember("owner");
            String fileId = owner.json(upload(owner, TestImages.jpeg(320, 240), "content"))
                    .get("fileId")
                    .asString();
            createMember("thief");
            MemberPrincipal thief = createPrincipal("thief");

            // When, Then
            assertThatThrownBy(() -> uploads.requireLinkable(thief, List.of(fileId)))
                    .isInstanceOf(InvalidInputException.class);
        }
    }

    @Nested
    @DisplayName("saveImages 테스트")
    class SaveImagesTest {

        private static final Owner OWNER = Owner.of(MemberTestApplication.MEMBER_BODY, 7L);

        private void save(MemberPrincipal member, ImageDescriptionRequest... images) {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> uploads.saveImages(member, OWNER,
                    "cover", "cover", List.of(images)));
        }

        @AfterEach
        void unlink() {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> files.unlinkAll(OWNER));
        }

        @Test
        @DisplayName("자기가 올린 이미지를 글에 붙이고 대체 텍스트를 저장하며, 빈 목록이면 자리를 비운다")
        void saveImages_ownImage_linksWithDescription() {
            // Given
            AdminBrowser member = createMember("cover");
            String fileId = member.json(upload(member, TestImages.jpeg(320, 240), "content"))
                    .get("fileId")
                    .asString();
            MemberPrincipal principal = createPrincipal("cover");

            // When
            save(principal, new ImageDescriptionRequest(fileId, AltState.DESCRIBED, "강가를 걷는 회원들", null));
            List<FileLink> saved = files.links(OWNER, "cover");
            save(principal);

            // Then
            assertThat(saved).singleElement()
                    .extracting(link -> link.file()
                            .id(), FileLink::altText)
                    .containsExactly(fileId, "강가를 걷는 회원들");
            assertThat(files.links(OWNER, "cover")).isEmpty();
        }

        @Test
        @DisplayName("다른 회원이 올린 이미지는 요청의 필드 이름으로 거부한다")
        void saveImages_imageOfOtherMember_isRejected() {
            // Given
            AdminBrowser owner = createMember("cover-owner");
            String fileId = owner.json(upload(owner, TestImages.jpeg(320, 240), "content"))
                    .get("fileId")
                    .asString();
            createMember("cover-thief");
            MemberPrincipal thief = createPrincipal("cover-thief");

            // When, Then
            assertThatThrownBy(() -> save(thief, new ImageDescriptionRequest(fileId, AltState.DECORATIVE, null, null)))
                    .isInstanceOfSatisfying(InvalidInputException.class, error -> assertThat(error.fieldMessages())
                            .singleElement()
                            .extracting(field -> field.field())
                            .isEqualTo("cover"));
        }

        @Test
        @DisplayName("관리자의 절차인 설명 요청과 빈 대체 텍스트는 받지 않는다")
        void saveImages_withoutDescription_isRejected() {
            // Given
            AdminBrowser member = createMember("cover-alt");
            String fileId = member.json(upload(member, TestImages.jpeg(320, 240), "content"))
                    .get("fileId")
                    .asString();
            MemberPrincipal principal = createPrincipal("cover-alt");

            // When, Then
            assertThatThrownBy(() -> save(principal, new ImageDescriptionRequest(fileId, AltState.REQUESTED, null,
                    null))).isInstanceOf(InvalidInputException.class);
            assertThatThrownBy(() -> save(principal, new ImageDescriptionRequest(fileId, AltState.DESCRIBED, " ",
                    null))).isInstanceOf(InvalidInputException.class);
        }
    }

    @Nested
    @DisplayName("usage 테스트")
    class UsageTest {

        @Test
        @DisplayName("사용량 응답에 한도와 회원에게 연 슬롯이 실린다")
        void usage_asMember_carriesLimitsAndSlots() {
            // Given
            AdminBrowser member = createMember("usage");

            // When
            JsonNode usage = member.json(member.get(USAGE));

            // Then
            assertThat(List.of(usage.get("enabled")
                    .asString(),
                    usage.get("quotaBytes")
                            .asString(),
                    usage.get("maxFileBytes")
                            .asString(),
                    usage.get("slots")
                            .toString()))
                    .containsExactly("true", Long.toString(QUOTA), Long.toString(200L * 1024L), "[\"content\"]");
            assertThat(usage.get("imageSlots")
                    .get(0)
                    .get("name")
                    .asString()).isEqualTo("content");
            assertThat(usage.get("imageSlots")
                    .get(0)
                    .get("storeWidth")
                    .asInt()).isPositive();
        }
    }
}
