package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.MemoryPosts;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** 조치에 대한 게시자의 의견: 메일의 일회용 링크, 제출할 수 있는 조치와 기간, 관리자의 회신, 받는 방법의 설정. 게시자는 비회원이다(회원은 회원 모듈의 테스트가 본다). */
@KaslIntegrationTest(classes = {ModerationTestApplication.class,
        ModerationObjectionTest.Targets.class}, properties = "kasl.report.objection.page-path=/report-objection")
class ModerationObjectionTest extends MeasureTestSupport {

    private static final String AUTHOR = "objecting-author@example.com";

    private static final String BODY = "제가 직접 찍은 풍경 사진입니다";

    private static final String ANSWER = "원본을 확인했습니다";

    private static final String OBJECTIONS = "/api/public/report-objections";

    private static final String SETTINGS = "/api/admin/report-objection-settings";

    private static final Pattern LINK = Pattern.compile("/report-objection#(\\S+)");

    @Autowired
    private ObjectedPosts posts;

    @Autowired
    private ReportLookup lookup;

    private int author = 10;

    @Override
    MemoryPosts posts() {
        return posts;
    }

    private long post() {
        long id = posts.create();
        posts.noticeTo(id, AUTHOR);
        return id;
    }

    private MockHttpServletResponse configure(String channel, @Nullable Integer days) {
        AdminBrowser admin = admins.loginAsSuperAdmin();
        String version = admin.json(admin.get(SETTINGS))
                .get("version")
                .asString();
        return admin.putJson(SETTINGS, "{\"channel\":\"" + channel + "\",\"removalDays\":" + days
                + ",\"reason\":\"운영위원회 결정\",\"version\":\"" + version + "\"}");
    }

    private void useForm() {
        assertThat(configure("FORM", 14).getStatus()).isEqualTo(200);
    }

    /** 가장 최근에 게시자에게 보낸 메일의 일회용 값. */
    private String token() {
        Matcher link = LINK.matcher(sentTo(AUTHOR).getLast()
                .text());
        assertThat(link.find()).as("의견 제출 링크")
                .isTrue();
        return link.group(1);
    }

    private MockHttpServletResponse submit(String token) {
        return admins.newBrowser()
                .remoteAddress("198.51.100." + author++)
                .postJson(OBJECTIONS, "{\"token\":\"" + token + "\",\"body\":\"" + BODY + "\"}");
    }

    private void submitted(String token) {
        assertThat(submit(token).getStatus()).isEqualTo(204);
    }

    private @Nullable ObjectionStatus status(long post) {
        return lookup.authorMeasures(posts.type(), post)
                .getFirst()
                .objection();
    }

    private static long count(String table) {
        return db().sql("SELECT count(*) FROM " + table)
                .query(Long.class)
                .single();
    }

    private String blockedToken(long post) {
        handle(report(post, "ABUSE"), "\"action\":\"TEMPORARY_BLOCK\",\"days\":7");
        return token();
    }

    @Nested
    @DisplayName("문의처로 의견을 받는 동안(기본)")
    class ContactTest {

        @Test
        @DisplayName("메일에 링크 없이 문의처를 안내하고 제출 주소와 화면은 없는 주소다")
        void submit_contactChannel_notFound() {
            // Given
            long post = post();

            // When
            handle(report(post, "ABUSE"), "\"action\":\"TEMPORARY_BLOCK\",\"days\":7");

            // Then
            assertThat(sentTo(AUTHOR).getLast()
                    .text()).contains("사이트에 직접 접속해", "로그인 링크가 없습니다")
                    .doesNotContain("report-objection");
            assertThat(status(post)).isNull();
            assertThat(submit("anything").getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("submitObjection 테스트")
    class SubmitObjectionTest {

        @Test
        @DisplayName("링크로 한 번 제출하면 접수를 알리고, 같은 링크는 다시 사용할 수 없다")
        void submitObjection_token_acceptedOnce() {
            // Given
            useForm();
            long post = post();
            String token = blockedToken(post);
            assertThat(status(post)).isEqualTo(ObjectionStatus.AVAILABLE);

            // When
            submitted(token);

            // Then
            assertThat(status(post)).isEqualTo(ObjectionStatus.RECEIVED);
            assertThat(sentTo(AUTHOR).getLast()
                    .text()).contains("의견을 받았습니다")
                    .doesNotContain(BODY);
            assertThat(submit(token).getStatus()).isEqualTo(400);
            assertThat(count("kasl.report_objection")).isEqualTo(1);
        }

        @Test
        @DisplayName("DB와 감사 기록에 일회용 값을 남기지 않고, 감사 기록에는 의견의 내용도 없다")
        void submitObjection_storesNoToken() {
            // Given
            useForm();
            String token = blockedToken(post());
            String stored = db().sql("SELECT objection_token_hash FROM kasl.report")
                    .query(String.class)
                    .single();

            // When
            submitted(token);

            // Then
            assertThat(stored).hasSize(64)
                    .isNotEqualTo(token);
            String audit = String.join(" ",
                    db().sql("SELECT detail::text FROM kasl_audit.audit_log WHERE detail IS NOT NULL")
                            .query(String.class)
                            .list());
            assertThat(audit).doesNotContain(token, BODY);
        }

        @Test
        @DisplayName("잘못된 값, 사용한 값, 조치가 해제된 값의 응답이 같다")
        void submitObjection_unusableTokens_sameResponse() throws Exception {
            // Given
            useForm();
            String used = blockedToken(post());
            submitted(used);
            long released = post();
            String ended = blockedToken(released);
            handle(lastReport(), "\"action\":\"RESTORE\"");

            // When
            List<MockHttpServletResponse> responses = List.of(submit("wrong"), submit(used), submit(ended));

            // Then
            for (MockHttpServletResponse response : responses) {
                assertThat(response.getStatus()).isEqualTo(400);
                assertThat(response.getContentAsString(StandardCharsets.UTF_8)).contains("\"token\"",
                        "이 링크로는 의견을 제출할 수 없습니다");
            }
        }

        @Test
        @DisplayName("임시조치의 기한이 지났어도 해제하거나 삭제하기 전이면 받는다")
        void submitObjection_measureExpired_accepted() {
            // Given
            useForm();
            String token = blockedToken(post());

            // When
            clock.advance(Duration.ofDays(10));

            // Then
            submitted(token);
        }

        @ParameterizedTest(name = "{0}일 뒤")
        @ValueSource(ints = {14, 15})
        @DisplayName("삭제는 알린 날부터 정한 날수까지 받고, 그 뒤에는 받지 않는다")
        void submitObjection_removed_untilRemovalDays(int days) {
            // Given
            useForm();
            long post = post();
            handle(report(post, "ABUSE"), "\"action\":\"REMOVE\"");
            MailMessage mail = sentTo(AUTHOR).getLast();
            assertThat(mail.text()).contains("2026. 4. 20.", "복구할 수 없습니다");

            // When
            clock.advance(Duration.ofDays(days));

            // Then
            assertThat(submit(token()).getStatus()).isEqualTo(days == 14 ? 204 : 400);
        }

        @Test
        @DisplayName("삭제하면서 회신할 주소도 없어진 글은 링크 대신 문의처를 안내한다")
        void submitObjection_removedWithoutAddress_guidesToContact() {
            // Given
            useForm();
            long post = post();
            posts.forgetOnRemove = true;

            // When
            handle(report(post, "ABUSE"), "\"action\":\"REMOVE\"");

            // Then
            assertThat(sentTo(AUTHOR).getLast()
                    .text()).contains("사이트에 직접 접속해")
                    .doesNotContain("report-objection");
        }

        @ParameterizedTest(name = "게시자에게 알림: {0}")
        @ValueSource(booleans = {true, false})
        @DisplayName("기관의 요청에 따른 조치에는 받지 않는다")
        void submitObjection_legalRequest_notAvailable(boolean notified) {
            // Given
            useForm();
            long post = post();

            // When
            correction(post, notified);

            // Then
            assertThat(status(post)).isNull();
            assertThat(count("kasl.report WHERE objection_token_hash IS NOT NULL")).isZero();
        }

        @Test
        @DisplayName("불법촬영물등으로 숨김 처리한 글은 메일, 의견 상태, 회신 어디에도 사유와 신고가 드러나지 않는다")
        void submitObjection_illegalFilming_neverRevealsReason() {
            // Given
            useForm();
            long post = post();
            long report = report(post, "ILLEGAL_FILMING");
            submitted(token());

            // When
            handle(report, "\"action\":\"REMOVE\",\"objectionAnswer\":\"" + ANSWER + "\"");

            // Then
            List<MailMessage> mails = sentTo(AUTHOR);
            assertThat(mails).hasSizeGreaterThanOrEqualTo(3);
            // 삭제 결과를 알리는 메일은 신고에 따른 삭제라고 적는다(기존 문구). 의견에 관한 메일과 숨김 처리 메일에는 신고도 적지 않는다
            assertThat(mails).allSatisfy(mail -> assertThat(mail.subject() + mail.text()).doesNotContain("불법", "촬영물",
                    "사유"));
            assertThat(mails.stream()
                    .filter(mail -> !mail.text()
                            .contains("신고에 따라 삭제")))
                    .allSatisfy(mail -> assertThat(mail.subject() + mail.text())
                            .doesNotContain("신고"));
        }

        @Test
        @DisplayName("이미 숨김 처리된 글에 신고가 더 들어와도 의견을 다시 받지 않는다")
        void submitObjection_anotherReportOnHiddenPost_staysReceived() {
            // Given
            useForm();
            long post = post();
            report(post, "ILLEGAL_FILMING");
            submitted(token());

            // When
            report(post, "ILLEGAL_FILMING");

            // Then
            assertThat(lookup.authorMeasures(posts.type(), post)).singleElement()
                    .satisfies(measure -> assertThat(measure.objection()).isEqualTo(ObjectionStatus.RECEIVED));
        }
    }

    @Nested
    @DisplayName("회신 테스트")
    class AnswerTest {

        private long objected(long post) {
            submitted(blockedToken(post));
            return lastReport();
        }

        private List<String> alerts() {
            AdminBrowser admin = admins.loginAsSuperAdmin();
            JsonNode alerts = admin.json(admin.get("/api/admin/dashboard/review-alerts"));
            return alerts.valueStream()
                    .map(alert -> alert.get("kind")
                            .asString())
                    .toList();
        }

        @Test
        @DisplayName("회신을 기다리는 의견이 있으면 회신 없이 해제할 수 없고, 회신하면 결과와 함께 보낸다")
        void handle_pendingObjection_requiresAnswer() {
            // Given
            useForm();
            long post = post();
            long report = objected(post);
            assertThat(view(report).get("objection")
                    .get("body")
                    .asString()).isEqualTo(BODY);

            // When
            int withoutAnswer = tryHandle(report, "\"action\":\"RESTORE\"").getStatus();
            handle(report, "\"action\":\"RESTORE\",\"objectionAnswer\":\"" + ANSWER + "\"");

            // Then
            assertThat(withoutAnswer).isEqualTo(400);
            assertThat(sentTo(AUTHOR)).anySatisfy(mail -> assertThat(mail.text()).contains(ANSWER, "숨김 처리를 해제했습니다"));
            assertThat(status(post)).isEqualTo(ObjectionStatus.ANSWERED);
        }

        @Test
        @DisplayName("조치를 유지하면서 회신만 할 수 있고, 다시 회신할 수 없다")
        void answerObjection_keepsMeasure() {
            // Given
            useForm();
            long post = post();
            long report = objected(post);
            assertThat(alerts()).contains("report-objection-open");
            String body = "{\"answer\":\"" + ANSWER + "\",\"version\":";
            String path = REPORTS + "/" + report + "/objection-answer";

            // When
            int first = reportAdmin().postJson(path, body + view(report).get("version")
                    .asLong() + "}")
                    .getStatus();
            int second = reportAdmin().postJson(path, body + view(report).get("version")
                    .asLong() + "}")
                    .getStatus();

            // Then
            assertThat(List.of(first, second)).containsExactly(200, 409);
            assertThat(posts.blocked(post)).isTrue();
            assertThat(sentTo(AUTHOR).getLast()
                    .text()).contains(ANSWER, "숨김 처리를 유지합니다", "추가 의견이 있으면");
            assertThat(alerts()).doesNotContain("report-objection-open");
        }

        @Test
        @DisplayName("보기 권한만 있으면 회신할 수 없다")
        void answerObjection_viewOnly_forbidden() {
            // Given
            useForm();
            long report = objected(post());

            // When
            int status = admins.loginWith("reports:VIEW")
                    .postJson(REPORTS + "/" + report + "/objection-answer", "{\"answer\":\"회신\",\"version\":1}")
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(403);
        }

        @Test
        @DisplayName("임시조치를 연장한 메일은 이미 의견을 제출했으면 링크를 다시 넣지 않는다")
        void handle_extension_doesNotInviteAgain() {
            // Given
            useForm();
            long report = objected(post());

            // When
            handle(report, "\"action\":\"TEMPORARY_BLOCK\",\"days\":14,\"objectionAnswer\":\"" + ANSWER + "\"");

            // Then
            assertThat(sentTo(AUTHOR).getLast()
                    .text()).doesNotContain("report-objection");
        }

        @Test
        @DisplayName("3일 넘게 회신하지 않으면 처리가 늦어지는 신고로 알린다")
        void overdue_unansweredForThreeDays() {
            // Given
            useForm();
            objected(post());
            boolean before = alerts().contains("report-overdue");

            // When
            clock.advance(Duration.ofDays(3)
                    .plusMinutes(1));

            // Then
            assertThat(before).isFalse();
            assertThat(alerts()).contains("report-overdue");
        }

        @Test
        @DisplayName("신고 기록을 지우면 의견도 함께 지운다")
        void purge_deletesObjectionWithReport() {
            // Given
            useForm();
            long report = objected(post());

            // When
            db().sql("DELETE FROM kasl.report WHERE id = :id")
                    .param("id", report)
                    .update();

            // Then
            assertThat(count("kasl.report_objection")).isZero();
        }
    }

    @Nested
    @DisplayName("설정 테스트")
    class SettingsTest {

        @Test
        @DisplayName("의견 제출 화면을 선택하면 날수를 1에서 180 사이로 꼭 정해야 한다")
        void update_formWithoutValidDays_rejects() {
            // Given
            assertThat(configure("CONTACT", null).getStatus()).isEqualTo(200);

            // When
            List<Integer> statuses = List.of(configure("FORM", null).getStatus(), configure("FORM", 0).getStatus(),
                    configure("FORM", 181).getStatus(), configure("FORM", 180).getStatus());

            // Then
            assertThat(statuses).containsExactly(400, 400, 400, 200);
        }

        @Test
        @DisplayName("최고관리자가 아니면 변경할 수 없다")
        void update_notSuperAdmin_forbidden() {
            // When
            int status = reportAdmin().putJson(SETTINGS,
                    "{\"channel\":\"CONTACT\",\"reason\":\"시험\",\"version\":\"0.0\"}")
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(403);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class Targets {

        @Bean
        ObjectedPosts objectedPosts() {
            return new ObjectedPosts();
        }
    }

    /** 의견을 받는 테스트의 글. 삭제하면서 비회원의 주소를 지우는 기능을 흉내 낼 수 있다. */
    static class ObjectedPosts extends MemoryPosts {

        private boolean forgetOnRemove;

        @Override
        public String type() {
            return "objected-post";
        }

        @Override
        void reset() {
            super.reset();
            forgetOnRemove = false;
        }

        @Override
        public void remove(long targetId) {
            super.remove(targetId);
            if (forgetOnRemove) {
                noticeTo(targetId, "");
            }
        }
    }
}
