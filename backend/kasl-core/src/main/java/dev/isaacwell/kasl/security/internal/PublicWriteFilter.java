package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.core.internal.ProblemResponseWriter;
import dev.isaacwell.kasl.publishing.internal.PublicExposure;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.PublicWrite;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.internal.PublicWriteEndpoints.Limits;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 사이트의 비회원 쓰기 API({@link PublicWrite})에 거는 본문과 하루 횟수의 한도.
 *
 * <p>
 * 짧은 구간의 횟수 제한과 CSRF 검사를 지난 뒤에 돈다. 다른 사이트가 방문자의 브라우저로 보낸 요청(CSRF 토큰이 없다)이 그 방문자의 하루치를 써 버리지 못하게 하고, 형식이 틀린 요청도 하루치에 세지
 * 않는다. 본문은 여기서 헤더로만 보고, 처리기도 멀티파트 해석도 읽기 전에 막는다. 길이를 미리 밝히지 않은 요청(청크 전송)은 한도를 알 수 없어 받지 않는다. 브라우저의 {@code fetch}는 글자
 * 본문의 길이를 늘 보낸다.
 */
public final class PublicWriteFilter extends OncePerRequestFilter {

    /** 요청 속성: 받아들인 처리기의 종류 이름. {@link PublicWriteAdvice}가 비교한다. */
    static final String ADMITTED_ATTRIBUTE = PublicWriteFilter.class.getName() + ".admitted";

    private final PublicWriteEndpoints endpoints;

    private final @Nullable RateLimiter rateLimiter;

    private final ClientIpResolver clientIpResolver;

    private final ProblemResponseWriter problems;

    /**
     * @param endpoints
     *            사이트가 연 주소
     * @param rateLimiter
     *            횟수 제한기. 개발 환경에서 횟수 제한을 껐으면 {@code null}
     * @param clientIpResolver
     *            방문자 IP 판정
     * @param problems
     *            오류 응답을 쓰는 곳
     */
    public PublicWriteFilter(PublicWriteEndpoints endpoints, @Nullable RateLimiter rateLimiter,
            ClientIpResolver clientIpResolver, ProblemResponseWriter problems) {
        this.endpoints = endpoints;
        this.rateLimiter = rateLimiter;
        this.clientIpResolver = clientIpResolver;
        this.problems = problems;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Optional<Limits> found = endpoints.find(request);
        if (found.isEmpty()) {
            chain.doFilter(request, response);
            return;
        }
        Limits limits = found.get();
        HttpStatus refused = refuseBody(request, limits);
        if (refused != null) {
            problems.write(request, response, refused);
            return;
        }
        if (rateLimiter != null) {
            RateLimitResult result = rateLimiter.hit(limits.daily(), clientIpResolver.resolve(request)
                    .rateLimitKey());
            if (!result.allowed()) {
                response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(result.retryAfterSeconds()));
                problems.write(request, response, HttpStatus.TOO_MANY_REQUESTS);
                return;
            }
        }
        request.setAttribute(ADMITTED_ATTRIBUTE, limits.kind());
        PublicExposure.enter();
        try {
            chain.doFilter(request, response);
        } finally {
            PublicExposure.exit();
        }
    }

    private static @Nullable HttpStatus refuseBody(HttpServletRequest request, Limits limits) {
        if (!isJson(request.getContentType())) {
            return HttpStatus.UNSUPPORTED_MEDIA_TYPE;
        }
        long length = request.getContentLengthLong();
        if (length < 0) {
            return HttpStatus.LENGTH_REQUIRED;
        }
        return length > limits.maxBodyBytes() ? HttpStatus.CONTENT_TOO_LARGE : null;
    }

    private static boolean isJson(@Nullable String contentType) {
        if (contentType == null) {
            return false;
        }
        try {
            return MediaType.APPLICATION_JSON.equalsTypeAndSubtype(MediaType.parseMediaType(contentType));
        } catch (InvalidMediaTypeException e) {
            return false;
        }
    }
}
