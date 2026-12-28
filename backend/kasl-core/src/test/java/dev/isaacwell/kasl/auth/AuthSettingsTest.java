package dev.isaacwell.kasl.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.auth.internal.AuthSettings;
import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.security.PermissionAction;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

/**
 * 인증 설정의 해석(RP ID, 허용 origin)과 메뉴·권한 값의 검증. DB 없이 돈다.
 */
class AuthSettingsTest {

    private static KaslProperties createProperties(String... pairs) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("kasl.site.code", "demo");
        for (int i = 0; i < pairs.length; i += 2) {
            values.put(pairs[i], pairs[i + 1]);
        }
        return new Binder(new MapConfigurationPropertySource(values)).bind("kasl", KaslProperties.class)
                .get();
    }

    @Nested
    @DisplayName("from 테스트")
    class FromTest {

        @Test
        @DisplayName("RP ID를 적지 않으면 사이트 주소의 호스트를 쓴다")
        void from_withoutRpId_usesBaseUrlHost() {
            // Given
            KaslProperties properties = createProperties("kasl.site.base-url", "https://example.org",
                    "kasl.admin.path", "/mgr-7f3k2q");

            // When
            AuthSettings settings = AuthSettings.from(properties);

            // Then
            assertThat(settings.rpId()).isEqualTo("example.org");
        }

        @Test
        @DisplayName("허용 origin은 사이트 주소 하나이고, 임시 주소를 적으면 그것까지 둘이다")
        void from_withAdditionalOrigin_allowsBothOrigins() {
            // Given
            KaslProperties properties = createProperties("kasl.site.base-url", "https://example.org/",
                    "kasl.admin.path", "/mgr-7f3k2q", "kasl.auth.additional-origin", "https://new.example.org");

            // When
            AuthSettings settings = AuthSettings.from(properties);

            // Then
            assertThat(settings.origins()).containsExactlyInAnyOrder("https://example.org", "https://new.example.org");
        }

        @Test
        @DisplayName("사이트 주소의 호스트가 RP ID의 하위 도메인이 아니면 시작을 거부한다")
        void from_baseUrlOutsideRpId_fails() {
            // Given
            KaslProperties properties = createProperties("kasl.site.base-url", "https://example.org",
                    "kasl.admin.path", "/mgr-7f3k2q", "kasl.auth.rp-id", "example.net");

            // When & Then
            assertThatThrownBy(() -> AuthSettings.from(properties)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("RP ID");
        }

        @Test
        @DisplayName("운영 환경에서 사이트 주소가 없으면 시작을 거부한다")
        void from_productionWithoutBaseUrl_fails() {
            // Given
            KaslProperties properties = createProperties("kasl.admin.path", "/mgr-7f3k2q");

            // When & Then
            assertThatThrownBy(() -> AuthSettings.from(properties)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.site.base-url");
        }

        @Test
        @DisplayName("운영 환경에서는 http 주소를 받지 않는다(localhost도)")
        void from_productionWithHttpLocalhost_fails() {
            // Given
            KaslProperties properties = createProperties("kasl.site.base-url", "http://localhost:8080",
                    "kasl.admin.path", "/mgr-7f3k2q");

            // When & Then
            assertThatThrownBy(() -> AuthSettings.from(properties)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("https");
        }

        @Test
        @DisplayName("개발 환경에서는 설정 없이 http://localhost를 쓴다")
        void from_developmentWithoutBaseUrl_usesLocalhost() {
            // Given
            KaslProperties properties = createProperties("kasl.environment", "development");

            // When
            AuthSettings settings = AuthSettings.from(properties);

            // Then
            assertThat(List.of(settings.rpId(), String.join(",", settings.origins()))).containsExactly("localhost",
                    "http://localhost:8080");
        }

        @Test
        @DisplayName("링크는 사이트 주소와 관리자 주소로 만들고 토큰을 fragment에 둔다")
        void setupUrl_token_buildsFragmentLink() {
            // Given
            AuthSettings settings = AuthSettings.from(createProperties("kasl.site.base-url", "https://example.org",
                    "kasl.admin.path", "/mgr-7f3k2q"));

            // When
            String url = settings.setupUrl("TOKEN");

            // Then
            assertThat(url).isEqualTo("https://example.org/mgr-7f3k2q/setup#TOKEN");
        }
    }

    @Nested
    @DisplayName("AdminMenus 생성자 테스트")
    class AdminMenusConstructorTest {

        @Test
        @DisplayName("같은 키의 메뉴가 두 번 등록되면 시작을 거부한다")
        void constructor_duplicateKey_fails() {
            // Given
            List<AdminMenu> menus = List.of(
                    AdminMenu.site("notice", "a", AdminMenuGroup.CONTENT, PermissionAction.VIEW),
                    AdminMenu.site("notice", "b", AdminMenuGroup.CONTENT, PermissionAction.VIEW));

            // When & Then
            assertThatThrownBy(() -> new AdminMenus(menus)).isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("코어 구역의 메뉴가 사이트 기능 구역의 메뉴보다 앞에 온다")
        void all_coreAndSiteMenus_listsCoreFirst() {
            // Given
            AdminMenus menus = new AdminMenus(List.of(
                    AdminMenu.site("a-site", "a", AdminMenuGroup.CONTENT, PermissionAction.VIEW),
                    AdminMenu.core("z-core", "z", AdminMenuGroup.CONTENT, PermissionAction.VIEW)));

            // When
            List<String> keys = menus.all()
                    .stream()
                    .map(AdminMenu::key)
                    .toList();

            // Then
            assertThat(keys).containsExactly("z-core", "a-site");
        }
    }

    @Nested
    @DisplayName("AdminMenu 생성자 테스트")
    class AdminMenuConstructorTest {

        @Test
        @DisplayName("권한 글자의 구분자(:)가 든 키는 받지 않는다")
        void constructor_keyWithColon_fails() {
            // Given
            String key = "notice:edit";

            // When & Then
            assertThatThrownBy(() -> AdminMenu.site(key, "a", AdminMenuGroup.CONTENT, PermissionAction.VIEW))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("동작이 하나도 없는 메뉴는 받지 않는다")
        void constructor_noActions_fails() {
            // Given
            String key = "notice";

            // When & Then
            assertThatThrownBy(() -> AdminMenu.site(key, "a", AdminMenuGroup.CONTENT))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("AdminPermission.parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("메뉴:동작 글자를 읽는다")
        void parse_menuAndAction_returnsPermission() {
            // Given
            String text = "notice:update";

            // When
            AdminPermission permission = AdminPermission.parse(text);

            // Then
            assertThat(permission).isEqualTo(new AdminPermission("notice", PermissionAction.UPDATE));
        }

        @Test
        @DisplayName("구분자가 없으면 거부한다")
        void parse_withoutColon_fails() {
            // Given
            String text = "notice";

            // When & Then
            assertThatThrownBy(() -> AdminPermission.parse(text)).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
