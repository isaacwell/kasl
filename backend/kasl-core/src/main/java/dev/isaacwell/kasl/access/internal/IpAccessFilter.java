package dev.isaacwell.kasl.access.internal;

import dev.isaacwell.kasl.core.internal.ProblemResponseWriter.Problem;
import dev.isaacwell.kasl.core.internal.ProblemResponseWriter;
import dev.isaacwell.kasl.security.ClientAddress;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.RequestPaths;
import dev.isaacwell.kasl.security.internal.HiddenAdminArea;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * IP 접근 제어 필터.
 *
 * <ul>
 * <li><b>사이트 전체 차단</b>에 걸린 IP: 어느 주소든 403 안내({@code code}는 {@value #BLOCKED_CODE}).
 * <li><b>관리자 영역</b>(관리자 화면 주소와 그 아래, {@code /api/admin/**})에서 막힌 IP: 404. 주소가 있다는 것도 알리지 않는다. API는 없는 API와 같은 404 응답이고,
 * 화면 주소는 요청에 표시({@link HiddenAdminArea})만 남겨 화면 처리기가 없는 주소와 똑같이 답하게 한다.
 * <li>상태 확인 주소({@code /health})는 판정하지 않는다. 내용이 없는 응답이라 막아서 얻는 것이 없고, 서버 밖 상태 확인의 주소가 차단 대역에 들면 장애 알림이 잘못 나간다.
 * </ul>
 *
 * <p>
 * 경로 규칙과 횟수 제한보다 앞에 둔다. 막힌 IP의 요청은 횟수를 세지도 않고, 어떤 API가 있는지도 알 수 없다. 방문자 IP는 {@link ClientIpResolver}로만 얻는다. 경로는
 * {@link RequestPaths}로 본다: 퍼센트 인코딩한 경로({@code /%61pi/admin/…})도 MVC·Security와 같이 관리자 영역으로 판정한다.
 */
public final class IpAccessFilter extends OncePerRequestFilter {

    /** 사이트 전체 차단 응답의 {@code code}. */
    public static final String BLOCKED_CODE = "ip-blocked";

    /** 사이트 전체 차단 응답의 메시지 키. */
    public static final String BLOCKED_MESSAGE_KEY = "kasl.access.error.blocked";

    private final IpAccess ipAccess;

    private final ClientIpResolver clientIpResolver;

    private final ProblemResponseWriter problems;

    private final @Nullable String adminPath;

    private final String healthPath;

    /**
     * @param ipAccess
     *            IP 접근 제어
     * @param clientIpResolver
     *            방문자 IP 판정
     * @param problems
     *            오류 응답을 쓰는 곳
     * @param adminPath
     *            관리자 화면 주소. 없으면 관리자 API만 관리자 영역이다
     * @param healthPath
     *            상태 확인 주소
     */
    public IpAccessFilter(IpAccess ipAccess, ClientIpResolver clientIpResolver, ProblemResponseWriter problems,
            @Nullable String adminPath, String healthPath) {
        this.ipAccess = ipAccess;
        this.clientIpResolver = clientIpResolver;
        this.problems = problems;
        this.adminPath = adminPath;
        this.healthPath = healthPath;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = RequestPaths.of(request);
        if (path.equals(healthPath)) {
            chain.doFilter(request, response);
            return;
        }
        ClientAddress client = clientIpResolver.resolve(request);
        boolean adminApi = RequestPaths.isUnder(path, RequestPaths.ADMIN_API);
        boolean adminArea = adminApi || (adminPath != null && RequestPaths.isUnder(path, adminPath));
        IpAccessDecision decision = ipAccess.check(client, adminArea);
        if (decision.allowed()) {
            chain.doFilter(request, response);
            return;
        }
        ipAccess.recordBlocked(client, adminArea, decision);
        if (decision.siteWide()) {
            problems.write(request, response, Problem.of(HttpStatus.FORBIDDEN, BLOCKED_CODE, BLOCKED_MESSAGE_KEY));
            return;
        }
        if (RequestPaths.isUnder(path, RequestPaths.API)) {
            problems.write(request, response, HttpStatus.NOT_FOUND);
            return;
        }
        HiddenAdminArea.hide(request);
        chain.doFilter(request, response);
    }
}
