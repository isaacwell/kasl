package org.example.demo;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import java.util.ArrayList;
import java.util.List;
import org.example.demo.examplepost.ExamplePostAdminController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * 사이트 기능의 문구 사전({@code messages/site/<기능>.properties}, 앱이 저절로 찾는다)이 코어가 내보내는 이름으로 풀리는지: 관리자 메뉴의 이름과 휴지통의 종류 이름.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
class DemoMessagesTest {

    @Autowired
    private AdminTestClient admins;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    @Nested
    @DisplayName("사이트 문구 사전 테스트")
    class SiteMessagesTest {

        @Test
        @DisplayName("관리자 메뉴의 이름은 사이트 문구 사전의 글로 나온다(메시지 키가 그대로 나오지 않는다)")
        void me_siteMenus_haveLabelsFromSiteMessages() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            List<String> labels = new ArrayList<>();
            for (JsonNode menu : browser.json(browser.get("/api/admin/auth/me"))
                    .get("menus")) {
                if (menu.get("key")
                        .asString()
                        .startsWith("example-")) {
                    labels.add(menu.get("key")
                            .asString() + "="
                            + menu.get("label")
                                    .asString());
                }
            }

            // Then
            assertThat(labels).containsExactlyInAnyOrder("example-post=행사 안내", "example-ordered=사업 분야",
                    "example-page=인사말");
        }

        @Test
        @DisplayName("휴지통의 종류 이름은 사이트 문구 사전의 글로 나온다")
        void trash_siteContentType_hasLabelFromSiteMessages() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            JsonNode post = browser.json(browser.postJson(ExamplePostAdminController.BASE,
                    "{\"title\":\"지울 글\",\"body\":{\"html\":\"<p>본문</p>\",\"images\":[]},"
                            + "\"startsOn\":\"2026-04-08\",\"venue\":\"대강당\"}"));
            browser.delete(ExamplePostAdminController.BASE + "/" + post.get("id")
                    .asLong());

            // When
            JsonNode item = browser.json(browser.get("/api/admin/trash"))
                    .get("items")
                    .get(0);

            // Then
            assertThat(item.get("type")
                    .asString() + "="
                    + item.get("typeLabel")
                            .asString())
                    .isEqualTo("example-post=행사 안내");
        }
    }
}
