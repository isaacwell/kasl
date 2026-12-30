package dev.isaacwell.kasl.forms;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.policy.PolicyAnswer;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PolicyTestSupport;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestForms;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 공개 폼의 국외 이전 안내와 동의: 시행 중인 처리방침에 고정한 답이 폼마다 안내와 동의를 정한다(개인정보 보호법 제28조의8). 영어를 켠 사이트다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = {
        "kasl.frontend.manifest=classpath:fixtures/first-html/kasl-manifest.json", "kasl.i18n.locales=ko,en"})
class FormOverseasTransferTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private PolicyDocuments documents;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    /** 해외 업체 한 곳. 나라는 직접 입력이고 영어 글도 있다. */
    private static Map<String, String> recipient(String name) {
        Map<String, String> row = new LinkedHashMap<>();
        row.put("recipient", name);
        row.put("contact", "privacy@example.com");
        row.put("country", "other");
        row.put("country-text", "미국과 유럽");
        row.put("country-text-en", "United States and Europe");
        row.put("retention", "60일");
        row.put("retention-en", "60 days");
        return row;
    }

    private static PolicyAnswer rows(Map<String, String> row) {
        return PolicyAnswer.of(Map.of("choice", "rows", "rows", List.of(row)));
    }

    /** 백업은 국내이고 접속기록만 해외. */
    private static PolicyAnswer recordsOnly() {
        Map<String, String> row = recipient("Example Records");
        row.keySet()
                .removeIf(column -> column.endsWith("-en"));
        return PolicyAnswer.of(Map.of("choice", "none", "records", "rows", "record-rows", List.of(row)));
    }

    /** 이 답과, 나머지 질문은 "아니요"로 처리방침의 첫 버전을 시행한다. */
    private void enforce(Map<String, PolicyAnswer> answers) {
        AdminBrowser browser = admins.loginAsSuperAdmin()
                .reauthenticate();
        // 백업의 두 선택 가운데 하나만 주면 덜 답한 것이 된다
        Map<String, PolicyAnswer> all = new HashMap<>(answers);
        PolicyAnswer backup = all.get("overseas-backup");
        if (backup != null && !backup.fields()
                .containsKey("records")) {
            Map<String, Object> fields = new HashMap<>(backup.fields());
            fields.put("records", "none");
            all.put("overseas-backup", PolicyAnswer.of(fields));
        }
        PolicyTestSupport.answerOverseas(browser, all);
        admins.enforceRequiredDocuments();
    }

    private JsonNode describe(String form, String language) {
        AdminBrowser visitor = admins.newBrowser();
        return visitor.json(visitor.get("/api/public/forms/" + form + "?locale=" + language));
    }

    private static Map<String, Object> values() {
        return Map.of("name", "김가상", "email", "visitor@example.com", "message", "견학 일정을 문의합니다.");
    }

    private MockHttpServletResponse submit(String form, @Nullable Map<String, Object> consent, String language) {
        Map<String, Object> body = new HashMap<>();
        body.put("values", form.equals(TestForms.CONSULT)
                ? Map.of("name", "박가상", "request", "대관 견적을 받고 싶습니다.")
                : values());
        if (consent != null) {
            body.put("consent", consent);
        }
        return admins.newBrowser()
                .postJson("/api/public/forms/" + form + "/submissions?locale=" + language,
                        JSON.writeValueAsString(body));
    }

    private static Map<String, Object> consent(boolean transfer, String policyVersion) {
        return Map.of("fourteenOrOlder", true, "collection", true, "transfer", transfer, "policyVersion",
                policyVersion);
    }

    /** 마지막 제출이 동의한 글. */
    private static String lastConsentText() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource())
                .sql("SELECT consent_text FROM kasl.form_submission ORDER BY id DESC LIMIT 1")
                .query(String.class)
                .single();
    }

    @Nested
    @DisplayName("describe 테스트")
    class DescribeTest {

        @ParameterizedTest(name = "{0}")
        @CsvSource({"없음,,", "백업,overseas-backup,test-inquiry test-question test-consult",
                "서버,overseas-hosting,test-inquiry test-question test-consult",
                "접속 중계,overseas-relay,test-inquiry test-question test-consult", "이메일,overseas-mail,test-question"})
        @DisplayName("시행한 처리방침의 답에 따라 이전이 닿는 폼에만 국외 이전을 안내한다: 이메일은 답변하는 폼에만 닿는다")
        void describe_enforcedAnswer_decidesNotice(String name, @Nullable String question, @Nullable String expected) {
            // Given
            enforce(question == null ? Map.of() : Map.of(question, rows(recipient("Example Inc."))));

            // When
            List<String> noticed = new ArrayList<>();
            for (String form : List.of(TestForms.INQUIRY, TestForms.QUESTION, TestForms.CONSULT)) {
                if (!describe(form, "ko").get("transfer")
                        .isNull()) {
                    noticed.add(form);
                }
            }

            // Then
            assertThat(String.join(" ", noticed)).isEqualTo(expected == null ? "" : expected);
        }

        @Test
        @DisplayName("접속기록만 해외로 보내면 어느 폼에도 국외 이전을 안내하지 않는다: 폼으로 받은 정보가 들어 있지 않다")
        void describe_recordsOnly_hasNoNotice() {
            // Given
            enforce(Map.of("overseas-backup", recordsOnly()));

            // When
            JsonNode form = describe(TestForms.INQUIRY, "ko");

            // Then
            assertThat(form.get("transfer")
                    .isNull()).isTrue();
        }

        @Test
        @DisplayName("동의를 받는 폼의 안내는 법 제28조의8 ②의 다섯 사항을 모두 담고, 보내는 정보는 그 폼의 항목이며, 거부하면 쓸 다른 연락 방법을 알린다")
        void describe_consentForm_writesFiveMatters() {
            // Given
            enforce(Map.of("overseas-backup", rows(recipient("Example Inc."))));

            // When
            JsonNode transfer = describe(TestForms.INQUIRY, "ko").get("transfer");

            // Then
            assertThat(transfer.toString()).isEqualTo("{\"consentRequired\":true,\"items\":[{"
                    + "\"recipient\":\"Example Inc.\",\"contact\":\"privacy@example.com\",\"country\":\"미국과 유럽\","
                    + "\"sentItems\":\"이 양식에 입력한 내용(이름, 이메일, 전화번호)\",\"whenHow\":\"정기 백업 때 네트워크로 전송\","
                    + "\"purpose\":\"재해나 사고에 대비한 백업 파일의 보관\",\"retention\":\"60일\"}],"
                    + "\"refusal\":\"개인정보의 국외 이전에 동의하지 않으면 이 양식으로 보낼 수 없습니다. 대신 다음 방법으로 연락하실 수 있습니다. "
                    + "전화 02-000-0000으로도 문의할 수 있습니다.\"}");
        }

        @Test
        @DisplayName("근거가 계약인 폼은 동의를 받지 않고 안내하며, 거부하는 방법은 처리방침에 직접 적은 글이 있으면 그 글이다")
        void describe_contractForm_noticesWithoutConsent() {
            // Given
            Map<String, String> relay = recipient("Example Edge");
            relay.put("refusal", "전화로 상담할 수 있습니다.");
            relay.put("refusal-en", "You can call us instead.");
            enforce(Map.of("overseas-backup", rows(recipient("Example Inc.")), "overseas-relay", rows(relay)));

            // When
            JsonNode transfer = describe(TestForms.CONSULT, "ko").get("transfer");

            // Then
            assertThat(List.of(transfer.get("consentRequired")
                    .asString(),
                    transfer.get("items")
                            .size(),
                    transfer.get("refusal")
                            .asString()))
                    .containsExactly("false", 2, "전화로 상담할 수 있습니다.");
        }

        @Test
        @DisplayName("영어 화면의 안내는 영어다: 정해 둔 문장은 문구 사전의 영어, 관리자가 적은 나라와 기간은 함께 적은 영어")
        void describe_english_isWrittenInEnglish() {
            // Given
            enforce(Map.of("overseas-mail", rows(recipient("Example Mail"))));

            // When
            JsonNode item = describe(TestForms.QUESTION, "en").get("transfer")
                    .get("items")
                    .get(0);

            // Then
            assertThat(List.of(item.get("country")
                    .asString(),
                    item.get("retention")
                            .asString(),
                    item.get("purpose")
                            .asString(),
                    item.get("whenHow")
                            .asString()))
                    .containsExactly("United States and Europe", "60 days", "Sending email",
                            "Sent over the network each time an email is sent");
            assertThat(item.get("sentItems")
                    .asString()).startsWith("The address that receives the notice of our reply (");
        }

        @Test
        @DisplayName("시행한 뒤에 답을 바꿔도 새 버전을 시행할 때까지 폼은 시행 중인 버전의 안내를 쓴다")
        void describe_answerChangedAfterEnforcement_keepsEnforced() {
            // Given
            enforce(Map.of());
            PolicyTestSupport.answerOverseas(admins.loginAsSuperAdmin()
                    .reauthenticate(), Map.of("overseas-relay", rows(recipient("Example Edge"))));

            // When
            JsonNode form = describe(TestForms.INQUIRY, "ko");

            // Then
            assertThat(form.get("transfer")
                    .isNull()).isTrue();
        }
    }

    @Nested
    @DisplayName("submit 테스트")
    class SubmitTest {

        @Test
        @DisplayName("이전이 닿는 동의 폼은 국외 이전에 동의하지 않으면 400이고 다른 연락 방법을 안내하며, 동의하면 받는다")
        void submit_consentForm_requiresTransferConsent() {
            // Given
            enforce(Map.of("overseas-relay", rows(recipient("Example Edge"))));

            // When
            MockHttpServletResponse refused = submit(TestForms.INQUIRY, consent(false, "1"), "ko");
            MockHttpServletResponse agreed = submit(TestForms.INQUIRY, consent(true, "1"), "ko");

            // Then
            JsonNode error = admins.newBrowser()
                    .json(refused)
                    .get("errors")
                    .get(0);
            assertThat(List.of(refused.getStatus(), error.get("field")
                    .asString(), agreed.getStatus())).containsExactly(400, "consent.transfer", 201);
            assertThat(error.get("message")
                    .asString()).contains("02-000-0000");
        }

        @Test
        @DisplayName("동의한 글로 방문자에게 보인 안내를 그 언어로 남기고, 이전이 닿지 않는 폼에는 국외 이전 동의를 남기지 않는다")
        void submit_consentText_recordsWhatVisitorRead() {
            // Given
            enforce(Map.of("overseas-mail", rows(recipient("Example Mail"))));

            // When
            submit(TestForms.QUESTION, consent(true, "1"), "en");
            String reached = lastConsentText();
            submit(TestForms.INQUIRY, consent(false, "1"), "ko");
            String notReached = lastConsentText();

            // Then
            assertThat(reached).contains("[Overseas transfer] Recipient: Example Mail (privacy@example.com)",
                    "Country: United States and Europe", "Retention period by the recipient: 60 days",
                    "If you do not agree to the overseas transfer");
            assertThat(notReached).startsWith("[만 14세 이상 확인]")
                    .contains("[수집·이용 동의]")
                    .doesNotContain("국외");
        }

        @Test
        @DisplayName("폼을 연 사이 처리방침의 새 버전이 시행되면 동의를 받는 폼은 409로 다시 동의받게 하고, 새 버전을 읽고 동의하면 받는다")
        void submit_policyChangedMeanwhile_asksAgain() {
            // Given
            enforce(Map.of());
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            PolicyTestSupport.answerOverseas(browser, Map.of("overseas-relay", rows(recipient("Example Edge"))));
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, "<p>국외 이전을 더한 새 버전</p>",
                    LocalDate.of(2026, 1, 8));
            String scheduled = describe(TestForms.INQUIRY, "ko").get("transfer")
                    .toString();
            clock.advance(Duration.ofDays(8));
            documents.enforceDue();

            // When
            MockHttpServletResponse stale = submit(TestForms.INQUIRY, consent(false, "1"), "ko");
            MockHttpServletResponse contract = submit(TestForms.CONSULT, null, "ko");
            MockHttpServletResponse fresh = submit(TestForms.INQUIRY, consent(true, "2"), "ko");

            // Then
            assertThat(scheduled).as("예고 중에는 아직 앞 버전의 안내")
                    .isEqualTo("null");
            assertThat(List.of(stale.getStatus(), contract.getStatus(), fresh.getStatus())).containsExactly(409, 201,
                    201);
            assertThat(admins.newBrowser()
                    .json(stale)
                    .get("code")
                    .asString()).isEqualTo("privacy-policy-changed");
        }

        @Test
        @DisplayName("동의한 처리방침의 버전을 보내지 않은 제출도 어느 안내에 동의했는지 알 수 없어 거부한다")
        void submit_withoutPolicyVersion_isRejected() {
            // Given
            enforce(Map.of());

            // When
            MockHttpServletResponse response = submit(TestForms.INQUIRY,
                    Map.of("fourteenOrOlder", true, "collection", true, "transfer", false),
                    "ko");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }
    }
}
