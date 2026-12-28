package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.core.internal.ProblemKind;
import dev.isaacwell.kasl.core.internal.ProblemResponseWriter;
import dev.isaacwell.kasl.core.internal.ProblemResponseWriter.Problem;
import dev.isaacwell.kasl.security.MemberApiAccess;
import dev.isaacwell.kasl.security.PublicEndpointRegistry;
import dev.isaacwell.kasl.security.RequestPaths;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;

/**
 * 필터 체인에서 생긴 인증·인가 실패를 오류 응답으로 바꾼다.
 *
 * <ul>
 * <li>로그인하지 않은 요청: 401. 로그인 화면으로 보내지 않는다(화면이 401을 보고 스스로 간다).
 * <li>CSRF 토큰이 없거나 세션의 값과 다름: 403 {@code csrf}. 단, 로그인이 필요한 API를 <b>로그인 없이</b> 부른 것이면 401로 답한다. 세션이 끝나면 토큰도 함께 사라지는데,
 * 그때 화면이 "권한 없음"이 아니라 로그인 화면으로 가야 하기 때문이다. 회원은 이 세션보다 회원 로그인이 오래가므로, 회원 로그인이 살아 있으면 403 {@code csrf}로 답해 화면이 토큰을 새로 받아
 * 다시 보내게 한다.
 * <li>회원 API({@code /api/member/**})의 접근 거부: 401. 그 규칙은 회원 로그인이 있는지만 본다. 같은 브라우저에 관리자 로그인이 있으면 Spring Security는 로그인한
 * 사람의 거부로 보고 403으로 답하게 되는데, 그러면 회원으로 로그아웃한 사람에게 화면이 로그인 대신 오류를 안내한다.
 * <li>그 밖의 거부: 403.
 * </ul>
 */
public final class ProblemSecurityHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final ProblemResponseWriter problems;

    private final PublicEndpointRegistry registry;

    private final ObjectProvider<MemberApiAccess> memberApiAccess;

    private final AuthenticationTrustResolver trustResolver = new AuthenticationTrustResolverImpl();

    /**
     * @param problems
     *            오류 응답을 쓰는 곳
     * @param registry
     *            예외 목록
     * @param memberApiAccess
     *            회원 로그인이 살아 있는지 묻는 곳. 회원 모듈이 없으면 비어 있다
     */
    public ProblemSecurityHandlers(ProblemResponseWriter problems, PublicEndpointRegistry registry,
            ObjectProvider<MemberApiAccess> memberApiAccess) {
        this.problems = problems;
        this.registry = registry;
        this.memberApiAccess = memberApiAccess;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException authException) throws IOException {
        problems.write(request, response, HttpStatus.UNAUTHORIZED);
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
            AccessDeniedException accessDeniedException) throws IOException {
        if (accessDeniedException instanceof CsrfException) {
            if (requiresLogin(request) && !isLoggedIn() && !isMemberLoggedIn(request)) {
                problems.write(request, response, HttpStatus.UNAUTHORIZED);
                return;
            }
            problems.write(request, response,
                    Problem.of(HttpStatus.FORBIDDEN, ProblemKind.CSRF.code(), ProblemKind.CSRF.messageKey()));
            return;
        }
        problems.write(request, response, needsMemberLogin(request) ? HttpStatus.UNAUTHORIZED : HttpStatus.FORBIDDEN);
    }

    /** 회원 모듈의 접근 규칙이 거부한 요청인지. 관리자로 로그인했어도 회원 로그인은 없는 것이다. */
    private boolean needsMemberLogin(HttpServletRequest request) {
        return memberApiAccess.getIfAvailable() != null
                && RequestPaths.isUnder(RequestPaths.of(request), RequestPaths.MEMBER_API);
    }

    private boolean requiresLogin(HttpServletRequest request) {
        String path = RequestPaths.of(request);
        boolean privateApi = RequestPaths.isUnder(path, RequestPaths.ADMIN_API)
                || RequestPaths.isUnder(path, RequestPaths.MEMBER_API);
        return privateApi && registry.find(request)
                .isEmpty();
    }

    /** 회원은 Spring Security의 인증 정보가 없고 회원 세션 필터는 CSRF 검사 뒤에 있어, 살아 있는 로그인인지 회원 모듈에 묻는다. */
    private boolean isMemberLoggedIn(HttpServletRequest request) {
        if (!RequestPaths.isUnder(RequestPaths.of(request), RequestPaths.MEMBER_API)) {
            return false;
        }
        MemberApiAccess member = memberApiAccess.getIfAvailable();
        return member != null && member.signedIn(request);
    }

    private boolean isLoggedIn() {
        Authentication authentication = SecurityContextHolder.getContext()
                .getAuthentication();
        return authentication != null && authentication.isAuthenticated()
                && !trustResolver.isAnonymous(authentication);
    }
}
