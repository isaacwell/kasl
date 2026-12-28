package dev.isaacwell.kasl.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.i18n.KaslLocales;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.context.properties.bind.Binder;

/**
 * 프론트 빌드 설정 파일(build-settings.ts)의 내용을 yaml에서 만드는지 확인한다.
 */
class BuildSettingsExportTest {

    @TempDir
    private Path dir;

    private Path createYaml(String content) throws IOException {
        return Files.writeString(dir.resolve("application.yaml"), content);
    }

    @Nested
    @DisplayName("render 테스트")
    class RenderTest {

        @Test
        @DisplayName("설정 파일이 없으면 기본값(한국어 하나, 다크 모드 없음, 기본 슬롯 다섯)으로 만든다")
        void render_missingFile_usesDefaults() {
            // Given
            Path missing = dir.resolve("none.yaml");

            // When
            String content = BuildSettingsExport.render(missing);

            // Then
            assertThat(content).isEqualTo(
                    """
                            // application.yaml의 kasl.i18n, kasl.theme.dark, kasl.image-slots에서 만든 파일이다. 손으로 고치지 않는다.
                            import type { SiteConfig } from '@isaacwell/kasl/site';

                            export const siteConfig: SiteConfig = {
                              i18n: { defaultLocale: 'ko', locales: ['ko'] },
                              theme: { dark: 'off' },
                              imageSlots: {
                                hero: { displayWidth: 1280, variants: [960, 1440, 1920, 2560], aspect: null },
                                content: { displayWidth: 760, variants: [480, 960, 1440], aspect: null },
                                gallery: { displayWidth: 1024, variants: [480, 960, 1440, 1920], aspect: null },
                                portrait: { displayWidth: 320, variants: [480], aspect: '3:4' },
                                logo: { displayWidth: 400, variants: [480], aspect: null },
                              },
                            };
                            """);
        }

        @Test
        @DisplayName("물건이나 유료 서비스를 파는 사이트에만 sells를 적는다. [none]이면 설정이 없는 것과 같은 파일이다")
        void render_sales_writesSellsOnlyWhenSelling() throws IOException {
            // Given
            String form = """
                    kasl:
                      legal:
                        sales:
                          kinds: [%s]
                    """;

            // When
            String selling = BuildSettingsExport.render(createYaml(form.formatted("goods")));
            String none = BuildSettingsExport.render(createYaml(form.formatted("none")));

            // Then
            assertThat(selling).contains("kasl.image-slots, kasl.legal.sales.kinds에서", "\n  sells: true,\n");
            assertThat(none).isEqualTo(BuildSettingsExport.render(dir.resolve("none.yaml")));
        }

        @Test
        @DisplayName("선택 모듈의 절은 이미지 슬롯 뒤에 여러 줄로 들어가고 첫 줄의 설명에 그 설정의 이름이 붙는다")
        void render_section_isAppended() {
            // Given
            BuildSettingsSection section = new BuildSettingsSection() {

                @Override
                public String name() {
                    return "boards";
                }

                @Override
                public String settingName() {
                    return "kasl.board.boards";
                }

                @Override
                public Object value(Binder binder, KaslLocales locales) {
                    return List.of(Map.of("slug", "it's"), Map.of("name", Map.of("zh-Hans", "公告")));
                }
            };

            // When
            String content = BuildSettingsExport.render(dir.resolve("none.yaml"), List.of(section));

            // Then
            assertThat(content).startsWith("// application.yaml의 kasl.i18n, kasl.theme.dark, kasl.image-slots, "
                    + "kasl.board.boards에서 만든 파일이다.")
                    .endsWith("""
                              },
                              boards: [
                                {
                                  slug: "it's",
                                },
                                {
                                  name: {
                                    'zh-Hans': '公告',
                                  },
                                },
                              ],
                            };
                            """);
        }

        @Test
        @DisplayName("언어 목록과 공개 다크 모드를 yaml의 값으로 적는다")
        void render_localesAndTheme_areWritten() throws IOException {
            // Given
            Path yaml = createYaml("""
                    kasl:
                      i18n:
                        default-locale: ko
                        locales: [ko, en, zh-hans]
                      theme:
                        dark: system-with-toggle
                    """);

            // When
            String content = BuildSettingsExport.render(yaml);

            // Then
            assertThat(content).contains("  i18n: { defaultLocale: 'ko', locales: ['ko', 'en', 'zh-Hans'] },\n",
                    "  theme: { dark: 'system-with-toggle' },\n");
        }

        @Test
        @DisplayName("끈 슬롯은 빠지고 새 슬롯은 이름에 따옴표를 붙여 들어간다")
        void render_imageSlots_followSettings() throws IOException {
            // Given
            Path yaml = createYaml("""
                    kasl:
                      image-slots:
                        gallery:
                          enabled: false
                        staff-photo:
                          display-width: 240
                          aspect: "1:1"
                    """);

            // When
            String content = BuildSettingsExport.render(yaml);

            // Then
            assertThat(content).contains("    'staff-photo': { displayWidth: 240, variants: [480], aspect: '1:1' },\n")
                    .doesNotContain("gallery");
        }

        @Test
        @DisplayName("프로필이 붙은 문서의 값은 읽지 않는다")
        void render_profileDocument_isIgnored() throws IOException {
            // Given
            Path yaml = createYaml("""
                    kasl:
                      theme:
                        dark: system
                    ---
                    spring:
                      config:
                        activate:
                          on-profile: local
                    kasl:
                      theme:
                        dark: "off"
                    """);

            // When
            String content = BuildSettingsExport.render(yaml);

            // Then
            assertThat(content).contains("  theme: { dark: 'system' },\n");
        }

        @Test
        @DisplayName("기본 언어가 언어 목록에 없으면 만들지 않는다")
        void render_defaultLocaleNotListed_isRejected() throws IOException {
            // Given
            Path yaml = createYaml("""
                    kasl:
                      i18n:
                        default-locale: ko
                        locales: [en]
                    """);

            // When, Then
            assertThatThrownBy(() -> BuildSettingsExport.render(yaml)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("adminPath 테스트")
    class AdminPathTest {

        @Test
        @DisplayName("관리자 주소는 따로 읽고, 프론트용 설정 파일의 내용에는 넣지 않는다")
        void adminPath_setInYaml_isReadButNotRendered() throws IOException {
            // Given
            Path yaml = createYaml("""
                    kasl:
                      admin:
                        path: /mgr-sample
                    """);

            // When
            String adminPath = BuildSettingsExport.adminPath(yaml);

            // Then
            assertThat(adminPath).isEqualTo("/mgr-sample");
            assertThat(BuildSettingsExport.render(yaml)).doesNotContain("mgr-sample");
        }

        @Test
        @DisplayName("설정 파일에 관리자 주소가 없으면 빈 글이다")
        void adminPath_notSet_isEmpty() throws IOException {
            // Given
            Path yaml = createYaml("""
                    kasl:
                      theme:
                        dark: system
                    """);

            // When
            String adminPath = BuildSettingsExport.adminPath(yaml);

            // Then
            assertThat(adminPath).isEmpty();
        }
    }
}
