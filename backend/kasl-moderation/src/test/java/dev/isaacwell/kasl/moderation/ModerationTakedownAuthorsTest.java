package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailAttachment;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.GuestPosts;
import dev.isaacwell.kasl.moderation.internal.LegalRequests;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.retention.RetainedSnapshot;
import dev.isaacwell.kasl.retention.RetentionHold;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RetentionHoldRequests;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/**
 * 게시자가 여럿인 저작권 게시중단. 통보받은 날, 재개 요청 기간, 재개 판단, 재개예정일은 조문이 모두 "통보를 받은 복제·전송자"를 기준으로 정한다(저작권법 제103조 ③, 시행령 제42조·제43조): 요청을
 * 게시자마다 나누고, 한 사람의 재개가 다른 사람의 글에 미치지 않는지 본다. 받은 서류는 복사하지 않고 함께 쓴다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class, ModerationGuestReportTest.Targets.class})
class ModerationTakedownAuthorsTest {

    private static final String ADMIN = "/api/admin/legal-requests";

    private static final String CLAIMANT_EMAIL = "claimant-0412@example.com";

    private static final String EMAIL_A = "author-a@example.com";

    private static final String EMAIL_B = "author-b@example.com";

    /** 2026-04-06(월) 9시(한국 시간). 통보를 이날 받으면 재개 요청 기간은 2026-05-06까지다. */
    private static final Instant MONDAY = Instant.parse("2026-04-06T00:00:00Z");

    private static final byte[] PDF = "%PDF-1.4 시험 중단 요청서".getBytes(StandardCharsets.UTF_8);

    private static final String TAKEDOWN = "\"basis\":\"COPYRIGHT_TAKEDOWN\",\"measure\":\"STOP\","
            + "\"work\":\"시험 저작물\",\"claimant\":{\"name\":\"시험권리자\",\"phone\":\"010-0000-0412\",\"email\":\""
            + CLAIMANT_EMAIL + "\"}";

    private static final String TAKEDOWN_WITHOUT_EMAIL = "\"basis\":\"COPYRIGHT_TAKEDOWN\",\"measure\":\"STOP\","
            + "\"work\":\"시험 저작물\",\"claimant\":{\"name\":\"시험권리자\"}";

    private static final String RESUME = "\"action\":\"RESUME_REQUESTED\",\"party\":{\"name\":\"시험게시자\"}";

    private static final String REJECT = "\"action\":\"RESUME_DECISION\",\"accept\":false,\"notifyRejection\":false,"
            + "\"reason\":\"권리를 확인할 수 없음\"";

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
    private RetentionHoldOperations holds;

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
    }

    private static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private static long count(String table) {
        // 표 이름은 이 클래스의 상수뿐이다
        return db().sql("SELECT count(*) FROM " + table)
                .query(Long.class)
                .single();
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE", "reports:EXPORT");
    }

    /** 그 시각으로 옮기고 다시 로그인한다(관리자 세션은 시각을 넘기면 끝난다). */
    private AdminBrowser reportAdminAt(String instant) {
        clock.set(Instant.parse(instant));
        return reportAdmin();
    }

    private long createPost(long memberId, String email) {
        long post = posts.create();
        posts.writtenBy(post, memberId);
        posts.noticeTo(post, email);
        posts.publishAt(post, "/시험글/" + post);
        return post;
    }

    private static String body(String fields, List<Long> postIds) {
        List<String> targets = new ArrayList<>();
        for (long post : postIds) {
            targets.add("{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + post + "}");
        }
        return "{" + fields + ",\"receivedOn\":\"2026-04-06\",\"targets\":[" + String.join(",", targets) + "]}";
    }

    private JsonNode created(AdminBrowser admin, String fields, Long... postIds) {
        MockHttpServletResponse response = admin.postJson(ADMIN, body(fields, List.of(postIds)));
        assertThat(response.getStatus()).as("등록 응답")
                .isEqualTo(201);
        return admin.json(response);
    }

    private JsonNode createdWithFiles(AdminBrowser admin, String fields, Long... postIds) {
        MockHttpServletResponse response = admin.perform(MockMvcRequestBuilders.multipart(ADMIN + "/with-files")
                .file(new MockMultipartFile("request", "", MediaType.APPLICATION_JSON_VALUE, body(fields, List.of(
                        postIds)).getBytes(StandardCharsets.UTF_8)))
                .file(new MockMultipartFile("requestDocuments", "중단 요청서.pdf", MediaType.APPLICATION_OCTET_STREAM_VALUE,
                        PDF))
                .file(new MockMultipartFile("attachments", "본인 확인.pdf", MediaType.APPLICATION_OCTET_STREAM_VALUE,
                        PDF)));
        assertThat(response.getStatus()).as("서류와 함께 등록한 응답")
                .isEqualTo(201);
        return admin.json(response);
    }

    private static List<Long> ids(JsonNode created) {
        List<Long> ids = new ArrayList<>();
        created.get("requests")
                .forEach(request -> ids.add(request.get("id")
                        .asLong()));
        return ids;
    }

    private JsonNode get(AdminBrowser admin, long id) {
        return admin.json(admin.get(ADMIN + "/" + id));
    }

    private static List<Long> targetRows(JsonNode view) {
        List<Long> rows = new ArrayList<>();
        view.get("targets")
                .forEach(target -> rows.add(target.get("id")
                        .asLong()));
        return rows;
    }

    private static List<Long> targetPosts(JsonNode view) {
        List<Long> rows = new ArrayList<>();
        view.get("targets")
                .forEach(target -> rows.add(target.get("targetId")
                        .asLong()));
        return rows;
    }

    private static List<String> strings(JsonNode array, String field) {
        List<String> values = new ArrayList<>();
        array.forEach(item -> values.add(item.get(field)
                .asString()));
        return values;
    }

    private static List<String> actions(JsonNode view) {
        List<String> values = new ArrayList<>();
        view.get("actions")
                .forEach(action -> values.add(action.asString()));
        return values;
    }

    private static String stage(JsonNode view) {
        return view.get("stage")
                .asString() + " "
                + view.get("stageOn")
                        .asString();
    }

    private MockHttpServletResponse act(AdminBrowser admin, long id, String fields) {
        return admin.postJson(ADMIN + "/" + id + "/actions", "{" + fields + ",\"version\":" + get(admin, id).get(
                "version")
                .asLong() + "}");
    }

    private void acted(AdminBrowser admin, long id, String fields) {
        MockHttpServletResponse response = act(admin, id, fields);
        assertThat(response.getStatus()).as(fields)
                .isEqualTo(200);
    }

    private MockHttpServletResponse split(AdminBrowser admin, long id, List<Long> targets) {
        return admin.postJson(ADMIN + "/" + id + "/split", "{\"targetIds\":" + targets + ",\"version\":" + get(admin,
                id).get("version")
                .asLong() + "}");
    }

    private void addResumeDocument(AdminBrowser admin, long id, String name) {
        MockHttpServletResponse response = admin.perform(MockMvcRequestBuilders.multipart(ADMIN + "/" + id + "/files")
                .file(new MockMultipartFile("files", name, MediaType.APPLICATION_OCTET_STREAM_VALUE, PDF))
                .param("kind", "RESUME_REQUEST"));
        assertThat(response.getStatus()).as("서류 추가 응답")
                .isEqualTo(200);
    }

    private List<MailMessage> mailsTo(String address) {
        outbox.deliverPending();
        return mails.to(address);
    }

    private static List<String> attachments(MailMessage mail) {
        return mail.attachments()
                .stream()
                .map(MailAttachment::filename)
                .toList();
    }

    private static List<String> audits(String action, String detail) {
        return db().sql("SELECT coalesce(detail->>:key, '') AS value FROM kasl_audit.audit_log WHERE action = :action "
                + "ORDER BY id")
                .param("key", detail)
                .param("action", action)
                .query((result, rowNumber) -> result.getString("value"))
                .list();
    }

    @Nested
    @DisplayName("create 테스트")
    class CreateTest {

        @Test
        @DisplayName("회원의 글은 회원마다, 회원이 쓰지 않은 글은 글마다 요청을 만들고 접수 번호가 같으며, 신고 행은 자기 요청을 가리킨다")
        void create_severalAuthors_oneRequestPerAuthor() {
            // Given
            AdminBrowser admin = reportAdmin();
            long first = createPost(101, EMAIL_A);
            long other = createPost(102, EMAIL_B);
            long second = createPost(101, EMAIL_A);
            long guest = posts.create();
            long sameEmailGuest = posts.create();

            // When
            JsonNode created = created(admin, TAKEDOWN, first, guest, other, second, sameEmailGuest);

            // Then
            List<List<Long>> groups = new ArrayList<>();
            List<Long> intakes = new ArrayList<>();
            created.get("requests")
                    .forEach(view -> {
                        groups.add(targetPosts(view));
                        intakes.add(view.get("intakeNo")
                                .asLong());
                    });
            long intake = created.get("intakeNo")
                    .asLong();
            assertThat(groups).containsExactly(List.of(first, second), List.of(guest), List.of(other), List.of(
                    sameEmailGuest));
            assertThat(intakes).containsExactly(intake, intake, intake, intake);
            assertThat(List.of(first, second, guest, other, sameEmailGuest)).allMatch(posts::blocked);
            assertThat(db().sql("""
                    SELECT count(*) FROM kasl.report r
                      JOIN kasl.legal_request_target t ON t.report_id = r.id AND t.request_id = r.legal_request_id
                    """)
                    .query(Long.class)
                    .single()).as("신고 행이 자기 글의 요청을 가리킵니다")
                    .isEqualTo(5);
            assertThat(strings(created.get("requests")
                    .get(0)
                    .get("siblings"), "id")).containsExactlyElementsOf(ids(created).subList(1, 4)
                            .stream()
                            .map(String::valueOf)
                            .toList());
            assertThat(audits("copyright.stop", "requests")).containsExactly("4", "4", "4", "4");
        }

        @Test
        @DisplayName("글 하나가 없으면 요청·신고 행·보관본을 하나도 만들지 않는다")
        void create_missingTarget_createsNothing() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = createPost(101, EMAIL_A);

            // When
            MockHttpServletResponse response = admin.perform(MockMvcRequestBuilders.multipart(ADMIN + "/with-files")
                    .file(new MockMultipartFile("request", "", MediaType.APPLICATION_JSON_VALUE, body(TAKEDOWN, List
                            .of(post, 9999L)).getBytes(StandardCharsets.UTF_8)))
                    .file(new MockMultipartFile("requestDocuments", "중단 요청서.pdf",
                            MediaType.APPLICATION_OCTET_STREAM_VALUE, PDF)));

            // Then
            assertThat(response.getStatus() + " " + count("kasl.legal_request") + " " + count("kasl.report") + " "
                    + count("kasl.file_vault") + " " + posts.blocked(post)).isEqualTo("400 0 0 0 false");
        }

        @Test
        @DisplayName("다른 근거는 게시자가 달라도 요청 하나이고 접수 번호를 받는다")
        void create_otherBasis_singleRequest() {
            // Given
            AdminBrowser admin = reportAdmin();

            // When
            JsonNode created = created(admin,
                    "\"basis\":\"ELECTION\",\"measure\":\"DELETE\",\"requester\":\"시험시선거관리위원회\","
                            + "\"dueOn\":\"2026-04-07\"",
                    createPost(101, EMAIL_A), createPost(102, EMAIL_B));

            // Then
            JsonNode view = created.get("requests")
                    .get(0);
            assertThat(created.get("requests")
                    .size() + " " + targetPosts(view).size() + " "
                    + (view.get("intakeNo")
                            .asLong() > 0))
                    .isEqualTo("1 2 true");
        }

        @Test
        @DisplayName("권리주장자에게는 모든 위치를 적은 메일 한 통을 보내고, 통보한 사실은 요청마다 적는다")
        void create_severalAuthors_claimantGetsOneMail() {
            // Given
            AdminBrowser admin = reportAdmin();
            long first = createPost(101, EMAIL_A);
            long other = createPost(102, EMAIL_B);

            // When
            JsonNode created = created(admin, TAKEDOWN, first, other);

            // Then
            List<MailMessage> sent = mailsTo(CLAIMANT_EMAIL);
            assertThat(sent).hasSize(1);
            assertThat(sent.get(0)
                    .text()).contains("/" + first)
                    .contains("/" + other);
            for (long id : ids(created)) {
                assertThat(strings(get(admin, id).get("events"), "kind")).containsOnlyOnce("CLAIMANT_NOTIFIED");
            }
        }

        @Test
        @DisplayName("게시자에게는 자기 글의 위치만 적고 요청서 사본을 붙여 보낸다")
        void create_severalAuthors_authorMailHasOwnPostsOnly() {
            // Given
            AdminBrowser admin = reportAdmin();
            long first = createPost(101, EMAIL_A);
            long other = createPost(102, EMAIL_B);

            // When
            createdWithFiles(admin, TAKEDOWN, first, other);

            // Then
            List<MailMessage> toA = mailsTo(EMAIL_A);
            List<MailMessage> toB = mailsTo(EMAIL_B);
            assertThat(toA.size() + " " + toB.size()).isEqualTo("1 1");
            assertThat(posts.publicPath(first) + " " + posts.publicPath(other)).isEqualTo("/시험글/" + first
                    + " /시험글/" + other);
            assertThat(toA.get(0)
                    .text()
                    .lines()
                    .filter(line -> line.startsWith("위치(주소)"))).singleElement()
                    .asString()
                    .endsWith("/" + first);
            assertThat(toB.get(0)
                    .text()
                    .lines()
                    .filter(line -> line.startsWith("위치(주소)"))).singleElement()
                    .asString()
                    .endsWith("/" + other);
            assertThat(attachments(toA.get(0)) + " " + attachments(toB.get(0))).isEqualTo("[중단 요청서.pdf] [중단 요청서.pdf]");
        }

        @Test
        @DisplayName("영어로 받는 게시자의 중단 통보에는 영어 화면의 주소를 적고 홑따옴표가 사라지지 않는다")
        void create_authorReadsEnglish_mailHasEnglishAddress() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = createPost(101, EMAIL_A);
            posts.noticeIn(post, "en");

            // When
            created(admin, TAKEDOWN, post);

            // Then
            assertThat(mailsTo(EMAIL_A)).singleElement()
                    .satisfies(mail -> assertThat(mail.text()).contains("/en/시험글/" + post,
                            "the site’s designated recipient"));
        }

        @Test
        @DisplayName("받은 서류는 파일마다 한 번만 보관하고 요청마다 이으며, 어느 요청에서나 열리고 연 요청의 번호가 감사 로그에 남는다")
        void create_severalAuthors_shareVaultedDocuments() {
            // Given
            AdminBrowser admin = reportAdmin();

            // When
            JsonNode created = createdWithFiles(admin, TAKEDOWN, createPost(101, EMAIL_A), createPost(102, EMAIL_B));

            // Then
            assertThat(count("kasl.file_vault") + " " + count("kasl.legal_request_file") + " " + audits(
                    "file.vault.seal", "owner")).isEqualTo("2 4 [legal-request-intake#" + created.get("intakeNo")
                            .asLong() + ", legal-request-intake#"
                            + created.get("intakeNo")
                                    .asLong()
                            + "]");
            admin.reauthenticate();
            for (long id : ids(created)) {
                long fileId = get(admin, id).get("files")
                        .get(0)
                        .get("id")
                        .asLong();
                assertThat(admin.get(ADMIN + "/" + id + "/files/" + fileId)
                        .getStatus()).isEqualTo(200);
            }
            assertThat(audits("file.vault.view", "legal_request_id")).containsExactlyElementsOf(ids(created).stream()
                    .map(String::valueOf)
                    .toList());
        }
    }

    @Nested
    @DisplayName("act 테스트: 권리주장자의 요청 철회")
    class WithdrawTest {

        private static final String WITHDRAW = "\"action\":\"WITHDRAWN\",\"note\":\"권리주장자가 이메일로 철회함\"";

        private static final String ACCEPT = "\"action\":\"RESUME_DECISION\",\"accept\":true,"
                + "\"resumeOn\":\"2026-04-14\"";

        /** 등록한 요청을 그 단계까지 옮긴다. 시각이 바뀌므로 다시 로그인한 관리자를 준다. */
        private AdminBrowser moveTo(AdminBrowser admin, long id, String stage) {
            if ("NOTICE_PENDING".equals(stage)) {
                return admin;
            }
            acted(admin, id, "\"action\":\"NOTICE_DONE\"");
            if ("RESUME_WINDOW".equals(stage)) {
                return admin;
            }
            if ("AWAITING_DISPOSITION".equals(stage) || "KEPT".equals(stage)) {
                AdminBrowser later = reportAdminAt("2026-05-07T00:00:00Z");
                requests.runScheduled();
                if ("KEPT".equals(stage)) {
                    acted(later, id, "\"action\":\"KEEP\",\"reason\":\"분쟁 중\",\"recheckOn\":\"2026-06-01\"");
                }
                return later;
            }
            acted(admin, id, RESUME);
            if ("RESUME_DECISION".equals(stage)) {
                return admin;
            }
            acted(admin, id, ACCEPT);
            if ("SUIT".equals(stage)) {
                acted(admin, id, "\"action\":\"SUIT_FILED\",\"channel\":\"시험지방법원\",\"result\":\"2026가합1\"");
            }
            return admin;
        }

        private String events(AdminBrowser admin, long id) {
            return strings(get(admin, id).get("events"), "kind").toString();
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"NOTICE_PENDING", "RESUME_WINDOW", "RESUME_DECISION", "RESUME_SCHEDULED", "SUIT",
                "AWAITING_DISPOSITION", "KEPT"})
        @DisplayName("어느 단계에서든 철회를 기록하면 글을 바로 다시 공개하고 끝내며, 그 뒤 매시 작업과 점검 알림은 이 요청을 다시 다루지 않는다")
        void act_withdrawnAtAnyStage_restoresAndStaysClosed(String stage) {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = createPost(101, EMAIL_A);
            long id = ids(created(admin, TAKEDOWN, post)).get(0);
            admin = moveTo(admin, id, stage);
            String before = stage(get(admin, id));
            outbox.deliverPending();
            mails.clear();

            // When
            acted(admin, id, WITHDRAW);

            // Then
            assertThat(before).startsWith(stage);
            JsonNode closed = get(admin, id);
            assertThat(posts.blocked(post)).isFalse();
            assertThat(closed.get("status")
                    .asString()).isEqualTo("CLOSED");
            assertThat(actions(closed)).isEmpty();
            String recorded = events(admin, id);
            assertThat(recorded).endsWith("WITHDRAWN, AUTHOR_REOPEN_NOTIFIED]");
            // 재개예정일, 재개 요청 기간, 다시 확인할 날이 모두 지난 뒤
            for (String at : List.of("2026-04-14T00:00:00Z", "2026-05-08T00:00:00Z", "2026-06-02T00:00:00Z")) {
                clock.set(Instant.parse(at));
                assertThat(requests.runScheduled()).as(at)
                        .isZero();
            }
            LegalRequests.Alerts alerts = requests.alerts();
            assertThat(alerts.disposition() + alerts.resumeTomorrow() + alerts.resumeDecision()
                    .count()
                    + alerts.due()
                            .count()
                    + alerts.overdue()
                            .count())
                    .isZero();
            assertThat(events(reportAdmin(), id)).isEqualTo(recorded);
            assertThat(posts.blocked(post)).isFalse();
            outbox.deliverPending();
            assertThat(mails.to(EMAIL_A)).as("중단한 것을 알린 게시자에게 다시 공개했다고 한 번 알립니다")
                    .singleElement()
                    .extracting(MailMessage::subject)
                    .asString()
                    .endsWith("다시 공개되었습니다");
            assertThat(mails.to(CLAIMANT_EMAIL)).isEmpty();
        }

        @Test
        @DisplayName("나눈 뒤 한쪽만 철회하면 그 글만 다시 공개되고, 다른 쪽은 단계와 기한 그대로 가려져 있다")
        void act_splitWithdrawn_restoresOnlyThat() {
            // Given
            AdminBrowser admin = reportAdmin();
            long kept = createPost(101, EMAIL_A);
            long moved = createPost(101, EMAIL_A);
            long id = ids(created(admin, TAKEDOWN, kept, moved)).get(0);
            acted(admin, id, "\"action\":\"NOTICE_DONE\"");
            assertThat(split(admin, id, List.of(targetRows(get(admin, id)).get(1))).getStatus()).isEqualTo(200);
            long created = get(admin, id).get("siblings")
                    .get(0)
                    .get("id")
                    .asLong();

            // When
            acted(admin, created, WITHDRAW);

            // Then
            assertThat(posts.blocked(kept) + " " + posts.blocked(moved)).isEqualTo("true false");
            assertThat(stage(get(admin, id))).isEqualTo("RESUME_WINDOW 2026-05-06");
            assertThat(actions(get(admin, id))).contains("WITHDRAWN", "RESUME_REQUESTED");
        }

        @Test
        @DisplayName("같은 글을 다른 요청으로도 가렸으면 철회해도 가려져 있고, 그 요청까지 철회해야 다시 공개된다")
        void act_withdrawnWhileOtherBlocks_staysBlocked() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = createPost(101, EMAIL_A);
            long first = ids(created(admin, TAKEDOWN, post)).get(0);
            long second = ids(created(admin, TAKEDOWN, post)).get(0);

            // When
            acted(admin, first, WITHDRAW);
            boolean afterFirst = posts.blocked(post);
            acted(admin, second, WITHDRAW);

            // Then
            assertThat(afterFirst).isTrue();
            assertThat(posts.blocked(post)).isFalse();
        }

        @Test
        @DisplayName("재개를 기다리다 철회한 뒤 같은 글에 새 요청이 오면, 앞 요청의 재개예정일이 되어도 새 요청으로 가린 글을 풀지 않는다")
        void runScheduled_withdrawnBeforeResumeDate_keepsNewBlock() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = createPost(101, EMAIL_A);
            long id = ids(created(admin, TAKEDOWN, post)).get(0);
            admin = moveTo(admin, id, "RESUME_SCHEDULED");
            acted(admin, id, WITHDRAW);
            created(admin, TAKEDOWN, post);

            // When
            clock.set(Instant.parse("2026-04-14T00:00:00Z"));
            requests.runScheduled();

            // Then
            assertThat(posts.blocked(post)).isTrue();
        }
    }

    @Nested
    @DisplayName("act 테스트: 게시자마다 따로 가는 절차")
    class ActPerAuthorTest {

        @Test
        @DisplayName("한 게시자의 통보·재개는 다른 게시자의 단계와 기한, 글에 미치지 않고, 두 게시자 모두 재개를 요청할 수 있다")
        void act_oneAuthorResumes_otherStaysStopped() {
            // Given
            AdminBrowser admin = reportAdmin();
            long postA = createPost(101, EMAIL_A);
            long postB = createPost(102, EMAIL_B);
            List<Long> ids = ids(created(admin, TAKEDOWN, postA, postB));
            long a = ids.get(0);
            long b = ids.get(1);
            acted(admin, a, "\"action\":\"NOTICE_DONE\",\"on\":\"2026-04-06\"");
            String untouched = stage(get(admin, b));
            admin = reportAdminAt("2026-04-08T00:00:00Z");
            acted(admin, b, "\"action\":\"NOTICE_DONE\",\"on\":\"2026-04-08\"");
            String windows = stage(get(admin, a)) + " / " + stage(get(admin, b));

            // When
            acted(admin, a, RESUME);
            acted(admin, a, "\"action\":\"RESUME_DECISION\",\"accept\":true,\"resumeOn\":\"2026-04-16\"");
            String afterA = stage(get(admin, b));
            admin = reportAdminAt("2026-04-16T00:00:00Z");
            requests.runScheduled();

            // Then
            assertThat(untouched).startsWith("NOTICE_PENDING");
            assertThat(windows).isEqualTo("RESUME_WINDOW 2026-05-06 / RESUME_WINDOW 2026-05-08");
            assertThat(afterA).isEqualTo("RESUME_WINDOW 2026-05-08");
            assertThat(posts.blocked(postA) + " " + posts.blocked(postB)).as("요청한 게시자의 글만 다시 보입니다")
                    .isEqualTo("false true");
            assertThat(act(admin, b, RESUME).getStatus()).as("다른 게시자의 재개 요청도 받습니다")
                    .isEqualTo(200);
        }

        @Test
        @DisplayName("한 게시자의 재개를 인정하지 않아도 다른 게시자는 재개 요청 기간에 남고 그 글을 삭제할 수 없다")
        void act_oneAuthorRejected_otherKeepsWindow() {
            // Given
            AdminBrowser admin = reportAdmin();
            List<Long> ids = ids(created(admin, TAKEDOWN, createPost(101, EMAIL_A), createPost(102, EMAIL_B)));
            for (long id : ids) {
                acted(admin, id, "\"action\":\"NOTICE_DONE\"");
            }

            // When
            acted(admin, ids.get(0), RESUME);
            acted(admin, ids.get(0), REJECT);

            // Then
            JsonNode other = get(admin, ids.get(1));
            assertThat(stage(other)).isEqualTo("RESUME_WINDOW 2026-05-06");
            assertThat(actions(other)).contains("RESUME_REQUESTED")
                    .doesNotContain("REMOVE", "KEEP", "RESTORE");
        }

        @Test
        @DisplayName("재개 통보 메일에는 그 요청의 글 위치만 적는다")
        void act_resumeAccepted_claimantMailHasLocations() {
            // Given
            AdminBrowser admin = reportAdmin();
            long postA = createPost(101, EMAIL_A);
            long postB = createPost(102, EMAIL_B);
            long a = ids(created(admin, TAKEDOWN, postA, postB)).get(0);
            acted(admin, a, "\"action\":\"NOTICE_DONE\"");
            acted(admin, a, RESUME);

            // When
            acted(admin, a, "\"action\":\"RESUME_DECISION\",\"accept\":true,\"resumeOn\":\"2026-04-14\"");

            // Then
            List<MailMessage> sent = mailsTo(CLAIMANT_EMAIL);
            assertThat(sent).hasSize(2);
            assertThat(sent.get(1)
                    .text()
                    .lines()
                    .filter(line -> line.startsWith("위치(주소)"))).singleElement()
                    .asString()
                    .endsWith("/" + postA);
        }

        @Test
        @DisplayName("이메일이 없는 권리주장자에게 한 번에 알린 일은 중단 통보를 기다리는 다른 요청에만 함께 적힌다")
        void act_claimantNotifiedAlsoSiblings_recordsPendingOnly() {
            // Given
            AdminBrowser admin = reportAdmin();
            List<Long> ids = ids(created(admin, TAKEDOWN_WITHOUT_EMAIL, createPost(101, EMAIL_A), createPost(102,
                    EMAIL_B), createPost(103, "author-c@example.com")));
            acted(admin, ids.get(2), "\"action\":\"NOTICE_DONE\"");
            long before = get(admin, ids.get(1)).get("version")
                    .asLong();

            // When
            acted(admin, ids.get(0), "\"action\":\"CLAIMANT_NOTIFIED\",\"channel\":\"전화\",\"alsoSiblings\":true");

            // Then
            List<Boolean> recorded = ids.stream()
                    .map(id -> strings(get(admin, id).get("events"), "kind").contains("CLAIMANT_NOTIFIED"))
                    .toList();
            assertThat(recorded).containsExactly(true, true, false);
            assertThat(get(admin, ids.get(1)).get("version")
                    .asLong()).isEqualTo(before + 1);
        }

        @Test
        @DisplayName("고르지 않으면 권리주장자에게 알린 일은 그 요청에만 적힌다")
        void act_claimantNotifiedOnly_recordsOne() {
            // Given
            AdminBrowser admin = reportAdmin();
            List<Long> ids = ids(created(admin, TAKEDOWN_WITHOUT_EMAIL, createPost(101, EMAIL_A), createPost(102,
                    EMAIL_B)));

            // When
            acted(admin, ids.get(0), "\"action\":\"CLAIMANT_NOTIFIED\",\"channel\":\"전화\"");

            // Then
            assertThat(strings(get(admin, ids.get(1)).get("events"), "kind")).doesNotContain("CLAIMANT_NOTIFIED");
        }
    }

    @Nested
    @DisplayName("act 테스트: 날짜와 다시 요청")
    class ActDatesTest {

        @Test
        @DisplayName("중단 통보 마침의 날이 게시자에게 마지막으로 알린 날보다 이르면 받지 않고, 같은 날이면 받는다")
        void act_noticeDoneBeforeNotified_rejected() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = ids(created(admin, TAKEDOWN, createPost(101, EMAIL_A))).get(0);
            admin = reportAdminAt("2026-04-08T00:00:00Z");
            acted(admin, id, "\"action\":\"AUTHOR_NOTIFIED\",\"channel\":\"우편\",\"on\":\"2026-04-08\"");
            acted(admin, id, "\"action\":\"AUTHOR_NOTIFIED\",\"channel\":\"전화\",\"on\":\"2026-04-07\"");

            // When
            MockHttpServletResponse early = act(admin, id, "\"action\":\"NOTICE_DONE\",\"on\":\"2026-04-07\"");
            MockHttpServletResponse sameDay = act(admin, id, "\"action\":\"NOTICE_DONE\",\"on\":\"2026-04-08\"");

            // Then
            assertThat(early.getStatus() + " " + admin.json(early)
                    .toString()
                    .contains("2026. 4. 8.") + " " + sameDay.getStatus()).isEqualTo("400 true 200");
        }

        @Test
        @DisplayName("게시자에게 알린 기록이 없으면(연락처 없음) 중단한 날 뒤인지만 본다")
        void act_noticeDoneWithoutNotified_checksStoppedDayOnly() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = ids(created(admin, TAKEDOWN, createPost(101, ""))).get(0);

            // When
            MockHttpServletResponse early = act(admin, id, "\"action\":\"NOTICE_DONE\",\"on\":\"2026-04-05\"");
            MockHttpServletResponse sameDay = act(admin, id, "\"action\":\"NOTICE_DONE\",\"on\":\"2026-04-06\"");

            // Then
            assertThat(early.getStatus() + " " + sameDay.getStatus()).isEqualTo("400 200");
        }

        @Test
        @DisplayName("30일이 남은 동안 인정하지 않으면 재개 요청 기간으로 돌아가 다시 요청을 받고, 판단 기한은 마지막 요청으로 센다")
        void act_rejectedWithinWindow_returnsToWindowAndAcceptsAgain() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = ids(created(admin, TAKEDOWN, createPost(101, EMAIL_A))).get(0);
            acted(admin, id, "\"action\":\"NOTICE_DONE\"");
            acted(admin, id, RESUME);

            // When
            acted(admin, id, REJECT);
            JsonNode rejected = get(admin, id);
            admin = reportAdminAt("2026-04-20T00:00:00Z");
            acted(admin, id, RESUME);
            JsonNode again = get(admin, id);

            // Then
            assertThat(stage(rejected)).isEqualTo("RESUME_WINDOW 2026-05-06");
            assertThat(actions(rejected)).contains("RESUME_REQUESTED")
                    .doesNotContain("REMOVE", "KEEP");
            assertThat(deadline(rejected, "RESUME_REQUEST")).isEqualTo("2026-05-06 false");
            assertThat(deadline(rejected, "RESUME_DECISION")).isEqualTo("2026-04-09 true");
            assertThat(stage(again)).isEqualTo("RESUME_DECISION 2026-04-23");
            assertThat(deadline(again, "RESUME_DECISION")).isEqualTo("2026-04-23 false");
        }

        @Test
        @DisplayName("기간이 지난 뒤 인정하지 않으면 삭제하거나 유지할 차례가 되고, 30일 안에 받은 요청만 다시 받는다")
        void act_rejectedAfterWindow_awaitsDisposition() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = ids(created(admin, TAKEDOWN, createPost(101, EMAIL_A))).get(0);
            acted(admin, id, "\"action\":\"NOTICE_DONE\"");
            admin = reportAdminAt("2026-05-06T00:00:00Z");
            acted(admin, id, RESUME);
            admin = reportAdminAt("2026-05-07T00:00:00Z");

            // When
            acted(admin, id, REJECT);
            JsonNode rejected = get(admin, id);
            MockHttpServletResponse late = act(admin, id, RESUME + ",\"on\":\"2026-05-07\"");
            MockHttpServletResponse within = act(admin, id, RESUME + ",\"on\":\"2026-05-06\"");

            // Then
            assertThat(rejected.get("stage")
                    .asString()).isEqualTo("AWAITING_DISPOSITION");
            assertThat(actions(rejected)).contains("REMOVE", "KEEP");
            assertThat(late.getStatus() + " " + within.getStatus()).isEqualTo("400 200");
        }

        @Test
        @DisplayName("다시 요청해 인정되면 권리주장자에게 마지막 요청서만 보내고, 인정하지 않은 요청서는 보내지 않는다")
        void act_acceptedAfterRejection_mailsLastRequestOnly() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = ids(created(admin, TAKEDOWN, createPost(101, EMAIL_A))).get(0);
            acted(admin, id, "\"action\":\"NOTICE_DONE\"");
            acted(admin, id, RESUME);
            addResumeDocument(admin, id, "처음 재개 요청서.pdf");
            acted(admin, id, REJECT);
            admin = reportAdminAt("2026-04-08T00:00:00Z");
            acted(admin, id, RESUME);
            addResumeDocument(admin, id, "다시 낸 재개 요청서.pdf");

            // When
            acted(admin, id, "\"action\":\"RESUME_DECISION\",\"accept\":true,\"resumeOn\":\"2026-04-16\"");

            // Then
            List<MailMessage> sent = mailsTo(CLAIMANT_EMAIL);
            assertThat(attachments(sent.get(1))).containsExactly("다시 낸 재개 요청서.pdf");
        }

        private static String deadline(JsonNode view, String kind) {
            for (JsonNode deadline : view.get("deadlines")) {
                if (kind.equals(deadline.get("kind")
                        .asString())) {
                    return deadline.get("statutory")
                            .asString() + " "
                            + deadline.get("done")
                                    .asBoolean();
                }
            }
            return "없음";
        }
    }

    @Nested
    @DisplayName("act 테스트: 재개를 요구한 글")
    class ActRequestedTargetsTest {

        @Test
        @DisplayName("글이 둘 이상인데 재개를 요구한 글을 고르지 않으면 받지 않는다")
        void act_resumeWithoutTargets_rejected() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = ids(created(admin, TAKEDOWN, createPost(101, EMAIL_A), createPost(101, EMAIL_A))).get(0);
            acted(admin, id, "\"action\":\"NOTICE_DONE\"");

            // When
            MockHttpServletResponse none = act(admin, id, RESUME);
            MockHttpServletResponse unknown = act(admin, id, RESUME + ",\"targetIds\":[999999]");

            // Then
            assertThat(none.getStatus() + " " + admin.json(none)
                    .toString()
                    .contains("targetIds") + " " + unknown.getStatus() + " " + stage(get(admin, id))).isEqualTo(
                            "400 true 400 RESUME_WINDOW 2026-05-06");
        }

        @Test
        @DisplayName("전부 고르면 나누지 않고 그대로 진행한다")
        void act_resumeAllTargets_keepsOneRequest() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = ids(created(admin, TAKEDOWN, createPost(101, EMAIL_A), createPost(101, EMAIL_A))).get(0);
            acted(admin, id, "\"action\":\"NOTICE_DONE\"");

            // When
            acted(admin, id, RESUME + ",\"targetIds\":" + targetRows(get(admin, id)));

            // Then
            assertThat(count("kasl.legal_request") + " " + stage(get(admin, id))).isEqualTo(
                    "1 RESUME_DECISION 2026-04-09");
        }

        @Test
        @DisplayName("일부만 고르면 나머지 글은 단계·날짜·기록·연락처·서류가 같은 새 요청으로 나뉘어 중단된 채 남는다")
        void act_resumeSomeTargets_splitsRest() {
            // Given
            AdminBrowser admin = reportAdmin();
            long resumed = createPost(101, EMAIL_A);
            long kept = createPost(101, EMAIL_A);
            long id = ids(createdWithFiles(admin, TAKEDOWN, resumed, kept)).get(0);
            acted(admin, id, "\"action\":\"NOTICE_DONE\"");
            JsonNode before = get(admin, id);

            // When
            acted(admin, id, RESUME + ",\"targetIds\":[" + targetRows(before).get(0) + "]");
            acted(admin, id, "\"action\":\"RESUME_DECISION\",\"accept\":true,\"resumeOn\":\"2026-04-14\"");
            clock.set(Instant.parse("2026-04-14T00:00:00Z"));
            requests.runScheduled();

            // Then
            admin = reportAdmin();
            admin.reauthenticate();
            JsonNode original = get(admin, id);
            long rest = original.get("siblings")
                    .get(0)
                    .get("id")
                    .asLong();
            JsonNode split = get(admin, rest);
            List<String> copied = strings(before.get("events"), "kind");
            copied.add("SPLIT");
            assertThat(posts.blocked(resumed) + " " + posts.blocked(kept)).isEqualTo("false true");
            assertThat(targetPosts(original) + " " + targetPosts(split)).isEqualTo("[" + resumed + "] [" + kept
                    + "]");
            assertThat(stage(split)).isEqualTo(stage(before));
            assertThat(strings(split.get("events"), "kind")).isEqualTo(copied);
            assertThat(strings(split.get("events"), "createdAt")
                    .subList(0, copied.size() - 1)).isEqualTo(strings(before.get("events"), "createdAt"));
            assertThat(strings(split.get("files"), "name")).isEqualTo(strings(before.get("files"), "name"));
            assertThat(count("kasl.file_vault")).as("서류는 복사하지 않습니다")
                    .isEqualTo(2);
            JsonNode contacts = admin.json(admin.get(ADMIN + "/" + rest + "/contacts"));
            assertThat(contacts.toString()).as("새 요청의 맥락으로 다시 암호화했으므로 복호화됩니다")
                    .contains("010-0000-0412");
        }
    }

    @Nested
    @DisplayName("act 테스트: 먼저 올린 재개 요청서")
    class ActResumeDocumentTest {

        @Test
        @DisplayName("재개를 요구하지 않아 떼어 낸 글의 요청에는 재개 요청서가 붙지 않고, 그 글의 재개를 인정할 때 권리주장자에게 보내지 않는다")
        void act_resumeSomeTargets_restHasNoResumeDocument() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = ids(createdWithFiles(admin, TAKEDOWN, createPost(101, EMAIL_A), createPost(101, EMAIL_A)))
                    .get(0);
            acted(admin, id, "\"action\":\"NOTICE_DONE\"");
            addResumeDocument(admin, id, "첫 재개 요청서.pdf");

            // When
            acted(admin, id, RESUME + ",\"targetIds\":[" + targetRows(get(admin, id)).get(0) + "]");
            acted(admin, id, REJECT);
            long rest = get(admin, id).get("siblings")
                    .get(0)
                    .get("id")
                    .asLong();
            List<String> files = strings(get(admin, rest).get("files"), "name");
            addResumeDocument(admin, rest, "둘째 재개 요청서.pdf");
            acted(admin, rest, RESUME);
            mailsTo(CLAIMANT_EMAIL);
            mails.clear();
            acted(admin, rest, "\"action\":\"RESUME_DECISION\",\"accept\":true,\"resumeOn\":\"2026-04-14\"");

            // Then
            assertThat(files).containsExactly("중단 요청서.pdf", "본인 확인.pdf");
            List<MailMessage> sent = mailsTo(CLAIMANT_EMAIL);
            assertThat(sent).hasSize(1);
            assertThat(attachments(sent.get(0))).containsExactly("둘째 재개 요청서.pdf");
        }
    }

    @Nested
    @DisplayName("split 테스트")
    class SplitTest {

        @Test
        @DisplayName("고른 글과 신고 행을 새 요청으로 옮기고, 양쪽의 처리 기록과 감사 로그에 남긴다")
        void split_someTargets_movesReportsAndRecords() {
            // Given
            AdminBrowser admin = reportAdmin();
            long stays = createPost(101, EMAIL_A);
            long moves = createPost(101, EMAIL_A);
            long id = ids(created(admin, TAKEDOWN, stays, moves)).get(0);
            JsonNode before = get(admin, id);

            // When
            MockHttpServletResponse response = split(admin, id, List.of(targetRows(before).get(1)));

            // Then
            JsonNode original = admin.json(response);
            long created = original.get("siblings")
                    .get(0)
                    .get("id")
                    .asLong();
            JsonNode split = get(admin, created);
            assertThat(response.getStatus() + " " + targetPosts(original) + " " + targetPosts(split)).isEqualTo(
                    "200 [" + stays + "] [" + moves + "]");
            assertThat(db().sql("SELECT legal_request_id FROM kasl.report WHERE target_id = :post")
                    .param("post", moves)
                    .query(Long.class)
                    .single()).isEqualTo(created);
            assertThat(lastEvent(original) + " / " + lastEvent(split)).isEqualTo("SPLIT " + created + " / SPLIT "
                    + id);
            assertThat(original.get("version")
                    .asLong()).isGreaterThan(before.get("version")
                            .asLong());
            assertThat(audits("legal-request.split", "newRequest")).containsExactly(String.valueOf(created));
        }

        private static String lastEvent(JsonNode view) {
            JsonNode event = view.get("events")
                    .get(view.get("events")
                            .size() - 1);
            return event.get("kind")
                    .asString() + " "
                    + event.get("result")
                            .asString();
        }

        @Test
        @DisplayName("하나도 고르지 않거나 모두 고르면 400, 가린 글 없이 끝났거나 먼저 바뀐 요청이면 409로 받지 않는다")
        void split_invalid_rejected() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = ids(created(admin, TAKEDOWN, createPost(101, EMAIL_A), createPost(101, EMAIL_A))).get(0);
            List<Long> rows = targetRows(get(admin, id));
            long order = ids(created(admin, "\"basis\":\"KCSC_CORRECTION\",\"measure\":\"DELETE_OR_BLOCK\","
                    + "\"requester\":\"시험심의위원회\",\"opinion\":\"GIVEN\",\"notifyAuthor\":false,"
                    + "\"notifyReason\":\"시험\"", createPost(101, EMAIL_A), createPost(101, EMAIL_A))).get(0);
            assertThat(admin.postJson(ADMIN + "/" + order + "/actions", "{\"action\":\"WITHDRAWN\",\"version\":" + get(
                    admin, order).get("version")
                    .asLong() + "}")
                    .getStatus()).isEqualTo(200);

            // When
            List<Integer> statuses = List.of(split(admin, id, List.of()).getStatus(), split(admin, id, rows)
                    .getStatus(), split(admin, order, targetRows(get(admin, order)).subList(0, 1)).getStatus(),
                    admin.postJson(ADMIN + "/" + id + "/split", "{\"targetIds\":[" + rows.get(0) + "],\"version\":99}")
                            .getStatus());

            // Then
            assertThat(statuses).containsExactly(400, 400, 409, 409);
            assertThat(count("kasl.legal_request")).isEqualTo(2);
        }

        @Test
        @DisplayName("자동 삭제 보류가 걸린 요청도 나누고, 새 요청에 같은 근거와 만료일의 보류를 건다. 처리 기록에는 드러나지 않는다")
        void split_underHold_copiesHold() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = ids(createdWithFiles(admin, TAKEDOWN, createPost(101, EMAIL_A), createPost(101, EMAIL_A)))
                    .get(0);
            registerHold(id, "COURT_ORDER");

            // When
            MockHttpServletResponse response = split(admin, id, targetRows(get(admin, id)).subList(0, 1));

            // Then
            JsonNode original = admin.json(response);
            long created = original.get("siblings")
                    .get(0)
                    .get("id")
                    .asLong();
            RetentionHold first = holds.activeHold(LegalRequests.RETENTION_TYPE, id)
                    .orElseThrow();
            RetentionHold copied = holds.activeHold(LegalRequests.RETENTION_TYPE, created)
                    .orElseThrow();
            assertThat(copied.basis() + " " + copied.reason() + " " + copied.reference() + " " + copied.expiresOn())
                    .isEqualTo(first.basis() + " " + first.reason() + " " + first.reference() + " " + first
                            .expiresOn());
            assertThat(copied.legal()).isEqualTo(first.legal());
            assertThat(copied.investigation()).isEqualTo(first.investigation());
            assertThat(strings(original.get("events"), "kind")).doesNotContain("RETENTION_HELD");
            assertThat(audits("legal-request.split", "retentionHolds")).containsExactly("[" + copied.id() + "]");
            assertThat(holds.snapshots(copied.id())).as("새 요청의 사본도 만듭니다")
                    .hasSize(1);
        }

        @Test
        @DisplayName("이어 건 보류는 등록한 사람과 시각, 본인에게 알린 기록을 이어받아 알림이 다시 뜨지 않는다")
        void split_notifiedHold_keepsNotice() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = ids(created(admin, TAKEDOWN, createPost(101, EMAIL_A), createPost(101, EMAIL_A))).get(0);
            registerHold(id, "COURT_ORDER");
            db().sql(
                    "UPDATE kasl.retention_hold SET secrecy = false, notice_sent_at = :at, notice_sent_by_name = '시험관리자'")
                    .param("at", Timestamp.from(MONDAY))
                    .update();
            clock.set(MONDAY.plus(Duration.ofHours(3)));

            // When
            long created = splitOne(reportAdmin(), id);

            // Then
            RetentionHold first = holds.activeHold(LegalRequests.RETENTION_TYPE, id)
                    .orElseThrow();
            RetentionHold copied = holds.activeHold(LegalRequests.RETENTION_TYPE, created)
                    .orElseThrow();
            assertThat(first.noticeMissing() + " " + copied.noticeMissing()).isEqualTo("false false");
            assertThat(copied.notice()).isEqualTo(first.notice());
            assertThat(copied.createdByName() + " " + copied.createdAt()).isEqualTo(first.createdByName() + " "
                    + first.createdAt());
        }

        @Test
        @DisplayName("살아 있는 보류가 상한에 닿았어도 나누고 보류를 이어 건다")
        void split_holdsAtLimit_carriesOver() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = ids(created(admin, TAKEDOWN, createPost(101, EMAIL_A), createPost(101, EMAIL_A))).get(0);
            registerHold(id, "OTHER");
            db().sql("""
                    INSERT INTO kasl.retention_hold (target_type, target_id, reason, expires_on, created_by_name,
                                                     created_at, updated_at)
                    SELECT 'report', n, '시험', '2026-05-01', '시험관리자', :now, :now
                      FROM generate_series(1, :count) n
                    """)
                    .param("now", Timestamp.from(MONDAY))
                    .param("count", RetentionHoldOperations.MAX_ACTIVE - 1)
                    .update();

            // When
            long created = splitOne(admin, id);

            // Then
            assertThat(holds.activeHold(LegalRequests.RETENTION_TYPE, created)).isPresent();
        }

        @Test
        @DisplayName("보류를 이어 걸지 못하면 나누기를 되돌리고, 오류에 보류를 드러내지 않는다")
        void split_carryOverFails_hidesHold() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = ids(created(admin, TAKEDOWN, createPost(101, EMAIL_A), createPost(101, EMAIL_A))).get(0);
            registerHold(id, "OTHER");
            List<Long> moved = targetRows(get(admin, id)).subList(0, 1);
            db().sql("ALTER TABLE kasl.retention_hold ADD CONSTRAINT test_no_copy_ck CHECK (target_id = " + id + ")")
                    .update();

            // When
            MockHttpServletResponse response;
            try {
                response = split(admin, id, moved);
            } finally {
                db().sql("ALTER TABLE kasl.retention_hold DROP CONSTRAINT test_no_copy_ck")
                        .update();
            }

            // Then
            assertThat(response.getStatus() + " " + count("kasl.legal_request")).isEqualTo("409 1");
            assertThat(admin.json(response)
                    .get("detail")
                    .asString()).startsWith("글을 나누지 못했습니다.")
                    .doesNotContain("보류");
        }

        @Test
        @DisplayName("글을 나누는 중에 등록하는 보류는 나누기가 끝날 때까지 기다린다")
        void register_whileSplitting_waits() throws Exception {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = ids(created(admin, TAKEDOWN, createPost(101, EMAIL_A), createPost(101, EMAIL_A))).get(0);
            ExecutorService pool = Executors.newSingleThreadExecutor();
            try (Connection splitting = KaslPostgres.shared()
                    .database()
                    .superuserDataSource()
                    .getConnection()) {
                splitting.setAutoCommit(false);
                JdbcClient.create(new SingleConnectionDataSource(splitting, true))
                        .sql("SELECT id FROM kasl.legal_request WHERE id = :id FOR UPDATE")
                        .param("id", id)
                        .query(Long.class)
                        .single();

                // When
                Future<?> registering = pool.submit(() -> registerHold(id, "OTHER"));
                boolean waited = blockedOrDone(registering);
                long before = count("kasl.retention_hold");
                splitting.commit();
                registering.get(60, TimeUnit.SECONDS);

                // Then
                assertThat(waited + " " + before + " " + count("kasl.retention_hold")).isEqualTo("true 0 1");
            } finally {
                pool.shutdownNow();
            }
        }

        /** 등록이 잠금을 기다리면 참, 기다리지 않고 끝나면 거짓. */
        private static boolean blockedOrDone(Future<?> registering) throws InterruptedException {
            for (int tries = 0; tries < 3000 && !registering.isDone(); tries++) {
                Integer waiting = db().sql("""
                        SELECT count(*) FROM pg_stat_activity
                         WHERE datname = current_database() AND cardinality(pg_blocking_pids(pid)) > 0
                        """)
                        .query(Integer.class)
                        .single();
                if (waiting > 0) {
                    return true;
                }
                Thread.sleep(10);
            }
            return false;
        }

        private long splitOne(AdminBrowser admin, long id) {
            MockHttpServletResponse response = split(admin, id, targetRows(get(admin, id)).subList(0, 1));
            assertThat(response.getStatus()).as("나누기 응답")
                    .isEqualTo(200);
            return admin.json(response)
                    .get("siblings")
                    .get(0)
                    .get("id")
                    .asLong();
        }
    }

    private void registerHold(long requestId, String basis) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        MockHttpServletResponse response = admin.postJson("/api/admin/retention-holds",
                "{\"targetType\":\"legal-request\",\"targetId\":" + requestId + ",\"basis\":\"" + basis
                        + "\",\"reason\":\"시험 보류\",\"reference\":\"시험-2026-0412\",\"expiresOn\":\""
                        + KstTime.today(clock)
                                .plusDays(30)
                        + "\"" + RetentionHoldRequests.requiredFields(basis) + "}");
        assertThat(response.getStatus()).as("보류 등록 응답")
                .isEqualTo(201);
    }

    @Nested
    @DisplayName("purge 테스트: 함께 쓰는 서류")
    class PurgeTest {

        /** 테스트 앱의 기간: 연락처·서류는 끝난 뒤 6개월, 처리 경과는 3년. */
        private static final String DOCUMENTS_EXPIRED = "2026-11-10T00:00:00Z";

        private List<Long> createStoppedPair() {
            AdminBrowser admin = reportAdmin();
            List<Long> ids = ids(createdWithFiles(admin, TAKEDOWN, createPost(101, EMAIL_A), createPost(102,
                    EMAIL_B)));
            for (long id : ids) {
                acted(admin, id, "\"action\":\"NOTICE_DONE\"");
            }
            return ids;
        }

        /** 재개 요청 기간이 지난 날에 그 요청의 글을 지우고 끝낸다. */
        private void remove(long id, String at) {
            clock.set(Instant.parse(at));
            requests.runScheduled();
            acted(reportAdmin(), id, "\"action\":\"REMOVE\"");
        }

        /** 연결 행 수, 연락처 수, 파기하지 않은 보관본 수. */
        private static String remaining(long id) {
            return db().sql("""
                    SELECT (SELECT count(*) FROM kasl.legal_request_file WHERE request_id = :id) || ' '
                        || (SELECT count(*) FROM kasl.legal_request_contact WHERE request_id = :id) || ' '
                        || (SELECT count(*) FROM kasl.file_vault WHERE destroyed_at IS NULL)
                    """)
                    .param("id", id)
                    .query(String.class)
                    .single();
        }

        @Test
        @DisplayName("먼저 끝난 요청은 자기 연결과 연락처만 지우고, 마지막 요청의 기간까지 지나야 보관본을 파기한다")
        void purge_sharedDocuments_destroyedWithLastRequest() {
            // Given
            List<Long> ids = createStoppedPair();
            remove(ids.get(0), "2026-05-07T00:00:00Z");
            remove(ids.get(1), "2026-09-07T00:00:00Z");

            // When
            clock.set(Instant.parse(DOCUMENTS_EXPIRED));
            requests.purge();
            String first = remaining(ids.get(0)) + " / " + remaining(ids.get(1));
            clock.set(Instant.parse("2027-03-10T00:00:00Z"));
            requests.purge();

            // Then
            assertThat(first).isEqualTo("0 0 2 / 2 1 2");
            assertThat(remaining(ids.get(1))).isEqualTo("0 0 0");
        }

        @Test
        @DisplayName("분쟁으로 붙잡아 둔 요청이 있으면 그 요청이 가리키는 보관본은 남는다")
        void purge_heldSibling_keepsDocuments() {
            // Given
            List<Long> ids = createStoppedPair();
            remove(ids.get(0), "2026-05-07T00:00:00Z");
            remove(ids.get(1), "2026-05-07T01:00:00Z");
            AdminBrowser admin = reportAdmin();
            assertThat(admin.postJson(ADMIN + "/" + ids.get(1) + "/retention-hold",
                    "{\"reason\":\"소송 진행 중\",\"reviewOn\":\"2027-05-01\",\"version\":" + get(admin, ids.get(1)).get(
                            "version")
                            .asLong() + "}")
                    .getStatus()).isEqualTo(200);

            // When
            clock.set(Instant.parse(DOCUMENTS_EXPIRED));
            requests.purge();

            // Then
            assertThat(remaining(ids.get(0)) + " / " + remaining(ids.get(1))).isEqualTo("0 0 2 / 2 1 2");
        }

        @Test
        @DisplayName("처리 경과의 기간이 지나 요청 행을 지울 때도 붙잡아 둔 요청의 보관본은 남긴다")
        void purge_recordsExpired_keepsSharedDocuments() {
            // Given
            List<Long> ids = createStoppedPair();
            remove(ids.get(0), "2026-05-07T00:00:00Z");
            remove(ids.get(1), "2026-05-07T01:00:00Z");
            registerHoldAt(ids.get(1), "2029-06-01T00:00:00Z");

            // When
            requests.purge();

            // Then
            assertThat(count("kasl.legal_request") + " " + remaining(ids.get(1))).isEqualTo("1 2 1 2");
        }

        private void registerHoldAt(long id, String at) {
            clock.set(Instant.parse(at));
            registerHold(id, "OTHER");
        }
    }

    @Nested
    @DisplayName("보류 시점 사본 테스트")
    class SnapshotTest {

        @Test
        @DisplayName("함께 쓰는 서류는 보류를 건 요청마다 사본에 담긴다")
        void register_sharedDocuments_capturedPerRequest() {
            // Given
            List<Long> ids = ids(createdWithFiles(reportAdmin(), TAKEDOWN, createPost(101, EMAIL_A), createPost(102,
                    EMAIL_B)));

            // When
            for (long id : ids) {
                registerHold(id, "COURT_ORDER");
            }

            // Then
            for (long id : ids) {
                long holdId = holds.activeHold(LegalRequests.RETENTION_TYPE, id)
                        .orElseThrow()
                        .id();
                RetainedSnapshot snapshot = holds.snapshots(holdId)
                        .get(0);
                assertThat(holds.openSnapshot(holdId, snapshot.id())
                        .files()).extracting(RetainedSnapshot.File::originalName)
                        .containsExactly("중단 요청서.pdf", "본인 확인.pdf");
            }
        }
    }

    @Nested
    @DisplayName("개인정보 열람 테스트")
    class PersonalDataViewTest {

        @Test
        @DisplayName("연락처와 게시자 정보를 보여 주고, 본 사실이 감사 로그에 남는다")
        void view_contactsAndAuthorInfo_recorded() {
            // Given
            AdminBrowser admin = reportAdmin();
            long takedown = ids(created(admin, TAKEDOWN, createPost(101, EMAIL_A))).get(0);
            long order = ids(created(admin, "\"basis\":\"COPYRIGHT_INFO_ORDER\",\"measure\":\"PROVIDE_INFO\","
                    + "\"requester\":\"문화체육관광부장관\",\"dueOn\":\"2026-04-13\",\"notifyAuthor\":false,"
                    + "\"notifyReason\":\"시험\"", createPost(101, EMAIL_A))).get(0);
            admin.reauthenticate();

            // When
            MockHttpServletResponse contacts = admin.get(ADMIN + "/" + takedown + "/contacts");
            MockHttpServletResponse author = admin.get(ADMIN + "/" + order + "/author-info?reason=test");

            // Then
            assertThat(contacts.getStatus() + " " + author.getStatus()).isEqualTo("200 200");
            assertThat(strings(admin.json(contacts), "name")).containsExactly("시험권리자");
            assertThat(audits("legal-request.contact-view", "count") + " " + audits("legal-request.author-info",
                    "reason")).isEqualTo("[1] [test]");
        }
    }

    @Nested
    @DisplayName("export 테스트")
    class ExportTest {

        @Test
        @DisplayName("처리 기록에 접수 번호 열이 있고 나뉜 요청의 값이 같다")
        void export_severalAuthors_sameIntakeNo() throws Exception {
            // Given
            AdminBrowser admin = reportAdmin();
            JsonNode created = created(admin, TAKEDOWN, createPost(101, EMAIL_A), createPost(102, EMAIL_B));

            // When
            String csv = admin.reauthenticate()
                    .get(ADMIN + "/export?from=2026-04-01&to=2026-04-30&reason=test")
                    .getContentAsString(StandardCharsets.UTF_8);

            // Then
            long intake = created.get("intakeNo")
                    .asLong();
            List<String> lines = csv.lines()
                    .map(line -> line.replace("\"", "")
                            .replace("\uFEFF", ""))
                    .toList();
            assertThat(lines.get(0)).startsWith("요청 번호,접수 번호,");
            assertThat(lines.subList(1, 3)).satisfiesExactly(line -> assertThat(line).startsWith(ids(created).get(0)
                    + "," + intake + ","),
                    line -> assertThat(line).startsWith(ids(created).get(1) + "," + intake + ","));
        }
    }
}
