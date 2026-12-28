package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.GuestPosts;
import dev.isaacwell.kasl.moderation.internal.LegalRequests;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAuthenticator;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.ParameterizedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 기관 등의 게시물 삭제 요청과 저작권 게시중단: 등록하면 대상 글을 가리고, 근거마다 정한 흐름(선거관리위원회 요청의 이의신청 기간, 게시중단의 재개 요청 기간과 재개예정일)을 매시 작업이 이어 간다. 게시자
 * 통지를 법이 정하지 않은 근거는 담당자가 알릴지와 이유를 꼭 적는다. 메일은 테스트용 발송기가 받는다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class, ModerationGuestReportTest.Targets.class})
class ModerationLegalRequestTest {

    private static final String ADMIN = "/api/admin/legal-requests";

    private static final String AUTHOR_EMAIL = "author@example.com";

    private static final String CLAIMANT_EMAIL = "claimant-0412@example.com";

    /** 2026-04-06(월) 9시(한국 시간). */
    private static final Instant MONDAY = Instant.parse("2026-04-06T00:00:00Z");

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
    private GuestPosts posts;

    @Autowired
    private Settings settings;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        posts.reset();
        clock.set(MONDAY);
    }

    @AfterEach
    void resetSiteName() {
        // 사이트 이름은 한 번 정하면 비울 수 없어 테이블에서 지운다
        JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource())
                .sql("DELETE FROM kasl.setting WHERE key = :key")
                .param("key", SiteSettings.SITE_NAME.name())
                .update();
        settings.invalidate();
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE");
    }

    private static String target(long id) {
        return "[{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + id + "}]";
    }

    private MockHttpServletResponse create(AdminBrowser admin, String fields, long postId) {
        return admin.postJson(ADMIN, "{" + fields + ",\"receivedOn\":\"2026-04-06\",\"targets\":" + target(postId)
                + "}");
    }

    private JsonNode created(AdminBrowser admin, String fields, long postId) {
        MockHttpServletResponse response = create(admin, fields, postId);
        assertThat(response.getStatus()).as("등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("requests")
                .get(0);
    }

    private JsonNode get(AdminBrowser admin, long id) {
        return admin.json(admin.get(ADMIN + "/" + id));
    }

    private MockHttpServletResponse act(AdminBrowser admin, long id, String fields) {
        long version = get(admin, id).get("version")
                .asLong();
        return admin.postJson(ADMIN + "/" + id + "/actions", "{" + fields + ",\"version\":" + version + "}");
    }

    private static String stage(JsonNode view) {
        return view.get("stage")
                .isNull()
                        ? ""
                        : view.get("stage")
                                .asString();
    }

    private List<String> subjectsTo(String address) {
        outbox.deliverPending();
        return mails.to(address)
                .stream()
                .map(MailMessage::subject)
                .toList();
    }

    @Nested
    @DisplayName("후보자 요청 (공직선거법 제82조의4 ④)")
    class CandidateTest {

        private String authorMail(String measure) {
            created(reportAdmin(), "\"basis\":\"CANDIDATE\",\"measure\":\"" + measure
                    + "\",\"requester\":\"시험후보자\",\"comply\":true,\"complyReason\":\"시험\"", posts.create());
            outbox.deliverPending();
            MailMessage mail = mails.lastTo(AUTHOR_EMAIL);
            return mail.subject() + "\n" + mail.text();
        }

        @Test
        @DisplayName("바로 지운 글의 게시자에게는 삭제했고 복구할 수 없다고 알리고, 의견 대신 이유를 문의할 곳을 안내한다")
        void create_candidateDelete_mailSaysDeletedForGood() {
            assertThat(authorMail("DELETE")).contains("후보자의 요청으로 게시물이 삭제되었습니다", "복구할 수 없습니다", "삭제한 이유를 문의하시려면",
                    "글 제목: 시험 글 ")
                    .doesNotContain("숨김 처리되었습니다", "의견이 있으면");
        }

        @Test
        @DisplayName("가린 글의 게시자에게는 가렸다고 알리고 의견을 받는다")
        void create_candidateRestrict_mailSaysHidden() {
            assertThat(authorMail("RESTRICT")).contains("후보자의 요청으로 게시물이 숨김 처리되었습니다", "이 조치에 의견이 있으면")
                    .doesNotContain("삭제");
        }
    }

    @Nested
    @DisplayName("선거관리위원회 삭제 요청 (공직선거법 제82조의4)")
    class ElectionTest {

        private static final String ELECTION = "\"basis\":\"ELECTION\",\"measure\":\"DELETE\","
                + "\"requester\":\"시험시선거관리위원회\",\"dueOn\":\"2026-04-07\"";

        @Test
        @DisplayName("등록하면 글을 가리고 게시자에게 알린 뒤, 이의신청 기간(가린 날부터 3일)이 지나면 저절로 지운다")
        void create_election_blocksThenRemovesAfterObjectionPeriod() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();

            // When
            JsonNode view = created(admin, ELECTION, post);

            // Then
            assertThat(posts.blocked(post)).isTrue();
            assertThat(stage(view)).isEqualTo("WAITING_OBJECTION");
            assertThat(view.get("stageOn")
                    .asString()).isEqualTo("2026-04-09");
            assertThat(subjectsTo(AUTHOR_EMAIL)).hasSize(1);

            clock.set(Instant.parse("2026-04-09T00:00:00Z"));
            requests.runScheduled();
            assertThat(posts.removed(post)).as("기간의 마지막 날에는 지우지 않습니다")
                    .isFalse();

            clock.set(Instant.parse("2026-04-10T00:00:00Z"));
            // 관리자 세션은 시각을 넘기면 끝나므로 다시 로그인한다
            admin = reportAdmin();
            requests.runScheduled();
            assertThat(posts.removed(post)).isTrue();
            assertThat(get(admin, view.get("id")
                    .asLong()).get("status")
                    .asString()).isEqualTo("CLOSED");
        }

        @Test
        @DisplayName("게시자가 이의신청했다고 적으면 기간이 지나도 지우지 않고, 요청이 철회되면 되살린다")
        void act_authorObjectionThenWithdrawn_restores() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            long id = created(admin, ELECTION, post).get("id")
                    .asLong();

            // When
            assertThat(act(admin, id, "\"action\":\"AUTHOR_OBJECTION\",\"channel\":\"PHONE\"").getStatus())
                    .isEqualTo(200);
            clock.set(Instant.parse("2026-04-13T00:00:00Z"));
            // 관리자 세션은 시각을 넘기면 끝나므로 다시 로그인한다
            admin = reportAdmin();
            requests.runScheduled();

            // Then
            assertThat(posts.removed(post)).isFalse();
            assertThat(posts.blocked(post)).isTrue();

            assertThat(act(admin, id, "\"action\":\"OBJECTION_RESULT\",\"objectionResult\":\"WITHDRAWN\"")
                    .getStatus()).isEqualTo(200);
            assertThat(posts.blocked(post)).isFalse();
            assertThat(posts.removed(post)).isFalse();
        }

        @Test
        @DisplayName("선거관리위원회 요청은 요청서의 이행기간을 꼭 받는다")
        void create_electionWithoutDue_rejected() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();

            // When
            MockHttpServletResponse response = create(admin,
                    "\"basis\":\"ELECTION\",\"measure\":\"DELETE\",\"requester\":\"시험시선거관리위원회\"", post);

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
            assertThat(posts.blocked(post)).isFalse();
        }

        @Test
        @DisplayName("기관 요청으로 막은 글은 일반 신고 처리로 풀 수 없다")
        void handle_legalReport_conflict() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            JsonNode view = created(admin, ELECTION, post);
            long reportId = view.get("targets")
                    .get(0)
                    .get("reportId")
                    .asLong();
            long version = admin.json(admin.get("/api/admin/reports/" + reportId))
                    .get("version")
                    .asLong();

            // When
            MockHttpServletResponse response = admin.postJson("/api/admin/reports/" + reportId + "/handle",
                    "{\"action\":\"REMOVE\",\"note\":\"시험\",\"version\":" + version + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
            assertThat(posts.blocked(post)).isTrue();
        }
    }

    @Nested
    @DisplayName("게시자 통지를 법이 정하지 않은 근거")
    class ChooseNoticeTest {

        private static final String CORRECTION = "\"basis\":\"KCSC_CORRECTION\",\"measure\":\"DELETE_OR_BLOCK\","
                + "\"requester\":\"시험심의위원회\",\"opinion\":\"GIVEN\"";

        @Test
        @DisplayName("알릴지를 고르지 않으면 받지 않는다")
        void create_withoutNotifyChoice_rejected() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();

            // When
            MockHttpServletResponse response = create(admin, CORRECTION, post);

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
            assertThat(posts.blocked(post)).isFalse();
        }

        @Test
        @DisplayName("알리지 않기로 하고 이유를 적으면 가리기만 하고 메일을 보내지 않는다")
        void create_notifyFalseWithReason_blocksWithoutMail() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();

            // When
            created(admin, CORRECTION + ",\"notifyAuthor\":false,\"notifyReason\":\"수사 중이라 알리지 말라는 요청\"", post);

            // Then
            assertThat(posts.blocked(post)).isTrue();
            assertThat(subjectsTo(AUTHOR_EMAIL)).isEmpty();
        }

        @Test
        @DisplayName("게시자 메일의 이의신청 기한은 조치한 날과 같은 모양의 날짜로 적는다")
        void create_election_mailsObjectionDateInKorean() {
            // When
            created(reportAdmin(), "\"basis\":\"ELECTION\",\"measure\":\"DELETE\","
                    + "\"requester\":\"시험시선거관리위원회\",\"dueOn\":\"2026-04-07\"", posts.create());

            // Then
            assertThat(subjectsTo(AUTHOR_EMAIL)).hasSize(1);
            assertThat(mails.lastTo(AUTHOR_EMAIL)
                    .text()).contains("2026. 4. 9.")
                    .doesNotContain("2026-04-09");
        }

        @Test
        @DisplayName("게시자 메일은 어느 글인지 알 수 있게 종류, 제목, 주소를 적고, 같은 사람의 글이 여럿이면 한 통에 모두 적는다")
        void create_electionForTwoPosts_mailsTitleAndAddressOfEach() {
            // Given
            long linked = posts.create();
            posts.publishAt(linked, "/posts/" + linked);
            long unlinked = posts.create();
            String targets = "[{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + linked
                    + "},{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + unlinked + "}]";

            // When
            reportAdmin().postJson(ADMIN, "{\"basis\":\"ELECTION\",\"measure\":\"DELETE\","
                    + "\"requester\":\"시험시선거관리위원회\",\"dueOn\":\"2026-04-07\",\"receivedOn\":\"2026-04-06\","
                    + "\"targets\":" + targets + "}");

            // Then
            assertThat(subjectsTo(AUTHOR_EMAIL)).hasSize(1);
            assertThat(mails.lastTo(AUTHOR_EMAIL)
                    .text()).contains("글 제목: 시험 글 " + linked + "의 제목", "글 위치(주소): "
                            + TestAuthenticator.DEFAULT_ORIGIN + "/posts/" + linked,
                            "글 제목: 시험 글 " + unlinked
                                    + "의 제목",
                            "글 위치(주소): " + GuestPosts.TYPE + "(번호 " + unlinked + ")");
        }

        @Test
        @DisplayName("불법촬영물등으로 신고된 적이 있는 글이면 게시자 메일에 제목을 적지 않는다")
        void create_electionForIllegalFilmingReported_mailOmitsTitle() {
            // Given
            long post = posts.create();
            admins.newBrowser()
                    .postJson(ReportLookup.PUBLIC_PATH, "{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":"
                            + post + ",\"reason\":\"ILLEGAL_FILMING\",\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]}");

            // When
            created(reportAdmin(), "\"basis\":\"ELECTION\",\"measure\":\"DELETE\","
                    + "\"requester\":\"시험시선거관리위원회\",\"dueOn\":\"2026-04-07\"", post);

            // Then
            outbox.deliverPending();
            assertThat(mails.lastTo(AUTHOR_EMAIL)
                    .text()).contains("글 위치(주소): ")
                    .doesNotContain("글 제목");
        }

        @Test
        @DisplayName("시정요구를 게시자에게 알리는 메일은 이의신청서에 적을 문서번호와 제출할 곳을 묻는 전화를 적는다")
        void create_correctionNotified_mailsDocumentNumber() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();

            // When
            created(admin, CORRECTION + ",\"documentNo\":\"시험-2026-17\",\"notifyAuthor\":true,"
                    + "\"notifyReason\":\"이의신청 기회를 알림\"", post);

            // Then
            assertThat(subjectsTo(AUTHOR_EMAIL)).hasSize(1);
            assertThat(mails.lastTo(AUTHOR_EMAIL)
                    .text()).contains("시험-2026-17", "02-3219-5114");
        }
    }

    @Nested
    @DisplayName("저작권 게시중단 (저작권법 제103조)")
    class TakedownTest {

        private static final String TAKEDOWN = "\"basis\":\"COPYRIGHT_TAKEDOWN\",\"measure\":\"STOP\","
                + "\"work\":\"시험 저작물\",\"claimant\":{\"name\":\"시험권리자\",\"email\":\"" + CLAIMANT_EMAIL
                + "\"}";

        private static final String RESUME_PARTY = "\"party\":{\"name\":\"시험게시자\",\"email\":\"" + AUTHOR_EMAIL
                + "\"}";

        @Test
        @DisplayName("중단하면 권리주장자와 게시자에게 알리고, 재개가 인정되면 재개예정일에 되살린다")
        void takedown_resumeAccepted_restoresOnResumeDate() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            long id = created(admin, TAKEDOWN, post).get("id")
                    .asLong();
            assertThat(posts.blocked(post)).isTrue();
            assertThat(subjectsTo(CLAIMANT_EMAIL)).hasSize(1);
            assertThat(subjectsTo(AUTHOR_EMAIL)).hasSize(1);
            assertThat(act(admin, id, "\"action\":\"NOTICE_DONE\"").getStatus()).isEqualTo(200);
            clock.set(Instant.parse("2026-04-08T00:00:00Z"));
            // 관리자 세션은 시각을 넘기면 끝나므로 다시 로그인한다
            admin = reportAdmin();
            assertThat(act(admin, id, "\"action\":\"RESUME_REQUESTED\"," + RESUME_PARTY).getStatus()).isEqualTo(
                    200);

            // When
            MockHttpServletResponse early = act(admin, id,
                    "\"action\":\"RESUME_DECISION\",\"accept\":true,\"resumeOn\":\"2026-04-14\"");
            MockHttpServletResponse over = act(admin, id,
                    "\"action\":\"RESUME_DECISION\",\"accept\":true,\"resumeOn\":\"2026-04-23\"");
            MockHttpServletResponse accepted = act(admin, id,
                    "\"action\":\"RESUME_DECISION\",\"accept\":true,\"resumeOn\":\"2026-04-16\"");

            // Then
            assertThat(early.getStatus()).as("재개예정일은 요구받은 날의 7일 이후부터")
                    .isEqualTo(400);
            assertThat(over.getStatus()).as("기간 안에 판단하면 재개예정일은 요구받은 날의 14일까지")
                    .isEqualTo(400);
            assertThat(accepted.getStatus()).isEqualTo(200);
            assertThat(subjectsTo(CLAIMANT_EMAIL)).hasSize(2);

            clock.set(Instant.parse("2026-04-15T00:00:00Z"));
            requests.runScheduled();
            assertThat(posts.blocked(post)).isTrue();

            clock.set(Instant.parse("2026-04-16T00:00:00Z"));
            // 관리자 세션은 시각을 넘기면 끝나므로 다시 로그인한다
            admin = reportAdmin();
            requests.runScheduled();
            assertThat(posts.blocked(post)).isFalse();
            assertThat(get(admin, id).get("status")
                    .asString()).isEqualTo("CLOSED");
        }

        @ParameterizedTest(name = "{0}에 판단해 {2}에 재개")
        @CsvSource({
                // 14일째 되는 날: 내일은 이미 기간 밖이다
                "2026-04-22, 2026-04-23, 2026-04-23",
                "2026-04-30, 2026-05-01, 2026-05-01",
                "2026-04-30, 2026-05-01, 2026-05-30"})
        @DisplayName("재개를 요구받은 날부터 14일 안에 고를 날이 남지 않았으면 내일부터 어느 날이든 재개예정일로 정해 그날 되살린다")
        void takedown_resumeDecidedLate_resumesOnAnyChosenDay(LocalDate today, LocalDate tomorrow, LocalDate chosen) {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            long id = created(admin, TAKEDOWN, post).get("id")
                    .asLong();
            act(admin, id, "\"action\":\"NOTICE_DONE\"");
            clock.set(Instant.parse("2026-04-08T00:00:00Z"));
            // 관리자 세션은 시각을 넘기면 끝나므로 다시 로그인한다
            admin = reportAdmin();
            act(admin, id, "\"action\":\"RESUME_REQUESTED\"," + RESUME_PARTY);
            clock.set(Instant.parse(today + "T00:00:00Z"));
            admin = reportAdmin();

            // When
            MockHttpServletResponse onToday = act(admin, id, accept(today));
            MockHttpServletResponse onYesterday = act(admin, id, accept(today.minusDays(1)));
            String deadlines = get(admin, id).get("deadlines")
                    .toString();
            MockHttpServletResponse accepted = act(admin, id, accept(chosen));

            // Then
            assertThat(onToday.getStatus()).as("권리주장자에게 알린 뒤에 재개해야 합니다")
                    .isEqualTo(400);
            assertThat(onYesterday.getStatus()).as("지난 날은 선택할 수 없습니다")
                    .isEqualTo(400);
            assertThat(deadlines).as("법이 정한 기간과 고를 수 있는 가장 이른 날")
                    .contains("RESUME_DATE_PASSED", "2026-04-15", "2026-04-22", "RESUME_DATE_FROM", tomorrow.toString())
                    .doesNotContain("RESUME_DATE_RANGE");
            assertThat(accepted.getStatus()).isEqualTo(200);
            assertThat(get(admin, id).get("events")
                    .toString()).as("처리 기록에 재개를 요구받은 날과 정한 재개예정일이 남습니다")
                    .contains("RESUME_REQUESTED", "2026-04-08", "RESUME_ACCEPTED", chosen.toString());
            clock.set(Instant.parse(chosen.minusDays(1) + "T00:00:00Z"));
            requests.runScheduled();
            assertThat(posts.blocked(post)).isTrue();
            clock.set(Instant.parse(chosen + "T00:00:00Z"));
            requests.runScheduled();
            assertThat(posts.blocked(post)).isFalse();
        }

        private static String accept(LocalDate resumeOn) {
            return "\"action\":\"RESUME_DECISION\",\"accept\":true,\"resumeOn\":\"" + resumeOn + "\"";
        }

        @Test
        @DisplayName("통보 이메일의 위치 칸에는 글의 전체 주소를, 주소가 없는 글은 종류와 번호를 적는다(시행규칙 별지 제41호·제42호서식의 위치정보)")
        void takedown_noticeMails_carryFullAddress() {
            // Given
            AdminBrowser admin = reportAdmin();
            long linked = posts.create();
            posts.publishAt(linked, "/posts/" + linked);
            long unlinked = posts.create();

            // When
            created(admin, TAKEDOWN, linked);
            created(admin, TAKEDOWN, unlinked);
            outbox.deliverPending();

            // Then
            String address = "위치(주소): " + TestAuthenticator.DEFAULT_ORIGIN + "/posts/" + linked + "\n";
            String named = "위치(주소): " + GuestPosts.TYPE + "(번호 " + unlinked + ")\n";
            for (String to : List.of(CLAIMANT_EMAIL, AUTHOR_EMAIL)) {
                assertThat(mails.to(to)
                        .stream()
                        .map(MailMessage::text)
                        .toList()).as(to)
                        .satisfiesExactly(text -> assertThat(text).contains(address),
                                text -> assertThat(text).contains(named));
            }
        }

        @Test
        @DisplayName("통보 메일의 온라인서비스제공자 칸에는 서식(별지 제41호·제42호)의 성명·상호명 자리라 호스트가 아니라 사이트 이름을 적는다")
        void create_takedownWithSiteName_mailCarriesProviderName() {
            // Given
            AdminBrowser admin = reportAdmin();
            settings.set(SiteSettings.SITE_NAME, "ko", "데모재단", SettingChange.withoutReason());

            // When
            created(admin, TAKEDOWN, posts.create());
            outbox.deliverPending();

            // Then
            for (String to : List.of(CLAIMANT_EMAIL, AUTHOR_EMAIL)) {
                MailMessage mail = mails.lastTo(to);
                assertThat(mail.subject()).as(to)
                        .startsWith("[데모재단] ");
                assertThat(mail.text()).as(to)
                        .contains("온라인서비스제공자: 데모재단\n");
            }
        }

        @Test
        @DisplayName("재개 요청 없이 30일이 지나면 삭제나 유지를 고르라고 알린다")
        void takedown_noResumeRequest_awaitsDisposition() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            long id = created(admin, TAKEDOWN, post).get("id")
                    .asLong();
            assertThat(act(admin, id, "\"action\":\"NOTICE_DONE\"").getStatus()).isEqualTo(200);

            // When
            clock.set(Instant.parse("2026-05-07T00:00:00Z"));
            // 관리자 세션은 시각을 넘기면 끝나므로 다시 로그인한다
            admin = reportAdmin();
            requests.runScheduled();

            // Then
            assertThat(stage(get(admin, id))).isEqualTo("AWAITING_DISPOSITION");
            assertThat(posts.blocked(post)).isTrue();
            assertThat(requests.alerts()
                    .disposition()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("act 테스트")
    class ActTest {

        private static final String CORRECTION = "\"basis\":\"KCSC_CORRECTION\",\"measure\":\"DELETE_OR_BLOCK\","
                + "\"requester\":\"시험심의위원회\",\"opinion\":\"GIVEN\",\"notifyAuthor\":false,"
                + "\"notifyReason\":\"시험\"";

        private static final String EMERGENCY = "\"basis\":\"COPYRIGHT_EMERGENCY\",\"measure\":\"BLOCK_ACCESS\","
                + "\"requester\":\"문화체육관광부\",\"notifyAuthor\":true,\"notifyReason\":\"5일 안 이의제기\"";

        private static final String SUSPENSION = "\"basis\":\"COPYRIGHT_ORDER\",\"measure\":\"SUSPEND_ACCOUNT\","
                + "\"requester\":\"문화체육관광부\"";

        private static List<String> actions(JsonNode view) {
            return view.get("actions")
                    .valueStream()
                    .map(JsonNode::asString)
                    .toList();
        }

        @Test
        @DisplayName("가린 글이 남은 요청은 마칠 수 없고, 철회를 적으면 글을 되돌리고 끝낸다")
        void act_blockedTargets_closeRefusedUntilWithdrawn() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            long id = created(admin, CORRECTION, post).get("id")
                    .asLong();

            // When
            MockHttpServletResponse close = act(admin, id, "\"action\":\"CLOSE\"");
            MockHttpServletResponse withdrawn = act(admin, id, "\"action\":\"WITHDRAWN\"");

            // Then
            assertThat(close.getStatus()).isEqualTo(409);
            assertThat(withdrawn.getStatus()).isEqualTo(200);
            assertThat(posts.blocked(post)).isFalse();
        }

        @Test
        @DisplayName("접속차단 확정으로 끝난 긴급차단도 나중에 철회를 적어 글을 되돌릴 수 있다")
        void act_closedEmergencyWithdrawn_restores() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            long id = created(admin, EMERGENCY, post).get("id")
                    .asLong();
            assertThat(act(admin, id, "\"action\":\"CONFIRMED\"").getStatus()).isEqualTo(200);
            assertThat(actions(get(admin, id))).containsExactly("NOTE", "WITHDRAWN");

            // When
            MockHttpServletResponse withdrawn = act(admin, id, "\"action\":\"WITHDRAWN\"");

            // Then
            assertThat(withdrawn.getStatus()).isEqualTo(200);
            assertThat(posts.blocked(post)).isFalse();
            assertThat(actions(get(admin, id))).isEmpty();
        }

        @Test
        @DisplayName("정지할 계정이 없으면(비회원 글) 사유를 적어 정지 단계를 벗어나고 마칠 수 있다")
        void act_notSuspendedWithReason_leavesSuspensionStage() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            long id = created(admin, SUSPENSION, post).get("id")
                    .asLong();
            assertThat(stage(get(admin, id))).isEqualTo("SUSPENSION_PENDING");

            // When
            MockHttpServletResponse withoutReason = act(admin, id, "\"action\":\"NOT_SUSPENDED\"");
            MockHttpServletResponse withReason = act(admin, id,
                    "\"action\":\"NOT_SUSPENDED\",\"note\":\"비회원 글이라 정지할 계정이 없음\"");

            // Then
            assertThat(withoutReason.getStatus()).isEqualTo(400);
            assertThat(withReason.getStatus()).isEqualTo(200);
            JsonNode view = get(admin, id);
            assertThat(stage(view)).isEmpty();
            assertThat(actions(view)).contains("RESULT_REPORTED", "CLOSE");
        }
    }

    @Nested
    @DisplayName("일반 신고의 해제 테스트")
    class ReportRestoreTest {

        private static final String CORRECTION = "\"basis\":\"KCSC_CORRECTION\",\"measure\":\"DELETE_OR_BLOCK\","
                + "\"requester\":\"시험심의위원회\",\"opinion\":\"GIVEN\",\"notifyAuthor\":false,"
                + "\"notifyReason\":\"시험\"";

        private JsonNode report(AdminBrowser admin, long reportId) {
            return admin.json(admin.get("/api/admin/reports/" + reportId));
        }

        private static List<String> history(JsonNode report) {
            return report.get("history")
                    .valueStream()
                    .map(entry -> entry.get("action")
                            .asString() + "/"
                            + entry.get("result")
                                    .asString()
                            + "/"
                            + entry.get("note")
                                    .asString("-"))
                    .toList();
        }

        private long guestReport(long post) {
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.71");
            MockHttpServletResponse response = visitor.postJson(ReportLookup.PUBLIC_PATH, "{\"targetType\":\""
                    + GuestPosts.TYPE + "\",\"targetId\":" + post + ",\"reason\":\"RIGHTS_INFRINGEMENT\"}");
            assertThat(response.getStatus()).as("신고 응답")
                    .isEqualTo(201);
            return JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource())
                    .sql("SELECT max(id) FROM kasl.report")
                    .query(Long.class)
                    .single();
        }

        private MockHttpServletResponse handle(AdminBrowser admin, long reportId, String fields) {
            return handle(admin, reportId, fields, "시험 처리");
        }

        private MockHttpServletResponse handle(AdminBrowser admin, long reportId, String fields, String note) {
            long version = admin.json(admin.get("/api/admin/reports/" + reportId))
                    .get("version")
                    .asLong();
            return admin.postJson("/api/admin/reports/" + reportId + "/handle", "{" + fields
                    + ",\"note\":\"" + note + "\",\"version\":" + version + "}");
        }

        @Test
        @DisplayName("해제한 뒤에도 임시조치한 사유와 처리한 사람이 처리 이력에 남고, 목록에는 이력을 싣지 않는다")
        void handle_blockThenRestore_historyKeepsBoth() {
            // Given
            AdminBrowser admin = reportAdmin();
            long reportId = guestReport(posts.create());
            assertThat(handle(admin, reportId, "\"action\":\"TEMPORARY_BLOCK\",\"days\":7", "권리침해 소명을 확인함")
                    .getStatus()).isEqualTo(200);
            assertThat(handle(admin, reportId, "\"action\":\"RESTORE\"", "게시자의 해명을 받음").getStatus())
                    .isEqualTo(200);

            // When
            JsonNode report = report(admin, reportId);

            // Then
            assertThat(history(report)).containsExactly("TEMPORARY_BLOCK/BLOCKED/권리침해 소명을 확인함",
                    "RESTORE/RESTORED/게시자의 해명을 받음");
            assertThat(report.get("history")
                    .get(0)
                    .get("handledByName")
                    .asString()).isEqualTo(report.get("handledByName")
                            .asString());
            assertThat(admin.json(admin.get("/api/admin/reports"))
                    .get("items")
                    .get(0)
                    .get("history")
                    .size()).isZero();
        }

        @Test
        @DisplayName("기관 요청이 저절로 끝나며 지운 신고도 처리 이력에 남고, 처리 사유에 내부 값을 적지 않는다")
        void finish_scheduledRemoval_historyWithoutInternalNote() {
            // Given
            AdminBrowser admin = reportAdmin();
            JsonNode view = created(admin, "\"basis\":\"ELECTION\",\"measure\":\"DELETE\","
                    + "\"requester\":\"시험시선거관리위원회\",\"dueOn\":\"2026-04-07\"", posts.create());
            long reportId = view.get("targets")
                    .get(0)
                    .get("reportId")
                    .asLong();
            boolean noteBefore = report(admin, reportId).get("handleNote")
                    .isNull();

            // When
            clock.set(Instant.parse("2026-04-10T00:00:00Z"));
            requests.runScheduled();
            JsonNode report = report(reportAdmin(), reportId);

            // Then
            assertThat(history(report)).containsExactly("REMOVE/REMOVED/-");
            assertThat(report.get("history")
                    .get(0)
                    .get("handledByName")
                    .isNull()).as("자동으로 처리한 것은 처리한 사람이 없습니다")
                    .isTrue();
            assertThat(noteBefore && report.get("handleNote")
                    .isNull()).isTrue();
        }

        @Test
        @DisplayName("임시조치를 알리는 이메일에 글의 전체 주소를 적고, 주소가 없는 글은 종류와 번호를 적는다")
        void handle_block_mailCarriesPostAddress() {
            // Given
            AdminBrowser admin = reportAdmin();
            long linked = posts.create();
            posts.publishAt(linked, "/posts/" + linked);
            long unlinked = posts.create();

            // When
            for (long post : List.of(linked, unlinked)) {
                assertThat(handle(admin, guestReport(post), "\"action\":\"TEMPORARY_BLOCK\",\"days\":7")
                        .getStatus()).isEqualTo(200);
            }
            outbox.deliverPending();

            // Then
            assertThat(mails.to(AUTHOR_EMAIL)
                    .stream()
                    .map(MailMessage::text)
                    .toList()).satisfiesExactly(
                            text -> assertThat(text).contains("글 위치(주소): " + TestAuthenticator.DEFAULT_ORIGIN
                                    + "/posts/" + linked + "\n"),
                            text -> assertThat(text).contains("글 위치(주소): " + GuestPosts.TYPE + "(번호 " + unlinked
                                    + ")\n"));
        }

        @Test
        @DisplayName("기관 요청이 같은 글을 막고 있으면 일반 신고를 해제해도 글은 가려진 채이고 상세가 그 사실을 알린다")
        void handle_restoreWhileLegalBlock_keepsBlocked() {
            // Given
            AdminBrowser admin = reportAdmin();
            long post = posts.create();
            long reportId = guestReport(post);
            assertThat(handle(admin, reportId, "\"action\":\"TEMPORARY_BLOCK\",\"days\":7").getStatus())
                    .isEqualTo(200);
            created(admin, CORRECTION, post);

            // When
            MockHttpServletResponse restored = handle(admin, reportId, "\"action\":\"RESTORE\"");

            // Then
            assertThat(restored.getStatus()).isEqualTo(200);
            assertThat(posts.blocked(post)).isTrue();
            assertThat(admin.json(restored)
                    .get("blockedByOther")
                    .asBoolean()).isTrue();
        }
    }

    @Nested
    @DisplayName("등록한 뒤 휴일이 바뀐 요청의 runScheduled 테스트")
    class HolidayChangedTest {

        private static final String HOLIDAYS = "/api/admin/reviews/holidays";

        private static final String ELECTION = "\"basis\":\"ELECTION\",\"measure\":\"DELETE\","
                + "\"requester\":\"시험시선거관리위원회\",\"dueOn\":\"2026-04-07\"";

        private static final String TAKEDOWN = "\"basis\":\"COPYRIGHT_TAKEDOWN\",\"measure\":\"STOP\","
                + "\"work\":\"시험 저작물\",\"claimant\":{\"name\":\"시험권리자\",\"email\":\"" + CLAIMANT_EMAIL
                + "\"}";

        private long addTemporaryHoliday(String date) {
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            MockHttpServletResponse response = admin.postJson(HOLIDAYS, "{\"date\":\"" + date
                    + "\",\"kind\":\"TEMPORARY\",\"name\":\"시험 임시공휴일\"}");
            assertThat(response.getStatus()).as("휴일 추가 응답")
                    .isLessThan(300);
            return JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource())
                    .sql("SELECT id FROM kasl.site_holiday WHERE holiday_on = CAST(:day AS date)")
                    .param("day", date)
                    .query(Long.class)
                    .single();
        }

        private void removeHoliday(long holidayId) {
            assertThat(admins.loginAsSuperAdmin()
                    .reauthenticate()
                    .delete(HOLIDAYS + "/" + holidayId)
                    .getStatus()).as("휴일 삭제 응답")
                    .isLessThan(300);
        }

        private static String statutory(JsonNode view, String kind) {
            return view.get("deadlines")
                    .valueStream()
                    .filter(deadline -> kind.equals(deadline.get("kind")
                            .asString()))
                    .map(deadline -> deadline.get("statutory")
                            .asString())
                    .findFirst()
                    .orElseThrow();
        }

        private void runAt(String instant) {
            clock.set(Instant.parse(instant));
            requests.runScheduled();
        }

        @Test
        @DisplayName("이의신청 기간의 마지막 날이 임시공휴일이 되면 화면에 보이는 새 기한까지 지우지 않는다")
        void runScheduled_holidayAddedOnObjectionEnd_waitsForNewDeadline() {
            // Given
            long post = posts.create();
            long id = created(reportAdmin(), ELECTION, post).get("id")
                    .asLong();
            addTemporaryHoliday("2026-04-09");

            // When
            JsonNode view = get(reportAdmin(), id);
            runAt("2026-04-10T00:00:00Z");
            boolean removedOnNewLastDay = posts.removed(post);
            runAt("2026-04-11T00:00:00Z");

            // Then
            assertThat(statutory(view, "AUTHOR_OBJECTION")).isEqualTo("2026-04-10");
            assertThat(view.get("stageOn")
                    .asString()).as("다음 단계의 날도 같은 기한")
                    .isEqualTo("2026-04-10");
            assertThat(removedOnNewLastDay).as("새 기한의 마지막 날에는 지우지 않습니다")
                    .isFalse();
            assertThat(posts.removed(post)).as("새 기한이 지나면 지웁니다")
                    .isTrue();
        }

        @Test
        @DisplayName("더했던 임시공휴일을 지우면 화면에 보이는 당겨진 기한이 지난 날 지운다")
        void runScheduled_holidayRemoved_removesAfterEarlierDeadline() {
            // Given
            long holiday = addTemporaryHoliday("2026-04-09");
            long post = posts.create();
            JsonNode before = created(reportAdmin(), ELECTION, post);
            long id = before.get("id")
                    .asLong();
            removeHoliday(holiday);

            // When
            JsonNode view = get(reportAdmin(), id);
            runAt("2026-04-09T00:00:00Z");
            boolean removedOnLastDay = posts.removed(post);
            runAt("2026-04-10T00:00:00Z");

            // Then
            assertThat(before.get("stageOn")
                    .asString()).isEqualTo("2026-04-10");
            assertThat(statutory(view, "AUTHOR_OBJECTION")).isEqualTo("2026-04-09");
            assertThat(removedOnLastDay).isFalse();
            assertThat(posts.removed(post)).isTrue();
        }

        @Test
        @DisplayName("재개 요청 기간의 마지막 날이 임시공휴일이 되면 화면에 보이는 새 기한까지 처리 대기로 넘기지 않는다")
        void runScheduled_holidayAddedOnResumeWindowEnd_waitsForNewDeadline() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = created(admin, TAKEDOWN, posts.create()).get("id")
                    .asLong();
            // 통보받은 날 4월 6일부터 30일은 5월 6일(수)이다
            assertThat(act(admin, id, "\"action\":\"NOTICE_DONE\"").getStatus()).isEqualTo(200);
            addTemporaryHoliday("2026-05-06");

            // When
            JsonNode view = get(reportAdmin(), id);
            runAt("2026-05-07T00:00:00Z");
            String onNewLastDay = stage(get(reportAdmin(), id));
            runAt("2026-05-08T00:00:00Z");

            // Then
            assertThat(statutory(view, "RESUME_REQUEST")).isEqualTo("2026-05-07");
            assertThat(view.get("stageOn")
                    .asString()).isEqualTo("2026-05-07");
            assertThat(onNewLastDay).isEqualTo("RESUME_WINDOW");
            assertThat(stage(get(reportAdmin(), id))).isEqualTo("AWAITING_DISPOSITION");
        }

        @Test
        @DisplayName("더했던 임시공휴일을 지우면 화면에 보이는 당겨진 기한이 지난 날 처리 대기로 넘긴다")
        void runScheduled_holidayRemovedOnResumeWindowEnd_endsEarlier() {
            // Given
            long holiday = addTemporaryHoliday("2026-05-06");
            AdminBrowser admin = reportAdmin();
            long id = created(admin, TAKEDOWN, posts.create()).get("id")
                    .asLong();
            assertThat(act(admin, id, "\"action\":\"NOTICE_DONE\"").getStatus()).isEqualTo(200);
            removeHoliday(holiday);

            // When
            JsonNode view = get(reportAdmin(), id);
            runAt("2026-05-07T00:00:00Z");

            // Then
            assertThat(statutory(view, "RESUME_REQUEST")).isEqualTo("2026-05-06");
            assertThat(stage(get(reportAdmin(), id))).isEqualTo("AWAITING_DISPOSITION");
        }

        @Test
        @DisplayName("이의신청 기한이 오늘인 요청의 점검 알림도 바뀐 휴일로 센 기한을 따른다")
        void alerts_holidayAdded_countsNewLastDay() {
            // Given
            created(reportAdmin(), ELECTION, posts.create());
            addTemporaryHoliday("2026-04-09");

            // When
            clock.set(Instant.parse("2026-04-09T00:00:00Z"));
            int onOldLastDay = requests.alerts()
                    .electionDeleteTomorrow();
            clock.set(Instant.parse("2026-04-10T00:00:00Z"));
            int onNewLastDay = requests.alerts()
                    .electionDeleteTomorrow();

            // Then
            assertThat(List.of(onOldLastDay, onNewLastDay)).containsExactly(0, 1);
        }
    }

    @Nested
    @DisplayName("점검 알림의 기한 테스트")
    class AlertDueOnTest {

        private static final String ELECTION = "\"basis\":\"ELECTION\",\"measure\":\"DELETE\","
                + "\"requester\":\"시험시선거관리위원회\",\"dueOn\":\"2026-04-07\"";

        private static final String TAKEDOWN = "\"basis\":\"COPYRIGHT_TAKEDOWN\",\"measure\":\"STOP\","
                + "\"work\":\"시험 저작물\",\"claimant\":{\"name\":\"시험권리자\",\"email\":\"" + CLAIMANT_EMAIL
                + "\"}";

        /** 대시보드 알림의 "사유 건수 기한". */
        private List<String> dueOn(String kind) {
            AdminBrowser admin = reportAdmin();
            return admin.json(admin.get("/api/admin/dashboard/menu-alerts"))
                    .valueStream()
                    .filter(alert -> kind.equals(alert.get("kind")
                            .asString()))
                    .map(alert -> alert.get("count")
                            .asInt() + " "
                            + alert.get("dueOn")
                                    .asString())
                    .toList();
        }

        @Test
        @DisplayName("기관 요청 기한 알림은 가장 이른 권장 처리일을 실어 대시보드의 기한 임박에 세어진다")
        void alerts_dueRequests_carryEarliestRecommendedDate() {
            // Given
            created(reportAdmin(), TAKEDOWN, posts.create());
            clock.set(Instant.parse("2026-04-07T00:00:00Z"));
            created(reportAdmin(), TAKEDOWN, posts.create());

            // When
            List<String> soon = dueOn("legal-request-due");
            clock.set(Instant.parse("2026-04-20T00:00:00Z"));
            List<String> late = dueOn("legal-request-due");

            // Then
            assertThat(soon).containsExactly("2 2026-04-09");
            assertThat(late).containsExactly("2 2026-04-09");
        }

        @Test
        @DisplayName("내일 삭제되는 선거관리위원회 요청 알림의 기한은 이의신청을 적을 수 있는 오늘이다")
        void alerts_electionDeleteTomorrow_dueToday() {
            // Given
            created(reportAdmin(), ELECTION, posts.create());

            // When
            clock.set(Instant.parse("2026-04-09T00:00:00Z"));

            // Then
            assertThat(dueOn("legal-request-election-delete")).containsExactly("1 2026-04-09");
        }

        @Test
        @DisplayName("재개 판단 알림은 판단의 권장 처리일을, 내일 재개하는 게시물 알림은 재개예정일을 기한으로 싣는다")
        void alerts_resume_carryDates() {
            // Given
            AdminBrowser admin = reportAdmin();
            long id = created(admin, TAKEDOWN, posts.create()).get("id")
                    .asLong();
            act(admin, id, "\"action\":\"NOTICE_DONE\"");
            act(admin, id, "\"action\":\"RESUME_REQUESTED\",\"party\":{\"name\":\"시험게시자\"}");
            String decideBy = get(admin, id).get("stageOn")
                    .asString();

            // When
            List<String> decision = dueOn("copyright-resume-decision-due");
            act(admin, id, "\"action\":\"RESUME_DECISION\",\"accept\":true,\"resumeOn\":\"2026-04-14\"");
            clock.set(Instant.parse("2026-04-13T00:00:00Z"));

            // Then
            assertThat(decision).containsExactly("1 " + decideBy);
            assertThat(dueOn("copyright-resume-tomorrow")).containsExactly("1 2026-04-14");
        }
    }

    @Test
    @DisplayName("수령인을 설정하지 않았으면 공개 안내는 빈 칸이고 점검 알림이 뜬다")
    void agent_unset_publicEmptyAndAlert() {
        // Given
        AdminBrowser visitor = admins.newBrowser();

        // When
        JsonNode agent = visitor.json(visitor.get("/api/public/copyright-agent"));

        // Then
        assertThat(agent.get("configured")
                .asBoolean()).isFalse();
        assertThat(requests.alerts()
                .agentUnset()).isTrue();
    }

    @Nested
    @DisplayName("retention API 테스트")
    class RetentionApiTest {

        @Test
        @DisplayName("신고 메뉴를 볼 수 있는 관리자는 처리 기록 햇수, 서류 달수와 근거 글을 본다")
        void retention_reportViewer_returnsYearsMonthsAndBasis() {
            // Given
            AdminBrowser admin = admins.loginWith("reports:VIEW");

            // When
            JsonNode body = admin.json(admin.get("/api/admin/legal-requests/retention"));

            // Then
            assertThat(body.get("recordsYears")
                    .asInt() + " "
                    + body.get("documentsMonths")
                            .asInt())
                    .isEqualTo("3 6");
            assertThat(body.get("basis")
                    .asString()).startsWith("기간을 정한 법이 없습니다");
        }

        @Test
        @DisplayName("메뉴 권한이 없는 관리자는 기관 요청 보관 기간을 볼 수 없다")
        void retention_withoutReportPermission_isForbidden() {
            // Given
            AdminBrowser admin = admins.loginWith();

            // When
            int status = admin.get("/api/admin/legal-requests/retention")
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(403);
        }
    }
}
