package dev.isaacwell.kasl.policy;

import static dev.isaacwell.kasl.policy.PolicyTestSupport.BASE;
import static dev.isaacwell.kasl.policy.PolicyTestSupport.TODAY;
import static org.assertj.core.api.Assertions.assertThat;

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
import java.util.List;
import java.util.Map;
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
 * 문서를 시행한 뒤 사이트 설정이 바뀌어 템플릿에 항목이 새로 생기거나 없어진 초안: 새 항목을 보이고 제자리에 넣고, 넣지 않고 시행하려 하면 그 항목을 알린다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PolicyNewSectionsApiTest {

    private static final String GUESTS = "제18조(비회원이 쓴 댓글)";

    private static final String DISPUTES = "제17조(문의와 분쟁의 해결)";

    private static final String CHILDREN = "14세 미만 아동의 개인정보 처리에 관한 사항";

    private static final String GUEST_SECTION = "guest-section";

    private static final String OWN_BODY = "<p>우리 사이트의 약관입니다.</p>";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private PolicyDocuments documents;

    @Autowired
    private TestPolicyFacts.Mutable facts;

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
        // 이용약관의 초안에 꼭 적는 값
        settings.set(SiteSettings.SITE_NAME, "ko", "데모재단 홈페이지", SettingChange.withoutReason());
    }

    @AfterEach
    void restore() {
        facts.clear();
        PolicyTestSupport.clearContacts(settings);
        // 사이트 이름은 한 번 정하면 비울 수 없어 테이블에서 지운다
        PolicyTestSupport.db()
                .sql("DELETE FROM kasl.setting WHERE key = :key")
                .param("key", SiteSettings.SITE_NAME.name())
                .update();
        settings.invalidate();
    }

    private AdminBrowser createSuperAdminBrowser() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    /** 도우미로 만든 문서를 손대지 않고(편집기에서만 채울 자리만 채워) 시행하고, 그 버전을 복사한 초안을 만든다. */
    private static JsonNode createCopyOfEnforced(AdminBrowser browser, PolicyKind kind, Runnable change) {
        JsonNode draft = PolicyTestSupport.createComposed(browser, kind);
        String body = draft.get("bodyHtml")
                .asString();
        if (body.contains(PolicyDocuments.PLACEHOLDER_MARK)) {
            draft = PolicyTestSupport.updateBody(browser, draft, body.replaceAll("\\[작성 필요[^\\]]*\\]", "적은 내용"));
        }
        assertThat(PolicyTestSupport.enforce(browser, draft, TODAY)
                .getStatus()).as("첫 버전의 시행 응답")
                .isEqualTo(200);
        change.run();
        return PolicyTestSupport.createDraft(browser, kind);
    }

    /** 회원 댓글만 받는 채로 도우미의 약관을 시행한 뒤 비회원 댓글을 켜고 만든 새 초안. */
    private JsonNode createTermsDraftAfterGuests(AdminBrowser browser) {
        facts.useSignupMode("open");
        facts.useReportTargets();
        facts.put("comment.member", "ip-hash");
        return createCopyOfEnforced(browser, PolicyKind.TERMS, facts::useGuestComments);
    }

    private static JsonNode view(AdminBrowser browser, JsonNode draft) {
        MockHttpServletResponse response = browser.get(BASE + "/" + draft.get("id")
                .asLong() + "/sections");
        assertThat(response.getStatus()).as("항목 조회 응답")
                .isEqualTo(200);
        return browser.json(response);
    }

    private static List<String> headings(JsonNode view) {
        return view.path("sections")
                .valueStream()
                .map(section -> section.get("heading")
                        .asString())
                .toList();
    }

    private static List<String> editedHeadings(JsonNode view) {
        return view.path("sections")
                .valueStream()
                .filter(section -> section.get("edited")
                        .asBoolean())
                .map(section -> section.get("heading")
                        .asString())
                .toList();
    }

    private static String state(JsonNode view, String heading) {
        return view.path("sections")
                .valueStream()
                .filter(section -> section.get("heading")
                        .asString()
                        .equals(heading))
                .map(section -> section.path("state")
                        .asString("없음"))
                .findFirst()
                .orElse("목록에 없음");
    }

    private static MockHttpServletResponse regenerate(AdminBrowser browser, JsonNode draft, String heading) {
        return browser.postJson(BASE + "/" + draft.get("id")
                .asLong() + "/sections/regenerate", PolicyTestSupport.json(
                        Map.of("heading", heading, "lockVersion",
                                draft.get("lockVersion")
                                        .asLong())));
    }

    private static MockHttpServletResponse remove(AdminBrowser browser, JsonNode draft, String heading) {
        return browser.postJson(BASE + "/" + draft.get("id")
                .asLong() + "/sections/remove", PolicyTestSupport.json(
                        Map.of("heading", heading, "lockVersion", draft
                                .get("lockVersion")
                                .asLong())));
    }

    /** 배송하는 물건을 파는 사이트: 약관의 끝에 판매의 조가 붙는다. */
    private void sell() {
        facts.put("sales.kinds", "goods");
        facts.put("sales.buyers", "members");
        facts.put("sales.recurring", "none");
        facts.put("sales.contact", "02-0000-0000 / shop@example.org");
        facts.put("sales.escrow", "deposit");
    }

    /** 비회원 댓글을 받는 채로 도우미의 약관을 시행한 뒤 비회원 댓글을 끄고 만든 새 초안. */
    private JsonNode createTermsDraftWithoutGuests(AdminBrowser browser, Runnable others) {
        facts.useSignupMode("open");
        facts.useGuestComments();
        facts.put("comment.member", "ip-hash");
        others.run();
        return createCopyOfEnforced(browser, PolicyKind.TERMS, () -> {
            facts.clear();
            facts.useSignupMode("open");
            facts.useReportTargets();
            facts.put("comment.member", "ip-hash");
            others.run();
        });
    }

    private static List<String> bodyHeadings(JsonNode document) {
        return PolicyTestSupport.headings(document.get("bodyHtml")
                .asString());
    }

    /** 묻는 것마다 첫 답을 하고 본문을 확인해 오늘 시행하는 요청. */
    private static Map<String, @Nullable Object> request(AdminBrowser browser, JsonNode draft) {
        Map<String, @Nullable Object> request = PolicyTestSupport.enforceRequest(browser, draft, TODAY);
        request.put("earlyReason", "테스트에서 바로 시행");
        return request;
    }

    /** 시행 화면이 묻는 것 가운데 빠진 항목과 비회원 댓글의 조. */
    private static List<String> missingSections(AdminBrowser browser, JsonNode draft) {
        return PolicyTestSupport.questionIds(PolicyTestSupport.enforcement(browser, draft))
                .stream()
                .filter(id -> id.startsWith("section:") || id.equals(GUEST_SECTION))
                .toList();
    }

    @Nested
    @DisplayName("kinds 테스트")
    class KindsTest {

        private static boolean blocked(AdminBrowser browser) {
            return browser.json(browser.get(BASE + "/kinds"))
                    .get("guestCommentsBlocked")
                    .asBoolean();
        }

        @Test
        @DisplayName("비회원 댓글을 켰는데 시행 중인 약관이 비회원이 쓴 댓글을 다루지 않으면 막혀 있다고 알린다")
        void kinds_guestsNotCovered_isBlocked() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            facts.useSignupMode("open");
            facts.useReportTargets();
            facts.put("comment.member", "ip-hash");
            boolean before = blocked(browser);

            // When
            createCopyOfEnforced(browser, PolicyKind.TERMS, facts::useGuestComments);

            // Then
            assertThat(List.of(before, blocked(browser))).containsExactly(false, true);
        }
    }

    @Nested
    @DisplayName("sections 테스트")
    class SectionsTest {

        @Test
        @DisplayName("시행한 뒤 설정이 바뀌어 새로 생긴 조를 템플릿 차례의 자리에 넣을 항목으로 보인다")
        void sections_newArticle_isListedAsMissing() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = createTermsDraftAfterGuests(browser);

            // When
            JsonNode view = view(browser, draft);

            // Then
            assertThat(headings(view)).hasSize(18)
                    .endsWith(DISPUTES, GUESTS);
            assertThat(List.of(state(view, DISPUTES), state(view, GUESTS))).containsExactly("PRESENT", "MISSING");
        }

        @Test
        @DisplayName("시행 중인 버전을 복사한 초안에서 고치지 않은 조는 직접 수정한 항목이 아니다")
        void sections_copiedUntouched_isNotEdited() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = createTermsDraftAfterGuests(browser);

            // When
            List<String> edited = editedHeadings(view(browser, draft));

            // Then
            assertThat(edited).isEmpty();
        }

        @Test
        @DisplayName("답 없이 처음부터 쓴 초안에서도 템플릿과 내용이 같은 항목은 직접 수정한 항목으로 보지 않는다")
        void sections_blankDraftSameAsTemplate_isNotEdited() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.INTERNAL_PLAN);
            JsonNode saved = PolicyTestSupport.updateBody(browser, draft, PolicyTestSupport.templateHtml(browser,
                    draft));

            // When
            JsonNode view = view(browser, saved);

            // Then
            assertThat(editedHeadings(view)).isEmpty();
            assertThat(headings(view)).hasSizeGreaterThan(17);
        }

        @Test
        @DisplayName("템플릿에서 없어진 조와 관리자가 직접 더한 조를 구분하고, 둘 다 본문에 그대로 둔다")
        void sections_retiredAndOwn_areDistinguished() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            facts.useSignupMode("open");
            facts.useGuestComments();
            JsonNode copied = createCopyOfEnforced(browser, PolicyKind.TERMS, () -> {
                facts.clear();
                facts.useSignupMode("open");
                facts.useReportTargets();
            });
            JsonNode draft = PolicyTestSupport.updateBody(browser, copied, copied.get("bodyHtml")
                    .asString() + "<h2>제19조(주차)</h2><p>주차장은 없습니다.</p>");

            // When
            JsonNode view = view(browser, draft);

            // Then
            assertThat(List.of(state(view, GUESTS), state(view, "제19조(주차)"))).containsExactly("RETIRED", "OWN");
            assertThat(headings(view)).endsWith(GUESTS, "제19조(주차)");
        }

        @Test
        @DisplayName("관리자가 조를 더해 번호를 고쳤으면 제목으로 같은 조를 찾고, 번호가 템플릿과 다르다고 알린다")
        void sections_renumbered_matchesByTitle() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            facts.useSignupMode("open");
            facts.useGuestComments();
            JsonNode draft = PolicyTestSupport.createComposed(browser, PolicyKind.TERMS);
            JsonNode renumbered = PolicyTestSupport.updateBody(browser, draft, draft.get("bodyHtml")
                    .asString()
                    .replace("<h2>" + GUESTS, "<h2>제18조(주차)</h2><p>주차장은 없습니다.</p><h2>제19조(비회원이 쓴 댓글)"));

            // When
            JsonNode view = view(browser, renumbered);

            // Then
            assertThat(headings(view)).hasSize(19)
                    .endsWith("제18조(주차)", "제19조(비회원이 쓴 댓글)");
            assertThat(state(view, "제19조(비회원이 쓴 댓글)")).isEqualTo("PRESENT");
            assertThat(view.path("numbersDiffer")
                    .asBoolean()).isTrue();
        }

        @Test
        @DisplayName("처리방침에 새로 생긴 가운데 항목도 앞 항목의 바로 뒤에 보인다")
        void sections_privacyNewMiddleSection_isListedInOrder() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            facts.useSignupMode("open");
            JsonNode draft = createCopyOfEnforced(browser, PolicyKind.PRIVACY_POLICY, facts::enableUnder14);

            // When
            JsonNode view = view(browser, draft);

            // Then
            List<String> headings = headings(view);
            assertThat(state(view, CHILDREN)).isEqualTo("MISSING");
            assertThat(headings.get(headings.indexOf(CHILDREN) - 1)).startsWith("개인정보의 처리 목적");
        }
    }

    @Nested
    @DisplayName("regenerateSection 테스트")
    class RegenerateSectionTest {

        @Test
        @DisplayName("새로 생긴 조를 넣으면 앞 조의 뒤에 들어가고 다른 조는 그대로다")
        void regenerateSection_missing_insertsInOrder() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = createTermsDraftAfterGuests(browser);

            // When
            MockHttpServletResponse response = regenerate(browser, draft, GUESTS);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            JsonNode updated = browser.json(response);
            assertThat(updated.get("bodyHtml")
                    .asString()).startsWith(draft.get("bodyHtml")
                            .asString());
            assertThat(bodyHeadings(updated)).hasSize(18)
                    .endsWith(DISPUTES, GUESTS);
            assertThat(PolicyTestSupport.lastAuditDetail("policy.draft.section-regenerate")).contains(
                    "\"inserted\": true");
        }

        @Test
        @DisplayName("처리방침의 가운데 항목은 템플릿 차례의 자리에 들어간다")
        void regenerateSection_missingMiddle_insertsBetween() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            facts.useSignupMode("open");
            JsonNode draft = createCopyOfEnforced(browser, PolicyKind.PRIVACY_POLICY, facts::enableUnder14);

            // When
            JsonNode updated = browser.json(regenerate(browser, draft, CHILDREN));

            // Then
            assertThat(bodyHeadings(updated)).containsExactlyElementsOf(PolicyTestSupport.headings(PolicyTestSupport
                    .templateHtml(browser, updated)));
        }

        @Test
        @DisplayName("번호를 고친 조를 다시 만들어도 관리자가 정한 번호를 지킨다")
        void regenerateSection_renumbered_keepsNumber() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            facts.useSignupMode("open");
            facts.useGuestComments();
            JsonNode draft = PolicyTestSupport.createComposed(browser, PolicyKind.TERMS);
            JsonNode renumbered = PolicyTestSupport.updateBody(browser, draft, draft.get("bodyHtml")
                    .asString()
                    .replace("<h2>" + GUESTS + "</h2>", "<h2>제19조(비회원이 쓴 댓글)</h2><p>고친 문장</p>"));

            // When
            JsonNode updated = browser.json(regenerate(browser, renumbered, "제19조(비회원이 쓴 댓글)"));

            // Then
            assertThat(bodyHeadings(updated)).endsWith("제19조(비회원이 쓴 댓글)")
                    .doesNotContain(GUESTS);
            assertThat(updated.get("bodyHtml")
                    .asString()).doesNotContain("고친 문장");
        }
    }

    @Nested
    @DisplayName("removeSection 테스트")
    class RemoveSectionTest {

        private static String freshHtml(JsonNode view) {
            return view.get("regeneratedHtml")
                    .asString();
        }

        @Test
        @DisplayName("설정이 바뀌어 없어진 조를 지우면 본문이 지금의 설정으로 만든 초안과 같아지고 갱신할 것이 남지 않는다")
        void removeSection_retired_matchesTemplate() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = createTermsDraftWithoutGuests(browser, () -> {
            });
            assertThat(state(view(browser, draft), GUESTS)).isEqualTo("RETIRED");

            // When
            JsonNode removed = browser.json(remove(browser, draft, GUESTS));

            // Then
            JsonNode view = view(browser, removed);
            assertThat(bodyHeadings(removed)).endsWith(DISPUTES)
                    .doesNotContain(GUESTS);
            assertThat(view.get("renderedHtml")
                    .asString()).isEqualTo(freshHtml(view));
            assertThat(removed.path("facts")
                    .valueStream()
                    .filter(fact -> fact.get("changed")
                            .asBoolean()))
                    .isEmpty();
            assertThat(PolicyTestSupport.lastAuditDetail("policy.draft.section-remove")).contains(GUESTS,
                    "\"edited\": false");
        }

        @Test
        @DisplayName("없어진 조 뒤에 다른 조가 있으면 뒤 조의 번호와 본문이 가리키는 번호까지 맞춘다")
        void removeSection_middleArticle_renumbersFollowing() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = createTermsDraftWithoutGuests(browser, PolicyNewSectionsApiTest.this::sell);
            List<String> before = bodyHeadings(draft);
            assertThat(before.getLast()).isNotEqualTo(GUESTS);

            // When
            JsonNode removed = browser.json(remove(browser, draft, GUESTS));

            // Then
            JsonNode view = view(browser, removed);
            assertThat(bodyHeadings(removed)).hasSize(before.size() - 1)
                    .doesNotContain(GUESTS);
            assertThat(view.get("renderedHtml")
                    .asString()).isEqualTo(freshHtml(view));
            assertThat(view.get("numbersDiffer")
                    .asBoolean()).isFalse();
            assertThat(PolicyTestSupport.lastAuditDetail("policy.draft.section-remove")).contains(
                    "\"renumbered\": true");
        }

        @Test
        @DisplayName("직접 고친 조가 있으면 없어진 조만 지우고, 고친 글은 그대로 둔 채 번호가 다르다고 알린다")
        void removeSection_editedOthers_keepsThemAndReportsNumbers() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode copied = createTermsDraftWithoutGuests(browser, PolicyNewSectionsApiTest.this::sell);
            JsonNode draft = PolicyTestSupport.updateBody(browser, copied, copied.get("bodyHtml")
                    .asString()
                    .replace("<h2>" + DISPUTES + "</h2>", "<h2>" + DISPUTES + "</h2><p>전화로 먼저 문의합니다.</p>"));

            // When
            JsonNode removed = browser.json(remove(browser, draft, GUESTS));

            // Then
            assertThat(removed.get("bodyHtml")
                    .asString()).contains("전화로 먼저 문의합니다.");
            assertThat(bodyHeadings(removed)).doesNotContain(GUESTS)
                    .anyMatch(heading -> heading.startsWith("제19조"));
            assertThat(view(browser, removed).get("numbersDiffer")
                    .asBoolean()).isTrue();
        }

        @Test
        @DisplayName("지금의 설정에 있는 조와 직접 더한 조는 여기에서 지우지 않고, 다른 사람이 먼저 고쳤으면 409다")
        void removeSection_presentOwnOrStale_isRefused() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode copied = createTermsDraftWithoutGuests(browser, () -> {
            });
            JsonNode draft = PolicyTestSupport.updateBody(browser, copied, copied.get("bodyHtml")
                    .asString() + "<h2>제19조(주차)</h2><p>주차장은 없습니다.</p>");

            // When
            List<Integer> statuses = List.of(remove(browser, draft, DISPUTES).getStatus(), remove(browser, draft,
                    "제19조(주차)").getStatus(), remove(browser, draft, "없는 제목").getStatus(),
                    remove(browser, copied,
                            GUESTS).getStatus());

            // Then
            assertThat(statuses).containsExactly(400, 400, 400, 409);
        }
    }

    @Nested
    @DisplayName("enforce 테스트")
    class EnforceTest {

        @Test
        @DisplayName("비회원 댓글의 조가 빠졌으면 그 조를 따로 묻고, 답하지 않으면 시행하지 않는다")
        void enforce_missingGuestArticle_isRejectedWithName() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = createTermsDraftAfterGuests(browser);

            // When
            MockHttpServletResponse response = PolicyTestSupport.send(browser, draft, PolicyTestSupport.withAnswer(
                    request(browser, draft), GUEST_SECTION, null));

            // Then
            assertThat(PolicyTestSupport.errorFields(browser, response)).containsExactly("answers.guest-section");
            assertThat(PolicyTestSupport.enforcement(browser, draft)
                    .get("questions")
                    .valueStream()
                    .filter(question -> question.get("id")
                            .asString()
                            .equals(GUEST_SECTION))
                    .map(question -> question.get("details")
                            .toString()))
                    .containsExactly("[\"" + GUESTS + "\"]");
            assertThat(documents.termsCoverGuests()).isFalse();
        }

        @Test
        @DisplayName("빠진 조를 넣으면 더 확인하지 않고 시행하고 비회원 댓글을 다루는 약관이 된다")
        void enforce_articleInserted_coversGuests() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode draft = createTermsDraftAfterGuests(browser);
            JsonNode inserted = browser.json(regenerate(browser, draft, GUESTS));

            // When
            List<String> asked = missingSections(browser, inserted);
            MockHttpServletResponse response = PolicyTestSupport.send(browser, inserted, request(browser, inserted));

            // Then
            assertThat(asked).isEmpty();
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(documents.termsCoverGuests()).isTrue();
        }

        @Test
        @DisplayName("직접 쓴 약관은 비회원 댓글의 조의 내용을 본문에 적었다고 확인하면 시행하고, 확인한 이름을 감사 로그에 남긴다")
        void enforce_ownTermsConfirmed_isAccepted() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            facts.useSignupMode("open");
            PolicyTestSupport.createEnforced(browser, PolicyKind.TERMS, OWN_BODY, TODAY);
            facts.useGuestComments();
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.TERMS);

            // When
            List<String> asked = missingSections(browser, draft);
            MockHttpServletResponse response = PolicyTestSupport.send(browser, draft, request(browser, draft));

            // Then
            assertThat(asked).containsExactly(GUEST_SECTION);
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(documents.termsCoverGuests()).isTrue();
            assertThat(PolicyTestSupport.lastAuditDetail("policy.enforce")).contains("\"type\": \"GUEST_SECTION\"",
                    "\"details\": [\"" + GUESTS + "\"]");
        }

        @Test
        @DisplayName("시행 화면을 읽은 뒤에 설정이 바뀌어 빠진 항목이 달라졌으면 시행하지 않는다")
        void enforce_missingSectionsChanged_isConflict() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            facts.useSignupMode("open");
            JsonNode draft = createCopyOfEnforced(browser, PolicyKind.PRIVACY_POLICY, () -> {
            });
            Map<String, @Nullable Object> before = request(browser, draft);
            facts.enableUnder14();

            // When
            MockHttpServletResponse response = PolicyTestSupport.send(browser, draft, before);

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .path("code")
                    .asString())).containsExactly("409", "policy-enforce-review-changed");
        }

        @Test
        @DisplayName("처리방침도 새로 생긴 항목이 빠졌으면 그 이름을 알리고, 직접 쓴 본문의 다른 제목은 묻지 않는다")
        void enforcement_privacyMissingNewSection_asksOnlyNewOne() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            facts.useSignupMode("open");
            PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, "<p>직접 쓴 처리방침입니다.</p>", TODAY);
            facts.enableUnder14();

            // When
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(missingSections(browser, draft)).containsExactly("section:" + CHILDREN);
        }

        @Test
        @DisplayName("일반 항목은 적지 않아도 된다고 확인하면 시행하고, 확인한 이름을 감사 로그에 남긴다")
        void enforce_ordinarySectionConfirmed_isAccepted() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            facts.useSignupMode("open");
            JsonNode draft = createCopyOfEnforced(browser, PolicyKind.PRIVACY_POLICY, facts::enableUnder14);
            Map<String, @Nullable Object> request = request(browser, draft);

            // When
            MockHttpServletResponse rejected = PolicyTestSupport.send(browser, draft, PolicyTestSupport.withAnswer(
                    request, "section:" + CHILDREN, null));
            MockHttpServletResponse accepted = PolicyTestSupport.send(browser, draft, request);

            // Then
            assertThat(PolicyTestSupport.errorFields(browser, rejected)).containsExactly("answers.section:"
                    + CHILDREN);
            assertThat(accepted.getStatus()).isEqualTo(200);
            assertThat(PolicyTestSupport.lastAuditDetail("policy.enforce")).contains("\"section:" + CHILDREN + "\"")
                    .doesNotContain("GUEST_SECTION");
        }

        @Test
        @DisplayName("이 초안에서 지운 항목은 묻고, 앞의 버전에 이미 없던 항목은 다시 묻지 않는다")
        void enforcement_removedSection_isAskedOnce() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode copied = createCopyOfEnforced(browser, PolicyKind.PRIVACY_POLICY, () -> {
            });
            String heading = "개인정보 처리방침의 변경에 관한 사항";
            JsonNode draft = PolicyTestSupport.updateBody(browser, copied, copied.get("bodyHtml")
                    .asString()
                    .replaceAll("<h2>" + heading + "</h2>.*?(?=<h2>|$)", ""));

            // When
            List<String> asked = missingSections(browser, draft);
            assertThat(PolicyTestSupport.send(browser, draft, request(browser, draft))
                    .getStatus()).isEqualTo(200);
            JsonNode next = PolicyTestSupport.createDraft(browser, PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(asked).containsExactly("section:" + heading);
            assertThat(missingSections(browser, next)).isEmpty();
        }

        @Test
        @DisplayName("일반 항목과 비회원 댓글의 조가 함께 빠졌으면 따로 묻는다: 한쪽의 답만으로는 시행하지 않는다")
        void enforce_bothMissing_needsBothAnswers() {
            // Given: 비회원만 받던 사이트가 회원 모듈을 더해 약관의 구성이 바뀌었다
            AdminBrowser browser = createSuperAdminBrowser();
            facts.useGuestComments();
            PolicyTestSupport.createEnforced(browser, PolicyKind.TERMS, OWN_BODY, TODAY);
            facts.useSignupMode("open");
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.TERMS);
            Map<String, @Nullable Object> request = request(browser, draft);
            List<String> sections = missingSections(browser, draft);
            assertThat(sections).hasSizeGreaterThan(1)
                    .contains(GUEST_SECTION);
            String ordinary = sections.stream()
                    .filter(id -> !id.equals(GUEST_SECTION))
                    .findFirst()
                    .orElseThrow();

            // When
            MockHttpServletResponse withoutGuests = PolicyTestSupport.send(browser, draft, PolicyTestSupport.withAnswer(
                    request, GUEST_SECTION, null));
            MockHttpServletResponse withoutOrdinary = PolicyTestSupport.send(browser, draft, PolicyTestSupport
                    .withAnswer(request, ordinary, null));
            MockHttpServletResponse both = PolicyTestSupport.send(browser, draft, request);

            // Then
            assertThat(PolicyTestSupport.errorFields(browser, withoutGuests)).containsExactly("answers."
                    + GUEST_SECTION);
            assertThat(PolicyTestSupport.errorFields(browser, withoutOrdinary)).containsExactly("answers." + ordinary);
            assertThat(both.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("회원 모듈이 없는 사이트의 약관은 비회원 댓글의 조를 따로 묻지 않는다")
        void enforcement_guestsOnlySite_doesNotAskGuestArticle() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            facts.useGuestComments();
            PolicyTestSupport.createEnforced(browser, PolicyKind.TERMS, OWN_BODY, TODAY);

            // When
            JsonNode draft = PolicyTestSupport.createDraft(browser, PolicyKind.TERMS);

            // Then
            assertThat(missingSections(browser, draft)).isEmpty();
        }
    }
}
