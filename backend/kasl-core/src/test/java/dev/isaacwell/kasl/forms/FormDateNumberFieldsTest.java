package dev.isaacwell.kasl.forms;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 공개 폼의 날짜·수 항목: 받는 값과 저장하는 모양, 범위, 관리자와 문의한 사람에게 보이는 값.
 */
@KaslIntegrationTest(classes = {TestApplication.class, SeminarFormConfig.class})
class FormDateNumberFieldsTest {

    private static final String SEMINAR = "/api/public/forms/" + SeminarFormConfig.SEMINAR;

    private static final String ADMIN = "/api/admin/forms/" + SeminarFormConfig.SEMINAR + "/submissions";

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private FormReplies replies;

    @Autowired
    private CapturedMails mails;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        admins.enforceRequiredDocuments();
    }

    private MockHttpServletResponse submit(Map<String, ?> changed) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("email", "visitor@example.com");
        values.put("visitDate", "2027-03-02");
        values.put("people", "1200");
        values.putAll(changed);
        return admins.newBrowser()
                .postJson(SEMINAR + "/submissions", JSON.writeValueAsString(Map.of("values", values, "consent",
                        Map.of("fourteenOrOlder", true, "collection", true, "transfer", true, "policyVersion", "1"))));
    }

    private static long submissionId() {
        return TestArticles.db()
                .sql("SELECT id FROM kasl.form_submission")
                .query(Long.class)
                .single();
    }

    private static String stored(String name) {
        return TestArticles.db()
                .sql("SELECT coalesce(field_values->>:name, '-') FROM kasl.form_submission")
                .param("name", name)
                .query(String.class)
                .single();
    }

    @Nested
    @DisplayName("submit 테스트")
    class SubmitTest {

        @Test
        @DisplayName("날짜는 낸 모양대로, 수는 앞의 0을 지워 저장하고 비운 선택 항목은 저장하지 않는다")
        void submit_validValues_areStoredNormalized() {
            // Given
            Map<String, String> values = Map.of("people", " 0012 ", "offset", "-0", "budget", "");

            // When
            int status = submit(values).getStatus();

            // Then
            assertThat(List.of(String.valueOf(status), stored("visitDate"), stored("people"), stored("offset"),
                    stored("budget")))
                    .containsExactly("201", "2027-03-02", "12", "0", "-");
        }

        @ParameterizedTest(name = "{0}={1}")
        @DisplayName("형식이나 범위에 맞지 않는 값은 그 칸의 오류로 거절하고, 고칠 방법을 알린다")
        @CsvSource(delimiter = '|', textBlock = """
                visitDate | incomplete       | 연도, 월, 일을 모두 입력해 주세요. 달력에 있는 날짜여야 합니다.
                visitDate | 2027-02-30       | 연도, 월, 일을 모두 입력해 주세요. 달력에 있는 날짜여야 합니다.
                visitDate | +12027-03-02     | 연도, 월, 일을 모두 입력해 주세요. 달력에 있는 날짜여야 합니다.
                visitDate | 2027-02-28       | 2027. 3. 1.부터 2027. 3. 31.까지의 날짜를 입력해 주세요.
                visitDate | 2027-04-01       | 2027. 3. 1.부터 2027. 3. 31.까지의 날짜를 입력해 주세요.
                people    | 0                | 1부터 1,200까지의 수를 입력해 주세요.
                people    | 1201             | 1부터 1,200까지의 수를 입력해 주세요.
                people    | 1.5              | 소수점(.)이나 빼기 기호(-)가 없는 숫자를 15자리까지 입력해 주세요.
                budget    | -1               | 소수점(.)이나 빼기 기호(-)가 없는 숫자를 15자리까지 입력해 주세요.
                budget    | 1,000            | 소수점(.)이나 빼기 기호(-)가 없는 숫자를 15자리까지 입력해 주세요.
                budget    | =1+1             | 소수점(.)이나 빼기 기호(-)가 없는 숫자를 15자리까지 입력해 주세요.
                budget    | 1234567890123456 | 소수점(.)이나 빼기 기호(-)가 없는 숫자를 15자리까지 입력해 주세요.
                offset    | -11              | -10 이상의 수를 입력해 주세요.
                offset    | --1              | 소수점(.)이 없는 숫자를 15자리까지 입력해 주세요. 빼기 기호(-)는 맨 앞에 한 번만 입력할 수 있습니다.
                """)
        void submit_unacceptableValue_isReportedOnField(String field, String value, String message) {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            JsonNode errors = browser.json(submit(Map.of(field, value)))
                    .path("errors");

            // Then
            assertThat(errors.size() + " " + errors.path(0)
                    .path("field")
                    .asString() + " "
                    + errors.path(0)
                            .path("message")
                            .asString())
                    .isEqualTo("1 values." + field + " " + message);
        }
    }

    @Nested
    @DisplayName("보기 테스트")
    class ViewTest {

        @Test
        @DisplayName("폼 정의는 날짜·수 항목의 종류와 범위를 준다")
        void describe_ranges_areGiven() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            List<String> fields = new ArrayList<>();
            for (JsonNode field : visitor.json(visitor.get(SEMINAR))
                    .get("fields")) {
                fields.add(field.get("type")
                        .asString() + " " + field.get("min") + " " + field.get("max"));
            }

            // Then
            assertThat(fields).containsExactly("EMAIL null null", "DATE \"2027-03-01\" \"2027-03-31\"",
                    "NUMBER \"1\" \"1200\"", "NUMBER null null", "NUMBER \"-10\" null");
        }

        @Test
        @DisplayName("관리자의 목록은 날짜와 수를 저장한 모양으로 주고, 화면이 읽는 표기로 바꾼다")
        void list_dateAndNumber_areGivenAsStored() {
            // Given
            submit(Map.of());
            AdminBrowser admin = admins.loginWith("form-test-seminar:VIEW");

            // When
            JsonNode values = admin.json(admin.get(ADMIN))
                    .get("items")
                    .get(0)
                    .get("listValues");

            // Then
            assertThat(List.of(values.get(0)
                    .get("value")
                    .asString(),
                    values.get(1)
                            .get("value")
                            .asString()))
                    .containsExactly("2027-03-02", "1200");
        }

        @Test
        @DisplayName("관리자의 상세는 항목의 종류를 함께 준다")
        void detail_values_haveFieldType() {
            // Given
            submit(Map.of());
            AdminBrowser admin = admins.loginWith("form-test-seminar:VIEW");

            // When
            JsonNode values = admin.json(admin.get(ADMIN + "/" + submissionId()))
                    .get("values");

            // Then
            assertThat(List.of(values.get(1)
                    .get("type")
                    .asString(),
                    values.get(2)
                            .get("type")
                            .asString()))
                    .containsExactly("DATE", "NUMBER");
        }

        @Test
        @DisplayName("문의한 사람의 화면에는 날짜를 그 언어의 표기로, 수를 쉼표를 넣어 보인다")
        void inquiry_dateAndNumber_areReadable() {
            // Given
            submit(Map.of());
            AdminBrowser admin = admins.loginWith("form-test-seminar:VIEW", "form-test-seminar:UPDATE");
            admin.perform(MockMvcRequestBuilders.put(ADMIN + "/" + submissionId() + "/reply")
                    .contentType("application/json")
                    .content("{\"body\":\"참가를 확정했습니다.\",\"version\":0,\"notifyAgain\":false}"));
            String token = mails.tokenOf(mails.lastTo("visitor@example.com"));

            // When
            List<String> shown = replies.viewByLink(token, Locale.KOREAN)
                    .values()
                    .stream()
                    .map(FormViews.InquiryValue::value)
                    .toList();

            // Then
            assertThat(shown).containsExactly("visitor@example.com", "2027. 3. 2.", "1,200");
        }
    }
}
