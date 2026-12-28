package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import dev.isaacwell.kasl.security.internal.SecurityHeaderWriter;
import dev.isaacwell.kasl.security.internal.SessionCsrfTokenRepository;
import dev.isaacwell.kasl.test.KaslApiRules;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import jakarta.servlet.http.Cookie;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

@KaslIntegrationTest(classes = TestApplication.class)
class ApiSecurityRulesTest {

    private static final String SESSION_COOKIE = "KASL-SESSION";

    private static final String CSRF_COOKIE = SessionCsrfTokenRepository.PLAIN_COOKIE_NAME;

    private static final String CSRF_HEADER = SessionCsrfTokenRepository.HEADER_NAME;

    private static final String DEFAULT_POLICY = "default-src 'self'; script-src 'self'; style-src 'self'; "
            + "style-src-attr 'unsafe-inline'; img-src 'self'; font-src 'self'; connect-src 'self'; "
            + "frame-src https://www.youtube-nocookie.com; frame-ancestors 'none'; base-uri 'none'; "
            + "object-src 'none'; form-action 'self'";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    /** CSRF 토큰을 받은 방문자: 세션 쿠키와 토큰 쿠키. */
    private TokenSession createTokenSession() throws Exception {
        MockHttpServletResponse response = mockMvc.perform(get("/api/public/csrf-token"))
                .andReturn()
                .getResponse();
        Cookie session = response.getCookie(SESSION_COOKIE);
        Cookie csrf = response.getCookie(CSRF_COOKIE);
        if (session == null || csrf == null) {
            throw new IllegalStateException("토큰 응답에 세션 쿠키나 CSRF 쿠키가 없습니다: " + response.getHeaders("Set-Cookie"));
        }
        return new TokenSession(session, csrf);
    }

    private record TokenSession(Cookie session, Cookie csrf) {

        String token() {
            return csrf.getValue();
        }
    }

    @Nested
    @DisplayName("경로 규칙 테스트")
    class PathRuleTest {

        @Test
        @DisplayName("세 영역 밖의 /api 주소는 404다(기본 차단)")
        void request_unknownApiArea_returnsNotFound() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/api/foo"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("세 영역 밖의 /api 주소에 보낸 쓰기 요청도 CSRF 오류(403)가 아니라 404다")
        void request_postToUnknownApiArea_returnsNotFound() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(post("/api/internal/reset"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("/api/public의 GET은 로그인 없이 통과한다")
        void request_getPublicApi_passes() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/api/public/test/ping"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("/api/public에 보낸 GET이 아닌 요청은 405이고 허용 메소드를 알려 준다")
        void request_postToPublicApi_returnsMethodNotAllowed() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(post("/api/public/test/ping"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(response.getHeader("Allow"))))
                    .containsExactly("405", "GET, HEAD");
        }

        @Test
        @DisplayName("/api/admin을 로그인 없이 부르면 401이고 problem+json으로 답한다")
        void request_adminApiWithoutLogin_returnsUnauthorizedProblem() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/api/admin/test/me"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(response.getContentType())))
                    .containsExactly("401", "application/problem+json;charset=UTF-8");
        }

        @Test
        @DisplayName("/api/admin의 쓰기 API를 로그인도 토큰도 없이 부르면 CSRF 오류(403)가 아니라 401이다(세션이 끝난 화면이 로그인으로 가게)")
        void request_adminWriteWithoutLoginAndToken_returnsUnauthorized() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(post("/api/admin/test/items"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("없는 관리자 API 주소도 로그인 없이는 404가 아니라 401이다(어떤 주소가 있는지 드러내지 않는다)")
        void request_unknownAdminApiWithoutLogin_returnsUnauthorized() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/api/admin/no-such-thing"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("회원 모듈을 켜지 않은 사이트에서 /api/member는 404다")
        void request_memberApiWithoutMemberModule_returnsNotFound() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/api/member/me"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("API가 아닌 주소는 경로 규칙에 걸리지 않는다(상태 확인 주소가 로그인 없이 열린다)")
        void request_nonApiPath_passes() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/health"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("테스트용 앱의 모든 API 핸들러가 경로 규칙과 권한 선언 규칙을 지킨다")
        void handlers_testApplication_followRules() {
            // Given & When
            List<String> violations = KaslApiRules.findViolations(applicationContext);

            // Then
            assertThat(violations).isEmpty();
        }
    }

    @Nested
    @DisplayName("CSRF 테스트")
    class CsrfTest {

        @Test
        @DisplayName("예외 목록에 등록한 API는 로그인 없이, 세션의 토큰을 헤더로 보내면 통과한다")
        void request_registeredEndpointWithSessionToken_passes() throws Exception {
            // Given
            TokenSession tokenSession = createTokenSession();

            // When
            MockHttpServletResponse response = mockMvc
                    .perform(post("/api/admin/test/login").cookie(tokenSession.session(), tokenSession.csrf())
                            .header(CSRF_HEADER, tokenSession.token()))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("토큰 헤더 없이 보낸 쓰기 요청은 403 csrf로 거부한다")
        void request_withoutTokenHeader_isRejected() throws Exception {
            // Given
            TokenSession tokenSession = createTokenSession();

            // When
            MockHttpServletResponse response = mockMvc
                    .perform(post("/api/admin/test/login").cookie(tokenSession.session(), tokenSession.csrf()))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus() + " " + response.getContentAsString()).startsWith("403 ")
                    .contains("\"code\":\"csrf\"");
        }

        @Test
        @DisplayName("헤더의 토큰이 세션에 저장한 값과 다르면 거부한다")
        void request_tokenDifferentFromSession_isRejected() throws Exception {
            // Given
            TokenSession tokenSession = createTokenSession();

            // When
            MockHttpServletResponse response = mockMvc
                    .perform(post("/api/admin/test/login").cookie(tokenSession.session(), tokenSession.csrf())
                            .header(CSRF_HEADER, "another-token"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("쿠키와 헤더의 값이 서로 같아도 세션의 토큰과 다르면 거부한다(이중 제출만으로 통과하지 못한다)")
        void request_cookieMatchesHeaderButNotSession_isRejected() throws Exception {
            // Given: 하위 도메인이 심은 것처럼 공격자가 정한 값을 쿠키와 헤더에 똑같이 넣는다
            TokenSession tokenSession = createTokenSession();
            Cookie planted = new Cookie(CSRF_COOKIE, "attacker-chosen-value");

            // When
            MockHttpServletResponse response = mockMvc
                    .perform(post("/api/admin/test/login").cookie(tokenSession.session(), planted)
                            .header(CSRF_HEADER, "attacker-chosen-value"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("세션 없이 쿠키와 헤더만 맞춘 요청은 거부한다")
        void request_matchingCookieAndHeaderWithoutSession_isRejected() throws Exception {
            // Given
            Cookie planted = new Cookie(CSRF_COOKIE, "attacker-chosen-value");

            // When
            MockHttpServletResponse response = mockMvc
                    .perform(post("/api/admin/test/login").cookie(planted)
                            .header(CSRF_HEADER, "attacker-chosen-value"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("토큰이 없는 요청의 헤더가 비어 있으면 거부하고, 거부 응답은 세션도 토큰도 내려 주지 않는다")
        void request_blankHeaderWithoutSession_isRejectedWithoutCookies() throws Exception {
            // When
            MockHttpServletResponse response = mockMvc
                    .perform(post("/api/admin/test/login").header(CSRF_HEADER, ""))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
            assertThat(response.getHeaders("Set-Cookie")).isEmpty();
        }

        @Test
        @DisplayName("토큰을 폼 값(_csrf)으로 보내는 것은 받지 않는다(헤더만 받는다)")
        void request_tokenAsParameter_isRejected() throws Exception {
            // Given
            TokenSession tokenSession = createTokenSession();

            // When
            MockHttpServletResponse response = mockMvc
                    .perform(post("/api/admin/test/login").cookie(tokenSession.session(), tokenSession.csrf())
                            .param("_csrf", tokenSession.token()))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("다른 방문자의 세션에서 받은 토큰은 통하지 않는다")
        void request_tokenFromAnotherSession_isRejected() throws Exception {
            // Given
            TokenSession mine = createTokenSession();
            TokenSession other = createTokenSession();

            // When
            MockHttpServletResponse response = mockMvc
                    .perform(post("/api/admin/test/login").cookie(mine.session(), mine.csrf())
                            .header(CSRF_HEADER, other.token()))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("조회 요청은 토큰을 만들지 않는다(공개 화면을 보기만 하는 방문자에게 세션과 쿠키가 생기지 않는다)")
        void request_publicGet_doesNotSetCookies() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/api/public/test/ping"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getHeaders("Set-Cookie")).isEmpty();
        }

        @Test
        @DisplayName("토큰을 다시 받으면 같은 세션의 같은 토큰을 쿠키로 다시 내려 준다")
        void issue_existingSession_returnsSameToken() throws Exception {
            // Given
            TokenSession tokenSession = createTokenSession();

            // When
            MockHttpServletResponse response = mockMvc
                    .perform(get("/api/public/csrf-token").cookie(tokenSession.session()))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getCookie(CSRF_COOKIE)).extracting(Cookie::getValue)
                    .isEqualTo(tokenSession.token());
        }
    }

    @Nested
    @DisplayName("쿠키 테스트")
    class CookieTest {

        @Test
        @DisplayName("세션 쿠키는 HttpOnly, SameSite=Lax이고 만료 시각이 없다(브라우저를 닫으면 사라진다)")
        void sessionCookie_issued_isHttpOnlyLaxSessionCookie() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/api/public/csrf-token"))
                    .andReturn()
                    .getResponse();

            // Then
            String header = response.getHeaders("Set-Cookie")
                    .stream()
                    .filter(value -> value.startsWith(SESSION_COOKIE + "="))
                    .findFirst()
                    .orElseThrow();
            assertThat(header).contains("HttpOnly")
                    .contains("SameSite=Lax")
                    .contains("Path=/")
                    .doesNotContain("Max-Age")
                    .doesNotContain("Expires");
        }

        @Test
        @DisplayName("CSRF 토큰을 응답 헤더 X-XSRF-TOKEN으로도 준다(쿠키와 같은 값)")
        void csrfToken_issued_isAlsoInResponseHeader() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/api/public/csrf-token"))
                    .andReturn()
                    .getResponse();

            // Then
            String cookie = response.getHeaders("Set-Cookie")
                    .stream()
                    .filter(value -> value.startsWith(CSRF_COOKIE + "="))
                    .map(value -> value.substring(CSRF_COOKIE.length() + 1, value.indexOf(';')))
                    .findFirst()
                    .orElseThrow();
            assertThat(response.getHeader("X-XSRF-TOKEN")).isNotBlank()
                    .isEqualTo(cookie);
        }

        @Test
        @DisplayName("CSRF 토큰 응답은 캐시하지 못하게 한다")
        void csrfToken_issued_isNotCacheable() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/api/public/csrf-token"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getHeader("Cache-Control")).contains("no-store");
        }

        @Test
        @DisplayName("CSRF 쿠키는 화면이 읽을 수 있게 HttpOnly가 아니고 SameSite=Lax다")
        void csrfCookie_issued_isReadableLaxCookie() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/api/public/csrf-token"))
                    .andReturn()
                    .getResponse();

            // Then
            String header = response.getHeaders("Set-Cookie")
                    .stream()
                    .filter(value -> value.startsWith(CSRF_COOKIE + "="))
                    .findFirst()
                    .orElseThrow();
            assertThat(header).contains("SameSite=Lax")
                    .contains("Path=/")
                    .doesNotContain("HttpOnly")
                    .doesNotContain("Max-Age");
        }

        @Test
        @DisplayName("운영 설정의 CSRF 쿠키는 __Host- 접두어와 Secure가 붙는다")
        void writeCookie_secure_usesHostPrefixAndSecure() {
            // Given
            SessionCsrfTokenRepository repository = new SessionCsrfTokenRepository(true);
            MockHttpServletResponse response = new MockHttpServletResponse();

            // When
            repository.writeCookie(response, repository.generateToken(new MockHttpServletRequest()));

            // Then
            assertThat(response.getHeader("Set-Cookie")).startsWith("__Host-XSRF-TOKEN=")
                    .contains("Secure")
                    .contains("Path=/")
                    .doesNotContain("Domain");
        }
    }

    @Nested
    @DisplayName("보안 헤더 테스트")
    class HeaderTest {

        @Test
        @DisplayName("응답의 CSP는 코어의 기본 정책과 같다")
        void headers_anyResponse_haveDefaultContentSecurityPolicy() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/api/public/test/ping"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getHeader("Content-Security-Policy")).isEqualTo(DEFAULT_POLICY);
        }

        @Test
        @DisplayName("응답에 nosniff, 리퍼러 정책, 기능 정책, 프레임 금지 헤더가 붙는다")
        void headers_anyResponse_haveHardeningHeaders() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/health"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(List.of(String.valueOf(response.getHeader("X-Content-Type-Options")),
                    String.valueOf(response.getHeader("Referrer-Policy")),
                    String.valueOf(response.getHeader("X-Frame-Options")),
                    String.valueOf(response.getHeader("Permissions-Policy"))))
                    .containsExactly("nosniff", "strict-origin-when-cross-origin", "DENY",
                            SecurityHeaderWriter.PERMISSIONS_POLICY);
        }

        @Test
        @DisplayName("필터가 직접 답한 오류 응답(404)에도 보안 헤더가 붙는다")
        void headers_filterErrorResponse_haveContentSecurityPolicy() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(put("/api/foo"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getHeader("Content-Security-Policy")).isEqualTo(DEFAULT_POLICY);
        }

        @Test
        @DisplayName("개발 환경에서는 HSTS를 붙이지 않는다")
        void headers_development_haveNoHsts() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/health"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getHeader("Strict-Transport-Security")).isNull();
        }

        @Test
        @DisplayName("관리자 API 응답은 캐시와 색인을 막는다")
        void headers_adminApi_areNoStoreAndNoIndex() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/api/admin/test/me"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(List.of(String.valueOf(response.getHeader("Cache-Control")),
                    String.valueOf(response.getHeader("X-Robots-Tag")))).containsExactly("no-store", "noindex");
        }
    }
}
