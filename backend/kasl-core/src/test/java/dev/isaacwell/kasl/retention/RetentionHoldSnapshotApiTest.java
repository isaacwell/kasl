package dev.isaacwell.kasl.retention;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.FileVault;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestContentFeatures;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 보류 사본의 관리 API: 등록 전 미리 보기, 사본 목록·열람·파일 열람, 수사기관 제출용 내보내기. 모두 최고관리자와 재인증이 필요하고, 열 때마다 감사 로그와 개인정보 열람 기록에 남는다. 불법촬영물 등
 * 신고로 열람을 제한한 사본은 사유가 꼭 있다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class RetentionHoldSnapshotApiTest {

    private static final String BASE = "/api/admin/retention-holds";

    private static final String ARTICLE = TestContentFeatures.ARTICLE;

    private static final String INVESTIGATION = "\"scope\":\"게시글과 작성 기록\",\"accessHandling\":\"수사관에게 먼저 연락\","
            + "\"noticePlan\":\"수사 종결 뒤\",\"releaseContactRequested\":true";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private RetentionHoldOperations holds;

    @Autowired
    private TestArticles articles;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MessageSource messages;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private AdminBrowser createSuperAdmin() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    private LocalDate today() {
        return KstTime.today(clock);
    }

    private String body(long id, String basis) {
        String legal = "OTHER".equals(basis)
                ? "\"reasonType\":\"INVESTIGATION\""
                : "\"secrecy\":true," + INVESTIGATION;
        return "{\"targetType\":\"" + ARTICLE + "\",\"targetId\":" + id + ",\"basis\":\"" + basis
                + "\",\"reason\":\"압수·수색 영장\",\"reference\":\"시험-2026-0301\",\"expiresOn\":\"" + today()
                        .plusDays(30)
                + "\"," + legal + "}";
    }

    /** 영장 보류를 API로 등록하고 그 id를 돌려준다. */
    private long createCourtOrderHold(long id) {
        AdminBrowser admin = createSuperAdmin();
        MockHttpServletResponse response = admin.postJson(BASE, body(id, "COURT_ORDER"));
        assertThat(response.getStatus()).as("보류 등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("id")
                .asLong();
    }

    private long onlySnapshotId(long holdId) {
        return holds.snapshots(holdId)
                .getFirst()
                .id();
    }

    private static long auditCount(String action) {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(Long.class)
                .single();
    }

    private static String lastDetail(String action, String key) {
        return TestArticles.db()
                .sql("""
                        SELECT coalesce(detail ->> :key, '-') FROM kasl_audit.audit_log
                         WHERE action = :action ORDER BY id DESC LIMIT 1
                        """)
                .param("action", action)
                .param("key", key)
                .query(String.class)
                .single();
    }

    private String message(String key) {
        return messages.getMessage(key, null, Locale.KOREAN);
    }

    private static String query(String reason) {
        // 테스트 브라우저가 주소를 인코딩한다
        return "?reason=" + reason;
    }

    @Nested
    @DisplayName("권한 테스트")
    class PermissionTest {

        @Test
        @DisplayName("최고관리자가 아니면 사본의 목록·열람·파일·내보내기·미리 보기가 모두 403이고 열람 기록이 남지 않는다")
        void snapshotApis_nonSuperAdmin_isForbidden() throws IOException {
            // Given
            long id = articles.create("영장이 가리킨 글");
            StoredFile file = testFiles.uploadAndLink(Owner.of(ARTICLE, id), "attachment");
            long holdId = createCourtOrderHold(id);
            long snapshotId = onlySnapshotId(holdId);
            long fileId = holds.openSnapshot(holdId, snapshotId)
                    .files()
                    .getFirst()
                    .id();
            long viewsBefore = auditCount("retention.hold.view-snapshot");
            AdminBrowser staff = admins.loginWith("test:VIEW")
                    .reauthenticate();

            // When
            List<Integer> statuses = List.of(staff.get(BASE + "/" + holdId + "/snapshots")
                    .getStatus(),
                    staff.get(BASE + "/" + holdId + "/snapshots/" + snapshotId)
                            .getStatus(),
                    staff.get(BASE + "/" + holdId + "/snapshots/" + snapshotId + "/files/" + fileId)
                            .getStatus(),
                    staff.get(BASE + "/" + holdId + "/snapshots/export" + query("경찰서 공문"))
                            .getStatus(),
                    staff.postJson(BASE + "/preview", body(id, "COURT_ORDER"))
                            .getStatus());

            // Then
            assertThat(statuses + " " + (auditCount("retention.hold.view-snapshot") - viewsBefore) + " "
                    + auditCount("personal-data.view") + " " + file.sha256()
                            .isEmpty())
                    .isEqualTo("[403, 403, 403, 403, 403] 0 0 false");
        }

        @Test
        @DisplayName("재인증하지 않은 최고관리자는 사본을 열 수 없다")
        void snapshot_withoutReauth_isRejected() {
            // Given
            long holdId = createCourtOrderHold(articles.create("영장이 가리킨 글"));
            long snapshotId = onlySnapshotId(holdId);
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = admin.get(BASE + "/" + holdId + "/snapshots/" + snapshotId);

            // Then
            assertThat(admin.json(response)
                    .get("code")
                    .asString() + " " + auditCount("retention.hold.view-snapshot")).isEqualTo("reauth-required 0");
        }
    }

    @Nested
    @DisplayName("snapshots 테스트")
    class SnapshotsTest {

        @Test
        @DisplayName("사본 목록은 내용 없이 종류·대상·칸 수·파일 수·열람 제한만 보이고 열람 기록을 남기지 않는다")
        void snapshots_list_hasNoContent() throws IOException {
            // Given
            long id = articles.create("목록에 보일 글");
            testFiles.uploadAndLink(Owner.of(ARTICLE, id), "attachment");
            long holdId = createCourtOrderHold(id);
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.get(BASE + "/" + holdId + "/snapshots");

            // Then
            JsonNode item = admin.json(response)
                    .get(0);
            assertThat(response.getStatus() + " " + item.get("targetType")
                    .asString() + " "
                    + (item.get("targetId")
                            .asLong() == id)
                    + " " + item.get("fieldCount")
                            .asInt()
                    + " " + item.get("fileCount")
                            .asInt()
                    + " " + item.get("restricted")
                            .asBoolean()
                    + " " + item.has("fields") + " " + response.getContentAsString(StandardCharsets.UTF_8)
                            .contains("목록에 보일 글")
                    + " " + auditCount("retention.hold.view-snapshot"))
                    .isEqualTo("200 " + ARTICLE + " true 2 1 false false false 0");
        }

        @Test
        @DisplayName("사본을 열면 칸 이름과 값이 보이고, 저장하지 않게 응답하며, 감사 로그와 개인정보 열람 기록에 남는다")
        void snapshot_open_showsFieldsAndAudits() {
            // Given
            long id = articles.create("영장이 가리킨 글");
            long holdId = createCourtOrderHold(id);
            long snapshotId = onlySnapshotId(holdId);
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.get(BASE + "/" + holdId + "/snapshots/" + snapshotId);

            // Then
            JsonNode field = admin.json(response)
                    .get("fields")
                    .get(0);
            String subject = TestArticles.db()
                    .sql("SELECT subject_ref FROM kasl_audit.audit_log WHERE action = 'personal-data.view'")
                    .query(String.class)
                    .single();
            assertThat(response.getStatus() + " " + response.getHeader("Cache-Control") + " " + field.get("label")
                    .asString() + " "
                    + field.get("value")
                            .asString()
                    + " " + auditCount("retention.hold.view-snapshot") + " " + subject)
                    .isEqualTo("200 no-store " + message("kasl.retention.field.title") + " 영장이 가리킨 글 1 " + ARTICLE
                            + ":" + id);
        }

        @Test
        @DisplayName("다른 보류의 사본 번호로는 열 수 없다(404)")
        void snapshot_otherHold_isNotFound() {
            // Given
            long first = createCourtOrderHold(articles.create("첫째 글"));
            long second = createCourtOrderHold(articles.create("둘째 글"));
            AdminBrowser admin = createSuperAdmin();

            // When
            int status = admin.get(BASE + "/" + first + "/snapshots/" + onlySnapshotId(second))
                    .getStatus();

            // Then
            assertThat(status + " " + auditCount("retention.hold.view-snapshot")).isEqualTo("404 0");
        }
    }

    @Nested
    @DisplayName("열람 제한 테스트")
    class RestrictedTest {

        @Test
        @DisplayName("열람 제한 사본은 사유 없이 열면 400이고, 사유를 적으면 열리며 사유가 감사 로그에 남는다")
        void snapshot_restricted_requiresReason() throws IOException {
            // Given
            long id = articles.create("불법촬영물 신고로 지운 글");
            long holdId = createCourtOrderHold(id);
            long snapshotId = onlySnapshotId(holdId);
            holds.restrictSnapshots(ARTICLE, id, List.of());
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse without = admin.get(BASE + "/" + holdId + "/snapshots/" + snapshotId);
            MockHttpServletResponse blank = admin.get(BASE + "/" + holdId + "/snapshots/" + snapshotId + query(" "));
            MockHttpServletResponse with = admin.get(BASE + "/" + holdId + "/snapshots/" + snapshotId + query(
                    "○○경찰서 공문 확인"));

            // Then
            assertThat(without.getStatus() + " " + without.getContentAsString(StandardCharsets.UTF_8)
                    .contains(message("kasl.retention.error.snapshot-reason")) + " " + blank.getStatus() + " "
                    + with.getStatus() + " " + auditCount("retention.hold.view-snapshot") + " " + lastDetail(
                            "retention.hold.view-snapshot", "reason")
                    + " " + lastDetail("retention.hold.view-snapshot", "restricted"))
                    .isEqualTo("400 true 400 200 1 ○○경찰서 공문 확인 true");
        }

        @Test
        @DisplayName("열람 제한 사본의 파일도 사유가 있어야 열리고, 먼저 흐리게 보이라고 알린다")
        void snapshotFile_restricted_requiresReasonAndBlursFirst() throws IOException {
            // Given
            long id = articles.create("불법촬영물 신고로 지운 글");
            StoredFile file = testFiles.uploadAndLink(Owner.of(ARTICLE, id), "attachment");
            long holdId = createCourtOrderHold(id);
            long snapshotId = onlySnapshotId(holdId);
            long fileId = holds.openSnapshot(holdId, snapshotId)
                    .files()
                    .getFirst()
                    .id();
            holds.restrictSnapshots(ARTICLE, id, List.of(file.sha256()));
            AdminBrowser admin = createSuperAdmin();
            String path = BASE + "/" + holdId + "/snapshots/" + snapshotId + "/files/" + fileId;

            // When
            int without = admin.get(path)
                    .getStatus();
            MockHttpServletResponse with = admin.get(path + query("수사기관 제출 전 확인"));

            // Then
            JsonNode body = admin.json(with);
            String sha = FileVault.sha256(Base64.getDecoder()
                    .decode(body.get("content")
                            .asString()));
            assertThat(without + " " + with.getStatus() + " " + with.getHeader("Cache-Control") + " " + body.get(
                    "blurFirst")
                    .asBoolean() + " " + sha.equals(file.sha256()) + " "
                    + auditCount(
                            "retention.hold.view-snapshot-file")
                    + " " + lastDetail("retention.hold.view-snapshot-file", "reason"))
                    .isEqualTo("400 200 no-store true true 1 수사기관 제출 전 확인");
        }

        @Test
        @DisplayName("열람 제한이 없는 사본의 파일은 사유 없이 열리고 흐리게 보이지 않는다")
        void snapshotFile_unrestricted_opensWithoutReason() throws IOException {
            // Given
            long id = articles.create("첨부가 있는 글");
            StoredFile file = testFiles.uploadAndLink(Owner.of(ARTICLE, id), "attachment");
            long holdId = createCourtOrderHold(id);
            long snapshotId = onlySnapshotId(holdId);
            long fileId = holds.openSnapshot(holdId, snapshotId)
                    .files()
                    .getFirst()
                    .id();
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.get(BASE + "/" + holdId + "/snapshots/" + snapshotId
                    + "/files/" + fileId);

            // Then
            JsonNode body = admin.json(response);
            assertThat(response.getStatus() + " " + body.get("blurFirst")
                    .asBoolean() + " "
                    + body.get("name")
                            .asString()
                            .equals(file.originalName())
                    + " " + lastDetail("retention.hold.view-snapshot-file", "reason"))
                    .isEqualTo("200 false true -");
        }
    }

    @Nested
    @DisplayName("export 테스트")
    class ExportTest {

        @Test
        @DisplayName("사유 없이 내보내면 400이고 감사 기록이 남지 않는다")
        void export_withoutReason_isRejected() {
            // Given
            long holdId = createCourtOrderHold(articles.create("내보낼 글"));
            AdminBrowser admin = createSuperAdmin();

            // When
            int status = admin.get(BASE + "/" + holdId + "/snapshots/export")
                    .getStatus();

            // Then
            assertThat(status + " " + auditCount("retention.hold.export-snapshot")).isEqualTo("400 0");
        }

        @Test
        @DisplayName("사유를 적어 내보내면 칸·파일·목록이 든 ZIP을 받고, 목록의 SHA-256이 파일과 맞으며, 감사 로그와 개인정보 내려받기 기록에 남는다")
        void export_withReason_returnsZipWithManifest() throws IOException {
            // Given
            long id = articles.create("내보낼 글");
            StoredFile file = testFiles.uploadAndLink(Owner.of(ARTICLE, id), "attachment");
            long holdId = createCourtOrderHold(id);
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.get(BASE + "/" + holdId + "/snapshots/export" + query(
                    "○○경찰서 공문 2026-123호"));

            // Then
            Map<String, byte[]> entries = unzip(response.getContentAsByteArray());
            JsonNode manifest = JsonMapper.builder()
                    .build()
                    .readTree(entries.get("manifest.json"));
            JsonNode snapshot = manifest.get("snapshots")
                    .get(0);
            JsonNode zipped = snapshot.get("files")
                    .get(0);
            byte[] content = entries.getOrDefault(zipped.get("path")
                    .asString(), new byte[0]);
            String disposition = String.valueOf(response.getHeader("Content-Disposition"));
            String fields = new String(entries.get(snapshot.get("fieldsPath")
                    .asString()), StandardCharsets.UTF_8);
            assertThat(List.of(String.valueOf(response.getStatus()),
                    String.valueOf(disposition.contains("hold-" + holdId + "-snapshots.zip")), String.valueOf(
                            manifest.get("holdId")
                                    .asLong() == holdId),
                    manifest.get("reason")
                            .asString(),
                    manifest.get("reference")
                            .asString(),
                    String.valueOf(FileVault.sha256(content)
                            .equals(file.sha256())),
                    zipped.get("sha256")
                            .asString()
                            .equals(file.sha256()) + "",
                    String.valueOf(fields.contains("내보낼 글")),
                    String.valueOf(auditCount("retention.hold.export-snapshot")),
                    lastDetail("retention.hold.export-snapshot", "reason"),
                    String.valueOf(auditCount("personal-data.export"))))
                    .containsExactly("200", "true", "true", "○○경찰서 공문 2026-123호", "시험-2026-0301", "true", "true",
                            "true", "1",
                            "○○경찰서 공문 2026-123호", "1");
        }

        @Test
        @DisplayName("근거가 기타인 보류는 보관한 것이 없어 내보낼 수 없다(400)")
        void export_otherBasis_isRejected() throws IOException {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long holdId = admin.json(admin.postJson(BASE, body(articles.create("기타 보류의 글"), "OTHER")))
                    .get("id")
                    .asLong();

            // When
            MockHttpServletResponse response = admin.get(BASE + "/" + holdId + "/snapshots/export" + query("확인"));

            // Then
            assertThat(response.getStatus() + " " + response.getContentAsString(StandardCharsets.UTF_8)
                    .contains(message("kasl.retention.error.snapshot-export-empty"))).isEqualTo("400 true");
        }

        private static Map<String, byte[]> unzip(byte[] zip) throws IOException {
            Map<String, byte[]> entries = new LinkedHashMap<>();
            try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
                ZipEntry entry = in.getNextEntry();
                while (entry != null) {
                    entries.put(entry.getName(), in.readAllBytes());
                    entry = in.getNextEntry();
                }
            }
            return entries;
        }
    }

    @Nested
    @DisplayName("preview 테스트")
    class PreviewTest {

        @Test
        @DisplayName("영장 보류의 미리 보기는 보관할 종류별 수와 파일 수·크기를 세고 아무것도 남기지 않는다")
        void preview_courtOrder_countsWithoutWriting() throws IOException {
            // Given
            long id = articles.create("미리 볼 글");
            StoredFile file = testFiles.uploadAndLink(Owner.of(ARTICLE, id), "attachment");
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/preview", body(id, "COURT_ORDER"));

            // Then
            JsonNode body = admin.json(response);
            List<String> counts = new ArrayList<>();
            for (JsonNode count : body.get("counts")) {
                counts.add(count.get("type")
                        .asString() + "="
                        + count.get("count")
                                .asLong());
            }
            assertThat(response.getStatus() + " " + body.get("snapshots")
                    .asBoolean() + " " + counts + " "
                    + body.get("files")
                            .asInt()
                    + " " + (body.get("bytes")
                            .asLong() == file.sizeBytes())
                    + " " + holds.count(true) + " " + auditCount("retention.hold.register"))
                    .isEqualTo("200 true [" + ARTICLE + "=1] 1 true 0 0");
        }

        @Test
        @DisplayName("근거가 기타이면 보관하지 않는다고 답한다")
        void preview_otherBasis_noSnapshots() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode body = admin.json(admin.postJson(BASE + "/preview", body(7, "OTHER")));

            // Then
            assertThat(body.get("snapshots")
                    .asBoolean() + " "
                    + body.get("counts")
                            .size())
                    .isEqualTo("false 0");
        }

        @Test
        @DisplayName("없는 대상의 영장 보류 미리 보기는 400(대상을 찾을 수 없음)이다")
        void preview_missingTarget_isRejected() throws IOException {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/preview", body(7, "COURT_ORDER"));

            // Then
            assertThat(response.getStatus() + " " + response.getContentAsString(StandardCharsets.UTF_8)
                    .contains(message("kasl.retention.error.target-not-found"))).isEqualTo("400 true");
        }
    }
}
