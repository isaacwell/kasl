package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.security.internal.ContentSecurityPolicy.Settings;
import dev.isaacwell.kasl.security.internal.ContentSecurityPolicy.Sources;
import dev.isaacwell.kasl.security.internal.ContentSecurityPolicy;
import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ContentSecurityPolicyTest {

    private static final String HASH = "sha256-47DEQpj8HBSa+/TImW+5JCeuQeRkm5NMpJWZG3hSuFU=";

    private static Settings createSettings(Sources additions) {
        return new Settings(false, false, additions, null, List.of("https://www.youtube-nocookie.com"), false);
    }

    private static Sources createScriptSources(String... sources) {
        return new Sources(List.of(sources), List.of(), List.of(), List.of(), List.of(), List.of());
    }

    @Nested
    @DisplayName("build 테스트")
    class BuildTest {

        @Test
        @DisplayName("아무것도 더하지 않으면 코어의 기본 정책 그대로다")
        void build_defaults_returnsDefaultPolicy() {
            // Given
            Settings settings = Settings.defaults();

            // When
            String policy = ContentSecurityPolicy.build(settings, null);

            // Then
            assertThat(policy).isEqualTo("default-src 'self'; script-src 'self'; style-src 'self'; "
                    + "style-src-attr 'unsafe-inline'; img-src 'self'; font-src 'self'; connect-src 'self'; "
                    + "frame-src https://www.youtube-nocookie.com; frame-ancestors 'none'; base-uri 'none'; "
                    + "object-src 'none'; form-action 'self'");
        }

        @Test
        @DisplayName("인라인 스크립트 해시는 script-src에 따옴표로 감싸 들어간다")
        void build_withHash_addsHashToScriptSrc() {
            // Given
            Settings settings = Settings.defaults();

            // When
            String policy = ContentSecurityPolicy.build(settings, HASH);

            // Then
            assertThat(policy).contains("script-src 'self' '" + HASH + "';");
        }

        @Test
        @DisplayName("사이트가 더한 출처는 그 지시어의 기본값 뒤에 붙는다")
        void build_additions_appendsOrigins() {
            // Given
            Settings settings = createSettings(new Sources(List.of("https://dapi.kakao.com"), List.of(),
                    List.of("https://t1.daumcdn.net"), List.of(), List.of("https://dapi.kakao.com"), List.of()));

            // When
            String policy = ContentSecurityPolicy.build(settings, null);

            // Then
            assertThat(policy).contains("script-src 'self' https://dapi.kakao.com;")
                    .contains("img-src 'self' https://t1.daumcdn.net;")
                    .contains("connect-src 'self' https://dapi.kakao.com;");
        }

        @Test
        @DisplayName("media 도메인은 img-src에 자동으로 들어간다")
        void build_mediaOrigin_addsToImgSrc() {
            // Given
            Settings settings = new Settings(false, false, Sources.none(), "https://media.example.org",
                    List.of("https://www.youtube-nocookie.com"), false);

            // When
            String policy = ContentSecurityPolicy.build(settings, null);

            // Then
            assertThat(policy).contains("img-src 'self' https://media.example.org;");
        }

        @Test
        @DisplayName("방문 분석을 켜면 그 스크립트 출처와 전송 출처가 자동으로 들어간다")
        void build_cloudflareWebAnalytics_addsOrigins() {
            // Given
            Settings settings = new Settings(false, false, Sources.none(), null, List.of(), true);

            // When
            String policy = ContentSecurityPolicy.build(settings, null);

            // Then
            assertThat(policy).contains("script-src 'self' https://static.cloudflareinsights.com;")
                    .contains("connect-src 'self' https://cloudflareinsights.com;");
        }

        @Test
        @DisplayName("동영상 삽입 출처가 하나도 없으면 프레임을 모두 막는다")
        void build_noEmbedOrigins_blocksFrames() {
            // Given
            Settings settings = new Settings(false, false, Sources.none(), null, List.of(), false);

            // When
            String policy = ContentSecurityPolicy.build(settings, null);

            // Then
            assertThat(policy).contains("frame-src 'none';");
        }

        @Test
        @DisplayName("개발용 정책은 인라인 스크립트와 웹소켓을 허용하고 해시는 넣지 않는다")
        void build_development_usesRelaxedPolicy() {
            // Given
            Settings settings = new Settings(true, true, Sources.none(), null, List.of(), false);

            // When
            String policy = ContentSecurityPolicy.build(settings, HASH);

            // Then
            assertThat(policy).contains("script-src 'self' 'unsafe-inline';")
                    .contains("ws://localhost:*")
                    .doesNotContain(HASH);
        }

        @Test
        @DisplayName("운영 정책에는 스크립트의 unsafe-inline과 unsafe-eval이 없다")
        void build_strict_hasNoUnsafeScript() {
            // Given
            Settings settings = Settings.defaults();

            // When
            String policy = ContentSecurityPolicy.build(settings, HASH);

            // Then
            assertThat(policy.substring(policy.indexOf("script-src"), policy.indexOf("; style-src")))
                    .doesNotContain("unsafe");
        }

        @ParameterizedTest
        @ValueSource(strings = {"sha256-abc", "'unsafe-inline'",
                "sha256-47DEQpj8HBSa+/TImW+5JCeuQeRkm5NMpJWZG3hSuFU='; x"})
        @DisplayName("모양이 틀린 해시는 헤더에 넣지 않고 거부한다(헤더에 다른 지시어가 끼어들지 못하게)")
        void build_malformedHash_throws(String hash) {
            // Given
            Settings settings = Settings.defaults();

            // When & Then
            assertThatThrownBy(() -> ContentSecurityPolicy.build(settings, hash))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("validate 테스트")
    class ValidateTest {

        @ParameterizedTest
        @ValueSource(strings = {"'unsafe-inline'", "'unsafe-eval'", "*", "https:", "data:", "https://*", "'self'",
                "https://example.com/path", "example.com", "https://a.example.com; script-src *"})
        @DisplayName("키워드, 와일드카드, 스킴만 적은 값, 경로가 붙은 값은 받지 않는다")
        void validate_rejectedValue_throws(String source) {
            // Given
            Settings settings = createSettings(createScriptSources(source));

            // When & Then
            assertThatThrownBy(() -> ContentSecurityPolicy.validate(settings))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("kasl.security.csp.script-src");
        }

        @Test
        @DisplayName("운영 설정에서는 http:// 출처를 받지 않는다")
        void validate_httpOriginInProduction_throws() {
            // Given
            Settings settings = createSettings(createScriptSources("http://cdn.example.com"));

            // When & Then
            assertThatThrownBy(() -> ContentSecurityPolicy.validate(settings))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("https 출처(포트 포함)는 받는다")
        void validate_httpsOrigins_passes() {
            // Given
            Settings settings = createSettings(
                    createScriptSources("https://dapi.kakao.com", "https://cdn.example.com:8443"));

            // When
            ContentSecurityPolicy.validate(settings);

            // Then
            assertThat(ContentSecurityPolicy.build(settings, null)).contains("https://cdn.example.com:8443");
        }

        @Test
        @DisplayName("img-src·connect-src에는 라벨이 둘 이상 남는 하위 도메인 와일드카드를 받는다")
        void validate_wildcardInImgAndConnect_passes() {
            // Given
            Settings settings = createSettings(new Sources(List.of(), List.of(), List.of("https://*.example.com"),
                    List.of(), List.of("wss://*.example.com"), List.of()));

            // When
            ContentSecurityPolicy.validate(settings);

            // Then
            assertThat(ContentSecurityPolicy.build(settings, null)).contains("img-src 'self' https://*.example.com;")
                    .contains("connect-src 'self' wss://*.example.com;");
        }

        @ParameterizedTest
        @ValueSource(strings = {"https://*.com", "https://*.kr", "https://*.", "https://*..example.com",
                "https://*.example.com.", "https://a..example.com", "https://example.com.", "https://-a.example.com"})
        @DisplayName("최상위 도메인 와일드카드, 빈 라벨, 끝 점은 받지 않는다")
        void validate_broadWildcardOrEmptyLabel_throws(String source) {
            // Given
            Settings settings = createSettings(new Sources(List.of(), List.of(), List.of(source), List.of(),
                    List.of(), List.of()));

            // When & Then
            assertThatThrownBy(() -> ContentSecurityPolicy.validate(settings))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("kasl.security.csp.img-src");
        }

        @Test
        @DisplayName("script-src에는 와일드카드를 받지 않는다")
        void validate_wildcardInScriptSrc_throws() {
            // Given
            Settings settings = createSettings(createScriptSources("https://*.example.com"));

            // When & Then
            assertThatThrownBy(() -> ContentSecurityPolicy.validate(settings))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("kasl.security.csp.script-src");
        }

        @Test
        @DisplayName("frame-src와 동영상 삽입 출처에는 와일드카드를 받지 않는다")
        void validate_wildcardInFrameSrc_throws() {
            // Given
            Settings settings = new Settings(false, false, Sources.none(), null, List.of("https://*.example.com"),
                    false);

            // When & Then
            assertThatThrownBy(() -> ContentSecurityPolicy.validate(settings))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("kasl.html.embed-origins");
        }
    }

    @Nested
    @DisplayName("originOf 테스트")
    class OriginOfTest {

        @Test
        @DisplayName("주소에서 경로를 떼고 출처만 남긴다")
        void originOf_urlWithPath_returnsOrigin() {
            // Given
            URI uri = URI.create("https://media.example.org/files/");

            // When
            String origin = ContentSecurityPolicy.originOf(uri);

            // Then
            assertThat(origin).isEqualTo("https://media.example.org");
        }
    }
}
