package dev.isaacwell.kasl.security.internal;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 허용한 출처의 공개 조회 응답에 CORS 헤더를 붙인다({@link PublicApiCors}).
 *
 * <p>
 * 횟수 제한보다 먼저 붙인다: 429도 다른 출처의 스크립트가 읽어 기다릴 시간을 알 수 있어야 한다. 허용한 주소의 응답에는 출처가 없거나 다른 요청에도 {@code Vary: Origin}을 붙인다. 그러지
 * 않으면 출처 없이 저장된 사본이 허용한 출처의 요청에 나가 브라우저가 차단하거나, 한 출처의 사본이 다른 출처에 나간다.
 */
public final class PublicApiCorsFilter extends OncePerRequestFilter {

    private final PublicApiCors cors;

    /**
     * @param cors
     *            허용 설정
     */
    public PublicApiCorsFilter(PublicApiCors cors) {
        this.cors = cors;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (cors.covers(request)) {
            response.addHeader(HttpHeaders.VARY, HttpHeaders.ORIGIN);
            String origin = request.getHeader(HttpHeaders.ORIGIN);
            if (cors.allows(origin)) {
                response.setHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin);
                response.setHeader(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, HttpHeaders.RETRY_AFTER);
            }
        }
        chain.doFilter(request, response);
    }
}
