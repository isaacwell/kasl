package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.RequestPaths;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import java.util.Set;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 회원 세션 쿠키를 읽어 요청에 로그인한 회원을 싣는다.
 *
 * <p>
 * API 요청({@code /api/**})만 본다. 정적 파일과 첫 HTML은 캐시되는 응답이라 회원을 보지 않는다. CSRF 검사 뒤, 인가 판정 앞에 둔다: 위조된 쓰기 요청이 세션을 늘리지 못한다. 상태를
 * 바꾸는 요청만 마지막 활동 시각을 갱신한다. 활동 신호({@code POST /api/member/me/keepalive})도 POST라 여기서 갱신된다.
 *
 * <p>
 * 세션이 없는데 로그인 유지 쿠키가 있으면 그 토큰을 써서 새 세션을 연다. 회원 인증 API({@code /api/member/auth/**})와 관리자 API에서는 열지 않는다: 로그인·로그아웃이 쿠키를 직접
 * 다룬다. 로그인 유지를 끈 사이트({@code kasl.member.keep-login.enabled=false})에서는 쿠키로 세션을 열지 않고 응답에서 쿠키를 지운다.
 *
 * <p>
 * 회원에게 불리하게 바뀐 이용약관에 아직 동의하지 않은 회원은 내 정보와 로그인 주소 밖에서는 로그인하지 않은 것으로 다룬다: {@link MemberSessions#ATTRIBUTE} 대신
 * {@link MemberSessions#UNAGREED_ATTRIBUTE}에 싣는다. 로그인한 회원을 읽는 곳(컨트롤러의 인자, 신고, 문의)이 여럿이라 여기 한 곳에서 가른다. 세션은 그대로 두고, 이
 * 요청으로는 활동 시각을 갱신하지 않는다.
 */
public final class MemberSessionFilter extends OncePerRequestFilter {

    private static final String API_PREFIX = "/api/";

    private static final String AUTH_PREFIX = "/api/member/auth/";

    private static final String ADMIN_PREFIX = "/api/admin/";

    private static final String ME_PATH = MemberMeController.ME_PATH;

    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    private final MemberSessions sessions;

    private final MemberKeepLogins keepLogins;

    private final MemberAccounts accounts;

    private final MemberTermsAgreements termsAgreements;

    private final ClientIpResolver clientIpResolver;

    /**
     * @param sessions
     *            회원 세션
     * @param keepLogins
     *            로그인 유지
     * @param accounts
     *            로그인 유지로 세션을 여는 곳
     * @param termsAgreements
     *            바뀐 이용약관에 다시 동의해야 하는 회원인지 보는 곳
     * @param clientIpResolver
     *            방문자 IP 판정(새 IP 로그인 알림)
     */
    public MemberSessionFilter(MemberSessions sessions, MemberKeepLogins keepLogins, MemberAccounts accounts,
            MemberTermsAgreements termsAgreements, ClientIpResolver clientIpResolver) {
        this.sessions = sessions;
        this.keepLogins = keepLogins;
        this.accounts = accounts;
        this.termsAgreements = termsAgreements;
        this.clientIpResolver = clientIpResolver;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = RequestPaths.of(request);
        return !path.startsWith(API_PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Optional<MemberPrincipal> resolved = sessions.resolve(request);
        String path = RequestPaths.of(request);
        if (!keepLogins.enabled()) {
            // 로그인 유지를 끈 사이트: 끄기 전에 받은 쿠키로 세션을 열지 않고 지운다
            if (keepLogins.present(request)) {
                keepLogins.clearCookie(response);
            }
        } else if (resolved.isEmpty() && !path.startsWith(AUTH_PREFIX) && !path.startsWith(ADMIN_PREFIX)
                && keepLogins.present(request)) {
            resolved = accounts.resumeKeepLogin(request, response, clientIpResolver.resolve(request)
                    .ip());
        }
        if (resolved.isPresent()) {
            MemberPrincipal principal = resolved.get();
            if (!openWhileUnagreed(path) && termsAgreements.agreementRequiredOf(principal.id())) {
                request.setAttribute(MemberSessions.UNAGREED_ATTRIBUTE, principal);
            } else {
                if (!READ_METHODS.contains(request.getMethod())) {
                    principal = sessions.touch(principal);
                }
                request.setAttribute(MemberSessions.ATTRIBUTE, principal);
            }
        }
        chain.doFilter(request, response);
    }

    /** 바뀐 약관에 동의하지 않아도 그대로 쓰는 주소: 내 정보(동의, 개인정보에 관한 권리의 행사, 탈퇴), 로그인·로그아웃. 관리자 API는 회원을 보지 않는다. */
    private static boolean openWhileUnagreed(String path) {
        return path.equals(ME_PATH) || path.startsWith(ME_PATH + "/") || path.startsWith(AUTH_PREFIX)
                || path.startsWith(ADMIN_PREFIX);
    }
}
