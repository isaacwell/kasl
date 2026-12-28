package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import dev.isaacwell.kasl.files.internal.FileAuditAction;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.FakeMalwareScanner;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestFileFeatures;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.NoSuchFileException;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

/**
 * 파일의 관리자 API: 문서 올리기, 상태, 미리보기용 서명 주소, 임시 파일 삭제. 실제 로그인한 관리자로 부른다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class AdminFileApiTest {

    private static final String DOCUMENTS = "/api/admin/files/documents";

    private static final Owner POST = Owner.of(TestFileFeatures.POST, 21);

    private static final Owner ARCHIVE = Owner.of(TestFileFeatures.ARCHIVE, 22);

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StoredFiles files;

    @Autowired
    private FileQuarantine quarantine;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private FakeMalwareScanner scanner;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        FileTestSupport.cleanUp();
        clock.reset();
        scanner.reset();
    }

    private MockHttpServletResponse upload(AdminBrowser browser, String name, byte[] content) {
        return browser.perform(multipart(DOCUMENTS).file(new MockMultipartFile("file", name, "text/html", content)));
    }

    private String uploadedId(AdminBrowser browser) {
        MockHttpServletResponse response = upload(browser, "안내문.pdf", testFiles.pdf());
        return browser.json(response)
                .get("fileId")
                .asString();
    }

    private static byte[] createEicarDocument() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.writeBytes("%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII));
        bytes.writeBytes(FakeMalwareScanner.eicar());
        return bytes.toByteArray();
    }

    /** Tomcat이 받아 둔 파트 파일을 서버 백신이 지운 파트: 열면 NoSuchFileException이다. */
    private static MockMultipartFile createRemovedPart() {
        return new MockMultipartFile("file", "안내문.pdf", "application/pdf", "%PDF-1.7\n".getBytes(
                StandardCharsets.US_ASCII)) {

            @Override
            public InputStream getInputStream() throws IOException {
                throw new NoSuchFileException("upload_0001.tmp");
            }
        };
    }

    private static List<String> statuses(JsonNode body) {
        List<String> statuses = new ArrayList<>();
        for (JsonNode status : body.get("statuses")) {
            statuses.add(status.asString());
        }
        return statuses;
    }

    @Nested
    @DisplayName("POST /api/admin/files/documents 테스트")
    class UploadDocumentTest {

        @Test
        @DisplayName("메뉴 권한이 없는 관리자도 로그인만 했으면 문서를 올릴 수 있다")
        void upload_cleanPdf_returnsCreatedWithFileId() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            MockHttpServletResponse response = upload(browser, "안내문.pdf", testFiles.pdf());

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("name")
                    .asString())).containsExactly("201", "안내문.pdf");
        }

        @Test
        @DisplayName("올린 파일에는 올린 관리자가 기록된다")
        void upload_cleanPdf_recordsUploader() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            String fileId = uploadedId(browser);

            // Then
            assertThat(files.find(fileId)).get()
                    .extracting(StoredFile::uploadedBy)
                    .isEqualTo(browser.admin()
                            .id());
        }

        @Test
        @DisplayName("내용 형식은 요청이 보낸 값(text/html)이 아니라 서버가 정한 값으로 저장한다")
        void upload_withForgedContentType_storesServerDecidedType() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            String fileId = uploadedId(browser);

            // Then
            assertThat(files.find(fileId)).get()
                    .extracting(StoredFile::contentType)
                    .isEqualTo("application/pdf");
        }

        @Test
        @DisplayName("EICAR 테스트 문자열이 든 파일은 422와 code blocked로 거부한다")
        void upload_eicar_returnsBlocked() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            MockHttpServletResponse response = upload(browser, "안내문.pdf", createEicarDocument());

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("code")
                    .asString(),
                    browser.json(response)
                            .get("detail")
                            .asString()))
                    .containsExactly("422", "blocked", "보안 검사에서 차단된 파일입니다.");
        }

        @Test
        @DisplayName("받아 둔 파트 파일을 서버 백신이 지워 읽지 못하면 500이 아니라 422 blocked로 거부한다")
        void upload_partRemovedByHostAntivirus_returnsBlocked() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            MockHttpServletResponse response = browser.perform(multipart(DOCUMENTS).file(createRemovedPart()));

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("code")
                    .asString())).containsExactly("422", "blocked");
        }

        @Test
        @DisplayName("서버 백신이 막은 파트는 감사 로그에 서버 백신과 원인으로 남는다")
        void upload_partRemovedByHostAntivirus_recordsAudit() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            browser.perform(multipart(DOCUMENTS).file(createRemovedPart()));

            // Then
            assertThat(List.of(FileTestSupport.auditDetails(FileAuditAction.UPLOAD_BLOCKED, "detected_by"),
                    FileTestSupport.auditDetails(FileAuditAction.UPLOAD_BLOCKED, "cause"))).containsExactly(List.of(
                            "host-antivirus"), List.of("received-unreadable"));
        }

        @Test
        @DisplayName("검사기가 응답하지 않으면 503과 code scanUnavailable로 거부한다")
        void upload_scannerUnavailable_returnsScanUnavailable() {
            // Given
            AdminBrowser browser = admins.loginWith();
            scanner.unavailable(true);

            // When
            MockHttpServletResponse response = upload(browser, "안내문.pdf", testFiles.pdf());

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("code")
                    .asString())).containsExactly("503", "scanUnavailable");
        }

        @Test
        @DisplayName("검사할 수 없는 파일은 422와 code unscannable로 거부한다")
        void upload_unscannable_returnsUnscannable() {
            // Given
            AdminBrowser browser = admins.loginWith();
            scanner.unscannable(true);

            // When
            MockHttpServletResponse response = upload(browser, "안내문.pdf", testFiles.pdf());

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("code")
                    .asString())).containsExactly("422", "unscannable");
        }

        @Test
        @DisplayName("받지 않는 형식은 415와 code unsupported로 거부한다")
        void upload_html_returnsUnsupported() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            MockHttpServletResponse response = upload(browser, "page.html",
                    "<html></html>".getBytes(StandardCharsets.UTF_8));

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("code")
                    .asString())).containsExactly("415", "unsupported");
        }

        @Test
        @DisplayName("매크로가 든 문서는 확장자를 DOCX로 바꿔도 422와 code macro로 거부한다")
        void upload_docxWithMacro_returnsMacro() throws Exception {
            // Given
            AdminBrowser browser = admins.loginWith();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
                for (String name : List.of("[Content_Types].xml", "word/document.xml", "word/vbaProject.bin")) {
                    zip.putNextEntry(new ZipEntry(name));
                    zip.closeEntry();
                }
            }

            // When
            MockHttpServletResponse response = upload(browser, "보고서.docx", bytes.toByteArray());

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("code")
                    .asString())).containsExactly("422", "macro");
        }

        @Test
        @DisplayName("CSRF 토큰 없이 올리면 거부한다")
        void upload_withoutCsrfToken_returnsForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            MockHttpServletResponse response = browser.performWithoutCsrf(multipart(DOCUMENTS)
                    .file(new MockMultipartFile("file", "안내문.pdf", "application/pdf", testFiles.pdf())));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("GET /api/admin/files/{id} 테스트")
    class GetTest {

        @Test
        @DisplayName("올린 사람은 임시 파일의 상태를 본다: 비공개, 임시")
        void get_ownTemporaryFile_returnsPrivateTemporary() {
            // Given
            AdminBrowser browser = admins.loginWith();
            String fileId = uploadedId(browser);

            // When
            MockHttpServletResponse response = browser.get("/api/admin/files/" + fileId);

            // Then
            JsonNode body = browser.json(response);
            assertThat(List.of(statuses(body)
                    .toString(),
                    body.get("temporary")
                            .asString()))
                    .containsExactly("[private]", "true");
        }

        @Test
        @DisplayName("다른 관리자가 올린 임시 파일은 없는 파일처럼 404다")
        void get_temporaryFileOfAnotherAdmin_returnsNotFound() {
            // Given
            String fileId = uploadedId(admins.loginWith());
            AdminBrowser other = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = other.get("/api/admin/files/" + fileId);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("글에 연결된 파일은 그 글의 메뉴를 볼 수 있는 관리자가 본다")
        void get_linkedFileWithMenuPermission_returnsOk() {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, "attachment");
            AdminBrowser viewer = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = viewer.get("/api/admin/files/" + file.id());

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("글에 연결된 파일은 그 글의 메뉴 권한이 없는 관리자에게 404다")
        void get_linkedFileWithoutMenuPermission_returnsNotFound() {
            // Given
            StoredFile file = testFiles.uploadAndLink(ARCHIVE, "attachment");
            AdminBrowser viewer = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = viewer.get("/api/admin/files/" + file.id());

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("여러 글이 쓰는 파일은 '다른 글에서도 사용 중'으로 알린다")
        void get_fileUsedByTwoOwners_reportsUsedElsewhere() {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, "attachment");
            files.link(Owner.of(TestFileFeatures.POST, 23), "attachment", List.of(file.id()));
            AdminBrowser viewer = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = viewer.get("/api/admin/files/" + file.id());

            // Then
            assertThat(statuses(viewer.json(response))).containsExactly("usedElsewhere");
        }

        @Test
        @DisplayName("격리된 파일은 '격리'와 '비공개'로 알린다")
        void get_quarantinedFile_reportsQuarantined() {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, "attachment");
            quarantine.quarantine(file.id(), "Test.Signature");
            AdminBrowser viewer = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = viewer.get("/api/admin/files/" + file.id());

            // Then
            assertThat(statuses(viewer.json(response))).containsExactly("quarantined", "private");
        }
    }

    @Nested
    @DisplayName("GET /api/admin/files/{id}/preview-url 테스트")
    class PreviewUrlTest {

        @Test
        @DisplayName("받은 서명 주소로 비공개 파일을 내려받을 수 있다")
        void previewUrl_ownTemporaryFile_returnsWorkingSignedUrl() throws Exception {
            // Given
            AdminBrowser browser = admins.loginWith();
            String fileId = uploadedId(browser);

            // When
            String url = browser.json(browser.get("/api/admin/files/" + fileId + "/preview-url"))
                    .get("url")
                    .asString();

            // Then
            MockHttpServletResponse media = mockMvc.perform(get(URI.create(url)))
                    .andReturn()
                    .getResponse();
            assertThat(List.of(String.valueOf(media.getStatus()), String.valueOf(media.getHeader("Cache-Control"))))
                    .containsExactly("200", "private, no-store");
        }

        @Test
        @DisplayName("서명 주소는 10분 뒤에 만료된다고 알린다")
        void previewUrl_ownTemporaryFile_expiresInTenMinutes() {
            // Given
            AdminBrowser browser = admins.loginWith();
            String fileId = uploadedId(browser);

            // When
            MockHttpServletResponse response = browser.get("/api/admin/files/" + fileId + "/preview-url");

            // Then
            assertThat(browser.json(response)
                    .get("expiresAt")
                    .asString()).isEqualTo("2026-01-01T00:10:00Z");
        }

        @Test
        @DisplayName("서명 주소와 함께 파일의 크기를 알린다")
        void previewUrl_ownTemporaryFile_carriesSizeBytes() {
            // Given
            AdminBrowser browser = admins.loginWith();
            String fileId = uploadedId(browser);
            long expected = browser.json(browser.get("/api/admin/files/" + fileId))
                    .get("sizeBytes")
                    .asLong();

            // When
            JsonNode body = browser.json(browser.get("/api/admin/files/" + fileId + "/preview-url"));

            // Then
            assertThat(body.get("sizeBytes")
                    .asLong()).isPositive()
                    .isEqualTo(expected);
        }

        @Test
        @DisplayName("볼 수 없는 파일의 서명 주소는 내주지 않는다")
        void previewUrl_fileOfAnotherAdmin_returnsNotFound() {
            // Given
            String fileId = uploadedId(admins.loginWith());
            AdminBrowser other = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = other.get("/api/admin/files/" + fileId + "/preview-url");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("격리된 파일의 서명 주소는 내주지 않는다")
        void previewUrl_quarantinedFile_returnsConflict() {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, "attachment");
            quarantine.quarantine(file.id(), "Test.Signature");
            AdminBrowser viewer = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = viewer.get("/api/admin/files/" + file.id() + "/preview-url");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }
    }

    @Nested
    @DisplayName("DELETE /api/admin/files/{id} 테스트")
    class DeleteTest {

        @Test
        @DisplayName("올린 사람은 아직 붙이지 않은 임시 파일을 지울 수 있다")
        void delete_ownTemporaryFile_deletesFile() {
            // Given
            AdminBrowser browser = admins.loginWith();
            String fileId = uploadedId(browser);

            // When
            MockHttpServletResponse response = browser.delete("/api/admin/files/" + fileId);

            // Then
            assertThat(List.of(response.getStatus() == 204, files.find(fileId)
                    .isEmpty())).containsExactly(true, true);
        }

        @Test
        @DisplayName("글에 붙인 파일은 이 API로 지울 수 없다")
        void delete_linkedFile_returnsConflict() {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, "attachment");
            AdminBrowser viewer = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = viewer.delete("/api/admin/files/" + file.id());

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("다른 관리자가 올린 임시 파일은 지울 수 없다")
        void delete_temporaryFileOfAnotherAdmin_returnsNotFound() {
            // Given
            String fileId = uploadedId(admins.loginWith());
            AdminBrowser other = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = other.delete("/api/admin/files/" + fileId);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }
}
