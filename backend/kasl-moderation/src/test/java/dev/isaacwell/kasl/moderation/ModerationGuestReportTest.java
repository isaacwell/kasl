package dev.isaacwell.kasl.moderation;

import java.util.Optional;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.PageRequestParams;
import java.util.Comparator;

import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;

import dev.isaacwell.kasl.retention.RetentionHoldCandidate;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.publishing.HeldPurgeHandler;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.publishing.internal.MembersOnlyTables;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import dev.isaacwell.kasl.policy.PolicyKind;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.publishing.ContentVisibility;

/**
 * 회원 모듈이 없는 사이트의 신고 모듈: 회원 모듈 없이 비회원 신고를 받고, 조치를 기능이 받아 둔 게시자의 통지 주소({@link ReportTarget#authorNoticeContact})로 알리고, 처리
 * 중인 신고가 있는지 알려 준다({@link ReportLookup}). 회원과 함께 쓰는 경우는 회원 모듈의 테스트({@code MemberReportTest})이 본다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class, ModerationGuestReportTest.Targets.class})
class ModerationGuestReportTest {

    private static final String REPORT = ReportLookup.PUBLIC_PATH;

    private static final String ADMIN = "/api/admin/reports";

    private static final String FORMAL = "/api/public/reports/formal";

    private static final String AUTHOR_EMAIL = "author@example.com";

    /** 정식 신고서에 넣는 지어낸 이름과 번호(실제 사람의 것이 아니다). */
    private static final String FORMAL_NAME = "시험신고인바사아자차";

    private static final String FORMAL_PHONE = "010-0000-7612";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Settings settings;

    @Autowired
    private ReportLookup lookup;

    @Autowired
    private GuestPosts posts;

    @Autowired
    private MembersOnlyPosts membersOnlyPosts;

    @Autowired
    private ScopedPosts scopedPosts;

    @Autowired
    private MembersOnlyTables membersOnlyTables;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        posts.reset();
        membersOnlyPosts.reset();
        scopedPosts.reset();
        clock.reset();
    }

    private static String reportBody(long id, String reason) {
        String kinds = "ILLEGAL_FILMING".equals(reason) ? "[\"NONCONSENSUAL_FILMING\"]" : "null";
        return "{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + id + ",\"reason\":\"" + reason
                + "\",\"illegalKinds\":" + kinds + "}";
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private static long lastReportId() {
        return superuser().sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE");
    }

    /** 비회원이 그 주소에서 새 글 하나를 불법촬영물 등으로 신고한다. 돌려주는 값은 신고한 글의 id다. */
    private long reportIllegalFrom(String ip) {
        long id = posts.create();
        MockHttpServletResponse response = admins.newBrowser()
                .remoteAddress(ip)
                .postJson(REPORT, reportBody(id, "ILLEGAL_FILMING"));
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        return id;
    }

    /** 신고의 상태·자동 차단 여부·자동 차단을 건너뛴 까닭(접수한 순서). */
    private static String reportsInOrder() {
        return superuser().sql("""
                SELECT string_agg(status || '/' || auto_blocked::text || '/' || coalesce(auto_block_skipped, '-'), ' '
                                  ORDER BY id)
                  FROM kasl.report
                """)
                .query(String.class)
                .single();
    }

    private List<String> alertKinds() {
        AdminBrowser admin = admins.loginAsSuperAdmin();
        MockHttpServletResponse response = admin.get("/api/admin/dashboard/review-alerts");
        assertThat(response.getStatus()).as("점검 알림 응답")
                .isEqualTo(200);
        List<String> kinds = new ArrayList<>();
        for (JsonNode alert : admin.json(response)) {
            kinds.add(alert.get("kind")
                    .asString());
        }
        return kinds;
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        private JsonNode firstItem() {
            return reportAdmin().json(reportAdmin().get(ADMIN))
                    .path("items")
                    .path(0);
        }

        @Test
        @DisplayName("신고 목록은 대상의 종류 이름과 글 제목을 준다")
        void list_openReport_hasTypeNameAndTitle() {
            // Given
            long id = posts.create();
            admins.newBrowser()
                    .remoteAddress("203.0.113.42")
                    .postJson(REPORT, reportBody(id, "SPAM"));

            // When
            JsonNode item = firstItem();

            // Then
            assertThat(List.of(item.path("targetTypeName")
                    .asString(),
                    item.path("targetTitle")
                            .asString()))
                    .containsExactly(GuestPosts.TYPE, "시험 글 " + id + "의 제목");
        }

        @Test
        @DisplayName("불법촬영물 등으로 신고된 글의 제목은 보내지 않고 까닭만 준다")
        void list_illegalFilming_hidesTitle() {
            // Given
            reportIllegalFrom("203.0.113.42");

            // When
            JsonNode item = firstItem();

            // Then
            assertThat(List.of(String.valueOf(item.path("targetTitle")
                    .isNull()),
                    item.path("targetTitleHidden")
                            .asString()))
                    .containsExactly("true", "ILLEGAL_FILMING");
        }

        @Test
        @DisplayName("막은 글의 제목은 기본 설정에서 보내지 않는다")
        void list_blockedByDefault_hidesTitle() {
            // Given
            long id = posts.create();
            admins.newBrowser()
                    .remoteAddress("203.0.113.42")
                    .postJson(REPORT, reportBody(id, "SPAM"));
            superuser().sql("UPDATE kasl.report SET status = 'BLOCKED'")
                    .update();

            // When
            JsonNode item = firstItem();

            // Then
            assertThat(item.path("targetTitleHidden")
                    .asString()).isEqualTo("BLOCKED");
        }

        @Test
        @DisplayName("막은 글의 제목은 사이트 설정을 켜면 보낸다. 불법촬영물 등은 그래도 숨긴다")
        void list_blockedWithSetting_showsTitleExceptIllegal() {
            // Given
            long id = posts.create();
            admins.newBrowser()
                    .remoteAddress("203.0.113.42")
                    .postJson(REPORT, reportBody(id, "SPAM"));
            superuser().sql("UPDATE kasl.report SET status = 'BLOCKED'")
                    .update();
            reportIllegalFrom("203.0.113.43");
            settings.set(ReportSettings.SHOW_BLOCKED_TITLES, true, SettingChange.because("시험"));

            // When
            List<String> titles = new ArrayList<>();
            try {
                for (JsonNode item : reportAdmin().json(reportAdmin().get(ADMIN))
                        .path("items")) {
                    JsonNode title = item.path("targetTitle");
                    titles.add(title.isNull() ? "-" : title.asString());
                }
            } finally {
                settings.reset(ReportSettings.SHOW_BLOCKED_TITLES, null, SettingChange.because("시험 끝"));
            }

            // Then
            assertThat(titles).containsExactlyInAnyOrder("-", "시험 글 " + id + "의 제목");
        }
    }

    @Nested
    @DisplayName("report 테스트")
    class ReportTest {

        @Test
        @DisplayName("로그인하지 않은 방문자가 신고 화면의 국외 이전 안내를 읽는다. 국외 이전이 없는 처리방침이면 안내가 비어 있다")
        void overseasTransfers_guest_isReadable() {
            // Given
            admins.enforceRequiredDocuments();
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.get("/api/public/reports/overseas-transfers?locale=ko");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            JsonNode view = visitor.json(response);
            assertThat(view.get("rights")
                    .isNull()).isTrue();
            assertThat(view.get("formal")
                    .isNull()).isTrue();
        }

        @Test
        @DisplayName("회원 모듈이 없어도 비회원의 신고를 받고 신고인은 IP 해시로만 남긴다")
        void report_guestWithoutMemberModule_isReceived() {
            // Given
            long id = posts.create();

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .remoteAddress("203.0.113.41")
                    .postJson(REPORT, reportBody(id, "SPAM"));

            // Then
            String stored = superuser().sql("""
                    SELECT status || '/' || (reporter_member_id IS NULL)::text || '/'
                           || (reporter_ip_hash ~ '^[0-9a-f]{64}$')::text
                      FROM kasl.report
                    """)
                    .query(String.class)
                    .single();
            assertThat(response.getStatus() + " " + stored).isEqualTo("201 OPEN/true/true");
        }

        @Test
        @DisplayName("권리침해 신고의 연락받을 이메일이 코어의 주소 검사를 통과하지 못하면(주소 리터럴) 400이다")
        void report_rightsWithAddressLiteralEmail_isInvalid() {
            // Given
            long id = posts.create();
            String body = reportBody(id, "RIGHTS_INFRINGEMENT").replace("}",
                    ",\"email\":\"victim@[127.0.0.1]\",\"emailConsent\":true}");

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .remoteAddress("203.0.113.44")
                    .postJson(REPORT, body);

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("불법촬영물 등의 신고는 접수하면서 바로 막는다")
        void report_illegalFilming_blocksImmediately() {
            // Given
            long id = posts.create();

            // When
            admins.newBrowser()
                    .remoteAddress("203.0.113.42")
                    .postJson(REPORT, reportBody(id, "ILLEGAL_FILMING"));

            // Then
            assertThat(posts.blocked(id)).isTrue();
        }

        @Test
        @DisplayName("같은 방문자가 스팸으로 신고한 뒤 불법촬영물로 다시 신고하면 앞 신고에 묶지 않고 새로 받아 바로 막는다(정식 신고서 값은 둘째에만)")
        void report_illegalFilmingAfterSpam_isNewReportAndBlocks() {
            // Given
            long id = posts.create();
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.45");
            visitor.postJson(REPORT, reportBody(id, "SPAM"));

            // When
            MockHttpServletResponse response = visitor.postJson(REPORT, reportBody(id, "ILLEGAL_FILMING"));

            // Then
            String rows = superuser().sql("""
                    SELECT string_agg(reason || '/' || status || '/' || auto_blocked::text || '/'
                                      || (formal_token_hash IS NOT NULL)::text, ' ' ORDER BY id)
                      FROM kasl.report
                    """)
                    .query(String.class)
                    .single();
            assertThat(response.getStatus() + " " + posts.blocked(id) + " " + rows).isEqualTo(
                    "201 true SPAM/OPEN/false/false ILLEGAL_FILMING/BLOCKED/true/true");
        }

        @Test
        @DisplayName("같은 방문자가 불법촬영물로 두 번 신고하면 한 건이고, 스팸으로 두 번 신고해도 한 건이다")
        void report_sameReasonTwice_staysOneReport() throws Exception {
            // Given
            long illegalId = posts.create();
            long spamId = posts.create();
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.46");
            visitor.postJson(REPORT, reportBody(illegalId, "ILLEGAL_FILMING"));
            visitor.postJson(REPORT, reportBody(spamId, "SPAM"));

            // When
            MockHttpServletResponse illegalAgain = visitor.postJson(REPORT, reportBody(illegalId, "ILLEGAL_FILMING"));
            visitor.postJson(REPORT, reportBody(spamId, "SPAM"));

            // Then
            Integer count = superuser().sql("SELECT count(*) FROM kasl.report")
                    .query(Integer.class)
                    .single();
            assertThat(illegalAgain.getStatus() + " " + count + " " + illegalAgain.getContentAsString().contains(
                    "\"formalToken\":\"")).isEqualTo("201 2 true");
        }
    }

    @Nested
    @DisplayName("report 테스트(비회원 자동 차단 상한)")
    class ReportAutoBlockLimitTest {

        private static String shape(MockHttpServletResponse response) throws Exception {
            return response.getStatus() + " " + response.getContentAsString()
                    .replaceAll("\"([^\"]*)\":\"[^\"]*\"", "\"$1\":\"_\"");
        }

        @Test
        @DisplayName("비회원 한 사람의 불법촬영물 신고는 하루 세 건까지만 바로 막고, 네 번째는 접수만 하고 막지 않는다")
        void report_guestOverReporterDailyLimit_isReceivedWithoutBlocking() {
            // Given
            List<Long> ids = new ArrayList<>();
            for (int count = 0; count < 3; count++) {
                ids.add(reportIllegalFrom("203.0.113.61"));
            }

            // When
            ids.add(reportIllegalFrom("203.0.113.61"));

            // Then
            assertThat(ids.stream()
                    .map(posts::blocked)
                    .toList() + " " + reportsInOrder()).isEqualTo("[true, true, true, false] "
                            + "BLOCKED/true/- BLOCKED/true/- BLOCKED/true/- OPEN/false/guest-limit");
        }

        @Test
        @DisplayName("상한을 넘은 신고의 응답은 상한 안의 응답과 모양이 같다(신고인에게 상한을 드러내지 않는다)")
        void report_guestOverLimit_answersSameShape() throws Exception {
            // Given
            for (int count = 0; count < 2; count++) {
                reportIllegalFrom("203.0.113.62");
            }
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.62");
            MockHttpServletResponse within = visitor.postJson(REPORT, reportBody(posts.create(), "ILLEGAL_FILMING"));

            // When
            MockHttpServletResponse over = visitor.postJson(REPORT, reportBody(posts.create(), "ILLEGAL_FILMING"));

            // Then
            assertThat(shape(over)).startsWith("201 ")
                    .contains("\"formalToken\":\"_\"")
                    .isEqualTo(shape(within));
        }

        @Test
        @DisplayName("사이트 전체의 비회원 불법촬영물 신고는 한 시간 열 건까지만 바로 막고, 열한 번째는 접수만 한다")
        void report_guestOverSiteHourlyLimit_isReceivedWithoutBlocking() {
            // Given
            List<Long> ids = new ArrayList<>();
            for (int count = 0; count < 10; count++) {
                ids.add(reportIllegalFrom("198.51.100." + (count + 1)));
            }

            // When
            long last = reportIllegalFrom("198.51.100.99");

            // Then
            long blockedBefore = ids.stream()
                    .filter(posts::blocked)
                    .count();
            assertThat(blockedBefore + " " + posts.blocked(last) + " " + reportsInOrder().endsWith(
                    " OPEN/false/guest-limit")).isEqualTo("10 false true");
        }

        @Test
        @DisplayName("상한을 넘어 막지 않은 신고가 있으면 지체 없이 확인하라는 점검 알림이 뜬다")
        void report_guestOverLimit_raisesNotBlockedAlert() {
            // Given
            for (int count = 0; count < 3; count++) {
                reportIllegalFrom("203.0.113.63");
            }
            boolean before = alertKinds().contains("report-auto-block-skipped");

            // When
            reportIllegalFrom("203.0.113.63");

            // Then
            assertThat(before + " " + alertKinds().contains("report-auto-block-skipped")).isEqualTo("false true");
        }

        @Test
        @DisplayName("상한을 넘어 막지 않은 까닭이 감사 로그에 남는다")
        void report_guestOverLimit_recordsSkipReasonInAudit() {
            // Given
            for (int count = 0; count < 3; count++) {
                reportIllegalFrom("203.0.113.64");
            }

            // When
            reportIllegalFrom("203.0.113.64");

            // Then
            String detail = superuser().sql("""
                    SELECT (detail ->> 'autoBlocked') || '/' || (detail ->> 'autoBlockSkipped')
                      FROM kasl_audit.audit_log
                     ORDER BY id DESC LIMIT 1
                    """)
                    .query(String.class)
                    .single();
            assertThat(detail).isEqualTo("false/guest-limit");
        }

        @Test
        @DisplayName("하루가 지나면 그 신고인의 신고를 다시 바로 막는다")
        void report_guestAfterDay_blocksAgain() {
            // Given
            for (int count = 0; count < 4; count++) {
                reportIllegalFrom("203.0.113.65");
            }
            clock.advance(Duration.ofHours(25));

            // When
            long id = reportIllegalFrom("203.0.113.65");

            // Then
            assertThat(posts.blocked(id)).isTrue();
        }

        @Test
        @DisplayName("이미 신고한 글을 다시 신고하는 것은 상한을 쓰지 않는다")
        void report_guestSameTargetAgain_doesNotSpendLimit() {
            // Given
            long first = reportIllegalFrom("203.0.113.66");
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.66");
            for (int count = 0; count < 2; count++) {
                visitor.postJson(REPORT, reportBody(first, "ILLEGAL_FILMING"));
            }
            reportIllegalFrom("203.0.113.66");

            // When
            long third = reportIllegalFrom("203.0.113.66");

            // Then
            assertThat(posts.blocked(third)).isTrue();
        }

        @Test
        @DisplayName("관리자가 이미 판단한 글의 신고는 상한을 쓰지 않는다")
        void report_guestOnReviewedTarget_doesNotSpendLimit() {
            // Given
            long reviewed = reportIllegalFrom("203.0.113.67");
            reportAdmin().postJson(ADMIN + "/" + lastReportId() + "/handle",
                    "{\"action\":\"RESTORE\",\"note\":\"시험 처리\",\"confirmedNotIllegal\":true,\"version\":0}");
            admins.newBrowser()
                    .remoteAddress("203.0.113.67")
                    .postJson(REPORT, reportBody(reviewed, "ILLEGAL_FILMING"));
            reportIllegalFrom("203.0.113.67");

            // When
            long third = reportIllegalFrom("203.0.113.67");

            // Then
            assertThat(posts.blocked(reviewed) + " " + posts.blocked(third)).isEqualTo("false true");
        }

        @Test
        @DisplayName("다른 신고가 이미 막은 글의 신고는 상한을 쓰지 않는다")
        void report_guestOnTargetBlockedByOther_doesNotSpendLimit() {
            // Given
            long blocked = reportIllegalFrom("203.0.113.68");
            admins.newBrowser()
                    .remoteAddress("203.0.113.69")
                    .postJson(REPORT, reportBody(blocked, "ILLEGAL_FILMING"));

            // When
            List<Long> ids = new ArrayList<>();
            for (int count = 0; count < 4; count++) {
                ids.add(reportIllegalFrom("203.0.113.69"));
            }

            // Then
            assertThat(ids.stream()
                    .map(posts::blocked)
                    .toList()).containsExactly(true, true, true, false);
        }

        @Test
        @DisplayName("사이트 설정에서 비회원 한 사람의 상한을 바꾸면 세던 창 안에서도 바로 적용한다")
        void report_guestAfterReporterLimitChanged_appliesAtOnce() {
            // Given
            for (int count = 0; count < 4; count++) {
                reportIllegalFrom("203.0.113.70");
            }

            // When
            List<Boolean> blocked = new ArrayList<>();
            try {
                settings.setAll(List.of(new Settings.Assignment<>(ReportSettings.GUEST_AUTO_BLOCK_PER_REPORTER_DAY,
                        4L, null)), "시험");
                clock.advance(Duration.ofMinutes(11));
                blocked.add(posts.blocked(reportIllegalFrom("203.0.113.70")));
                blocked.add(posts.blocked(reportIllegalFrom("203.0.113.70")));
            } finally {
                settings.reset(ReportSettings.GUEST_AUTO_BLOCK_PER_REPORTER_DAY, null, SettingChange.because("시험 끝"));
            }

            // Then
            assertThat(blocked).containsExactly(true, false);
        }

        @Test
        @DisplayName("사이트 전체의 한 시간 상한을 줄이면 바로 적용하고, 여기에 걸린 신고는 신고인의 몫을 쓰지 않는다")
        void report_guestAfterSiteLimitLowered_appliesAtOnceWithoutSpendingReporterLimit() {
            // Given
            reportIllegalFrom("198.51.100.81");

            // When
            List<Boolean> blocked = new ArrayList<>();
            try {
                settings.setAll(List.of(new Settings.Assignment<>(ReportSettings.GUEST_AUTO_BLOCK_PER_SITE_HOUR,
                        1L, null)), "시험");
                blocked.add(posts.blocked(reportIllegalFrom("203.0.113.77")));
            } finally {
                settings.reset(ReportSettings.GUEST_AUTO_BLOCK_PER_SITE_HOUR, null, SettingChange.because("시험 끝"));
            }
            for (int count = 0; count < 3; count++) {
                blocked.add(posts.blocked(reportIllegalFrom("203.0.113.77")));
            }

            // Then
            assertThat(blocked).containsExactly(false, true, true, true);
        }

        @Test
        @DisplayName("회원이 없는 사이트의 사이트 설정에는 비회원 신고의 상한만 있고 회원 신고의 상한은 없다")
        void keys_withoutMembers_hideMemberLimit() {
            // Given, When
            List<String> names = settings.keys()
                    .stream()
                    .map(SettingKey::name)
                    .toList();

            // Then
            assertThat(names).contains(ReportSettings.GUEST_AUTO_BLOCK_PER_REPORTER_DAY.name(),
                    ReportSettings.GUEST_AUTO_BLOCK_PER_SITE_HOUR.name())
                    .doesNotContain(ReportSettings.MEMBER_AUTO_BLOCK_PER_DAY.name());
        }

        @Test
        @DisplayName("동시에 몰린 비회원 신고도 사이트 전체 상한(열 건)을 넘겨 막지 못한다")
        void report_guestConcurrentOverSiteLimit_blocksExactlyLimit() throws Exception {
            // Given
            int requests = 16;
            List<Long> ids = new ArrayList<>();
            List<AdminBrowser> visitors = new ArrayList<>();
            for (int index = 0; index < requests; index++) {
                ids.add(posts.create());
                visitors.add(admins.newBrowser()
                        .remoteAddress("198.51.100." + (index + 101)));
            }
            CountDownLatch start = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(requests);
            List<Future<Integer>> results = new ArrayList<>();

            // When
            try {
                for (int index = 0; index < requests; index++) {
                    AdminBrowser visitor = visitors.get(index);
                    String body = reportBody(ids.get(index), "ILLEGAL_FILMING");
                    results.add(pool.submit(() -> {
                        start.await();
                        return visitor.postJson(REPORT, body)
                                .getStatus();
                    }));
                }
                start.countDown();
                for (Future<Integer> result : results) {
                    result.get(60, TimeUnit.SECONDS);
                }
            } finally {
                pool.shutdownNow();
            }

            // Then
            assertThat(ids.stream()
                    .filter(posts::blocked)
                    .count()).isEqualTo(10);
        }
    }

    @Nested
    @DisplayName("submitFormal 테스트(비회원 자동 차단 상한)")
    class SubmitFormalAfterLimitTest {

        private String formalBody(String token) {
            LogLeakMarkers.register(FORMAL_NAME, "01000007612");
            return "{\"token\":\"" + token + "\",\"name\":\"" + FORMAL_NAME + "\",\"phone\":\"" + FORMAL_PHONE
                    + "\",\"email\":\"reporter@example.com\",\"consent\":true}";
        }

        /** 상한을 넘겨 막히지 않은 신고 하나를 만들고 그 글의 id와 정식 신고서 값을 돌려준다. */
        private Map.Entry<Long, String> createSkippedReport(String ip) {
            for (int count = 0; count < 3; count++) {
                reportIllegalFrom(ip);
            }
            long id = posts.create();
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress(ip);
            MockHttpServletResponse response = visitor.postJson(REPORT, reportBody(id, "ILLEGAL_FILMING"));
            return Map.entry(id, visitor.json(response)
                    .get("formalToken")
                    .asString());
        }

        @Test
        @DisplayName("상한을 넘어 막지 않은 신고에 정식 신고서가 들어오면 그때 막는다")
        void submitFormal_onLimitSkippedReport_blocksThen() {
            // Given
            Map.Entry<Long, String> skipped = createSkippedReport("203.0.113.71");
            boolean before = posts.blocked(skipped.getKey());

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .remoteAddress("203.0.113.71")
                    .postJson(FORMAL, formalBody(skipped.getValue()));

            // Then
            assertThat(response.getStatus() + " " + before + " " + posts.blocked(skipped.getKey()) + " "
                    + reportsInOrder().endsWith(" BLOCKED/true/-")).isEqualTo("201 false true true");
        }

        @Test
        @DisplayName("정식 신고서로 막은 뒤에는 막지 않았다는 점검 알림이 사라지고 바로 차단한 신고의 알림에 든다")
        void submitFormal_onLimitSkippedReport_movesAlert() {
            // Given
            Map.Entry<Long, String> skipped = createSkippedReport("203.0.113.72");

            // When
            admins.newBrowser()
                    .remoteAddress("203.0.113.72")
                    .postJson(FORMAL, formalBody(skipped.getValue()));

            // Then
            assertThat(alertKinds()).contains("report-urgent")
                    .doesNotContain("report-auto-block-skipped");
        }

        /** 그 주소에서 새 글 하나를 불법촬영물 등으로 신고하고 그 글의 id와 정식 신고서 값을 돌려준다. */
        private Map.Entry<Long, String> reportWithToken(String ip) {
            long id = posts.create();
            return Map.entry(id, reportWithToken(id, ip));
        }

        private String reportWithToken(long id, String ip) {
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress(ip);
            MockHttpServletResponse response = visitor.postJson(REPORT, reportBody(id, "ILLEGAL_FILMING"));
            assertThat(response.getStatus()).as("신고 응답")
                    .isEqualTo(201);
            return visitor.json(response)
                    .get("formalToken")
                    .asString();
        }

        private int submit(String token, String ip) {
            return admins.newBrowser()
                    .remoteAddress(ip)
                    .postJson(FORMAL, formalBody(token))
                    .getStatus();
        }

        private static String lastFormalAudit() {
            return superuser()
                    .sql("""
                            SELECT coalesce(detail ->> 'autoBlocked', '-') || '/' || coalesce(detail ->> 'autoBlockSkipped', '-')
                              FROM kasl_audit.audit_log
                             WHERE action = 'report.formal'
                             ORDER BY id DESC LIMIT 1
                            """)
                    .query(String.class)
                    .single();
        }

        @Test
        @DisplayName("정식 신고서로 막는 것도 신고인마다 하루 세 건까지이고, 그 뒤는 정식 신고를 받되 막지 않는다")
        void submitFormal_overReporterDailyLimit_isReceivedWithoutBlocking() {
            // Given
            String ip = "203.0.113.73";
            for (int count = 0; count < 3; count++) {
                reportIllegalFrom(ip);
            }
            List<Map.Entry<Long, String>> skipped = new ArrayList<>();
            skipped.add(reportWithToken(ip));
            skipped.add(reportWithToken(ip));
            // 신고 접수의 횟수 제한(10분)을 넘긴다. 정식 신고서를 낼 수 있는 30분 안이다
            clock.advance(Duration.ofMinutes(11));
            skipped.add(reportWithToken(ip));
            skipped.add(reportWithToken(ip));

            // When
            List<Integer> statuses = new ArrayList<>();
            for (Map.Entry<Long, String> report : skipped) {
                statuses.add(submit(report.getValue(), ip));
            }

            // Then
            String contacts = superuser().sql("""
                    SELECT count(*) || '/' || count(c.notice_due_on)
                      FROM kasl.report_contact c JOIN kasl.report r ON r.id = c.report_id
                     WHERE r.formal_at IS NOT NULL
                    """)
                    .query(String.class)
                    .single();
            assertThat(statuses + " " + skipped.stream()
                    .map(report -> posts.blocked(report.getKey()))
                    .toList() + " "
                    + reportsInOrder().endsWith(
                            "BLOCKED/true/- BLOCKED/true/- BLOCKED/true/- OPEN/false/guest-limit")
                    + " " + contacts
                    + " " + lastFormalAudit())
                    .isEqualTo("[201, 201, 201, 201] [true, true, true, false] true 4/4 -/formal-limit");
        }

        @Test
        @DisplayName("사이트 전체의 한 시간 상한은 간편 신고와 정식 신고가 함께 쓴다: 다 찼으면 다른 주소의 정식 신고서로도 막지 않는다")
        void submitFormal_overSiteHourlyLimit_isReceivedWithoutBlocking() {
            // Given
            for (int count = 0; count < 3; count++) {
                reportIllegalFrom("203.0.113.74");
            }
            Map.Entry<Long, String> first = reportWithToken("203.0.113.74");
            submit(first.getValue(), "203.0.113.74");
            for (int count = 0; count < 6; count++) {
                reportIllegalFrom("198.51.100." + (count + 31));
            }
            Map.Entry<Long, String> over = reportWithToken("198.51.100.40");

            // When
            int status = submit(over.getValue(), "198.51.100.40");

            // Then
            Integer blocked = superuser().sql("SELECT count(*) FROM kasl.report WHERE status = 'BLOCKED'")
                    .query(Integer.class)
                    .single();
            assertThat(status + " " + posts.blocked(first.getKey()) + " " + posts.blocked(over.getKey()) + " "
                    + reportsInOrder().endsWith(" OPEN/false/guest-limit") + " " + blocked).isEqualTo(
                            "201 true false true 10");
        }

        @Test
        @DisplayName("정식 신고서를 다른 주소에서 내도 처음 신고한 주소의 몫으로 센다")
        void submitFormal_fromOtherAddress_countsFirstReporter() {
            // Given
            String ip = "203.0.113.75";
            for (int count = 0; count < 3; count++) {
                reportIllegalFrom(ip);
            }
            List<Map.Entry<Long, String>> skipped = new ArrayList<>();
            skipped.add(reportWithToken(ip));
            skipped.add(reportWithToken(ip));
            clock.advance(Duration.ofMinutes(11));
            skipped.add(reportWithToken(ip));
            skipped.add(reportWithToken(ip));

            // When
            for (int index = 0; index < skipped.size(); index++) {
                submit(skipped.get(index)
                        .getValue(), "198.51.100." + (index + 51));
            }

            // Then
            assertThat(skipped.stream()
                    .map(report -> posts.blocked(report.getKey()))
                    .toList()).isEqualTo(List.of(true, true, true, false));
        }

        @Test
        @DisplayName("다른 신고가 이미 막은 글의 정식 신고는 상한의 몫을 쓰지 않는다")
        void submitFormal_onTargetBlockedByOther_doesNotSpendLimit() {
            // Given
            String ip = "203.0.113.76";
            for (int count = 0; count < 3; count++) {
                reportIllegalFrom(ip);
            }
            Map.Entry<Long, String> covered = reportWithToken(ip);
            admins.newBrowser()
                    .remoteAddress("198.51.100.61")
                    .postJson(REPORT, reportBody(covered.getKey(), "ILLEGAL_FILMING"));
            submit(covered.getValue(), ip);
            clock.advance(Duration.ofMinutes(11));
            List<Map.Entry<Long, String>> skipped = new ArrayList<>();
            for (int count = 0; count < 3; count++) {
                skipped.add(reportWithToken(ip));
            }

            // When
            for (Map.Entry<Long, String> report : skipped) {
                submit(report.getValue(), ip);
            }

            // Then
            assertThat(skipped.stream()
                    .map(report -> posts.blocked(report.getKey()))
                    .toList()).isEqualTo(List.of(true, true, true));
        }

        @Test
        @DisplayName("같은 이메일로 낸 정식 신고는 모두 받되 접수 안내 메일은 하루 세 통까지만 보내고, 본문은 이미 볼 수 없게 했다고 하지 않는다")
        void submitFormal_sameEmailRepeated_limitsReceiptMail() {
            // Given
            List<Integer> statuses = new ArrayList<>();
            for (int count = 0; count < 3; count++) {
                String ip = "198.51.100." + (count + 71);
                statuses.add(submit(reportWithToken(ip).getValue(), ip));
            }

            // When
            statuses.add(submit(reportWithToken("198.51.100.79").getValue(), "198.51.100.79"));

            // Then
            outbox.deliverPending();
            String limited = superuser().sql("""
                    SELECT string_agg(coalesce(detail ->> 'receiptMail', '-'), ' ' ORDER BY id)
                      FROM kasl_audit.audit_log WHERE action = 'report.formal'
                    """)
                    .query(String.class)
                    .single();
            assertThat(statuses + " " + mails.to("reporter@example.com")
                    .size() + " " + limited).isEqualTo("[201, 201, 201, 201] 3 - - - limited");
            assertThat(mails.lastTo("reporter@example.com")
                    .text()).contains("담당자가 확인해 조치하고")
                    .doesNotContain("볼 수 없게 되었습니다");
        }
    }

    @Nested
    @DisplayName("report 테스트(회원 전용 대상)")
    class ReportMembersOnlyTest {

        private static String body(long id, String reason) {
            return reportBody(id, reason).replace(GuestPosts.TYPE, MembersOnlyPosts.TYPE);
        }

        private static String shape(MockHttpServletResponse response) throws Exception {
            return response.getStatus() + " " + response.getContentAsString()
                    .replaceAll("\"([^\"]*)\":\"[^\"]*\"", "\"$1\":\"_\"")
                    .replaceAll(":null", ":_");
        }

        @Test
        @DisplayName("비회원이 회원 전용 대상을 신고하면 있는 글과 없는 글의 응답이 같고(201), 없는 글은 저장하지 않는다")
        void report_guestMembersOnlyMissing_answersSameWithoutSaving() throws Exception {
            // Given
            long existing = membersOnlyPosts.create();
            long missing = existing + 1000;
            AdminBrowser first = admins.newBrowser()
                    .remoteAddress("203.0.113.47");
            AdminBrowser second = admins.newBrowser()
                    .remoteAddress("203.0.113.48");

            // When
            MockHttpServletResponse present = first.postJson(REPORT, body(existing, "ILLEGAL_FILMING"));
            MockHttpServletResponse absent = second.postJson(REPORT, body(missing, "ILLEGAL_FILMING"));

            // Then
            String rows = superuser().sql("SELECT string_agg(target_id::text, ',') FROM kasl.report")
                    .query(String.class)
                    .single();
            assertThat(shape(absent)).isEqualTo(shape(present));
            assertThat(shape(present) + " " + rows).startsWith("201 ")
                    .endsWith(" " + existing);
        }

        @Test
        @DisplayName("신고하는 사람에게 보이지 않는 글(reportableBy 거짓)은 없는 글과 같은 400이고 저장하지 않는다. 보이는 글은 받는다")
        void report_notReportableByGuest_isRejectedLikeMissing() throws Exception {
            // Given
            long open = scopedPosts.create();
            long restricted = scopedPosts.createRestricted();
            long missing = restricted + 1000;
            AdminBrowser guest = admins.newBrowser()
                    .remoteAddress("203.0.113.50");

            // When
            MockHttpServletResponse hidden = guest.postJson(REPORT, reportBody(restricted, "SPAM").replace(
                    GuestPosts.TYPE, ScopedPosts.TYPE));
            MockHttpServletResponse absent = guest.postJson(REPORT, reportBody(missing, "SPAM").replace(GuestPosts.TYPE,
                    ScopedPosts.TYPE));
            MockHttpServletResponse visible = guest.postJson(REPORT, reportBody(open, "SPAM").replace(GuestPosts.TYPE,
                    ScopedPosts.TYPE));

            // Then
            String rows = superuser().sql("SELECT string_agg(target_id::text, ',') FROM kasl.report")
                    .query(String.class)
                    .single();
            assertThat(shape(hidden) + " | " + visible.getStatus() + " " + rows).isEqualTo(shape(absent) + " | 201 "
                    + open)
                    .startsWith("400 ");
        }

        @Test
        @DisplayName("비회원이 회원 전용이 아닌 대상의 없는 글을 신고하면 400이다")
        void report_guestPublicMissing_isRejected() {
            // Given
            long missing = posts.create() + 1000;

            // When
            int status = admins.newBrowser()
                    .remoteAddress("203.0.113.49")
                    .postJson(REPORT, reportBody(missing, "SPAM"))
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(400);
        }
    }

    @Nested
    @DisplayName("handle 테스트")
    class HandleTest {

        @Test
        @DisplayName("회원이 아닌 게시자가 통지 주소를 남겼으면 임시조치를 그 주소로 알린다(정보통신망법 제44조의2 ①·②)")
        void handle_temporaryBlock_notifiesAuthorNoticeContact() {
            // Given
            long id = posts.create();
            admins.newBrowser()
                    .remoteAddress("203.0.113.43")
                    .postJson(REPORT, reportBody(id, "RIGHTS_INFRINGEMENT"));
            long reportId = lastReportId();

            // When
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle",
                    "{\"action\":\"TEMPORARY_BLOCK\",\"days\":7,\"note\":\"시험 처리\",\"version\":0}");
            outbox.deliverPending();

            // Then
            assertThat(posts.blocked(id) + " " + mails.lastTo(AUTHOR_EMAIL)
                    .subject()).contains("true", "임시조치");
        }

        private void handleRightsReport(long id, String action) {
            admins.newBrowser()
                    .remoteAddress("203.0.113.44")
                    .postJson(REPORT, reportBody(id, "RIGHTS_INFRINGEMENT").replace("}",
                            ",\"email\":\"reporter@example.com\",\"emailConsent\":true,\"locale\":\"ko\"}"));
            reportAdmin().postJson(ADMIN + "/" + lastReportId() + "/handle",
                    "{\"action\":\"" + action + "\",\"note\":\"시험 처리\",\"version\":0}");
            outbox.deliverPending();
        }

        @Test
        @DisplayName("지운 글의 게시자에게는 제목, 신고가 접수된 날, 신고 사유를 알리고, 복구할 수 없다는 것과 이유를 문의할 곳을 안내한다")
        void handle_remove_authorMailTellsWhichPost() {
            // Given
            long id = posts.create();
            posts.publishAt(id, "/guest-posts/" + id);

            // When
            handleRightsReport(id, "REMOVE");

            // Then
            assertThat(mails.lastTo(AUTHOR_EMAIL)
                    .text()).contains("글 종류: ", "글 제목: 시험 글 " + id + "의 제목", "/guest-posts/" + id,
                            "신고가 접수된 날: ",
                            "신고 사유: 권리 침해(명예훼손, 사생활 침해, 저작권 등)", "복구할 수 없습니다", "삭제한 이유가 궁금하시면",
                            "\"개인정보 처리방침\"에 기재된 담당자 연락처")
                    .doesNotContain("의견");
        }

        @Test
        @DisplayName("임시조치한 글의 게시자에게는 기한 전에 의견을 낼 수 있다는 것과, 기한이 지나면 삭제하거나 다시 공개한다는 것을 알린다")
        void handle_temporaryBlock_authorMailInvitesOpinionBeforeDeadline() {
            // Given
            long id = posts.create();
            admins.newBrowser()
                    .remoteAddress("203.0.113.45")
                    .postJson(REPORT, reportBody(id, "ABUSE"));

            // When
            reportAdmin().postJson(ADMIN + "/" + lastReportId() + "/handle",
                    "{\"action\":\"TEMPORARY_BLOCK\",\"days\":7,\"note\":\"시험 처리\",\"version\":0}");
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(AUTHOR_EMAIL)
                    .text()).contains("신고 사유: 욕설·괴롭힘", "접근을 차단하는 기한: ", "이 조치에 의견이 있으면 위 기한이 지나기 전에",
                            "기한이 지나면 사이트 운영자가 게시물을 삭제하거나 다시 공개하며");
        }

        @Test
        @DisplayName("이용약관이 시행 중이면 임시조치에 대한 의견을 이용약관에 기재된 문의처로 받는다고 알린다")
        void handle_temporaryBlockWithTerms_authorMailPointsToTerms() {
            // Given
            long id = posts.create();
            admins.enforceDocument(PolicyKind.TERMS);
            admins.newBrowser()
                    .remoteAddress("203.0.113.46")
                    .postJson(REPORT, reportBody(id, "ABUSE"));

            // When
            try {
                reportAdmin().postJson(ADMIN + "/" + lastReportId() + "/handle",
                        "{\"action\":\"TEMPORARY_BLOCK\",\"days\":7,\"note\":\"시험 처리\",\"version\":0}");
                outbox.deliverPending();
            } finally {
                superuser().sql("DELETE FROM kasl.policy_document WHERE kind = 'TERMS'")
                        .update();
            }

            // Then
            assertThat(mails.lastTo(AUTHOR_EMAIL)
                    .text()).contains("사이트에 직접 접속해 화면 아래의 \"이용약관\"에 기재된 문의처로 알려 주세요")
                    .doesNotContain("개인정보 처리방침");
        }

        /** 비회원이 신고하고(권리 침해면 결과를 받을 이메일도 남긴다) 관리자가 처리한 신고의 id. */
        private long reportFrom(String ip, long postId, String reason) {
            String email = "RIGHTS_INFRINGEMENT".equals(reason)
                    ? ",\"email\":\"reporter@example.com\",\"emailConsent\":true,\"locale\":\"ko\"}"
                    : "}";
            admins.newBrowser()
                    .remoteAddress(ip)
                    .postJson(REPORT, reportBody(postId, reason).replace("}", email));
            return lastReportId();
        }

        private void handleLatest(AdminBrowser admin, long reportId, String fields) {
            long version = admin.json(admin.get(ADMIN + "/" + reportId))
                    .get("version")
                    .asLong();
            assertThat(admin.postJson(ADMIN + "/" + reportId + "/handle", "{" + fields
                    + ",\"note\":\"시험 처리\",\"version\":" + version + "}")
                    .getStatus()).as("처리 응답")
                    .isEqualTo(200);
        }

        @Test
        @DisplayName("다른 신고가 아직 막고 있는 글의 해제는 게시자와 신고인에게 계속 볼 수 없다고 알리고, 마지막 신고를 풀 때 다시 볼 수 있다고 알린다")
        void handle_restoreWhileBlockedByOther_mailSaysStillHidden() {
            // Given
            long id = posts.create();
            AdminBrowser admin = reportAdmin();
            long illegal = reportFrom("203.0.113.47", id, "ILLEGAL_FILMING");
            long rights = reportFrom("203.0.113.48", id, "RIGHTS_INFRINGEMENT");
            handleLatest(admin, rights, "\"action\":\"TEMPORARY_BLOCK\",\"days\":7");
            outbox.deliverPending();
            mails.clear();

            // When
            handleLatest(admin, rights, "\"action\":\"RESTORE\"");
            outbox.deliverPending();
            boolean blocked = posts.blocked(id);
            MailMessage author = mails.lastTo(AUTHOR_EMAIL);
            MailMessage reporter = mails.lastTo("reporter@example.com");
            handleLatest(admin, illegal, "\"action\":\"RESTORE\",\"confirmedNotIllegal\":true");
            outbox.deliverPending();

            // Then
            assertThat(blocked).isTrue();
            assertThat(author.subject()).endsWith("게시물의 임시조치가 해제되었지만 게시물은 계속 볼 수 없습니다");
            assertThat(reporter.subject()).endsWith("신고하신 게시물의 임시조치가 해제되었지만 게시물은 계속 볼 수 없습니다");
            assertThat(author.text() + reporter.text()).contains("다른 사유로 계속 다른 사람이 볼 수 없습니다")
                    .doesNotContain("다시 볼 수 있게", "다른 신고", "불법촬영물");
            assertThat(mails.lastTo(AUTHOR_EMAIL)
                    .text()).contains("이제 다른 사람도 게시물을 볼 수 있습니다");
        }

        @Test
        @DisplayName("다른 신고가 막고 있는 불법촬영물 신고의 해제는 접속차단을 해제했지만 계속 볼 수 없다고 알린다")
        void handle_restoreIllegalWhileBlockedByOther_mailSaysStillHidden() {
            // Given
            long id = posts.create();
            AdminBrowser admin = reportAdmin();
            long illegal = reportFrom("203.0.113.47", id, "ILLEGAL_FILMING");
            handleLatest(admin, reportFrom("203.0.113.48", id, "RIGHTS_INFRINGEMENT"),
                    "\"action\":\"TEMPORARY_BLOCK\",\"days\":7");

            // When
            handleLatest(admin, illegal, "\"action\":\"RESTORE\",\"confirmedNotIllegal\":true");
            outbox.deliverPending();

            // Then
            MailMessage mail = mails.lastTo(AUTHOR_EMAIL);
            assertThat(mail.subject()).endsWith("게시물의 숨김 처리가 해제되었지만 게시물은 계속 볼 수 없습니다");
            assertThat(mail.text()).contains("이 숨김 처리는 해제되었습니다. 다만 이 게시물은 다른 사유로 계속 다른 사람이 볼 수 없습니다")
                    .doesNotContain("불법촬영물", "신고", "이제 다른 사람도");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource({"REMOVE,false", "DISMISS,true"})
        @DisplayName("신고인에게는 삭제한 결과에 의견을 묻지 않고, 조치하지 않은 결과에는 의견을 알릴 곳을 안내한다")
        void handle_result_reporterMailAsksOpinionOnlyWhenUseful(String action, boolean asks) {
            // When
            handleRightsReport(posts.create(), action);

            // Then
            assertThat(mails.lastTo("reporter@example.com")
                    .text()
                    .contains("의견이 있으면")).isEqualTo(asks);
        }

        @Test
        @DisplayName("신고인에게는 신고가 접수된 날만 더하고 제목은 넣지 않는다(제목 자체가 침해 내용일 수 있다)")
        void handle_remove_reporterMailOmitsTitle() {
            // Given
            long id = posts.create();

            // When
            handleRightsReport(id, "REMOVE");

            // Then
            assertThat(mails.lastTo("reporter@example.com")
                    .text()).contains("신고가 접수된 날: ")
                    .doesNotContain("글 제목", "의 제목");
        }

        @Test
        @DisplayName("언어가 없는 글의 주소는 받는 사람의 언어로 적고, 신고 기록의 위치는 그대로 둔다")
        void handle_authorReadsEnglish_mailHasEnglishAddress() {
            // Given
            long id = posts.create();
            posts.publishAt(id, "/guest-posts/" + id);
            posts.noticeIn(id, "en");

            // When
            handleRightsReport(id, "REMOVE");

            // Then
            String recorded = superuser().sql("SELECT location FROM kasl.report ORDER BY id DESC LIMIT 1")
                    .query(String.class)
                    .single();
            assertThat(mails.lastTo(AUTHOR_EMAIL)
                    .text()).contains(recorded.replace("/guest-posts/", "/en/guest-posts/"), "Title: ");
            assertThat(recorded).doesNotContain("/en/");
        }

        @Test
        @DisplayName("한 언어로만 있는 글의 주소는 받는 사람의 언어가 달라도 그 글의 언어로 적는다")
        void handle_postInOtherLanguage_mailKeepsPostAddress() {
            // Given
            long id = posts.create();
            posts.publishAt(id, "/guest-posts/" + id);
            posts.writtenIn(id, Locale.KOREAN);
            posts.noticeIn(id, "en");

            // When
            handleRightsReport(id, "REMOVE");

            // Then
            assertThat(mails.lastTo(AUTHOR_EMAIL)
                    .text()).contains("/guest-posts/" + id)
                    .doesNotContain("/en/");
        }

        @Test
        @DisplayName("불법촬영물등 신고의 게시자 메일에는 제목과 신고 사유를 넣지 않는다(제목은 언제나 가리고, 사유로는 신고인이 드러날 수 있다)")
        void handle_illegalFilming_authorMailOmitsTitle() {
            // Given
            long id = posts.create();
            admins.newBrowser()
                    .remoteAddress("203.0.113.45")
                    .postJson(REPORT, reportBody(id, "ILLEGAL_FILMING"));

            // When
            reportAdmin().postJson(ADMIN + "/" + lastReportId() + "/handle",
                    "{\"action\":\"REMOVE\",\"note\":\"시험 처리\",\"version\":0}");
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(AUTHOR_EMAIL)
                    .text()).contains("복구할 수 없습니다")
                    .doesNotContain("의 제목", "신고 사유", "불법촬영물");
        }
    }

    @Nested
    @DisplayName("searchTargets 테스트")
    class SearchTargetsTest {

        @Test
        @DisplayName("대신 등록하는 요청의 대상 글을 이름으로 찾고, 결과를 보인 것을 열람 기록에 남기되 찾은 말은 남기지 않는다")
        void searchTargets_byName_recordsViewWithoutQuery() {
            // Given
            long first = posts.create();
            long second = posts.create();

            // When
            AdminBrowser admin = reportAdmin();
            MockHttpServletResponse response = admin.get(ADMIN + "/targets/" + GuestPosts.TYPE + "?q=" + second);

            // Then
            JsonNode found = admin.json(response);
            String logged = superuser().sql("""
                    SELECT subject_ref || ' ' || detail::text FROM kasl_audit.audit_log
                     WHERE action = 'personal-data.list' AND target_type = 'reports'
                     ORDER BY id DESC LIMIT 1
                    """)
                    .query(String.class)
                    .single();
            assertThat(response.getStatus() + " " + found.path("totalItems") + " " + found.at("/items/0")
                    .get("label")
                    .asString() + " " + logged).startsWith("200 1 시험 글 " + second + " " + GuestPosts.TYPE + ":"
                            + second)
                    .doesNotContain("q=")
                    .doesNotContain(GuestPosts.TYPE + ":" + first);
        }

        @Test
        @DisplayName("둘째 페이지에는 그 페이지의 글과 전체 건수가 나오고, 열람 기록은 페이지마다 그 페이지의 글로 남는다")
        void searchTargets_secondPage_recordsItsOwnRows() {
            // Given
            long first = posts.create();
            long second = posts.create();
            AdminBrowser admin = reportAdmin();
            String url = ADMIN + "/targets/" + GuestPosts.TYPE + "?q=시험 글&size=1&page=";

            // When
            JsonNode top = admin.json(admin.get(url + 1));
            JsonNode next = admin.json(admin.get(url + 2));

            // Then
            List<@Nullable String> logged = superuser().sql("""
                    SELECT subject_ref || ' ' || (detail ->> 'page') FROM kasl_audit.audit_log
                     WHERE action = 'personal-data.list' AND target_type = 'reports' ORDER BY id DESC LIMIT 2
                    """)
                    .query(String.class)
                    .list();
            assertThat(top.at("/items/0/id")
                    .asLong() + " "
                    + next.at("/items/0/id")
                            .asLong()
                    + " " + next.at("/items/0/author")
                            .asString()
                    + " " + next.at("/items/0/status")
                            .asString()
                    + " " + (next.path("totalItems")
                            .asInt() >= 2))
                    .isEqualTo(second + " " + first + " 손님 접수 true");
            assertThat(logged).containsExactly(GuestPosts.TYPE + ":" + first + " 2", GuestPosts.TYPE + ":" + second
                    + " 1");
        }

        @Test
        @DisplayName("등록 권한(수정)이 없으면 찾을 수 없다")
        void searchTargets_viewOnly_isForbidden() {
            // Given
            posts.create();

            // When
            MockHttpServletResponse response = admins.loginWith("reports:VIEW")
                    .get(ADMIN + "/targets/" + GuestPosts.TYPE + "?q=1");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("신고 대상이 아닌 종류는 404다")
        void searchTargets_unknownType_isNotFound() {
            // When
            MockHttpServletResponse response = reportAdmin().get(ADMIN + "/targets/nothing?q=1");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("reportTargetMembersOnlyTables 테스트")
    class ReportTargetMembersOnlyTablesTest {

        @Test
        @DisplayName("회원만 보는 신고 대상의 테이블을 코어에 알리고, 공개 대상의 것은 알리지 않는다(코어가 공개 노출 경로에서 막고 파일을 공개하지 않는다)")
        void tables_membersOnlyTarget_areGuarded() {
            // Given
            String type = MembersOnlyPosts.TYPE;

            // When
            Map<String, String> tables = membersOnlyTables.tables();

            // Then
            assertThat(tables).containsEntry("site.members_only_post", type)
                    .doesNotContainValue(GuestPosts.TYPE);
            assertThat(membersOnlyTables.membersOnlyType(type)).isTrue();
            assertThat(membersOnlyTables.membersOnlyType(GuestPosts.TYPE)).isFalse();
        }
    }

    @Nested
    @DisplayName("hasPendingReport 테스트")
    class HasPendingReportTest {

        @Test
        @DisplayName("처리 중인 신고가 있으면 참이고 처리가 끝나면 거짓이다")
        void hasPendingReport_openThenDismissed_changes() {
            // Given
            long id = posts.create();
            admins.newBrowser()
                    .remoteAddress("203.0.113.44")
                    .postJson(REPORT, reportBody(id, "SPAM"));
            boolean before = lookup.hasPendingReport(GuestPosts.TYPE, id);

            // When
            reportAdmin().postJson(ADMIN + "/" + lastReportId() + "/handle",
                    "{\"action\":\"DISMISS\",\"note\":\"시험 처리\",\"version\":0}");

            // Then
            assertThat(before + " " + lookup.hasPendingReport(GuestPosts.TYPE, id)).isEqualTo("true false");
        }
    }

    @Nested
    @DisplayName("holdDeletion 테스트")
    class HoldDeletionTest {

        private JsonNode view(long reportId) {
            AdminBrowser admin = reportAdmin();
            return admin.json(admin.get(ADMIN + "/" + reportId));
        }

        @Test
        @DisplayName("처리 중인 신고가 없으면 거짓이고 감사 기록도 남기지 않는다")
        void holdDeletion_withoutPendingReport_isFalse() {
            // Given
            long id = posts.create();

            // When
            boolean held = lookup.holdDeletion(GuestPosts.TYPE, id, ReportLookup.DeletionCause.AUTHOR);

            // Then
            assertThat(held + " " + auditCount("report.delete-hold")).isEqualTo("false 0");
        }

        @Test
        @DisplayName("처리 중인 신고가 있으면 참이고 신고에 요청 시각이 적히며, 다시 불러도 감사 기록은 한 번이다")
        void holdDeletion_withPendingReport_marksOnce() {
            // Given
            long id = posts.create();
            admins.newBrowser()
                    .remoteAddress("203.0.113.46")
                    .postJson(REPORT, reportBody(id, "SPAM"));

            // When
            boolean first = lookup.holdDeletion(GuestPosts.TYPE, id, ReportLookup.DeletionCause.AUTHOR);
            boolean second = lookup.holdDeletion(GuestPosts.TYPE, id, ReportLookup.DeletionCause.AUTHOR);

            // Then
            assertThat(first + " " + second + " " + auditCount("report.delete-hold") + " " + view(lastReportId()).get(
                    "deletion")
                    .get("cause")
                    .asString()).isEqualTo("true true 1 AUTHOR");
        }

        @Test
        @DisplayName("마지막 신고가 끝나는 처리에서 잠가 둔 삭제를 마무리하게 하고 그 뒤에는 잠가 둔 내용을 볼 수 없다")
        void handle_lastReportClosed_finishesDeletion() {
            // Given
            long id = posts.create();
            admins.newBrowser()
                    .remoteAddress("203.0.113.47")
                    .postJson(REPORT, reportBody(id, "SPAM"));
            long reportId = lastReportId();
            lookup.holdDeletion(GuestPosts.TYPE, id, ReportLookup.DeletionCause.AUTHOR);
            AdminBrowser admin = reportAdmin();
            int before = admin.get(ADMIN + "/" + reportId + "/held-content")
                    .getStatus();
            int finishedBefore = posts.finished(id);

            // When
            admin.postJson(ADMIN + "/" + reportId + "/handle", "{\"action\":\"DISMISS\",\"note\":\"시험 처리\",\"version\":"
                    + view(reportId).get("version")
                            .asLong()
                    + "}");

            // Then
            assertThat(before + " " + finishedBefore + " " + posts.finished(id) + " " + admin.get(ADMIN + "/" + reportId
                    + "/held-content")
                    .getStatus()).isEqualTo("200 0 1 404");
        }
    }

    @Nested
    @DisplayName("preview 테스트")
    class PreviewTest {

        private JsonNode detail(long reportId) {
            AdminBrowser admin = reportAdmin();
            return admin.json(admin.get(ADMIN + "/" + reportId));
        }

        @Test
        @DisplayName("처리 중인 신고의 상세는 미리보기를 바로 보이게 하고, 본문은 글자로, 링크는 안전한 주소만 준다")
        void preview_openReport_isShownWithSafeLinks() {
            // Given
            long id = posts.create();
            admins.newBrowser()
                    .remoteAddress("203.0.113.42")
                    .postJson(REPORT, reportBody(id, "SPAM"));
            long reportId = lastReportId();
            AdminBrowser admin = reportAdmin();

            // When
            MockHttpServletResponse response = admin.get(ADMIN + "/" + reportId + "/preview");
            JsonNode preview = admin.json(response);

            // Then
            assertThat(List.of(detail(reportId).path("targetPreview")
                    .asString(), String.valueOf(response.getStatus()),
                    preview.path("body")
                            .asString(),
                    preview.path("links")
                            .path(0)
                            .path("url")
                            .asString(),
                    String.valueOf(preview.path("links")
                            .path(1)
                            .path("url")
                            .isNull()),
                    String.valueOf(auditCount("report.preview-open"))))
                    .containsExactly("SHOWN", "200", "시험 글 " + id + "의 본문", "/media/test.png", "true", "0");
        }

        @Test
        @DisplayName("불법촬영물 등 신고는 미리보기를 접어 두고, 열면 본문 없이 감사 기록을 남긴다")
        void preview_illegalFilming_isFoldedAndAudited() {
            // Given
            reportIllegalFrom("203.0.113.42");
            long reportId = lastReportId();

            // When
            int status = reportAdmin().get(ADMIN + "/" + reportId + "/preview")
                    .getStatus();

            // Then
            String details = superuser().sql(
                    "SELECT detail::text FROM kasl_audit.audit_log WHERE action = 'report.preview-open'")
                    .query(String.class)
                    .single();
            assertThat(List.of(detail(reportId).path("targetPreview")
                    .asString(), String.valueOf(status), String.valueOf(details.contains("ILLEGAL_FILMING")),
                    String.valueOf(details.contains("본문"))))
                    .containsExactly("FOLDED", "200", "true", "false");
        }

        @Test
        @DisplayName("막은 글은 기본 설정에서 접어 둔다")
        void preview_blockedByDefault_isFolded() {
            // Given
            long id = posts.create();
            admins.newBrowser()
                    .remoteAddress("203.0.113.42")
                    .postJson(REPORT, reportBody(id, "SPAM"));
            superuser().sql("UPDATE kasl.report SET status = 'BLOCKED'")
                    .update();

            // When
            JsonNode view = detail(lastReportId());

            // Then
            assertThat(view.path("targetPreview")
                    .asString()).isEqualTo("FOLDED");
        }

        @Test
        @DisplayName("지운 글은 미리보기가 없고 404다. 목록에는 미리보기를 싣지 않는다")
        void preview_removedTarget_isNotFound() {
            // Given
            long id = posts.create();
            admins.newBrowser()
                    .remoteAddress("203.0.113.42")
                    .postJson(REPORT, reportBody(id, "SPAM"));
            long reportId = lastReportId();
            reportAdmin().postJson(ADMIN + "/" + reportId + "/handle",
                    "{\"action\":\"REMOVE\",\"note\":\"시험 처리\",\"version\":0}");

            // When
            int status = reportAdmin().get(ADMIN + "/" + reportId + "/preview")
                    .getStatus();

            // Then
            assertThat(List.of(String.valueOf(detail(reportId).path("targetPreview")
                    .isNull()), String.valueOf(status), String.valueOf(
                            reportAdmin().json(reportAdmin().get(ADMIN))
                                    .path("items")
                                    .path(0)
                                    .path("targetPreview")
                                    .isNull())))
                    .containsExactly("true", "404", "true");
        }

        @Test
        @DisplayName("신고 조회 권한이 없으면 미리보기를 받지 못한다")
        void preview_withoutPermission_isForbidden() {
            // Given
            long id = posts.create();
            admins.newBrowser()
                    .remoteAddress("203.0.113.42")
                    .postJson(REPORT, reportBody(id, "SPAM"));
            long reportId = lastReportId();

            // When
            int status = admins.loginWith()
                    .get(ADMIN + "/" + reportId + "/preview")
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(403);
        }
    }

    private static int auditCount(String action) {
        return superuser().sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(Integer.class)
                .single();
    }

    /** 테스트용 신고 대상을 등록한다. */
    @Configuration(proxyBeanMethods = false)
    static class Targets {

        @Bean
        GuestPosts guestPosts() {
            return new GuestPosts();
        }

        @Bean
        MembersOnlyPosts membersOnlyPosts() {
            return new MembersOnlyPosts();
        }

        @Bean
        ScopedPosts scopedPosts() {
            return new ScopedPosts();
        }
    }

    /**
     * 테스트용 신고 대상의 바탕: 비회원이 쓴 글(메모리). 게시자는 회원이 아니고 통지 주소를 남겼다.
     */
    abstract static class MemoryPosts implements ReportTarget {

        /** 테스트 대상은 따로 밝히지 않으면 공개 글이다. */
        @Override
        public ContentVisibility visibility() {
            return ContentVisibility.publicContent();
        }

        @Override
        public ReportEditPolicy editPolicy() {
            return ReportEditPolicy.notEditable("메모리에 둔 테스트용 글은 고치는 경로가 없다");
        }

        private final Map<Long, Boolean> blocked = new ConcurrentHashMap<>();

        private final Set<Long> removed = ConcurrentHashMap.newKeySet();

        private final Map<Long, Integer> finished = new ConcurrentHashMap<>();

        private final Set<Long> held = ConcurrentHashMap.newKeySet();

        private final Map<Long, Integer> purgeFinished = new ConcurrentHashMap<>();

        private final Map<Long, String> paths = new ConcurrentHashMap<>();

        private final Map<Long, Long> authors = new ConcurrentHashMap<>();

        private final Map<Long, String> emails = new ConcurrentHashMap<>();

        private final Map<Long, String> noticeLocales = new ConcurrentHashMap<>();

        private final Map<Long, Locale> languages = new ConcurrentHashMap<>();

        private long next = 1;

        /** 막은 직후(신고 접수·처리의 트랜잭션 안)에 할 일. 두 트랜잭션을 엇갈리게 하는 테스트가 여기서 멈춘다. */
        private volatile Runnable afterBlock = () -> {
        };

        /** 푼 직후(신고 처리의 트랜잭션 안)에 할 일. */
        private volatile Runnable afterUnblock = () -> {
        };

        void afterBlock(Runnable action) {
            afterBlock = action;
        }

        void afterUnblock(Runnable action) {
            afterUnblock = action;
        }

        synchronized long create() {
            long id = next++;
            blocked.put(id, false);
            return id;
        }

        /** 회원이 쓴 글로 만든다. 정하지 않은 글은 비회원의 글이다. */
        void writtenBy(long id, long memberId) {
            authors.put(id, memberId);
        }

        /** 글쓴이의 통지 이메일. 빈 글이면 연락처가 없다. 정하지 않은 글은 {@link #AUTHOR_EMAIL}이다. */
        void noticeTo(long id, String email) {
            emails.put(id, email);
        }

        /** 글쓴이가 메일을 받을 언어. 정하지 않은 글은 한국어다. */
        void noticeIn(long id, String locale) {
            noticeLocales.put(id, locale);
        }

        /** 한 언어로만 있는 글로 만든다. 정하지 않은 글은 언어가 없어 어느 언어의 화면에서나 열린다. */
        void writtenIn(long id, Locale language) {
            languages.put(id, language);
        }

        @Override
        public Locale pageLocale(long targetId, Locale reader) {
            return languages.getOrDefault(targetId, reader);
        }

        /** 공개 화면의 주소를 준다. 주지 않은 글은 주소가 없다. */
        void publishAt(long id, String path) {
            paths.put(id, path);
        }

        @Override
        public @Nullable String publicPath(long targetId) {
            return paths.get(targetId);
        }

        void reset() {
            afterBlock = () -> {
            };
            afterUnblock = () -> {
            };
            paths.clear();
            authors.clear();
            emails.clear();
            noticeLocales.clear();
            languages.clear();
            blocked.clear();
            removed.clear();
            finished.clear();
            held.clear();
            purgeFinished.clear();
        }

        /** 코어가 남겨 둔 글의 영구 삭제를 마무리하라고 부른 횟수. */
        int purgeFinished(long id) {
            return purgeFinished.getOrDefault(id, 0);
        }

        void finishPurge(long id) {
            purgeFinished.merge(id, 1, Integer::sum);
        }

        /** 잠가 둔 삭제를 마무리하라고 불린 횟수. */
        int finished(long id) {
            return finished.getOrDefault(id, 0);
        }

        @Override
        public void finishDeletion(long targetId) {
            finished.merge(targetId, 1, Integer::sum);
            held.remove(targetId);
        }

        /** 기능이 내용을 잠가 둔 글로 만든다(신고 처리가 끝날 때의 마무리를 놓친 상황을 꾸미는 데 쓴다). */
        void hold(long id) {
            held.add(id);
        }

        @Override
        public List<Long> heldDeletionIds() {
            return List.copyOf(held);
        }

        @Override
        public HeldContent heldContent(long targetId) {
            return new HeldContent("손님", null, "잠가 둔 시험 글", List.of());
        }

        boolean blocked(long id) {
            return Boolean.TRUE.equals(blocked.get(id));
        }

        boolean removed(long id) {
            return removed.contains(id);
        }

        @Override
        public boolean visibleToOthers(long targetId) {
            return exists(targetId) && !blocked(targetId);
        }

        @Override
        public boolean exists(long targetId) {
            return blocked.containsKey(targetId) && !removed.contains(targetId);
        }

        /** 관리자가 대신 등록하는 요청의 대상 찾기: 글의 이름은 "시험 글 〈번호〉"이고, 그 이름이나 번호로 찾는다. */
        @Override
        public RetentionHoldTargetSearch targetSearch() {
            return new RetentionHoldTargetSearch() {

                @Override
                public PageResponse<RetentionHoldCandidate> search(String query, PageRequestParams page) {
                    List<RetentionHoldCandidate> all = blocked.keySet()
                            .stream()
                            .filter(id -> !removed.contains(id))
                            .filter(id -> ("시험 글 " + id).contains(query) || RetentionHoldTargetSearch.idOf(
                                    query) == id)
                            .sorted(Comparator.reverseOrder())
                            .map(id -> candidate(id))
                            .toList();
                    return PageResponse.of(all.stream()
                            .skip(page.offset())
                            .limit(page.size())
                            .toList(), page, all.size());
                }

                @Override
                public Optional<RetentionHoldCandidate> find(long id) {
                    return exists(id) ? Optional.of(candidate(id)) : Optional.empty();
                }
            };
        }

        private RetentionHoldCandidate candidate(long id) {
            return new RetentionHoldCandidate(id, "시험 글 " + id, "손님", null, "kasl.report.export.status."
                    + (blocked(id) ? "BLOCKED" : "OPEN"), null);
        }

        @Override
        public @Nullable Long authorMemberId(long targetId) {
            return authors.get(targetId);
        }

        @Override
        public @Nullable NoticeContact authorNoticeContact(long targetId) {
            String email = emails.getOrDefault(targetId, AUTHOR_EMAIL);
            return email.isEmpty() ? null : new NoticeContact(email, noticeLocales.getOrDefault(targetId, "ko"));
        }

        @Override
        public void block(long targetId) {
            blocked.put(targetId, true);
            afterBlock.run();
        }

        @Override
        public void unblock(long targetId) {
            blocked.put(targetId, false);
            afterUnblock.run();
        }

        @Override
        public void remove(long targetId) {
            removed.add(targetId);
        }
    }

    /**
     * 테스트용 신고 대상: 비회원이 쓴 공개 글. 휴지통 없이 직접 지우는 기능처럼 코어가 남겨 둔 글의 마무리도 맡는다({@link HeldPurgeHandler}).
     */
    static final class GuestPosts extends MemoryPosts implements HeldPurgeHandler {

        static final String TYPE = "guest-post";

        @Override
        public String type() {
            return TYPE;
        }

        @Override
        public boolean handles(String type) {
            return TYPE.equals(type);
        }

        @Override
        public String title(long targetId) {
            return "시험 글 " + targetId + "의 제목";
        }

        /** 신고 상세의 미리보기: 본문과 이미지 하나, 사이트 밖으로 나가지 못할 주소의 첨부 하나. */
        @Override
        public @Nullable Preview preview(long targetId) {
            if (!exists(targetId)) {
                return null;
            }
            return new Preview("시험 글 " + targetId + "의 본문", List.of(new PreviewLink("사진 설명",
                    PreviewLinkKind.IMAGE, "/media/test.png"),
                    new PreviewLink("문서.pdf", PreviewLinkKind.ATTACHMENT,
                            "javascript:alert(1)")));
        }

        @Override
        public boolean finishPurge(Owner owner) {
            finishPurge(owner.id());
            return true;
        }

        @Override
        public HeldPurgeContent heldContent(Owner owner) {
            return new HeldPurgeContent("남겨 둔 시험 글의 제목", "남겨 둔 시험 글의 본문");
        }
    }

    /** 테스트용 신고 대상: 회원만 보는 글(메모리). */
    static final class MembersOnlyPosts extends MemoryPosts {

        static final String TYPE = "members-only-post";

        @Override
        public String type() {
            return TYPE;
        }

        @Override
        public ContentVisibility visibility() {
            // 메모리에 둔 테스트용 글이다. 테이블 이름은 형식만 맞춘다(이 테스트 앱은 테이블 검사를 끈다)
            return ContentVisibility.membersOnly((id, memberId) -> true, "site.members_only_post");
        }
    }

    /** 테스트용 신고 대상: 공개 글과 회원만 보는 글이 섞인 종류(회원만 보는 글에 달린 댓글처럼). 글마다 신고할 수 있는 사람이 다르다. */
    static final class ScopedPosts extends MemoryPosts {

        static final String TYPE = "scoped-post";

        private final Set<Long> restricted = ConcurrentHashMap.newKeySet();

        @Override
        public String type() {
            return TYPE;
        }

        long createRestricted() {
            long id = create();
            restricted.add(id);
            return id;
        }

        @Override
        void reset() {
            super.reset();
            restricted.clear();
        }

        @Override
        public boolean reportableBy(long targetId, @Nullable Long reporterMemberId) {
            return exists(targetId) && (reporterMemberId != null || !restricted.contains(targetId));
        }
    }
}
