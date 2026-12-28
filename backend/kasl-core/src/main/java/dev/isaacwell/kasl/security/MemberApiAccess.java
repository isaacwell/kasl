package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.core.ModuleApi;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

/**
 * 회원 모듈이 {@code /api/member/**}의 접근 규칙을 붙이는 자리.
 *
 * <p>
 * 이 빈이 없으면(회원 모듈을 켜지 않은 사이트) {@code /api/member/**}는 통째로 404다. 빈이 있으면 그 규칙(회원 로그인 필수)으로 판정하고 CSRF는 다른 쓰기 API와 똑같이 적용된다.
 * 코어와 선택 모듈만 등록한다.
 */
@FunctionalInterface
@ModuleApi
public interface MemberApiAccess {

    /**
     * {@code /api/member/**} 요청의 접근 판정. 회원 로그인이 있는지만 판정한다: 거부하면 관리자 로그인이 있는 브라우저에도 401로 답한다. 로그인한 회원에게 막는 것은 여기가 아니라 회원
     * 모듈이 403으로 답한다.
     */
    AuthorizationManager<RequestAuthorizationContext> authorizationManager();

    /**
     * 회원 로그인이 살아 있는 요청인지. CSRF 토큰이 맞지 않아 거부한 요청에 "다시 로그인하세요"(401)와 "토큰을 새로 받아 다시 보내세요"(403) 가운데 무엇으로 답할지 정한다.
     *
     * <p>
     * CSRF 토큰은 관리자 기준으로 짧은 세션에 있고 회원 로그인은 더 오래간다. 그래서 회원이 한동안 쉬었다 저장하면 로그인은 살아 있는데 토큰만 없다. 거부된 요청에서 부르므로 세션의 활동 시각을
     * 갱신하거나 새 세션을 열지 않는다.
     */
    default boolean signedIn(HttpServletRequest request) {
        return false;
    }
}
