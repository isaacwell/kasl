package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.core.internal.ProblemResponseWriter;
import dev.isaacwell.kasl.publishing.internal.PublicExposure;
import dev.isaacwell.kasl.security.PublicEndpointRegistry;
import dev.isaacwell.kasl.security.RequestPaths;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * API 경로 규칙: 기본 차단.
 *
 * <ul>
 * <li>예외 목록에 등록한 API: 통과(로그인 없이 부른다).
 * <li>{@code /api/public/**}: GET과 HEAD만 통과. 그 밖의 메소드는 405. 읽기는 공개 노출 범위({@link PublicExposure})로 열어 회원만 보는 콘텐츠 종류를 읽지
 * 못하게 한다.
 * <li>{@code /api/admin/**}: 통과(로그인 여부는 뒤의 인가 규칙이 본다).
 * <li>{@code /api/member/**}: 회원 모듈이 켜졌을 때만 통과, 아니면 404.
 * <li>{@code /api/inbound/**}: 외부 서버가 호출하는 주소로 선언한 POST만 예외 목록으로 통과한다. 그 밖은 404.
 * <li>그 밖의 {@code /api/**}: 404.
 * <li>API가 아닌 주소(화면, 정적 파일, 사이트가 {@code /api} 밖에 둔 컨트롤러): 읽기(GET, HEAD, OPTIONS)만 통과하고 나머지는 405. 경로 규칙과 횟수 제한은
 * {@code /api} 아래만 보므로, 그 밖의 쓰기를 받으면 아무 제한 없이 열린 주소가 된다. 컨트롤러뿐 아니라 라우터 함수와 서블릿으로 둔 주소도 여기서 막힌다. 예외를 여는 설정은 없다. 읽기는 인가
 * 규칙이 누구에게나 여는 주소라서 모두 공개 노출 범위다.
 * <li>API 영역으로 풀리는 경로에 인코딩할 까닭이 없는 글자(영문·숫자·{@code - . _ ~})가 퍼센트 인코딩돼 있으면: 400. 정상 클라이언트는 보내지 않는 모양이고, 풀기 전의 글자를 보는
 * 코드가 어딘가 남아 있어도 영역을 잘못 가르지 않게 하는 두 번째 방어다. 이 거부만은 원래 경로를 감사 로그(보안 분류)에 남긴다({@link EncodedPathRejections}).
 * </ul>
 *
 * <p>
 * CSRF 검사보다 앞에 둔다. 없는 주소에 보낸 쓰기 요청이 "토큰이 틀렸다"(403)가 아니라 "없다"(404)로 답하게 해서, 어떤 주소가 있는지 드러나지 않게 한다. 경로는
 * {@link RequestPaths}로 MVC·Security의 매처와 같은 값(세그먼트마다 인코딩을 푼 값)을 본다. {@code ..}, 이중 빗금, 인코딩한 빗금·마침표·{@code %}, 경로 매개변수는
 * Spring Security의 방화벽이 여기 오기 전에 400으로 거부한다.
 */
public final class ApiPathRuleFilter extends OncePerRequestFilter {

    private final PublicEndpointRegistry registry;

    private final boolean memberApiEnabled;

    private final ProblemResponseWriter problems;

    private final EncodedPathRejections encodedPathRejections;

    /**
     * @param registry
     *            예외 목록
     * @param memberApiEnabled
     *            회원 모듈이 {@code /api/member/**} 규칙을 붙였는지
     * @param problems
     *            오류 응답을 쓰는 곳
     * @param encodedPathRejections
     *            인코딩한 경로로 거부한 요청을 남기는 곳
     */
    public ApiPathRuleFilter(PublicEndpointRegistry registry, boolean memberApiEnabled,
            ProblemResponseWriter problems, EncodedPathRejections encodedPathRejections) {
        this.registry = registry;
        this.memberApiEnabled = memberApiEnabled;
        this.problems = problems;
        this.encodedPathRejections = encodedPathRejections;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = RequestPaths.of(request);
        if (!RequestPaths.isUnder(path, RequestPaths.API)) {
            if (!isRead(request) && !"OPTIONS".equals(request.getMethod())) {
                response.setHeader(HttpHeaders.ALLOW, "GET, HEAD");
                problems.write(request, response, HttpStatus.METHOD_NOT_ALLOWED);
                return;
            }
            // API가 아닌 주소는 인가 규칙이 누구에게나 연다(회원 인증은 /api/member/**에만 붙는다). 그래서 모두 공개 노출 범위다: 사이트가 /api 밖에 둔
            // 컨트롤러도 회원만 보는 글의 테이블을 읽지 못한다
            PublicExposure.enter();
            try {
                chain.doFilter(request, response);
            } finally {
                PublicExposure.exit();
            }
            return;
        }
        if (RequestPaths.hasEncodedPlainCharacter(request)) {
            problems.write(request, response, HttpStatus.BAD_REQUEST);
            encodedPathRejections.record(request);
            return;
        }
        if (RequestPaths.isUnder(path, RequestPaths.PUBLIC_API) && isRead(request)) {
            // 공개 API의 읽기는 누구에게나 나가는 응답이다: 회원만 보는 콘텐츠 종류의 테이블을 읽지 못한다
            PublicExposure.enter();
            try {
                chain.doFilter(request, response);
            } finally {
                PublicExposure.exit();
            }
            return;
        }
        if (registry.find(request)
                .isPresent()) {
            chain.doFilter(request, response);
            return;
        }
        if (RequestPaths.isUnder(path, RequestPaths.PUBLIC_API)) {
            response.setHeader(HttpHeaders.ALLOW, "GET, HEAD");
            problems.write(request, response, HttpStatus.METHOD_NOT_ALLOWED);
            return;
        }
        if (RequestPaths.isUnder(path, RequestPaths.ADMIN_API)
                || (memberApiEnabled && RequestPaths.isUnder(path, RequestPaths.MEMBER_API))) {
            chain.doFilter(request, response);
            return;
        }
        problems.write(request, response, HttpStatus.NOT_FOUND);
    }

    private static boolean isRead(HttpServletRequest request) {
        String method = request.getMethod();
        return "GET".equals(method) || "HEAD".equals(method);
    }
}
