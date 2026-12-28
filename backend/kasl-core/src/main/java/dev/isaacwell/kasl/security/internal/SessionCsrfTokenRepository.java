package dev.isaacwell.kasl.security.internal;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.DeferredCsrfToken;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

/**
 * CSRF 토큰을 <b>세션</b>에 두고, 화면이 읽을 수 있게 같은 값을 쿠키로도 내려 준다.
 *
 * <p>
 * 검사할 때는 요청 헤더의 값을 세션의 값과 대조한다. 쿠키는 화면에 값을 알려 주는 통로일 뿐이고 검사에 쓰지 않는다. Spring Security의 쿠키
 * 저장소({@code CookieCsrfTokenRepository})는 헤더와 쿠키를 서로 비교하는 이중 제출 방식이라, 하위 도메인에서 상위 도메인으로 쿠키를 심으면 통과할 수 있어 쓰지 않는다.
 *
 * <p>
 * 쿠키는 스크립트가 읽어야 하므로 {@code HttpOnly}가 아니다. 운영에서는 {@code __Host-} 접두어와 {@code Secure}를 붙이고, 브라우저를 닫으면 사라진다.
 */
public final class SessionCsrfTokenRepository implements CsrfTokenRepository {

    /** 화면이 토큰을 다시 보내는 요청 헤더. */
    public static final String HEADER_NAME = "X-XSRF-TOKEN";

    /** 운영 환경의 쿠키 이름. */
    public static final String SECURE_COOKIE_NAME = "__Host-XSRF-TOKEN";

    /** 개발 환경(http://localhost)의 쿠키 이름. {@code __Host-} 쿠키는 {@code Secure}가 필요해 쓸 수 없다. */
    public static final String PLAIN_COOKIE_NAME = "XSRF-TOKEN";

    private final HttpSessionCsrfTokenRepository delegate = new HttpSessionCsrfTokenRepository();

    private final boolean secure;

    /**
     * @param secure
     *            {@code __Host-} 접두어와 {@code Secure}를 붙일지
     */
    public SessionCsrfTokenRepository(boolean secure) {
        this.secure = secure;
        this.delegate.setHeaderName(HEADER_NAME);
    }

    /**
     * 지금 설정에서 쓰는 쿠키 이름.
     */
    public String cookieName() {
        return secure ? SECURE_COOKIE_NAME : PLAIN_COOKIE_NAME;
    }

    @Override
    public CsrfToken generateToken(HttpServletRequest request) {
        return delegate.generateToken(request);
    }

    @Override
    public void saveToken(@Nullable CsrfToken token, HttpServletRequest request, HttpServletResponse response) {
        delegate.saveToken(token, request, response);
        writeCookie(response, token);
    }

    @Override
    public @Nullable CsrfToken loadToken(HttpServletRequest request) {
        return delegate.loadToken(request);
    }

    /**
     * CSRF 검사에 쓸 토큰. 세션에 토큰이 없으면 비교할 값만 만들고 <b>저장하지 않는다</b>. 어떤 요청의 값과도 같지 않으므로 요청은 거부된다.
     *
     * <p>
     * 기본 구현은 이때 세션을 만들어 쿠키로 내려 준다. 세션이 끝난 뒤 화면이 요청 둘을 함께 보내면(활동 신호와 저장) 거부 응답마다 다른 세션이 오고, 먼저 거부된 요청이 새로 받은 토큰의 세션을 나중
     * 거부 응답이 덮어써 다시 보낸 요청도 거부될 수 있다. 토큰은 {@link dev.isaacwell.kasl.security.CsrfTokenIssuer}만 발급한다.
     */
    @Override
    public DeferredCsrfToken loadDeferredToken(HttpServletRequest request, HttpServletResponse response) {
        return new CheckedToken(request);
    }

    /** 처음 물을 때 한 번 읽는 검사용 토큰. */
    private final class CheckedToken implements DeferredCsrfToken {

        private final HttpServletRequest request;

        private @Nullable CsrfToken token;

        private boolean generated;

        CheckedToken(HttpServletRequest request) {
            this.request = request;
        }

        @Override
        public CsrfToken get() {
            CsrfToken current = token;
            if (current == null) {
                current = loadToken(request);
                if (current == null) {
                    current = generateToken(request);
                    generated = true;
                }
                token = current;
            }
            return current;
        }

        @Override
        public boolean isGenerated() {
            get();
            return generated;
        }
    }

    /**
     * 토큰 값을 쿠키로 내려 준다. 토큰이 없으면 쿠키를 지운다.
     */
    public void writeCookie(HttpServletResponse response, @Nullable CsrfToken token) {
        ResponseCookie.ResponseCookieBuilder cookie = ResponseCookie.from(cookieName(),
                token == null ? "" : token.getToken())
                .path("/")
                .secure(secure)
                .httpOnly(false)
                .sameSite("Lax");
        if (token == null) {
            cookie.maxAge(0);
        }
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.build()
                .toString());
    }
}
