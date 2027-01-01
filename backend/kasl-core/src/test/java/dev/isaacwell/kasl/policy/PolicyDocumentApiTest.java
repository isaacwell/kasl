package dev.isaacwell.kasl.policy;

import static dev.isaacwell.kasl.policy.PolicyTestSupport.BASE;
import static dev.isaacwell.kasl.policy.PolicyTestSupport.TODAY;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.policy.internal.PolicyChecklist;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingSettingKeys;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingStart;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 처리방침·내부 관리계획의 관리 API: 초안의 빈 템플릿, 편집과 정화, 시행 거부 조건({@code [작성 필요]} 자리, 예고 일수, 승인 기록), 예약 시행, 권한, 감사 기록.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PolicyDocumentApiTest {

    private static final String FILLED = "<h2>처리 목적</h2><p>문의에 답하기 위해 처리합니다.</p>";

    private static final String REVISED = "<h2>처리 목적</h2><p>문의와 행사 신청을 처리합니다.</p>";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private PolicyDocuments documents;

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
    void clearContacts() {
        PolicyTestSupport.clearContacts(settings);
    }

    private AdminBrowser createSuperAdminBrowser() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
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

    private static long id(JsonNode document) {
        return document.get("id")
                .asLong();
    }

    @Nested
    @DisplayName("create 테스트")
    class CreateTest {

        @Test
        @DisplayName("처음 만드는 초안은 빈 본문으로 시작하고, 본문은 편집기의 초안 작성 도우미로 채운다")
        void create_firstDraft_isBlank() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(List.of(draft.get("bodyHtml")
                    .asString(),
                    draft.get("composed")
                            .asBoolean(),
                    PolicyTestSupport.lastAuditDetail("policy.draft.create")
                            .contains("\"source\": \"blank\"")))
                    .containsExactly("", false, true);
        }

        @Test
        @DisplayName("빈 본문은 시행할 수 없다")
        void enforce_blankDraft_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforce(browser, draft, TODAY);

            // Then
            assertThat(errorFields(browser, response)).contains("bodyHtml");
        }

        @Test
        @DisplayName("도우미로 채우면 본문이 바뀌고 감사 로그에 남는다")
        void compose_blankDraft_fillsBodyAndRecordsAudit() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);
            PolicyTestSupport.fillMissing(browser, PolicyKind.PRIVACY_POLICY);

            // When
            JsonNode composed = PolicyTestSupport.compose(browser, draft);

            // Then
            assertThat(List.of(composed.get("bodyHtml")
                    .asString()
                    .startsWith("<p>데모재단은 "),
                    composed.get("composed")
                            .asBoolean(),
                    PolicyTestSupport.lastAuditDetail("policy.draft.compose")
                            .contains("\"replaced\": false")))
                    .containsExactly(true, true, true);
        }

        @Test
        @DisplayName("화면이 읽은 뒤 다른 사람이 먼저 고쳤으면 도우미로 채우지 않는다")
        void compose_staleLockVersion_isConflict() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);
            PolicyTestSupport.fillMissing(browser, PolicyKind.PRIVACY_POLICY);
            PolicyTestSupport.updateBody(browser, draft, "<p>먼저 고친 본문</p>");

            // When
            MockHttpServletResponse response = browser.postJson(BASE + "/" + id(draft) + "/compose",
                    "{\"lockVersion\":" + draft.get("lockVersion")
                            .asLong() + "}");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .get("code")
                    .asString())).containsExactly("409", "conflict");
        }

        @Test
        @DisplayName("빈 화면으로 시작하면 시행 중인 버전이 있어도 빈 본문이다")
        void create_blankAfterCurrent_isBlank() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);

            // When
            MockHttpServletResponse response = browser.postJson(BASE,
                    "{\"kind\":\"PRIVACY_POLICY\",\"source\":\"BLANK\"}");

            // Then
            assertThat(browser.json(response)
                    .get("bodyHtml")
                    .asString()).isEmpty();
        }

        @Test
        @DisplayName("처리자 이름이 정해지지 않았으면 도우미가 만드는 본문은 운영 주체의 종류에 맞는 이름 자리(영리면 상호)로 시작하는 서문부터 쓴다")
        void create_firstPrivacyPolicy_startsWithIntroduction() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(PolicyTestSupport.templateHtml(browser, draft)).startsWith("<p>[작성 필요: 개인정보처리자의 이름(상호)]");
        }

        @Test
        @DisplayName("사이트 설정에 처리자 이름이 있으면 서문과 본문의 처리자 자리에 그 이름이 조사에 맞게 들어간다")
        void create_withProcessorName_usesName() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");

            // When
            JsonNode draft = PolicyTestSupport.createComposed(browser, PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(draft.get("bodyHtml")
                    .asString()).startsWith("<p>데모재단은 ")
                    .doesNotContain("개인정보처리자의 이름");
        }

        @Test
        @DisplayName("도우미로 채운 처리방침의 첫 초안에는 표준지침 제19조의 변경, 열람청구 부서, 권익침해 구제방법이 들어 있다")
        void create_firstPrivacyPolicy_hasRequiredSections() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode draft = PolicyTestSupport.createComposed(browser, PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(draft.get("bodyHtml")
                    .asString()).contains("<h2>개인정보 처리방침의 변경에 관한 사항</h2>",
                            "개인정보의 열람청구를 접수·처리하는 부서: 따로 두지 않고 아래",
                            "<h2>정보주체의 권익침해에 대한 구제방법</h2>");
        }

        @Test
        @DisplayName("도우미로 채운 처리방침의 첫 초안은 처리 근거·목적·항목·보유 기간을 한 표로 적는 통합형이고, 표는 정화를 거쳐도 표 제목과 제목 칸이 남는다")
        void create_firstPrivacyPolicy_hasIntegratedTable() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode draft = PolicyTestSupport.createComposed(browser, PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(draft.get("bodyHtml")
                    .asString()).contains("처리하는 개인정보의 법적 근거, 목적, 항목과 보유 기간</span></caption>",
                            "<th><p>법적 근거</p></th>");
        }

        @Test
        @DisplayName("모두 답해도 화면에서 채울 수 없는 자리는 초안에 남아 그대로는 시행할 수 없다")
        void create_firstPrivacyPolicy_hasPlaceholders() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode draft = PolicyTestSupport.createComposed(browser, PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(draft.get("placeholders")
                    .asInt()).isPositive();
        }

        @Test
        @DisplayName("답하기 전에 도우미가 만드는 내부 관리계획의 본문에는 운영 주체의 이름을 넣으면 18개 호의 작성할 자리 15곳(답하지 않은 질문과 채우지 않은 설정의 자리)만 남는다")
        void create_firstInternalPlan_hasFifteenPlaceholders() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.INTERNAL_PLAN);

            // Then
            assertThat(PolicyDocuments.placeholders(PolicyTestSupport.templateHtml(browser, draft))).isEqualTo(15);
        }

        @Test
        @DisplayName("답하기 전에 도우미가 만드는 내부 관리계획의 본문은 호의 번호와 제목 아래에 KASL이 하는 조치와 답하지 않은 질문의 자리를 둔다")
        void create_firstInternalPlan_hasNumberedSectionsWithMeasures() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.INTERNAL_PLAN);

            // Then
            assertThat(PolicyTestSupport.templateHtml(browser, draft)).contains(
                    "<h2>8. 접속기록 보관·점검</h2><p>접속기록(식별자, 접속일시, 접속지, 처리한 정보주체, 수행업무)을 3년 보관",
                    "<p>[작성 필요: 홈페이지의 서버 운영이나 유지보수를 외부 업체에 맡겼는지");
        }

        @Test
        @DisplayName("초안에는 그때의 설정 요약이 함께 저장된다")
        void create_draft_storesFacts() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // Then
            List<String> facts = new ArrayList<>();
            for (JsonNode fact : draft.get("facts")) {
                facts.add(fact.get("key")
                        .asString() + "="
                        + fact.get("value")
                                .asString());
            }
            assertThat(facts).contains("retention.audit-log=P3Y", "form.test-inquiry.retention=P1Y");
        }

        @Test
        @DisplayName("진행 중인 버전이 있으면 초안을 또 만들 수 없다")
        void create_whenDraftExists_isConflict() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // When
            MockHttpServletResponse response = browser.postJson(BASE, "{\"kind\":\"PRIVACY_POLICY\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("시행 중인 버전이 있으면 새 초안은 그 본문을 복사한 다음 버전이다")
        void create_afterCurrent_copiesCurrentBody() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);

            // When
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(List.of(draft.get("version")
                    .asString(),
                    draft.get("bodyHtml")
                            .asString()))
                    .containsExactly("2", FILLED);
        }

        @Test
        @DisplayName("초안 생성을 감사 로그에 남긴다")
        void create_draft_recordsAudit() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            PolicyTestSupport.createDraft(browser, PolicyKind.INTERNAL_PLAN);

            // Then
            assertThat(PolicyTestSupport.auditCount("policy.draft.create")).isEqualTo(1);
        }

        @Test
        @DisplayName("최고관리자가 아니면 초안을 만들 수 없다")
        void create_byOtherRole_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.postJson(BASE, "{\"kind\":\"PRIVACY_POLICY\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateTest {

        @Test
        @DisplayName("본문은 정화해서 저장한다: 스크립트와 이벤트 속성은 남지 않는다")
        void update_scriptInBody_isRemoved() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // When
            JsonNode updated = PolicyTestSupport.updateBody(browser, draft,
                    "<p onclick=\"alert(1)\">목적</p><script>alert(2)</script>");

            // Then
            assertThat(updated.get("bodyHtml")
                    .asString()).isEqualTo("<p>목적</p>");
        }

        @Test
        @DisplayName("시행 중인 버전은 고칠 수 없다")
        void update_currentVersion_isConflict() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode current = PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);

            // When
            MockHttpServletResponse response = browser.putJson(BASE + "/" + id(current),
                    PolicyTestSupport.updateBody(current, REVISED));

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("화면이 읽은 뒤에 다른 사람이 먼저 고쳤으면 거부한다")
        void update_staleLockVersion_isConflict() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);
            PolicyTestSupport.updateBody(browser, draft, FILLED);

            // When
            MockHttpServletResponse response = browser.putJson(BASE + "/" + id(draft),
                    PolicyTestSupport.updateBody(draft, REVISED));

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("본문에 이미지를 넣으면 거부한다")
        void update_imageInBody_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // When
            MockHttpServletResponse response = browser.putJson(BASE + "/" + id(draft),
                    PolicyTestSupport.updateBody(draft, "<p>목적</p><img data-kasl-file=\"abc123\">"));

            // Then
            assertThat(errorFields(browser, response)).containsExactly("bodyHtml");
        }

        @Test
        @DisplayName("초안 수정을 감사 로그에 남긴다")
        void update_draft_recordsAudit() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // When
            PolicyTestSupport.updateBody(browser, draft, FILLED);

            // Then
            assertThat(PolicyTestSupport.auditCount("policy.draft.update")).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("enforce 테스트")
    class EnforceTest {
        @Test
        @DisplayName("본문에서 지금의 처리자 이름을 찾지 못하면 관리자에게 묻고, 답하지 않으면 시행하지 않는다")
        void enforce_processorNameNotFound_requiresAnswer() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), FILLED);

            // When
            MockHttpServletResponse response = PolicyTestSupport.send(browser, draft, PolicyTestSupport.withAnswer(
                    PolicyTestSupport.enforceRequest(browser, draft, TODAY), "processor-name", null));

            // Then
            assertThat(errorFields(browser, response)).containsExactly("answers.processor-name");
        }

        @Test
        @DisplayName("본문에 지금의 처리자 이름이 있으면 이름을 묻지 않는다")
        void enforcement_processorNameInBody_isNotAsked() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), "<p>데모재단의 처리방침</p>" + FILLED);

            // When
            JsonNode view = PolicyTestSupport.enforcement(browser, draft);

            // Then
            assertThat(PolicyTestSupport.questionIds(view)).doesNotContain("processor-name");
            assertThat(view.get("processorName")
                    .toString()).isEqualTo("{\"name\":\"데모재단\",\"inBody\":true}");
        }

        @Test
        @DisplayName("본문에 지금 이름이 없어도 확인했으면 막지 않고, 확인한 이름과 본문에서 찾지 못한 것을 감사 로그에 남긴다")
        void enforce_nameNotInBodyButConfirmed_recordsAudit() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");

            // When
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);

            // Then
            assertThat(PolicyTestSupport.lastAuditDetail("policy.enforce")).contains(
                    "\"processorName\": \"데모재단\"", "\"processorNameInBody\": false",
                    "\"type\": \"PROCESSOR_NAME\"");
        }

        @Test
        @DisplayName("본문을 읽었고 실제와 같다고 확인하지 않으면 시행하지 않는다")
        void enforce_bodyUnconfirmed_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), FILLED);
            Map<String, @Nullable Object> request = PolicyTestSupport.enforceRequest(browser, draft, TODAY);
            request.put("bodyConfirmed", false);

            // When
            MockHttpServletResponse response = PolicyTestSupport.send(browser, draft, request);

            // Then
            assertThat(errorFields(browser, response)).containsExactly("bodyConfirmed");
        }

        @Test
        @DisplayName("본문에서 찾지 못한 필수 항목에 답하지 않으면 그 항목을 알리며 거부한다")
        void enforce_itemUnanswered_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), FILLED);

            // When
            MockHttpServletResponse response = PolicyTestSupport.send(browser, draft, PolicyTestSupport.withAnswer(
                    PolicyTestSupport.enforceRequest(browser, draft, TODAY), "item:privacy-officer", null));

            // Then
            assertThat(errorFields(browser, response)).containsExactly("answers.item:privacy-officer");
        }

        @Test
        @DisplayName("해당되는 경우에만 적는 항목이 아니면 해당 없음으로 답할 수 없다")
        void enforce_notApplicableOnRequiredItem_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), FILLED);

            // When
            MockHttpServletResponse response = PolicyTestSupport.send(browser, draft, PolicyTestSupport.withAnswer(
                    PolicyTestSupport.enforceRequest(browser, draft, TODAY), "item:privacy-purpose",
                    "NOT_APPLICABLE"));

            // Then
            assertThat(errorFields(browser, response)).containsExactly("answers.item:privacy-purpose");
        }

        @Test
        @DisplayName("묻지 않은 것에 답하면 거부한다")
        void enforce_unknownAnswer_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), FILLED);

            // When
            MockHttpServletResponse response = PolicyTestSupport.send(browser, draft, PolicyTestSupport.withAnswer(
                    PolicyTestSupport.enforceRequest(browser, draft, TODAY), "item:plan-1", "ELSEWHERE"));

            // Then
            assertThat(errorFields(browser, response)).containsExactly("answers.item:plan-1");
        }

        @Test
        @DisplayName("해당하는지 모르는 항목은 해당 없음으로 답해 시행하고, 시행한 버전의 상세에 시스템이 확인한 것과 관리자가 답한 것이 나뉘어 남는다")
        void enforce_conditionalNotApplicable_isStored() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY),
                    FILLED + "<h2>개인정보의 안전성 확보조치에 관한 사항</h2><p>접근 권한을 관리합니다.</p>");

            // When
            MockHttpServletResponse response = PolicyTestSupport.send(browser, draft, PolicyTestSupport.withAnswer(
                    PolicyTestSupport.enforceRequest(browser, draft, TODAY), "item:privacy-pseudonymized",
                    "NOT_APPLICABLE"));

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            JsonNode record = browser.json(response)
                    .get("enforcement");
            assertThat(record.get("items")
                    .toString()).contains("{\"id\":\"privacy-safety\",\"result\":\"KEPT\"}")
                    .doesNotContain("privacy-pseudonymized\"");
            List<String> answers = record.get("answers")
                    .valueStream()
                    .map(answer -> answer.get("item")
                            .asString("") + "="
                            + answer.get("answer")
                                    .asString())
                    .toList();
            assertThat(answers).contains("privacy-purpose=ELSEWHERE", "privacy-pseudonymized=NOT_APPLICABLE")
                    .doesNotContain("privacy-safety=ELSEWHERE");
        }

        @Test
        @DisplayName("시행 화면을 읽은 뒤 판정이 달라졌으면 시행하지 않고 다시 확인하라고 알린다")
        void enforce_reviewChanged_isConflict() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), FILLED);
            Map<String, @Nullable Object> request = PolicyTestSupport.enforceRequest(browser, draft, TODAY);
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");

            // When
            MockHttpServletResponse response = PolicyTestSupport.send(browser, draft, request);

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .path("code")
                    .asString(), PolicyTestSupport.statusInDb(id(draft))))
                    .containsExactly("409", "policy-enforce-review-changed", "DRAFT");
        }

        @Test
        @DisplayName("시행 중인 버전의 시행 화면은 없다")
        void enforcement_current_isConflict() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode current = PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);

            // When
            MockHttpServletResponse response = browser.get(BASE + "/" + id(current) + "/enforcement");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("작성할 자리가 남은 항목의 제목과 수, 첫 자리의 순번을 시행 화면과 목록에 알린다")
        void enforcement_placeholdersRemain_listsPlaces() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY),
                    "<p>[작성 필요: 이름]</p>" + FILLED
                            + "<h2>보유 기간</h2><p>[작성 필요: 기간]</p><p>[작성 필요: 근거]</p>");

            // When
            JsonNode view = PolicyTestSupport.enforcement(browser, draft);
            JsonNode summary = browser.json(browser.get(BASE + "?kind=PRIVACY_POLICY"))
                    .at("/items/0/readiness");

            // Then
            assertThat(view.get("blockers")
                    .toString()).isEqualTo("[{\"type\":\"PLACEHOLDERS\",\"places\":["
                            + "{\"heading\":\"\",\"count\":1,\"firstIndex\":0},"
                            + "{\"heading\":\"보유 기간\",\"count\":2,\"firstIndex\":1}]}]");
            assertThat(summary.toString()).isEqualTo("{\"blockers\":[\"PLACEHOLDERS\"],\"placeholders\":3}");
        }

        @Test
        @DisplayName("처리방침의 첫 버전이나 다른 문서는 중대한 변경인지 묻지 않고, 답을 보내면 거부한다")
        void enforce_majorChangeNotAsked_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode privacy = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), FILLED);
            JsonNode plan = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.INTERNAL_PLAN), FILLED);

            // When
            MockHttpServletResponse first = PolicyTestSupport.enforceMarked(browser, privacy, TODAY, true, false);
            MockHttpServletResponse other = PolicyTestSupport.enforceMarked(browser, plan, TODAY, true, false);

            // Then
            assertThat(List.of(errorFields(browser, first), errorFields(browser, other)))
                    .containsExactly(List.of("majorChange"), List.of("majorChange"));
        }

        @Test
        @DisplayName("다시 동의는 중대한 변경일 때만 표시할 수 있다")
        void enforce_reconsentWithoutMajorChange_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), REVISED);

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforceMarked(browser, draft, TODAY.plusDays(7), false,
                    true);

            // Then
            assertThat(errorFields(browser, response)).containsExactly("reconsentRequired");
        }

        @Test
        @DisplayName("아동용 안내는 법령이 정한 필수 항목이 없어 점검표 없이 시행한다")
        void enforce_childPrivacy_hasNoChecklist() {
            // Given
            PolicyKind kind = PolicyKind.CHILD_PRIVACY;

            // When
            List<PolicyChecklist.Item> items = PolicyChecklist.items(kind, Map.of());

            // Then
            assertThat(items).isEmpty();
        }

        @Test
        @DisplayName("초안을 만든 뒤 처리자 이름이 바뀌었으면 시행할 때의 이름을 그 버전의 제목 이름으로 쓴다")
        void enforce_afterRename_usesCurrentName() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), FILLED);
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"예시재단\",\"nameChange\":\"rename\"");

            // When
            JsonNode enforced = browser.json(
                    PolicyTestSupport.enforce(browser, draft, TODAY));

            // Then
            assertThat(enforced.path("processorName")
                    .asString()).isEqualTo("예시재단");
        }

        @Test
        @DisplayName("도우미로 채운 초안에 [작성 필요] 자리가 남아 있으면 시행을 거부한다")
        void enforce_placeholdersRemain_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createComposed(browser, PolicyKind.PRIVACY_POLICY);

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforce(browser, draft, TODAY);

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), errorFields(browser, response).toString()))
                    .containsExactly("400", "[bodyHtml]");
        }

        @Test
        @DisplayName("자리 하나만 남아도, 표시가 태그 사이에 걸쳐 있어도 시행을 거부한다")
        void enforce_singlePlaceholderSplitByTags_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY),
                    FILLED + "<p>[<strong>작성</strong> 필요: 보호책임자]</p>");

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforce(browser, draft, TODAY);

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("시행이 거부된 버전은 초안으로 남는다")
        void enforce_rejected_keepsDraft() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // When
            PolicyTestSupport.enforce(browser, draft, TODAY);

            // Then
            assertThat(PolicyTestSupport.statusInDb(id(draft))).isEqualTo("DRAFT");
        }

        @Test
        @DisplayName("본문이 비어 있으면 시행을 거부한다")
        void enforce_emptyBody_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), "<p></p>");

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforce(browser, draft, TODAY);

            // Then
            assertThat(errorFields(browser, response)).containsExactly("bodyHtml");
        }

        @Test
        @DisplayName("재인증 전에는 시행할 수 없다")
        void enforce_withoutReauth_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), FILLED);

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforce(browser, draft, TODAY);

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .path("code")
                    .asString())).containsExactly("403", "reauth-required");
        }

        @Test
        @DisplayName("첫 버전은 예고 없이 오늘 시행할 수 있고 바로 시행 중이 된다")
        void enforce_firstVersionToday_becomesCurrent() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), FILLED);

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforce(browser, draft, TODAY);

            // Then
            assertThat(browser.json(response)
                    .path("status")
                    .asString()).isEqualTo("CURRENT");
        }

        @Test
        @DisplayName("지난 날짜로는 시행할 수 없다")
        void enforce_pastDate_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), FILLED);

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforce(browser, draft, TODAY.minusDays(1));

            // Then
            assertThat(errorFields(browser, response)).containsExactly("effectiveDate");
        }

        @Test
        @DisplayName("처리방침을 바꿀 때 시행일이 권장 7일보다 이르면 사유를 요구한다")
        void enforce_changeBeforeNoticePeriod_requiresReason() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), REVISED);

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforce(browser, draft, TODAY.plusDays(6));

            // Then
            assertThat(errorFields(browser, response)).containsExactly("earlyReason");
        }

        @Test
        @DisplayName("권장보다 이른 시행도 사유를 적으면 막지 않고 바로 시행한다(오탈자 정정 등)")
        void enforce_changeTodayWithReason_isEnforced() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), REVISED);

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforceEarly(browser, draft, TODAY, "오탈자 정정");

            // Then
            assertThat(browser.json(response)
                    .path("status")
                    .asString()).isEqualTo("CURRENT");
        }

        @Test
        @DisplayName("권장보다 이른 시행의 사유와 권장 시행일, 실제 예고 일수를 감사 로그에 남긴다")
        void enforce_changeEarlyWithReason_recordsReason() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), REVISED);

            // When
            PolicyTestSupport.enforceEarly(browser, draft, TODAY.plusDays(2), "수탁자 이름 정정");

            // Then
            assertThat(PolicyTestSupport.lastAuditDetail("policy.schedule")).contains("\"earlyReason\": \"수탁자 이름 정정\"",
                    "\"noticeDays\": 2", "\"recommendedEffectiveDate\": \"2026-01-08\"");
        }

        @Test
        @DisplayName("처리방침을 바꿀 때 시행일이 7일 뒤면 시행 예정이 된다")
        void enforce_changeAfterNoticePeriod_isScheduled() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), REVISED);

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforce(browser, draft, TODAY.plusDays(7));

            // Then
            assertThat(browser.json(response)
                    .path("status")
                    .asString()).isEqualTo("SCHEDULED");
        }

        @Test
        @DisplayName("중대한 변경은 시행일이 권장 30일보다 이르면 사유를 요구한다")
        void enforce_majorChangeBeforeThirtyDays_requiresReason() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), REVISED);

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforceMarked(browser, draft, TODAY.plusDays(29),
                    true, false);

            // Then
            assertThat(errorFields(browser, response)).containsExactly("earlyReason");
        }

        @Test
        @DisplayName("중대한 변경도 시행일이 30일 뒤면 시행 예정이 된다")
        void enforce_majorChangeAfterThirtyDays_isScheduled() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), REVISED);

            // When
            MockHttpServletResponse response = PolicyTestSupport.enforceMarked(browser, draft, TODAY.plusDays(30),
                    true, false);

            // Then
            assertThat(browser.json(response)
                    .path("status")
                    .asString()).isEqualTo("SCHEDULED");
        }

        @Test
        @DisplayName("내부 관리계획은 승인 기록 없이 시행할 수 없다")
        void enforce_internalPlanWithoutApproval_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.INTERNAL_PLAN), FILLED);

            // When
            Map<String, @Nullable Object> request = PolicyTestSupport.enforceRequest(browser, draft, TODAY);
            request.remove("approval");
            MockHttpServletResponse response = PolicyTestSupport.send(browser, draft, request);

            // Then
            assertThat(errorFields(browser, response)).containsExactly("approval");
        }

        @Test
        @DisplayName("내부 관리계획을 시행하면 승인자와 승인일, 결재 문서 번호가 남는다")
        void enforce_internalPlanWithApproval_storesApproval() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode enforced = PolicyTestSupport.createEnforced(browser, PolicyKind.INTERNAL_PLAN, FILLED, TODAY);

            // Then
            assertThat(enforced.get("approval")
                    .toString()).isEqualTo(
                            "{\"name\":\"김가상\",\"title\":\"사무국장\",\"approvedOn\":\"2026-01-01\",\"reference\":\"결재-2026-001\"}");
        }

        @Test
        @DisplayName("내부 관리계획은 바꿀 때도 예고 없이 오늘 시행할 수 있다")
        void enforce_internalPlanChangeToday_becomesCurrent() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.INTERNAL_PLAN, FILLED, TODAY);

            // When
            JsonNode second = PolicyTestSupport.createEnforced(browser, PolicyKind.INTERNAL_PLAN, REVISED, TODAY);

            // Then
            assertThat(second.get("status")
                    .asString()).isEqualTo("CURRENT");
        }

        @Test
        @DisplayName("새 버전을 바로 시행하면 앞의 버전은 적용 기간이 닫힌 이전 버전이 된다")
        void enforce_secondVersion_archivesPrevious() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode first = PolicyTestSupport.createEnforced(browser, PolicyKind.INTERNAL_PLAN, FILLED, TODAY);

            // When
            PolicyTestSupport.createEnforced(browser, PolicyKind.INTERNAL_PLAN, REVISED, TODAY);

            // Then
            assertThat(PolicyTestSupport.db()
                    .sql("SELECT status || ' ' || (effective_to IS NOT NULL) FROM kasl.policy_document WHERE id = :id")
                    .param("id", id(first))
                    .query(String.class)
                    .single()).isEqualTo("ARCHIVED true");
        }

        @Test
        @DisplayName("시행을 감사 로그에 남긴다")
        void enforce_today_recordsAudit() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);

            // Then
            assertThat(PolicyTestSupport.auditCount("policy.enforce")).isEqualTo(1);
        }

        @Test
        @DisplayName("승인 기록을 감사 로그에 따로 남긴다")
        void enforce_withApproval_recordsApprovalAudit() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            PolicyTestSupport.createEnforced(browser, PolicyKind.INTERNAL_PLAN, FILLED, TODAY);

            // Then
            assertThat(PolicyTestSupport.auditCount("policy.approval")).isEqualTo(1);
        }

        @Test
        @DisplayName("시행 예약을 감사 로그에 남긴다")
        void enforce_futureDate_recordsScheduleAudit() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY.plusDays(3));

            // Then
            assertThat(PolicyTestSupport.auditCount("policy.schedule")).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("enforceDue 테스트")
    class EnforceDueTest {

        @Test
        @DisplayName("시행일 전에는 시행 예정으로 남는다")
        void enforceDue_beforeEffectiveDate_keepsScheduled() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode scheduled = PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED,
                    TODAY.plusDays(3));
            clock.advance(Duration.ofDays(2));

            // When
            documents.enforceDue();

            // Then
            assertThat(PolicyTestSupport.statusInDb(id(scheduled))).isEqualTo("SCHEDULED");
        }

        @Test
        @DisplayName("시행일이 되면 예약 작업이 시행 중으로 바꾼다")
        void enforceDue_onEffectiveDate_makesCurrent() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode scheduled = PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED,
                    TODAY.plusDays(3));
            clock.advance(Duration.ofDays(3));

            // When
            documents.enforceDue();

            // Then
            assertThat(PolicyTestSupport.statusInDb(id(scheduled))).isEqualTo("CURRENT");
        }

        @Test
        @DisplayName("예약 시행 때 앞의 버전은 새 버전의 시행 시각에 닫힌 이전 버전이 된다")
        void enforceDue_onEffectiveDate_archivesPreviousAtEffectiveFrom() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode first = PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, REVISED, TODAY.plusDays(7));
            clock.advance(Duration.ofDays(8));

            // When
            documents.enforceDue();

            // Then
            assertThat(PolicyTestSupport.db()
                    .sql("""
                            SELECT status || ' ' || to_char(effective_to AT TIME ZONE 'Asia/Seoul', 'YYYY-MM-DD HH24:MI')
                              FROM kasl.policy_document WHERE id = :id
                            """)
                    .param("id", id(first))
                    .query(String.class)
                    .single()).isEqualTo("ARCHIVED 2026-01-08 00:00");
        }

        @Test
        @DisplayName("예약 시행을 감사 로그에 남긴다")
        void enforceDue_onEffectiveDate_recordsAudit() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY.plusDays(3));
            clock.advance(Duration.ofDays(3));

            // When
            documents.enforceDue();

            // Then
            assertThat(PolicyTestSupport.auditCount("policy.enforce")).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("cancelSchedule 테스트")
    class CancelScheduleTest {

        @Test
        @DisplayName("시행 예정을 취소하면 초안으로 돌아간다")
        void cancelSchedule_scheduled_returnsToDraft() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode scheduled = PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED,
                    TODAY.plusDays(3));

            // When
            MockHttpServletResponse response = browser.post(BASE + "/" + id(scheduled) + "/cancel-schedule");

            // Then
            assertThat(browser.json(response)
                    .path("status")
                    .asString()).isEqualTo("DRAFT");
        }

        @Test
        @DisplayName("시행 중인 버전은 취소할 수 없다")
        void cancelSchedule_current_isConflict() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode current = PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);

            // When
            MockHttpServletResponse response = browser.post(BASE + "/" + id(current) + "/cancel-schedule");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }
    }

    @Nested
    @DisplayName("delete 테스트")
    class DeleteTest {

        @Test
        @DisplayName("초안은 지울 수 있다")
        void delete_draft_removesRow() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // When
            browser.delete(BASE + "/" + id(draft));

            // Then
            assertThat(PolicyTestSupport.statusInDb(id(draft))).isEqualTo("null");
        }

        @Test
        @DisplayName("시행 중인 버전은 지울 수 없다")
        void delete_current_isConflict() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode current = PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);

            // When
            MockHttpServletResponse response = browser.delete(BASE + "/" + id(current));

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("초안 삭제를 감사 로그에 남긴다")
        void delete_draft_recordsAudit() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // When
            browser.delete(BASE + "/" + id(draft));

            // Then
            assertThat(PolicyTestSupport.auditCount("policy.draft.delete")).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("종류별 버전 목록을 최근 버전부터 준다")
        void list_byKind_returnsNewestVersionFirst() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.INTERNAL_PLAN, FILLED, TODAY);
            PolicyTestSupport.createDraft(browser, PolicyKind.INTERNAL_PLAN);
            PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // When
            MockHttpServletResponse response = browser.get(BASE + "?kind=INTERNAL_PLAN");

            // Then
            List<String> rows = new ArrayList<>();
            for (JsonNode item : browser.json(response)
                    .path("items")) {
                rows.add(item.get("version")
                        .asString() + " "
                        + item.get("status")
                                .asString());
            }
            assertThat(rows).containsExactly("2 DRAFT", "1 CURRENT");
        }

        @Test
        @DisplayName("내부 관리계획은 최고관리자가 아닌 역할이 볼 수 없다")
        void list_internalPlanByOtherRole_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get(BASE + "?kind=INTERNAL_PLAN");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("get 테스트")
    class GetTest {

        @Test
        @DisplayName("내부 관리계획의 상세도 최고관리자가 아닌 역할이 볼 수 없다")
        void get_internalPlanByOtherRole_isForbidden() {
            // Given
            JsonNode plan = PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.INTERNAL_PLAN,
                    FILLED,
                    TODAY);
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get(BASE + "/" + id(plan));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("처리방침을 바꾸는 초안의 시행 화면은 권장 시행일(7일 뒤)과 중대한 변경일 때의 권장 시행일(30일 뒤)을 알려 준다")
        void enforcement_changeDraft_showsRecommendedEffectiveDates() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // When
            JsonNode view = browser.json(browser.get(BASE + "/" + id(draft) + "/enforcement"));

            // Then
            assertThat(List.of(view.path("recommendedEffectiveDate")
                    .asString(),
                    view.path("majorRecommendedEffectiveDate")
                            .asString()))
                    .containsExactly("2026-01-08", "2026-01-31");
        }
    }

    @Nested
    @DisplayName("currentInternalPlan 테스트")
    class CurrentInternalPlanTest {

        private static final String CURRENT_PLAN = BASE + "/internal-plan/current";

        private static final String MENU_ALERTS = "/api/admin/dashboard/menu-alerts";

        private static final String REVIEW_ALERTS = "/api/admin/dashboard/review-alerts";

        private List<String> alertKinds(AdminBrowser browser, String path) {
            List<String> kinds = new ArrayList<>();
            for (JsonNode alert : browser.json(browser.get(path))) {
                kinds.add(alert.path("kind")
                        .asString());
            }
            return kinds;
        }

        @Test
        @DisplayName("최고관리자가 아닌 관리자도 시행 중인 내부 관리계획의 본문을 읽는다")
        void currentInternalPlan_otherRole_readsBody() {
            // Given
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.INTERNAL_PLAN, FILLED, TODAY);
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get(CURRENT_PLAN);

            // Then
            assertThat(browser.json(response)
                    .path("current")
                    .path("renderedHtml")
                    .asString()).contains("문의에 답하기 위해 처리합니다.");
        }

        @Test
        @DisplayName("읽기 전용 응답에는 승인 기록과 설정 요약을 싣지 않는다")
        void currentInternalPlan_otherRole_omitsApprovalAndFacts() {
            // Given
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.INTERNAL_PLAN, FILLED, TODAY);
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            JsonNode plan = browser.json(browser.get(CURRENT_PLAN))
                    .path("current");

            // Then
            assertThat(List.of(plan.has("renderedHtml"), plan.has("approval"), plan.has("facts"), plan.has("bodyHtml")))
                    .containsExactly(true, false, false, false);
        }

        @Test
        @DisplayName("새 버전이 시행되면 다른 역할의 관리자에게도 읽어 달라는 알림이 뜨고, 그 관리자가 열었다고 적으면 그 사람의 알림만 사라진다")
        void markInternalPlanRead_otherRole_clearsOnlyOwnAlert() {
            // Given
            AdminBrowser superAdmin = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(superAdmin, PolicyKind.INTERNAL_PLAN, FILLED, TODAY);
            AdminBrowser browser = admins.loginWith("test:VIEW");
            AdminBrowser other = admins.loginAsSuperAdmin();
            List<String> before = alertKinds(browser, MENU_ALERTS);

            // When
            MockHttpServletResponse response = browser.postJson(BASE + "/internal-plan/1/read", "{}");

            // Then
            assertThat(before).contains("internal-plan-unread");
            assertThat(response.getStatus()).isEqualTo(204);
            assertThat(alertKinds(browser, MENU_ALERTS)).doesNotContain("internal-plan-unread");
            assertThat(alertKinds(other, REVIEW_ALERTS)).contains("internal-plan-unread");
        }

        @Test
        @DisplayName("새 버전을 시행한 관리자에게는 읽어 달라고 하지 않는다")
        void internalPlanUnread_enforcer_isNotAlerted() {
            // Given
            AdminBrowser enforcer = createSuperAdminBrowser();
            AdminBrowser other = admins.loginAsSuperAdmin();

            // When
            PolicyTestSupport.createEnforced(enforcer, PolicyKind.INTERNAL_PLAN, FILLED, TODAY);

            // Then
            assertThat(alertKinds(enforcer, REVIEW_ALERTS)).doesNotContain("internal-plan-unread");
            assertThat(alertKinds(other, REVIEW_ALERTS)).contains("internal-plan-unread");
        }

        @Test
        @DisplayName("읽은 뒤 다음 버전이 시행되면 다시 알린다")
        void markInternalPlanRead_newVersion_alertsAgain() {
            // Given
            AdminBrowser superAdmin = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(superAdmin, PolicyKind.INTERNAL_PLAN, FILLED, TODAY);
            AdminBrowser browser = admins.loginWith("test:VIEW");
            browser.postJson(BASE + "/internal-plan/1/read", "{}");

            // When
            PolicyTestSupport.createEnforced(superAdmin, PolicyKind.INTERNAL_PLAN, REVISED, TODAY);

            // Then
            assertThat(alertKinds(browser, MENU_ALERTS)).contains("internal-plan-unread");
        }

        @Test
        @DisplayName("지금 시행 중인 버전이 아닌 버전을 읽었다고 적으면 409다")
        void markInternalPlanRead_notCurrentVersion_isConflict() {
            // Given
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.INTERNAL_PLAN, FILLED, TODAY);
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.postJson(BASE + "/internal-plan/2/read", "{}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("시행 중인 버전이 없으면 초안이 있어도 실패가 아니라 200에 current가 null이다")
        void currentInternalPlan_onlyDraft_returnsNullCurrent() {
            // Given
            PolicyTestSupport.createDraft(createSuperAdminBrowser(), PolicyKind.INTERNAL_PLAN);
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get(CURRENT_PLAN);

            // Then
            assertThat(List.of(response.getStatus(), browser.json(response)
                    .path("current")
                    .isNull())).containsExactly(200, true);
        }

        @Test
        @DisplayName("내부 관리계획을 생략한다고 기록했으면 다른 역할의 관리자에게도 기록한 시각을 알리고, 계획을 시행하면 알리지 않는다")
        void currentInternalPlan_omitted_returnsOmittedAt() {
            // Given
            AdminBrowser superAdmin = createSuperAdminBrowser();
            AdminBrowser browser = admins.loginWith("test:VIEW");
            JsonNode before = browser.json(browser.get(CURRENT_PLAN));

            // When
            superAdmin.putJson(BASE + "/internal-plan/omission",
                    "{\"entity\":\"SMALL_BUSINESS\",\"underTenThousand\":true}");
            JsonNode omitted = browser.json(browser.get(CURRENT_PLAN));
            PolicyTestSupport.createEnforced(superAdmin, PolicyKind.INTERNAL_PLAN, FILLED, TODAY);
            JsonNode enforced = browser.json(browser.get(CURRENT_PLAN));

            // Then
            assertThat(before.path("omittedAt")
                    .isNull()).isTrue();
            assertThat(omitted.path("current")
                    .isNull()).isTrue();
            assertThat(omitted.path("omittedAt")
                    .asString()).isEqualTo(clock.instant()
                            .toString());
            assertThat(omitted.has("recordedByName")).isFalse();
            assertThat(enforced.path("omittedAt")
                    .isNull()).isTrue();
        }
    }

    @Nested
    @DisplayName("compare 테스트")
    class CompareTest {

        @Test
        @DisplayName("직전 버전과 이 버전의 본문을 함께 준다")
        void compare_secondVersion_returnsBothBodies() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);
            JsonNode draft = PolicyTestSupport.updateBody(browser,
                    PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY), REVISED);

            // When
            MockHttpServletResponse response = browser.get(BASE + "/" + id(draft) + "/comparison");

            // Then
            JsonNode comparison = browser.json(response);
            assertThat(List.of(comparison.path("kind")
                    .asString(),
                    comparison.path("previous")
                            .path("renderedHtml")
                            .asString(),
                    comparison.path("target")
                            .path("renderedHtml")
                            .asString()))
                    .containsExactly("PRIVACY_POLICY", FILLED, REVISED);
        }

        @Test
        @DisplayName("첫 버전은 비교할 직전 버전이 없다")
        void compare_firstVersion_hasNoPrevious() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // When
            MockHttpServletResponse response = browser.get(BASE + "/" + id(draft) + "/comparison");

            // Then
            assertThat(browser.json(response)
                    .path("previous")
                    .isNull()).isTrue();
        }
    }

    @Nested
    @DisplayName("hasCurrent 테스트")
    class HasCurrentTest {

        @Test
        @DisplayName("시행 중인 내부 관리계획이 없으면 거짓이다")
        void hasCurrent_onlyDraft_isFalse() {
            // Given
            PolicyTestSupport.createDraft(createSuperAdminBrowser(), PolicyKind.INTERNAL_PLAN);

            // When
            boolean result = documents.hasCurrent(PolicyKind.INTERNAL_PLAN);

            // Then
            assertThat(result).isFalse();
        }

        @Test
        @DisplayName("시행하면 참이다")
        void hasCurrent_afterEnforce_isTrue() {
            // Given
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.INTERNAL_PLAN, FILLED, TODAY);

            // When
            boolean result = documents.hasCurrent(PolicyKind.INTERNAL_PLAN);

            // Then
            assertThat(result).isTrue();
        }
    }

    @Nested
    @DisplayName("changedFacts 테스트")
    class ChangedFactsTest {

        @Test
        @DisplayName("시행 중인 버전의 설정 요약이 지금과 같으면 갱신할 것이 없다")
        void changedFacts_sameFacts_isEmpty() {
            // Given
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY, FILLED, TODAY);

            // When
            List<String> changed = documents.changedFacts(PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(changed).isEmpty();
        }

        @Test
        @DisplayName("시행 중인 버전을 만든 뒤에 설정이 달라졌으면 달라진 사실을 알려 준다")
        void changedFacts_factChangedSinceDraft_listsTheFact() {
            // Given
            JsonNode current = PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY,
                    FILLED, TODAY);
            PolicyTestSupport.db()
                    .sql("""
                            UPDATE kasl.policy_document
                               SET generated_from = jsonb_set(generated_from, '{facts,retention.audit-log}', '"P1Y"')
                             WHERE id = :id
                            """)
                    .param("id", id(current))
                    .update();

            // When
            List<String> changed = documents.changedFacts(PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(changed).containsExactly("retention.audit-log");
        }

        @Test
        @DisplayName("그 종류의 법 문구 개정 버전이 오르면 갱신 필요로 알리고, 다른 종류의 버전은 보지 않는다")
        void changedFacts_wordingRevision_onlyOwnKind() {
            // Given
            JsonNode current = PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY,
                    FILLED, TODAY);
            PolicyTestSupport.db()
                    .sql("""
                            UPDATE kasl.policy_document
                               SET generated_from = jsonb_set(jsonb_set(generated_from,
                                       '{facts,wording.privacy-policy}', '"0"'), '{facts,wording.internal-plan}', '"0"')
                             WHERE id = :id
                            """)
                    .param("id", id(current))
                    .update();

            // When
            List<String> changed = documents.changedFacts(PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(changed).containsExactly("wording.privacy-policy");
        }

        @Test
        @DisplayName("처리방침에 적지 않는 설정(관리자 자동 로그아웃 시간, 계정 점검 간격, 관리자 챗봇, 신고의무 기관인지)이 바뀌면 갱신 필요가 아니다")
        void changedFacts_factNotWritten_ignored() {
            // Given
            JsonNode current = PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY,
                    FILLED,
                    TODAY);
            PolicyTestSupport.db()
                    .sql("""
                            UPDATE kasl.policy_document
                               SET generated_from = jsonb_set(generated_from, '{facts}',
                                       (generated_from -> 'facts') || CAST(:facts AS jsonb))
                             WHERE id = :id
                            """)
                    .param("facts", """
                            {"auth.admin-session-idle-timeout":"PT5M","review.account-max-interval":"P2M",
                             "ai.admin-assistant":"true","legal.child-protection":"changed"}""")
                    .param("id", id(current))
                    .update();

            // When
            List<String> changed = documents.changedFacts(PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(changed).isEmpty();
        }

        @Test
        @DisplayName("적지 않는 설정과 함께 바뀌어도 처리방침의 문장에 들어가는 설정은 놓치지 않는다")
        void changedFacts_factWritten_listed() {
            // Given
            JsonNode current = PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY,
                    FILLED,
                    TODAY);
            PolicyTestSupport.db()
                    .sql("""
                            UPDATE kasl.policy_document
                               SET generated_from = jsonb_set(generated_from, '{facts}',
                                       (generated_from -> 'facts') || CAST(:facts AS jsonb))
                             WHERE id = :id
                            """)
                    .param("facts", """
                            {"auth.admin-session-idle-timeout":"PT5M","retention.replay-days":"7",
                             "analytics.cloudflare-web-analytics":"true"}""")
                    .param("id", id(current))
                    .update();

            // When
            List<String> changed = documents.changedFacts(PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(changed).containsExactly("analytics.cloudflare-web-analytics", "retention.replay-days");
        }

        @Test
        @DisplayName("관리자 자동 로그아웃 시간과 계정 점검 간격은 내부 관리계획의 문장에 들어가므로 바뀌면 갱신 필요다")
        void changedFacts_planSettings_listedForInternalPlan() {
            // Given
            JsonNode current = PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.INTERNAL_PLAN,
                    FILLED,
                    TODAY);
            PolicyTestSupport.db()
                    .sql("""
                            UPDATE kasl.policy_document
                               SET generated_from = jsonb_set(generated_from, '{facts}',
                                       (generated_from -> 'facts') || CAST(:facts AS jsonb))
                             WHERE id = :id
                            """)
                    .param("facts", """
                            {"auth.admin-session-idle-timeout":"PT5M","review.account-max-interval":"P2M",
                             "analytics.cloudflare-web-analytics":"true"}""")
                    .param("id", id(current))
                    .update();

            // When
            List<String> changed = documents.changedFacts(PolicyKind.INTERNAL_PLAN);

            // Then
            assertThat(changed).containsExactly("auth.admin-session-idle-timeout", "review.account-max-interval");
        }

    }

    @Nested
    @DisplayName("changedFacts 내부 관리계획 사실 테스트")
    class PlanOnlyFactsTest {

        @Test
        @DisplayName("내부 관리계획에만 적히는 설정(정보보호 최고책임자 답, 접근통제, 근무 시간, 교육 일정)이 바뀌어도 처리방침은 갱신 필요가 아니다")
        void changedFacts_planOnlyFactChanged_ignoredForPrivacyPolicy() {
            // Given
            JsonNode current = PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY,
                    FILLED, TODAY);
            PolicyTestSupport.db()
                    .sql("""
                            UPDATE kasl.policy_document
                               SET generated_from = jsonb_set(jsonb_set(jsonb_set(jsonb_set(generated_from,
                                       '{facts,legal.ciso}', '"changed"'), '{facts,access.admin-domestic-only}', '"changed"'),
                                       '{facts,review.work-hours}', '"changed"'),
                                       '{facts,review.training-interval}', '"changed"')
                             WHERE id = :id
                            """)
                    .param("id", id(current))
                    .update();

            // When
            List<String> changed = documents.changedFacts(PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(changed).isEmpty();
        }

        @Test
        @DisplayName("정보보호 최고책임자 답이 바뀌면 시행 중인 내부 관리계획은 갱신 필요다(14호의 침해사고 신고에 쓴다)")
        void changedFacts_cisoChanged_listedForInternalPlan() {
            // Given
            JsonNode current = PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.INTERNAL_PLAN,
                    FILLED, TODAY);
            PolicyTestSupport.db()
                    .sql("""
                            UPDATE kasl.policy_document
                               SET generated_from = jsonb_set(generated_from, '{facts,legal.ciso}', '"not-provider"')
                             WHERE id = :id
                            """)
                    .param("id", id(current))
                    .update();

            // When
            List<String> changed = documents.changedFacts(PolicyKind.INTERNAL_PLAN);

            // Then
            assertThat(changed).containsExactly("legal.ciso");
        }

        @Test
        @DisplayName("제공자가 아니라고 적고 시행한 내부 관리계획은 판정이 제공자로 바뀌어도 갱신 필요만 뜨고 글은 그대로다")
        void changedFacts_judgedProvider_keepsEnforcedText() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode current = PolicyTestSupport.createEnforced(browser, PolicyKind.INTERNAL_PLAN,
                    "<p>제48조의3의 침해사고 신고는 해당하지 않는다.</p>", TODAY);
            PolicyTestSupport.db()
                    .sql("""
                            UPDATE kasl.policy_document
                               SET generated_from = jsonb_set(generated_from, '{facts,legal.ciso}', '"not-provider"')
                             WHERE id = :id
                            """)
                    .param("id", id(current))
                    .update();
            boolean provider = documents.changedFacts(PolicyKind.INTERNAL_PLAN)
                    .contains("legal.ciso");

            // When
            String body = PolicyTestSupport.db()
                    .sql("SELECT body_html FROM kasl.policy_document WHERE id = :id")
                    .param("id", id(current))
                    .query(String.class)
                    .single();

            // Then
            assertThat(provider).isTrue();
            assertThat(body).contains("침해사고 신고는 해당하지 않는다");
        }

        @Test
        @DisplayName("교육 일정이 바뀌면 시행 중인 내부 관리계획은 갱신 필요다(4호의 교육 시기와 방법을 일정에서 가져온다)")
        void changedFacts_trainingScheduleChanged_listedForInternalPlan() {
            // Given
            JsonNode current = PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.INTERNAL_PLAN,
                    FILLED, TODAY);
            PolicyTestSupport.db()
                    .sql("""
                            UPDATE kasl.policy_document
                               SET generated_from = jsonb_set(generated_from, '{facts,review.training-interval}',
                                       '"HALF_YEARLY"')
                             WHERE id = :id
                            """)
                    .param("id", id(current))
                    .update();

            // When
            List<String> changed = documents.changedFacts(PolicyKind.INTERNAL_PLAN);

            // Then
            assertThat(changed).containsExactly("review.training-interval");
        }

        @AfterEach
        void resetFirstTraining() {
            settings.reset(PrivacyTrainingSettingKeys.FIRST_TRAINING, null, SettingChange.withoutReason());
        }

        private void answerOperation(String choice) {
            settings.set(PolicyQuestions.ANSWERS, Map.of("plan-solo", new PolicyQuestions.Stored(PolicyAnswer.of(Map
                    .of("choice", choice)), 1, 1)), SettingChange.withoutReason());
        }

        private void changeFirstTraining(PrivacyTrainingStart start) {
            settings.set(PrivacyTrainingSettingKeys.FIRST_TRAINING, start, SettingChange.withoutReason());
        }

        @Test
        @DisplayName("함께 운영하는 계획은 새 관리자의 첫 교육 시기를 바꾸면 갱신 필요다")
        void changedFacts_teamPlanFirstTrainingChanged_listed() {
            // Given
            answerOperation("team");
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.INTERNAL_PLAN, FILLED, TODAY);

            // When
            changeFirstTraining(PrivacyTrainingStart.WITHIN_7_DAYS);

            // Then
            assertThat(documents.changedFacts(PolicyKind.INTERNAL_PLAN)).containsExactly("review.training-start");
        }

        @Test
        @DisplayName("혼자 운영하는 계획에는 첫 교육 문장이 없어, 시행 중인 버전도 그것을 복사한 초안도 첫 교육 시기를 바꿔도 갱신 필요가 아니다")
        void changedFacts_soloPlanFirstTrainingChanged_ignored() {
            // Given
            answerOperation("solo");
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.INTERNAL_PLAN, FILLED, TODAY);

            // When
            changeFirstTraining(PrivacyTrainingStart.WITHIN_7_DAYS);

            // Then
            assertThat(documents.changedFacts(PolicyKind.INTERNAL_PLAN)).isEmpty();
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.INTERNAL_PLAN);
            assertThat(PolicyTestSupport.questionIds(PolicyTestSupport.enforcement(browser, draft)))
                    .doesNotContain("facts");
        }

        @Test
        @DisplayName("함께 운영하는 것으로 시행한 뒤 답만 혼자로 바꾸면, 시행 중인 버전에는 첫 교육 문장이 남아 있어 갱신 필요다")
        void changedFacts_answerChangedToSoloAfterEnforcement_stillListed() {
            // Given
            answerOperation("team");
            PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.INTERNAL_PLAN, FILLED, TODAY);
            answerOperation("solo");

            // When
            changeFirstTraining(PrivacyTrainingStart.WITHIN_7_DAYS);

            // Then
            assertThat(documents.changedFacts(PolicyKind.INTERNAL_PLAN)).containsExactly("review.training-start");
        }

        @Test
        @DisplayName("혼자 운영하다가 함께 운영하는 것으로 새 버전을 시행하면 그때부터 첫 교육 시기를 비교한다")
        void changedFacts_newVersionForTeam_listed() {
            // Given
            answerOperation("solo");
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.INTERNAL_PLAN, FILLED, TODAY);
            answerOperation("team");
            PolicyTestSupport.createEnforced(browser, PolicyKind.INTERNAL_PLAN, REVISED, TODAY);
            assertThat(documents.changedFacts(PolicyKind.INTERNAL_PLAN)).isEmpty();

            // When
            changeFirstTraining(PrivacyTrainingStart.WITHIN_7_DAYS);

            // Then
            assertThat(documents.changedFacts(PolicyKind.INTERNAL_PLAN)).containsExactly("review.training-start");
        }

        @Test
        @DisplayName("함께 운영하다가 혼자 운영하는 것으로 새 버전을 시행하면 그때부터 첫 교육 시기를 비교하지 않는다")
        void changedFacts_newVersionForSolo_ignored() {
            // Given
            answerOperation("team");
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.createEnforced(browser, PolicyKind.INTERNAL_PLAN, FILLED, TODAY);
            answerOperation("solo");
            PolicyTestSupport.createEnforced(browser, PolicyKind.INTERNAL_PLAN, REVISED, TODAY);

            // When
            changeFirstTraining(PrivacyTrainingStart.WITHIN_7_DAYS);

            // Then
            assertThat(documents.changedFacts(PolicyKind.INTERNAL_PLAN)).isEmpty();
        }
    }

    @Nested
    @DisplayName("enforce 시행 기록 테스트")
    class EnforcementRecordTest {

        @Test
        @DisplayName("시행할 때 그때의 법 문구 개정 버전과 질문별 버전, 국외 이전 목록을 남기고 그 밖의 답의 값은 남기지 않는다")
        void enforce_recordsWordingAndQuestionRevisions() {
            // Given
            JsonNode current = PolicyTestSupport.createEnforced(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY,
                    FILLED, TODAY);

            // When
            String record = PolicyTestSupport.db()
                    .sql("SELECT (generated_from -> 'enforced') - 'review' FROM kasl.policy_document WHERE id = :id")
                    .param("id", id(current))
                    .query(String.class)
                    .single();

            // Then
            assertThat(record).isEqualTo("{\"wording\": "
                    + PolicyTemplates.WORDING_REVISION.get(PolicyKind.PRIVACY_POLICY)
                    + ", \"overseas\": [], \"questions\": {\"overseas-mail\": 1, "
                    + "\"overseas-other\": 1, \"overseas-relay\": 1, \"overseas-backup\": 1, "
                    + "\"overseas-hosting\": 1}}");
        }

        @Test
        @DisplayName("시행할 때 확인한 처리자 이름을 상세에 보이고, 그 뒤 이름을 바꿔도 그대로다")
        void enforce_confirmedProcessorName_isKeptInDetail() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");
            JsonNode enforced = PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"예시재단\",\"nameChange\":\"rename\"");

            // When
            JsonNode detail = browser.json(browser.get(PolicyTestSupport.BASE + "/" + id(enforced)));

            // Then
            assertThat(detail.path("enforcement")
                    .path("processorName")
                    .path("name")
                    .asString()).isEqualTo("데모재단");
        }
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateNeededTest {

        @Test
        @DisplayName("시행 중인 버전이 없으면 갱신 필요로 보지 않는다")
        void update_noCurrent_isNotNeeded() {
            // Given
            PolicyTestSupport.createDraft(createSuperAdminBrowser(), PolicyKind.PRIVACY_POLICY);

            // When
            boolean outdated = documents.update(PolicyKind.PRIVACY_POLICY)
                    .needed();

            // Then
            assertThat(outdated).isFalse();
        }
    }
}
