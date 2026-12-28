package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.security.CsrfTokenIssuer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;

/**
 * 로그인 성공 뒤의 세션 처리와 로그아웃.
 *
 * <p>
 * 패스키 검증은 KASL이 직접 하고, 그 뒤는 Spring Security의 부품을 불러 처리한다: 세션 ID 교체({@link ChangeSessionIdAuthenticationStrategy}), 인증
 * 정보 저장({@link SecurityContextRepository}), CSRF 토큰 교체(세션의 토큰을 새로 만들고 같은 응답에 쿠키로 싣는다). Spring Security의 내장 패스키 설정은 로그인
 * 뒤 세션 ID를 바꾸지 않아 쓰지 않는다.
 */
public class AdminLoginSessions {

    private final SessionAuthenticationStrategy sessionStrategy = new ChangeSessionIdAuthenticationStrategy();

    private final SecurityContextLogoutHandler logoutHandler = new SecurityContextLogoutHandler();

    private final SecurityContextRepository contextRepository;

    private final CsrfTokenIssuer csrfTokenIssuer;

    private final Clock clock;

    /**
     * @param contextRepository
     *            인증 정보 저장소(세션)
     * @param csrfTokenIssuer
     *            CSRF 토큰 발급
     * @param clock
     *            현재 시각의 출처
     */
    public AdminLoginSessions(SecurityContextRepository contextRepository, CsrfTokenIssuer csrfTokenIssuer,
            Clock clock) {
        this.contextRepository = contextRepository;
        this.csrfTokenIssuer = csrfTokenIssuer;
        this.clock = clock;
    }

    /**
     * 검증을 통과한 계정으로 로그인한 세션을 만든다. 세션 ID와 CSRF 토큰이 새 값으로 바뀌고 로그인 시각이 지금이 된다. 이미 로그인한 세션에서 불러도 같다: 앞 세션은 끝나고 새 세션이 최대 유지
     * 시간을 처음부터 다시 센다.
     */
    public AdminAuthentication establish(PasskeyCeremonies.Verified verified, HttpServletRequest request,
            HttpServletResponse response) {
        AdminAuthentication authentication = new AdminAuthentication(verified.user()
                .requiredId(),
                verified.user()
                        .getUsername());
        HttpSession previous = request.getSession(false);
        if (previous != null && AdminSessionState.loginAt(previous) != null) {
            // 이미 로그인한 세션에서 다시 로그인했다(최대 유지 시간이 되기 전에 이어 가기, 다른 계정으로 바꾸기). 앞 세션의 값(재인증 시각, 진행 중이던 절차)을 이어받지 않게 통째로 버리고 새
            // 세션에서 시작한다.
            previous.invalidate();
            request.getSession(true);
        }
        // 로그인 전에 쓰던 세션 ID를 버린다(세션 고정 공격 방지).
        sessionStrategy.onAuthentication(authentication, request, response);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
        HttpSession session = request.getSession();
        AdminSessionState.establish(session, verified.credential()
                .requiredId(), clock.instant());
        csrfTokenIssuer.rotate(request, response);
        return authentication;
    }

    /**
     * 지금 세션을 끝낸다: 세션을 무효로 하고, 인증 정보를 지우고, CSRF 쿠키를 지운다.
     */
    public void end(HttpServletRequest request, HttpServletResponse response) {
        logoutHandler.logout(request, response, SecurityContextHolder.getContext()
                .getAuthentication());
        csrfTokenIssuer.clear(request, response);
    }
}
