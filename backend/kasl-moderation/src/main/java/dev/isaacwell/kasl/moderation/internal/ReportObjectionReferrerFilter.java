package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.security.RequestPaths;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 의견 제출 화면을 {@code Referrer-Policy: no-referrer}로 제공한다: 화면에서 나가는 요청에 이 화면의 주소를 알리지 않는다. 보안 헤더를 쓰는 곳은 먼저 정한 값을 그대로 둔다.
 */
public class ReportObjectionReferrerFilter extends OncePerRequestFilter {

    private final String path;

    /**
     * @param path
     *            화면의 경로(언어 접두어 없이)
     */
    public ReportObjectionReferrerFilter(String path) {
        this.path = path;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // 언어 접두어(/en)가 붙은 주소까지 포함한다. 같은 글자로 끝나는 다른 주소에 붙어도 해가 없다
        if (RequestPaths.of(request)
                .endsWith(path)) {
            response.setHeader("Referrer-Policy", "no-referrer");
        }
        chain.doFilter(request, response);
    }
}
