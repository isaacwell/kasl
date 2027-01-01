package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.testapp.TestAdminFeatures;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestFileFeatures;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

/**
 * 자리마다 받을 문서의 형식과 크기: 올릴 때 화면이 보낸 자리와 권한을 확인하고, 연결할 때 연결하는 자리를 다시 확인한다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class DocumentRuleApiTest {

    private static final String DOCUMENTS = "/api/admin/files/documents";

    private static final Owner POST = Owner.of(TestFileFeatures.POST, 71);

    private static final Owner OTHER_POST = Owner.of(TestFileFeatures.POST, 72);

    private static final String ATTACHMENT = "attachment";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private StoredFiles files;

    @Autowired
    private TestFiles testFiles;

    @BeforeEach
    void cleanUp() {
        FileTestSupport.cleanUp();
    }

    private AdminBrowser editor() {
        return admins.loginWith(TestAdminFeatures.MENU + ":VIEW", TestAdminFeatures.MENU + ":UPDATE");
    }

    private static byte[] createZip() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("a.txt"));
            zip.write('a');
            zip.closeEntry();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return bytes.toByteArray();
    }

    private static MockHttpServletResponse upload(AdminBrowser browser, String name, byte[] content,
            @Nullable String ownerType, @Nullable String role) {
        MockMultipartHttpServletRequestBuilder request = multipart(DOCUMENTS)
                .file(new MockMultipartFile("file", name, null, content));
        if (ownerType != null) {
            request.param("ownerType", ownerType);
        }
        if (role != null) {
            request.param("role", role);
        }
        return browser.perform(request);
    }

    private String uploadBundle(AdminBrowser browser) {
        MockHttpServletResponse response = upload(browser, "자료.zip", createZip(), TestFileFeatures.POST,
                TestFileFeatures.BUNDLE);
        return browser.json(response)
                .get("fileId")
                .asString();
    }

    private static List<String> statusAndDetail(AdminBrowser browser, MockHttpServletResponse response) {
        return List.of(String.valueOf(response.getStatus()), browser.json(response)
                .get("detail")
                .asString());
    }

    @Nested
    @DisplayName("POST /api/admin/files/documents의 자리 테스트")
    class UploadTest {

        @Test
        @DisplayName("전체에서 ZIP을 받지 않아도 ZIP을 허용한 자리에는 올릴 수 있다")
        void upload_zipToAllowedPlace_returnsCreated() {
            // Given
            AdminBrowser browser = editor();

            // When
            MockHttpServletResponse response = upload(browser, "자료.zip", createZip(), TestFileFeatures.POST,
                    TestFileFeatures.BUNDLE);

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
        }

        @Test
        @DisplayName("자리를 보내지 않으면 사이트 전체의 설정대로 ZIP을 거부한다")
        void upload_zipWithoutPlace_returnsUnsupported() {
            // Given
            AdminBrowser browser = editor();

            // When
            MockHttpServletResponse response = upload(browser, "자료.zip", createZip(), null, null);

            // Then
            assertThat(response.getStatus()).isEqualTo(415);
        }

        @Test
        @DisplayName("전체에서 받는 형식이라도 그 자리의 형식이 아니면 거부하고 받을 형식을 알린다")
        void upload_typeNotInRule_returnsUnsupportedWithTypes() {
            // Given
            AdminBrowser browser = editor();

            // When
            MockHttpServletResponse response = upload(browser, "안내.txt", new byte[]{'a'}, TestFileFeatures.POST,
                    TestFileFeatures.BUNDLE);

            // Then
            assertThat(statusAndDetail(browser, response)).containsExactly("415",
                    "업로드할 수 없는 형식의 파일입니다. PDF, ZIP 파일만 업로드할 수 있습니다.");
        }

        @Test
        @DisplayName("그 자리의 크기 한도를 넘으면 거부하고 한도를 알린다")
        void upload_overRuleMaxSize_returnsTooLargeWithLimit() {
            // Given
            AdminBrowser browser = editor();
            byte[] content = Arrays.copyOf(testFiles.pdf(), (int) TestFileFeatures.BUNDLE_MAX_SIZE.toBytes() + 1);

            // When
            MockHttpServletResponse response = upload(browser, "안내문.pdf", content, TestFileFeatures.POST,
                    TestFileFeatures.BUNDLE);

            // Then
            assertThat(statusAndDetail(browser, response)).containsExactly("413",
                    "파일이 너무 큽니다. 16KB 이하로 줄여 다시 업로드해 주세요.");
        }

        @Test
        @DisplayName("그 메뉴를 보기만 하는 관리자는 자리를 정해 올릴 수 없다")
        void upload_viewOnlyAdmin_returnsForbidden() {
            // Given
            AdminBrowser viewer = admins.loginWith(TestAdminFeatures.MENU + ":VIEW");

            // When
            MockHttpServletResponse response = upload(viewer, "자료.zip", createZip(), TestFileFeatures.POST,
                    TestFileFeatures.BUNDLE);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("규칙이 없는 자리를 보내면 전체 설정으로 올리지 않고 400으로 거부한다")
        void upload_unknownPlace_returnsBadRequest() {
            // Given
            AdminBrowser browser = editor();

            // When
            MockHttpServletResponse response = upload(browser, "안내문.pdf", testFiles.pdf(), TestFileFeatures.POST,
                    "bundel");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("글의 종류와 자리 가운데 하나만 보내면 400으로 거부한다")
        void upload_onlyRole_returnsBadRequest() {
            // Given
            AdminBrowser browser = editor();

            // When
            MockHttpServletResponse response = upload(browser, "안내문.pdf", testFiles.pdf(), null,
                    TestFileFeatures.BUNDLE);

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }
    }

    @Nested
    @DisplayName("GET /api/admin/document-rules 테스트")
    class RulesTest {

        @Test
        @DisplayName("규칙을 등록한 자리의 확장자와 크기를 돌려준다")
        void rules_registered_returnsExtensionsAndMaxBytes() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            MockHttpServletResponse response = browser.get("/api/admin/document-rules");

            // Then
            assertThat(browser.json(response)
                    .toString()).isEqualTo(
                            """
                                    {"rules":[{"ownerType":"test-post","role":"bundle","extensions":["pdf","zip"],"maxBytes":16384}]}""");
        }
    }

    @Nested
    @DisplayName("link의 자리 확인 테스트")
    class LinkTest {

        @Test
        @DisplayName("ZIP을 허용한 자리에 올린 ZIP을 그 자리에 연결할 수 있다")
        void link_zipToAllowedPlace_links() {
            // Given
            String fileId = uploadBundle(editor());

            // When
            files.link(POST, TestFileFeatures.BUNDLE, List.of(fileId));

            // Then
            assertThat(files.links(POST, TestFileFeatures.BUNDLE)).hasSize(1);
        }

        @Test
        @DisplayName("ZIP을 허용한 자리에 올린 ZIP을 일반 첨부로 연결하지 못한다")
        void link_zipToOrdinaryPlace_throwsInvalidInput() {
            // Given
            String fileId = uploadBundle(editor());

            // When & Then
            assertThatThrownBy(() -> files.link(POST, ATTACHMENT, List.of(fileId)))
                    .isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("허용한 자리에 연결한 뒤에도 그 ZIP을 일반 첨부로 연결하지 못한다")
        void link_linkedZipToOrdinaryPlace_throwsInvalidInput() {
            // Given
            String fileId = uploadBundle(editor());
            files.link(POST, TestFileFeatures.BUNDLE, List.of(fileId));

            // When & Then
            assertThatThrownBy(() -> files.link(POST, ATTACHMENT, List.of(fileId)))
                    .isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("일반 첨부로 올린 문서도 그 자리의 형식이 아니면 연결하지 못한다")
        void link_typeNotInRule_throwsInvalidInput() {
            // Given
            StoredFile text = testFiles.uploadDocument("안내.txt", new byte[]{'a'}, null);

            // When & Then
            assertThatThrownBy(() -> files.link(POST, TestFileFeatures.BUNDLE, List.of(text.id())))
                    .isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("일반 첨부로 올린 큰 문서는 그 자리의 크기 한도를 넘으면 연결하지 못한다")
        void link_overRuleMaxSize_throwsInvalidInput() {
            // Given
            byte[] content = Arrays.copyOf(testFiles.pdf(), (int) TestFileFeatures.BUNDLE_MAX_SIZE.toBytes() + 1);
            StoredFile large = testFiles.uploadDocument("안내문.pdf", content, null);

            // When & Then
            assertThatThrownBy(() -> files.link(POST, TestFileFeatures.BUNDLE, List.of(large.id())))
                    .isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("전체에서 ZIP을 받던 때 일반 첨부로 연결한 ZIP은 설정을 좁힌 뒤에도 번역 글의 같은 자리에 연결할 수 있다")
        void link_zipAlreadyUsedAtSamePlace_links() {
            // Given
            String fileId = uploadBundle(editor());
            files.link(POST, TestFileFeatures.BUNDLE, List.of(fileId));
            FileTestSupport.db()
                    .sql("UPDATE kasl.file_link SET role = :role WHERE owner_type = :ownerType AND owner_id = :ownerId")
                    .param("role", ATTACHMENT)
                    .param("ownerType", POST.type())
                    .param("ownerId", POST.id())
                    .update();

            // When
            files.link(OTHER_POST, ATTACHMENT, List.of(fileId));

            // Then
            assertThat(files.links(OTHER_POST, ATTACHMENT)).hasSize(1);
        }
    }
}
