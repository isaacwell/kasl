package org.example.demo.contact;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.example.demo.DemoApplication;
import org.example.demo.DemoFirstHtml;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 문의 폼: 폼 정의가 프론트의 문의하기 화면이 가정한 모양인지, 그 화면의 첫 HTML이 폼 정의를 초기 데이터로 넘기는지, 제출이 접수되는지. 제출 규칙 자체(동의, 횟수 제한, 파기)는 코어가 검사한다.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
class ContactFormTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private static final String FORM_API = "/api/public/forms/contact";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        // 처리방침을 시행하기 전에는 가입·문의를 받지 않는다
        admins.enforceRequiredDocuments();
    }

    private JsonNode form(String query) {
        AdminBrowser visitor = admins.newBrowser();
        return visitor.json(visitor.get(FORM_API + query));
    }

    private static String createSubmission(boolean consent) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("name", "김민지");
        values.put("email", "visitor@example.org");
        values.put("phone", "010-0000-0000");
        values.put("topic", "partnership");
        values.put("title", "강의실 대여 문의");
        values.put("message", "강의실을 빌릴 수 있는지 궁금합니다.");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("values", values);
        body.put("consent",
                Map.of("fourteenOrOlder", true, "collection", consent, "transfer", consent, "policyVersion", "1"));
        body.put("website", "");
        return JSON.writeValueAsString(body);
    }

    @Nested
    @DisplayName("폼 정의 테스트")
    class DefinitionTest {

        @Test
        @DisplayName("항목은 이름·이메일·전화번호·문의 종류·제목·문의 내용의 순서와 종류다")
        void describe_contact_hasFieldsInScreenOrder() {
            // Given
            String query = "";

            // When
            JsonNode form = form(query);

            // Then
            List<String> fields = new ArrayList<>();
            for (JsonNode field : form.get("fields")) {
                fields.add(field.get("name")
                        .asString() + ":"
                        + field.get("type")
                                .asString()
                        + ":" + field.get("required")
                                .asBoolean()
                        + ":" + field.get("maxLength")
                                .asInt());
            }
            assertThat(fields).containsExactly("name:TEXT:true:50", "email:EMAIL:true:254", "phone:PHONE:false:20",
                    "topic:SELECT:true:200", "title:TEXT:true:100",
                    "message:MULTILINE:true:2000");
        }

        @Test
        @DisplayName("개인정보 안내는 수집 항목, 목적, 보유 기간과 다른 연락 방법을 담고 동의를 받는다. 시행한 처리방침에 국외 이전이 없으면 국외 이전은 안내하지 않는다")
        void describe_contact_hasPrivacyNotice() {
            // Given
            String query = "";

            // When
            JsonNode form = form(query);

            // Then
            assertThat(List.of(form.get("label")
                    .asString(),
                    form.get("personalItems")
                            .toString(),
                    form.get("purpose")
                            .asString(),
                    form.get("retention")
                            .asString(),
                    form.get("collectionConsentRequired")
                            .asString(),
                    String.valueOf(form.get("transfer")
                            .isNull()),
                    form.get("alternativeContact")
                            .asString()))
                    .containsExactly("문의하기", "[\"이름\",\"이메일\",\"전화번호(전화로도 답을 받고 싶을 때만)\"]",
                            "문의 확인과 답변 (입력한 이메일 주소는 개인정보가 유출됐을 때 「개인정보 보호법」 제34조에 따라 그 사실을 본인에게 알리는 데에도 사용합니다.)",
                            "1년", "true", "true",
                            "전화 02-0000-0000 (평일 9시~18시)");
        }

        @Test
        @DisplayName("문의 종류의 선택지는 제품·서비스, 제휴·협력, 채용, 그 밖의 문의다")
        void describe_contact_hasTopicOptions() {
            // Given
            String query = "";

            // When
            JsonNode topic = form(query).get("fields")
                    .get(3);

            // Then
            assertThat(topic.get("options")
                    .valueStream()
                    .map(option -> option.get("value")
                            .asString() + "="
                            + option.get("label")
                                    .asString()))
                    .containsExactly("product=제품·서비스", "partnership=제휴·협력", "recruit=채용", "etc=그 밖의 문의");
        }

        @Test
        @DisplayName("전화번호 칸에는 언제 입력하는지, 제목 칸에는 개인정보를 적지 말라는 도움말이 한국어·영어로 붙는다")
        void describe_title_hasPersonalDataHelp() {
            // Given
            List<String> queries = List.of("", "?locale=en");

            // When
            List<String> helps = new ArrayList<>();
            for (String query : queries) {
                for (JsonNode field : form(query).get("fields")) {
                    if (!field.get("help")
                            .isNull()) {
                        helps.add(field.get("name")
                                .asString() + ":"
                                + field.get("help")
                                        .asString());
                    }
                }
            }

            // Then
            assertThat(helps).containsExactly(
                    "phone:입력하면 전화로도 연락드릴 수 있습니다. 이메일로만 답을 받으려면 비워 두세요.",
                    "title:이름·연락처 같은 개인정보는 적지 마세요. 제목은 담당자가 보는 문의 목록에 그대로 보입니다.",
                    "phone:If you enter it, we may also reply by phone. Leave it empty to get the answer by email only.",
                    "title:Please do not include personal information such as your name or contact details. "
                            + "The subject is shown as is in the list of inquiries that staff see.");
        }

        @Test
        @DisplayName("영어로 요청하면 영어 문구로 준다")
        void describe_contactInEnglish_usesEnglishTexts() {
            // Given
            String query = "?locale=en";

            // When
            JsonNode form = form(query);

            // Then
            assertThat(List.of(form.get("label")
                    .asString(),
                    form.get("fields")
                            .get(0)
                            .get("label")
                            .asString()))
                    .containsExactly("Contact us", "Name");
        }
    }

    @Nested
    @DisplayName("page 테스트")
    class PageTest {

        @Test
        @DisplayName("문의하기 화면의 초기 데이터는 폼 정의의 공개 API 응답과 같다")
        void page_contact_carriesFormDefinitionAsInitialData() throws Exception {
            // Given
            JsonNode api = form("");

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .get("/contact");
            JsonNode initial = DemoFirstHtml.initialData(response.getContentAsString(StandardCharsets.UTF_8), FORM_API);

            // Then
            assertThat(initial).isNotNull()
                    .isEqualTo(api);
        }

        @Test
        @DisplayName("영어판 문의하기 화면은 locale이 붙은 주소로 영어 폼 정의를 넘긴다")
        void page_englishContact_usesLocalizedApiUrl() throws Exception {
            // Given
            String path = "/en/contact";

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .get(path);
            JsonNode initial = DemoFirstHtml.initialData(response.getContentAsString(StandardCharsets.UTF_8),
                    FORM_API + "?locale=en");

            // Then
            assertThat(initial == null
                    ? ""
                    : initial.path("label")
                            .asString())
                    .isEqualTo("Contact us");
        }
    }

    @Nested
    @DisplayName("제출 테스트")
    class SubmitTest {

        @Test
        @DisplayName("화면이 보내는 모양의 제출은 접수된다(201)")
        void submit_filledAndConsented_isReceived() {
            // Given
            String body = createSubmission(true);

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(FORM_API + "/submissions", body);

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
        }

        @Test
        @DisplayName("동의하지 않은 제출은 받지 않는다(400)")
        void submit_withoutConsent_isRejected() {
            // Given
            String body = createSubmission(false);

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(FORM_API + "/submissions", body);

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("접수한 문의는 문의 폼 메뉴의 조회 권한이 있는 관리자의 접수 목록에 문의 종류·제목과 함께 나온다")
        void submit_received_isListedForFormMenuAdmin() {
            // Given
            admins.newBrowser()
                    .postJson(FORM_API + "/submissions", createSubmission(true));
            AdminBrowser admin = admins.loginWith("form-contact:VIEW");

            // When
            JsonNode page = admin.json(admin.get("/api/admin/forms/contact/submissions"));

            // Then
            assertThat(List.of(page.get("totalItems")
                    .asString(),
                    page.get("items")
                            .get(0)
                            .get("listValues")
                            .toString()))
                    .containsExactly("1", "[{\"name\":\"topic\",\"value\":\"제휴·협력\",\"hidden\":null},"
                            + "{\"name\":\"title\",\"value\":\"강의실 대여 문의\",\"hidden\":null}]");
        }

        @Test
        @DisplayName("접수 상세의 문의 종류는 목록과 같게 선택지의 글로 나온다")
        void detail_topic_showsOptionLabel() {
            // Given
            admins.newBrowser()
                    .postJson(FORM_API + "/submissions", createSubmission(true));
            AdminBrowser admin = admins.loginWith("form-contact:VIEW");
            long id = admin.json(admin.get("/api/admin/forms/contact/submissions"))
                    .get("items")
                    .get(0)
                    .get("id")
                    .asLong();

            // When
            JsonNode detail = admin.json(admin.get("/api/admin/forms/contact/submissions/" + id));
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
            assertThat(shown).contains("topic=제휴·협력:SELECT");
        }
    }
}
