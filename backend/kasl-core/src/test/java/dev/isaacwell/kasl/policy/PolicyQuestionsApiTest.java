package dev.isaacwell.kasl.policy;

import static dev.isaacwell.kasl.policy.PolicyTestSupport.BASE;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 초안 작성 도우미의 질문과 항목 다시 만들기: 질문 목록, 답의 검사와 저장, 다음 초안의 채움, 항목의 요약값과 다시 만들기, 감사 기록.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PolicyQuestionsApiTest {

    private static final String QUESTIONS = "/api/admin/policy-questions";

    /** 위탁 항목의 제목. */
    private static final String ENTRUSTMENT = "개인정보 처리업무의 위탁에 관한 사항";

    /** 안전성 확보조치 항목의 제목. */
    private static final String SAFETY = "개인정보의 안전성 확보조치에 관한 사항";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Settings settings;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    @AfterEach
    void clearAnswers() {
        // 설정 저장소는 읽은 값을 캐시한다: DB만 비우면 다음 테스트가 앞의 답을 본다
        PolicyTestSupport.clearContacts(settings);
    }

    private AdminBrowser createSuperAdminBrowser() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    private static JsonNode view(AdminBrowser browser) {
        MockHttpServletResponse response = browser.get(QUESTIONS + "?kind=PRIVACY_POLICY");
        assertThat(response.getStatus()).as("질문 읽기 응답")
                .isEqualTo(200);
        return browser.json(response);
    }

    /** 답을 저장하고 남은 질문과 비어 있는 설정을 모두 채운다. */
    private static void saveAndFill(AdminBrowser browser, Map<String, @Nullable Object> answers, PolicyKind kind) {
        if (!answers.isEmpty()) {
            assertThat(save(browser, answers, view(browser).get("version")
                    .asLong())
                    .getStatus()).as("답 저장 응답")
                    .isEqualTo(200);
        }
        PolicyTestSupport.fillMissing(browser, kind);
    }

    private static MockHttpServletResponse save(AdminBrowser browser, Map<String, @Nullable Object> answers,
            long version) {
        Map<String, @Nullable Object> body = new LinkedHashMap<>();
        body.put("kind", "PRIVACY_POLICY");
        body.put("answers", answers);
        body.put("version", version);
        return browser.putJson(QUESTIONS, PolicyTestSupport.json(body));
    }

    private static Map<String, @Nullable Object> createAnswers() {
        Map<String, @Nullable Object> answers = new LinkedHashMap<>();
        answers.put("subcontract", fields(Map.of("choice", "none")));
        answers.put("trustees", fields(Map.of("choice", "rows", "rows", List.of(Map.of("name", "가나클라우드", "task",
                "서버 운영"), Map.of("name", "다라메일", "task", "이메일 발송")))));
        return answers;
    }

    /** 칸 이름마다의 값을 담은 답. */
    private static Map<String, Object> fields(Map<String, Object> fields) {
        return Map.of("fields", fields);
    }

    private static MockHttpServletResponse preview(AdminBrowser browser, String kind,
            Map<String, @Nullable Object> answers, boolean full) {
        Map<String, @Nullable Object> body = new LinkedHashMap<>();
        body.put("kind", kind);
        body.put("answers", answers);
        body.put("full", full);
        return browser.postJson(QUESTIONS + "/preview", PolicyTestSupport.json(body));
    }

    private static JsonNode questionOf(JsonNode view, String id) {
        for (JsonNode question : view.path("questions")) {
            if (question.get("id")
                    .asString()
                    .equals(id)) {
                return question;
            }
        }
        throw new AssertionError("질문이 없습니다: " + id);
    }

    private static List<String> ids(JsonNode view) {
        List<String> ids = new ArrayList<>();
        for (JsonNode question : view.path("questions")) {
            ids.add(question.get("id")
                    .asString());
        }
        return ids;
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

    private static JsonNode section(JsonNode sections, String heading) {
        for (JsonNode section : sections.path("sections")) {
            if (section.get("heading")
                    .asString()
                    .equals(heading)) {
                return section;
            }
        }
        throw new AssertionError("항목이 없습니다: " + heading);
    }

    private static JsonNode sections(AdminBrowser browser, JsonNode draft) {
        MockHttpServletResponse response = browser.get(BASE + "/" + draft.get("id")
                .asLong() + "/sections");
        assertThat(response.getStatus()).as("항목 읽기 응답")
                .isEqualTo(200);
        return browser.json(response);
    }

    private static MockHttpServletResponse regenerate(AdminBrowser browser, JsonNode draft, String heading,
            long lockVersion) {
        Map<String, @Nullable Object> body = new LinkedHashMap<>();
        body.put("heading", heading);
        body.put("lockVersion", lockVersion);
        return browser.postJson(BASE + "/" + draft.get("id")
                .asLong() + "/sections/regenerate", PolicyTestSupport.json(body));
    }

    @Nested
    @DisplayName("view 테스트")
    class ViewTest {

        @Test
        @DisplayName("코어만 있는 사이트에는 초안에 그 자리가 있는 질문만 묻고 회원·본인확인 질문은 묻지 않는다")
        void view_coreSite_listsApplicableQuestionsOnly() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode view = view(browser);

            // Then
            assertThat(ids(view))
                    .contains("trustees", "subcontract", "overseas-backup", "overseas-hosting", "overseas-relay",
                            "overseas-mail", "overseas-other")
                    .doesNotContain("identity-basis", "invite-basis", "identity-trustee");
        }

        @Test
        @DisplayName("이미 정해진 값(백업 보관 날수 등)은 다시 묻지 않고 함께 보인다")
        void view_coreSite_showsKnownValues() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");

            // When
            JsonNode view = view(browser);

            // Then
            assertThat(view.path("known")
                    .path("processorName")
                    .asString()).isEqualTo("데모재단");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
                성명과 직위 | "officerPhone":"02-0000-0000","officerName":"윤정호","officerTitle":"사무국장" | 윤정호 사무국장 | false
                직위만 비어 있음 | "officerPhone":"02-0000-0000","officerName":"윤정호" | 윤정호 | true
                성명 없이 부서만 있음 | "officerPhone":"02-0000-0000","officerDepartment":"사무국" | 사무국 | false
                모두 비어 있음 | "officerName":"" | null | false
                """)
        @DisplayName("보호책임자는 적은 만큼 보이고, 직위만 비었으면 직위가 빠졌다고 알린다")
        void view_officerFields_showsWhatIsEntered(String name, String fields, String officer, boolean titleMissing) {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"," + fields);

            // When
            JsonNode known = view(browser).path("known");

            // Then
            assertThat(List.of(known.path("officer")
                    .asString("null"),
                    known.path("officerTitleMissing")
                            .asBoolean()))
                    .containsExactly(officer, titleMissing);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
                부서와 연락처 | "accessDepartment":"사무국","accessContact":"02-0000-0001" | 사무국 | false
                연락처만 비어 있음 | "accessDepartment":"사무국" | 사무국 | true
                담당부서가 따로 없고 접수 부서를 비움 | "noDepartment":true | null | false
                담당부서가 있고 접수 부서를 비움 | "officerDepartment":"총무팀","officerPhone":"02-0000-0000" | null | false
                모두 비어 있음 | "officerName":"" | null | false
                """)
        @DisplayName("열람 청구 접수 부서를 비우면 담당부서가 있든 없든 보호책임자가 함께 받는 것이라 빠진 것이 아니고, 부서만 있으면 연락처가 빠졌다고 알린다")
        void view_accessFields_onlyContactOfDepartmentCanBeMissing(String name, String fields, String department,
                boolean missing) {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"," + fields);

            // When
            JsonNode known = view(browser).path("known");

            // Then
            assertThat(List.of(known.path("accessRequest")
                    .asString("null"),
                    known.path("accessContactMissing")
                            .asBoolean()))
                    .containsExactly(department, missing);
        }
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateTest {

        @Test
        @DisplayName("답을 저장하면 다음에 읽을 때 그 답이 실려 온다")
        void update_answers_areStored() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            long version = view(browser).get("version")
                    .asLong();

            // When
            MockHttpServletResponse response = save(browser, createAnswers(), version);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            JsonNode answer = null;
            for (JsonNode question : view(browser).path("questions")) {
                if (question.get("id")
                        .asString()
                        .equals("trustees")) {
                    answer = question.path("answer");
                }
            }
            assertThat(Objects.requireNonNull(answer)
                    .path("fields")
                    .path("rows")
                    .size()).isEqualTo(2);
        }

        @Test
        @DisplayName("이 사이트의 초안에 없는 질문의 답은 거부한다")
        void update_unknownQuestion_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            long version = view(browser).get("version")
                    .asLong();
            Map<String, @Nullable Object> answers = Map.of("identity-basis",
                    Map.of("fields", Map.of("choice", "consent"), "reason", "가입 조건"));

            // When
            MockHttpServletResponse response = save(browser, answers, version);

            // Then
            assertThat(errorFields(browser, response)).containsExactly("answers.identity-basis");
        }

        @Test
        @DisplayName("글이 필요한 선택지에 글이 없거나 행의 칸이 비어도 저장하고, 그 답은 일부만 답함으로 보인다")
        void update_missingTextAndCells_isIncomplete() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            long version = view(browser).get("version")
                    .asLong();
            Map<String, @Nullable Object> answers = new LinkedHashMap<>();
            answers.put("subcontract", fields(Map.of("choice", "rows")));
            answers.put("trustees", fields(Map.of("choice", "rows", "rows", List.of(Map.of("name", "가나클라우드",
                    "task", "")))));

            // When
            MockHttpServletResponse response = save(browser, answers, version);

            // Then
            JsonNode saved = browser.json(response);
            assertThat(List.of(questionOf(saved, "subcontract").get("state")
                    .asString(),
                    questionOf(saved, "trustees").get("state")
                            .asString()))
                    .containsExactly("incomplete", "incomplete");
        }

        @Test
        @DisplayName("재수탁자 질문에서 고른 업체가 수탁자 목록에서 빠지면 답을 지우지 않고 일부만 답함으로 바꿔 그 칸을 알린다")
        void update_trusteeRenamed_subcontractIsIncomplete() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            Map<String, @Nullable Object> answers = createAnswers();
            answers.put("subcontract", fields(Map.of("choice", "rows", "links", List.of(Map.of("trustee", "가나클라우드",
                    "url", "https://gana.example/subprocessors")))));
            JsonNode before = browser.json(save(browser, answers, view(browser).get("version")
                    .asLong()));

            // When
            JsonNode after = browser.json(save(browser, Map.of("trustees", Objects.requireNonNull(fields(Map.of(
                    "choice", "rows", "rows", List.of(Map.of("name", "주식회사 가나클라우드", "task", "서버 운영")))))),
                    before.get("version")
                            .asLong()));

            // Then
            assertThat(questionOf(before, "subcontract").get("state")
                    .asString()).isEqualTo("answered");
            assertThat(questionOf(after, "subcontract").get("state")
                    .asString()).isEqualTo("incomplete");
            assertThat(questionOf(after, "subcontract").get("answer")
                    .toString()).contains("가나클라우드");
        }

        @Test
        @DisplayName("수탁자가 없다고 답하면 재수탁자는 답하지 않아도 모두 답한 것이다")
        void update_noTrustees_subcontractIsAnswered() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            long version = view(browser).get("version")
                    .asLong();

            // When
            JsonNode saved = browser.json(save(browser, Map.of("trustees", fields(Map.of("choice", "none"))),
                    version));

            // Then
            assertThat(questionOf(saved, "subcontract").get("state")
                    .asString()).isEqualTo("answered");
        }

        @ParameterizedTest
        @ValueSource(strings = {"http://gana.example/list", "javascript:alert(1)", "gana.example/list",
                "https://user@gana.example/list", "https://gana.example/재수탁자 목록"})
        @DisplayName("재수탁자를 공개한 페이지의 주소는 https로 시작하는 주소만 받는다")
        void update_subcontractUrl_acceptsHttpsOnly(String url) {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            long version = view(browser).get("version")
                    .asLong();
            Map<String, @Nullable Object> answers = new LinkedHashMap<>();
            answers.put("subcontract", fields(Map.of("choice", "rows", "links", List.of(Map.of("trustee", "가나클라우드",
                    "url", url)))));

            // When
            MockHttpServletResponse response = save(browser, answers, version);

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
            assertThat(browser.json(response)
                    .toString()).contains("answers.subcontract.links[0].url", "https://로 시작하는 페이지 주소를 입력해 주세요.");
        }

        @Test
        @DisplayName("쓸 수 없는 글자(꺾쇠)가 있는 칸은 그 칸의 이름으로 거부한다")
        void update_forbiddenCharacters_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            long version = view(browser).get("version")
                    .asLong();
            Map<String, @Nullable Object> answers = Map.of("trustees", fields(Map.of("choice", "rows", "rows",
                    List.of(Map.of("name", "<가나>", "task", "서버 운영")))));

            // When
            MockHttpServletResponse response = save(browser, answers, version);

            // Then
            assertThat(errorFields(browser, response)).containsExactly("answers.trustees.rows[0].name");
        }

        @Test
        @DisplayName("화면이 읽은 뒤 다른 사람이 먼저 바꿨으면 거부한다")
        void update_staleVersion_isConflict() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            long version = view(browser).get("version")
                    .asLong();
            save(browser, createAnswers(), version);

            // When
            MockHttpServletResponse response = save(browser, Map.of("overseas-other", fields(Map.of("choice", "none"))),
                    version);

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("답의 변경은 설정 변경으로 감사 로그에 남는다")
        void update_answers_recordsSettingAudit() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            long version = view(browser).get("version")
                    .asLong();

            // When
            save(browser, createAnswers(), version);

            // Then
            assertThat(PolicyTestSupport.lastAuditDetail("setting.change")).contains("가나클라우드")
                    .contains("\"before\": null");
        }

        @Test
        @DisplayName("저장한 답은 도우미가 만드는 본문의 작성할 자리를 채우고, 답하지 않은 자리는 그대로 남는다")
        void update_answers_fillNextDraft() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            // 처리자 이름을 정해 두어 지운 문단의 이름 자리가 셈에 섞이지 않게 한다
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);
            int before = PolicyDocuments.placeholders(PolicyTestSupport.templateHtml(browser, draft));
            save(browser, createAnswers(), view(browser).get("version")
                    .asLong());

            // When
            String body = PolicyTestSupport.templateHtml(browser, draft);

            // Then
            assertThat(body).containsSubsequence("개인정보 처리업무의 수탁자와 위탁 업무", "<p>수탁자</p>", "<p>위탁 업무</p>",
                    "<td><p>가나클라우드</p></td><td><p>서버 운영</p></td>", "<td><p>다라메일</p></td><td><p>이메일 발송</p></td>")
                    .doesNotContain("재수탁자")
                    .contains("[작성 필요: ");
            assertThat(PolicyDocuments.placeholders(body)).isEqualTo(before - 3);
        }

        @Test
        @DisplayName("표에 없는 처리와 국외 이전은 답한 행마다 처리 표와 국외 이전 표의 행이 되고, 칸의 글은 이스케이프한다")
        void update_twoOtherProcessings_becomeTableRows() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);
            Map<String, @Nullable Object> answers = new LinkedHashMap<>();
            answers.put("other-processing", fields(Map.of("choice", "rows", "rows",
                    List.of(Map.of("purpose", "팩스로 고객 문의 접수", "items", "이름 & 연락처", "basis", "consent", "retention",
                            "처리 후 1년"),
                            Map.of("purpose", "영수증 발급", "items", "이름", "basis", "law", "law",
                                    "소득세법 제160조의3", "retention", "5년")))));
            answers.put("overseas-other", fields(Map.of("choice", "rows", "rows",
                    List.of(Map.of("recipient", "Example Inc.", "contact", "privacy@example.com", "country", "us",
                            "when-how", "가입할 때 전송", "scope", "other", "items", "이메일", "purpose", "이메일 발송",
                            "retention", "탈퇴 시까지", "basis", "contract", "refusal", "가입하지 않으면 이전되지 않습니다")))));
            save(browser, answers, view(browser).get("version")
                    .asLong());

            // When
            String body = PolicyTestSupport.templateHtml(browser, draft);

            // Then
            assertThat(body).contains("<tr><td><p>「개인정보 보호법」 제15조제1항제1호(동의)</p></td><td><p>팩스로 고객 문의 접수</p></td>"
                    + "<td><p>이름 &amp; 연락처</p></td><td><p>처리 후 1년</p></td></tr>"
                    + "<tr><td><p>「개인정보 보호법」 제15조제1항제2호(법령상 의무 준수: 소득세법 제160조의3)</p></td><td><p>영수증 발급</p></td>"
                    + "<td><p>이름</p></td><td><p>5년</p></td></tr></tbody></table>")
                    .contains(
                            "<td><p>Example Inc. (연락처: privacy@example.com)</p></td><td><p>미국. 이전 시기와 방법: 가입할 때 전송</p></td>"
                                    + "<td><p>이메일</p></td><td><p>이메일 발송, 보유·이용 기간: 탈퇴 시까지</p></td>")
                    .contains("<td><p>가입하지 않으면 이전되지 않습니다</p></td></tr></tbody></table>")
                    .doesNotContain("위 표 외의 처리", "이전받는 자: ");
        }
    }

    @Nested
    @DisplayName("답으로 초안 만들기(create, source=ANSWERS) 테스트")
    class CreateFromAnswersTest {

        private static MockHttpServletResponse create(AdminBrowser browser, String kind) {
            return browser.postJson(BASE, "{\"kind\":\"" + kind + "\",\"source\":\"ANSWERS\"}");
        }

        private static long draftCount() {
            return PolicyTestSupport.db()
                    .sql("SELECT count(*) FROM kasl.policy_document")
                    .query(Long.class)
                    .single();
        }

        @Test
        @DisplayName("저장한 답으로 본문을 채운 초안을 한 번에 만들고, 화면에서 채울 수 없는 곳은 작성할 자리로 남기며, 답으로 만들었다고 감사 로그에 남긴다")
        void create_savedAnswers_fillsBody() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            saveAndFill(browser, createAnswers(), PolicyKind.PRIVACY_POLICY);

            // When
            MockHttpServletResponse response = create(browser, "PRIVACY_POLICY");

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
            JsonNode draft = browser.json(response);
            assertThat(draft.get("bodyHtml")
                    .asString()).contains("가나클라우드", "[작성 필요: ");
            assertThat(draft.get("composed")
                    .asBoolean()).isTrue();
            assertThat(PolicyTestSupport.lastAuditDetail("policy.draft.create")).contains("\"source\": \"answers\"");
        }

        @Test
        @DisplayName("답으로 만든 초안의 항목은 직접 수정한 항목으로 보지 않는다")
        void create_savedAnswers_sectionsAreNotEdited() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            saveAndFill(browser, Map.of(), PolicyKind.PRIVACY_POLICY);
            JsonNode draft = browser.json(create(browser, "PRIVACY_POLICY"));

            // When
            JsonNode sections = browser.json(browser.get(BASE + "/" + draft.get("id")
                    .asLong() + "/sections"))
                    .path("sections");

            // Then
            assertThat(sections.size()).isPositive();
            assertThat(sections).noneMatch(section -> section.get("edited")
                    .asBoolean());
        }

        @Test
        @DisplayName("내부 관리계획도 답으로 만든다")
        void create_internalPlan_fillsBody() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            saveAndFill(browser, Map.of(), PolicyKind.INTERNAL_PLAN);

            // When
            JsonNode draft = browser.json(create(browser, "INTERNAL_PLAN"));

            // Then
            assertThat(draft.get("bodyHtml")
                    .asString()).contains("<h2>8. 접속기록 보관·점검</h2>", "[작성 필요: ");
        }

        @Test
        @DisplayName("그사이 다른 관리자가 초안을 만들었으면 거부하고, 그 초안과 저장한 답은 그대로 둔다")
        void create_pendingExists_isConflictAndKeepsAnswers() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateBody(browser, PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY),
                    "<p>먼저 만든 초안</p>");
            saveAndFill(browser, createAnswers(), PolicyKind.PRIVACY_POLICY);

            // When
            MockHttpServletResponse response = create(browser, "PRIVACY_POLICY");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
            assertThat(browser.json(response)
                    .get("code")
                    .asString()).isEqualTo("conflict");
            assertThat(draftCount()).isEqualTo(1);
            assertThat(view(browser).toString()).contains("가나클라우드");
        }

        @Test
        @DisplayName("답하지 않은 질문과 비어 있는 설정이 있으면 그 목록과 함께 거부하고, 초안도 감사 기록도 만들지 않는다")
        void create_unanswered_isRejectedWithMissing() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            save(browser, createAnswers(), view(browser).get("version")
                    .asLong());
            long audits = PolicyTestSupport.auditCount("policy.draft.create");

            // When
            MockHttpServletResponse response = create(browser, "PRIVACY_POLICY");

            // Then
            JsonNode problem = browser.json(response);
            assertThat(List.of(Integer.toString(response.getStatus()), problem.get("code")
                    .asString())).containsExactly("409", PolicyDraftIncompleteException.CODE);
            assertThat(problem.path("missing")
                    .path("questions")
                    .toString())
                    .contains(
                            "{\"id\":\"overseas-other\",\"kind\":\"PRIVACY_POLICY\",\"state\":\"unanswered\",\"field\":\"choice\"}")
                    .doesNotContain("\"trustees\"");
            assertThat(problem.path("missing")
                    .path("settings")
                    .toString()).isEqualTo("[\"PROCESSOR_NAME\",\"OFFICER\",\"ACCESS_NOTICE\"]");
            assertThat(draftCount()).isZero();
            assertThat(PolicyTestSupport.auditCount("policy.draft.create")).isEqualTo(audits);
        }

        @Test
        @DisplayName("내부 관리계획은 보호책임자의 성명과 연락처가 비어 있으면 그것을 설정에서 채울 값으로 알린다")
        void create_internalPlanWithoutOfficer_listsSettings() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");
            Map<String, @Nullable Object> body = new LinkedHashMap<>();
            body.put("kind", "INTERNAL_PLAN");
            body.put("answers", Map.of("plan-solo", fields(Map.of("choice", "team"))));
            body.put("version", view(browser).get("version")
                    .asLong());
            browser.putJson(QUESTIONS, PolicyTestSupport.json(body));
            PolicyTestSupport.fillAnswers(browser, PolicyKind.INTERNAL_PLAN);

            // When
            MockHttpServletResponse response = create(browser, "INTERNAL_PLAN");

            // Then
            assertThat(browser.json(response)
                    .path("missing")
                    .toString()).isEqualTo(
                            "{\"questions\":[],\"settings\":[\"OFFICER_CONTACT\",\"OFFICER_NAME\"]}");
        }

        @Test
        @DisplayName("일부만 답한 되풀이 목록은 첫 빈 칸의 이름을 주고, 근거를 법령으로 고른 행은 법령 이름도 채워야 한다")
        void missing_partialRows_givesFirstEmptyCell() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            Map<String, @Nullable Object> answers = createAnswers();
            answers.put("trustees", fields(Map.of("choice", "rows", "rows",
                    List.of(Map.of("name", "가나클라우드", "task", "서버 운영"), Map.of("name", "다라메일")))));
            answers.put("other-processing", fields(Map.of("choice", "rows", "rows",
                    List.of(Map.of("purpose", "행사 안내", "items", "연락처", "basis", "law", "retention", "1년")))));
            saveAndFillExcept(browser, answers);

            // When
            JsonNode missing = browser.json(browser.get(QUESTIONS + "/missing?kind=PRIVACY_POLICY"));

            // Then
            assertThat(missing.toString()).isEqualTo("{\"questions\":["
                    + "{\"id\":\"other-processing\",\"kind\":\"PRIVACY_POLICY\",\"state\":\"incomplete\",\"field\":\"rows[0].law\"},"
                    + "{\"id\":\"trustees\",\"kind\":\"PRIVACY_POLICY\",\"state\":\"incomplete\",\"field\":\"rows[1].task\"}],\"settings\":[]}");
        }

        /** 모두 채운 뒤 이 답들로 되돌린다. */
        private static void saveAndFillExcept(AdminBrowser browser, Map<String, @Nullable Object> answers) {
            PolicyTestSupport.fillMissing(browser, PolicyKind.PRIVACY_POLICY);
            MockHttpServletResponse response = save(browser, answers, view(browser).get("version")
                    .asLong());
            assertThat(response.getStatus()).as("답 저장 응답 %s", browser.json(response))
                    .isEqualTo(200);
        }

        @Test
        @DisplayName("답하지 않은 질문이 있으면 초안에 넣지도 않고, 초안의 본문과 버전을 그대로 둔다")
        void compose_unanswered_isRejectedAndKeepsDraft() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.INTERNAL_PLAN), "<p>직접 쓴 본문</p>");
            String url = BASE + "/" + draft.get("id")
                    .asLong();

            // When
            MockHttpServletResponse response = browser.postJson(url + "/compose",
                    "{\"lockVersion\":" + draft.get("lockVersion")
                            .asLong() + "}");

            // Then
            assertThat(browser.json(response)
                    .get("code")
                    .asString()).isEqualTo(PolicyDraftIncompleteException.CODE);
            JsonNode after = browser.json(browser.get(url));
            assertThat(List.of(after.get("bodyHtml")
                    .asString(),
                    after.get("lockVersion")
                            .asString()))
                    .containsExactly("<p>직접 쓴 본문</p>", draft.get("lockVersion")
                            .asString());
        }

        @Test
        @DisplayName("답만 저장하면 초안을 만들지 않는다")
        void update_answersOnly_createsNoDraft() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            save(browser, createAnswers(), view(browser).get("version")
                    .asLong());

            // Then
            assertThat(draftCount()).isZero();
        }
    }

    @Nested
    @DisplayName("preview 테스트")
    class PreviewTest {

        @Test
        @DisplayName("미리보기는 보낸 답으로 문장을 만들 뿐 저장하지 않는다")
        void preview_answers_areNotStored() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            long version = view(browser).get("version")
                    .asLong();

            // When
            MockHttpServletResponse response = preview(browser, "PRIVACY_POLICY", createAnswers(), false);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(view(browser).get("version")
                    .asLong()).isEqualTo(version);
        }

        @Test
        @DisplayName("재수탁자를 공개한 페이지의 링크는 정화한 처리방침과 내부 관리계획의 초안에 남는다")
        void preview_subcontractLink_survivesCleaner() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            Map<String, @Nullable Object> answers = createAnswers();
            answers.put("subcontract", fields(Map.of("choice", "rows", "links", List.of(Map.of("trustee", "가나클라우드",
                    "url", "https://gana.example/subprocessors")))));

            // When
            String privacy = browser.json(preview(browser, "PRIVACY_POLICY", answers, true))
                    .get("html")
                    .asString();
            String plan = browser.json(preview(browser, "INTERNAL_PLAN", Map.of("trustees", Objects.requireNonNull(
                    answers.get("trustees")), "subcontract", Objects.requireNonNull(answers.get("subcontract"))),
                    true))
                    .get("html")
                    .asString();

            // Then
            assertThat(List.of(privacy, plan)).allSatisfy(html -> assertThat(html).contains(
                    "<a href=\"https://gana.example/subprocessors\">가나클라우드의 재수탁자 목록</a>", "목록에 적힌 업무"));
        }

        @Test
        @DisplayName("답하지 않은 2호는 빈 칸을 [작성 필요: 칸 이름]으로 보이고 빈 칸의 이름을 돌려준다")
        void preview_partialPlanItem_showsMissing() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            Map<String, @Nullable Object> answers = new LinkedHashMap<>();
            answers.put("plan-agency", fields(Map.of("choice", "none")));
            answers.put("plan-2", fields(Map.of()));

            // When
            JsonNode preview = browser.json(preview(browser, "INTERNAL_PLAN", answers, false));

            // Then
            JsonNode item = questionOf(preview, "plan-2");
            assertThat(item.path("missing")
                    .toString()).isEqualTo("[\"basis\"]");
            assertThat(item.path("paragraphs")
                    .toString()).contains("[작성 필요: ");
        }

        @Test
        @DisplayName("전체 미리보기는 보낸 답을 넣은 문서 전체의 초안을 돌려준다")
        void preview_full_returnsWholeDraft() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            Map<String, @Nullable Object> answers = new LinkedHashMap<>();
            answers.put("plan-solo", fields(Map.of("choice", "solo")));
            answers.put("plan-11", fields(Map.of("server", "own-room")));

            // When
            JsonNode preview = browser.json(preview(browser, "INTERNAL_PLAN", answers, true));

            // Then
            assertThat(preview.get("html")
                    .asString()).contains("대표자 한 사람이 개인정보 보호책임자와 개인정보취급자를 겸한다.")
                    .contains("<p>홈페이지 서버는 자체 전산실에 두고");
        }

        @Test
        @DisplayName("최고관리자가 아니면 미리보기를 쓸 수 없다")
        void preview_admin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = preview(browser, "PRIVACY_POLICY", createAnswers(), false);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("sections 테스트")
    class SectionsTest {

        @Test
        @DisplayName("도우미로 채운 초안의 항목은 직접 고치지 않았고 다시 만들어도 달라지지 않는다")
        void sections_freshDraft_notEditedNorDiffering() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createComposed(browser, PolicyKind.PRIVACY_POLICY);

            // When
            JsonNode sections = sections(browser, draft);

            // Then
            assertThat(sections.path("sections")
                    .size()).isGreaterThan(10);
            for (JsonNode section : sections.path("sections")) {
                assertThat(section.get("edited")
                        .asBoolean()).as(section.get("heading")
                                .asString())
                        .isFalse();
                assertThat(section.get("differs")
                        .asBoolean()).isFalse();
            }
        }

        @Test
        @DisplayName("답을 저장한 뒤에는 그 항목이 다시 만들면 달라지는 항목으로 보인다")
        void sections_afterAnswers_marksDiffering() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createComposed(browser, PolicyKind.PRIVACY_POLICY);
            save(browser, createAnswers(), view(browser).get("version")
                    .asLong());

            // When
            JsonNode entrustment = section(sections(browser, draft), ENTRUSTMENT);

            // Then
            assertThat(entrustment.get("differs")
                    .asBoolean()).isTrue();
            assertThat(entrustment.get("regeneratedHtml")
                    .asString()).contains("가나클라우드");
        }

        @Test
        @DisplayName("직접 수정한 항목은 고친 것으로 보인다")
        void sections_editedSection_marksEdited() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createComposed(browser, PolicyKind.PRIVACY_POLICY);
            String body = draft.get("bodyHtml")
                    .asString()
                    .replace("물리적 조치", "물리적인 조치");
            PolicyTestSupport.updateBody(browser, draft, body);

            // When
            JsonNode safety = section(sections(browser, draft), SAFETY);

            // Then
            assertThat(safety.get("edited")
                    .asBoolean()).isTrue();
        }

        @Test
        @DisplayName("직전 버전을 복사한 초안에서는 그 버전에서 직접 수정한 항목만 고친 것으로 보인다")
        void sections_copiedDraft_keepsEditedMarks() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode first = PolicyTestSupport.createComposed(browser, PolicyKind.PRIVACY_POLICY);
            String filled = first.get("bodyHtml")
                    .asString()
                    .replaceAll("\\[작성 필요: [^\\]]*\\]", "채움")
                    .replace("물리적 조치", "물리적인 조치");
            JsonNode saved = PolicyTestSupport.updateBody(browser, first, filled);
            PolicyTestSupport.enforce(browser, saved, PolicyTestSupport.TODAY);
            JsonNode copy = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // When
            JsonNode sections = sections(browser, copy);

            // Then
            assertThat(List.of(section(sections, SAFETY).get("edited")
                    .asBoolean(),
                    section(sections, "가명정보 처리에 관한 사항").get("edited")
                            .asBoolean()))
                    .containsExactly(true, false);
        }
    }

    @Nested
    @DisplayName("regenerateSection 테스트")
    class RegenerateSectionTest {

        @Test
        @DisplayName("그 항목만 지금의 답으로 바꾸고 다른 항목에 고친 내용은 그대로 둔다")
        void regenerateSection_onlyThatSection_keepsOtherEdits() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createComposed(browser, PolicyKind.PRIVACY_POLICY);
            String edited = draft.get("bodyHtml")
                    .asString()
                    .replace("가명정보를 처리하지 않습니다", "가명정보를 처리하지 않습니다(직접 고침)");
            JsonNode saved = PolicyTestSupport.updateBody(browser, draft, edited);
            Map<String, @Nullable Object> answers = createAnswers();
            answers.put("other-processing", fields(Map.of("choice", "rows", "rows", List.of(Map.of("purpose", "행사 안내",
                    "items", "연락처", "basis", "consent", "retention", "1년")))));
            save(browser, answers, view(browser).get("version")
                    .asLong());

            // When
            MockHttpServletResponse response = regenerate(browser, draft, ENTRUSTMENT, saved.get("lockVersion")
                    .asLong());

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(browser.json(response)
                    .get("bodyHtml")
                    .asString()).contains("가나클라우드")
                    .contains("(직접 고침)")
                    .doesNotContain("행사 안내");
        }

        @Test
        @DisplayName("다시 만든 항목은 그 뒤로 직접 수정한 항목으로 보이지 않고, 감사 로그에 항목 제목이 남는다")
        void regenerateSection_recordsAuditAndHash() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createComposed(browser, PolicyKind.PRIVACY_POLICY);
            save(browser, createAnswers(), view(browser).get("version")
                    .asLong());

            // When
            regenerate(browser, draft, SAFETY, draft.get("lockVersion")
                    .asLong());

            // Then
            JsonNode safety = section(sections(browser, draft), SAFETY);
            assertThat(safety.get("edited")
                    .asBoolean()).isFalse();
            assertThat(PolicyTestSupport.lastAuditDetail("policy.draft.section-regenerate")).contains(SAFETY);
        }

        @Test
        @DisplayName("화면이 읽은 뒤 다른 사람이 먼저 고쳤으면 거부한다")
        void regenerateSection_staleLockVersion_isConflict() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createComposed(browser, PolicyKind.PRIVACY_POLICY);
            PolicyTestSupport.updateBody(browser, draft, draft.get("bodyHtml")
                    .asString());

            // When
            MockHttpServletResponse response = regenerate(browser, draft, SAFETY, draft.get("lockVersion")
                    .asLong());

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("본문에 그 제목의 항목이 없으면 거부한다")
        void regenerateSection_missingHeading_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createComposed(browser, PolicyKind.PRIVACY_POLICY);

            // When
            MockHttpServletResponse response = regenerate(browser, draft, "없는 항목", draft.get("lockVersion")
                    .asLong());

            // Then
            assertThat(errorFields(browser, response)).containsExactly("heading");
        }
    }
}
