package dev.isaacwell.kasl.maintenance.internal;

import dev.isaacwell.kasl.core.internal.ProblemResponseWriter;
import dev.isaacwell.kasl.core.internal.ProblemResponseWriter.Problem;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.security.RequestPaths;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.HtmlUtils;

/**
 * 점검 중에 앱으로 넘어온 요청을 가른다 ({@code docs/environment/roles/maintenance.md}).
 *
 * <p>
 * 점검 중 Caddy는 확인 쿠키가 있는 요청과 확인 링크의 경로({@link PreviewLinks#PAGE_PATH}, {@link PreviewLinks#API_PATH})만 앱으로 넘긴다. Caddy는
 * 쿠키의 서명을 보지 않으므로 앱이 본다: 서명이 틀렸거나 기한이 지났거나 다른 회차의 쿠키면 점검 안내와 같은 응답(503, {@code X-Kasl-State: maintenance})을 낸다. Caddy는
 * 이 헤더를 보고 자기 점검 안내로 바꿔 낸다. 쿠키가 맞으면 평소대로 처리하되 응답을 {@code Cache-Control: private, no-store}로 묶는다(Cloudflare 캐시에 남지 않게).
 * 앞단이 점검 중에도 넘기는 media 도메인의 요청은 이 필터에 오기 전에 media 제공 필터가 끝낸다(필터 체인에서 보안 헤더 필터 앞, {@code MediaDomainServingTest}).
 *
 * <p>
 * 특권은 "점검 모드를 건너뜀" 하나다: 이 필터는 IP 접근 제어·경로 규칙·횟수 제한·인증을 건너뛰게 하지 않는다. 컨테이너 안의 상태 확인({@code /health})은 점검 중에도 통과한다(배포가
 * 기다린다). 점검이 끝났거나 회차가 바뀐 것을 처음 보면 지난 회차의 링크를 지운다({@link PreviewLinks#closeRoundsOtherThan}).
 */
public final class PreviewAccessFilter extends OncePerRequestFilter {

    /** 운영 환경의 쿠키 이름. */
    public static final String SECURE_COOKIE = "__Host-KASL-PREVIEW";

    /** 개발 환경(http://localhost)의 쿠키 이름. */
    public static final String PLAIN_COOKIE = "KASL-PREVIEW";

    /** 점검 안내 응답의 상태 표시. Caddy의 안내와 같은 값이다. */
    public static final String STATE_HEADER = "X-Kasl-State";

    private static final Logger log = LoggerFactory.getLogger(PreviewAccessFilter.class);

    private static final String PREVIEW_CACHE_CONTROL = "private, no-store";

    private final MaintenanceState state;

    private final PreviewLinks links;

    private final String cookieName;

    private final String healthPath;

    private final ProblemResponseWriter problems;

    private final MessageSource messageSource;

    private final KaslLocales locales;

    /** 지난 요청에서 본 회차. 처음에는 {@code null}(아직 보지 않음). */
    private final AtomicReference<@Nullable Optional<String>> observed = new AtomicReference<>();

    /**
     * @param state
     *            점검 상태
     * @param links
     *            확인 링크
     * @param cookieName
     *            확인 쿠키의 이름
     * @param healthPath
     *            상태 확인 경로
     * @param problems
     *            오류 응답
     * @param messageSource
     *            문구
     * @param locales
     *            사이트 언어
     */
    public PreviewAccessFilter(MaintenanceState state, PreviewLinks links, String cookieName, String healthPath,
            ProblemResponseWriter problems, MessageSource messageSource, KaslLocales locales) {
        this.state = state;
        this.links = links;
        this.cookieName = cookieName;
        this.healthPath = healthPath;
        this.problems = problems;
        this.messageSource = messageSource;
        this.locales = locales;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !state.configured();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Optional<String> round = state.currentRound();
        observe(round);
        String path = RequestPaths.of(request);
        if (round.isEmpty() || path.equals(healthPath)) {
            chain.doFilter(request, response);
            return;
        }
        if (path.equals(PreviewLinks.PAGE_PATH) || path.equals(PreviewLinks.API_PATH)) {
            chain.doFilter(request, new PreviewResponse(response));
            return;
        }
        String cookie = cookieValue(request);
        if (cookie != null && links.verify(cookie, round.get())) {
            chain.doFilter(request, new PreviewResponse(response));
            return;
        }
        writeMaintenance(request, response);
    }

    private void observe(Optional<String> round) {
        Optional<String> previous = observed.getAndSet(round);
        if (previous != null && Objects.equals(previous, round)) {
            return;
        }
        try {
            links.closeRoundsOtherThan(round);
        } catch (RuntimeException e) {
            // 다음에 회차가 바뀌었을 때 다시 본다. 지우지 못해도 지난 회차의 쿠키는 회차가 달라 통과하지 않는다
            observed.set(previous);
            log.warn("지난 점검 회차의 확인 링크를 지우지 못했습니다: {}", e.getClass()
                    .getSimpleName());
        }
    }

    private @Nullable String cookieValue(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        String found = null;
        for (Cookie cookie : cookies) {
            if (cookie.getName()
                    .equals(cookieName)) {
                if (found != null) {
                    // 같은 이름이 둘이면 어느 것이 앱이 준 것인지 알 수 없다
                    return null;
                }
                found = cookie.getValue();
            }
        }
        return found;
    }

    private void writeMaintenance(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setHeader(STATE_HEADER, "maintenance");
        response.setHeader(HttpHeaders.RETRY_AFTER, "600");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        if (ProblemResponseWriter.isApiRequest(request)) {
            problems.write(request, response,
                    Problem.of(HttpStatus.SERVICE_UNAVAILABLE, "maintenance", "kasl.maintenance.notice.body"));
            return;
        }
        String title = HtmlUtils.htmlEscape(messageSource.getMessage("kasl.maintenance.notice.title", null,
                locales.defaultLocale()));
        String body = HtmlUtils.htmlEscape(messageSource.getMessage("kasl.maintenance.notice.body", null,
                locales.defaultLocale()));
        byte[] html = ("<!doctype html><html lang=\"" + locales.defaultLocale()
                .toLanguageTag() + "\"><head><meta charset=\"utf-8\"><meta name=\"robots\" content=\"noindex\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><title>" + title
                + "</title></head><body><main><h1>" + title + "</h1><p>" + body + "</p></main></body></html>")
                .getBytes(StandardCharsets.UTF_8);
        response.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
        response.setContentType("text/html;charset=UTF-8");
        response.setContentLength(html.length);
        response.getOutputStream()
                .write(html);
    }

    /** 확인 쿠키로 받은 응답: 캐시 지시를 {@value #PREVIEW_CACHE_CONTROL}로 묶는다. */
    private static final class PreviewResponse extends HttpServletResponseWrapper {

        PreviewResponse(HttpServletResponse response) {
            super(response);
            response.setHeader(HttpHeaders.CACHE_CONTROL, PREVIEW_CACHE_CONTROL);
        }

        @Override
        public void setHeader(String name, String value) {
            super.setHeader(name, isCacheControl(name) ? PREVIEW_CACHE_CONTROL : value);
        }

        @Override
        public void addHeader(String name, String value) {
            if (isCacheControl(name)) {
                super.setHeader(name, PREVIEW_CACHE_CONTROL);
                return;
            }
            super.addHeader(name, value);
        }

        private static boolean isCacheControl(String name) {
            return HttpHeaders.CACHE_CONTROL.equalsIgnoreCase(name);
        }
    }
}
