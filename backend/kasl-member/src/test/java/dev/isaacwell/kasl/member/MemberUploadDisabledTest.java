package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestImages;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;

/**
 * 회원 업로드를 켜지 않은 사이트(기본값): 올리기는 없는 주소처럼 답한다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberUploadDisabledTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    @Nested
    @DisplayName("uploadImage 테스트")
    class UploadImageTest {

        @Test
        @DisplayName("회원 업로드를 켜지 않은 사이트에서는 로그인한 회원의 올리기도 404다")
        void uploadImage_uploadDisabled_isNotFound() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("off"), "회원");

            // When
            MockHttpServletResponse response = member.perform(multipart("/api/member/uploads/images")
                    .file(new MockMultipartFile("file", "사진.jpg", "image/jpeg", TestImages.jpeg(320, 240)))
                    .param("slot", "content"));

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("uploadDocument 테스트")
    class UploadDocumentTest {

        @Test
        @DisplayName("문서 업로드를 활성화하지 않은 사이트에서는 404이고, 사용량의 문서 한도는 비어 있다")
        void uploadDocument_documentsDisabled_isNotFound() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("off-doc"), "회원");

            // When
            MockHttpServletResponse response = member.perform(multipart("/api/member/uploads/documents")
                    .file(new MockMultipartFile("file", "회의록.txt", "text/plain", new byte[]{'a'})));

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(member.json(member.get("/api/member/uploads/usage"))
                    .get("documents")
                    .isNull()).isTrue();
        }
    }
}
