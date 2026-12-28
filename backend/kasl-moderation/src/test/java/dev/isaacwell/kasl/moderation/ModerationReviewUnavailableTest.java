package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.GuestPosts;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 부가통신사업자가 아닌 사이트(질문 4가 "아니요")의 불법촬영물등 신고. 방송미디어통신심의위원회에 심의를 요청하지 않고 관리자가 직접 판단한다. 신고서의 정보를 위원회에 보내지 않으므로 신고서의 안내와
 * 처리방침의 사실도 다르다. 부가통신사업자인 사이트는 {@code ModerationIllegalMarkTest}가 본다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class, ModerationGuestReportTest.Targets.class})
class ModerationReviewUnavailableTest {

    private static final String ADMIN = "/api/admin/reports";

    private static final String KINDS = "\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]";

    /** 정식 신고서에 넣는 지어낸 이름과 번호(실제 사람의 것이 아니다). */
    private static final String FORMAL_NAME = "시험신고인하허호";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private GuestPosts posts;

    @Autowired
    private List<PolicyFactProvider> factProviders;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        posts.reset();
        clock.reset();
        LogLeakMarkers.register(FORMAL_NAME, "01000007615");
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private JsonNode report(long postId) {
        AdminBrowser visitor = admins.newBrowser()
                .remoteAddress("203.0.113.91");
        MockHttpServletResponse response = visitor.postJson(ReportLookup.PUBLIC_PATH, "{\"targetType\":\""
                + GuestPosts.TYPE + "\",\"targetId\":" + postId + ",\"reason\":\"ILLEGAL_FILMING\"," + KINDS + "}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        return visitor.json(response);
    }

    private static long lastReportId() {
        return superuser().sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    private MockHttpServletResponse handle(AdminBrowser admin, long reportId, String fields) {
        long version = admin.json(admin.get(ADMIN + "/" + reportId))
                .get("version")
                .asLong();
        return admin.postJson(ADMIN + "/" + reportId + "/handle", "{" + fields + ",\"note\":\"직접 확인함\",\"version\":"
                + version + "}");
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE");
    }

    /** 부가통신사업자였을 때 이미 심의를 요청한 신고로 만든다. */
    private static void requestedBefore(long reportId) {
        superuser().sql("""
                UPDATE kasl.report SET review_requested_on = created_at::date, handled_at = created_at,
                       handled_by_name = '시험관리자', handle_note = '심의를 요청함' WHERE id = :id
                """)
                .param("id", reportId)
                .update();
    }

    @Nested
    @DisplayName("handle 테스트")
    class HandleTest {

        @Test
        @DisplayName("심의 요청은 409와 까닭으로 거부하고 글은 가린 채 둔다")
        void handle_reviewRequest_isRejectedAndKeepsBlocked() throws Exception {
            // Given
            long post = posts.create();
            report(post);
            long reportId = lastReportId();

            // When
            MockHttpServletResponse response = handle(reportAdmin(), reportId, "\"action\":\"REVIEW_REQUEST\"");

            // Then
            assertThat(response.getStatus() + " " + posts.blocked(post)).isEqualTo("409 true");
            assertThat(response.getContentAsString(StandardCharsets.UTF_8)).contains("부가통신사업자가 아니어서 심의를 요청하지 않습니다");
        }

        @Test
        @DisplayName("관리자가 직접 확인해 바로 삭제하거나 다시 공개한다")
        void handle_removeOrRestore_decidesDirectly() {
            // Given
            long removed = posts.create();
            report(removed);
            long removedReport = lastReportId();
            long restored = posts.create();
            report(restored);
            long restoredReport = lastReportId();
            AdminBrowser admin = reportAdmin();

            // When
            int remove = handle(admin, removedReport, "\"action\":\"REMOVE\"").getStatus();
            int restore = handle(admin, restoredReport, "\"action\":\"RESTORE\",\"confirmedNotIllegal\":true")
                    .getStatus();

            // Then
            assertThat(remove + " " + posts.removed(removed) + " " + restore + " " + posts.blocked(restored))
                    .isEqualTo("200 true 200 false");
        }

        @Test
        @DisplayName("설정이 바뀌기 전에 요청한 심의는 결과를 적고 마칠 수 있다")
        void handle_resultOfEarlierRequest_isAccepted() {
            // Given
            long post = posts.create();
            report(post);
            long reportId = lastReportId();
            requestedBefore(reportId);
            AdminBrowser admin = reportAdmin();

            // When
            int early = handle(admin, reportId, "\"action\":\"RESTORE\",\"confirmedNotIllegal\":true").getStatus();
            int result = handle(admin, reportId, "\"action\":\"REVIEW_RESULT\",\"reviewResult\":\"NOT_APPLICABLE\"")
                    .getStatus();
            int restored = handle(admin, reportId, "\"action\":\"RESTORE\",\"confirmedNotIllegal\":true").getStatus();

            // Then
            assertThat(early + " " + result + " " + restored + " " + posts.blocked(post)).isEqualTo(
                    "409 200 200 false");
        }
    }

    @Nested
    @DisplayName("판단할 때까지 가리기 테스트")
    class BlockTest {

        private record Skipped(long post, long reportId, String formalToken) {
        }

        /** 비회원 한 사람의 자동 차단 상한(하루 3건)을 넘겨 가리지 않은 신고를 만든다. */
        private Skipped createSkipped() {
            for (int count = 0; count < 3; count++) {
                report(posts.create());
            }
            long post = posts.create();
            String token = report(post).get("formalToken")
                    .asString();
            return new Skipped(post, lastReportId(), token);
        }

        private List<String> alertKinds() {
            AdminBrowser admin = admins.loginAsSuperAdmin();
            List<String> kinds = new ArrayList<>();
            for (JsonNode alert : admin.json(admin.get("/api/admin/dashboard/review-alerts"))) {
                kinds.add(alert.get("kind")
                        .asString());
            }
            return kinds;
        }

        @Test
        @DisplayName("상한을 넘어 가리지 않은 신고의 글을 가리고, 처리 기록과 감사 로그에 남기며, 처리 중으로 둔다")
        void handle_blockOnSkipped_hidesAndRecords() {
            // Given
            Skipped skipped = createSkipped();
            boolean before = posts.blocked(skipped.post());
            AdminBrowser admin = reportAdmin();

            // When
            MockHttpServletResponse response = handle(admin, skipped.reportId(), "\"action\":\"BLOCK\"");

            // Then
            JsonNode view = admin.json(response);
            String audit = superuser().sql("""
                    SELECT (detail ->> 'action') || '/' || (detail ->> 'result') || '/' || (detail ->> 'note')
                      FROM kasl_audit.audit_log WHERE action = 'report.handle' ORDER BY id DESC LIMIT 1
                    """)
                    .query(String.class)
                    .single();
            assertThat(before + " " + posts.blocked(skipped.post()) + " " + view.get("status")
                    .asString() + " "
                    + view.get("measureUntil")
                            .isNull()
                    + " " + view.get("history")
                            .get(0)
                            .get("action")
                            .asString()
                    + " " + audit).isEqualTo(
                            "false true BLOCKED true BLOCK BLOCK/BLOCKED/직접 확인함");
        }

        @Test
        @DisplayName("가려 둔 신고는 막지 않았다는 알림에서 빠지고 판단을 기다리는 알림에 남으며, 하루가 지나면 늦어지는 신고로도 센다")
        void handle_blockOnSkipped_keepsWaitingAlerts() {
            // Given
            Skipped skipped = createSkipped();
            superuser().sql("DELETE FROM kasl.report WHERE id <> :id")
                    .param("id", skipped.reportId())
                    .update();
            boolean skippedBefore = alertKinds().contains("report-auto-block-skipped");
            handle(reportAdmin(), skipped.reportId(), "\"action\":\"BLOCK\"");
            List<String> after = alertKinds();

            // When
            clock.advance(Duration.ofHours(25));

            // Then
            assertThat(skippedBefore).isTrue();
            assertThat(after).contains("report-urgent")
                    .doesNotContain("report-auto-block-skipped", "report-overdue");
            assertThat(alertKinds()).contains("report-urgent", "report-overdue");
        }

        @Test
        @DisplayName("가려 둔 뒤 확인해 삭제하거나 다시 공개한다")
        void handle_afterBlock_removesOrRestores() {
            // Given
            Skipped restored = createSkipped();
            clock.advance(Duration.ofMinutes(11));
            Skipped removed = new Skipped(posts.create(), 0, "");
            report(removed.post());
            long removedReport = lastReportId();
            AdminBrowser admin = reportAdmin();
            handle(admin, restored.reportId(), "\"action\":\"BLOCK\"");
            handle(admin, removedReport, "\"action\":\"BLOCK\"");

            // When
            int unconfirmed = handle(admin, restored.reportId(), "\"action\":\"RESTORE\"").getStatus();
            int restore = handle(admin, restored.reportId(), "\"action\":\"RESTORE\",\"confirmedNotIllegal\":true")
                    .getStatus();
            int remove = handle(admin, removedReport, "\"action\":\"REMOVE\"").getStatus();

            // Then
            assertThat(unconfirmed + " " + restore + " " + posts.blocked(restored.post()) + " " + remove + " " + posts
                    .removed(removed.post())).isEqualTo("400 200 false 200 true");
        }

        @Test
        @DisplayName("가려 둔 뒤에도 신고인이 쓰고 있던 정식 신고서를 받는다")
        void handle_blockOnSkipped_keepsFormalToken() {
            // Given
            Skipped skipped = createSkipped();
            handle(reportAdmin(), skipped.reportId(), "\"action\":\"BLOCK\"");

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson("/api/public/reports/formal", "{\"token\":\"" + skipped.formalToken() + "\",\"name\":\""
                            + FORMAL_NAME
                            + "\",\"phone\":\"010-0000-7615\",\"email\":\"reporter-0304@example.com\",\"consent\":true}");

            // Then
            assertThat(response.getStatus() + " " + posts.blocked(skipped.post())).isEqualTo("201 true");
        }

        @Test
        @DisplayName("이미 가린 글이거나 불법촬영물등 신고가 아니면 409로 거부한다")
        void handle_blockOnBlockedOrOtherReason_isRejected() {
            // Given
            report(posts.create());
            long blocked = lastReportId();
            long spamPost = posts.create();
            admins.newBrowser()
                    .remoteAddress("203.0.113.92")
                    .postJson(ReportLookup.PUBLIC_PATH, "{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":"
                            + spamPost + ",\"reason\":\"SPAM\"}");
            long spam = lastReportId();
            AdminBrowser admin = reportAdmin();

            // When
            int again = handle(admin, blocked, "\"action\":\"BLOCK\"").getStatus();
            int other = handle(admin, spam, "\"action\":\"BLOCK\"").getStatus();

            // Then
            assertThat(again + " " + other + " " + posts.blocked(spamPost)).isEqualTo("409 409 false");
        }
    }

    @Nested
    @DisplayName("submitFormal 테스트")
    class SubmitFormalTest {

        @Test
        @DisplayName("신고 응답은 위원회에 보내지 않는 사이트라고 알리고, 정식 신고서에는 그 문구의 동의 버전을 남긴다")
        void submitFormal_recordsConsentWithoutReview() {
            // Given
            JsonNode receipt = report(posts.create());

            // When
            admins.newBrowser()
                    .postJson("/api/public/reports/formal", "{\"token\":\"" + receipt.get("formalToken")
                            .asString() + "\",\"name\":\"" + FORMAL_NAME
                            + "\",\"phone\":\"010-0000-7615\",\"email\":\"reporter-0304@example.com\",\"consent\":true}");

            // Then
            String version = superuser().sql("SELECT consent_version FROM kasl.report_contact")
                    .query(String.class)
                    .single();
            assertThat(receipt.get("reviewProvision")
                    .asBoolean() + " " + version).isEqualTo("false 1-no-review");
        }
    }

    @Nested
    @DisplayName("reportPolicyFacts 테스트")
    class ReportPolicyFactsTest {

        @Test
        @DisplayName("처리방침의 사실에 위원회 제공을 내지 않는다")
        void reportPolicyFacts_hasNoReviewProvision() {
            // When
            List<String> names = factProviders.stream()
                    .flatMap(provider -> provider.facts()
                            .stream())
                    .map(PolicyFact::key)
                    .toList();

            // Then
            assertThat(names).contains("report.illegal-filming-reporter")
                    .doesNotContain("report.review-provision");
        }
    }
}
