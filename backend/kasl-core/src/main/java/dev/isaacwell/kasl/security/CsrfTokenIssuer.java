package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.security.internal.SessionCsrfTokenRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;

/**
 * CSRF 토큰을 발급해 쿠키로 내려 준다.
 *
 * <p>
 * 토큰은 세션에 있고 필요할 때만 만든다. 모든 방문자에게 미리 만들면 공개 화면을 보기만 하는 방문자마다 세션이 생기고, 캐시되는 첫 HTML에 쿠키가 섞인다. 그래서 토큰이 필요한 화면(관리자 화면, 공개
 * 폼)이 쓰기 요청 전에 {@code GET /api/public/csrf-token}을 부르고, 그 응답이 이 클래스로 쿠키를 내려 준다.
 *
 * <p>
 * 인증 영역은 로그인에 성공해 세션과 토큰을 바꾼 뒤 이 메소드를 불러 새 토큰을 같은 응답에 실어 보낸다.
 */
@ModuleApi
public final class CsrfTokenIssuer {

    private final SessionCsrfTokenRepository repository;

    /**
     * @param repository
     *            세션 기반 토큰 저장소
     */
    public CsrfTokenIssuer(SessionCsrfTokenRepository repository) {
        this.repository = repository;
    }

    /**
     * 세션의 토큰을 쿠키로 내려 준다. 세션이나 토큰이 없으면 새로 만든다.
     *
     * @return 토큰 값. 화면은 쿠키에서 읽으므로 응답 본문에 넣을 필요는 없다
     */
    public String issue(HttpServletRequest request, HttpServletResponse response) {
        CsrfToken existing = repository.loadToken(request);
        if (existing != null) {
            repository.writeCookie(response, existing);
            return existing.getToken();
        }
        CsrfToken generated = repository.generateToken(request);
        repository.saveToken(generated, request, response);
        return generated.getToken();
    }

    /**
     * 세션의 토큰을 새 값으로 바꾸고 쿠키로 내려 준다. 로그인에 성공한 직후에 부른다: 로그인 전에 받은 토큰은 로그인한 세션에서 쓸 수 없게 된다.
     *
     * @return 새 토큰 값
     */
    public String rotate(HttpServletRequest request, HttpServletResponse response) {
        CsrfToken generated = repository.generateToken(request);
        repository.saveToken(generated, request, response);
        return generated.getToken();
    }

    /**
     * 세션의 토큰을 지우고 쿠키도 지운다. 로그아웃할 때 부른다.
     */
    public void clear(HttpServletRequest request, HttpServletResponse response) {
        repository.saveToken(null, request, response);
    }

    /**
     * 화면이 토큰을 읽을 쿠키의 이름(운영 {@code __Host-XSRF-TOKEN}, 개발 {@code XSRF-TOKEN}).
     */
    public String cookieName() {
        return repository.cookieName();
    }
}
