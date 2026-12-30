package dev.isaacwell.kasl.forms;

import dev.isaacwell.kasl.forms.internal.FormSubmissionService;
import dev.isaacwell.kasl.forms.internal.FormSubmissionRepository;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.test.RetentionHoldRequests;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestForms;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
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
 * 공개 폼: 제출의 검증과 동의, 스팸 방지와 횟수 제한, 알림 메일, 관리자 열람의 감사 기록, 처리 상태, 보유 기간과 파기.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class FormSubmissionsTest {

    private static final String INQUIRY = "/api/public/forms/" + TestForms.INQUIRY;

    private static final String CONSULT = "/api/public/forms/" + TestForms.CONSULT;

    private static final String ADMIN_INQUIRY = "/api/admin/forms/" + TestForms.INQUIRY + "/submissions";

    private static final String ADMIN_CONSULT = "/api/admin/forms/" + TestForms.CONSULT + "/submissions";

    /** 직접 파기의 까닭 종류만 고른 요청. */
    private static final String CAUSE_ONLY = "{\"cause\":\"DATA_SUBJECT_REQUEST\"}";

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private FormSubmissionService submissions;

    @Autowired
    private MutableClock clock;

    @Autowired
    private FormSubmissionRepository repository;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        // 처리방침을 시행하기 전에는 개인정보를 받는 폼을 받지 않는다
        admins.enforceRequiredDocuments();
    }

    private static Map<String, Object> createValues() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("name", "김가상");
        values.put("email", "visitor@example.com");
        values.put("message", "견학 일정을 문의합니다.");
        return values;
    }

    private static String createBody(Map<String, Object> values, boolean collection, boolean transfer) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("values", values);
        body.put("consent",
                Map.of("fourteenOrOlder", true, "collection", collection, "transfer", transfer, "policyVersion", "1"));
        return JSON.writeValueAsString(body);
    }

    private MockHttpServletResponse submit(String body) {
        return admins.newBrowser()
                .postJson(INQUIRY + "/submissions", body);
    }

    private long createSubmission() {
        assertThat(submit(createBody(createValues(), true, true)).getStatus()).as("제출 응답")
                .isEqualTo(201);
        return TestArticles.db()
                .sql("SELECT max(id) FROM kasl.form_submission")
                .query(Long.class)
                .single();
    }

    private long createConsultSubmission() {
        MockHttpServletResponse response = admins.newBrowser()
                .postJson(CONSULT + "/submissions",
                        "{\"values\":{\"name\":\"박가상\",\"request\":\"대관 견적을 받고 싶습니다.\"}}");
        assertThat(response.getStatus()).as("제출 응답")
                .isEqualTo(201);
        return TestArticles.db()
                .sql("SELECT max(id) FROM kasl.form_submission")
                .query(Long.class)
                .single();
    }

    private static long submissionCount() {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl.form_submission")
                .query(Long.class)
                .single();
    }

    private static String column(long id, String expression) {
        return String.valueOf(TestArticles.db()
                .sql("SELECT " + expression + " FROM kasl.form_submission WHERE id = :id")
                .param("id", id)
                .query(String.class)
                .optional()
                .orElse(null));
    }

    private static long auditCount(String action) {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(Long.class)
                .single();
    }

    private static List<String> errorFields(AdminBrowser browser, MockHttpServletResponse response) {
        List<String> fields = new ArrayList<>();
        for (JsonNode error : browser.json(response)
                .path("errors")) {
            fields.add(error.get("field")
                    .asString());
        }
        return fields;
    }

    @Nested
    @DisplayName("describe 테스트")
    class DescribeTest {

        @Test
        @DisplayName("동의를 받는 폼은 동의가 필요하다는 것과 다른 연락 방법, 안내의 처리방침 버전을 알리고, 국외 이전이 없으면 이전을 안내하지 않는다")
        void describe_consentForm_tellsConsentAndAlternative() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode form = visitor.json(visitor.get(INQUIRY));

            // Then
            assertThat(List.of(form.get("collectionConsentRequired")
                    .asString(),
                    form.get("transfer")
                            .toString(),
                    form.get("policyVersion")
                            .asString(),
                    form.get("alternativeContact")
                            .asString(),
                    form.get("retention")
                            .asString(),
                    form.get("policyUrl")
                            .asString()))
                    .containsExactly("true", "null", "1", "전화 02-000-0000으로도 문의할 수 있습니다.", "1년",
                            "/privacy");
        }

        @Test
        @DisplayName("근거가 계약인 폼은 동의를 받지 않고 다른 연락 방법도 주지 않는다")
        void describe_contractForm_needsNoConsent() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode form = visitor.json(visitor.get(CONSULT));

            // Then
            assertThat(List.of(form.get("collectionConsentRequired")
                    .asString(),
                    String.valueOf(form.get("alternativeContact")
                            .isNull())))
                    .containsExactly("false", "true");
        }

        @Test
        @DisplayName("항목은 정의한 순서대로 종류·필수 여부와 함께 나오고 개인정보 항목을 따로 알려 준다")
        void describe_fields_followDefinition() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode form = visitor.json(visitor.get(INQUIRY));
            List<String> fields = new ArrayList<>();
            for (JsonNode field : form.get("fields")) {
                fields.add(field.get("name")
                        .asString() + ":"
                        + field.get("type")
                                .asString()
                        + ":" + field.get("required")
                                .asString());
            }

            // Then
            assertThat(List.of(fields.toString(), form.get("personalItems")
                    .toString()))
                    .containsExactly(
                            "[name:TEXT:true, email:EMAIL:true, phone:PHONE:false, topic:SELECT:false, "
                                    + "subject:TEXT:false, message:MULTILINE:true, reply:CHECKBOX:false]",
                            "[\"이름\",\"이메일\",\"전화번호\"]");
        }

        @Test
        @DisplayName("도움말을 붙인 항목은 그 언어로 푼 도움말을 주고, 붙이지 않은 항목은 null이다")
        void describe_fieldHelp_isResolvedOrNull() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode form = visitor.json(visitor.get(INQUIRY));
            List<String> helps = new ArrayList<>();
            for (JsonNode field : form.get("fields")) {
                helps.add(field.get("name")
                        .asString() + ":"
                        + (field.get("help")
                                .isNull()
                                        ? "-"
                                        : field.get("help")
                                                .asString()));
            }

            // Then
            assertThat(helps).contains("subject:제목에는 개인정보를 적지 마세요.", "name:-");
        }

        @Test
        @DisplayName("등록하지 않은 폼은 404다")
        void describe_unknownForm_isNotFound() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.get("/api/public/forms/no-such-form");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("submit 테스트")
    class SubmitTest {

        @Test
        @DisplayName("값과 동의가 맞으면 201이고 제출이 접수 상태로 저장된다")
        void submit_validRequest_isStoredAsReceived() {
            // Given
            String body = createBody(createValues(), true, true);

            // When
            MockHttpServletResponse response = submit(body);

            // Then
            assertThat(response.getStatus() + " " + TestArticles.db()
                    .sql("SELECT status || ' ' || (field_values->>'name') FROM kasl.form_submission")
                    .query(String.class)
                    .single()).isEqualTo("201 RECEIVED 김가상");
        }

        @Test
        @DisplayName("동의한 시각과 그때 보여 준 문구를 함께 저장하고, 국외 이전이 없으면 이전에 동의했다고 적지 않는다")
        void submit_consentForm_storesConsentTimeAndText() {
            // Given
            long id = createSubmission();

            // When
            String consent = column(id, "consented_at::text || ' ' || consent_text");

            // Then
            assertThat(consent).contains("2026-01-01", "[만 14세 이상 확인] 제출한 사람이 \"만 14세 이상입니다\"에 직접 체크함",
                    "문의에 답하기 위해", "1년")
                    .doesNotContain("국외");
        }

        @Test
        @DisplayName("파기 예정 시각은 받은 때부터 보유 기간 뒤다")
        void submit_form_setsPurgeAtAfterRetention() {
            // Given
            long id = createSubmission();

            // When
            String purgeAt = column(id, "(purge_at AT TIME ZONE 'UTC')::date::text");

            // Then
            assertThat(purgeAt).isEqualTo("2027-01-01");
        }

        @Test
        @DisplayName("방문자의 IP는 제출 기록에 남지 않는다")
        void submit_form_doesNotStoreVisitorIp() {
            // Given
            long id = createSubmission();

            // When
            String row = column(id, "row_to_json(form_submission)::text");

            // Then
            assertThat(row).doesNotContain("127.0.0.1");
        }

        @Test
        @DisplayName("만 14세 이상이라고 확인하지 않으면 400이고 저장하지 않으며, 보호자와 함께 연락할 방법을 알린다")
        void submit_withoutAgeConfirmation_isRejected() {
            // Given
            AdminBrowser visitor = admins.newBrowser();
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("values", createValues());
            body.put("consent", Map.of("fourteenOrOlder", false, "collection", true, "transfer", true, "policyVersion",
                    "1"));

            // When
            MockHttpServletResponse response = visitor.postJson(INQUIRY + "/submissions", JSON.writeValueAsString(
                    body));

            // Then
            assertThat(response.getStatus() + " " + submissionCount() + " " + errorFields(visitor, response)
                    + visitor.json(response)
                            .path("errors")
                            .path(0)
                            .path("message")
                            .asString())
                    .isEqualTo("400 0 [consent.fourteenOrOlder]만 14세 이상인지 체크해야 제출할 수 있습니다. "
                            + "만 14세가 되지 않았으면 보호자와 함께 다음 방법으로 연락해 주세요. 전화 02-000-0000으로도 문의할 수 있습니다.");
        }

        @Test
        @DisplayName("이 확인이 생기기 전의 화면이 보낸 제출(확인 값이 없음)도 받지 않고 같은 칸의 오류로 알린다")
        void submit_consentWithoutAgeField_isRejected() {
            // Given
            AdminBrowser visitor = admins.newBrowser();
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("values", createValues());
            body.put("consent", Map.of("collection", true, "transfer", true, "policyVersion", "1"));

            // When
            MockHttpServletResponse response = visitor.postJson(INQUIRY + "/submissions", JSON.writeValueAsString(
                    body));

            // Then
            assertThat(response.getStatus() + " " + errorFields(visitor, response))
                    .isEqualTo("400 [consent.fourteenOrOlder]");
        }

        @Test
        @DisplayName("근거가 계약인 폼은 동의를 받지 않으므로 나이를 묻지 않고 받는다")
        void submit_contractForm_needsNoAgeConfirmation() {
            // Given

            // When
            long id = createConsultSubmission();

            // Then
            assertThat(column(id, "coalesce(consent_text, '없음')")).isEqualTo("없음");
        }

        @Test
        @DisplayName("수집·이용에 동의하지 않으면 400이다")
        void submit_withoutCollectionConsent_isRejected() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.postJson(INQUIRY + "/submissions",
                    createBody(createValues(), false, true));

            // Then
            assertThat(response.getStatus() + " " + errorFields(visitor, response))
                    .isEqualTo("400 [consent.collection]");
        }

        @Test
        @DisplayName("동의 값을 아예 보내지 않아도 동의하지 않은 것으로 본다")
        void submit_withoutConsentObject_isRejected() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.postJson(INQUIRY + "/submissions",
                    JSON.writeValueAsString(Map.of("values", createValues())));

            // Then
            assertThat(response.getStatus() + " " + errorFields(visitor, response))
                    .isEqualTo("400 [consent.fourteenOrOlder, consent.collection]");
        }

        @Test
        @DisplayName("근거가 계약인 폼은 동의 없이 제출할 수 있다")
        void submit_contractForm_needsNoConsent() {
            // Given
            long id = createConsultSubmission();

            // When
            String consent = column(id, "consented_at::text");

            // Then
            assertThat(consent).isEqualTo("null");
        }

        @Test
        @DisplayName("필수 항목이 비면 그 항목을 가리켜 400이다")
        void submit_missingRequiredField_isRejected() {
            // Given
            AdminBrowser visitor = admins.newBrowser();
            Map<String, Object> values = createValues();
            values.put("name", "   ");

            // When
            MockHttpServletResponse response = visitor.postJson(INQUIRY + "/submissions",
                    createBody(values, true, true));

            // Then
            assertThat(response.getStatus() + " " + errorFields(visitor, response)).isEqualTo("400 [values.name]");
        }

        @Test
        @DisplayName("이메일, 전화번호, 선택지, 글자 수가 틀리면 항목마다 알린다")
        void submit_invalidValues_areReportedPerField() {
            // Given
            AdminBrowser visitor = admins.newBrowser();
            Map<String, Object> values = createValues();
            values.put("name", "이름이아주길어서스무자를넘기는가상의방문자입니다");
            values.put("email", "not-an-email");
            values.put("phone", "전화");
            values.put("topic", "unknown");

            // When
            MockHttpServletResponse response = visitor.postJson(INQUIRY + "/submissions",
                    createBody(values, true, true));

            // Then
            assertThat(errorFields(visitor, response)).containsExactly("values.name", "values.email", "values.phone",
                    "values.topic");
        }

        @Test
        @DisplayName("주석이나 표시 이름이 붙은 이메일은 이메일 항목의 오류로 알린다")
        void submit_emailWithComment_isReportedAsEmailError() {
            // Given
            AdminBrowser visitor = admins.newBrowser();
            Map<String, Object> values = createValues();
            values.put("email", "(3)victim@example.org");

            // When
            MockHttpServletResponse response = visitor.postJson(INQUIRY + "/submissions",
                    createBody(values, true, true));

            // Then
            assertThat(errorFields(visitor, response)).containsExactly("values.email");
        }

        @Test
        @DisplayName("정의에 없는 항목이 있으면 400이고 저장하지 않는다")
        void submit_unknownField_isRejected() {
            // Given
            Map<String, Object> values = createValues();
            values.put("role", "admin");

            // When
            MockHttpServletResponse response = submit(createBody(values, true, true));

            // Then
            assertThat(response.getStatus() + " " + submissionCount()).isEqualTo("400 0");
        }

        @Test
        @DisplayName("글 항목에 글자가 아닌 값을 보내면 400이다")
        void submit_nonTextValue_isRejected() {
            // Given
            Map<String, Object> values = createValues();
            values.put("message", Map.of("nested", "object"));

            // When
            MockHttpServletResponse response = submit(createBody(values, true, true));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("글 항목에 U+0000이 있으면 500이 아니라 400이고 저장하지 않는다(DB 오류 로그에 방문자 입력을 남기지 않는다)")
        void submit_nulCharacter_isBadRequest() {
            // Given
            Map<String, Object> values = createValues();
            values.put("message", "AUDIT: SESSION,1,1,READ,SELECT,,,x,<none>\u0000");

            // When
            MockHttpServletResponse response = submit(createBody(values, true, true));

            // Then
            assertThat(response.getStatus() + " " + submissionCount()).isEqualTo("400 0");
        }

        @Test
        @DisplayName("한 줄 항목의 줄바꿈과 여러 줄 항목의 제어 문자는 그 항목을 가리켜 400이다")
        void submit_controlCharacters_areReportedPerField() {
            // Given
            AdminBrowser visitor = admins.newBrowser();
            Map<String, Object> values = createValues();
            values.put("name", "김\n가상");
            values.put("message", "빨강\u001b[31m");

            // When
            MockHttpServletResponse response = visitor.postJson(INQUIRY + "/submissions",
                    createBody(values, true, true));

            // Then
            assertThat(errorFields(visitor, response)).containsExactly("values.name", "values.message");
        }

        @Test
        @DisplayName("여러 줄 항목의 탭과 줄바꿈은 받는다")
        void submit_multilineWithTabAndNewline_isStored() {
            // Given
            Map<String, Object> values = createValues();
            values.put("message", "첫 줄\t탭\r\n둘째 줄\n셋째 줄");

            // When
            MockHttpServletResponse response = submit(createBody(values, true, true));

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
        }

        @Test
        @DisplayName("사람에게 보이지 않는 칸이 채워진 제출은 받은 척만 하고 저장하지 않는다")
        void submit_honeypotFilled_isAcceptedButNotStored() {
            // Given
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("values", createValues());
            body.put("consent",
                    Map.of("fourteenOrOlder", true, "collection", true, "transfer", true, "policyVersion", "1"));
            body.put("website", "https://spam.example.net");

            // When
            MockHttpServletResponse response = submit(JSON.writeValueAsString(body));

            // Then
            assertThat(response.getStatus() + " " + submissionCount()).isEqualTo("201 0");
        }

        @Test
        @DisplayName("CSRF 토큰 없이 보낸 제출은 403이다")
        void submit_withoutCsrfToken_isForbidden() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.performWithoutCsrf(MockMvcRequestBuilders
                    .post(INQUIRY + "/submissions")
                    .contentType("application/json")
                    .content(createBody(createValues(), true, true)));

            // Then
            assertThat(response.getStatus() + " " + submissionCount()).isEqualTo("403 0");
        }

        @Test
        @DisplayName("같은 IP에서 창 안의 한도를 넘으면 429다")
        void submit_overRateLimit_isTooManyRequests() {
            // Given
            for (int count = 0; count < 5; count++) {
                submit(createBody(createValues(), true, true));
            }

            // When
            MockHttpServletResponse response = submit(createBody(createValues(), true, true));

            // Then
            assertThat(response.getStatus() + " " + submissionCount()).isEqualTo("429 5");
        }

        @Test
        @DisplayName("제출하면 담당자에게 알림 메일이 발송 대기에 쌓인다")
        void submit_formWithRecipients_enqueuesNotification() {
            // Given
            createSubmission();

            // When
            String mail = TestArticles.db()
                    .sql("SELECT kind || ' ' || recipient FROM kasl.mail_outbox")
                    .query(String.class)
                    .single();

            // Then
            assertThat(mail).isEqualTo("form.received " + TestForms.NOTIFY);
        }

        @Test
        @DisplayName("알림 메일에는 제출 내용(이름, 이메일, 문의 내용)이 들어 있지 않다")
        void submit_notificationMail_hasNoSubmittedValues() {
            // Given
            createSubmission();

            // When
            String mail = TestArticles.db()
                    .sql("SELECT subject || ' ' || body || ' ' || coalesce(body_html, '') FROM kasl.mail_outbox")
                    .query(String.class)
                    .single();

            // Then
            assertThat(mail).doesNotContain("김가상", "visitor@example.com", "견학 일정");
        }

        @Test
        @DisplayName("등록하지 않은 폼에 제출하면 404다")
        void submit_unknownForm_isNotFound() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.postJson("/api/public/forms/no-such-form/submissions",
                    createBody(createValues(), true, true));

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("중복 제출 막기 테스트")
    class IdempotencyTest {

        private static final String KEY = "6f1c2a4e-8b3d-4c5e-9f70-1a2b3c4d5e6f";

        private static final String OTHER_KEY = "0a9b8c7d-6e5f-4a3b-8c2d-1e0f9a8b7c6d";

        private String keyedBody(String key) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("values", createValues());
            body.put("consent",
                    Map.of("fourteenOrOlder", true, "collection", true, "transfer", true, "policyVersion", "1"));
            body.put("idempotencyKey", key);
            return JSON.writeValueAsString(body);
        }

        private long mailCount() {
            return TestArticles.db()
                    .sql("SELECT count(*) FROM kasl.mail_outbox WHERE kind = 'form.received'")
                    .query(Long.class)
                    .single();
        }

        @Test
        @DisplayName("같은 값으로 다시 보낸 제출은 새로 저장하지 않고 처음 받은 시각을 주며 알림 메일도 한 번만 간다")
        void submit_sameKeyTwice_storesOnceAndReturnsOriginalReceipt() {
            // Given
            AdminBrowser visitor = admins.newBrowser();
            MockHttpServletResponse first = visitor.postJson(INQUIRY + "/submissions", keyedBody(KEY));
            clock.advance(Duration.ofMinutes(3));

            // When
            MockHttpServletResponse second = visitor.postJson(INQUIRY + "/submissions", keyedBody(KEY));

            // Then
            assertThat(List.of(first.getStatus(), second.getStatus(), submissionCount(), mailCount(), visitor.json(
                    second)
                    .get("receivedAt")
                    .asString()
                    .equals(visitor.json(first)
                            .get("receivedAt")
                            .asString())))
                    .containsExactly(201, 201, 1L, 1L, true);
        }

        @Test
        @DisplayName("다른 값으로 보낸 제출은 따로 저장한다")
        void submit_differentKeys_storesBoth() {
            // Given
            submit(keyedBody(KEY));

            // When
            MockHttpServletResponse response = submit(keyedBody(OTHER_KEY));

            // Then
            assertThat(response.getStatus() + " " + submissionCount()).isEqualTo("201 2");
        }

        @Test
        @DisplayName("값을 보내지 않은 제출은 막지 않는다(사이트의 다른 클라이언트)")
        void submit_withoutKey_isNotDeduplicated() {
            // Given
            submit(createBody(createValues(), true, true));

            // When
            MockHttpServletResponse response = submit(createBody(createValues(), true, true));

            // Then
            assertThat(response.getStatus() + " " + submissionCount()).isEqualTo("201 2");
        }

        @Test
        @DisplayName("같은 값이라도 다른 폼의 제출과는 겹치지 않는다")
        void submit_sameKeyOtherForm_isStoredSeparately() {
            // Given
            submit(keyedBody(KEY));

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(CONSULT + "/submissions",
                            "{\"values\":{\"name\":\"박가상\",\"request\":\"대관 견적\"},\"idempotencyKey\":\"" + KEY
                                    + "\"}");

            // Then
            assertThat(response.getStatus() + " " + submissionCount()).isEqualTo("201 2");
        }

        @Test
        @DisplayName("처음 제출이 파기되면 값도 함께 없어져 같은 값의 제출을 새로 받는다(따로 보관하지 않는다)")
        void submit_afterOriginalPurged_isStoredAgain() {
            // Given
            submit(keyedBody(KEY));
            TestArticles.db()
                    .sql("DELETE FROM kasl.form_submission")
                    .update();

            // When
            MockHttpServletResponse response = submit(keyedBody(KEY));

            // Then
            assertThat(response.getStatus() + " " + submissionCount()).isEqualTo("201 1");
        }

        @Test
        @DisplayName("검증에서 거부된 제출은 값을 쓰지 않아 고쳐 다시 보내면 받는다")
        void submit_rejectedThenFixed_isStored() {
            // Given
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("values", createValues());
            body.put("consent",
                    Map.of("fourteenOrOlder", true, "collection", false, "transfer", false, "policyVersion", "1"));
            body.put("idempotencyKey", KEY);
            MockHttpServletResponse rejected = submit(JSON.writeValueAsString(body));

            // When
            MockHttpServletResponse response = submit(keyedBody(KEY));

            // Then
            assertThat(rejected.getStatus() + " " + response.getStatus() + " " + submissionCount()).isEqualTo(
                    "400 201 1");
        }

        @Test
        @DisplayName("같은 값의 두 요청이 겹쳐 둘 다 넣으려 해도 DB가 하나만 넣는다")
        void insert_sameKeyConcurrently_secondIsSkipped() {
            // Given
            UUID key = UUID.fromString(KEY);
            Optional<Long> first = repository.insert(TestForms.INQUIRY, createValues(), "ko", null, null, null, clock
                    .instant()
                    .plus(Duration.ofDays(1)), clock.instant(), null, key);

            // When
            Optional<Long> second = repository.insert(TestForms.INQUIRY, createValues(), "ko", null, null, null, clock
                    .instant()
                    .plus(Duration.ofDays(1)), clock.instant(), null, key);

            // Then
            assertThat(first.isPresent() + " " + second.isPresent() + " " + submissionCount()).isEqualTo(
                    "true false 1");
        }

        @Test
        @DisplayName("UUID가 아닌 값은 400이다")
        void submit_malformedKey_isBadRequest() {
            // Given
            String body = keyedBody("not-a-uuid");

            // When
            MockHttpServletResponse response = submit(body);

            // Then
            assertThat(response.getStatus() + " " + submissionCount()).isEqualTo("400 0");
        }
    }

    @Nested
    @DisplayName("관리자 열람 테스트")
    class AdminViewTest {

        @Test
        @DisplayName("그 폼의 조회 권한이 있으면 제출 목록을 받고 목록에는 제출 내용이 없다")
        void list_withViewPermission_returnsSummariesWithoutValues() throws Exception {
            // Given
            createSubmission();
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW");

            // When
            MockHttpServletResponse response = browser.get(ADMIN_INQUIRY);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("totalItems")
                    .asString(),
                    String.valueOf(response.getContentAsString()
                            .contains("visitor@example.com"))))
                    .containsExactly("200", "1", "false");
        }

        @Test
        @DisplayName("목록 열람은 감사 로그에 남는다")
        void list_view_isAudited() {
            // Given
            createSubmission();
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW");

            // When
            browser.get(ADMIN_INQUIRY);

            // Then
            assertThat(auditCount("personal-data.list")).isEqualTo(1);
        }

        @Test
        @DisplayName("상세는 항목별 값과 동의 기록을 주고 열람이 감사 로그에 남는다")
        void get_detail_returnsValuesAndIsAudited() {
            // Given
            long id = createSubmission();
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW");

            // When
            JsonNode detail = browser.json(browser.get(ADMIN_INQUIRY + "/" + id));

            // Then
            assertThat(List.of(detail.get("values")
                    .get(0)
                    .get("value")
                    .asString(),
                    detail.get("values")
                            .get(0)
                            .get("personalData")
                            .asString(),
                    String.valueOf(detail.get("consentedAt")
                            .isNull()),
                    String.valueOf(auditCount("personal-data.view"))))
                    .containsExactly("김가상", "true", "false", "1");
        }

        @Test
        @DisplayName("목록 열람 기록에는 화면에 나온 제출들의 정보주체 참조가 쉼표로 이어져 남는다")
        void list_view_recordsSubjectRefs() {
            // Given
            long first = createSubmission();
            long second = createSubmission();
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW");

            // When
            browser.get(ADMIN_INQUIRY);

            // Then
            assertThat(TestArticles.db()
                    .sql("SELECT subject_ref FROM kasl_audit.audit_log WHERE action = 'personal-data.list'")
                    .query(String.class)
                    .single()).isEqualTo("form-submission:" + second + ",form-submission:" + first);
        }

        @Test
        @DisplayName("상세 열람 기록의 대상은 그 폼의 메뉴이고 정보주체 참조는 그 제출이다")
        void get_view_recordsMenuAndSubjectRef() {
            // Given
            long id = createSubmission();
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW");

            // When
            browser.get(ADMIN_INQUIRY + "/" + id);

            // Then
            assertThat(TestArticles.db()
                    .sql("SELECT target_type || '|' || subject_ref FROM kasl_audit.audit_log"
                            + " WHERE action = 'personal-data.view'")
                    .query(String.class)
                    .single()).isEqualTo("form-test-inquiry|form-submission:" + id);
        }

        @Test
        @DisplayName("다른 폼의 권한만 가진 관리자는 그 폼의 제출을 볼 수 없다(403)")
        void list_withOtherFormPermission_isForbidden() {
            // Given
            createSubmission();
            AdminBrowser browser = admins.loginWith("form-test-consult:VIEW");

            // When
            MockHttpServletResponse response = browser.get(ADMIN_INQUIRY);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("권한이 없어 거부된 열람은 열람 기록으로 남지 않는다")
        void list_forbidden_isNotAuditedAsView() {
            // Given
            createSubmission();
            AdminBrowser browser = admins.loginWith("form-test-consult:VIEW");

            // When
            browser.get(ADMIN_INQUIRY);

            // Then
            assertThat(auditCount("personal-data.list")).isZero();
        }

        @Test
        @DisplayName("로그인하지 않으면 401이다")
        void list_withoutLogin_isUnauthorized() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.get(ADMIN_INQUIRY);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("폼 목록에는 조회 권한이 있는 폼만 상태별 제출 수와 함께 나온다")
        void forms_admin_seesOnlyPermittedFormsWithCounts() {
            // Given
            createSubmission();
            createConsultSubmission();
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW");

            // When
            JsonNode forms = browser.json(browser.get("/api/admin/forms"));

            // Then
            assertThat(List.of(String.valueOf(forms.size()), forms.get(0)
                    .get("key")
                    .asString(),
                    forms.get(0)
                            .get("received")
                            .asString()))
                    .containsExactly("1", TestForms.INQUIRY, "1");
        }

        @Test
        @DisplayName("개인정보를 받는 폼의 메뉴는 개인정보 처리 메뉴로 등록된다")
        void menus_personalDataForm_isRegisteredAsPersonalDataMenu() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            List<String> menus = new ArrayList<>();
            for (JsonNode menu : browser.json(browser.get("/api/admin/roles/menus"))
                    .get("menus")) {
                if (menu.get("key")
                        .asString()
                        .startsWith("form-")) {
                    menus.add(menu.get("key")
                            .asString() + ":"
                            + menu.get("personalData")
                                    .asString());
                }
            }

            // Then
            assertThat(menus).containsExactly("form-test-inquiry:true", "form-test-question:true",
                    "form-test-consult:true");
        }
    }

    @Nested
    @DisplayName("changeStatus 테스트")
    class ChangeStatusTest {

        @Test
        @DisplayName("수정 권한이 있으면 처리 상태를 바꾸고 감사 로그에 남는다")
        void changeStatus_withUpdatePermission_changesAndAudits() {
            // Given
            long id = createSubmission();
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW", "form-test-inquiry:UPDATE");

            // When
            JsonNode detail = browser.json(browser.postJson(ADMIN_INQUIRY + "/" + id + "/status",
                    "{\"status\":\"IN_PROGRESS\",\"version\":0}"));

            // Then
            assertThat(List.of(detail.get("status")
                    .asString(),
                    detail.get("handledBy")
                            .asString(),
                    String.valueOf(auditCount("form.submission.status"))))
                    .containsExactly("IN_PROGRESS", String.valueOf(browser.admin()
                            .id()), "1");
        }

        @Test
        @DisplayName("상태를 바꾼 관리자의 이름이 handledByName으로 실린다")
        void changeStatus_withUpdatePermission_carriesHandlerName() {
            // Given
            long id = createSubmission();
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW", "form-test-inquiry:UPDATE");
            String name = browser.json(browser.get("/api/admin/auth/me"))
                    .get("displayName")
                    .asString();

            // When
            JsonNode detail = browser.json(browser.postJson(ADMIN_INQUIRY + "/" + id + "/status",
                    "{\"status\":\"IN_PROGRESS\",\"version\":0}"));

            // Then
            assertThat(detail.get("handledByName")
                    .asString()).isNotBlank()
                    .isEqualTo(name);
        }

        @Test
        @DisplayName("조회 권한만으로는 상태를 바꿀 수 없다(403)")
        void changeStatus_withViewPermissionOnly_isForbidden() {
            // Given
            long id = createSubmission();
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW");

            // When
            MockHttpServletResponse response = browser.postJson(ADMIN_INQUIRY + "/" + id + "/status",
                    "{\"status\":\"CLOSED\",\"version\":0}");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("옛 버전으로 바꾸면 409다")
        void changeStatus_staleVersion_isConflict() {
            // Given
            long id = createSubmission();
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW", "form-test-inquiry:UPDATE");

            // When
            MockHttpServletResponse response = browser.postJson(ADMIN_INQUIRY + "/" + id + "/status",
                    "{\"status\":\"CLOSED\",\"version\":7}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }
    }

    @Nested
    @DisplayName("파기 테스트")
    class PurgeTest {

        /** 최고관리자가 그 제출에 자동 삭제 보류를 건다. 보류의 id를 돌려준다. */
        private long holdSubmission(long id, String basis) {
            AdminBrowser superAdmin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            MockHttpServletResponse response = superAdmin.postJson("/api/admin/retention-holds",
                    "{\"targetType\":\"form-submission\",\"targetId\":" + id + ",\"basis\":\"" + basis
                            + "\",\"reason\":\"보전\",\"reference\":\"시험-2026-0400\",\"expiresOn\":\""
                            + KstTime.today(clock)
                                    .plusDays(30)
                            + "\"" + RetentionHoldRequests.requiredFields(basis) + "}");
            assertThat(response.getStatus()).as("보류 등록 응답")
                    .isEqualTo(201);
            return superAdmin.json(response)
                    .get("id")
                    .asLong();
        }

        /** 그 보류가 지금(테스트 시계) 살아 있는지. */
        private boolean holdActive(long holdId) {
            return TestArticles.db()
                    .sql("SELECT released_at IS NULL AND expires_on >= :today FROM kasl.retention_hold WHERE id = :id")
                    .param("today", KstTime.today(clock))
                    .param("id", holdId)
                    .query(Boolean.class)
                    .single();
        }

        /** 그 보류의 사본(보존 스키마)에 남은 답. 사본이 없으면 빈 문자열이다. */
        private static String snapshotAnswers(long holdId) {
            return TestArticles.db()
                    .sql("""
                            SELECT coalesce(string_agg(f ->> 'value', ' '), '')
                              FROM kasl_retained.hold_snapshot s, jsonb_array_elements(s.fields) f
                             WHERE s.hold_id = :hold AND f ->> 'labelKey' = 'kasl.retention.field.answers'
                            """)
                    .param("hold", holdId)
                    .query(String.class)
                    .single();
        }

        @Test
        @DisplayName("삭제 권한이 있는 관리자가 파기하면 제출이 지워지고 감사 로그에 남는다")
        void purge_withDeletePermission_deletesAndAudits() {
            // Given
            long id = createSubmission();
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW", "form-test-inquiry:DELETE");

            // When
            MockHttpServletResponse response = browser.deleteJson(ADMIN_INQUIRY + "/" + id, CAUSE_ONLY);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(submissionCount()),
                    String.valueOf(auditCount("form.submission.purge")))).containsExactly("204", "0", "1");
        }

        @Test
        @DisplayName("까닭의 종류를 고르지 않으면 파기하지 않고 400이다")
        void purge_withoutCause_isRejected() {
            // Given
            long id = createSubmission();
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW", "form-test-inquiry:DELETE");

            // When
            MockHttpServletResponse response = browser.delete(ADMIN_INQUIRY + "/" + id);

            // Then
            assertThat(response.getStatus() + " " + errorFields(browser, response) + " " + submissionCount())
                    .isEqualTo("400 [cause] 1");
        }

        @Test
        @DisplayName("까닭이 기타이면 까닭의 글 없이는 400이고, 적으면 파기하며 감사 로그에 까닭이 남는다")
        void purge_otherCause_requiresReason() {
            // Given
            long id = createSubmission();
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW", "form-test-inquiry:DELETE");

            // When
            int without = browser.deleteJson(ADMIN_INQUIRY + "/" + id, "{\"cause\":\"OTHER\"}")
                    .getStatus();
            int with = browser.deleteJson(ADMIN_INQUIRY + "/" + id, "{\"cause\":\"OTHER\",\"reason\":\"중복 접수\"}")
                    .getStatus();
            String detail = TestArticles.db()
                    .sql("SELECT detail ->> 'reason' || '/' || (detail ->> 'note') FROM kasl_audit.audit_log"
                            + " WHERE action = 'form.submission.purge'")
                    .query(String.class)
                    .single();

            // Then
            assertThat(without + " " + with + " " + detail).isEqualTo("400 204 manual-other/중복 접수");
        }

        @Test
        @DisplayName("영장·법원 명령의 보류가 걸린 제출도 상세에 막힘 없이 보이고 까닭 없이 파기되며, 보류를 걸 때 뜬 사본에 답이 남는다")
        void purge_courtOrderHold_purgesAndKeepsSnapshot() {
            // Given
            long id = createSubmission();
            long holdId = holdSubmission(id, "COURT_ORDER");
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW", "form-test-inquiry:DELETE");
            String check = browser.json(browser.get(ADMIN_INQUIRY + "/" + id))
                    .get("purgeCheck")
                    .asString();

            // When
            MockHttpServletResponse response = browser.deleteJson(ADMIN_INQUIRY + "/" + id, CAUSE_ONLY);

            // Then
            assertThat(check + " " + response.getStatus() + " " + submissionCount() + " " + auditCount(
                    "retention.hold.admin-delete")).isEqualTo("FREE 204 0 0");
            assertThat(snapshotAnswers(holdId)).contains("견학 일정을 문의합니다.");
        }

        @Test
        @DisplayName("기타 근거의 보류만 걸린 제출은 까닭이 없으면 400이고, 까닭을 적으면 파기하고 보류의 감사 로그에 남긴다")
        void purge_otherHold_requiresReason() {
            // Given
            long id = createSubmission();
            holdSubmission(id, "OTHER");
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW", "form-test-inquiry:DELETE");

            // When
            int withoutReason = browser.deleteJson(ADMIN_INQUIRY + "/" + id, CAUSE_ONLY)
                    .getStatus();
            int withReason = browser
                    .deleteJson(ADMIN_INQUIRY + "/" + id,
                            "{\"cause\":\"DATA_SUBJECT_REQUEST\",\"reason\":\"본인의 삭제 요구\"}")
                    .getStatus();

            // Then
            assertThat(withoutReason + " " + withReason + " " + submissionCount() + " " + auditCount(
                    "retention.hold.admin-delete")).isEqualTo("400 204 0 1");
        }

        /**
         * 제출을 회원(지어낸 41번)이 낸 것으로 바꾸고, 그 회원에 자동 삭제 보류를 건다. 회원을 대상으로 하는 보류는 회원 모듈이 있어야 등록할 수 있으므로, 코어 테스트에서는 테이블에 바로
         * 넣는다(보류 등록 API의 검사는 {@code RetentionHoldsTest}가 본다). 보류의 id를 돌려준다.
         */
        private long createMemberHold(long submissionId, String basis, LocalDate expiresOn) {
            TestArticles.db()
                    .sql("UPDATE kasl.form_submission SET member_id = 41 WHERE id = :id")
                    .param("id", submissionId)
                    .update();
            return TestArticles.db()
                    .sql("INSERT INTO kasl.retention_hold (target_type, target_id, basis, reason, expires_on,"
                            + " created_by_name, created_at, updated_at) VALUES ('member', 41, :basis, '보전', :expiresOn, '시험',"
                            + " now(), now()) RETURNING id")
                    .param("basis", basis)
                    .param("expiresOn", expiresOn)
                    .query(Long.class)
                    .single();
        }

        @Test
        @DisplayName("제출을 낸 회원에 영장 근거의 보류가 걸려 있어도 그 기간에 낸 제출을 막힘·까닭 없이 파기한다(사본은 회원 보류를 걸 때 뜬다)")
        void purge_memberCourtOrderHold_purgesWithoutReason() {
            // Given
            long id = createSubmission();
            createMemberHold(id, "COURT_ORDER", KstTime.today(clock)
                    .plusDays(30));
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW", "form-test-inquiry:DELETE");
            String check = browser.json(browser.get(ADMIN_INQUIRY + "/" + id))
                    .get("purgeCheck")
                    .asString();

            // When
            int status = browser
                    .deleteJson(ADMIN_INQUIRY + "/" + id, CAUSE_ONLY)
                    .getStatus();

            // Then
            assertThat(check + " " + status + " " + submissionCount() + " " + auditCount(
                    "retention.hold.admin-delete")).isEqualTo("FREE 204 0 0");
        }

        @Test
        @DisplayName("제출을 낸 회원에 법령상 보존 의무의 보류가 걸려 있어도 까닭 없이 파기한다")
        void purge_memberStatutoryHold_purgesWithoutReason() {
            // Given
            long id = createSubmission();
            createMemberHold(id, "STATUTORY", KstTime.today(clock)
                    .plusDays(30));
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW", "form-test-inquiry:DELETE");

            // When
            int status = browser
                    .deleteJson(ADMIN_INQUIRY + "/" + id, CAUSE_ONLY)
                    .getStatus();

            // Then
            assertThat(status + " " + submissionCount()).isEqualTo("204 0");
        }

        @Test
        @DisplayName("제출을 낸 회원에 기타 근거의 보류만 걸려 있으면 까닭을 받아 파기하고 감사 로그에 남긴다")
        void purge_memberOtherHold_requiresReason() {
            // Given
            long id = createSubmission();
            createMemberHold(id, "OTHER", KstTime.today(clock)
                    .plusDays(30));
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW", "form-test-inquiry:DELETE");
            String check = browser.json(browser.get(ADMIN_INQUIRY + "/" + id))
                    .get("purgeCheck")
                    .asString();

            // When
            int withoutReason = browser.deleteJson(ADMIN_INQUIRY + "/" + id, CAUSE_ONLY)
                    .getStatus();
            int withReason = browser
                    .deleteJson(ADMIN_INQUIRY + "/" + id, "{\"cause\":\"PURPOSE_ACHIEVED\",\"reason\":\"분쟁이 끝남\"}")
                    .getStatus();

            // Then
            assertThat(check + " " + withoutReason + " " + withReason + " " + submissionCount() + " " + auditCount(
                    "retention.hold.admin-delete")).isEqualTo("REASON_REQUIRED 400 204 0 1");
        }

        @Test
        @DisplayName("회원의 보류를 해제하면 그 회원이 낸 제출도 까닭 없이 파기할 수 있다")
        void purge_memberHoldReleased_isFree() {
            // Given
            long id = createSubmission();
            long holdId = createMemberHold(id, "COURT_ORDER", KstTime.today(clock)
                    .plusDays(30));
            TestArticles.db()
                    .sql("UPDATE kasl.retention_hold SET released_at = now(), released_by_name = '시험' WHERE id = :id")
                    .param("id", holdId)
                    .update();
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW", "form-test-inquiry:DELETE");
            String check = browser.json(browser.get(ADMIN_INQUIRY + "/" + id))
                    .get("purgeCheck")
                    .asString();

            // When
            int status = browser.deleteJson(ADMIN_INQUIRY + "/" + id, CAUSE_ONLY)
                    .getStatus();

            // Then
            assertThat(check + " " + status + " " + submissionCount()).isEqualTo("FREE 204 0");
        }

        @Test
        @DisplayName("제출을 낸 회원에 근거가 \"기타\"인 보류가 걸려 있으면 보유 기간이 지나도 야간 작업이 파기하지 않는다")
        void purgeExpired_memberHold_keepsSubmission() {
            // Given
            long id = createSubmission();
            createMemberHold(id, "OTHER", KstTime.today(clock)
                    .plusDays(400));
            clock.advance(Duration.ofDays(366));

            // When
            int purged = submissions.purgeExpired();

            // Then
            assertThat(purged + " " + submissionCount()).isEqualTo("0 1");
        }

        @Test
        @DisplayName("제출에 영장 근거의 보류가 걸려 있어도 보유 기간이 지나면 야간 작업이 파기하고, 보류를 걸 때 뜬 사본은 남는다")
        void purgeExpired_courtOrderHold_purgesAndKeepsSnapshot() {
            // Given
            long id = createSubmission();
            clock.advance(Duration.ofDays(340));
            long holdId = holdSubmission(id, "COURT_ORDER");
            clock.advance(Duration.ofDays(26));

            // When
            int purged = submissions.purgeExpired();

            // Then
            assertThat(purged + " " + submissionCount() + " " + holdActive(holdId)).isEqualTo("1 0 true");
            assertThat(snapshotAnswers(holdId)).contains("견학 일정을 문의합니다.");
        }

        @Test
        @DisplayName("제출을 낸 회원에 영장 근거의 보류만 걸려 있으면 보유 기간이 지난 제출을 야간 작업이 파기한다")
        void purgeExpired_memberCourtOrderHold_purgesSubmission() {
            // Given
            long id = createSubmission();
            createMemberHold(id, "COURT_ORDER", KstTime.today(clock)
                    .plusDays(400));
            clock.advance(Duration.ofDays(366));

            // When
            int purged = submissions.purgeExpired();

            // Then
            assertThat(purged + " " + submissionCount()).isEqualTo("1 0");
        }

        @Test
        @DisplayName("삭제 권한이 없으면 파기할 수 없다(403)")
        void purge_withoutDeletePermission_isForbidden() {
            // Given
            long id = createSubmission();
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW", "form-test-inquiry:UPDATE");

            // When
            MockHttpServletResponse response = browser.deleteJson(ADMIN_INQUIRY + "/" + id, CAUSE_ONLY);

            // Then
            assertThat(response.getStatus() + " " + submissionCount()).isEqualTo("403 1");
        }

        @Test
        @DisplayName("보유 기간이 지난 제출은 야간 작업이 파기한다")
        void purgeExpired_afterRetention_deletesSubmission() {
            // Given
            createSubmission();
            clock.advance(Duration.ofDays(366));

            // When
            int purged = submissions.purgeExpired();

            // Then
            assertThat(purged + " " + submissionCount()).isEqualTo("1 0");
        }

        @Test
        @DisplayName("보유 기간 안의 제출은 파기하지 않는다")
        void purgeExpired_withinRetention_keepsSubmission() {
            // Given
            createSubmission();
            clock.advance(Duration.ofDays(200));

            // When
            int purged = submissions.purgeExpired();

            // Then
            assertThat(purged + " " + submissionCount()).isEqualTo("0 1");
        }

        @Test
        @DisplayName("계약 체결 과정 폼의 처리하지 않은 제출도 30일로 깎지 않고 사이트가 정한 보유 기간 뒤에 파기한다")
        void purgeExpired_unprocessedPreContract_isKeptUntilRetention() {
            // Given
            createConsultSubmission();
            clock.advance(Duration.ofDays(31));
            int afterMonth = submissions.purgeExpired();
            clock.advance(Duration.ofDays(335));

            // When
            int afterYear = submissions.purgeExpired();

            // Then
            assertThat(afterMonth + " " + afterYear + " " + submissionCount()).isEqualTo("0 1 0");
        }

        @Test
        @DisplayName("계약 체결 과정 폼의 제출도 처리하기 시작하면 보유 기간까지 둔다")
        void purgeExpired_processedPreContract_isKeptUntilRetention() {
            // Given
            long id = createConsultSubmission();
            AdminBrowser browser = admins.loginWith("form-test-consult:VIEW", "form-test-consult:UPDATE");
            browser.postJson(ADMIN_CONSULT + "/" + id + "/status", "{\"status\":\"IN_PROGRESS\",\"version\":0}");
            clock.advance(Duration.ofDays(31));

            // When
            int purged = submissions.purgeExpired();

            // Then
            assertThat(purged + " " + submissionCount()).isEqualTo("0 1");
        }

        @Test
        @DisplayName("야간 파기는 감사 로그에 남는다")
        void purgeExpired_purge_isAudited() {
            // Given
            createSubmission();
            clock.advance(Duration.ofDays(366));

            // When
            submissions.purgeExpired();

            // Then
            assertThat(auditCount("form.submission.purge")).isEqualTo(1);
        }

        @Test
        @DisplayName("복원 뒤 다시 적용은 되살아난 제출을 다시 지우고, 이미 없으면 건너뛴다")
        void purgeForReplay_existingThenMissing_deletesOnce() {
            // Given
            long id = createSubmission();

            // When
            List<Boolean> results = List.of(submissions.purgeForReplay(id), submissions.purgeForReplay(id));

            // Then
            assertThat(results).containsExactly(true, false);
        }
    }

    @Nested
    @DisplayName("접수 목록에 보일 항목 테스트")
    class ListColumnsTest {

        private long createSubmissionWith(String subject) {
            Map<String, Object> values = createValues();
            values.put("topic", "press");
            values.put("subject", subject);
            assertThat(submit(createBody(values, true, true)).getStatus()).as("제출 응답")
                    .isEqualTo(201);
            return TestArticles.db()
                    .sql("SELECT max(id) FROM kasl.form_submission")
                    .query(Long.class)
                    .single();
        }

        private MockHttpServletResponse hide(AdminBrowser browser, long id, boolean hidden) {
            return browser.putJson(ADMIN_INQUIRY + "/" + id + "/list-title-hidden", "{\"hidden\":" + hidden + "}");
        }

        private String listValues(AdminBrowser browser) {
            return browser.json(browser.get(ADMIN_INQUIRY))
                    .get("items")
                    .get(0)
                    .get("listValues")
                    .toString();
        }

        @Test
        @DisplayName("목록에는 지정한 항목만 나온다: 선택 항목은 선택지의 글, 한 줄 글은 낸 글이고 이름·이메일·본문은 없다")
        void list_listColumns_showOnlyChosenFields() throws Exception {
            // Given
            createSubmissionWith("견학 일정 문의");
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW");

            // When
            MockHttpServletResponse response = browser.get(ADMIN_INQUIRY);
            String body = response.getContentAsString();

            // Then
            assertThat(List.of(browser.json(response)
                    .get("items")
                    .get(0)
                    .get("listValues")
                    .toString(), String.valueOf(body.contains("김가상")), String.valueOf(body.contains("visitor@")),
                    String.valueOf(body.contains("견학 일정을 문의합니다"))))
                    .containsExactly("[{\"name\":\"topic\",\"value\":\"언론\",\"hidden\":null},"
                            + "{\"name\":\"subject\",\"value\":\"견학 일정 문의\",\"hidden\":null}]", "false", "false",
                            "false");
        }

        @Test
        @DisplayName("한 줄 글에 개인정보 모양(전화번호)이 있으면 그 행의 값을 싣지 않고 까닭만 싣는다")
        void list_subjectWithPhoneNumber_isHiddenAsPersonalData() throws Exception {
            // Given
            createSubmissionWith("홍길동입니다 010-1234-5678로 연락 주세요");
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW");

            // When
            MockHttpServletResponse response = browser.get(ADMIN_INQUIRY);

            // Then
            assertThat(List.of(browser.json(response)
                    .get("items")
                    .get(0)
                    .get("listValues")
                    .get(1)
                    .toString(),
                    String.valueOf(response.getContentAsString()
                            .contains("010-1234-5678"))))
                    .containsExactly("{\"name\":\"subject\",\"value\":null,\"hidden\":\"PERSONAL_DATA\"}", "false");
        }

        @Test
        @DisplayName("상세는 개인정보 모양 때문에 목록에서 저절로 가려지는지 알려 준다")
        void get_subjectWithEmail_tellsAutoHidden() {
            // Given
            long id = createSubmissionWith("someone@example.org 로 답 주세요");
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW");

            // When
            JsonNode detail = browser.json(browser.get(ADMIN_INQUIRY + "/" + id));

            // Then
            assertThat(List.of(detail.get("listAutoHidden")
                    .asString(),
                    detail.get("listTitleHidden")
                            .asString(),
                    detail.get("hideableListColumns")
                            .toString()))
                    .containsExactly("true", "false", "[\"제목\"]");
        }

        @Test
        @DisplayName("상세의 선택 항목은 목록과 같게 선택지의 글로, 예/아니요 항목은 종류와 함께 true/false로 나온다")
        void get_selectAndCheckbox_showOptionLabelAndType() {
            // Given
            Map<String, Object> values = createValues();
            values.put("topic", "press");
            values.put("reply", true);
            assertThat(submit(createBody(values, true, true)).getStatus()).as("제출 응답")
                    .isEqualTo(201);
            long id = TestArticles.db()
                    .sql("SELECT max(id) FROM kasl.form_submission")
                    .query(Long.class)
                    .single();
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW");

            // When
            JsonNode detail = browser.json(browser.get(ADMIN_INQUIRY + "/" + id));
            List<String> shown = new ArrayList<>();
            for (JsonNode value : detail.get("values")) {
                shown.add(value.get("name")
                        .asString() + "="
                        + value.get("value")
                                .asString()
                        + ":" + value.get("type")
                                .asString());
            }

            // Then
            assertThat(shown).contains("topic=언론:SELECT", "reply=true:CHECKBOX");
        }

        @Test
        @DisplayName("저장값이 선택지 목록에 없으면(정의가 바뀐 뒤의 옛 접수) 상세는 저장값을 그대로 보인다")
        void get_retiredOption_showsStoredValue() {
            // Given
            Map<String, Object> values = createValues();
            values.put("topic", "press");
            assertThat(submit(createBody(values, true, true)).getStatus()).as("제출 응답")
                    .isEqualTo(201);
            long id = TestArticles.db()
                    .sql("SELECT max(id) FROM kasl.form_submission")
                    .query(Long.class)
                    .single();
            TestArticles.db()
                    .sql("UPDATE kasl.form_submission SET field_values = jsonb_set(field_values, '{topic}', "
                            + "'\"retired\"') WHERE id = :id")
                    .param("id", id)
                    .update();
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW");

            // When
            JsonNode detail = browser.json(browser.get(ADMIN_INQUIRY + "/" + id));
            List<String> shown = new ArrayList<>();
            for (JsonNode value : detail.get("values")) {
                shown.add(value.get("name")
                        .asString() + "="
                        + value.get("value")
                                .asString());
            }

            // Then
            assertThat(shown).contains("topic=retired");
        }

        @Test
        @DisplayName("수정 권한으로 목록에서 제목을 가리면 목록에는 까닭만 나오고 상세에는 원문이 남는다")
        void hideListTitle_withUpdatePermission_hidesOnlyInList() {
            // Given
            long id = createSubmissionWith("견학 일정 문의");
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW", "form-test-inquiry:UPDATE");

            // When
            JsonNode detail = browser.json(hide(browser, id, true));

            // Then
            assertThat(List.of(detail.get("listTitleHidden")
                    .asString(),
                    detail.get("values")
                            .toString()
                            .contains("견학 일정 문의") ? "원문 있음" : "원문 없음",
                    listValues(browser)))
                    .containsExactly("true", "원문 있음",
                            "[{\"name\":\"topic\",\"value\":\"언론\",\"hidden\":null},"
                                    + "{\"name\":\"subject\",\"value\":null,\"hidden\":\"ADMIN\"}]");
        }

        @Test
        @DisplayName("가리기와 풀기는 감사 로그에 남고 제목 내용은 남지 않으며, 이미 그 값이면 남기지 않는다")
        void hideListTitle_hideAndShow_areAuditedWithoutTitle() {
            // Given
            long id = createSubmissionWith("견학 일정 문의");
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW", "form-test-inquiry:UPDATE");

            // When
            hide(browser, id, true);
            hide(browser, id, true);
            hide(browser, id, false);

            // Then
            String logged = TestArticles.db()
                    .sql("SELECT string_agg(action || '|' || subject_ref || '|' || coalesce(target_label, '') || coalesce(detail::text, ''), ' ' ORDER BY id)"
                            + " FROM kasl_audit.audit_log WHERE action LIKE 'form.submission.list-title-%'")
                    .query(String.class)
                    .single();
            assertThat(List.of(String.valueOf(auditCount("form.submission.list-title-hide")),
                    String.valueOf(auditCount("form.submission.list-title-show")),
                    String.valueOf(logged.contains("form-submission:" + id)), String.valueOf(logged.contains("견학"))))
                    .containsExactly("1", "1", "true", "false");
        }

        @Test
        @DisplayName("조회 권한만으로는 목록에서 가릴 수 없다(403)")
        void hideListTitle_withViewPermissionOnly_isForbidden() {
            // Given
            long id = createSubmissionWith("견학 일정 문의");
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW");

            // When
            MockHttpServletResponse response = hide(browser, id, true);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), column(id, "list_title_hidden::text")))
                    .containsExactly("403", "false");
        }

        @Test
        @DisplayName("목록에 보일 항목을 지정하지 않은 폼은 목록에 값이 없고 가리기는 404다")
        void hideListTitle_formWithoutListColumns_isNotFound() {
            // Given
            long id = createConsultSubmission();
            AdminBrowser browser = admins.loginWith("form-test-consult:VIEW", "form-test-consult:UPDATE");

            // When
            MockHttpServletResponse response = browser.putJson(ADMIN_CONSULT + "/" + id + "/list-title-hidden",
                    "{\"hidden\":true}");

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(browser.get(ADMIN_CONSULT))
                    .get("items")
                    .get(0)
                    .get("listValues")
                    .toString())).containsExactly("404", "[]");
        }

        @Test
        @DisplayName("폼 목록은 목록에 보일 항목의 이름·레이블·종류를 알려 준다")
        void forms_listColumns_areDescribed() {
            // Given
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW");

            // When
            JsonNode forms = browser.json(browser.get("/api/admin/forms"));

            // Then
            assertThat(forms.get(0)
                    .get("listColumns")
                    .toString()).isEqualTo("[{\"name\":\"topic\",\"label\":\"분류\",\"type\":\"SELECT\"},"
                            + "{\"name\":\"subject\",\"label\":\"제목\",\"type\":\"TEXT\"}]");
        }

        @Test
        @DisplayName("제목을 보이는 목록의 열람도 그 페이지의 제출 참조와 함께 열람 기록으로 남는다")
        void list_withListColumns_isAuditedWithRefs() {
            // Given
            long id = createSubmissionWith("견학 일정 문의");
            AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW");

            // When
            browser.get(ADMIN_INQUIRY);

            // Then
            assertThat(TestArticles.db()
                    .sql("SELECT subject_ref FROM kasl_audit.audit_log WHERE action = 'personal-data.list'")
                    .query(String.class)
                    .single()).isEqualTo("form-submission:" + id);
        }
    }
}
