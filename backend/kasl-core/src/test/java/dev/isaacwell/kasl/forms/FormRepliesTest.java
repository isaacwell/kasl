package dev.isaacwell.kasl.forms;

import dev.isaacwell.kasl.forms.internal.FormSubmissionService;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestForms;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 1:1 문의(답변하는 공개 폼): 관리자의 답변 등록·수정과 감사 기록, 답변 알림 메일(본문 없음), 비회원의 기한 있는 링크(여러 번 열기, 기한, 바뀐 링크), 링크 다시 받기(문의 존재를 드러내지 않음,
 * 주소마다 한도), 파기. 메일은 실제로 보내지 않는다({@link CapturedMails}).
 */
@KaslIntegrationTest(classes = TestApplication.class)
class FormRepliesTest {

    private static final String QUESTION = "/api/public/forms/" + TestForms.QUESTION;

    private static final String ADMIN_QUESTION = "/api/admin/forms/" + TestForms.QUESTION + "/submissions";

    private static final String ADMIN_INQUIRY = "/api/admin/forms/" + TestForms.INQUIRY + "/submissions";

    private static final String VIEW = "/api/public/form-replies/view";

    private static final String LINKS = "/api/public/form-replies/links";

    private static final String VISITOR = "visitor@example.com";

    private static final String QUESTION_TEXT = "주차할 곳이 있는지 궁금합니다.";

    private static final String REPLY_TEXT = "건물 뒤편에 방문자 주차장이 있습니다.";

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
        // 처리방침을 시행하기 전에는 개인정보를 받는 폼을 받지 않는다
        admins.enforceRequiredDocuments();
    }

    private static String questionBody(String email) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("name", "김가상");
        values.put("email", email);
        values.put("message", QUESTION_TEXT);
        values.put("topic", "press");
        values.put("callback", true);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("values", values);
        body.put("consent",
                Map.of("fourteenOrOlder", true, "collection", true, "transfer", true, "policyVersion", "1"));
        return JSON.writeValueAsString(body);
    }

    private long ask(String email) {
        MockHttpServletResponse response = admins.newBrowser()
                .postJson(QUESTION + "/submissions", questionBody(email));
        assertThat(response.getStatus()).as("제출 응답")
                .isEqualTo(201);
        return TestArticles.db()
                .sql("SELECT max(id) FROM kasl.form_submission")
                .query(Long.class)
                .single();
    }

    private static long version(long id) {
        return TestArticles.db()
                .sql("SELECT version FROM kasl.form_submission WHERE id = :id")
                .param("id", id)
                .query(Long.class)
                .single();
    }

    private static String replyBody(String body, long version, boolean notifyAgain) {
        return JSON.writeValueAsString(Map.of("body", body, "version", version, "notifyAgain", notifyAgain));
    }

    private static MockHttpServletResponse reply(AdminBrowser admin, long id, String body, boolean notifyAgain) {
        return admin.perform(MockMvcRequestBuilders.put(ADMIN_QUESTION + "/" + id + "/reply")
                .contentType("application/json")
                .content(replyBody(body, version(id), notifyAgain)));
    }

    private static MockHttpServletResponse view(AdminBrowser visitor, String token) {
        return visitor.postJson(VIEW, JSON.writeValueAsString(Map.of("token", token)));
    }

    private static MockHttpServletResponse resend(AdminBrowser visitor, String email) {
        return visitor.postJson(LINKS, JSON.writeValueAsString(Map.of("email", email)));
    }

    private static long count(String sql) {
        return TestArticles.db()
                .sql(sql)
                .query(Long.class)
                .single();
    }

    /** 문의하고 답변까지 받은 뒤, 메일의 링크 토큰을 돌려준다. */
    private String askAndAnswer(String email) {
        long id = ask(email);
        AdminBrowser admin = admins.loginWith("form-test-question:VIEW", "form-test-question:UPDATE");
        assertThat(reply(admin, id, REPLY_TEXT, false).getStatus()).as("답변 응답")
                .isEqualTo(200);
        return mails.tokenOf(mails.lastTo(email));
    }

    @Nested
    @DisplayName("reply 테스트")
    class ReplyTest {

        @Test
        @DisplayName("처음 답변하면 상태가 답변 완료가 되고 답변자와 본문이 상세에 실린다")
        void reply_first_setsAnsweredWithReplier() {
            // Given
            long id = ask(VISITOR);
            AdminBrowser admin = admins.loginWith("form-test-question:VIEW", "form-test-question:UPDATE");

            // When
            JsonNode detail = admin.json(reply(admin, id, "  " + REPLY_TEXT + "  ", false));

            // Then
            assertThat(List.of(detail.get("status")
                    .asString(),
                    detail.get("reply")
                            .get("body")
                            .asString(),
                    String.valueOf(detail.get("reply")
                            .get("repliedBy")
                            .asLong() == admin.admin()
                                    .id()),
                    String.valueOf(detail.get("reply")
                            .get("updatedAt")
                            .isNull()),
                    detail.get("replyable")
                            .asString(),
                    detail.get("memberSubmitted")
                            .asString()))
                    .containsExactly("ANSWERED", REPLY_TEXT, "true", "true", "true", "false");
        }

        @Test
        @DisplayName("처음 답변하면 문의자에게 링크 메일이 가고, 메일에는 질문과 답변의 본문이 없다")
        void reply_first_sendsLinkWithoutBodies() {
            // Given
            long id = ask(VISITOR);
            AdminBrowser admin = admins.loginWith("form-test-question:VIEW", "form-test-question:UPDATE");

            // When
            reply(admin, id, REPLY_TEXT, false);

            // Then
            MailMessage mail = mails.lastTo(VISITOR);
            assertThat(mail.text()).contains("/form-reply#")
                    .doesNotContain(REPLY_TEXT, QUESTION_TEXT, "김가상");
            assertThat(mail.html()).doesNotContain(REPLY_TEXT, QUESTION_TEXT);
        }

        @Test
        @DisplayName("답변 등록과 수정은 감사 로그에 답변자·처음 여부·알림 여부로 남고 본문은 남지 않는다")
        void reply_recordsAuditWithoutBody() {
            // Given
            long id = ask(VISITOR);
            AdminBrowser admin = admins.loginWith("form-test-question:VIEW", "form-test-question:UPDATE");
            reply(admin, id, REPLY_TEXT, false);

            // When
            reply(admin, id, "고친 답변입니다.", false);

            // Then
            List<String> rows = TestArticles.db()
                    .sql("""
                            SELECT actor_id || ' ' || subject_ref || ' ' || (detail ->> 'first') || ' '
                                   || (detail ->> 'notified') || ' ' || detail::text
                              FROM kasl_audit.audit_log WHERE action = 'form.submission.reply' ORDER BY id
                            """)
                    .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                    .list();
            String prefix = admin.admin()
                    .id() + " form-submission:" + id + " ";
            assertThat(rows).hasSize(2);
            assertThat(rows.get(0)).startsWith(prefix + "true true");
            assertThat(rows.get(1)).startsWith(prefix + "false false");
            assertThat(String.join("\n", rows)).doesNotContain(REPLY_TEXT, "고친 답변");
        }

        @Test
        @DisplayName("답변을 고치면 고친 사람과 시각이 남고, 다시 알리기를 고르지 않으면 메일을 보내지 않는다")
        void reply_editWithoutNotify_keepsSilent() {
            // Given
            long id = ask(VISITOR);
            AdminBrowser admin = admins.loginWith("form-test-question:VIEW", "form-test-question:UPDATE");
            reply(admin, id, REPLY_TEXT, false);
            int sent = mails.to(VISITOR)
                    .size();
            clock.advance(Duration.ofMinutes(5));

            // When
            JsonNode detail = admin.json(reply(admin, id, "고친 답변입니다.", false));

            // Then
            assertThat(List.of(detail.get("reply")
                    .get("body")
                    .asString(),
                    String.valueOf(detail.get("reply")
                            .get("updatedAt")
                            .isNull()),
                    String.valueOf(mails.to(VISITOR)
                            .size() - sent)))
                    .containsExactly("고친 답변입니다.", "false", "0");
        }

        @Test
        @DisplayName("고칠 때 다시 알리기를 고르면 새 링크를 보내고 앞의 링크는 쓸 수 없다")
        void reply_editWithNotify_sendsNewLink() {
            // Given
            String oldToken = askAndAnswer(VISITOR);
            long id = TestArticles.db()
                    .sql("SELECT max(id) FROM kasl.form_submission")
                    .query(Long.class)
                    .single();
            AdminBrowser admin = admins.loginWith("form-test-question:VIEW", "form-test-question:UPDATE");

            // When
            reply(admin, id, "고친 답변입니다.", true);

            // Then
            String newToken = mails.tokenOf(mails.lastTo(VISITOR));
            AdminBrowser visitor = admins.newBrowser();
            assertThat(List.of(view(visitor, oldToken).getStatus(), view(visitor, newToken).getStatus()))
                    .containsExactly(404, 200);
        }

        @Test
        @DisplayName("조회 권한만 있으면 답변할 수 없다(403)")
        void reply_viewOnly_isForbidden() {
            // Given
            long id = ask(VISITOR);
            AdminBrowser admin = admins.loginWith("form-test-question:VIEW");

            // When
            MockHttpServletResponse response = reply(admin, id, REPLY_TEXT, false);

            // Then
            assertThat(response.getStatus() + " " + count("SELECT count(*) FROM kasl.form_submission "
                    + "WHERE reply_body IS NOT NULL")).isEqualTo("403 0");
        }

        @Test
        @DisplayName("답변하지 않는 폼의 제출에는 답변할 수 없다(404)")
        void reply_notReplyableForm_isNotFound() {
            // Given
            AdminBrowser visitor = admins.newBrowser();
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("values", Map.of("name", "김가상", "email", VISITOR, "message", "견학 문의"));
            body.put("consent",
                    Map.of("fourteenOrOlder", true, "collection", true, "transfer", true, "policyVersion", "1"));
            visitor.postJson("/api/public/forms/" + TestForms.INQUIRY + "/submissions",
                    JSON.writeValueAsString(body));
            long id = count("SELECT max(id) FROM kasl.form_submission");
            AdminBrowser admin = admins.loginWith("form-test-inquiry:VIEW", "form-test-inquiry:UPDATE");

            // When
            MockHttpServletResponse response = admin.perform(MockMvcRequestBuilders.put(ADMIN_INQUIRY + "/" + id
                    + "/reply")
                    .contentType("application/json")
                    .content(replyBody(REPLY_TEXT, version(id), false)));

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("빈 답변은 400이다")
        void reply_blank_isInvalid() {
            // Given
            long id = ask(VISITOR);
            AdminBrowser admin = admins.loginWith("form-test-question:VIEW", "form-test-question:UPDATE");

            // When
            MockHttpServletResponse response = reply(admin, id, "   ", false);

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("화면이 읽은 뒤에 다른 사람이 먼저 답변했으면 409다")
        void reply_staleVersion_isConflict() {
            // Given
            long id = ask(VISITOR);
            long seen = version(id);
            AdminBrowser admin = admins.loginWith("form-test-question:VIEW", "form-test-question:UPDATE");
            reply(admin, id, REPLY_TEXT, false);

            // When
            MockHttpServletResponse response = admin.perform(MockMvcRequestBuilders.put(ADMIN_QUESTION + "/" + id
                    + "/reply")
                    .contentType("application/json")
                    .content(replyBody("늦게 쓴 답변", seen, false)));

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("답변 없이 상태를 답변 완료로 바꿀 수 없다(400)")
        void changeStatus_answeredWithoutReply_isInvalid() {
            // Given
            long id = ask(VISITOR);
            AdminBrowser admin = admins.loginWith("form-test-question:VIEW", "form-test-question:UPDATE");

            // When
            MockHttpServletResponse response = admin.postJson(ADMIN_QUESTION + "/" + id + "/status",
                    "{\"status\":\"ANSWERED\",\"version\":" + version(id) + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("링크 메일을 보내지 못하면 토큰을 버린다")
        void reply_mailFails_discardsToken() {
            // Given
            long id = ask(VISITOR);
            AdminBrowser admin = admins.loginWith("form-test-question:VIEW", "form-test-question:UPDATE");
            mails.failing(true);

            // When
            reply(admin, id, REPLY_TEXT, false);

            // Then
            assertThat(count("SELECT count(*) FROM kasl.form_reply_token")).isZero();
        }
    }

    @Nested
    @DisplayName("viewByLink 테스트")
    class ViewByLinkTest {

        @Test
        @DisplayName("링크로 연 문의에는 사이트가 알려 준 폼 화면의 경로가 실려 \"다시 문의하기\" 링크를 그릴 수 있다")
        void view_validLink_carriesFormPage() {
            // Given
            String token = askAndAnswer(VISITOR);
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode inquiry = visitor.json(view(visitor, token));

            // Then
            assertThat(inquiry.get("formPage")
                    .asString()).isEqualTo("/question");
        }

        @Test
        @DisplayName("메일의 링크로 질문과 답변, 링크의 기한을 보고, 고르기 칸은 저장한 값 대신 선택지 이름으로 본다")
        void view_validLink_showsQuestionAndReply() {
            // Given
            String token = askAndAnswer(VISITOR);
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode inquiry = visitor.json(view(visitor, token));

            // Then
            assertThat(List.of(inquiry.get("answered")
                    .asString(),
                    inquiry.get("reply")
                            .asString(),
                    inquiry.get("values")
                            .toString(),
                    inquiry.get("linkExpiresAt")
                            .asString()))
                    .containsExactly("true", REPLY_TEXT,
                            "[{\"label\":\"이름\",\"value\":\"김가상\"},"
                                    + "{\"label\":\"이메일\",\"value\":\"" + VISITOR + "\"},"
                                    + "{\"label\":\"내용\",\"value\":\"" + QUESTION_TEXT + "\"},"
                                    + "{\"label\":\"분류\",\"value\":\"언론\"},"
                                    + "{\"label\":\"전화 받기\",\"value\":\"예\"}]",
                            "2026-01-08T00:00:00Z");
        }

        @Test
        @DisplayName("기한 안에는 같은 링크를 여러 번 열 수 있다")
        void view_twice_isAllowed() {
            // Given
            String token = askAndAnswer(VISITOR);
            AdminBrowser visitor = admins.newBrowser();
            view(visitor, token);

            // When
            MockHttpServletResponse again = view(visitor, token);

            // Then
            assertThat(again.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("기한(7일)이 지난 링크는 404다")
        void view_expired_isNotFound() {
            // Given
            String token = askAndAnswer(VISITOR);
            clock.advance(FormReplies.LINK_VALIDITY);

            // When
            MockHttpServletResponse response = view(admins.newBrowser(), token);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("모르는 토큰은 404다")
        void view_unknownToken_isNotFound() {
            // Given
            askAndAnswer(VISITOR);

            // When
            MockHttpServletResponse response = view(admins.newBrowser(), "not-a-real-token");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("DB에는 토큰 원문이 아니라 SHA-256만 남는다")
        void view_tokenStoredAsHashOnly() {
            // Given
            String token = askAndAnswer(VISITOR);

            // When
            long matches = TestArticles.db()
                    .sql("SELECT count(*) FROM kasl.form_reply_token "
                            + "WHERE token_hash = sha256(convert_to(:token, 'UTF8'))")
                    .param("token", token)
                    .query(Long.class)
                    .single();

            // Then
            assertThat(matches + " " + count("SELECT count(*) FROM kasl.form_reply_token")).isEqualTo("1 1");
        }

        @Test
        @DisplayName("CSRF 토큰 없이 링크를 열 수 없다(403)")
        void view_withoutCsrf_isForbidden() {
            // Given
            String token = askAndAnswer(VISITOR);

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .performWithoutCsrf(MockMvcRequestBuilders.post(VIEW)
                            .contentType("application/json")
                            .content(JSON.writeValueAsString(Map.of("token", token))));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("resendLinks 테스트")
    class ResendLinksTest {

        @Test
        @DisplayName("답변 있는 문의를 낸 주소면 새 링크를 보내고 앞의 링크는 쓸 수 없다")
        void resend_knownAddress_sendsNewLink() {
            // Given
            String oldToken = askAndAnswer(VISITOR);
            int sent = mails.to(VISITOR)
                    .size();

            // When
            MockHttpServletResponse response = resend(admins.newBrowser(), "  Visitor@Example.com ");

            // Then
            String newToken = mails.tokenOf(mails.lastTo(VISITOR));
            AdminBrowser visitor = admins.newBrowser();
            assertThat(List.of(response.getStatus(), mails.to(VISITOR)
                    .size() - sent, view(visitor, oldToken).getStatus(), view(visitor, newToken).getStatus()))
                    .containsExactly(204, 1, 404, 200);
        }

        @Test
        @DisplayName("문의가 없는 주소도 같은 204이고 메일은 보내지 않는다(문의 존재를 드러내지 않음)")
        void resend_unknownAddress_sameResponseNoMail() throws Exception {
            // Given
            askAndAnswer(VISITOR);
            mails.clear();

            // When
            MockHttpServletResponse response = resend(admins.newBrowser(), "stranger@example.com");

            // Then
            assertThat(response.getStatus() + " " + mails.all()
                    .size() + " " + response.getContentAsString()).isEqualTo("204 0 ");
        }

        @Test
        @DisplayName("답변이 아직 없는 문의의 링크는 보내지 않는다")
        void resend_unanswered_sendsNothing() {
            // Given
            ask(VISITOR);

            // When
            resend(admins.newBrowser(), VISITOR);

            // Then
            assertThat(mails.to(VISITOR)).isEmpty();
        }

        @Test
        @DisplayName("한 주소로는 한 시간에 세 번까지다: 문의가 없는 주소도 똑같이 센다(429)")
        void resend_overAddressLimit_isTooManyRequests() {
            // Given
            for (int count = 0; count < 3; count++) {
                resend(admins.newBrowser()
                        .remoteAddress("203.0.113." + (count + 10)), "stranger@example.com");
            }

            // When
            MockHttpServletResponse response = resend(admins.newBrowser()
                    .remoteAddress("203.0.113.20"), "Stranger@example.com");

            // Then
            assertThat(response.getStatus()).isEqualTo(429);
        }

        @Test
        @DisplayName("한 주소로는 하루에 다섯 번까지다: 시간당 한도 안에서 나눠 보내도 여섯 번째는 429다")
        void resend_overAddressDailyLimit_isTooManyRequests() {
            // Given
            List<Integer> statuses = new ArrayList<>();
            for (int count = 0; count < 5; count++) {
                statuses.add(resend(admins.newBrowser()
                        .remoteAddress("203.0.113." + (count + 30)), "stranger@example.com").getStatus());
                clock.advance(Duration.ofMinutes(61));
            }

            // When
            MockHttpServletResponse response = resend(admins.newBrowser()
                    .remoteAddress("203.0.113.40"), "Stranger@example.com");

            // Then
            statuses.add(response.getStatus());
            assertThat(statuses).containsExactly(204, 204, 204, 204, 204, 429);
        }

        @Test
        @DisplayName("하루가 지나면 하루 한도가 다시 열린다")
        void resend_afterDay_isAllowedAgain() {
            // Given
            for (int count = 0; count < 5; count++) {
                resend(admins.newBrowser()
                        .remoteAddress("203.0.113." + (count + 50)), "stranger@example.com");
                clock.advance(Duration.ofMinutes(61));
            }
            clock.advance(Duration.ofHours(24));

            // When
            MockHttpServletResponse response = resend(admins.newBrowser()
                    .remoteAddress("203.0.113.60"), "stranger@example.com");

            // Then
            assertThat(response.getStatus()).isEqualTo(204);
        }

        @Test
        @DisplayName("시간당 한도에 걸린 요청은 하루 한도를 쓰지 않는다")
        void resend_blockedByHourLimit_doesNotSpendDailyLimit() {
            // Given: 한 시간 안에 다섯 번(둘은 429), 그 뒤 한 시간씩 띄워 두 번
            for (int count = 0; count < 5; count++) {
                resend(admins.newBrowser()
                        .remoteAddress("203.0.113." + (count + 70)), "stranger@example.com");
            }
            clock.advance(Duration.ofMinutes(61));
            resend(admins.newBrowser()
                    .remoteAddress("203.0.113.80"), "stranger@example.com");

            // When
            MockHttpServletResponse response = resend(admins.newBrowser()
                    .remoteAddress("203.0.113.81"), "stranger@example.com");

            // Then: 받아들인 것이 3 + 1이라 다섯 번째인 이 요청은 204다
            assertThat(response.getStatus()).isEqualTo(204);
        }

        @Test
        @DisplayName("이메일 주소의 모양이 아니면 400이다")
        void resend_invalidAddress_isInvalid() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = resend(visitor, "not-an-address");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("주석이 붙어 실제 받는 사람이 입력과 달라지는 주소는 400이다")
        void resend_commentedAddress_isInvalid() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = resend(visitor, "(3)visitor@example.org");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }
    }

    @Nested
    @DisplayName("purge 테스트")
    class PurgeTest {

        @Autowired
        private FormSubmissionService submissions;

        @Autowired
        private FormReplies replies;

        @Test
        @DisplayName("보유 기간이 지나면 질문과 답변, 링크 토큰이 함께 파기되고 링크는 404다")
        void purgeExpired_removesQuestionReplyAndToken() {
            // Given
            String token = askAndAnswer(VISITOR);
            clock.advance(Duration.ofDays(200));

            // When
            submissions.purgeExpired();

            // Then
            clock.reset();
            assertThat(List.of(count("SELECT count(*) FROM kasl.form_submission"),
                    count("SELECT count(*) FROM kasl.form_reply_token"), (long) view(admins.newBrowser(), token)
                            .getStatus()))
                    .containsExactly(0L, 0L, 404L);
        }

        @Test
        @DisplayName("관리자가 바로 파기해도 링크 토큰이 함께 지워진다")
        void purge_manual_removesToken() {
            // Given
            askAndAnswer(VISITOR);
            long id = count("SELECT max(id) FROM kasl.form_submission");
            AdminBrowser admin = admins.loginWith("form-test-question:VIEW", "form-test-question:DELETE");

            // When
            admin.deleteJson(ADMIN_QUESTION + "/" + id, "{\"cause\":\"DATA_SUBJECT_REQUEST\"}");

            // Then
            assertThat(count("SELECT count(*) FROM kasl.form_reply_token")).isZero();
        }

        @Test
        @DisplayName("기한이 지난 링크 토큰은 야간 작업이 지운다")
        void purgeExpiredLinks_removesExpiredTokens() {
            // Given
            askAndAnswer(VISITOR);
            clock.advance(FormReplies.LINK_VALIDITY);

            // When
            int purged = replies.purgeExpiredLinks();

            // Then
            assertThat(purged + " " + count("SELECT count(*) FROM kasl.form_reply_token")).isEqualTo("1 0");
        }
    }
}
