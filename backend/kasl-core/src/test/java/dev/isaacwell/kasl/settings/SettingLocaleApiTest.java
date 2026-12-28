package dev.isaacwell.kasl.settings;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 언어를 둘 켠 사이트에서 꼭 채울 설정(사이트 이름)의 언어별 값: 기본 언어 아닌 값은 비우거나 되돌릴 수 있고, 그때 기본 언어의 값을 쓴다.
 */
// 언어 둘을 켠 설정이 필요하다. 앱을 하나 더 띄우지 않게 첫 HTML 테스트와 같은 설정(같은 앱 컨텍스트)을 쓴다.
@KaslIntegrationTest(classes = TestApplication.class, properties = {
        "kasl.frontend.manifest=classpath:fixtures/first-html/kasl-manifest.json", "kasl.i18n.locales=ko,en",
        "kasl.admin.path=/mgr-test01", "kasl.seo.indexing=true"})
class SettingLocaleApiTest {

    private static final String SITE_NAME = "/api/admin/settings/" + SiteSettings.SITE_NAME.name();

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private Settings settings;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        settings.invalidate();
        settings.set(SiteSettings.SITE_NAME, "ko", "시험 사이트", SettingChange.withoutReason());
        settings.set(SiteSettings.SITE_NAME, "en", "Test Site", SettingChange.withoutReason());
    }

    @Test
    @DisplayName("꼭 채울 값이어도 다른 언어의 값은 되돌릴 수 있다")
    void reset_requiredOtherLocale_succeeds() {
        // Given
        AdminBrowser browser = admins.loginAsSuperAdmin();

        // When
        MockHttpServletResponse response = browser.deleteJson(SITE_NAME, "{\"locale\":\"en\"}");

        // Then
        assertThat(List.of(response.getStatus(), settings.find(SiteSettings.SITE_NAME, "en")
                .stored())).containsExactly(200, false);
    }

    @Test
    @DisplayName("꼭 채울 값의 다른 언어 값을 비워 저장하면 그 언어의 값이 지워져 기본 언어의 값을 쓴다")
    void update_blankRequiredOtherLocale_removesThatLocale() {
        // Given
        AdminBrowser browser = admins.loginAsSuperAdmin();

        // When
        MockHttpServletResponse response = browser.putJson(SITE_NAME, "{\"value\":\"\",\"locale\":\"en\"}");

        // Then
        assertThat(List.of(response.getStatus(), settings.find(SiteSettings.SITE_NAME, "en")
                .stored(), settings.get(SiteSettings.SITE_NAME, "en")))
                .containsExactly(200, false, "시험 사이트");
    }
}
