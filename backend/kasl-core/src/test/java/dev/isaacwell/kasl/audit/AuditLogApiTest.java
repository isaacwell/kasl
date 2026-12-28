package dev.isaacwell.kasl.audit;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.audit.internal.AuditSeals;
import dev.isaacwell.kasl.audit.internal.CoreAuditAction;
import dev.isaacwell.kasl.auth.internal.AuthAuditAction;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.TypeNames;
import dev.isaacwell.kasl.mail.internal.MailAuditAction;
import dev.isaacwell.kasl.privacy.internal.PrivacyAuditAction;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestContentFeatures;
import dev.isaacwell.kasl.testapp.TestSiteAuditAction;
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
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * 감사 로그 조회 API: 조건, 쪽 나눔, 권한(최고관리자 전용), 조회 자체의 기록, 봉인 목록과 검증.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class AuditLogApiTest {

    private static final String BASE = "/api/admin/audit-logs";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private AuditSeals seals;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TestArticles articles;

    @Autowired
    private MessageSource messages;

    @Autowired
    private TypeNames typeNames;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private void createRecord(String targetType, String targetId, @Nullable String label, @Nullable String subjectRef) {
        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> auditLog.record(AuditEntry.builder(CoreAuditAction.SETTING_CHANGE)
                        .actor(AuditActor.system("테스트 작업"))
                        .target(targetType, targetId, label)
                        .subjectRef(subjectRef)
                        .build()));
    }

    private void createSystemRecord(String systemName, String reason) {
        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> auditLog.record(AuditEntry.builder(CoreAuditAction.SETTING_CHANGE)
                        .actor(AuditActor.system(systemName))
                        .target("member", "7", null)
                        .detail("reason", reason)
                        .build()));
    }

    private static List<String> targetIds(AdminBrowser browser, MockHttpServletResponse response) {
        List<String> ids = new ArrayList<>();
        for (JsonNode item : browser.json(response)
                .path("items")) {
            ids.add(item.path("targetId")
                    .asString());
        }
        return ids;
    }

    private static long auditCount(String action) {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("filterPicker 테스트")
    class FilterPickerTest {

        @Test
        @DisplayName("행위자로 고를 관리자 계정을 이름과 함께 주고, 보인 것을 열람 기록에 남긴다")
        void admins_listsAccounts_recordsView() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(BASE + "/admins");

            // Then
            JsonNode found = browser.json(response);
            assertThat(response.getStatus() + " " + found.size() + " " + found.get(0)
                    .path("username")
                    .asString()).matches("200 [1-9][0-9]* .+");
            assertThat(TestArticles.db()
                    .sql("SELECT subject_ref FROM kasl_audit.audit_log WHERE action = 'personal-data.list'"
                            + " AND target_type = 'audit-log' ORDER BY id DESC LIMIT 1")
                    .query(String.class)
                    .single()).startsWith("admin:");
        }

        @Test
        @DisplayName("기록에 나온 대상 종류 가운데 찾을 수 있는 종류만 준다")
        void targetSearchTypes_onlySearchableRecordedTypes() {
            // Given
            createRecord(TestContentFeatures.ARTICLE, "1", "글", null);
            createRecord("sample", "a", "첫째", null);
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode types = browser.json(browser.get(BASE + "/target-search-types"));

            // Then
            assertThat(types.valueStream()
                    .map(JsonNode::asString)).containsExactly(TestContentFeatures.ARTICLE);
        }

        @ParameterizedTest
        @ValueSource(strings = {"privacy-incident", "privacy-provision"})
        @DisplayName("원래 화면이 재인증을 요구하는 종류는 재인증하기 전에는 찾기도 번호로 이름 보기도 거부한다")
        void targets_typeRequiringReauth_isRejectedUntilReauthenticated(String type) {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            String targets = BASE + "/targets/" + type;

            // When
            MockHttpServletResponse search = browser.get(targets + "?q=이름");
            MockHttpServletResponse one = browser.get(targets + "/1");
            browser.reauthenticate();
            MockHttpServletResponse searchAfter = browser.get(targets + "?q=이름");
            MockHttpServletResponse oneAfter = browser.get(targets + "/1");

            // Then
            assertThat(List.of(search.getStatus() + " " + browser.json(search)
                    .path("code")
                    .asString(), one.getStatus(), searchAfter.getStatus(), oneAfter.getStatus())).containsExactly(
                            "403 reauth-required", 403, 200, 404);
        }

        @Test
        @DisplayName("대상을 제목으로 찾고, 주소로 들어온 번호의 이름을 다시 보이며, 찾은 말은 남기지 않는다")
        void targets_searchAndFind_recordWithoutQuery() {
            // Given
            long id = articles.create("감사 거르개 시험 글");
            articles.create("다른 글");
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode found = browser.json(browser.get(BASE + "/targets/" + TestContentFeatures.ARTICLE
                    + "?q=거르개"));
            JsonNode one = browser.json(browser.get(BASE + "/targets/" + TestContentFeatures.ARTICLE + "/" + id));
            MockHttpServletResponse missing = browser.get(BASE + "/targets/" + TestContentFeatures.ARTICLE
                    + "/999999");

            // Then
            String logged = TestArticles.db()
                    .sql("SELECT string_agg(subject_ref || ' ' || detail::text, ' | ') FROM kasl_audit.audit_log"
                            + " WHERE action IN ('personal-data.list', 'personal-data.view')"
                            + " AND target_type = 'audit-log'")
                    .query(String.class)
                    .single();
            assertThat(found.path("totalItems") + " " + found.at("/items/0")
                    .path("label")
                    .asString() + " "
                    + one.path("label")
                            .asString()
                    + " " + missing.getStatus()).isEqualTo("1 감사 거르개 시험 글 감사 거르개 시험 글 404");
            assertThat(logged).contains(TestContentFeatures.ARTICLE + ":" + id)
                    .doesNotContain("거르개");
        }

        @Test
        @DisplayName("최고관리자가 아니면 부를 수 없다")
        void admins_notSuperAdmin_isForbidden() {
            // When
            MockHttpServletResponse response = admins.loginWith("test:VIEW")
                    .get(BASE + "/admins");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("filterOptions 테스트")
    class FilterOptionsTest {

        @Test
        @DisplayName("기록에 나온 대상 종류를 겹치지 않게 이름순으로 준다")
        void filterOptions_recordedTargetTypes_areDistinctAndSorted() {
            // Given
            createRecord("sample", "a", "첫째", null);
            createRecord("other", "b", "둘째", null);
            createRecord("sample", "c", "셋째", null);
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode options = browser.json(browser.get(BASE + "/filter-options"));

            // Then
            assertThat(options.path("targetTypes")
                    .valueStream()
                    .map(option -> option.path("code")
                            .asString()))
                    .contains("other", "sample")
                    .doesNotHaveDuplicates();
            assertThat(options.path("targetTypes")
                    .valueStream()
                    .map(option -> option.path("label")
                            .asString()))
                    .isSorted();
        }

        @Test
        @DisplayName("기록에 나온 작업 종류를 코드와 표시 이름으로 준다")
        void filterOptions_recordedActions_carryCodeAndLabel() {
            // Given
            createRecord("sample", "a", "첫째", null);
            createRecord("sample", "b", "둘째", null);
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode options = browser.json(browser.get(BASE + "/filter-options"));

            // Then
            assertThat(options.path("actions")
                    .valueStream()
                    .filter(action -> CoreAuditAction.SETTING_CHANGE.code()
                            .equals(action.path("code")
                                    .asString()))
                    .map(action -> action.path("label")
                            .asString()))
                    .hasSize(1)
                    .noneMatch(label -> label.isBlank() || label.equals(CoreAuditAction.SETTING_CHANGE.code()));
        }

        @Test
        @DisplayName("최고관리자가 아니면 필터의 값을 받지 못한다(403)")
        void filterOptions_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get(BASE + "/filter-options");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("대상 종류로 걸러 최신 순으로 준다")
        void list_byTargetType_returnsNewestFirst() {
            // Given
            createRecord("sample", "a", "첫째", null);
            createRecord("sample", "b", "둘째", null);
            createRecord("other", "c", "셋째", null);
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(BASE + "?targetType=sample");

            // Then
            assertThat(targetIds(browser, response)).containsExactly("b", "a");
        }

        @Test
        @DisplayName("정보주체 참조로 찾으면 그 참조가 목록에 섞여 있는 행도 찾는다")
        void list_bySubjectRef_matchesElementOfJoinedRefs() {
            // Given
            createRecord("sample", "a", "목록", "member:1,member:2");
            createRecord("sample", "b", "상세", "member:2");
            createRecord("sample", "c", "다른 사람", "member:22");
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(BASE + "?subjectRef=member:2");

            // Then
            assertThat(targetIds(browser, response)).containsExactly("b", "a");
        }

        @Test
        @DisplayName("응답의 정보주체 참조는 목록으로 나뉘어 나온다")
        void list_joinedSubjectRefs_areSplit() {
            // Given
            createRecord("sample", "a", "목록", "member:1,member:2");
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(BASE + "?targetType=sample");

            // Then
            assertThat(browser.json(response)
                    .path("items")
                    .path(0)
                    .path("subjectRefs")
                    .toString()).isEqualTo("[\"member:1\",\"member:2\"]");
        }

        @Test
        @DisplayName("이름 자리에 남은 다른 기록의 참조는 종류 이름과 번호로 보이고, 모르는 종류와 그 밖의 글은 그대로다")
        void list_referenceLabel_isShownAsTypeNameAndNumber() {
            // Given
            createRecord("retention-hold", "1", "admin:2", null);
            createRecord("retention-hold", "2", "no-such-type:2", null);
            createRecord("retention-hold", "3", "공지: 2", null);
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode items = browser.json(browser.get(BASE + "?targetType=retention-hold"))
                    .path("items");

            // Then
            assertThat(items.valueStream()
                    .map(item -> item.path("targetName")
                            .asString()))
                    .containsExactly("공지: 2", "no-such-type:2", "관리자 2번");
        }

        @Test
        @DisplayName("설정의 이름과 문서의 종류는 내부 이름이 아니라 관리자가 아는 이름으로, 폼 접수는 번호로 보인다")
        void list_internalTargetNames_areShownReadably() {
            // Given
            createRecord("setting", "kasl.legal.policy-answers", null, null);
            createRecord("setting", "no.such.setting", null, null);
            createRecord("policy-document", "3", "TERMS v2", null);
            createRecord("form-submission", "5", "contact", null);
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode items = browser.json(browser.get(BASE + "?action=setting.change"))
                    .path("items");

            // Then
            assertThat(items.valueStream()
                    .map(item -> item.path("targetName")
                            .asString("번호로 표시")))
                    .containsExactly("번호로 표시", "이용약관 버전 2", "no.such.setting", settingLabel());
        }

        private String settingLabel() {
            String label = messages.getMessage("kasl.settings.key.kasl.legal.policy-answers.label", null,
                    KaslLocales.ADMIN_LOCALE);
            assertThat(label).as("설정의 이름표")
                    .doesNotContain("kasl.");
            return label;
        }

        @Test
        @DisplayName("검색어는 대상 이름에 들어 있는 글로 찾는다")
        void list_byText_matchesTargetLabel() {
            // Given
            createRecord("sample", "a", "봄 소식", null);
            createRecord("sample", "b", "가을 소식", null);
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(BASE + "?targetType=sample&q=가을");

            // Then
            assertThat(targetIds(browser, response)).containsExactly("b");
        }

        @Test
        @DisplayName("기간의 끝 시각이 과거면 아무것도 나오지 않는다")
        void list_beforePast_returnsNothing() {
            // Given
            createRecord("sample", "a", "첫째", null);
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(BASE + "?targetType=sample&to=2000-01-01T00:00:00Z");

            // Then
            assertThat(targetIds(browser, response)).isEmpty();
        }

        @Test
        @DisplayName("쪽 크기만큼만 주고 전체 수를 함께 준다")
        void list_withSize_returnsPageAndTotal() {
            // Given
            createRecord("sample", "a", "첫째", null);
            createRecord("sample", "b", "둘째", null);
            createRecord("sample", "c", "셋째", null);
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode body = browser.json(browser.get(BASE + "?targetType=sample&size=2"));

            // Then
            assertThat(List.of(body.path("items")
                    .size(),
                    body.path("totalItems")
                            .asInt(),
                    body.path("totalPages")
                            .asInt()))
                    .containsExactly(2, 3, 2);
        }

        @Test
        @DisplayName("작업 종류의 표시 이름을 함께 준다")
        void list_item_hasActionLabel() {
            // Given
            createRecord("sample", "a", "첫째", null);
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode body = browser.json(browser.get(BASE + "?targetType=sample"));

            // Then
            assertThat(body.path("items")
                    .path(0)
                    .path("actionLabel")
                    .asString()).isEqualTo("설정 변경");
        }

        @Test
        @DisplayName("사이트 기능의 작업은 site.audit.action.<코드> 문구를 이름으로 준다")
        void list_siteFeatureAction_hasSiteActionLabel() {
            // Given
            new TransactionTemplate(transactionManager)
                    .executeWithoutResult(status -> auditLog.record(AuditEntry.builder(TestSiteAuditAction.PUBLISH)
                            .actor(AuditActor.system("테스트 작업"))
                            .target("sample", "s", "사이트 글")
                            .build()));
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode body = browser.json(browser.get(BASE + "?targetType=sample"));

            // Then
            assertThat(body.path("items")
                    .path(0)
                    .path("actionLabel")
                    .asString()).isEqualTo("테스트 사이트 글 공개");
        }

        @Test
        @DisplayName("자동 처리의 행위자는 이름표로, 대상 종류와 경로는 이름으로 준다")
        void list_systemActor_hasReadableNames() {
            // Given
            createSystemRecord("privacy-purge", "사람이 적은 사유");
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode item = browser.json(browser.get(BASE + "?targetType=member"))
                    .path("items")
                    .path(0);

            // Then
            assertThat(List.of(item.path("actorLabel")
                    .asString(),
                    item.path("targetTypeName")
                            .asString(),
                    item.path("channelLabel")
                            .asString()))
                    .containsExactly("개인정보 기록 파기", "회원", "웹 화면");
        }

        @Test
        @DisplayName("코드로 남은 사유는 이름표로 바꾸고 원래 코드도 함께 준다. 저장 값은 그대로다")
        void list_codedReason_hasLabelAndKeepsCode() {
            // Given
            createSystemRecord("privacy-purge", "unknown-key");
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode item = browser.json(browser.get(BASE + "?targetType=member"))
                    .path("items")
                    .path(0);

            // Then
            JsonNode detail = item.path("details")
                    .path(0);
            assertThat(List.of(item.path("reasonText")
                    .asString(),
                    detail.path("label")
                            .asString(),
                    detail.path("text")
                            .asString(),
                    detail.path("value")
                            .asString(),
                    String.valueOf(detail.path("coded")
                            .asBoolean())))
                    .containsExactly("등록되지 않은 패스키", "사유", "등록되지 않은 패스키", "unknown-key", "true");
        }

        @Test
        @DisplayName("날짜·언어·대상 번호에 코드를 이어 적은 목록과 종류별 수도 코드만 이름으로 바꾼다. 이름을 모르는 것은 그대로다")
        void list_codedItems_haveLabels() {
            // Given
            auditLog.recordInNewTransaction(AuditEntry.builder(PrivacyAuditAction.REQUEST_DECIDE)
                    .actor(AuditActor.system("테스트 작업"))
                    .target("member", 7L)
                    .detail("unlisted_checks", List.of("12:included", "13:not-included"))
                    .detail("verification_requests", List.of("2026-01-05:PHONE", "2026-01-06:UNKNOWN_CODE"))
                    .detail("contents", List.of("form-submission:3:ERASED"))
                    .detail("snapshots", Map.of("form-submission", 2))
                    .build());
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode details = browser.json(browser.get(BASE + "?targetType=member"))
                    .path("items")
                    .path(0)
                    .path("details");

            // Then
            Map<String, String> texts = new HashMap<>();
            details.forEach(detail -> texts.put(detail.path("key")
                    .asString(),
                    detail.path("text")
                            .asString()));
            String type = typeNames.name("form-submission");
            assertThat(type).isNotEqualTo("form-submission");
            assertThat(texts).isEqualTo(Map.of("unlisted_checks", "12: 포함, 13: 포함하지 않음", "verification_requests",
                    "2026-01-05: 전화, 2026-01-06:UNKNOWN_CODE", "contents", type + " 3번: 삭제함", "snapshots", type
                            + " 2"));
        }

        @Test
        @DisplayName("유출 통지문의 수정한 항목은 대상·언어·항목의 이름으로, 발송하지 못한 이메일의 종류도 이름으로 보인다. 모르는 종류는 그대로다")
        void list_noticeBlocksAndMailKinds_haveLabels() {
            // Given
            auditLog.recordInNewTransaction(AuditEntry.builder(PrivacyAuditAction.INCIDENT_NOTICE_DRAFT_SAVE)
                    .actor(AuditActor.system("테스트 작업"))
                    .target("member", 7L)
                    .detail("blocks_edited", List.of("ALL/ko/subject", "MEMBERS/en/whenAndHow", "ALL/ko/unknown"))
                    .build());
            for (String kind : List.of("form.reply-link", "site.unknown")) {
                auditLog.recordInNewTransaction(AuditEntry.builder(MailAuditAction.SEND_FAILURE)
                        .actor(AuditActor.system("mail"))
                        .target("member", 7L)
                        .detail("kind", kind)
                        .build());
            }
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode items = browser.json(browser.get(BASE + "?targetType=member"))
                    .path("items");

            // Then
            List<String> texts = new ArrayList<>();
            items.forEach(item -> texts.add(item.path("details")
                    .path(0)
                    .path("text")
                    .asString()));
            assertThat(texts).containsExactlyInAnyOrder(
                    "모든 유출 대상(한국어): 제목, 회원(영어): 유출된 시점과 경위, ALL/ko/unknown", "문의한 사람에게 답변을 보는 링크",
                    "site.unknown");
        }

        @Test
        @DisplayName("통지문의 언어는 언어의 이름으로 보인다. 언어 표기가 아닌 값은 그대로다")
        void list_locales_haveLanguageNames() {
            // Given
            auditLog.recordInNewTransaction(AuditEntry.builder(PrivacyAuditAction.INCIDENT_NOTICE_DRAFT_SAVE)
                    .actor(AuditActor.system("테스트 작업"))
                    .target("member", 7L)
                    .detail("languages", List.of("en:WRITE", "ja:DEFAULT"))
                    .detail("locales", List.of("ko", "en"))
                    .detail("locale", "?")
                    .build());
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode details = browser.json(browser.get(BASE + "?targetType=member"))
                    .path("items")
                    .path(0)
                    .path("details");

            // Then
            List<String> texts = new ArrayList<>();
            details.forEach(detail -> texts.add(detail.path("text")
                    .asString()));
            assertThat(texts).containsExactlyInAnyOrder("영어: 직접 작성, 일본어: 기본 언어의 통지문 사용", "한국어, 영어", "?");
        }

        @Test
        @DisplayName("변경 전·후처럼 여러 항목으로 된 값은 항목마다 이름표를 붙여 푼다")
        void list_nestedDetail_hasLabelledChildren() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            Map<String, @Nullable Object> before = new LinkedHashMap<>();
            before.put("display_name", "김담당");
            before.put("expires_on", null);
            auditLog.recordInNewTransaction(AuditEntry.builder(AuthAuditAction.ACCOUNT_UPDATE)
                    .actor(AuditActor.system("테스트 작업"))
                    .target("member", 7L)
                    .detail("before", before)
                    .detail("email_changed", true)
                    .build());

            // When
            JsonNode details = browser.json(browser.get(BASE + "?targetType=member"))
                    .path("items")
                    .path(0)
                    .path("details");

            // Then
            // jsonb는 키의 차례를 지키지 않는다: 짧은 키가 먼저다
            List<String> labels = new ArrayList<>();
            details.forEach(detail -> {
                labels.add(detail.path("label")
                        .asString());
                detail.path("children")
                        .forEach(child -> labels.add("- " + child.path("label")
                                .asString() + "="
                                + child.path("text")
                                        .asString("없음")));
            });
            assertThat(labels).containsExactly("변경 전", "- 만료일=없음", "- 이름=김담당", "이메일 변경");
        }

        @Test
        @DisplayName("사람이 적은 사유는 그대로 준다")
        void list_writtenReason_isKept() {
            // Given
            createSystemRecord("privacy-purge", "담당 업무 변경");
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode item = browser.json(browser.get(BASE + "?targetType=member"))
                    .path("items")
                    .path(0);

            // Then
            assertThat(item.path("reasonText")
                    .asString()).isEqualTo("담당 업무 변경");
        }

        @Test
        @DisplayName("행위자 이름으로 찾으면 자동 처리는 화면의 이름표로도 찾는다")
        void list_byActorName_matchesSystemLabel() {
            // Given
            createSystemRecord("privacy-purge", "첫째");
            createSystemRecord("audit-purge", "둘째");
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode items = browser.json(browser.get(BASE + "?targetType=member&actor=개인정보 기록 파기"))
                    .path("items");

            // Then
            assertThat(items.valueStream()
                    .map(item -> item.path("reasonText")
                            .asString()))
                    .containsExactly("첫째");
        }

        @Test
        @DisplayName("조회 기록에 행위자·대상·정보주체 이름은 남기지 않는다")
        void list_withNames_doesNotRecordNames() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            browser.get(BASE + "?actor=김가상&target=박가상&subject=이가상");

            // Then
            assertThat(TestArticles.db()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = 'audit.view'")
                    .query(String.class)
                    .single()).doesNotContain("김가상", "박가상", "이가상");
        }

        @Test
        @DisplayName("조회 자체가 감사 로그에 남는다")
        void list_whenCalled_recordsView() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            browser.get(BASE + "?targetType=sample");

            // Then
            assertThat(auditCount("audit.view")).isEqualTo(1);
        }

        @Test
        @DisplayName("조회 기록에 검색어 자체는 남기지 않는다")
        void list_withText_doesNotRecordText() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            browser.get(BASE + "?q=김가상");

            // Then
            assertThat(TestArticles.db()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = 'audit.view'")
                    .query(String.class)
                    .single()).doesNotContain("김가상");
        }

        @Test
        @DisplayName("IP 형식이 아니면 400이다")
        void list_withInvalidIp_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(BASE + "?ip=not-an-ip");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("최고관리자가 아니면 403이다")
        void list_byOrdinaryAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get(BASE);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("seals 테스트")
    class SealsTest {

        @Test
        @DisplayName("봉인 목록과 보관 기간(3년)을 준다")
        void seals_afterSeal_returnsSealAndRetention() {
            // Given
            createRecord("sample", "a", "첫째", null);
            seals.seal();
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode body = browser.json(browser.get(BASE + "/seals"));

            // Then
            assertThat(List.of(body.path("retention")
                    .asString(),
                    String.valueOf(body.path("items")
                            .size())))
                    .containsExactly("P3Y", "1");
        }
    }

    @Nested
    @DisplayName("verify 테스트")
    class VerifyTest {

        @Test
        @DisplayName("고쳐지지 않은 봉인의 검증 결과는 OK다")
        void verify_untouchedSeal_returnsOk() {
            // Given
            createRecord("sample", "a", "첫째", null);
            long seq = seals.seal()
                    .orElseThrow()
                    .seq();
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode body = browser.json(browser.post(BASE + "/seals/" + seq + "/verify"));

            // Then
            assertThat(body.path("result")
                    .asString()).isEqualTo("OK");
        }

        @Test
        @DisplayName("없는 순번의 봉인은 404다")
        void verify_unknownSeal_isNotFound() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.post(BASE + "/seals/9999/verify");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }
}
