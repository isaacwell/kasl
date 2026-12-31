package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.FakeMalwareScanner;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestImages;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.unit.DataSize;
import tools.jackson.databind.JsonNode;

/**
 * 회원의 문서 업로드: 받는 형식과 크기, 악성프로그램 검사, 본인과 단체의 용량 집계, 탈퇴 뒤의 사용량.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = {"kasl.member.upload.enabled=true",
        "kasl.member.upload.quota=100KB", "kasl.member.upload.documents.enabled=true",
        "kasl.member.upload.documents.max-size=20KB", "kasl.member.upload.documents.types=pdf,docx,doc,txt",
        "kasl.member.upload.rate.member-per-minute=10000", "kasl.member.upload.rate.ip-per-minute=10000"})
@Import(MemberDocumentUploadTest.ClubQuotas.class)
class MemberDocumentUploadTest {

    private static final String DOCUMENTS = "/api/member/uploads/documents";

    private static final String USAGE = "/api/member/uploads/usage";

    /** 테스트의 회원이 모두 관리하는 단체. */
    private static final String CLUB = "club:12";

    /** 용량이 10바이트인 단체. */
    private static final String SMALL_CLUB = "club:13";

    private static final byte[] TEXT = "회의록 내용".getBytes(StandardCharsets.UTF_8);

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private FakeMalwareScanner scanner;

    @Autowired
    private StoredFileOperations files;

    @Autowired
    private PlatformTransactionManager transactionManager;

    /**
     * 단체의 용량을 정하는 사이트의 견본.
     */
    @TestConfiguration
    static class ClubQuotas {

        @Bean
        MemberUploadQuotas clubUploadQuotas() {
            return (member, scope) -> scope.type()
                    .equals("club") && (scope.id() == 12 || scope.id() == 13)
                            ? Optional.of(new MemberUploadAllowance(scope,
                                    scope.id() == 12 ? DataSize.ofKilobytes(50) : DataSize.ofBytes(10)))
                            : Optional.empty();
        }
    }

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        scanner.reset();
        MemberFixtures.cleanUp(mails, admins);
        MemberFixtures.superuser()
                .sql("DELETE FROM kasl.member_upload")
                .update();
    }

    @AfterEach
    void resetScanner() {
        scanner.reset();
    }

    private AdminBrowser createMember(String name) {
        return MemberFixtures.activeMember(admins, mails, MemberFixtures.email(name), "회원 " + name);
    }

    private static MockHttpServletResponse upload(AdminBrowser browser, String name, byte[] content, String scope) {
        return browser.perform(multipart(DOCUMENTS).file(new MockMultipartFile("file", name, null, content))
                .param("scope", scope));
    }

    private static String rejection(AdminBrowser browser, String name, byte[] content) {
        MockHttpServletResponse response = upload(browser, name, content, "");
        return response.getStatus() + " " + browser.json(response)
                .path("code")
                .asString();
    }

    private static long usedBytes(AdminBrowser browser, String scope) {
        return browser.json(browser.get(USAGE + "?scope=" + scope))
                .get("usedBytes")
                .asLong();
    }

    private static byte[] createZip(Map<String, String> entries) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (Map.Entry<String, String> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue()
                        .getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    /** 문서 하나만 든 DOCX. {@code macro}면 매크로 부분을 더한다(실제 매크로는 넣지 않는다). */
    private static byte[] createDocx(boolean macro) throws IOException {
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put("[Content_Types].xml", """
                <?xml version="1.0" encoding="UTF-8"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                <Override PartName="/word/document.xml" \
                ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
                </Types>
                """);
        entries.put("word/document.xml", "<w:document/>");
        if (macro) {
            entries.put("word/vbaProject.bin", "");
        }
        return createZip(entries);
    }

    @Nested
    @DisplayName("uploadDocument 테스트")
    class UploadDocumentTest {

        @Test
        @DisplayName("받는 형식의 문서를 올리면 201이고, 비공개 임시 파일로 저장되고 사용량에 잡힌다")
        void uploadDocument_acceptedType_storesPrivateFileAndCounts() throws IOException {
            // Given
            AdminBrowser member = createMember("doc");

            // When
            JsonNode uploaded = member.json(upload(member, "회의록.docx", createDocx(false), ""));

            // Then
            assertThat(uploaded.get("name")
                    .asString()).isEqualTo("회의록.docx");
            assertThat(files.find(uploaded.get("fileId")
                    .asString())
                    .orElseThrow()).satisfies(file -> {
                        assertThat(file.uploadedBy()).isNull();
                        assertThat(file.visibility()
                                .name()).isEqualTo("PRIVATE");
                    });
            assertThat(usedBytes(member, "")).isEqualTo(uploaded.get("sizeBytes")
                    .asLong())
                    .isPositive();
        }

        @Test
        @DisplayName("받지 않는 형식, 확장자와 내용이 다른 파일, 매크로 문서, 너무 큰 문서는 이유의 코드로 거부하고 사용량이 늘지 않는다")
        void uploadDocument_notAcceptable_isRejectedWithReason() throws IOException {
            // Given
            AdminBrowser member = createMember("reject");

            // When
            List<String> rejections = List.of(
                    rejection(member, "자료.zip", createZip(Map.of("a.txt", "a"))),
                    rejection(member, "표.xlsx", createDocx(false)),
                    rejection(member, "가짜.pdf", new byte[]{'M', 'Z', 0, 1, 2, 3}),
                    rejection(member, "사진.jpg", TestImages.jpeg(64, 64)),
                    rejection(member, "매크로.docx", createDocx(true)),
                    rejection(member, "큰 글.txt", filled(20 * 1024 + 1)));

            // Then
            assertThat(rejections).containsExactly("415 unsupported", "415 unsupported", "415 unsupported",
                    "415 unsupported", "422 macro", "413 tooLarge");
            assertThat(usedBytes(member, "")).isZero();
        }

        @Test
        @DisplayName("악성프로그램이 탐지되거나 검사기가 응답하지 않거나 검사할 수 없는 문서는 저장하지 않는다")
        void uploadDocument_scanNotClean_isRejected() {
            // Given
            AdminBrowser member = createMember("scan");

            // When
            String infected = rejection(member, "감염.txt", FakeMalwareScanner.eicar());
            scanner.unavailable(true);
            String unavailable = rejection(member, "회의록.txt", TEXT);
            scanner.reset();
            scanner.unscannable(true);
            String unscannable = rejection(member, "회의록.txt", TEXT);
            scanner.reset();
            scanner.ole2Macro(true);
            String oldMacro = rejection(member, "옛 문서.doc", ole2());

            // Then
            assertThat(List.of(infected, unavailable, unscannable, oldMacro)).containsExactly("422 blocked",
                    "503 scanUnavailable", "422 unscannable", "422 macro");
            assertThat(usedBytes(member, "")).isZero();
        }

        @Test
        @DisplayName("로그인하지 않으면 401이고, 범위의 형식이 맞지 않으면 400(필드 scope)이다")
        void uploadDocument_noLoginOrBadScope_isRejected() {
            // Given
            AdminBrowser member = createMember("scope");

            // When
            MockHttpServletResponse visitor = upload(admins.newBrowser(), "회의록.txt", TEXT, "");
            MockHttpServletResponse badScope = upload(member, "회의록.txt", TEXT, "club:abc");

            // Then
            assertThat(visitor.getStatus()).isEqualTo(401);
            assertThat(badScope.getStatus()).isEqualTo(400);
            assertThat(member.json(badScope)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString()).isEqualTo("scope");
        }

        @Test
        @DisplayName("올릴 수 없는 단체의 범위는 업로드와 사용량 조회가 모두 403이고 검사도 하지 않는다")
        void uploadDocument_scopeNotAllowed_isForbiddenBeforeScan() {
            // Given
            AdminBrowser member = createMember("outsider");

            // When
            MockHttpServletResponse upload = upload(member, "회의록.txt", TEXT, "club:99");
            MockHttpServletResponse usage = member.get(USAGE + "?scope=club:99");

            // Then
            assertThat(List.of(upload.getStatus(), usage.getStatus(), scanner.scanned())).containsExactly(403, 403, 0);
        }

        @Test
        @DisplayName("단체에 올린 문서는 그 단체의 용량에만 잡히고, 다른 회원이 올린 것과 합산한다")
        void uploadDocument_clubScope_countsForClubOnly() {
            // Given
            AdminBrowser first = createMember("first");
            AdminBrowser second = createMember("second");

            // When
            upload(first, "회의록.txt", TEXT, CLUB);
            JsonNode last = second.json(upload(second, "회의록.txt", TEXT, CLUB));

            // Then
            assertThat(List.of(usedBytes(first, ""), usedBytes(second, ""), usedBytes(first, CLUB), last.get(
                    "usedBytes")
                    .asLong())).containsExactly(0L, 0L, 2L * TEXT.length, 2L * TEXT.length);
            assertThat(last.get("quotaBytes")
                    .asLong()).isEqualTo(50L * 1024);
        }

        @Test
        @DisplayName("단체나 본인의 총 용량을 넘으면 413 upload-quota-exceeded다")
        void uploadDocument_beyondQuota_isRejected() {
            // Given
            AdminBrowser member = createMember("quota");
            for (int i = 0; i < 5; i++) {
                assertThat(upload(member, "글.txt", filled(20 * 1024), "").getStatus()).isEqualTo(201);
            }

            // When
            MockHttpServletResponse club = upload(member, "회의록.txt", TEXT, SMALL_CLUB);
            String own = rejection(member, "회의록.txt", TEXT);

            // Then
            assertThat(club.getStatus() + " " + member.json(club)
                    .get("code")
                    .asString()).isEqualTo("413 upload-quota-exceeded");
            assertThat(own).isEqualTo("413 upload-quota-exceeded");
        }

        @Test
        @DisplayName("회원이 탈퇴하면 단체에 올린 문서는 회원과의 연결만 끊겨 단체의 사용량에 남고, 파일을 삭제하면 사용량에서 빠진다")
        void uploadDocument_uploaderWithdraws_clubUsageStaysUntilFileDeleted() {
            // Given
            AdminBrowser member = createMember("leaver");
            AdminBrowser other = createMember("stayer");
            long memberId = MemberFixtures.memberId(MemberFixtures.email("leaver"));
            String fileId = member.json(upload(member, "회의록.txt", TEXT, CLUB))
                    .get("fileId")
                    .asString();
            upload(member, "내 글.txt", TEXT, "");

            // When
            int withdrawn = member.postJson("/api/member/me/withdrawal", "{\"currentPassword\":" + MemberFixtures.json(
                    MemberFixtures.PASSWORD) + ",\"contentChoice\":\"KEEP\"}")
                    .getStatus();
            long afterWithdrawal = usedBytes(other, CLUB);
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> files.deleteTemporary(fileId));

            // Then
            assertThat(withdrawn).isEqualTo(204);
            assertThat(new MemberPurgeInspector(KaslPostgres.shared()
                    .database()
                    .superuserDataSource()).remainingRows(memberId)).isEmpty();
            assertThat(List.of(afterWithdrawal, usedBytes(other, CLUB))).containsExactly((long) TEXT.length, 0L);
        }

        private static byte[] filled(int size) {
            byte[] content = new byte[size];
            Arrays.fill(content, (byte) 'a');
            return content;
        }

        private static byte[] ole2() {
            byte[] content = new byte[1024];
            byte[] header = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1};
            System.arraycopy(header, 0, content, 0, header.length);
            return content;
        }
    }

    @Nested
    @DisplayName("usage 테스트")
    class UsageTest {

        @Test
        @DisplayName("사용량 응답에 받는 문서의 형식과 크기가 있다")
        void usage_documentsEnabled_hasDocumentLimits() {
            // Given
            AdminBrowser member = createMember("limits");

            // When
            JsonNode documents = member.json(member.get(USAGE))
                    .get("documents");

            // Then
            assertThat(documents.get("maxFileBytes")
                    .asLong()).isEqualTo(20L * 1024);
            assertThat(documents.get("types")
                    .toString()).isEqualTo("[\"pdf\",\"doc\",\"docx\",\"txt\"]");
        }
    }
}
