package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.web.internal.FrontendManifest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class FrontendManifestTest {

    private static String createJson(String hashes) {
        return """
                {
                  "version": 1,
                  "site": { "defaultLocale": "ko", "locales": ["ko", "en"], "themeDark": false },
                  "templates": { "public": "index.html", "admin": null },
                  "inlineScriptHashes": %s,
                  "clientDir": "client",
                  "prerenderDir": "prerendered",
                  "routes": [ { "path": "/about", "render": "prerender" } ]
                }
                """.formatted(hashes);
    }

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("인라인 스크립트 해시 둘(공개용, 관리자용)을 읽는다")
        void parse_bothHashes_returnsThem() {
            // Given
            String json = createJson("{ \"public\": \"sha256-AAA=\", \"admin\": \"sha256-BBB=\" }");

            // When
            FrontendManifest manifest = FrontendManifest.parse(json);

            // Then
            assertThat(manifest)
                    .extracting(FrontendManifest::publicInlineScriptHash, FrontendManifest::adminInlineScriptHash)
                    .containsExactly("sha256-AAA=", "sha256-BBB=");
        }

        @Test
        @DisplayName("관리자 화면 번들이 없거나 인라인 스크립트가 없는 빌드는 해시가 없는 것으로 읽는다")
        void parse_nullAndEmptyHashes_returnsNull() {
            // Given
            String json = createJson("{ \"public\": \"\", \"admin\": null }");

            // When
            FrontendManifest manifest = FrontendManifest.parse(json);

            // Then
            assertThat(manifest)
                    .extracting(FrontendManifest::publicInlineScriptHash, FrontendManifest::adminInlineScriptHash)
                    .containsExactly(null, null);
        }

        @Test
        @DisplayName("빌드 때의 언어 설정을 읽는다")
        void parse_site_returnsLocales() {
            // Given
            String json = createJson("{ \"public\": \"\", \"admin\": null }");

            // When
            FrontendManifest manifest = FrontendManifest.parse(json);

            // Then
            assertThat(manifest.locales()).containsExactly("ko", "en");
        }

        @Test
        @DisplayName("모르는 형식 버전이면 읽지 않는다")
        void parse_unknownVersion_throws() {
            // Given
            String json = createJson("{ \"public\": \"\", \"admin\": null }").replace("\"version\": 1",
                    "\"version\": 2");

            // When & Then
            assertThatThrownBy(() -> FrontendManifest.parse(json)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("requireSameThemeDark 테스트")
    class RequireSameThemeDarkTest {

        private static FrontendManifest createManifestWithThemeDark(String themeDark) {
            return FrontendManifest.parse("""
                    {
                      "version": 1,
                      "site": { "defaultLocale": "ko", "locales": ["ko"], "themeDark": %s },
                      "inlineScriptHashes": { "public": "", "admin": null }
                    }
                    """.formatted(themeDark));
        }

        @Test
        @DisplayName("빌드 때의 공개 다크 모드가 실행 설정과 같으면 통과한다")
        void requireSameThemeDark_same_passes() {
            // Given
            FrontendManifest manifest = createManifestWithThemeDark("\"system-with-toggle\"");

            // When & Then
            assertThatCode(() -> manifest.requireSameThemeDark("system-with-toggle")).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("빌드 때의 공개 다크 모드가 실행 설정과 다르면 시작을 막는다")
        void requireSameThemeDark_different_throws() {
            // Given
            FrontendManifest manifest = createManifestWithThemeDark("\"system\"");

            // When & Then
            assertThatThrownBy(() -> manifest.requireSameThemeDark("off")).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.theme.dark");
        }

        @Test
        @DisplayName("빌드 산출물의 값이 글자가 아니면 확인하지 않는다")
        void requireSameThemeDark_legacyBoolean_isSkipped() {
            // Given
            FrontendManifest manifest = createManifestWithThemeDark("false");

            // When & Then
            assertThatCode(() -> manifest.requireSameThemeDark("system")).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("requireSameSection 테스트")
    class RequireSameSectionTest {

        private static final Object RUNTIME = List.of(Map.of("slug", "notice", "name", Map.of("ko", "공지사항")));

        private static FrontendManifest createManifestWithSite(String site) {
            return FrontendManifest.parse("""
                    {
                      "version": 1,
                      "site": { "defaultLocale": "ko", "locales": ["ko"], "themeDark": "off"%s },
                      "inlineScriptHashes": { "public": "", "admin": null }
                    }
                    """.formatted(site));
        }

        @Test
        @DisplayName("빌드 때의 절이 실행 설정과 같으면 통과한다")
        void requireSameSection_same_passes() {
            // Given
            FrontendManifest manifest = createManifestWithSite(
                    ", \"boards\": [{ \"slug\": \"notice\", \"name\": { \"ko\": \"공지사항\" } }]");

            // When & Then
            assertThatCode(() -> manifest.requireSameSection("boards", "kasl.board.boards", RUNTIME))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("빌드 때의 절이 실행 설정과 다르면 시작을 거부하고 설정의 이름을 알린다")
        void requireSameSection_different_throws() {
            // Given
            FrontendManifest manifest = createManifestWithSite(", \"boards\": []");

            // When & Then
            assertThatThrownBy(() -> manifest.requireSameSection("boards", "kasl.board.boards", RUNTIME))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.board.boards");
        }

        @Test
        @DisplayName("빌드 산출물에 그 절이 없으면 확인하지 않는다")
        void requireSameSection_notInManifest_passes() {
            // Given
            FrontendManifest manifest = createManifestWithSite("");

            // When & Then
            assertThatCode(() -> manifest.requireSameSection("boards", "kasl.board.boards", RUNTIME))
                    .doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("requireSameImageSlots 테스트")
    class RequireSameImageSlotsTest {

        private static FrontendManifest createManifestWithSlots(String imageSlots) {
            return FrontendManifest.parse("""
                    {
                      "version": 1,
                      "site": { "defaultLocale": "ko", "locales": ["ko"], "themeDark": "off", "imageSlots": %s },
                      "inlineScriptHashes": { "public": "", "admin": null }
                    }
                    """.formatted(imageSlots));
        }

        private static Map<String, Map<String, @Nullable Object>> createRuntimeSlots() {
            Map<String, @Nullable Object> portrait = new LinkedHashMap<>();
            portrait.put("displayWidth", 320);
            portrait.put("variants", List.of(480));
            portrait.put("aspect", "3:4");
            Map<String, @Nullable Object> content = new LinkedHashMap<>();
            content.put("displayWidth", 760);
            content.put("variants", List.of(480, 960, 1440));
            content.put("aspect", null);
            Map<String, Map<String, @Nullable Object>> slots = new LinkedHashMap<>();
            slots.put("content", content);
            slots.put("portrait", portrait);
            return slots;
        }

        @Test
        @DisplayName("빌드 때의 슬롯 요약이 실행 설정과 같으면 통과한다(순서가 달라도)")
        void requireSameImageSlots_same_passes() {
            // Given
            FrontendManifest manifest = createManifestWithSlots("""
                    { "portrait": { "displayWidth": 320, "variants": [480], "aspect": "3:4" },
                      "content": { "displayWidth": 760, "variants": [480, 960, 1440], "aspect": null } }
                    """);

            // When & Then
            assertThatCode(() -> manifest.requireSameImageSlots(createRuntimeSlots())).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("빌드 때의 표시 폭이 실행 설정과 다르면 시작을 거부한다")
        void requireSameImageSlots_differentDisplayWidth_throws() {
            // Given
            FrontendManifest manifest = createManifestWithSlots("""
                    { "portrait": { "displayWidth": 400, "variants": [480], "aspect": "3:4" },
                      "content": { "displayWidth": 760, "variants": [480, 960, 1440], "aspect": null } }
                    """);

            // When & Then
            assertThatThrownBy(() -> manifest.requireSameImageSlots(createRuntimeSlots()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.image-slots.*는 환경별 설정으로 변경할 수 없습니다");
        }

        @Test
        @DisplayName("빌드에 없는 슬롯이 실행 설정에 있으면 시작을 거부한다")
        void requireSameImageSlots_missingSlot_throws() {
            // Given
            FrontendManifest manifest = createManifestWithSlots("""
                    { "content": { "displayWidth": 760, "variants": [480, 960, 1440], "aspect": null } }
                    """);

            // When & Then
            assertThatThrownBy(() -> manifest.requireSameImageSlots(createRuntimeSlots()))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("빌드 산출물에 슬롯 요약이 없으면 확인하지 않는다")
        void requireSameImageSlots_notInManifest_passes() {
            // Given
            FrontendManifest manifest = FrontendManifest
                    .parse(createJson("{ \"public\": \"sha256-AAA=\", \"admin\": null }"));

            // When & Then
            assertThatCode(() -> manifest.requireSameImageSlots(createRuntimeSlots())).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("requireSameLocales 테스트")
    class RequireSameLocalesTest {

        @Test
        @DisplayName("빌드 때의 언어 목록이 실행 설정과 다르면 시작을 거부한다")
        void requireSameLocales_differentLocales_throws() {
            // Given
            FrontendManifest manifest = FrontendManifest.parse(createJson("{ \"public\": \"\", \"admin\": null }"));

            // When & Then
            assertThatThrownBy(() -> manifest.requireSameLocales("ko", List.of("ko"))).isInstanceOf(
                    IllegalStateException.class);
        }

        @Test
        @DisplayName("파일이 없는 개발 환경에서는 비교하지 않는다")
        void requireSameLocales_absent_passes() {
            // Given
            FrontendManifest manifest = FrontendManifest.absent();

            // When
            manifest.requireSameLocales("ko", List.of("ko", "en"));

            // Then
            assertThat(manifest.present()).isFalse();
        }
    }

    @Nested
    @DisplayName("requireSells 테스트")
    class RequireSellsTest {

        private static final String BUILT = """
                {
                  "version": 1,
                  "site": { "defaultLocale": "ko", "locales": ["ko"], "themeDark": "off"%s },
                  "inlineScriptHashes": { "public": null, "admin": null }
                }
                """;

        @Test
        @DisplayName("파는 사이트인데 프론트를 팔지 않는 사이트로 빌드했으면 시작을 막는다")
        void requireSells_builtWithoutSells_throws() {
            // Given
            FrontendManifest manifest = FrontendManifest.parse(BUILT.formatted(""));

            // When / Then
            assertThatThrownBy(() -> manifest.requireSells(true)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.legal.sales.kinds");
        }

        @Test
        @DisplayName("파는 사이트로 빌드했거나, 팔지 않는 사이트이거나, 빌드 결과가 없으면 지나간다")
        void requireSells_matching_passes() {
            // Given
            FrontendManifest selling = FrontendManifest.parse(BUILT.formatted(", \"sells\": true"));
            FrontendManifest notSelling = FrontendManifest.parse(BUILT.formatted(""));

            // When / Then
            assertThatCode(() -> {
                selling.requireSells(true);
                selling.requireSells(false);
                notSelling.requireSells(false);
                FrontendManifest.absent()
                        .requireSells(true);
            }).doesNotThrowAnyException();
        }
    }
}
