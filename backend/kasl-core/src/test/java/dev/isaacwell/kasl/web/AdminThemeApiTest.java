package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.test.TestImages;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.web.internal.AdminTheme;
import dev.isaacwell.kasl.web.internal.AdminThemes;
import dev.isaacwell.kasl.web.internal.SiteAuditAction;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 관리자 화면의 로고와 대표 색 API: 최고관리자만 바꾸고 다른 관리자는 읽기만 한다. 대비가 모자란 색은 저장 전에 이유를 받고 저장도 막힌다. 바꾼 것은 감사 로그에 남고, 관리자 화면의 진입 HTML은
 * 테마 스타일을 잇고 로고 메타를 싣는다.
 */
// 첫 HTML 테스트와 같은 설정이라 앱 컨텍스트를 함께 쓴다.
@KaslIntegrationTest(classes = TestApplication.class, properties = {
        "kasl.frontend.manifest=classpath:fixtures/first-html/kasl-manifest.json", "kasl.i18n.locales=ko,en",
        "kasl.admin.path=/mgr-test01", "kasl.seo.indexing=true"})
class AdminThemeApiTest {

    private static final String BASE = "/api/admin/admin-theme";

    private static final String ADMIN = "/mgr-test01";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private Settings settings;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private StoredFiles files;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        // 설정 저장소는 값을 잠깐 메모리에 둔다. 저장했다가 되돌려 캐시를 비우고 기본값에서 시작한다
        settings.set(SiteSettings.ADMIN_PRIMARY_COLOR, AdminTheme.DEFAULT_PRIMARY, SettingChange.withoutReason());
        settings.reset(SiteSettings.ADMIN_PRIMARY_COLOR, null, SettingChange.withoutReason());
        settings.set(SiteSettings.ADMIN_DARK_PRIMARY_COLOR, "#000000", SettingChange.withoutReason());
        settings.reset(SiteSettings.ADMIN_DARK_PRIMARY_COLOR, null, SettingChange.withoutReason());
        settings.set(SiteSettings.ADMIN_FOCUS_COLOR, "#000000", SettingChange.withoutReason());
        settings.reset(SiteSettings.ADMIN_FOCUS_COLOR, null, SettingChange.withoutReason());
    }

    private static long auditCount(String action) {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(Long.class)
                .single();
    }

    private static String color(String value, long version) {
        return "{\"primaryColor\":\"" + value + "\",\"version\":" + version + "}";
    }

    private static String colors(String primary, String dark, String focus) {
        return "{\"primaryColor\":\"" + primary + "\",\"version\":null,\"darkPrimaryColor\":\"" + dark
                + "\",\"darkVersion\":null,\"focusColor\":\"" + focus + "\",\"focusVersion\":null}";
    }

    private String uploadLogo(AdminBrowser admin) {
        return testFiles.uploadImage("로고.png", TestImages.png(320, 80), AdminThemes.LOGO_SLOT, null, admin.admin()
                .id())
                .id();
    }

    private static String logo(String fileId, String alt) {
        return logo(fileId, alt, null);
    }

    private static String logo(String fileId, String alt, @Nullable String version) {
        return "{\"logo\":{\"fileId\":\"" + fileId + "\",\"altState\":\"DESCRIBED\",\"alt\":\"" + alt
                + "\",\"longDescription\":null},\"version\":" + (version == null ? "null" : "\"" + version + "\"")
                + "}";
    }

    private static String content(MockHttpServletResponse response) throws Exception {
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    @Nested
    @DisplayName("adminTheme 테스트")
    class AdminThemeStateTest {

        @Test
        @DisplayName("최고관리자에게는 기본 녹색과 계산 결과가 바꿀 수 있는 값으로 온다")
        void adminTheme_superAdmin_editableDefault() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            JsonNode state = admin.json(admin.get(BASE));

            // Then
            assertThat(state.get("primaryColor")
                    .asString() + " "
                    + state.get("editable")
                            .asBoolean()
                    + " "
                    + state.get("palette")
                            .get("problems")
                            .size())
                    .isEqualTo(AdminTheme.DEFAULT_PRIMARY + " true 0");
        }

        @Test
        @DisplayName("일반 관리자에게는 같은 값이 읽기 전용으로 오고 바꾸기·확인·로고 API는 403이다")
        void adminTheme_regularAdmin_readOnlyAndForbidden() {
            // Given
            AdminBrowser admin = admins.loginWith("test:VIEW");

            // When
            JsonNode state = admin.json(admin.get(BASE));
            int check = admin.postJson(BASE + "/check", "{\"primaryColor\":\"#0b57d0\"}")
                    .getStatus();
            int change = admin.putJson(BASE + "/color", color("#0b57d0", 0))
                    .getStatus();
            int reset = admin.deleteJson(BASE + "/color", "{\"version\":0}")
                    .getStatus();
            int saveLogo = admin.putJson(BASE + "/logo", logo("f_none", "로고"))
                    .getStatus();
            int removeLogo = admin.delete(BASE + "/logo")
                    .getStatus();

            // Then
            assertThat(state.get("editable")
                    .asBoolean()).isFalse();
            assertThat(state.get("primaryColor")
                    .asString()).isEqualTo(AdminTheme.DEFAULT_PRIMARY);
            assertThat(new int[]{check, change, reset, saveLogo, removeLogo}).containsOnly(403);
            assertThat(settings.get(SiteSettings.ADMIN_PRIMARY_COLOR)).isEqualTo(AdminTheme.DEFAULT_PRIMARY);
        }

        @Test
        @DisplayName("로그인하지 않으면 볼 수도 없다")
        void adminTheme_anonymous_unauthorized() {
            // When
            int status = admins.newBrowser()
                    .get(BASE)
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(401);
        }
    }

    @Nested
    @DisplayName("check 테스트")
    class CheckTest {

        @Test
        @DisplayName("밝은 바탕과 대비가 모자란 색은 이유와 제안 색을 받고 저장되지 않는다")
        void check_paleColor_problemAndSuggestion() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            JsonNode palette = admin.json(admin.postJson(BASE + "/check", "{\"primaryColor\":\"#A0D0A0\"}"));

            // Then
            assertThat(palette.get("problems")
                    .get(0)
                    .get("code")
                    .asString()).isEqualTo(AdminTheme.Problem.LIGHT_BACKGROUND);
            assertThat(palette.get("suggestion")
                    .isString()).isTrue();
            assertThat(settings.get(SiteSettings.ADMIN_PRIMARY_COLOR)).isEqualTo(AdminTheme.DEFAULT_PRIMARY);
        }

        @Test
        @DisplayName("초점 색이 대표 색과 거의 같으면 안내를 준다")
        void check_focusLikePrimary_note() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            JsonNode palette = admin.json(admin.postJson(BASE + "/check",
                    "{\"primaryColor\":\"#177245\",\"focusColor\":\"#187346\"}"));

            // Then
            assertThat(palette.get("notes")
                    .get(0)
                    .asString()).isEqualTo(AdminTheme.Palette.FOCUS_LIKE_PRIMARY);
        }

        @Test
        @DisplayName("#rrggbb 모양이 아니면 대표 색 칸의 오류로 400이다")
        void check_invalid_badRequest() throws Exception {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/check", "{\"primaryColor\":\"green\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
            assertThat(content(response)).contains("primaryColor");
        }
    }

    @Nested
    @DisplayName("changeColor 테스트")
    class ChangeColorTest {

        @Test
        @DisplayName("쓸 수 있는 색을 저장하면 감사 로그에 남고 관리자 HTML이 테마 스타일을 잇는다")
        void changeColor_usable_savedAuditedAndLinked() throws Exception {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            long before = auditCount("setting.change");

            // When
            JsonNode state = admin.json(admin.putJson(BASE + "/color", color("#0B57D0", 0)));
            MockHttpServletResponse stylesheet = admin.get(ADMIN + "/" + AdminThemes.STYLESHEET);
            String html = content(admins.newBrowser()
                    .get(ADMIN));

            // Then
            assertThat(state.get("primaryColor")
                    .asString()).isEqualTo("#0b57d0");
            assertThat(auditCount("setting.change")).isEqualTo(before + 1);
            assertThat(stylesheet.getContentType()).startsWith("text/css");
            assertThat(content(stylesheet)).contains("--color-primary: #0b57d0")
                    .contains("forced-colors");
            assertThat(html).contains(ADMIN + "/" + AdminThemes.STYLESHEET + "?v=0b57d0");
        }

        @Test
        @DisplayName("기본 색이면 관리자 HTML이 테마 스타일을 잇지 않는다")
        void changeColor_default_noStylesheetLink() throws Exception {
            // When
            String html = content(admins.newBrowser()
                    .get(ADMIN));

            // Then
            assertThat(html).doesNotContain(AdminThemes.STYLESHEET);
        }

        @Test
        @DisplayName("대비가 모자란 색은 저장하지 않고 대표 색 칸의 오류로 400이다")
        void changeColor_paleColor_rejected() throws Exception {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = admin.putJson(BASE + "/color", color("#a0d0a0", 0));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
            assertThat(content(response)).contains("primaryColor");
            assertThat(settings.get(SiteSettings.ADMIN_PRIMARY_COLOR)).isEqualTo(AdminTheme.DEFAULT_PRIMARY);
        }

        @Test
        @DisplayName("읽은 뒤 다른 사람이 먼저 바꿨으면 409이고, 되돌리기는 기본 녹색으로 돌린다")
        void changeColor_staleVersion_conflictThenReset() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            long version = admin.json(admin.putJson(BASE + "/color", color("#0b57d0", 0)))
                    .get("version")
                    .asLong();

            // When
            int stale = admin.putJson(BASE + "/color", color("#7a1fa2", version + 5))
                    .getStatus();
            JsonNode reset = admin.json(admin.deleteJson(BASE + "/color", "{\"version\":" + version + "}"));

            // Then
            assertThat(stale).isEqualTo(409);
            assertThat(reset.get("primaryColor")
                    .asString()).isEqualTo(AdminTheme.DEFAULT_PRIMARY);
        }
    }

    @Nested
    @DisplayName("changeColor 테스트(어두운 테마 대표 색과 초점 색)")
    class ChangeColorsTest {

        @Test
        @DisplayName("어두운 테마 대표 색과 초점 색을 함께 저장하면 키마다 감사 로그에 남고 테마 스타일이 초점·채움·링크 토큰까지 덮는다")
        void changeColor_darkAndFocus_savedAuditedAndStyled() throws Exception {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            long before = auditCount("setting.change");

            // When
            JsonNode state = admin.json(admin.putJson(BASE + "/color",
                    colors(AdminTheme.DEFAULT_PRIMARY, "#6FCF97", "#c2410c")));
            String stylesheet = content(admin.get(ADMIN + "/" + AdminThemes.STYLESHEET));
            String html = content(admins.newBrowser()
                    .get(ADMIN));

            // Then
            assertThat(state.get("darkPrimaryColor")
                    .asString() + " "
                    + state.get("focusColor")
                            .asString())
                    .isEqualTo("#6fcf97 #c2410c");
            assertThat(auditCount("setting.change")).isEqualTo(before + 2);
            assertThat(stylesheet).contains("--color-focus-ring: #c2410c")
                    .contains("--color-primary-fill: ")
                    .contains("--color-on-primary-fill: #ffffff")
                    .contains("--color-link: ");
            assertThat(html).contains(AdminThemes.STYLESHEET + "?v=177245-d6fcf97-fc2410c");
        }

        @Test
        @DisplayName("밝은 바탕과 3:1에 못 미치는 초점 색은 초점 색 칸의 오류로 400이고 함께 보낸 대표 색도 바뀌지 않는다")
        void changeColor_paleFocus_rejectedWithoutPartialSave() throws Exception {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = admin.putJson(BASE + "/color", colors("#0b57d0", "", "#ffd400"));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
            assertThat(content(response)).contains("focusColor");
            assertThat(settings.get(SiteSettings.ADMIN_PRIMARY_COLOR) + " "
                    + settings.get(SiteSettings.ADMIN_FOCUS_COLOR)).isEqualTo(AdminTheme.DEFAULT_PRIMARY + " ");
        }

        @Test
        @DisplayName("되돌리기는 따로 고른 어두운 테마 대표 색과 초점 색도 비운다")
        void resetColor_overrides_cleared() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            admin.putJson(BASE + "/color", colors("#0b57d0", "#6fcf97", "#c2410c"));

            // When
            JsonNode reset = admin.json(admin.deleteJson(BASE + "/color", "{}"));

            // Then
            assertThat(reset.get("primaryColor")
                    .asString() + " "
                    + reset.get("darkPrimaryColor")
                            .isNull()
                    + " "
                    + reset.get("focusColor")
                            .isNull())
                    .isEqualTo(AdminTheme.DEFAULT_PRIMARY + " true true");
        }
    }

    @Nested
    @DisplayName("saveLogo 테스트")
    class SaveLogoTest {

        @Test
        @DisplayName("대체 텍스트가 없으면 받지 않는다")
        void saveLogo_blankAlt_badRequest() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String fileId = uploadLogo(admin);

            // When
            int status = admin.putJson(BASE + "/logo", logo(fileId, " "))
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(400);
            assertThat(auditCount(SiteAuditAction.ADMIN_LOGO_UPDATE.code())).isZero();
        }

        @Test
        @DisplayName("로고를 붙이면 공개 파일이 되고 감사 로그에 남으며 관리자 HTML에 로고 메타가 실린다. 지우면 사라진다")
        void saveLogo_described_publicAuditedAndShown() throws Exception {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String fileId = uploadLogo(admin);

            // When
            JsonNode saved = admin.json(admin.putJson(BASE + "/logo", logo(fileId, "시험 기관 로고")));
            String html = content(admins.newBrowser()
                    .get(ADMIN));
            String visibility = files.find(fileId)
                    .map(file -> file.visibility()
                            .name())
                    .orElse("DELETED");
            JsonNode removed = admin.json(admin.deleteJson(BASE + "/logo", "{\"version\":\"" + saved.get("logoVersion")
                    .asString() + "\"}"));

            // Then
            assertThat(saved.get("logoImage")
                    .get("alt")
                    .asString()).isEqualTo("시험 기관 로고");
            assertThat(visibility).isEqualTo("PUBLIC");
            assertThat(html).contains("name=\"kasl-admin-logo\"")
                    .contains("content=\"시험 기관 로고\"");
            assertThat(removed.get("logoImage")
                    .isNull()).isTrue();
            assertThat(auditCount(SiteAuditAction.ADMIN_LOGO_UPDATE.code()) + " "
                    + auditCount(SiteAuditAction.ADMIN_LOGO_REMOVE.code())).isEqualTo("1 1");
        }

        @Test
        @DisplayName("읽은 뒤 다른 사람이 로고를 바꿨으면 저장과 삭제가 409이고, 다시 읽은 버전이면 저장된다")
        void saveLogo_staleVersion_conflict() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String first = uploadLogo(admin);
            String second = uploadLogo(admin);
            String read = admin.json(admin.putJson(BASE + "/logo", logo(first, "시험 기관 로고")))
                    .get("logoVersion")
                    .asString();
            String changed = admin.json(admin.putJson(BASE + "/logo", logo(first, "시험 기관", read)))
                    .get("logoVersion")
                    .asString();

            // When
            int unread = admin.putJson(BASE + "/logo", logo(second, "새 로고"))
                    .getStatus();
            int stale = admin.putJson(BASE + "/logo", logo(second, "새 로고", read))
                    .getStatus();
            int staleRemoval = admin.deleteJson(BASE + "/logo", "{\"version\":\"" + read + "\"}")
                    .getStatus();
            JsonNode kept = admin.json(admin.get(BASE));
            int saved = admin.putJson(BASE + "/logo", logo(second, "새 로고", changed))
                    .getStatus();

            // Then
            assertThat(List.of(unread, stale, staleRemoval, saved)).containsExactly(409, 409, 409, 200);
            assertThat(kept.get("logo")
                    .get("alt")
                    .asString()).isEqualTo("시험 기관");
        }

        @Test
        @DisplayName("읽은 뒤 다른 사람이 로고를 지웠으면 저장이 409다")
        void saveLogo_removedMeanwhile_conflict() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String fileId = uploadLogo(admin);
            String read = admin.json(admin.putJson(BASE + "/logo", logo(fileId, "시험 기관 로고")))
                    .get("logoVersion")
                    .asString();
            admin.deleteJson(BASE + "/logo", "{\"version\":\"" + read + "\"}");

            // When
            int status = admin.putJson(BASE + "/logo", logo(uploadLogo(admin), "새 로고", read))
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(409);
        }
    }
}
