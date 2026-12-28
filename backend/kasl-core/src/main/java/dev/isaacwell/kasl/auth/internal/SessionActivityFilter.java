package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.core.internal.ProblemResponseWriter;
import dev.isaacwell.kasl.security.PublicEndpointRegistry;
import dev.isaacwell.kasl.security.RequestPaths;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 관리자 세션의 자동 접속 차단: 기본값은 비활동 15분, 최대 8시간 (안전성 확보조치 기준 제6조 ④).
 *
 * <p>
 * 비활동은 세션 저장소의 마지막 접근 시각이 아니라 세션에 따로 둔 <b>마지막 활동 시각</b>으로 판정한다. 활동 신호({@value #KEEPALIVE_PATH})와 상태를 바꾸는
 * 요청(POST·PUT·PATCH·DELETE)만 이 시각을 갱신하고 조회 요청은 갱신하지 않는다. 화면이 스스로 다시 조회하는 것만으로 세션이 이어지면 자동 접속 차단이 무력해지기 때문이다. 최대 유지 시간은
 * 로그인한 시각으로 따로 판정한다.
 *
 * <p>
 * 넘었으면 세션을 끝내고, 로그인이 필요한 관리자 API에는 401로 답한다(화면이 로그인으로 간다). 로그인 없이 부르는 주소({@link PublicEndpointRegistry}. 다시 로그인하기 등)는
 * 끝난 세션을 버리고 로그인하지 않은 요청으로 이어서 처리한다: 여기서 401로 답하면 세션이 끝난 화면에서 누른 첫 로그인이 늘 실패한다. 계정이 중지됐거나 사용 기간이 지난 세션도 여기서 끝낸다. 판정을 먼저
 * 하고 갱신하므로, 만료된 세션은 변경 요청으로 되살릴 수 없다.
 */
public final class SessionActivityFilter extends OncePerRequestFilter {

    /** 프론트가 사용자 활동이 있었을 때 보내는 신호의 주소. */
    public static final String KEEPALIVE_PATH = "/api/admin/auth/keepalive";

    private static final Set<String> CHANGING_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final CurrentAdmins currentAdmins;

    private final PublicEndpointRegistry publicEndpoints;

    private final ProblemResponseWriter problems;

    private final Clock clock;

    private final AuthSettings settings;

    /**
     * @param currentAdmins
     *            로그인한 관리자를 푸는 곳
     * @param publicEndpoints
     *            로그인 없이 부르는 주소의 목록
     * @param problems
     *            오류 응답을 쓰는 곳
     * @param clock
     *            현재 시각의 출처
     * @param settings
     *            인증 설정
     */
    public SessionActivityFilter(CurrentAdmins currentAdmins, PublicEndpointRegistry publicEndpoints,
            ProblemResponseWriter problems, Clock clock, AuthSettings settings) {
        this.currentAdmins = currentAdmins;
        this.publicEndpoints = publicEndpoints;
        this.problems = problems;
        this.clock = clock;
        this.settings = settings;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext()
                .getAuthentication();
        if (!(authentication instanceof AdminAuthentication)) {
            chain.doFilter(request, response);
            return;
        }
        HttpSession session = request.getSession(false);
        Instant now = clock.instant();
        if (session == null || isOver(session, now) || currentAdmins.resolve(authentication, request)
                .isEmpty()) {
            if (session != null) {
                session.invalidate();
            }
            SecurityContextHolder.clearContext();
            if (RequestPaths.isUnder(request, RequestPaths.ADMIN_API) && publicEndpoints.find(request)
                    .isEmpty()) {
                problems.write(request, response, HttpStatus.UNAUTHORIZED);
                return;
            }
            // 공개 화면과 공개 API, 로그인 주소는 로그인하지 않은 방문자로 이어서 처리한다.
            chain.doFilter(request, response);
            return;
        }
        if (CHANGING_METHODS.contains(request.getMethod())) {
            AdminSessionState.touch(session, now);
        }
        chain.doFilter(request, response);
    }

    private boolean isOver(HttpSession session, Instant now) {
        Instant loginAt = AdminSessionState.loginAt(session);
        Instant lastActivityAt = AdminSessionState.lastActivityAt(session);
        if (loginAt == null || lastActivityAt == null) {
            return true;
        }
        return !now.isBefore(loginAt.plus(settings.sessionMaxLifetime()))
                || !now.isBefore(lastActivityAt.plus(settings.sessionIdleTimeout()));
    }
}
