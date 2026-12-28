package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailAttachment;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.GuestPosts;
import dev.isaacwell.kasl.moderation.internal.CopyrightFaxStatus;
import dev.isaacwell.kasl.moderation.internal.CopyrightSettings;
import dev.isaacwell.kasl.moderation.internal.LegalRequests;
import dev.isaacwell.kasl.moderation.internal.Reports;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RetentionHoldRequests;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.NoSuchFileException;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/**
 * 기관 요청의 받은 서류와 보관: 요청서는 암호화해 보관해 사본을 메일에 붙이고, 형식·악성프로그램 검사를 거치며, 사이트가 고른 보관 기간이 지나면 지운다. 분쟁 중이라 붙잡아 둔 요청은 지우지 않는다. 처리
 * 기록 내려받기에는 근거 열이 있고, 가린 글의 근거는 글 자리 안내에 쓰인다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class, ModerationGuestReportTest.Targets.class})
class ModerationLegalRequestFilesTest {

    private static final String ADMIN = "/api/admin/legal-requests";

    private static final String HOLDS = "/api/admin/retention-holds";

    private static final String AUTHOR_EMAIL = "author@example.com";

    private static final String CLAIMANT_EMAIL = "claimant-0412@example.com";

    /** 2026-04-06(월) 9시(한국 시간). */
    private static final Instant MONDAY = Instant.parse("2026-04-06T00:00:00Z");

    private static final byte[] PDF = "%PDF-1.4 시험 요청서".getBytes(StandardCharsets.UTF_8);

    private static final String TAKEDOWN = "\"basis\":\"COPYRIGHT_TAKEDOWN\",\"measure\":\"STOP\","
            + "\"work\":\"시험 저작물\",\"claimant\":{\"name\":\"시험권리자\",\"email\":\"" + CLAIMANT_EMAIL + "\"}";

    private static final String CORRECTION = "\"basis\":\"KCSC_CORRECTION\",\"measure\":\"DELETE_OR_BLOCK\","
            + "\"requester\":\"방송미디어통신심의위원회\",\"opinion\":\"GIVEN\",\"notifyAuthor\":false,"
            + "\"notifyReason\":\"시험\"";

    private static final String CANDIDATE_NAME = "시험시장 후보자 홍길동";

    private static final String CANDIDATE = "\"basis\":\"CANDIDATE\",\"measure\":\"DELETE\",\"requester\":\""
            + CANDIDATE_NAME + "\",\"comply\":true,\"complyReason\":\"시험\"";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @Autowired
    private LegalRequests requests;

    @Autowired
    private Reports reports;

    @Autowired
    private ReportLookup lookup;

    @Autowired
    private Settings settings;

    @Autowired
    private GuestPosts posts;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        posts.reset();
        clock.set(MONDAY);
        // 설정은 앱 전체에 남으므로 다른 테스트에 번지지 않게 기본값으로 되돌린다
        for (SettingKey<String> key : List.of(CopyrightSettings.AGENT_NAME, CopyrightSettings.AGENT_DEPARTMENT,
                CopyrightSettings.AGENT_PHONE, CopyrightSettings.AGENT_FAX, CopyrightSettings.AGENT_FAX_NONE_REASON,
                CopyrightSettings.AGENT_EMAIL, CopyrightSettings.AGENT_ADDRESS)) {
            settings.set(key, "", SettingChange.because("시험 정리"));
        }
        settings.set(CopyrightSettings.AGENT_FAX_STATUS, CopyrightFaxStatus.UNSET, SettingChange.because("시험 정리"));
    }

    private static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE", "reports:EXPORT");
    }

    private static String body(String fields, long postId) {
        return "{" + fields + ",\"receivedOn\":\"2026-04-06\",\"targets\":[{\"targetType\":\"" + GuestPosts.TYPE
                + "\",\"targetId\":" + postId + "}]}";
    }

    private static MockMultipartFile createFile(String part, String name, byte[] content) {
        return new MockMultipartFile(part, name, MediaType.APPLICATION_OCTET_STREAM_VALUE, content);
    }

    private MockHttpServletResponse createWithFiles(AdminBrowser admin, String fields, long postId,
            MockMultipartFile... files) {
        MockMultipartHttpServletRequestBuilder request = MockMvcRequestBuilders.multipart(ADMIN + "/with-files")
                .file(new MockMultipartFile("request", "", MediaType.APPLICATION_JSON_VALUE, body(fields, postId)
                        .getBytes(StandardCharsets.UTF_8)));
        for (MockMultipartFile file : files) {
            request.file(file);
        }
        return admin.perform(request);
    }

    private long createdId(AdminBrowser admin, MockHttpServletResponse response) {
        assertThat(response.getStatus()).as("등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("requests")
                .get(0)
                .get("id")
                .asLong();
    }

    private JsonNode get(AdminBrowser admin, long id) {
        return admin.json(admin.get(ADMIN + "/" + id));
    }

    private List<MailMessage> mailsTo(String address) {
        outbox.deliverPending();
        return mails.to(address);
    }

    private long createClosedCorrection(AdminBrowser admin) {
        long post = posts.create();
        long id = createdId(admin, createWithFiles(admin, CORRECTION + ",\"documentNo\":\"심의-2026-0412\"", post,
                createFile("requestDocuments", "시정요구서.pdf", PDF)));
        long version = get(admin, id).get("version")
                .asLong();
        assertThat(admin.postJson(ADMIN + "/" + id + "/actions", "{\"action\":\"REMOVE\",\"version\":" + version
                + "}")
                .getStatus()).isEqualTo(200);
        return id;
    }

    /** 최고관리자가 재인증 뒤 API로 기관 요청에 보류를 건다. */
    private void createHold(long requestId, int days) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        MockHttpServletResponse response = admin.postJson(HOLDS, "{\"targetType\":\"legal-request\",\"targetId\":"
                + requestId + ",\"basis\":\"OTHER\",\"reason\":\"시정요구 취소 행정소송 진행 중\","
                + "\"reference\":\"시험-2026-0412\",\"expiresOn\":\"" + KstTime.today(clock)
                        .plusDays(days)
                + "\"" + RetentionHoldRequests.requiredFields("OTHER") + "}");
        assertThat(response.getStatus()).as("보류 등록 응답")
                .isEqualTo(201);
    }

    private String remaining(long id) {
        return db().sql("""
                SELECT (SELECT count(*) FROM kasl.legal_request WHERE id = :id) || ' '
                    || (SELECT count(*) FROM kasl.legal_request_file WHERE request_id = :id) || ' '
                    || (SELECT count(*) FROM kasl.file_vault WHERE destroyed_at IS NULL) || ' '
                    || (SELECT count(*) FROM kasl.report)
                """)
                .param("id", id)
                .query(String.class)
                .single();
    }

    @Nested
    @DisplayName("create 테스트")
    class CreateTest {

        @Test
        @DisplayName("저작권 게시중단을 요청서와 함께 등록하면 작성자에게 가는 통보에 요청서 사본이 붙는다")
        void create_takedownWithRequest_attachesCopyToAuthorMail() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();

            // When
            createdId(admin, createWithFiles(admin, TAKEDOWN, post, createFile("requestDocuments", "요청서.pdf",
                    PDF)));

            // Then
            assertThat(mailsTo(AUTHOR_EMAIL).getFirst()
                    .attachments()).containsExactly(new MailAttachment("요청서.pdf", "application/pdf", PDF));
        }

        @Test
        @DisplayName("원래 이름의 확장자가 형식과 다르면 확인한 형식의 확장자로 바꿔 보관하고 첨부한다")
        void create_misleadingExtension_renamedToDetectedType() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();

            // When
            createdId(admin, createWithFiles(admin, TAKEDOWN, post, createFile("requestDocuments", "요청서.pdf.exe",
                    PDF)));

            // Then
            assertThat(mailsTo(AUTHOR_EMAIL).getFirst()
                    .attachments()
                    .getFirst()
                    .filename()).isEqualTo("요청서.pdf");
        }

        @Test
        @DisplayName("사본을 붙여 보냈으면 처리 기록에 \"사본 보냄(메일)\"이 저절로 남는다")
        void create_takedownWithRequest_recordsCopySent() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();

            // When
            long id = createdId(admin, createWithFiles(admin, TAKEDOWN, post, createFile("requestDocuments",
                    "요청서.pdf", PDF)));

            // Then
            List<String> kinds = get(admin, id).get("events")
                    .valueStream()
                    .map(event -> event.get("kind")
                            .asString() + ":"
                            + event.get("channel")
                                    .asString(""))
                    .toList();
            assertThat(kinds).contains("COPY_SENT:MAIL");
        }

        @Test
        @DisplayName("소명 자료는 보관만 하고 메일에 붙이지 않는다")
        void create_takedownWithAttachment_notMailed() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();

            // When
            createdId(admin, createWithFiles(admin, TAKEDOWN, post, createFile("attachments", "소명.pdf", PDF)));

            // Then
            assertThat(mailsTo(AUTHOR_EMAIL).getFirst()
                    .attachments()).isEmpty();
        }

        @Test
        @DisplayName("PDF·JPEG·PNG가 아닌 파일은 415로 받지 않고 요청도 등록하지 않는다")
        void create_unsupportedType_rejected() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();

            // When
            MockHttpServletResponse response = createWithFiles(admin, TAKEDOWN, post, createFile(
                    "requestDocuments", "요청서.pdf", "그냥 글".getBytes(StandardCharsets.UTF_8)));

            // Then
            assertThat(List.of(response.getStatus(), posts.blocked(post) ? 1 : 0)).containsExactly(415, 0);
        }

        @Test
        @DisplayName("악성프로그램이 든 파일은 422로 받지 않는다")
        void create_infectedFile_rejected() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            byte[] infected = "%PDF-1.4 X5O!P%@AP[4\\PZX54(P^)7CC)7}$EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*"
                    .getBytes(StandardCharsets.US_ASCII);

            // When
            MockHttpServletResponse response = createWithFiles(admin, TAKEDOWN, post, createFile(
                    "requestDocuments", "요청서.pdf", infected));

            // Then
            assertThat(response.getStatus()).isEqualTo(422);
        }

        @Test
        @DisplayName("받아 둔 서류 파일을 서버 백신이 지워 읽지 못하면 500이 아니라 422 blocked로 받지 않고 요청도 등록하지 않는다")
        void create_partRemovedByHostAntivirus_rejectedAsBlocked() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            MockMultipartFile removed = new MockMultipartFile("requestDocuments", "요청서.pdf",
                    MediaType.APPLICATION_OCTET_STREAM_VALUE, PDF) {

                @Override
                public InputStream getInputStream() throws IOException {
                    throw new NoSuchFileException("upload_0001.tmp");
                }
            };

            // When
            MockHttpServletResponse response = createWithFiles(admin, TAKEDOWN, post, removed);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), admin.json(response)
                    .get("code")
                    .asString(), String.valueOf(posts.blocked(post)))).containsExactly("422", "blocked", "false");
        }

        @Test
        @DisplayName("지워진 파트의 크기가 0으로 보여도(Tomcat은 그 순간의 파일 길이를 알린다) 빈 파일이 아니라 422 blocked다")
        void create_partRemovedWithZeroSize_rejectedAsBlocked() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            MockMultipartFile removed = new MockMultipartFile("requestDocuments", "요청서.pdf",
                    MediaType.APPLICATION_OCTET_STREAM_VALUE, PDF) {

                @Override
                public long getSize() {
                    return 0;
                }

                @Override
                public boolean isEmpty() {
                    return true;
                }

                @Override
                public InputStream getInputStream() throws IOException {
                    throw new NoSuchFileException("upload_0001.tmp");
                }
            };

            // When
            MockHttpServletResponse response = createWithFiles(admin, TAKEDOWN, post, removed);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), admin.json(response)
                    .get("code")
                    .asString())).containsExactly("422", "blocked");
        }

        @Test
        @DisplayName("빈 서류는 읽은 길이로 보고 400으로 받지 않는다")
        void create_emptyFile_rejectedAsEmpty() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();

            // When
            MockHttpServletResponse response = createWithFiles(admin, TAKEDOWN, post, createFile(
                    "requestDocuments", "요청서.pdf", new byte[0]));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }
    }

    @Nested
    @DisplayName("file 테스트")
    class FileTest {

        @Test
        @DisplayName("받은 서류는 재인증한 관리자만 풀어 본다")
        void file_withoutReauth_refused() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            long id = createdId(admin, createWithFiles(admin, TAKEDOWN, post, createFile("requestDocuments",
                    "요청서.pdf", PDF)));
            long fileId = get(admin, id).get("files")
                    .get(0)
                    .get("id")
                    .asLong();

            // When
            MockHttpServletResponse response = admin.get(ADMIN + "/" + id + "/files/" + fileId);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("재인증하면 원래 내용을 돌려준다")
        void file_reauthenticated_returnsContent() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            long id = createdId(admin, createWithFiles(admin, TAKEDOWN, post, createFile("requestDocuments",
                    "요청서.pdf", PDF)));
            long fileId = get(admin, id).get("files")
                    .get(0)
                    .get("id")
                    .asLong();

            // When
            JsonNode opened = admin.reauthenticate()
                    .json(admin.get(ADMIN + "/" + id + "/files/" + fileId));

            // Then
            assertThat(Base64.getDecoder()
                    .decode(opened.get("content")
                            .asString()))
                    .isEqualTo(PDF);
        }
    }

    @Nested
    @DisplayName("purge 테스트")
    class PurgeTest {

        private long closedCorrection(AdminBrowser admin) {
            long post = posts.create();
            long id = createdId(admin, createWithFiles(admin, CORRECTION, post, createFile("requestDocuments",
                    "시정요구서.pdf", PDF)));
            long version = get(admin, id).get("version")
                    .asLong();
            assertThat(admin.postJson(ADMIN + "/" + id + "/actions", "{\"action\":\"REMOVE\",\"version\":" + version
                    + "}")
                    .getStatus()).isEqualTo(200);
            return id;
        }

        @Test
        @DisplayName("설정 파일의 보관 기간(서류 6개월, 처리 경과 3년)이 지나지 않았으면 지우지 않는다")
        void purge_withinRetention_keeps() {
            // Given
            long id = closedCorrection(reportAdmin());
            clock.set(Instant.parse("2026-08-01T00:00:00Z"));

            // When
            requests.purge();

            // Then
            assertThat(db().sql("SELECT count(*) FROM kasl.legal_request_file WHERE request_id = :id")
                    .param("id", id)
                    .query(Integer.class)
                    .single()).isEqualTo(1);
        }

        @Test
        @DisplayName("요청서 사본의 보관 기간(설정 파일의 6개월)이 지나면 서류를 파기하고 처리 경과 기록은 남긴다")
        void purge_documentsExpired_destroysFilesKeepsRecord() {
            // Given
            long id = closedCorrection(reportAdmin());
            clock.set(Instant.parse("2026-10-07T00:00:00Z"));

            // When
            requests.purge();

            // Then
            assertThat(db().sql("""
                    SELECT (SELECT count(*) FROM kasl.legal_request_file WHERE request_id = :id) || ' '
                        || (SELECT count(*) FROM kasl.legal_request WHERE id = :id)
                        || ' ' || (SELECT count(*) FROM kasl.file_vault WHERE destroyed_at IS NULL)
                    """)
                    .param("id", id)
                    .query(String.class)
                    .single()).isEqualTo("0 1 0");
        }

        @Test
        @DisplayName("후보자의 이름은 암호화한 연락처에만 있고, 요청자 연락처의 보관 기간이 지나면 대상 글을 쓴 회원의 번호와 함께 지워진다")
        void purge_candidateDocumentsExpired_removesNameAndAuthor() throws Exception {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = createdId(admin, createWithFiles(admin, CANDIDATE, posts.create()));
            db().sql("UPDATE kasl.legal_request_target SET author_member_id = 77 WHERE request_id = :id")
                    .param("id", id)
                    .update();
            String plain = db().sql("""
                    SELECT (SELECT requester FROM kasl.legal_request WHERE id = :id) || ' '
                        || (SELECT agency_name FROM kasl.report WHERE legal_request_id = :id) || ' '
                        || (SELECT kind FROM kasl.legal_request_contact WHERE request_id = :id)
                    """)
                    .param("id", id)
                    .query(String.class)
                    .single();
            String shown = admin.reauthenticate()
                    .get(ADMIN + "/" + id + "/contacts")
                    .getContentAsString(StandardCharsets.UTF_8);
            // 따르기로 한 후보자의 삭제 요청은 등록할 때 글을 지우고 끝난다
            clock.set(Instant.parse("2026-10-07T00:00:00Z"));

            // When
            requests.purge();

            // Then
            assertThat(plain).isEqualTo("- election-candidate CANDIDATE");
            assertThat(shown).contains(CANDIDATE_NAME);
            assertThat(db().sql("""
                    SELECT (SELECT count(*) FROM kasl.legal_request WHERE id = :id) || ' '
                        || (SELECT count(*) FROM kasl.legal_request_contact WHERE request_id = :id) || ' '
                        || (SELECT count(author_member_id) FROM kasl.legal_request_target WHERE request_id = :id)
                    """)
                    .param("id", id)
                    .query(String.class)
                    .single()).as("요청, 연락처, 작성 회원의 번호")
                    .isEqualTo("1 0 0");
        }

        @Test
        @DisplayName("처리 경과 기록의 보관 기간(처리 기록의 기간, 테스트 구성은 권장 3년)이 지나면 요청을 지운다")
        void purge_recordsExpired_deletesRequest() {
            // Given
            long id = closedCorrection(reportAdmin());
            clock.set(Instant.parse("2029-04-07T00:00:00Z"));

            // When
            requests.purge();

            // Then
            assertThat(db().sql("SELECT count(*) FROM kasl.legal_request WHERE id = :id")
                    .param("id", id)
                    .query(Integer.class)
                    .single()).isZero();
        }

        @Test
        @DisplayName("분쟁 중이라 붙잡아 둔 요청은 보관 기간이 지나도 지우지 않는다")
        void purge_held_keeps() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = closedCorrection(admin);
            long version = get(admin, id).get("version")
                    .asLong();
            assertThat(admin.postJson(ADMIN + "/" + id + "/retention-hold", "{\"reason\":\"행정소송 진행 중\","
                    + "\"reviewOn\":\"2027-03-01\",\"version\":" + version + "}")
                    .getStatus()).isEqualTo(200);
            clock.set(Instant.parse("2029-06-01T00:00:00Z"));

            // When
            requests.purge();

            // Then
            assertThat(db().sql("SELECT count(*) FROM kasl.legal_request WHERE id = :id")
                    .param("id", id)
                    .query(Integer.class)
                    .single()).isEqualTo(1);
        }

        @Test
        @DisplayName("보류가 걸린 요청은 보관 기간이 지나도 기록·서류·막은 신고 행을 지우지 않고 보류가 끝나면 다음 실행이 지운다")
        void purge_requestUnderHold_keptUntilHoldEnds() {
            // Given
            long id = createClosedCorrection(reportAdmin());
            clock.set(Instant.parse("2029-06-01T00:00:00Z"));
            createHold(id, 30);

            // When
            requests.purge();
            reports.purgeRecords();
            String whileHeld = remaining(id);
            clock.set(Instant.parse("2029-07-02T00:00:00Z"));
            requests.purge();
            reports.purgeRecords();

            // Then
            assertThat(whileHeld + " / " + remaining(id)).isEqualTo("1 1 1 1 / 0 0 0 0");
        }

        @Test
        @DisplayName("붙잡아 둔 날이 1년보다 멀면 받지 않는다")
        void holdRetention_reviewTooFar_rejected() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = closedCorrection(admin);
            long version = get(admin, id).get("version")
                    .asLong();

            // When
            MockHttpServletResponse response = admin.postJson(ADMIN + "/" + id + "/retention-hold",
                    "{\"reason\":\"소송\",\"reviewOn\":\"2027-05-01\",\"version\":" + version + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }
    }

    @Nested
    @DisplayName("searchTargets 테스트")
    class SearchTargetsTest {

        @Test
        @DisplayName("보류 등록 화면은 기관 요청을 종류로 보이고 요청한 곳·문서 번호로 찾는다")
        void searchTargets_legalRequest_foundByRequesterAndDocumentNo() {
            // Given
            long id = createClosedCorrection(reportAdmin());
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            JsonNode types = admin.json(admin.get(HOLDS + "/types"));
            JsonNode byRequester = admin.json(admin.get(HOLDS + "/targets/legal-request?q=심의위원회"));
            JsonNode byDocumentNo = admin.json(admin.get(HOLDS + "/targets/legal-request?q=2026-0412"));

            // Then
            List<String> typeLabels = types.valueStream()
                    .map(type -> type.get("type")
                            .asString() + "="
                            + type.get("label")
                                    .asString())
                    .toList();
            List<String> found = List.of(byRequester, byDocumentNo)
                    .stream()
                    .map(result -> result.path("totalItems") + ":" + result.at("/items/0")
                            .get("id")
                            .asLong() + ":"
                            + result.at("/items/0")
                                    .get("label")
                                    .asString())
                    .toList();
            assertThat(typeLabels).contains("legal-request=기관 요청 기록");
            assertThat(found).containsExactly("1:" + id + ":방송미디어통신심의위원회", "1:" + id + ":방송미디어통신심의위원회");
            JsonNode shown = byRequester.at("/items/0");
            assertThat(shown.get("date")
                    .asString()).as("받은 날은 따로 보입니다")
                    .matches("20\\d\\d-\\d\\d-\\d\\d");
            assertThat(shown.get("status")
                    .asString() + " "
                    + shown.get("detail")
                            .asString())
                    .as("상태와 근거는 코드가 아니라 이름입니다")
                    .startsWith("끝남 ")
                    .doesNotContainPattern("[A-Z]{3}");
        }
    }

    @Nested
    @DisplayName("후보자의 이름을 두는 곳 테스트")
    class CandidateNameTest {

        @Test
        @DisplayName("보류 등록 화면의 찾기와 처리 기록·신고 기록 내려받기, 감사 기록에는 후보자의 이름 대신 후보자의 요청이라는 것만 나온다")
        void candidate_searchExportAudit_withoutName() throws Exception {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = createdId(admin, createWithFiles(admin, CANDIDATE, posts.create()));

            // When
            AdminBrowser superAdmin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            JsonNode found = superAdmin.json(superAdmin.get(HOLDS + "/targets/legal-request?q=" + id));
            String requestsCsv = admin.reauthenticate()
                    .get(ADMIN + "/export?from=2026-04-01&to=2026-04-30&reason=test")
                    .getContentAsString(StandardCharsets.UTF_8);
            String reportsCsv = admin.get("/api/admin/reports/export?from=2026-04-01&to=2026-04-30&reason=test")
                    .getContentAsString(StandardCharsets.UTF_8);
            String audit = db().sql("SELECT coalesce(string_agg(detail::text, ' '), '') FROM kasl_audit.audit_log")
                    .query(String.class)
                    .single();

            // Then
            assertThat(found.at("/items/0")
                    .get("label")
                    .asString()).contains("후보자");
            assertThat(requestsCsv).contains("후보자");
            assertThat(found + requestsCsv + reportsCsv + audit).doesNotContain("홍길동");
        }
    }

    @Nested
    @DisplayName("export 테스트")
    class ExportTest {

        @Test
        @DisplayName("처리 기록 내려받기에는 근거 열이 있고 연락처는 없다")
        void export_takedown_hasBasisColumnWithoutContacts() throws Exception {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            createdId(admin, createWithFiles(admin, TAKEDOWN, post));

            // When
            String csv = admin.reauthenticate()
                    .get(ADMIN + "/export?from=2026-04-01&to=2026-04-30&reason=test")
                    .getContentAsString(StandardCharsets.UTF_8);

            // Then
            assertThat(List.of(csv.contains("근거"), csv.contains("권리주장자의 복제·전송 중단 요청"), csv.contains(
                    CLAIMANT_EMAIL))).containsExactly(true, true, false);
        }

        @Test
        @DisplayName("주소가 없는 대상 글은 내부 값이 아니라 종류 이름과 번호로, 등록한 시각은 한국 시간으로 적는다")
        void export_targetWithoutAddress_usesTypeNameAndKoreanTime() throws Exception {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            createdId(admin, createWithFiles(admin, TAKEDOWN, post));

            // When
            String csv = admin.reauthenticate()
                    .get(ADMIN + "/export?from=2026-04-01&to=2026-04-30&reason=test")
                    .getContentAsString(StandardCharsets.UTF_8);

            // Then
            assertThat(csv).doesNotContain(GuestPosts.TYPE + ":")
                    .contains(" " + post + "번\"", "\"2026-04-06 09:00:00\"");
        }
    }

    @Nested
    @DisplayName("legalBlockBasis 테스트")
    class LegalBlockBasisTest {

        @Test
        @DisplayName("기관 요청으로 가린 글은 그 근거를 돌려준다")
        void legalBlockBasis_takedown_returnsBasis() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            createdId(admin, createWithFiles(admin, TAKEDOWN, post));

            // When / Then
            assertThat(lookup.legalBlockBasis(GuestPosts.TYPE, post)).contains("COPYRIGHT_TAKEDOWN");
        }

        @Test
        @DisplayName("가리지 않은 글은 빈 값이다")
        void legalBlockBasis_notBlocked_empty() {
            // Given
            long post = posts.create();

            // When / Then
            assertThat(lookup.legalBlockBasis(GuestPosts.TYPE, post)).isEmpty();
        }
    }

    @Nested
    @DisplayName("열람 기록 테스트")
    class ViewRecordTest {

        @Test
        @DisplayName("기관 요청을 열면 감사 기록의 대상이 신고 처리 메뉴가 아니라 기관 요청으로 남는다")
        void get_legalRequest_recordsLegalRequestAsTarget() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = createdId(admin, createWithFiles(admin, TAKEDOWN, posts.create()));

            // When
            admin.get(ADMIN + "/" + id);
            admin.get(ADMIN);

            // Then
            assertThat(db().sql("""
                    SELECT action || ' ' || target_type FROM kasl_audit.audit_log
                     WHERE action LIKE 'personal-data.%' ORDER BY id DESC LIMIT 2
                    """)
                    .query(String.class)
                    .list()).containsExactly("personal-data.list legal-request", "personal-data.view legal-request");
        }
    }

    @Nested
    @DisplayName("agentUnset 테스트")
    class AgentUnsetTest {

        @Test
        @DisplayName("수령인의 소속 부서를 적지 않으면 수령인을 갖추지 않은 것으로 본다(시행령 제44조 제1호)")
        void agentUnset_withoutDepartment_true() {
            // Given
            settings.set(CopyrightSettings.AGENT_NAME, "김수령", SettingChange.because("시험"));
            settings.set(CopyrightSettings.AGENT_PHONE, "02-000-0000", SettingChange.because("시험"));
            settings.set(CopyrightSettings.AGENT_FAX_STATUS, CopyrightFaxStatus.NONE, SettingChange.because("시험"));
            settings.set(CopyrightSettings.AGENT_FAX_NONE_REASON, "팩스 없음", SettingChange.because("시험"));
            settings.set(CopyrightSettings.AGENT_EMAIL, "copyright@example.org", SettingChange.because("시험"));
            settings.set(CopyrightSettings.AGENT_ADDRESS, "서울시 시험구 1", SettingChange.because("시험"));

            // When
            boolean unset = requests.agentUnset();

            // Then
            assertThat(unset).isTrue();
        }

        @Test
        @DisplayName("팩스 번호 칸에 값이 있어도 팩스를 고르지 않았으면 수령인을 갖추지 않은 것으로 본다(빈칸에 뜻을 싣지 않는다)")
        void agentUnset_faxNotChosen_true() {
            // Given
            fillAgentExceptFax();
            settings.set(CopyrightSettings.AGENT_FAX, "02-000-0001", SettingChange.because("시험"));

            // When
            boolean unset = requests.agentUnset();

            // Then
            assertThat(unset).isTrue();
        }

        @Test
        @DisplayName("팩스 없음을 고르고 이유를 적었으면 수령인을 갖춘 것으로 본다")
        void agentUnset_noFaxWithReason_false() {
            // Given
            fillAgentExceptFax();
            settings.set(CopyrightSettings.AGENT_FAX_STATUS, CopyrightFaxStatus.NONE, SettingChange.because("시험"));
            settings.set(CopyrightSettings.AGENT_FAX_NONE_REASON, "팩스가 없어 이메일로 받음", SettingChange.because("시험"));

            // When
            boolean unset = requests.agentUnset();

            // Then
            assertThat(unset).isFalse();
        }
    }

    private void fillAgentExceptFax() {
        settings.set(CopyrightSettings.AGENT_NAME, "김수령", SettingChange.because("시험"));
        settings.set(CopyrightSettings.AGENT_DEPARTMENT, "운영팀", SettingChange.because("시험"));
        settings.set(CopyrightSettings.AGENT_PHONE, "02-000-0000", SettingChange.because("시험"));
        settings.set(CopyrightSettings.AGENT_EMAIL, "copyright@example.org", SettingChange.because("시험"));
        settings.set(CopyrightSettings.AGENT_ADDRESS, "서울시 시험구 1", SettingChange.because("시험"));
    }

    private static String agentBody(String faxStatus, String fax, String reason, String version) {
        return "{\"name\":\"김수령\",\"department\":\"운영팀\",\"phone\":\"02-000-0000\",\"faxStatus\":\"" + faxStatus
                + "\",\"fax\":\"" + fax + "\",\"faxNoneReason\":\"" + reason
                + "\",\"email\":\"copyright@example.org\",\"address\":\"서울시 시험구 1\",\"version\":\"" + version + "\"}";
    }

    private static MockHttpServletResponse putAgent(AdminBrowser browser, String body) {
        return browser.perform(MockMvcRequestBuilders.put("/api/admin/copyright-agent")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    @Nested
    @DisplayName("수령인 폼 API 테스트")
    class CopyrightAgentApiTest {

        @Test
        @DisplayName("일곱 칸을 한 번에 저장하면 수령인을 갖춘 것이 되고 바뀐 키마다 감사 기록이 남는다")
        void update_allFields_completeAndAuditedPerKey() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = putAgent(browser, agentBody("NONE", "", "팩스가 없어 이메일로 받음",
                    settingsVersion()));

            // Then
            assertThat(List.of(response.getStatus(), requests.agentUnset(), settingAudits())).containsExactly(200,
                    false, 7L);
        }

        @Test
        @DisplayName("팩스 없음인데 이유가 없으면 400이고 아무것도 바뀌지 않는다")
        void update_noFaxWithoutReason_rejectedWithoutChange() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = putAgent(browser, agentBody("NONE", "", "", settingsVersion()));

            // Then
            assertThat(List.of(response.getStatus(), settings.get(CopyrightSettings.AGENT_NAME))).containsExactly(400,
                    "");
        }

        @Test
        @DisplayName("팩스 번호 있음을 고르면 전에 적은 팩스가 없는 사유를 지운다")
        void update_numberChosen_clearsNoneReason() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            settings.set(CopyrightSettings.AGENT_FAX_NONE_REASON, "옛 이유", SettingChange.because("시험"));
            String version = settingsVersion();

            // When
            putAgent(browser, agentBody("NUMBER", "02-000-0001", "옛 이유", version));

            // Then
            assertThat(List.of(settings.get(CopyrightSettings.AGENT_FAX), settings.get(
                    CopyrightSettings.AGENT_FAX_NONE_REASON))).containsExactly("02-000-0001", "");
        }

        @Test
        @DisplayName("부서 없음을 고르면 보낸 소속 부서 대신 \"대표\"로 채우고 선택을 설정 변경 기록에 남긴다")
        void update_noDepartment_fillsRepresentative() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            String body = agentBody("NONE", "", "팩스가 없어 이메일로 받음", settingsVersion()).replace("}",
                    ",\"noDepartment\":true}");

            // When
            MockHttpServletResponse response = putAgent(browser, body);

            // Then
            long choiceAudits = db().sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'setting.change'"
                    + " AND target_id = 'kasl.copyright.agent.no-department'")
                    .query(Long.class)
                    .single();
            assertThat(List.of(response.getStatus(), settings.get(CopyrightSettings.AGENT_DEPARTMENT), settings.get(
                    CopyrightSettings.AGENT_NO_DEPARTMENT), requests.agentUnset(), choiceAudits)).containsExactly(200,
                            "대표", true, false, 1L);
        }

        @Test
        @DisplayName("화면이 읽은 뒤 다른 사람이 바꿨으면 409다")
        void update_staleVersion_conflict() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = putAgent(browser, agentBody("NONE", "", "이유", "9.9.9.9.9.9.9.9"));

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        private long settingAudits() {
            return db().sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'setting.change'"
                    + " AND target_id LIKE 'kasl.copyright.agent.%' AND detail->>'reason' IS NULL")
                    .query(Long.class)
                    .single();
        }

        private String settingsVersion() {
            StringBuilder version = new StringBuilder();
            for (SettingKey<?> key : CopyrightSettings.all()) {
                if (!version.isEmpty()) {
                    version.append('.');
                }
                version.append(settings.find(key, null)
                        .version());
            }
            return version.toString();
        }
    }

    @Nested
    @DisplayName("저작권 보호 안내 페이지 테스트")
    class CopyrightPageTest {

        @Test
        @DisplayName("수령인을 적었으면 첫 HTML에 수령인과 중단 요청 방법이 있다")
        void page_agentConfigured_rendersAgent() throws Exception {
            // Given
            settings.set(CopyrightSettings.AGENT_NAME, "김수령", SettingChange.because("시험"));
            settings.set(CopyrightSettings.AGENT_DEPARTMENT, "운영팀", SettingChange.because("시험"));
            settings.set(CopyrightSettings.AGENT_PHONE, "02-000-0000", SettingChange.because("시험"));
            settings.set(CopyrightSettings.AGENT_FAX_STATUS, CopyrightFaxStatus.NONE, SettingChange.because("시험"));
            settings.set(CopyrightSettings.AGENT_FAX_NONE_REASON, "팩스 없음", SettingChange.because("시험"));
            settings.set(CopyrightSettings.AGENT_EMAIL, "copyright@example.org", SettingChange.because("시험"));
            settings.set(CopyrightSettings.AGENT_ADDRESS, "서울시 시험구 1", SettingChange.because("시험"));

            // When
            String html = admins.newBrowser()
                    .get("/copyright")
                    .getContentAsString(StandardCharsets.UTF_8);

            // Then
            assertThat(List.of(html.contains("copyright@example.org"), html.contains("별지 제40호서식"), html.contains(
                    "수령인 정보를 준비하고 있습니다"))).containsExactly(true, true, false);
        }

        @Test
        @DisplayName("수령인을 적지 않았으면 준비 중이고 색인하지 않는다")
        void page_agentUnset_preparingNoindex() throws Exception {
            // When
            String html = admins.newBrowser()
                    .get("/copyright")
                    .getContentAsString(StandardCharsets.UTF_8);

            // Then
            assertThat(List.of(html.contains("수령인 정보를 준비하고 있습니다"), html.contains("noindex"))).containsExactly(
                    true, true);
        }
    }

    @Nested
    @DisplayName("addFiles 테스트")
    class AddFilesTest {

        @Test
        @DisplayName("등록한 뒤 받은 요청서를 더하면 서류 목록에 남는다")
        void addFiles_requestDocument_isListed() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = createdId(admin, admin.postJson(ADMIN, body(TAKEDOWN, posts.create())));

            // When
            MockHttpServletResponse response = addFile(admin, id, "REQUEST", "늦게 받은 요청서.pdf");

            // Then
            JsonNode file = get(admin, id).at("/files/0");
            assertThat(response.getStatus() + " " + file.path("kind")
                    .asString() + " "
                    + file.path("name")
                            .asString())
                    .isEqualTo("200 REQUEST 늦게 받은 요청서.pdf");
        }
    }

    @Nested
    @DisplayName("sendCopy 테스트")
    class SendCopyTest {

        private MockHttpServletResponse sendCopy(AdminBrowser admin, long id, String kind) {
            return admin.postJson(ADMIN + "/" + id + "/copies",
                    "{\"kind\":\"" + kind + "\",\"version\":" + get(admin, id)
                            .get("version")
                            .asLong() + "}");
        }

        private void act(AdminBrowser admin, long id, String fields) {
            MockHttpServletResponse response = admin.postJson(ADMIN + "/" + id + "/actions", "{" + fields
                    + ",\"version\":" + get(admin, id).get("version")
                            .asLong()
                    + "}");
            assertThat(response.getStatus()).as("할 일 응답")
                    .isEqualTo(200);
        }

        private static List<String> attachments(List<MailMessage> sent) {
            return sent.stream()
                    .flatMap(mail -> mail.attachments()
                            .stream())
                    .map(MailAttachment::filename)
                    .toList();
        }

        @Test
        @DisplayName("늦게 받은 요청서의 사본을 보내면 작성자에게 첨부로 가고 처리 기록에 남는다")
        void sendCopy_request_mailsAuthorAndRecords() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = createdId(admin, admin.postJson(ADMIN, body(TAKEDOWN, posts.create())));
            addFile(admin, id, "REQUEST", "요청서.pdf");

            // When
            MockHttpServletResponse response = sendCopy(admin, id, "REQUEST");

            // Then
            assertThat(response.getStatus() + " " + attachments(mailsTo(AUTHOR_EMAIL)) + " " + get(admin, id).get(
                    "events")
                    .toString()
                    .contains("COPY_SENT")).isEqualTo("200 [요청서.pdf] true");
        }

        @Test
        @DisplayName("재개를 인정한 뒤 받은 재개 요청서의 사본은 권리주장자에게 첨부로 간다")
        void sendCopy_resumeRequest_mailsClaimant() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = createdId(admin, admin.postJson(ADMIN, body(TAKEDOWN, posts.create())));
            act(admin, id, "\"action\":\"NOTICE_DONE\"");
            act(admin, id, "\"action\":\"RESUME_REQUESTED\",\"party\":{\"name\":\"시험게시자\"}");
            act(admin, id, "\"action\":\"RESUME_DECISION\",\"accept\":true,\"resumeOn\":\"2026-04-14\"");
            addFile(admin, id, "RESUME_REQUEST", "재개 요청서.pdf");

            // When
            MockHttpServletResponse response = sendCopy(admin, id, "RESUME_REQUEST");

            // Then
            assertThat(response.getStatus() + " " + attachments(mailsTo(CLAIMANT_EMAIL))).isEqualTo(
                    "200 [재개 요청서.pdf]");
        }
    }

    @Nested
    @DisplayName("releaseRetention 테스트")
    class ReleaseRetentionTest {

        @Test
        @DisplayName("붙잡아 둔 기록을 풀면 이유와 다시 확인할 날이 지워지고 처리 기록에 푼 일이 남는다")
        void releaseRetention_heldRequest_clearsHold() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = createClosedCorrection(admin);
            JsonNode held = admin.json(admin.postJson(ADMIN + "/" + id + "/retention-hold",
                    "{\"reason\":\"소송 진행 중\",\"reviewOn\":\"2026-10-06\",\"version\":" + get(admin, id).get("version")
                            .asLong() + "}"));

            // When
            MockHttpServletResponse response = admin.delete(ADMIN + "/" + id + "/retention-hold?version=" + held.get(
                    "version")
                    .asLong());

            // Then
            JsonNode released = get(admin, id);
            assertThat(held.get("retentionHoldReason")
                    .asString() + " " + response.getStatus() + " "
                    + released.get("retentionHoldReason")
                            .isNull()
                    + " " + released.get("retentionHoldReviewOn")
                            .isNull()
                    + " " + released.get("events")
                            .toString()
                            .contains("RETENTION_RELEASED"))
                    .isEqualTo("소송 진행 중 200 true true true");
        }
    }

    private MockHttpServletResponse addFile(AdminBrowser admin, long id, String kind, String name) {
        return admin.perform(MockMvcRequestBuilders.multipart(ADMIN + "/" + id + "/files")
                .file(createFile("files", name, PDF))
                .param("kind", kind));
    }
}
