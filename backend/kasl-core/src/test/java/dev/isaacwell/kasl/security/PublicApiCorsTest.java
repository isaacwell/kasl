package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;

import dev.isaacwell.kasl.security.internal.PublicApiCors;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 다른 출처의 스크립트에 공개 조회 API를 허용하는 설정. 허용한 주소의 GET만, 쿠키 없이 읽게 한다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = {
        "kasl.security.rate-limit.public-api-limit=2",
        "kasl.security.cors.allowed-origins=https://partner.example.org,https://shop.example.org:8443",
        "kasl.security.cors.paths=/api/public/test/ping,/api/public/test/lookup"})
class PublicApiCorsTest {

    private static final String PARTNER = "https://partner.example.org";

    private static final String PING = "/api/public/test/ping";

    /**
     * 코어의 공개 조회 API 전부. 새 API를 추가하면 이 테스트가 실패한다: 다른 출처의 스크립트가 읽어도 되는지 확인하고, 안 되면 {@link SameOriginOnly}를 붙인 뒤 목록에 넣는다.
     * 판매하는 사이트에만 있는 사업자 정보({@code /api/public/business-info})는 이 앱에 없다. 누구에게나 공개하는 값이라 허용해도 된다.
     */
    private static final Set<String> REVIEWED = Set.of("/api/public/accessibility-mark",
            "/api/public/child-privacy", "/api/public/forms/{key}", "/api/public/maintenance-notice",
            "/api/public/popup-zone", "/api/public/privacy-policy", "/api/public/privacy-policy/versions/{version}",
            "/api/public/privacy-policy/versions/{version}/comparison", "/api/public/privacy-requests/profile",
            "/api/public/terms", "/api/public/terms/versions/{version}",
            "/api/public/terms/versions/{version}/comparison");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectProvider<RequestMappingHandlerMapping> handlerMappings;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request, @Nullable String origin)
            throws Exception {
        if (origin != null) {
            request.header(HttpHeaders.ORIGIN, origin);
        }
        return mockMvc.perform(request)
                .andReturn()
                .getResponse();
    }

    private static @Nullable String allowedOrigin(MockHttpServletResponse response) {
        return response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
    }

    @Nested
    @DisplayName("공개 조회 응답의 CORS 헤더 테스트")
    class ResponseTest {

        @Test
        @DisplayName("허용한 출처의 GET에는 그 출처를 허용하고 쿠키는 허용하지 않는다")
        void get_allowedOrigin_allowsOriginWithoutCredentials() throws Exception {
            // When
            MockHttpServletResponse response = send(get(PING), PARTNER);

            // Then
            assertThat(allowedOrigin(response)).isEqualTo(PARTNER);
            assertThat(response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS)).isNull();
        }

        @ParameterizedTest
        @ValueSource(strings = {"https://other.example.org", "http://partner.example.org", "null",
                "https://partner.example.org.evil.example", "https://partner.example.org:444"})
        @DisplayName("허용하지 않은 출처에는 허용 헤더를 붙이지 않는다")
        void get_otherOrigin_hasNoAllowHeader(String origin) throws Exception {
            // When
            MockHttpServletResponse response = send(get(PING), origin);

            // Then
            assertThat(allowedOrigin(response)).isNull();
        }

        @Test
        @DisplayName("출처가 없는 요청의 응답에도 Vary: Origin을 붙여 저장된 사본이 섞이지 않게 한다")
        void get_withoutOrigin_variesByOrigin() throws Exception {
            // When
            MockHttpServletResponse response = send(get(PING), null);

            // Then
            assertThat(response.getHeaders(HttpHeaders.VARY)).contains(HttpHeaders.ORIGIN);
        }

        @Test
        @DisplayName("허용한 주소의 아래 주소도 허용한다")
        void get_childPath_allowsOrigin() throws Exception {
            // When
            MockHttpServletResponse response = send(get("/api/public/test/lookup/a"), PARTNER);

            // Then
            assertThat(allowedOrigin(response)).isEqualTo(PARTNER);
        }

        @ParameterizedTest
        @ValueSource(strings = {"/api/public/test/notes", "/api/public/csrf-token", "/api/public/privacy-policy",
                "/api/admin/me", "/"})
        @DisplayName("설정하지 않은 주소의 응답은 허용하지 않고 Vary도 그대로다")
        void get_undeclaredPath_isUnchanged(String path) throws Exception {
            // When
            MockHttpServletResponse response = send(get(path), PARTNER);

            // Then
            assertThat(allowedOrigin(response)).isNull();
            assertThat(response.getHeaders(HttpHeaders.VARY)).doesNotContain(HttpHeaders.ORIGIN);
        }

        @Test
        @DisplayName("한도를 넘은 429도 허용한 출처의 스크립트가 읽을 수 있다")
        void get_overLimit_allowsOriginAndRetryAfter() throws Exception {
            // Given
            send(get(PING), PARTNER);
            send(get(PING), PARTNER);

            // When
            MockHttpServletResponse response = send(get(PING), PARTNER);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(allowedOrigin(response)),
                    String.valueOf(response.getHeader(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS))))
                    .containsExactly("429", PARTNER, HttpHeaders.RETRY_AFTER);
        }

        @Test
        @DisplayName("사전 요청은 허용하지 않는다: 사용자 지정 헤더와 쓰기는 브라우저가 차단한다")
        void options_preflight_isNotAllowed() throws Exception {
            // When
            MockHttpServletResponse response = send(options(PING)
                    .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                    .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "x-kasl-api-key"), PARTNER);

            // Then
            assertThat(allowedOrigin(response)).isNull();
            assertThat(response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS)).isNull();
        }
    }

    @Nested
    @DisplayName("코어의 공개 조회 API 목록 테스트")
    class ReviewedApiTest {

        @Test
        @DisplayName("다른 출처에 허용할 수 있는 코어의 GET은 확인한 목록과 같고, CSRF 토큰은 제외되어 있다")
        void coreApis_allowable_matchReviewedList() {
            // When
            Set<String> allowable = new TreeSet<>();
            handlerMappings.forEach(mapping -> {
                for (Map.Entry<RequestMappingInfo, HandlerMethod> handler : mapping.getHandlerMethods()
                        .entrySet()) {
                    boolean get = handler.getKey()
                            .getMethodsCondition()
                            .getMethods()
                            .contains(RequestMethod.GET);
                    if (get && !handler.getValue()
                            .hasMethodAnnotation(SameOriginOnly.class)) {
                        handler.getKey()
                                .getPatternValues()
                                .stream()
                                .filter(pattern -> pattern.startsWith("/api/public/")
                                        && !pattern.startsWith("/api/public/test/"))
                                .forEach(allowable::add);
                    }
                }
            });

            // Then
            assertThat(allowable).containsExactlyInAnyOrderElementsOf(REVIEWED);
        }
    }

    @Nested
    @DisplayName("설정 검사 테스트")
    class SettingsTest {

        private PublicApiCors create(String origin, String path, boolean production) {
            PublicApiCors cors = new PublicApiCors(List.of(origin), List.of(path), production, handlerMappings);
            cors.afterSingletonsInstantiated();
            return cors;
        }

        @ParameterizedTest
        @ValueSource(strings = {"*", "https://*.example.org", "https://partner.example.org/",
                "https://partner.example.org/news", "https://partner.example.org:443", "https://Partner.example.org",
                "partner.example.org", "null", "https://user@partner.example.org", "http://partner.example.org",
                "ftp://partner.example.org", ""})
        @DisplayName("출처의 형식이 아니거나 별표가 있으면 시작하지 않는다")
        void create_invalidOrigin_throwsIllegalStateException(String origin) {
            // When & Then
            assertThatThrownBy(() -> create(origin, PING, false)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(PublicApiCors.ORIGINS_PROPERTY);
        }

        @Test
        @DisplayName("localhost의 http는 개발 환경에서만 허용한다")
        void create_localHttp_isAllowedOnlyOutsideProduction() {
            // Given
            String local = "http://localhost:5173";

            // When & Then
            assertThat(create(local, PING, false).allows(local)).isTrue();
            assertThatThrownBy(() -> create(local, PING, true)).isInstanceOf(IllegalStateException.class);
        }

        @ParameterizedTest
        @ValueSource(strings = {"/api/public", "/api/public/", "/api/public/*", "/api/public/test/", "/api/admin/me",
                "/api/public/test/lookup/{code}", "/api/public/../admin", "/api/public/csrf-token",
                "/api/public/test/no-such"})
        @DisplayName("공개 API 전체, 다른 API, CSRF 토큰, 없는 주소를 적으면 시작하지 않는다")
        void create_invalidPath_throwsIllegalStateException(String path) {
            // When & Then
            assertThatThrownBy(() -> create(PARTNER, path, false)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(PublicApiCors.PATHS_PROPERTY);
        }

        @Test
        @DisplayName("출처와 주소 가운데 하나만 설정하면 시작하지 않는다")
        void create_onlyOrigins_throwsIllegalStateException() {
            // When & Then
            assertThatThrownBy(() -> new PublicApiCors(List.of(PARTNER), List.of(), false, handlerMappings))
                    .isInstanceOf(IllegalStateException.class);
        }
    }
}
