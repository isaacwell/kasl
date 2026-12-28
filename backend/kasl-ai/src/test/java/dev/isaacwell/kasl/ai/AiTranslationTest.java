package dev.isaacwell.kasl.ai;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.ai.internal.AiAssistance;
import dev.isaacwell.kasl.ai.internal.AiFeature;
import dev.isaacwell.kasl.ai.testapp.AiTestApplication.ScriptedAiProvider;
import dev.isaacwell.kasl.ai.testapp.AiTestApplication;
import dev.isaacwell.kasl.ai.testposts.TestPost;
import dev.isaacwell.kasl.ai.testposts.TestPostRepository;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.audit.AuditRecord;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.publishing.AiAssistKind;
import dev.isaacwell.kasl.publishing.ContentAuditAction;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * 번역 묶음과 "번역 만들기", AI 번역 초안. 공급자는 각본대로 답하는 테스트용 구현이다(실제 통신 없음).
 */
@KaslIntegrationTest(classes = AiTestApplication.class, properties = {"kasl.ai.tasks.translate.enabled=true",
        "kasl.ai.translation.glossary[0].term=교회", "kasl.ai.translation.glossary[0].translations.en=church",
        "kasl.ai.translation.glossary[1].term=예배", "kasl.ai.translation.glossary[1].translations.ja=礼拝",
        "kasl.ai.translation.keep[0]=은혜 공동체"})
class AiTranslationTest {

    private static final String PHONE = "010-0000-1234";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private ScriptedAiProvider provider;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Settings settings;

    @Autowired
    private TestPostRepository posts;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private AiAssistance assistance;

    @BeforeEach
    void resetSharedTestState() {
        AiFixtures.reset(provider, clock, settings);
        LogLeakMarkers.register(PHONE);
    }

    private long createPost(String title, String body) {
        Long id = transaction.execute(status -> {
            TestPost post = posts.save(new TestPost(Locale.KOREAN, title));
            post.changeBody(body, 1);
            return post.getId();
        });
        if (id == null) {
            throw new IllegalStateException("글을 저장하지 못했습니다");
        }
        return id;
    }

    private AdminBrowser editor() {
        return admins.loginWith("test-post:VIEW", "test-post:CREATE");
    }

    private static String drafts(long id) {
        return "/api/admin/translations/test-post/" + id + "/drafts";
    }

    private static String suggestion(long id) {
        return "/api/admin/ai/translations/test-post/" + id + "/draft";
    }

    private static String code(AdminBrowser browser, MockHttpServletResponse response) {
        return response.getStatus() + " " + browser.json(response)
                .path("code")
                .asString("");
    }

    @Nested
    @DisplayName("overview 테스트")
    class OverviewTest {

        @Test
        @DisplayName("번역이 없는 글의 현황은 켠 언어마다 한 칸이고 원문 칸만 차 있다")
        void overview_untranslatedPost_listsEnabledLocalesWithSourceOnly() {
            // Given
            long id = createPost("안내", "<p>본문</p>");
            AdminBrowser browser = editor();

            // When
            JsonNode overview = browser.json(browser.get("/api/admin/translations/test-post/" + id));

            // Then
            assertThat(List.of(overview.get("locale")
                    .asString(),
                    overview.get("translatable")
                            .toString(),
                    overview.get("groupId")
                            .toString(),
                    overview.get("locales")
                            .get(0)
                            .get("locale")
                            .asString(),
                    overview.get("locales")
                            .get(0)
                            .get("source")
                            .toString(),
                    overview.get("locales")
                            .get(1)
                            .get("locale")
                            .asString(),
                    overview.get("locales")
                            .get(1)
                            .get("entry")
                            .toString()))
                    .containsExactly("ko", "true", "null", "ko", "true", "en", "null");
        }

        @Test
        @DisplayName("조회 권한이 없으면 403이고, 조회만 있으면 보이되 번역 만들기는 불가로 표시된다")
        void overview_withoutCreate_isNotTranslatable() {
            // Given
            long id = createPost("안내", "<p>본문</p>");
            AdminBrowser none = admins.loginWith();
            AdminBrowser viewer = admins.loginWith("test-post:VIEW");

            // When
            MockHttpServletResponse denied = none.get("/api/admin/translations/test-post/" + id);
            JsonNode overview = viewer.json(viewer.get("/api/admin/translations/test-post/" + id));

            // Then
            assertThat(List.of(Integer.toString(denied.getStatus()), overview.get("translatable")
                    .toString())).containsExactly("403", "false");
        }
    }

    @Nested
    @DisplayName("createDraft 테스트")
    class CreateDraftTest {

        @Test
        @DisplayName("원문을 복사한 임시 글이 만들어지고 같은 번역 묶음에 들어가며 감사 기록이 남는다")
        void createDraft_copy_createsDraftInSameGroup() {
            // Given
            long id = createPost("안내문", "<p>본문입니다</p>");
            AdminBrowser browser = editor();

            // When
            MockHttpServletResponse response = browser.postJson(drafts(id), "{\"locale\":\"en\"}");

            // Then
            JsonNode created = browser.json(response);
            long newId = created.get("id")
                    .asLong();
            TestPost source = posts.findById(id)
                    .orElseThrow();
            TestPost copy = posts.findById(newId)
                    .orElseThrow();
            List<AuditRecord> audit = auditLog.find(AuditLogQuery.builder()
                    .action(ContentAuditAction.TRANSLATE)
                    .build(), Pageable.unpaged())
                    .getContent();
            assertThat(List.of(Integer.toString(response.getStatus()), copy.getLocale(), copy.getStatus()
                    .name(), copy.getTitle(), copy.getBody(),
                    Boolean.toString(source.getTranslationGroupId() != null
                            && source.getTranslationGroupId()
                                    .equals(copy.getTranslationGroupId())),
                    Integer.toString(audit.size()), created.get("aiAssist")
                            .toString()))
                    .containsExactly("201", "en", "DRAFT", "안내문", "<p>본문입니다</p>", "true", "1", "null");
        }

        @Test
        @DisplayName("만든 뒤의 현황에는 두 언어판이 모두 보인다")
        void createDraft_afterCreate_overviewShowsBoth() {
            // Given
            long id = createPost("안내문", "<p>본문</p>");
            AdminBrowser browser = editor();
            browser.postJson(drafts(id), "{\"locale\":\"en\"}");

            // When
            JsonNode overview = browser.json(browser.get("/api/admin/translations/test-post/" + id));

            // Then
            assertThat(List.of(overview.get("locales")
                    .get(0)
                    .get("entry")
                    .get("locale")
                    .asString(),
                    overview.get("locales")
                            .get(1)
                            .get("entry")
                            .get("status")
                            .asString(),
                    overview.get("groupId")
                            .isNull() ? "none" : "group"))
                    .containsExactly("ko", "DRAFT", "group");
        }

        @Test
        @DisplayName("사람이 확인해 고친 제목과 본문을 보내면 그 값으로 만든다")
        void createDraft_withTitleAndBody_usesGivenValues() {
            // Given
            long id = createPost("안내문", "<p>본문</p>");
            AdminBrowser browser = editor();

            // When
            MockHttpServletResponse response = browser.postJson(drafts(id),
                    "{\"locale\":\"en\",\"title\":\"Notice\",\"body\":{\"html\":\"<p>Body</p>\",\"images\":[]}}");

            // Then
            TestPost copy = posts.findById(browser.json(response)
                    .get("id")
                    .asLong())
                    .orElseThrow();
            assertThat(List.of(copy.getTitle(), copy.getBody())).containsExactly("Notice", "<p>Body</p>");
        }

        @Test
        @DisplayName("같은 언어와 이미 있는 언어와 켜지 않은 언어는 400 validation(locale)이다")
        void createDraft_invalidLocale_returnsValidation() {
            // Given
            long id = createPost("안내문", "<p>본문</p>");
            AdminBrowser browser = editor();
            browser.postJson(drafts(id), "{\"locale\":\"en\"}");

            // When
            MockHttpServletResponse same = browser.postJson(drafts(id), "{\"locale\":\"ko\"}");
            MockHttpServletResponse existing = browser.postJson(drafts(id), "{\"locale\":\"en\"}");
            MockHttpServletResponse unknown = browser.postJson(drafts(id), "{\"locale\":\"fr\"}");

            // Then
            assertThat(List.of(fieldOf(browser, same), fieldOf(browser, existing), fieldOf(browser, unknown)))
                    .containsExactly("400 locale", "400 locale", "400 locale");
        }

        @Test
        @DisplayName("만들기 권한이 없으면 403이고 글이 늘지 않는다")
        void createDraft_withoutCreate_returnsForbidden() {
            // Given
            long id = createPost("안내문", "<p>본문</p>");
            AdminBrowser viewer = admins.loginWith("test-post:VIEW");

            // When
            MockHttpServletResponse response = viewer.postJson(drafts(id), "{\"locale\":\"en\"}");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), Long.toString(posts.count())))
                    .containsExactly("403", "1");
        }

        @Test
        @DisplayName("AI 번역을 확인하고 저장하면 AI 번역으로 기록되고, 공개 표시는 기본으로 꺼져 있다")
        void createDraft_aiTranslated_marksTranslation() {
            // Given
            long id = createPost("안내문", "<p>본문</p>");
            AdminBrowser browser = editor();

            // When
            MockHttpServletResponse response = browser.postJson(drafts(id),
                    "{\"locale\":\"en\",\"title\":\"Notice\",\"aiTranslated\":true}");

            // Then
            Owner owner = Owner.of("test-post", browser.json(response)
                    .get("id")
                    .asLong());
            assertThat(List.of(assistance.find(owner)
                    .map(AiAssistKind::name)
                    .orElse("none"),
                    assistance.publicLabel(owner)
                            .map(AiAssistKind::name)
                            .orElse("none"),
                    assistance.find(Owner.of("test-post", id))
                            .map(AiAssistKind::name)
                            .orElse("none")))
                    .containsExactly("TRANSLATION", "none", "none");
        }

        private String fieldOf(AdminBrowser browser, MockHttpServletResponse response) {
            return response.getStatus() + " " + browser.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString("");
        }
    }

    @Nested
    @DisplayName("suggest 테스트")
    class SuggestTest {

        @Test
        @DisplayName("번역 초안을 만들면 제안만 돌려주고 글을 저장하지 않는다")
        void suggest_validRequest_returnsSuggestionWithoutSaving() {
            // Given
            long id = createPost("안내문", "<p>본문</p>");
            AdminBrowser browser = editor();
            provider.answer("{\"title\":\"Notice\",\"body\":\"<p>Body</p>\",\"images\":[]}");

            // When
            MockHttpServletResponse response = browser.postJson(suggestion(id), "{\"locale\":\"en\"}");

            // Then
            JsonNode body = browser.json(response);
            assertThat(List.of(Integer.toString(response.getStatus()), body.get("title")
                    .asString(),
                    body.get("bodyHtml")
                            .asString(),
                    body.get("aiGenerated")
                            .toString(),
                    body.get("sourceLocale")
                            .asString(),
                    body.get("targetLocale")
                            .asString(),
                    Long.toString(posts.count())))
                    .containsExactly("200", "Notice", "<p>Body</p>", "true", "ko", "en", "1");
        }

        @Test
        @DisplayName("용어집은 원문에 나오는 말만 그 언어의 번역으로 보내고, 번역하지 않을 말은 가명 기호로 바꿔 보낸 뒤 되돌린다")
        void suggest_glossaryAndKeepTerms_areSentAndRestored() {
            // Given
            long id = createPost("교회 안내", "<p>은혜 공동체 예배 안내</p>");
            AdminBrowser browser = editor();
            provider.answer("{\"title\":\"Church notice\",\"body\":\"<p>[[P1]] guide</p>\",\"images\":[]}");

            // When
            MockHttpServletResponse response = browser.postJson(suggestion(id), "{\"locale\":\"en\"}");

            // Then
            String sent = provider.requests()
                    .getLast()
                    .messages()
                    .getFirst()
                    .text();
            JsonNode body = browser.json(response);
            assertThat(List.of(Boolean.toString(sent.contains("교회 => church")), Boolean.toString(sent.contains(
                    "예배 =>")), Boolean.toString(sent.contains("은혜 공동체")), Boolean.toString(
                            sent.contains(
                                    "[[P1]]")),
                    body.get("bodyHtml")
                            .asString(),
                    body.get("glossaryApplied")
                            .toString(),
                    body.get("keptTerms")
                            .toString()))
                    .containsExactly("true", "false", "false", "true", "<p>은혜 공동체 guide</p>", "[\"교회\"]",
                            "[\"은혜 공동체\"]");
        }

        @Test
        @DisplayName("글에 전화번호가 있으면 확인 전에는 422이고 공급자를 부르지 않는다")
        void suggest_phoneInPost_requiresConfirmation() {
            // Given
            long id = createPost("안내", "<p>문의 " + PHONE + "</p>");
            AdminBrowser browser = editor();

            // When
            MockHttpServletResponse response = browser.postJson(suggestion(id), "{\"locale\":\"en\"}");

            // Then
            assertThat(List.of(code(browser, response), Integer.toString(provider.requests()
                    .size()))).containsExactly("422 ai-personal-data", "0");
        }

        @Test
        @DisplayName("형식에 맞지 않는 답은 502 ai-invalid-output이다")
        void suggest_invalidAnswer_returnsInvalidOutput() {
            // Given
            long id = createPost("안내", "<p>본문</p>");
            AdminBrowser browser = editor();
            provider.answer("{\"title\":\"Notice\"}");

            // When
            MockHttpServletResponse response = browser.postJson(suggestion(id), "{\"locale\":\"en\"}");

            // Then
            assertThat(code(browser, response)).isEqualTo("502 ai-invalid-output");
        }

        @Test
        @DisplayName("원문과 같은 언어나 켜지 않은 언어는 400이고, 만들기 권한이 없으면 403이다")
        void suggest_invalidTargetOrNoPermission_isRejected() {
            // Given
            long id = createPost("안내", "<p>본문</p>");
            AdminBrowser browser = editor();
            AdminBrowser viewer = admins.loginWith("test-post:VIEW");

            // When
            MockHttpServletResponse same = browser.postJson(suggestion(id), "{\"locale\":\"ko\"}");
            MockHttpServletResponse unknown = browser.postJson(suggestion(id), "{\"locale\":\"fr\"}");
            MockHttpServletResponse denied = viewer.postJson(suggestion(id), "{\"locale\":\"en\"}");

            // Then
            assertThat(List.of(same.getStatus(), unknown.getStatus(), denied.getStatus(), provider.requests()
                    .size())).containsExactly(400, 400, 403, 0);
        }

        @Test
        @DisplayName("범용 작업 API로는 translate를 부를 수 없다(404)")
        void run_translateTaskThroughGenericApi_isNotFound() {
            // Given
            AdminBrowser browser = editor();

            // When
            MockHttpServletResponse response = AiFixtures.run(browser, AiFeature.TASK_TRANSLATE, "본문");

            // Then
            assertThat(List.of(response.getStatus(), provider.requests()
                    .size())).containsExactly(404, 0);
        }
    }

    @Nested
    @DisplayName("purge 테스트")
    class PurgeTest {

        @Test
        @DisplayName("AI 도움 기록은 글을 영구 삭제할 때 함께 지워진다")
        void clear_afterMark_removesRecord() {
            // Given
            Owner owner = Owner.of("test-post", 99);
            assistance.mark(owner, AiAssistKind.WRITING);

            // When
            assistance.clear(owner);

            // Then
            assertThat(Map.of("found", assistance.find(owner)
                    .isPresent())).containsEntry("found", false);
        }
    }

    @Nested
    @DisplayName("glossary 테스트")
    class GlossaryTest {

        private static final String GLOSSARY = "/api/admin/ai/glossary";

        private String updateBody(String term, String english, String keep) {
            return AiFixtures.json(Map.of("terms", List.of(Map.of("term", term, "translations", Map.of("en",
                    english))), "keep", List.of(keep)));
        }

        @Test
        @DisplayName("용어집의 처음 값은 설정 파일이고, 번역 칸은 기본 언어를 뺀 켠 언어다")
        void glossary_notStored_returnsYamlDefaults() {
            // Given
            AdminBrowser browser = admins.loginWith(AiSettings.GLOSSARY_MENU + ":VIEW");

            // When
            JsonNode glossary = browser.json(browser.get(GLOSSARY));

            // Then
            assertThat(List.of(glossary.at("/terms/0/term")
                    .asString(),
                    glossary.at("/terms/0/translations/en")
                            .asString(),
                    glossary.get("keep")
                            .toString(),
                    glossary.get("locales")
                            .toString(),
                    glossary.get("canUpdate")
                            .toString(),
                    glossary.get("version")
                            .toString()))
                    .containsExactly("교회", "church",
                            "[\"은혜 공동체\"]", "[\"en\"]", "false", "null");
        }

        @Test
        @DisplayName("용어집 메뉴의 UPDATE 권한으로 고치면 번역 초안이 그 용어집을 쓰고 설정 변경의 감사 기록이 남는다")
        void updateGlossary_withUpdatePermission_isUsedByTranslation() {
            // Given
            AdminBrowser glossaryEditor = admins.loginWith(AiSettings.GLOSSARY_MENU + ":VIEW", AiSettings.GLOSSARY_MENU
                    + ":UPDATE");
            MockHttpServletResponse updated = glossaryEditor.putJson(GLOSSARY, updateBody("안내", "notice", "데모 교회"));
            long id = createPost("교회 안내", "<p>데모 교회 소식</p>");
            AdminBrowser browser = editor();
            provider.answer("{\"title\":\"Notice\",\"body\":\"<p>[[P1]] news</p>\",\"images\":[]}");

            // When
            browser.postJson(suggestion(id), "{\"locale\":\"en\"}");

            // Then
            String sent = provider.requests()
                    .getLast()
                    .messages()
                    .getFirst()
                    .text();
            long audits = AiFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE target_id = :key")
                    .param("key", AiSettings.GLOSSARY_NAME)
                    .query(Long.class)
                    .single();
            assertThat(List.of(Integer.toString(updated.getStatus()), Boolean.toString(sent.contains(
                    "안내 => notice")), Boolean.toString(sent.contains("교회 => church")), Boolean.toString(
                            sent.contains(
                                    "데모 교회")),
                    Boolean.toString(audits >= 1))).containsExactly("200", "true", "false",
                            "false", "true");
        }

        @Test
        @DisplayName("UPDATE 권한이 없으면 고칠 수 없다(403)")
        void updateGlossary_viewOnly_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith(AiSettings.GLOSSARY_MENU + ":VIEW");

            // When
            MockHttpServletResponse response = browser.putJson(GLOSSARY, updateBody("안내", "notice", "기관"));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("용어집 메뉴 권한이 없으면 볼 수도 없다(403)")
        void glossary_withoutMenu_isForbidden() {
            // Given
            AdminBrowser browser = editor();

            // When
            MockHttpServletResponse response = browser.get(GLOSSARY);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("같은 원문의 말이 두 행에 있으면 뒤의 행의 원문 칸을 가리키는 400이다")
        void updateGlossary_duplicateTerm_pointsToLaterRow() {
            // Given
            AdminBrowser browser = admins.loginWith(AiSettings.GLOSSARY_MENU + ":VIEW", AiSettings.GLOSSARY_MENU
                    + ":UPDATE");
            String body = AiFixtures.json(Map.of("terms", List.of(Map.of("term", "안내", "translations", Map.of(
                    "en", "notice")), Map.of("term", " 안내 ", "translations", Map.of("en", "guide"))), "keep",
                    List.of()));

            // When
            MockHttpServletResponse response = browser.putJson(GLOSSARY, body);

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString())).containsExactly("400", "terms[1].term");
        }

        @Test
        @DisplayName("너무 긴 번역은 그 행의 그 언어 칸을 가리키는 400이다")
        void updateGlossary_longTranslation_pointsToCell() {
            // Given
            AdminBrowser browser = admins.loginWith(AiSettings.GLOSSARY_MENU + ":VIEW", AiSettings.GLOSSARY_MENU
                    + ":UPDATE");

            // When
            MockHttpServletResponse response = browser.putJson(GLOSSARY, updateBody("안내", "n".repeat(101),
                    "기관"));

            // Then
            assertThat(browser.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString()).isEqualTo("terms[0].translations[en]");
        }
    }
}
