package dev.isaacwell.kasl.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.audit.PersonalDataMenu;
import dev.isaacwell.kasl.auth.internal.SuperAdminFeature;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.testapp.TestApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.JsonNode;

/**
 * 종류 이름 API: 관리자 화면이 키를 이름으로 바꾸는 목록.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class TypeNamesApiTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlers;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    @Nested
    @DisplayName("names 테스트")
    class NamesTest {

        @Test
        @DisplayName("최고관리자 전용 메뉴의 키(계정 관리의 accounts)도 메뉴 이름으로 준다")
        void names_superAdminMenu_hasMenuName() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            JsonNode names = browser.json(browser.get("/api/admin/type-names"));

            // Then
            assertThat(names.path("accounts")
                    .asString()).isEqualTo("계정 관리");
        }

        @Test
        @DisplayName("최고관리자 전용 메뉴는 모두 이름이 있다(키나 메시지 키가 그대로 보이지 않는다)")
        void names_everySuperAdminMenu_hasReadableName() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            JsonNode names = browser.json(browser.get("/api/admin/type-names"));

            // Then
            List<String> unnamed = new ArrayList<>();
            // 이 앱은 판매하지 않지만 판매하는 사이트에만 있는 메뉴도 이름이 있다. 판매를 그만둔 뒤에도 앞서 남은 기록에 보여야 한다
            for (SuperAdminFeature feature : SuperAdminFeature.values()) {
                String name = names.path(feature.key())
                        .asString("");
                if (name.isBlank() || name.equals(feature.key()) || name.equals(feature.labelKey())) {
                    unnamed.add(feature.key());
                }
            }
            assertThat(unnamed).isEmpty();
        }

        @Test
        @DisplayName("메뉴가 아닌 이름으로 접속기록에 남는 최고관리자 화면도 모두 이름이 있다")
        void names_everyPersonalDataScreen_hasReadableName() {
            // Given
            AdminBrowser browser = admins.loginWith();
            Set<String> screens = handlers.getHandlerMethods()
                    .values()
                    .stream()
                    .map(handler -> handler.getMethodAnnotation(PersonalDataMenu.class))
                    .filter(menu -> menu != null && menu.superAdminScreen())
                    .map(PersonalDataMenu::value)
                    .collect(Collectors.toSet());

            // When
            JsonNode names = browser.json(browser.get("/api/admin/type-names"));

            // Then
            assertThat(screens).contains("retention-hold", "audit-log")
                    .allSatisfy(screen -> assertThat(names.path(screen)
                            .asString("")).isNotBlank()
                            .isNotEqualTo(screen)
                            .doesNotStartWith("kasl."));
        }
    }
}
