package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 옛 주소 리다이렉트의 관리자 API: 목록·추가·삭제, 메뉴 {@code redirect}의 권한, 감사 기록.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class RedirectApiTest {

    private static final String BASE = "/api/admin/redirects";

    @Autowired
    private Redirects redirects;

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
        redirects.invalidate();
    }

    private RedirectRule createRule(String oldPath, String newPath) {
        return redirects.add(new RedirectRequest(oldPath, newPath, false, null));
    }

    private AdminBrowser createManager() {
        return admins.loginWith("redirect:VIEW", "redirect:CREATE", "redirect:DELETE");
    }

    private static long auditCount(String action) {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("add 테스트")
    class AddTest {

        @Test
        @DisplayName("추가하면 201과 저장된 규칙이 온다")
        void add_validRule_returnsCreated() {
            // Given
            AdminBrowser browser = createManager();

            // When
            MockHttpServletResponse response = browser.postJson(BASE,
                    "{\"oldPath\":\"/old-page\",\"newPath\":\"/new-page\",\"note\":\"개편\"}");

            // Then
            JsonNode rule = browser.json(response);
            assertThat(response.getStatus() + " " + rule.path("oldPath")
                    .asString() + " "
                    + rule.path("newPath")
                            .asString()
                    + " " + rule.path("prefix")
                            .asBoolean()
                    + " " + rule.path("source")
                            .asString())
                    .isEqualTo("201 /old-page /new-page false admin");
        }

        @Test
        @DisplayName("추가는 감사 로그에 남는다")
        void add_validRule_recordsAudit() {
            // Given
            AdminBrowser browser = createManager();

            // When
            browser.postJson(BASE, "{\"oldPath\":\"/old-page\",\"newPath\":\"/new-page\"}");

            // Then
            assertThat(auditCount("site.redirect.add")).isEqualTo(1);
        }

        @Test
        @DisplayName("넣은 관리자의 id가 규칙에 남는다")
        void add_validRule_storesCreator() {
            // Given
            AdminBrowser browser = createManager();

            // When
            MockHttpServletResponse response = browser.postJson(BASE,
                    "{\"oldPath\":\"/old-page\",\"newPath\":\"/new-page\"}");

            // Then
            assertThat(browser.json(response)
                    .path("createdBy")
                    .asLong()).isEqualTo(browser.admin()
                            .id());
        }

        @Test
        @DisplayName("다른 사이트의 주소를 새 주소로 넣으면 400이고 newPath 항목의 오류다")
        void add_externalNewPath_isBadRequest() {
            // Given
            AdminBrowser browser = createManager();

            // When
            MockHttpServletResponse response = browser.postJson(BASE,
                    "{\"oldPath\":\"/old-page\",\"newPath\":\"https://evil.example/\"}");

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString()).isEqualTo("400 newPath");
        }

        @Test
        @DisplayName("같은 옛 주소를 다시 넣으면 409다")
        void add_duplicate_isConflict() {
            // Given
            AdminBrowser browser = createManager();
            browser.postJson(BASE, "{\"oldPath\":\"/old-page\",\"newPath\":\"/new-page\"}");

            // When
            MockHttpServletResponse response = browser.postJson(BASE,
                    "{\"oldPath\":\"/old-page\",\"newPath\":\"/other\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("추가 권한이 없으면 403이다")
        void add_withoutCreatePermission_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("redirect:VIEW");

            // When
            MockHttpServletResponse response = browser.postJson(BASE,
                    "{\"oldPath\":\"/old-page\",\"newPath\":\"/new-page\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("목록은 검색어로 걸러 최근에 넣은 것부터 준다")
        void list_withQuery_filtersNewestFirst() {
            // Given
            createRule("/news/1", "/boards/news/1");
            createRule("/about-us", "/about");
            createRule("/news/2", "/boards/news/2");
            AdminBrowser browser = createManager();

            // When
            JsonNode page = browser.json(browser.get(BASE + "?q=news"));

            // Then
            assertThat(page.path("totalItems")
                    .asInt() + " "
                    + page.path("items")
                            .path(0)
                            .path("oldPath")
                            .asString())
                    .isEqualTo("2 /news/2");
        }

        @Test
        @DisplayName("조회 권한이 없으면 목록은 403이다")
        void list_withoutViewPermission_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get(BASE);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("remove 테스트")
    class RemoveTest {

        @Test
        @DisplayName("삭제하면 204이고 감사 로그에 남는다")
        void remove_existingRule_returnsNoContentAndRecordsAudit() {
            // Given
            RedirectRule rule = createRule("/old-page", "/new-page");
            AdminBrowser browser = createManager();

            // When
            MockHttpServletResponse response = browser.delete(BASE + "/" + rule.id());

            // Then
            assertThat(response.getStatus() + " " + auditCount("site.redirect.remove")).isEqualTo("204 1");
        }

        @Test
        @DisplayName("없는 규칙을 삭제하면 404다")
        void remove_unknownRule_isNotFound() {
            // Given
            AdminBrowser browser = createManager();

            // When
            MockHttpServletResponse response = browser.delete(BASE + "/999999");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("삭제 권한이 없으면 403이다")
        void remove_withoutDeletePermission_isForbidden() {
            // Given
            RedirectRule rule = createRule("/old-page", "/new-page");
            AdminBrowser browser = admins.loginWith("redirect:VIEW", "redirect:CREATE");

            // When
            MockHttpServletResponse response = browser.delete(BASE + "/" + rule.id());

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }
}
