package dev.isaacwell.kasl.policy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestPolicyFacts;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 이용약관의 초안 작성 도우미: 가입 방식에 따른 질문, 처음 값이 없는 AI·자동 프로그램 질문, 답과 설정이 빠졌을 때의 거부, 답으로 만든 초안.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class TermsQuestionsTest {

    private static final String QUESTIONS = PolicyTestSupport.QUESTIONS + "?kind=TERMS";

    private static final String CREATE = "{\"kind\":\"TERMS\",\"source\":\"ANSWERS\"}";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private TestPolicyFacts.Mutable facts;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Settings settings;

    @Autowired
    private PolicyDocuments documents;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        facts.clear();
    }

    @AfterEach
    void restore() {
        // 같은 앱을 쓰는 다른 테스트에 사실과 설정이 남지 않게 한다.
        PolicyTestSupport.clearContacts(settings);
        // 사이트 이름은 한 번 정하면 비울 수 없어 테이블에서 지운다
        PolicyTestSupport.db()
                .sql("DELETE FROM kasl.setting WHERE key = :key")
                .param("key", SiteSettings.SITE_NAME.name())
                .update();
        settings.invalidate();
        facts.clear();
    }

    /** 질문 하나에 답한다. 최고관리자의 답 저장 요청이다. */
    private static void answer(AdminBrowser browser, String id, String field, String value) {
        JsonNode view = browser.json(browser.get(QUESTIONS));
        MockHttpServletResponse response = browser.putJson(PolicyTestSupport.QUESTIONS,
                PolicyTestSupport.json(Map.of("kind", "TERMS", "version", view.path("version")
                        .asLong(), "answers", Map.of(id, Map.of("fields", Map.of(field, value))))));
        assertThat(response.getStatus()).as("답 저장 응답")
                .isEqualTo(200);
    }

    /** 물건과 디지털 콘텐츠를 누구에게나 정기 결제로도 파는 사이트로 만든다. */
    private void useSales() {
        facts.put("sales.kinds", "goods,digital");
        facts.put("sales.buyers", "anyone");
        facts.put("sales.recurring", "prorated-refund");
        facts.put("sales.escrow", "deposit");
        facts.put("sales.contact", "02-0000-0000, shop@example.org");
    }

    private static List<String> texts(JsonNode list, String field) {
        return list.valueStream()
                .map(item -> field.isEmpty()
                        ? item.asString()
                        : item.path(field)
                                .asString())
                .toList();
    }

    @Nested
    @DisplayName("view 테스트")
    class ViewTest {

        @ParameterizedTest
        @CsvSource({"open, terms-automated-signup",
                "approval, 'terms-automated-signup,terms-eligibility'",
                "invite, 'terms-automated-signup,terms-eligibility'",
                "closed, terms-automated-signup"})
        @DisplayName("가입할 수 있는 사람은 승인제와 초대제에서만 묻고, 지금 가입 방식을 함께 준다")
        void view_signupMode_selectsQuestions(String mode, String expected) {
            // Given
            facts.useSignupMode(mode);
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode view = browser.json(browser.get(QUESTIONS));

            // Then
            assertThat(String.join(",", texts(view.path("questions"), "id"))).isEqualTo(expected);
            assertThat(view.at("/known/terms/signupMode")
                    .asString()).isEqualTo(mode);
        }

        @ParameterizedTest
        @CsvSource({"comment, ''", "'comment,photo', terms-post-kind", "photo, terms-post-kind"})
        @DisplayName("회원 모듈이 없는 사이트에는 가입에 관한 것을 묻지 않고, 댓글이 아닌 게시물이 있을 때만 게시물의 종류를 묻는다")
        void view_withoutMembers_asksNoSignupQuestion(String targets, String expected) {
            // Given
            facts.put("report.targets", targets);
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode view = browser.json(browser.get(QUESTIONS));

            // Then
            assertThat(List.of(String.join(",", texts(view.path("questions"), "id")), view.at(
                    "/known/terms/signupMode")
                    .isNull())).containsExactly(expected, true);
        }

        @ParameterizedTest
        @CsvSource({"open, , 'terms-automated-signup,terms-sales-withdrawal,terms-sales-shipping'",
                ", comment, 'terms-sales-withdrawal,terms-sales-shipping'",
                ", , 'terms-sales-withdrawal,terms-sales-shipping'"})
        @DisplayName("물건을 파는 사이트에는 청약철회 기간과 처음 배송비만 더 묻고, 파는 것과 정기 결제는 이미 정한 항목으로 준다")
        void view_sellingGoods_asksWithdrawalPeriodAndShipping(@Nullable String mode, @Nullable String targets,
                String expected) {
            // Given
            if (mode != null) {
                facts.useSignupMode(mode);
            }
            if (targets != null) {
                facts.put("report.targets", targets);
            }
            useSales();
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode view = browser.json(browser.get(QUESTIONS));

            // Then
            JsonNode sales = view.at("/known/terms/sales");
            assertThat(List.of(String.join(",", texts(view.path("questions"), "id")), String.join(",",
                    texts(sales.path("kinds"), "")),
                    sales.path("buyers")
                            .asString(),
                    sales.path("recurring")
                            .asString(),
                    sales.path("escrow")
                            .asString(),
                    sales.path("contact")
                            .asString()))
                    .containsExactly(expected, "goods,digital", "anyone", "prorated-refund", "deposit",
                            "02-0000-0000, shop@example.org");
        }

        @Test
        @DisplayName("배송하는 물건을 팔지 않으면 배송비를 묻지 않는다")
        void view_sellingDigital_doesNotAskShipping() {
            // Given
            useSales();
            facts.put("sales.kinds", "digital");
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode view = browser.json(browser.get(QUESTIONS));

            // Then
            assertThat(texts(view.path("questions"), "id")).containsExactly("terms-sales-withdrawal");
        }

        @Test
        @DisplayName("AI·자동 프로그램 질문은 처음 값이 없고 사유를 받지 않는다")
        void view_automatedSignup_hasNoInitialValue() {
            // Given
            facts.useSignupMode("open");
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode question = browser.json(browser.get(QUESTIONS))
                    .at("/questions/0");

            // Then
            assertThat(List.of(question.path("state")
                    .asString(),
                    question.path("answer")
                            .isNull(),
                    question.path("lawGap")
                            .asBoolean()))
                    .containsExactly("unanswered", true, false);
        }

        @Test
        @DisplayName("처리방침의 답만 저장했으면 이용약관의 답을 저장한 시각은 없다")
        void view_onlyPrivacyAnswered_hasNoSavedTime() {
            // Given
            facts.useSignupMode("open");
            AdminBrowser browser = admins.loginAsSuperAdmin();
            PolicyTestSupport.fillAnswers(browser, PolicyKind.PRIVACY_POLICY);

            // When
            JsonNode view = browser.json(browser.get(QUESTIONS));

            // Then
            assertThat(view.path("updatedAt")
                    .isNull()).isTrue();
        }

        @Test
        @DisplayName("답을 다시 저장하면 저장한 시각이 방금 저장한 때로 바뀐다")
        void view_savedAgain_showsLatestSavedTime() {
            // Given
            facts.useSignupMode("open");
            AdminBrowser browser = admins.loginAsSuperAdmin();
            answer(browser, "terms-automated-signup", "choice", "allow");
            clock.advance(Duration.ofMinutes(5));
            answer(browser, "terms-automated-signup", "choice", "disallow");

            // When
            JsonNode view = browser.json(browser.get(QUESTIONS));

            // Then
            assertThat(view.path("updatedAt")
                    .asString()).isEqualTo(clock.instant()
                            .toString());
        }
    }

    @Nested
    @DisplayName("preview 테스트")
    class PreviewTest {

        @ParameterizedTest
        @CsvSource({"disallow, 사람이 직접 가입하고 이용합니다", "allow, 자동 프로그램"})
        @DisplayName("AI·자동 프로그램 질문에서 고른 선택지의 조항을 초안에 넣기 전에 보인다")
        void preview_automatedSignup_showsChosenClause(String choice, String expected) {
            // Given
            facts.useSignupMode("open");
            AdminBrowser browser = admins.loginAsSuperAdmin();
            String body = PolicyTestSupport.json(Map.of("kind", "TERMS", "full", false, "answers",
                    Map.of("terms-automated-signup", Map.of("fields", Map.of("choice", choice)))));

            // When
            JsonNode question = browser.json(browser.postJson(PolicyTestSupport.QUESTIONS + "/preview", body))
                    .at("/questions/0");

            // Then
            assertThat(question.path("paragraphs")
                    .toString()).contains(expected);
        }

        @ParameterizedTest
        @CsvSource({"statutory, , 7일 안에", "longer, 14, 14일 안에"})
        @DisplayName("청약철회 기간의 답이 들어간 조항을 초안에 넣기 전에 보인다")
        void preview_withdrawal_showsPeriodInClause(String choice, @Nullable String days, String expected) {
            // Given
            useSales();
            AdminBrowser browser = admins.loginAsSuperAdmin();
            Map<String, String> fields = days == null
                    ? Map.of("choice", choice)
                    : Map.of("choice", choice, "withdrawal-days", days);
            String body = PolicyTestSupport.json(Map.of("kind", "TERMS", "full", false, "answers",
                    Map.of("terms-sales-withdrawal", Map.of("fields", fields))));

            // When
            JsonNode question = browser.json(browser.postJson(PolicyTestSupport.QUESTIONS + "/preview", body))
                    .at("/questions/0");

            // Then
            assertThat(question.path("paragraphs")
                    .toString()).contains("문서를 받은 날부터 " + expected);
        }
    }

    @Nested
    @DisplayName("save 테스트")
    class SaveTest {

        @ParameterizedTest
        @CsvSource({"7, 400", "8, 200", "365, 200", "366, 400"})
        @DisplayName("청약철회 기간을 더 길게 약속하면 법이 정한 7일보다 긴 일수만 받는다")
        void save_withdrawalDays_mustExceedStatutory(String days, int expected) {
            // Given
            useSales();
            AdminBrowser browser = admins.loginAsSuperAdmin();
            JsonNode view = browser.json(browser.get(QUESTIONS));

            // When
            MockHttpServletResponse response = browser.putJson(PolicyTestSupport.QUESTIONS,
                    PolicyTestSupport.json(Map.of("kind", "TERMS", "version", view.path("version")
                            .asLong(), "answers",
                            Map.of("terms-sales-withdrawal", Map.of("fields",
                                    Map.of("choice", "longer", "withdrawal-days", days))))));

            // Then
            assertThat(response.getStatus()).isEqualTo(expected);
        }
    }

    @Nested
    @DisplayName("createDraft 테스트")
    class CreateDraftTest {

        @Test
        @DisplayName("답과 사이트 이름, 운영자 이름이 없으면 초안을 만들지 않고 빠진 것을 알린다")
        void createDraft_noAnswers_isRejected() {
            // Given
            facts.useSignupMode("approval");
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.postJson(PolicyTestSupport.BASE, CREATE);

            // Then
            JsonNode body = browser.json(response);
            assertThat(response.getStatus()).isEqualTo(409);
            assertThat(body.path("code")
                    .asString()).isEqualTo("policy-draft-incomplete");
            assertThat(texts(body.at("/missing/questions"), "id")).containsExactly("terms-automated-signup",
                    "terms-eligibility");
            assertThat(texts(body.at("/missing/settings"), "")).contains("SITE_NAME");
        }

        @Test
        @DisplayName("모두 답하면 고른 조항과 적은 글, 운영자와 사이트의 이름이 든 초안을 만든다")
        void createDraft_allAnswered_fillsClauses() {
            // Given
            facts.useSignupMode("approval");
            settings.set(SiteSettings.SITE_NAME, "ko", "데모재단 홈페이지", SettingChange.withoutReason());
            AdminBrowser browser = admins.loginAsSuperAdmin();
            PolicyTestSupport.fillMissing(browser, PolicyKind.TERMS);

            // When
            MockHttpServletResponse response = browser.postJson(PolicyTestSupport.BASE, CREATE);

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
            assertThat(browser.json(response)
                    .path("bodyHtml")
                    .asString()).contains("데모재단(이하 \"운영자\")가 데모재단 홈페이지(이하 \"사이트\")에서",
                            "<strong>이 사이트의 회원 계정은 사람이 직접 가입하고 이용합니다.", "가입할 수 있는 사람은 다음과 같습니다: 정한 내용.",
                            "<ol>")
                    .doesNotContain("[작성 필요");
        }

        @Test
        @DisplayName("회원 모듈이 없는 사이트는 가입에 관한 답 없이 게시물을 올리는 사람에게 적용되는 초안을 만든다")
        void createDraft_withoutMembers_createsGuestTerms() {
            // Given
            facts.useGuestComments();
            settings.set(SiteSettings.SITE_NAME, "ko", "데모재단 홈페이지", SettingChange.withoutReason());
            AdminBrowser browser = admins.loginAsSuperAdmin();
            PolicyTestSupport.fillMissing(browser, PolicyKind.TERMS);

            // When
            MockHttpServletResponse response = browser.postJson(PolicyTestSupport.BASE, CREATE);

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
            assertThat(browser.json(response)
                    .path("bodyHtml")
                    .asString()).contains("\"게시물\"은 작성자가 사이트에 올린 댓글입니다.", "제11조(문의와 분쟁의 해결)")
                    .doesNotContain("[작성 필요", "회원");
        }

        @Test
        @DisplayName("답 끝에 적은 마침표와 공백은 문장의 마침표와 겹치지 않는다")
        void createDraft_answersEndingWithPeriod_haveSinglePeriod() {
            // Given
            facts.useSignupMode("approval");
            settings.set(SiteSettings.SITE_NAME, "ko", "데모재단 홈페이지", SettingChange.withoutReason());
            AdminBrowser browser = admins.loginAsSuperAdmin();
            answer(browser, "terms-eligibility", "text", "데모재단의 후원 회원. ");
            PolicyTestSupport.fillMissing(browser, PolicyKind.TERMS);

            // When
            MockHttpServletResponse response = browser.postJson(PolicyTestSupport.BASE, CREATE);

            // Then
            assertThat(browser.json(response)
                    .path("bodyHtml")
                    .asString()).contains("가입할 수 있는 사람은 다음과 같습니다: 데모재단의 후원 회원.")
                    .doesNotContain("..", "회원. .");
        }
    }

    @Nested
    @DisplayName("changedFacts 테스트")
    class ChangedFactsTest {

        private static final String BODY = "<p>본문</p>";

        /** 시행 중인 문서 셋(이용약관, 처리방침, 내부 관리계획)을 만든다. */
        private void enforceDocuments() {
            facts.useSignupMode("open");
            facts.put("member.dormant-purge", "P1Y");
            facts.put("member.dormant-notice", "P30D");
            settings.set(SiteSettings.SITE_NAME, "ko", "데모재단 홈페이지", SettingChange.withoutReason());
            AdminBrowser browser = admins.loginAsSuperAdmin();
            PolicyTestSupport.fillSettings(browser);
            for (PolicyKind kind : List.of(PolicyKind.TERMS, PolicyKind.PRIVACY_POLICY, PolicyKind.INTERNAL_PLAN)) {
                PolicyTestSupport.createEnforced(browser, kind, BODY, PolicyTestSupport.TODAY);
            }
        }

        private List<List<String>> changed() {
            return List.of(documents.changedFacts(PolicyKind.TERMS), documents.changedFacts(PolicyKind.PRIVACY_POLICY),
                    documents.changedFacts(PolicyKind.INTERNAL_PLAN));
        }

        @Test
        @DisplayName("사이트 이름을 바꾸면 이용약관에만 갱신 필요가 뜬다")
        void changedSiteName_marksOnlyTermsOutdated() {
            // Given
            enforceDocuments();

            // When
            settings.set(SiteSettings.SITE_NAME, "ko", "예시재단 홈페이지", SettingChange.withoutReason());

            // Then
            assertThat(changed()).containsExactly(List.of(PolicyContacts.FACT_SITE_NAME), List.of(), List.of());
        }

        @Test
        @DisplayName("회원이 없는 사이트의 약관은 게시물의 종류를 적으므로, 신고·임시조치를 하는 콘텐츠가 바뀌면 이용약관에만 갱신 필요가 뜬다")
        void changedReportTargets_guestTerms_marksOnlyTermsOutdated() {
            // Given
            facts.useGuestComments();
            AdminBrowser browser = admins.loginAsSuperAdmin();
            PolicyTestSupport.fillSettings(browser);
            for (PolicyKind kind : List.of(PolicyKind.TERMS, PolicyKind.PRIVACY_POLICY, PolicyKind.INTERNAL_PLAN)) {
                PolicyTestSupport.createEnforced(browser, kind, BODY, PolicyTestSupport.TODAY);
            }

            // When
            facts.put("report.targets", "comment,guest-post");

            // Then
            assertThat(changed()).containsExactly(List.of("report.targets"), List.of(), List.of());
        }

        @Test
        @DisplayName("회원 약관의 문장은 신고·임시조치를 하는 콘텐츠의 종류를 적지 않으므로, 그것이 바뀌어도 갱신 필요가 아니다")
        void changedReportTargets_memberTerms_isIgnored() {
            // Given
            enforceDocuments();

            // When
            facts.useReportTargets();

            // Then
            assertThat(changed()).containsExactly(List.of(), List.of(), List.of());
        }

        @Test
        @DisplayName("장기 미이용 삭제를 미리 알리는 기간을 바꾸면 이용약관에만 갱신 필요가 뜬다")
        void changedDormantNotice_marksOnlyTermsOutdated() {
            // Given
            enforceDocuments();

            // When
            facts.put("member.dormant-notice", "P60D");

            // Then
            assertThat(changed()).containsExactly(List.of("member.dormant-notice"), List.of(), List.of());
        }
    }
}
