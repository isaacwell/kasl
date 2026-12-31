package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.GuestPosts;
import dev.isaacwell.kasl.moderation.internal.LegalRequests;
import dev.isaacwell.kasl.moderation.internal.MeasureRecord;
import dev.isaacwell.kasl.moderation.internal.Reports;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 글을 가리거나 다시 공개할 때 글쓴이에게 보내는 메일을 경로마다 본다. 가린 사실은 보이던 글을 막았을 때 한 번 알리고, 다시 공개한 사실은 가린 것을 알린 글쓴이에게만 알린다: 알린 적이 없는데 알리면
 * 가려졌던 사실이 드러난다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class, ModerationGuestReportTest.Targets.class})
class ModerationAuthorHideMailTest {

    private static final String REPORT = "/api/public/reports";

    private static final String FORMAL = "/api/public/reports/formal";

    private static final String FORMAL_NAME = "시험신고인거너더러머";

    private static final String REPORTS = "/api/admin/reports";

    private static final String LEGAL = "/api/admin/legal-requests";

    private static final String AUTHOR = "author@example.com";

    private static final String OTHER = "other@example.com";

    private static final String HIDDEN = "숨김 처리되었습니다";

    private static final String REOPENED = "게시물이 다시 공개되었습니다";

    /** 2026-04-06(월) 9시(한국 시간). */
    private static final Instant MONDAY = Instant.parse("2026-04-06T00:00:00Z");

    private static final String ORDER = "\"basis\":\"KCSC_CORRECTION\",\"measure\":\"DELETE_OR_BLOCK\","
            + "\"requester\":\"시험심의위원회\",\"opinion\":\"GIVEN\",\"notifyReason\":\"시험\",\"notifyAuthor\":";

    private static final String EMERGENCY = "\"basis\":\"COPYRIGHT_EMERGENCY\",\"measure\":\"BLOCK_ACCESS\","
            + "\"requester\":\"문화체육관광부\",\"notifyReason\":\"시험\",\"notifyAuthor\":";

    private static final String ELECTION = "\"basis\":\"ELECTION\",\"measure\":\"DELETE\","
            + "\"requester\":\"시험시선거관리위원회\",\"dueOn\":\"2026-04-07\"";

    private static final String TAKEDOWN = "\"basis\":\"COPYRIGHT_TAKEDOWN\",\"measure\":\"STOP\","
            + "\"work\":\"시험 저작물\",\"claimant\":{\"name\":\"시험권리자\",\"email\":\"claimant@example.com\"}";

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
    private GuestPosts posts;

    private int visitor;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        posts.reset();
        clock.set(MONDAY);
        visitor = 10;
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE");
    }

    private long post(String email) {
        long id = posts.create();
        posts.noticeTo(id, email);
        return id;
    }

    /** 새 방문자가 글을 신고하고 신고의 id를 돌려준다. */
    private long report(long post, String reason) {
        String kinds = "ILLEGAL_FILMING".equals(reason) ? "[\"NONCONSENSUAL_FILMING\"]" : "null";
        MockHttpServletResponse response = admins.newBrowser()
                .remoteAddress("203.0.113." + visitor++)
                .postJson(REPORT, "{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + post
                        + ",\"reason\":\"" + reason + "\",\"illegalKinds\":" + kinds + "}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        return lastReport();
    }

    /** 한 방문자가 하루의 자동 차단 상한을 넘겨 신고해, 접수하면서 가리지 않은 불법촬영물등 신고. 정식 신고서를 낼 때 쓰는 값을 돌려준다. */
    private String reportOverLimit(long post, String ip) {
        AdminBrowser reporter = admins.newBrowser()
                .remoteAddress(ip);
        for (int count = 0; count < 3; count++) {
            reporter.postJson(REPORT, illegalReport(post(OTHER)));
        }
        MockHttpServletResponse response = reporter.postJson(REPORT, illegalReport(post));
        assertThat(response.getStatus() + " " + posts.blocked(post)).as("상한을 넘은 신고")
                .isEqualTo("201 false");
        return reporter.json(response)
                .get("formalToken")
                .asString();
    }

    private static String illegalReport(long post) {
        return "{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + post
                + ",\"reason\":\"ILLEGAL_FILMING\",\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]}";
    }

    private static long lastReport() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource())
                .sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    private void handle(AdminBrowser admin, long reportId, String fields) {
        long version = admin.json(admin.get(REPORTS + "/" + reportId))
                .get("version")
                .asLong();
        assertThat(admin.postJson(REPORTS + "/" + reportId + "/handle", "{" + fields
                + ",\"note\":\"시험 처리\",\"version\":" + version + "}")
                .getStatus()).as(fields)
                .isEqualTo(200);
    }

    private long legal(AdminBrowser admin, String fields, Long... targets) {
        List<String> items = List.of(targets)
                .stream()
                .map(id -> "{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + id + "}")
                .toList();
        MockHttpServletResponse response = admin.postJson(LEGAL, "{" + fields
                + ",\"receivedOn\":\"2026-04-06\",\"targets\":[" + String.join(",", items) + "]}");
        assertThat(response.getStatus()).as("등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("requests")
                .get(0)
                .get("id")
                .asLong();
    }

    private void act(AdminBrowser admin, long id, String fields) {
        assertThat(admin.postJson(LEGAL + "/" + id + "/actions", "{" + fields + ",\"version\":" + admin.json(admin.get(
                LEGAL + "/" + id))
                .get("version")
                .asLong() + "}")
                .getStatus()).as(fields)
                .isEqualTo(200);
    }

    private List<String> events(AdminBrowser admin, long id) {
        return admin.json(admin.get(LEGAL + "/" + id))
                .get("events")
                .valueStream()
                .map(event -> event.get("kind")
                        .asString())
                .filter(kind -> kind.startsWith("AUTHOR_REOPEN"))
                .toList();
    }

    /** 신고 상세에 보이는, 가린 사실과 푼 사실을 알린 결과. */
    private String notices(AdminBrowser admin, long reportId) {
        JsonNode view = admin.json(admin.get(REPORTS + "/" + reportId));
        return text(view, "authorHideNotice") + " " + text(view, "authorReleaseNotice");
    }

    private static String text(JsonNode view, String field) {
        return view.get(field)
                .isNull()
                        ? "-"
                        : view.get(field)
                                .asString();
    }

    /** 지금까지 그 주소로 간 메일. 부르고 나면 비운다. */
    private List<MailMessage> sent(String address) {
        outbox.deliverPending();
        List<MailMessage> found = List.copyOf(mails.to(address));
        mails.clear();
        return found;
    }

    private List<String> subjects(String address) {
        return sent(address).stream()
                .map(MailMessage::subject)
                .toList();
    }

    @Nested
    @DisplayName("신고로 가린 글")
    class HideTest {

        @Test
        @DisplayName("불법촬영물등 신고로 바로 가리면 글쓴이에게 가렸다는 사실만 알리고, 사유, 신고, 제목은 적지 않는다")
        void report_illegalFilming_mailsOnlyTheFact() {
            // Given
            long post = post(AUTHOR);
            posts.publishAt(post, "/guest-posts/" + post);

            // When
            long id = report(post, "ILLEGAL_FILMING");

            // Then
            List<MailMessage> own = sent(AUTHOR);
            assertThat(own).hasSize(1);
            assertThat(own.getFirst()
                    .subject()).endsWith(HIDDEN);
            assertThat(own.getFirst()
                    .text()).contains("사이트 운영자가 확인하는 동안", "/guest-posts/" + post, "숨김 처리된 날: 2026. 4. 6.",
                            "의견이 있으면 사이트에 직접 접속해")
                    .doesNotContain("신고", "불법", "촬영", "접속차단", "사유", "의 제목");
            assertThat(notices(reportAdmin(), id)).isEqualTo("SENT -");
        }

        @Test
        @DisplayName("같은 글에 신고가 더 들어와도 다시 알리지 않는다")
        void report_alreadyHidden_mailsOnce() {
            // Given
            long post = post(AUTHOR);
            report(post, "ILLEGAL_FILMING");

            // When
            long second = report(post, "ILLEGAL_FILMING");

            // Then
            assertThat(subjects(AUTHOR)).hasSize(1);
            assertThat(notices(reportAdmin(), second)).isEqualTo("SENT -");
        }

        @Test
        @DisplayName("글쓴이의 주소가 없으면 보내지 않고 신고 상세에 알리지 못한 것으로 보인다")
        void report_noAddress_shownToAdmin() {
            // Given
            long post = post("");
            long id = report(post, "ILLEGAL_FILMING");
            AdminBrowser admin = reportAdmin();
            String hidden = notices(admin, id);

            // When
            handle(admin, id, "\"action\":\"RESTORE\",\"confirmedNotIllegal\":true");

            // Then
            assertThat(hidden + " / " + notices(admin, id)).isEqualTo("NO_ADDRESS - / NO_ADDRESS NO_ADDRESS");
            outbox.deliverPending();
            assertThat(mails.to(AUTHOR)).isEmpty();
        }

        @Test
        @DisplayName("관리자가 대신 등록한 삭제 요청으로 가려도 글쓴이에게 가렸다는 사실만 알린다")
        void registerAgency_mailsOnlyTheFact() {
            // Given
            long post = post(AUTHOR);

            // When
            MockHttpServletResponse response = reportAdmin().postJson(REPORTS + "/agency", "{\"targetType\":\""
                    + GuestPosts.TYPE + "\",\"targetId\":" + post
                    + ",\"agencyName\":\"시험 상담소\",\"channel\":\"DOCUMENT\",\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]}");

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
            List<MailMessage> own = sent(AUTHOR);
            assertThat(own).hasSize(1);
            assertThat(own.getFirst()
                    .text()).contains("사이트 운영자가 확인하는 동안")
                    .doesNotContain("시험 상담소", "신고", "요청");
        }

        @Test
        @DisplayName("상한을 넘어 가리지 않은 신고에 정식 신고서가 들어와 가리면 글쓴이에게 가렸다는 사실만 한 번 알린다")
        void submitFormal_blocking_mailsOnlyTheFact() {
            // Given
            LogLeakMarkers.register(FORMAL_NAME, "01000007613");
            long post = post(AUTHOR);
            String token = reportOverLimit(post, "203.0.113.171");
            List<String> before = subjects(AUTHOR);

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .remoteAddress("203.0.113.171")
                    .postJson(FORMAL, "{\"token\":\"" + token + "\",\"name\":\"" + FORMAL_NAME
                            + "\",\"phone\":\"010-0000-7613\",\"email\":\"reporter@example.com\",\"consent\":true}");

            // Then
            assertThat(response.getStatus() + " " + posts.blocked(post) + " " + before).isEqualTo("201 true []");
            assertOnlyTheFact(lastReport());
        }

        @Test
        @DisplayName("관리자가 \"판단할 때까지 가리기\"로 가리면 글쓴이에게 가렸다는 사실만 한 번 알린다")
        void handle_block_mailsOnlyTheFact() {
            // Given
            long post = post(AUTHOR);
            reportOverLimit(post, "203.0.113.172");
            long id = lastReport();
            List<String> before = subjects(AUTHOR);

            // When
            handle(reportAdmin(), id, "\"action\":\"BLOCK\"");

            // Then
            assertThat(posts.blocked(post) + " " + before).isEqualTo("true []");
            assertOnlyTheFact(id);
        }

        /** 글쓴이에게 온 메일은 한 통이고, 가렸다는 사실만 적고 신고와 사유, 신고인은 적지 않는다. */
        private void assertOnlyTheFact(long reportId) {
            assertThat(sent(AUTHOR)).singleElement()
                    .satisfies(mail -> {
                        assertThat(mail.subject()).endsWith(HIDDEN);
                        assertThat(mail.text()).contains("사이트 운영자가 확인하는 동안")
                                .doesNotContain("신고", "불법", "촬영", "사유", FORMAL_NAME);
                    });
            assertThat(notices(reportAdmin(), reportId)).isEqualTo("SENT -");
        }

        @Test
        @DisplayName("임시조치는 임시조치 메일 한 통만 보내고, 가렸다는 메일을 겹쳐 보내지 않는다")
        void handle_temporaryBlock_mailsOnlyMeasure() {
            // Given
            long id = report(post(AUTHOR), "RIGHTS_INFRINGEMENT");
            AdminBrowser admin = reportAdmin();

            // When
            handle(admin, id, "\"action\":\"TEMPORARY_BLOCK\",\"days\":7");

            // Then
            assertThat(subjects(AUTHOR)).singleElement()
                    .asString()
                    .endsWith("임시조치가 적용되었습니다");
            assertThat(notices(admin, id)).isEqualTo("SENT -");
        }

        @Test
        @DisplayName("신고했지만 가리지 않은 글은 조치하지 않기로 해도 글쓴이에게 알리지 않는다")
        void handle_dismiss_mailsNothing() {
            // Given
            long id = report(post(AUTHOR), "SPAM");
            AdminBrowser admin = reportAdmin();

            // When
            handle(admin, id, "\"action\":\"DISMISS\"");

            // Then
            assertThat(subjects(AUTHOR)).isEmpty();
            assertThat(notices(admin, id)).isEqualTo("- -");
        }
    }

    @Nested
    @DisplayName("신고로 가렸다가 해제한 글")
    class ReleaseTest {

        @Test
        @DisplayName("가린 것을 알린 글쓴이에게 한 통으로 다시 공개했다고 알리고, 신고가 있었다는 것은 적지 않는다")
        void restore_told_mailsOnce() {
            // Given
            long id = report(post(AUTHOR), "ILLEGAL_FILMING");
            AdminBrowser admin = reportAdmin();
            sent(AUTHOR);

            // When
            handle(admin, id, "\"action\":\"RESTORE\",\"confirmedNotIllegal\":true");

            // Then
            List<MailMessage> own = sent(AUTHOR);
            assertThat(own).hasSize(1);
            assertThat(own.getFirst()
                    .subject()).endsWith("게시물의 숨김 처리가 해제되었습니다");
            assertThat(own.getFirst()
                    .text()).contains("다시 공개되었습니다", "이제 다른 사람도")
                    .doesNotContain("신고", "불법", "촬영");
            assertThat(notices(admin, id)).isEqualTo("SENT SENT");
        }

        @Test
        @DisplayName("가렸다가 다시 공개한 글은 다시 신고되어도 자동으로 가리지 않아 메일이 되풀이되지 않는다")
        void report_afterRestore_doesNotRepeatMails() {
            // Given
            long post = post(AUTHOR);
            long id = report(post, "ILLEGAL_FILMING");
            handle(reportAdmin(), id, "\"action\":\"RESTORE\",\"confirmedNotIllegal\":true");
            sent(AUTHOR);

            // When
            report(post, "ILLEGAL_FILMING");

            // Then
            assertThat(posts.blocked(post)).isFalse();
            assertThat(subjects(AUTHOR)).isEmpty();
        }

        @Test
        @DisplayName("백업을 되살리며 다시 가린 글은 가릴 때 알리지 않지만, 전에 알린 기록이 있으면 풀 때 알린다")
        void restore_afterReplay_followsRecordedNotice() {
            // Given
            long told = post(AUTHOR);
            long untold = post(OTHER);
            reports.blockForReplay(GuestPosts.TYPE, told, MeasureRecord.read(Map.of("reason", "ILLEGAL_FILMING",
                    "authorNotice", "SENT")));
            reports.blockForReplay(GuestPosts.TYPE, untold, MeasureRecord.read(Map.of("reason", "ILLEGAL_FILMING",
                    "authorNotice", "NOT_SENT")));
            outbox.deliverPending();
            int whileHidden = mails.to(AUTHOR)
                    .size();
            AdminBrowser admin = reportAdmin();
            List<Long> ids = JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource())
                    .sql("SELECT id FROM kasl.report ORDER BY id")
                    .query((result, row) -> result.getLong("id"))
                    .list();

            // When
            for (long id : ids) {
                handle(admin, id, "\"action\":\"RESTORE\",\"confirmedNotIllegal\":true");
            }

            // Then
            outbox.deliverPending();
            assertThat(whileHidden + " " + mails.to(AUTHOR)
                    .size() + " "
                    + mails.to(OTHER)
                            .size())
                    .isEqualTo("0 1 0");
        }
    }

    @Nested
    @DisplayName("기관 등의 요청으로 가렸다가 다시 공개한 글")
    class LegalTest {

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"WITHDRAWN", "RELEASE_ORDER"})
        @DisplayName("게시자에게 알린 긴급차단을 풀면 다시 공개했다고 한 통으로 알리고 처리 기록에 남긴다")
        void act_emergencyLifted_mailsReopened(String action) {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = legal(admin, EMERGENCY + "true", post(AUTHOR));
            sent(AUTHOR);

            // When
            act(admin, id, "\"action\":\"" + action + "\"");

            // Then
            List<MailMessage> own = sent(AUTHOR);
            assertThat(own).hasSize(1);
            assertThat(own.getFirst()
                    .subject()).endsWith(REOPENED);
            assertThat(own.getFirst()
                    .text()).contains("앞서 이메일로 알려 드린 대로", "다시 공개한 날: 2026. 4. 6.")
                    .doesNotContain("문화체육관광부", "긴급차단", "철회", "해제");
            assertThat(events(admin, id)).containsExactly("AUTHOR_REOPEN_NOTIFIED");
        }

        @Test
        @DisplayName("게시자에게 알리지 않기로 한 요청이면 다시 공개할 때도 알리지 않는다")
        void act_notifyDeclined_mailsNothing() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = post(AUTHOR);
            long id = legal(admin, ORDER + "false", post);

            // When
            act(admin, id, "\"action\":\"WITHDRAWN\"");

            // Then
            assertThat(posts.blocked(post)).isFalse();
            assertThat(subjects(AUTHOR)).isEmpty();
            assertThat(events(admin, id)).isEmpty();
        }

        @Test
        @DisplayName("알리지 않기로 한 요청으로 가려진 글에 불법촬영물등 신고가 들어와도, 가려진 사실도 다시 공개한 사실도 알리지 않는다")
        void report_onSilentlyHiddenPost_staysSilent() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = post(AUTHOR);
            long legal = legal(admin, ORDER + "false", post);
            long report = report(post, "ILLEGAL_FILMING");

            // When
            act(admin, legal, "\"action\":\"WITHDRAWN\"");
            handle(admin, report, "\"action\":\"RESTORE\",\"confirmedNotIllegal\":true");

            // Then
            assertThat(posts.blocked(post)).isFalse();
            assertThat(subjects(AUTHOR)).isEmpty();
            assertThat(notices(admin, report)).isEqualTo("NOT_SENT NOT_SENT");
        }

        @Test
        @DisplayName("다른 신고로 계속 가려져 있으면 다시 공개했다고 알리지 않고, 마지막 신고를 풀 때 한 번 알린다")
        void act_stillHiddenByReport_mailsOnlyWhenVisible() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = post(AUTHOR);
            long legal = legal(admin, ORDER + "true", post);
            long report = report(post, "ILLEGAL_FILMING");
            int hides = sent(AUTHOR).size();

            // When
            act(admin, legal, "\"action\":\"WITHDRAWN\"");
            List<String> whileHidden = subjects(AUTHOR);
            handle(admin, report, "\"action\":\"RESTORE\",\"confirmedNotIllegal\":true");

            // Then
            assertThat(hides).isEqualTo(1);
            assertThat(whileHidden).isEmpty();
            assertThat(events(admin, legal)).isEmpty();
            assertThat(subjects(AUTHOR)).hasSize(1);
        }

        @Test
        @DisplayName("같은 게시자의 여러 글은 한 통에 모으고, 주소가 없는 게시자는 처리 기록에 알리지 못했다고 남긴다")
        void act_manyPosts_mailsPerAuthorAndRecordsMissing() {
            // Given
            AdminBrowser admin = reportAdmin();
            long first = post(AUTHOR);
            long second = post(AUTHOR);
            long id = legal(admin, ORDER + "true", first, second, post(OTHER), post(""));
            sent(AUTHOR);

            // When
            act(admin, id, "\"action\":\"WITHDRAWN\"");

            // Then
            outbox.deliverPending();
            assertThat(mails.to(OTHER)).hasSize(1);
            List<MailMessage> own = sent(AUTHOR);
            assertThat(own).hasSize(1);
            assertThat(own.getFirst()
                    .text()).contains("시험 글 " + first + "의 제목", "시험 글 " + second + "의 제목");
            assertThat(events(admin, id)).containsExactly("AUTHOR_REOPEN_NOTIFIED", "AUTHOR_REOPEN_NOT_REACHED");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource({"ELECTION,WITHDRAWN,1", "ELECTION,REJECTED,0", "KCSC,ACCEPTED,1"})
        @DisplayName("이의신청 결과로 글이 다시 공개되면 알리고, 지워지면 다시 공개했다고 알리지 않는다")
        void act_objectionResult_mailsOnlyWhenReopened(String basis, String result, int expected) {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = legal(admin, "ELECTION".equals(basis) ? ELECTION : ORDER + "true", post(AUTHOR));
            act(admin, id, "\"action\":\"AUTHOR_OBJECTION\",\"channel\":\"PHONE\"");
            sent(AUTHOR);

            // When
            act(admin, id, "\"action\":\"OBJECTION_RESULT\",\"objectionResult\":\"" + result + "\"");

            // Then
            assertThat(subjects(AUTHOR)).hasSize(expected)
                    .allMatch(subject -> subject.endsWith(REOPENED));
        }

        @Test
        @DisplayName("소송 때문에 재개하지 않은 저작권 게시중단을 관리자가 다시 공개하면 게시자에게 알린다")
        void act_restoredAfterSuit_mailsReopened() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = legal(admin, TAKEDOWN, post(AUTHOR));
            act(admin, id, "\"action\":\"NOTICE_DONE\"");
            act(admin, id, "\"action\":\"RESUME_REQUESTED\",\"party\":{\"name\":\"시험게시자\"}");
            act(admin, id, "\"action\":\"RESUME_DECISION\",\"accept\":true,\"resumeOn\":\"2026-04-14\"");
            act(admin, id, "\"action\":\"SUIT_FILED\",\"channel\":\"시험지방법원\",\"result\":\"2026가합1\"");
            sent(AUTHOR);

            // When
            act(admin, id, "\"action\":\"RESTORE\",\"note\":\"소송이 끝남\"");

            // Then
            assertThat(subjects(AUTHOR)).singleElement()
                    .asString()
                    .endsWith(REOPENED);
        }

        @Test
        @DisplayName("저작권 게시중단이 재개예정일에 저절로 재개되면 게시자에게 한 번 알린다")
        void runScheduled_resumed_mailsOnce() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = post(AUTHOR);
            long id = legal(admin, TAKEDOWN, post);
            act(admin, id, "\"action\":\"NOTICE_DONE\"");
            act(admin, id, "\"action\":\"RESUME_REQUESTED\",\"party\":{\"name\":\"시험게시자\"}");
            act(admin, id, "\"action\":\"RESUME_DECISION\",\"accept\":true,\"resumeOn\":\"2026-04-14\"");
            sent(AUTHOR);
            clock.set(Instant.parse("2026-04-14T00:00:00Z"));

            // When
            requests.runScheduled();
            requests.runScheduled();

            // Then
            assertThat(posts.blocked(post)).isFalse();
            assertThat(subjects(AUTHOR)).singleElement()
                    .asString()
                    .endsWith(REOPENED);
            assertThat(events(reportAdmin(), id)).containsExactly("AUTHOR_REOPEN_NOTIFIED");
        }
    }
}
