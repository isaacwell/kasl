package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.files.MediaUrls;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.security.RequestPaths;
import dev.isaacwell.kasl.status.internal.HealthController;
import dev.isaacwell.kasl.web.internal.AdminPathConflicts;
import dev.isaacwell.kasl.web.internal.FrontendBundle;
import dev.isaacwell.kasl.web.internal.FrontendManifest;
import dev.isaacwell.kasl.web.internal.FrontendRoute;
import dev.isaacwell.kasl.web.internal.RouteTable;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.ResourceLoader;

/**
 * 관리자 주소가 이미 사용하는 주소(코어의 주소, 언어 접두어, 공개 라우트, 정적 파일의 폴더)와 겹치면 시작을 막는지.
 */
class AdminPathConflictsTest {

    private static final String MANIFEST = "classpath:fixtures/first-html/kasl-manifest.json";

    private static KaslLocales createLocales() {
        return new KaslLocales("ko", List.of("ko", "en", "zh-Hans"));
    }

    private static RouteTable createTable() {
        return new RouteTable(List.of(new FrontendRoute("/", "ko", false, null, null, null, false),
                new FrontendRoute("/notices/:id", "ko", false, null, null, null, false),
                new FrontendRoute("/about", "ko", false, null, null, null, false),
                new FrontendRoute("/:slug", "ko", false, null, null, null, false),
                new FrontendRoute("/en/notices/:id", "en", false, null, null, null, false)), createLocales());
    }

    private static FrontendBundle createBuiltBundle() {
        ResourceLoader loader = new DefaultResourceLoader();
        try (InputStream input = loader.getResource(MANIFEST)
                .getInputStream()) {
            FrontendManifest manifest = FrontendManifest
                    .parse(new String(input.readAllBytes(), StandardCharsets.UTF_8));
            return FrontendBundle.load(manifest, MANIFEST, loader);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Nested
    @DisplayName("require 테스트")
    class RequireTest {

        @ParameterizedTest
        @ValueSource(strings = {"/api", "/assets", "/health", "/uploads", "/error", "/API", "/Health"})
        @DisplayName("코어가 사용하는 주소와 같은 관리자 주소는 대소문자가 달라도 거부한다")
        void require_coreReservedPath_throws(String adminPath) {
            // Given
            RouteTable routes = createTable();

            // When & Then
            assertThatThrownBy(() -> AdminPathConflicts.require(adminPath, routes, createLocales(),
                    FrontendBundle.development())).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.admin.path(" + adminPath + ")")
                    .hasMessageContaining("코어가 사용하는 주소");
        }

        @ParameterizedTest
        @ValueSource(strings = {"/notices", "/about", "/About"})
        @DisplayName("공개 라우트의 첫 구간과 같은 관리자 주소는 거부한다")
        void require_publicRouteFirstSegment_throws(String adminPath) {
            // Given
            RouteTable routes = createTable();

            // When & Then
            assertThatThrownBy(() -> AdminPathConflicts.require(adminPath, routes, createLocales(),
                    FrontendBundle.development())).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("공개 라우트");
        }

        @Test
        @DisplayName("켠 언어의 접두어와 같은 관리자 주소는 그 언어의 라우트가 없어도 거부한다")
        void require_localePrefix_throws() {
            // Given
            RouteTable routes = createTable();

            // When & Then
            assertThatThrownBy(() -> AdminPathConflicts.require("/zh-hans", routes, createLocales(),
                    FrontendBundle.development())).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("언어 접두어");
        }

        @Test
        @DisplayName("프론트 빌드 산출물에 같은 이름의 폴더가 있는 관리자 주소는 거부한다")
        void require_staticDirectory_throws() {
            // Given
            FrontendBundle bundle = createBuiltBundle();
            RouteTable routes = new RouteTable(List.of(), createLocales());

            // When & Then
            assertThatThrownBy(() -> AdminPathConflicts.require("/brand", routes, createLocales(), bundle))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("산출물의 폴더");
        }

        @ParameterizedTest
        @ValueSource(strings = {"/mgr-5a7e4235c7fb68124311c385", "/kasl-admin", "/notices2", "/apis"})
        @DisplayName("겹치지 않는 관리자 주소는 받는다(자리 값으로 시작하는 라우트는 비교하지 않는다)")
        void require_distinctPath_passes(String adminPath) {
            // Given
            RouteTable routes = createTable();

            // When & Then
            assertThatCode(() -> AdminPathConflicts.require(adminPath, routes, createLocales(), createBuiltBundle()))
                    .doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("RESERVED 테스트")
    class ReservedTest {

        @Test
        @DisplayName("글자로 적은 예약 목록이 코어가 실제로 쓰는 주소의 상수와 같다(test new-site가 이 목록을 새 사이트 생성기의 예약 목록과 비교한다)")
        void reserved_matchesCoreConstants_equal() {
            // Given
            String uploads = MediaUrls.LOCAL_PREFIX.substring(0, MediaUrls.LOCAL_PREFIX.length() - 1);

            // When
            List<String> reserved = AdminPathConflicts.RESERVED;

            // Then
            assertThat(reserved).containsExactly(RequestPaths.API, "/assets", HealthController.PATH, uploads, "/error");
        }
    }
}
