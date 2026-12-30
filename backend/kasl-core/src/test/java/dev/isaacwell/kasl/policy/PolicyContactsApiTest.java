package dev.isaacwell.kasl.policy;

import static dev.isaacwell.kasl.policy.PolicyTestSupport.CONTACTS;
import static dev.isaacwell.kasl.policy.PolicyTestSupport.TODAY;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 처리방침에 적는 사이트의 값: 전용 API, 검사, 동시 수정, 범용 설정 API의 막음, 처리방침 사실과 "갱신 필요", 복사한 본문의 옛 이름, 공개 제목.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PolicyContactsApiTest {

    private static final String FILLED = "<h2>처리 목적</h2><p>데모재단은 문의에 답하기 위해 처리합니다.</p>";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private PolicyDocuments documents;

    @Autowired
    private Settings settings;

    @Autowired
    private MutableClock clock;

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

    @Nested
    @DisplayName("get 테스트")
    class GetTest {

        @Test
        @DisplayName("처음에는 설정 파일의 이름이 없어(테스트 앱) 이름이 비어 있고 운영 주체의 종류를 함께 준다")
        void get_initially_returnsEmptyValuesWithOrganizationType() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode view = browser.json(browser.get(CONTACTS));

            // Then
            assertThat(List.of(view.get("organizationType")
                    .asString(),
                    String.valueOf(view.get("processorName")
                            .isNull()),
                    view.get("officerName")
                            .asString()))
                    .containsExactly("commercial", "true", "");
        }

        @Test
        @DisplayName("최고관리자가 아니면 볼 수 없다")
        void get_byOtherRole_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get(CONTACTS);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("missingRequired·missingRecommended 테스트")
    class MissingTest {

        @Test
        @DisplayName("처리자 이름, 성명이나 부서 가운데 하나, 전화번호나 이메일 가운데 하나가 있으면 법정 최소를 채우고 나머지는 권장으로 남는다")
        void missing_nameAndPhone_requiredDoneRecommendedLeft() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode view = PolicyTestSupport.updateContacts(browser,
                    "\"processorName\":\"데모재단\",\"officerName\":\"김하늘\",\"officerPhone\":\"02-123-4567\"");

            // Then
            assertThat(List.of(view.get("missingRequired")
                    .toString(),
                    view.get("missingRecommended")
                            .toString()))
                    .containsExactly("[]", "[\"officerDepartment\",\"officerEmail\"]");
        }

        @Test
        @DisplayName("성명 없이 부서 이름과 이메일만 있어도 법정 최소를 채운다")
        void missing_departmentAndEmail_requiredDone() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode view = PolicyTestSupport.updateContacts(browser,
                    "\"processorName\":\"데모재단\",\"officerDepartment\":\"사무국\",\"officerEmail\":\"privacy@example.org\"");

            // Then
            assertThat(List.of(view.get("missingRequired")
                    .toString(),
                    view.get("missingRecommended")
                            .toString()))
                    .containsExactly("[]", "[\"officerName\",\"officerPhone\"]");
        }

        @Test
        @DisplayName("직위와 성명만 있으면 연락처가 법정 최소로 남는다(직위와 열람 청구 부서는 어느 판정에도 없다)")
        void missing_nameWithoutContact_contactRequired() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode view = PolicyTestSupport.updateContacts(browser,
                    "\"processorName\":\"데모재단\",\"officerName\":\"김하늘\",\"officerTitle\":\"대표\"");

            // Then
            assertThat(List.of(view.get("missingRequired")
                    .toString(),
                    view.get("missingRecommended")
                            .toString()))
                    .containsExactly("[\"officerContact\"]",
                            "[\"officerDepartment\",\"officerPhone\",\"officerEmail\"]");
        }

        @Test
        @DisplayName("담당부서가 따로 없다고 고르면 권장 판정이 부서 이름을 보지 않아 성명·전화번호·이메일로 모두 채운다")
        void missing_noDepartment_recommendedDoneWithoutDepartment() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode view = PolicyTestSupport.updateContacts(browser,
                    "\"processorName\":\"데모재단\",\"officerName\":\"김하늘\",\"officerPhone\":\"02-123-4567\","
                            + "\"officerEmail\":\"privacy@example.org\",\"noDepartment\":true");

            // Then
            assertThat(List.of(view.get("missingRequired")
                    .toString(),
                    view.get("missingRecommended")
                            .toString()))
                    .containsExactly("[]", "[]");
        }

        @Test
        @DisplayName("아무것도 적지 않았으면 법정 최소 셋과 권장 넷이 모두 남는다")
        void missing_empty_listsAll() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode view = browser.json(browser.get(CONTACTS));

            // Then
            assertThat(List.of(view.get("missingRequired")
                    .toString(),
                    view.get("missingRecommended")
                            .toString()))
                    .containsExactly("[\"processorName\",\"officerIdentity\",\"officerContact\"]",
                            "[\"officerName\",\"officerDepartment\",\"officerPhone\",\"officerEmail\"]");
        }
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateTest {

        @Test
        @DisplayName("처리자 이름과 보호책임자를 저장하면 그 값이 적용되고 관리자가 저장한 이름으로 표시된다")
        void update_values_areStored() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode view = PolicyTestSupport.updateContacts(browser,
                    "\"processorName\":\" 데모재단 \",\"officerName\":\"김하늘\",\"officerEmail\":\"privacy@example.org\"");

            // Then
            assertThat(List.of(view.get("processorName")
                    .asString(),
                    view.get("processorNameStored")
                            .asString(),
                    view.get("officerName")
                            .asString(),
                    view.get("officerEmail")
                            .asString()))
                    .containsExactly("데모재단", "true", "김하늘", "privacy@example.org");
        }

        @Test
        @DisplayName("담당부서가 따로 없다고 고르면 담당부서를 보낸 값 대신 비우고 그 선택을 설정 변경 기록에 남긴다")
        void update_noDepartment_clearsDepartmentAndRecordsChoice() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode view = PolicyTestSupport.updateContacts(browser,
                    "\"processorName\":\"데모재단\",\"officerDepartment\":\"총무팀\",\"noDepartment\":true");

            // Then
            Long recorded = PolicyTestSupport.db()
                    .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'setting.change' AND "
                            + "(target_id = :key OR target_label = :key)")
                    .param("key", PolicyContacts.NO_DEPARTMENT_NAME)
                    .query(Long.class)
                    .single();
            assertThat(List.of(view.get("noDepartment")
                    .asString(),
                    view.get("officerDepartment")
                            .asString(),
                    String.valueOf(recorded)))
                    .containsExactly("true", "", "1");
        }

        @Test
        @DisplayName("담당부서가 따로 없다고 골라도 열람 청구 접수 부서와 연락처는 보낸 대로 저장하고 다음 저장에서 비우면 지운다")
        void update_noDepartmentWithAccessDepartment_keepsAccessDepartment() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode saved = PolicyTestSupport.updateContacts(browser,
                    "\"processorName\":\"데모재단\",\"officerDepartment\":\"총무팀\",\"accessDepartment\":\"고객지원팀\","
                            + "\"accessContact\":\"02-123-4567\",\"noDepartment\":true");
            JsonNode cleared = PolicyTestSupport.updateContacts(browser,
                    "\"processorName\":\"데모재단\",\"noDepartment\":true");

            // Then
            assertThat(List.of(saved.get("noDepartment")
                    .asString(),
                    saved.get("officerDepartment")
                            .asString(),
                    saved.get("accessDepartment")
                            .asString(),
                    saved.get("accessContact")
                            .asString(),
                    cleared.get("accessDepartment")
                            .asString(),
                    cleared.get("accessContact")
                            .asString()))
                    .containsExactly("true", "", "고객지원팀", "02-123-4567", "", "");
        }

        @Test
        @DisplayName("부서 없음을 풀면 선택을 지우고 다시 적은 부서 이름을 쓴다")
        void update_noDepartmentOff_usesEnteredDepartments() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\",\"noDepartment\":true");

            // When
            JsonNode view = PolicyTestSupport.updateContacts(browser,
                    "\"processorName\":\"데모재단\",\"officerDepartment\":\"총무팀\",\"accessDepartment\":\"민원실\",\"noDepartment\":false");

            // Then
            assertThat(List.of(view.get("noDepartment")
                    .asString(),
                    view.get("officerDepartment")
                            .asString(),
                    view.get("accessDepartment")
                            .asString()))
                    .containsExactly("false", "총무팀", "민원실");
        }

        @Test
        @DisplayName("열람 청구 접수 부서의 연락처만 있고 이름이 없으면 부서 이름 칸의 오류로 거부하고 저장하지 않는다")
        void update_accessContactWithoutDepartment_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            String version = browser.json(browser.get(CONTACTS))
                    .get("version")
                    .asString();

            // When
            MockHttpServletResponse response = browser.putJson(CONTACTS,
                    "{\"processorName\":\"데모재단\",\"accessDepartment\":\" \",\"accessContact\":\"02-123-4567\",\"version\":\""
                            + version + "\"}");

            // Then
            JsonNode error = browser.json(response)
                    .path("errors")
                    .path(0);
            assertThat(List.of(Integer.toString(response.getStatus()), error.path("field")
                    .asString(),
                    error.path("message")
                            .asString(),
                    browser.json(browser.get(CONTACTS))
                            .get("accessContact")
                            .asString()))
                    .containsExactly("400", "accessDepartment",
                            "부서 이름을 입력해 주세요. 따로 받는 부서가 없으면 \"개인정보 보호책임자(담당부서)의 연락처로 함께 받습니다\"를 선택해 주세요.",
                            "");
        }

        @Test
        @DisplayName("열람 청구를 받는 부서를 따로 둔다고 하고 이름과 연락처를 모두 비우면 부서 이름 칸의 오류로 거부한다")
        void update_separateAccessDepartmentWithoutName_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            String version = browser.json(browser.get(CONTACTS))
                    .get("version")
                    .asString();

            // When
            MockHttpServletResponse response = browser.putJson(CONTACTS,
                    "{\"processorName\":\"데모재단\",\"accessDepartment\":\" \",\"accessContact\":\"\",\"accessByOfficer\":false,"
                            + "\"version\":\"" + version + "\"}");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString()))
                    .containsExactly("400", "accessDepartment");
        }

        @Test
        @DisplayName("보호책임자의 연락처로 함께 받는다고 하면 보낸 접수 부서와 연락처를 버리고 저장한 값도 지운다")
        void update_accessByOfficer_clearsAccessDepartment() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser,
                    "\"processorName\":\"데모재단\",\"accessDepartment\":\"민원실\",\"accessContact\":\"02-123-4567\","
                            + "\"accessByOfficer\":false");

            // When
            JsonNode saved = PolicyTestSupport.updateContacts(browser,
                    "\"processorName\":\"데모재단\",\"officerDepartment\":\"총무팀\",\"accessDepartment\":\"민원실\","
                            + "\"accessContact\":\"02-123-4567\",\"accessByOfficer\":true");

            // Then
            assertThat(List.of(saved.get("officerDepartment")
                    .asString(),
                    saved.get("accessDepartment")
                            .asString(),
                    saved.get("accessContact")
                            .asString()))
                    .containsExactly("총무팀", "", "");
        }

        @Test
        @DisplayName("열람 청구 접수 부서의 이름만 적으면 저장한다")
        void update_accessDepartmentWithoutContact_isStored() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode saved = PolicyTestSupport.updateContacts(browser,
                    "\"processorName\":\"데모재단\",\"accessDepartment\":\"민원실\"");

            // Then
            assertThat(List.of(saved.get("accessDepartment")
                    .asString(),
                    saved.get("accessContact")
                            .asString()))
                    .containsExactly("민원실", "");
        }

        @Test
        @DisplayName("이메일 모양이 아니면 그 칸의 오류로 거부한다")
        void update_invalidEmail_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            String version = browser.json(browser.get(CONTACTS))
                    .get("version")
                    .asString();

            // When
            MockHttpServletResponse response = browser.putJson(CONTACTS,
                    "{\"processorName\":\"데모재단\",\"officerEmail\":\"하늘\",\"version\":\"" + version + "\"}");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString())).containsExactly("400", "officerEmail");
        }

        @Test
        @DisplayName("설정 파일에도 이름이 없는데 처리자 이름을 비우면 거부한다")
        void update_blankNameWithoutConfiguredName_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            String version = browser.json(browser.get(CONTACTS))
                    .get("version")
                    .asString();

            // When
            MockHttpServletResponse response = browser.putJson(CONTACTS,
                    "{\"processorName\":\"\",\"version\":\"" + version + "\"}");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString())).containsExactly("400", "processorName");
        }

        @Test
        @DisplayName("이름에 대괄호가 있으면 작성할 자리 표시와 헷갈려 거부한다")
        void update_nameWithBrackets_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            String version = browser.json(browser.get(CONTACTS))
                    .get("version")
                    .asString();

            // When
            MockHttpServletResponse response = browser.putJson(CONTACTS,
                    "{\"processorName\":\"[하늘]\",\"version\":\"" + version + "\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("화면이 읽은 뒤 다른 사람이 먼저 바꿨으면 409로 거부한다")
        void update_staleVersion_isConflict() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            String version = browser.json(browser.get(CONTACTS))
                    .get("version")
                    .asString();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");

            // When
            MockHttpServletResponse response = browser.putJson(CONTACTS,
                    "{\"processorName\":\"예시재단\",\"nameChange\":\"rename\",\"version\":\"" + version + "\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("시행한 문서가 있으면 처리자 이름을 바꿀 때 상호만 바뀐 것인지 영업양도·합병인지 고르지 않으면 거부한다")
        void update_renameWithoutNameChange_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);
            String version = browser.json(browser.get(CONTACTS))
                    .get("version")
                    .asString();

            // When
            MockHttpServletResponse response = browser.putJson(CONTACTS,
                    "{\"processorName\":\"예시재단\",\"version\":\"" + version + "\"}");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString())).containsExactly("400", "nameChange");
        }

        @Test
        @DisplayName("처리자 이름을 바꾸면 옛 이름과 새 이름, 바꾼 까닭을 감사 로그에 남긴다")
        void update_transfer_recordsAudit() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);

            // When
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"예시재단\",\"nameChange\":\"transfer\"");

            // Then
            assertThat(PolicyTestSupport.lastAuditDetail("policy.processor-name.change")).contains(
                    "\"from\": \"데모재단\"", "\"to\": \"예시재단\"", "\"change\": \"transfer\"");
        }

        @Test
        @DisplayName("처음 이름을 정할 때는 바꾼 까닭을 묻지 않는다")
        void update_firstName_needsNoNameChange() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");

            // Then
            assertThat(PolicyTestSupport.auditCount("policy.processor-name.change")).isZero();
        }

        @Test
        @DisplayName("시행하거나 예약한 문서가 없으면 아직 운영 전이므로 다시 바꿔도 까닭을 묻지 않는다")
        void update_renameBeforeInEffect_needsNoNameChange() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");
            PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // When
            JsonNode saved = PolicyTestSupport.updateContacts(browser, "\"processorName\":\"예시재단\"");

            // Then
            assertThat(List.of(saved.get("processorName")
                    .asString(),
                    saved.get("processorNameInEffect")
                            .asString(),
                    Long.toString(PolicyTestSupport.auditCount("policy.processor-name.change"))))
                    .containsExactly("예시재단", "false", "0");
        }

        @Test
        @DisplayName("시행한 문서가 있으면 화면에 운영을 시작했다고 알린다")
        void view_afterEnforce_isInEffect() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);

            // When
            JsonNode view = browser.json(browser.get(CONTACTS));

            // Then
            assertThat(view.get("processorNameInEffect")
                    .asBoolean()).isTrue();
        }

        @Test
        @DisplayName("범용 사이트 설정 API로는 바꿀 수 없다(409 setting-read-only)")
        void update_throughGenericSettingsApi_isReadOnly() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            MockHttpServletResponse response = browser.putJson(
                    "/api/admin/settings/" + PolicyContacts.PROCESSOR_NAME.name(), "{\"value\":\"데모재단\"}");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .path("code")
                    .asString())).containsExactly("409", "setting-read-only");
        }
    }

    @Nested
    @DisplayName("문서와의 연결 테스트")
    class DocumentsTest {

        @Test
        @DisplayName("처리자 이름을 바꾸면 시행 중인 처리방침에 갱신 필요가 뜬다")
        void changedName_marksCurrentPolicyOutdated() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);

            // When
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"예시재단\",\"nameChange\":\"rename\"");

            // Then
            assertThat(documents.changedFacts(PolicyKind.PRIVACY_POLICY)).contains(PolicyContacts.FACT_PROCESSOR_NAME);
        }

        @Test
        @DisplayName("담당부서를 바꾸면 처리방침은 갱신 필요지만, 담당부서를 적지 않는 내부 관리계획은 아니다")
        void changedDepartment_marksOnlyPrivacyPolicyOutdated() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser,
                    "\"processorName\":\"데모재단\",\"officerDepartment\":\"사무국\"");
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);
            PolicyTestSupport.createEnforced(browser, PolicyKind.INTERNAL_PLAN, FILLED, TODAY);

            // When
            PolicyTestSupport.updateContacts(browser,
                    "\"processorName\":\"데모재단\",\"officerDepartment\":\"총무팀\"");

            // Then
            assertThat(List.of(documents.changedFacts(PolicyKind.PRIVACY_POLICY), documents.changedFacts(
                    PolicyKind.INTERNAL_PLAN))).containsExactly(List.of(PolicyContacts.FACT_OFFICER_DEPARTMENT),
                            List.of());
        }

        @Test
        @DisplayName("보호책임자를 바꿔도 갱신 필요가 뜨고, 사실에는 개인정보 대신 요약값만 남는다")
        void changedOfficer_marksOutdatedWithDigestOnly() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\",\"officerName\":\"김하늘\"");
            JsonNode enforced = PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);

            // When
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\",\"officerName\":\"이바다\"");

            // Then
            JsonNode detail = browser.json(browser.get(PolicyTestSupport.BASE + "/" + enforced.get("id")
                    .asLong()));
            assertThat(List.of(detail.get("outdated")
                    .asBoolean(),
                    detail.get("facts")
                            .toString()
                            .contains("이바다")))
                    .containsExactly(true, false);
        }

        @Test
        @DisplayName("직전 버전을 복사한 초안의 본문에 지금 이름이 없으면 processorNameMissing으로 알린다")
        void copiedDraftWithOldName_reportsNameMissing() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"예시재단\",\"nameChange\":\"rename\"");

            // When
            JsonNode copied = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(copied.get("processorNameMissing")
                    .asBoolean()).isTrue();
        }

        @Test
        @DisplayName("이름만 바꾼 새 버전 도우미는 복사한 본문의 옛 이름을 지금 이름으로 바꾼 본문을 주고 저장하지 않는다")
        void processorRename_copiedDraft_replacesOldName() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY,
                    "<h2>처리 목적</h2><p>데모재단은 문의에 답하기 위해 처리합니다.</p>", TODAY);
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"예시상사\",\"nameChange\":\"rename\"");
            JsonNode copied = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // When
            JsonNode renamed = browser.json(browser.get(PolicyTestSupport.BASE + "/" + copied.get("id")
                    .asLong() + "/processor-rename"));

            // Then
            assertThat(List.of(copied.get("renameFrom")
                    .asString(),
                    renamed.get("bodyHtml")
                            .asString(),
                    renamed.get("count")
                            .asString(),
                    browser.json(browser.get(PolicyTestSupport.BASE + "/" + copied.get("id")
                            .asLong()))
                            .get("bodyHtml")
                            .asString()))
                    .containsExactly("데모재단", "<h2>처리 목적</h2><p>예시상사는 문의에 답하기 위해 처리합니다.</p>", "1",
                            "<h2>처리 목적</h2><p>데모재단은 문의에 답하기 위해 처리합니다.</p>");
        }

        @Test
        @DisplayName("바꿀 옛 이름이 없으면 이름만 바꾼 새 버전 도우미를 쓸 수 없다")
        void processorRename_sameName_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY,
                    "<h2>처리 목적</h2><p>데모재단은 문의에 답하기 위해 처리합니다.</p>", TODAY);
            JsonNode copied = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // When
            MockHttpServletResponse response = browser.get(PolicyTestSupport.BASE + "/" + copied.get("id")
                    .asLong() + "/processor-rename");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("비어 있는 법정 최소의 공용 값을 상세에 알려 화면이 사이트 설정으로 가는 링크를 보이게 한다")
        void draft_withoutContacts_listsMissingContacts() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");

            // When
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(draft.get("missingContacts")
                    .toString()).isEqualTo("[\"officerIdentity\",\"officerContact\"]");
        }

        @Test
        @DisplayName("담당부서가 따로 없어도 적은 열람 청구 접수 부서가 처리방침 초안에 들어가고 담당부서 줄은 없다")
        void draft_noDepartmentWithAccessDepartment_writesAccessDepartment() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser,
                    "\"processorName\":\"데모재단\",\"officerName\":\"김하늘\",\"officerPhone\":\"02-000-0000\","
                            + "\"officerDepartment\":\"총무팀\",\"accessDepartment\":\"고객지원팀\","
                            + "\"accessContact\":\"02-123-4567\",\"noDepartment\":true");

            // When
            String html = PolicyTestSupport.createComposed(browser, PolicyKind.PRIVACY_POLICY)
                    .get("bodyHtml")
                    .asString();

            // Then
            assertThat(html).contains("열람청구를 접수·처리하는 부서: 고객지원팀(02-123-4567)")
                    .contains("개인정보 보호책임자: 김하늘, 전화번호 02-000-0000")
                    .doesNotContain("총무팀");
        }

        @Test
        @DisplayName("공개 처리방침은 그 버전을 시행할 때의 처리자 이름을 제목에 쓰도록 준다")
        void publicView_hasProcessorNameOfVersion() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"데모재단\"");
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, FILLED, TODAY);
            PolicyTestSupport.updateContacts(browser, "\"processorName\":\"예시재단\",\"nameChange\":\"rename\"");

            // When
            String name = documents.currentPrivacyPolicy(Locale.KOREAN)
                    .processorName();

            // Then
            assertThat(name).isEqualTo("데모재단");
        }
    }
}
