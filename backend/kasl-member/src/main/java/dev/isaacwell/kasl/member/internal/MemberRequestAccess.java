package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.security.MemberApiAccess;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

/**
 * {@code /api/member/**}의 접근 규칙: 회원 로그인이 필요하다.
 *
 * <p>
 * 바뀐 이용약관에 동의하지 않은 회원은 로그인은 했으므로 401이 아니라 {@link MemberTermsInterceptor}가 403으로 답한다.
 */
public final class MemberRequestAccess implements MemberApiAccess {

    private final MemberSessions sessions;

    private final MemberKeepLogins keepLogins;

    /**
     * @param sessions
     *            회원 세션
     * @param keepLogins
     *            로그인 유지
     */
    public MemberRequestAccess(MemberSessions sessions, MemberKeepLogins keepLogins) {
        this.sessions = sessions;
        this.keepLogins = keepLogins;
    }

    @Override
    public AuthorizationManager<RequestAuthorizationContext> authorizationManager() {
        return (authentication, context) -> {
            HttpServletRequest request = context.getRequest();
            return new AuthorizationDecision(MemberSessions.current(request) != null
                    || MemberSessions.unagreed(request) != null);
        };
    }

    /**
     * 회원 세션이 살아 있거나, 세션은 끝났어도 로그인 유지 쿠키가 있으면 참이다. 유지 쿠키는 값을 확인하지 않는다: 확인하면 토큰을 써야 하고, 쓸 수 없는 쿠키면 새 토큰으로 다시 보낸 요청이
     * {@link MemberSessionFilter}에서 401을 받는다.
     */
    @Override
    public boolean signedIn(HttpServletRequest request) {
        return sessions.resolve(request)
                .isPresent() || (keepLogins.enabled() && keepLogins.present(request));
    }
}
