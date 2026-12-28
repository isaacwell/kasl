package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.internal.ProblemResponseWriter;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.internal.MembersOnlyExposureException;
import dev.isaacwell.kasl.publishing.internal.PublicExposure;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RequestPaths;
import dev.isaacwell.kasl.security.internal.HiddenAdminArea;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import dev.isaacwell.kasl.web.Redirects;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.web.HttpRequestHandler;

/**
 * API가 아닌 주소의 응답: 첫 HTML, 관리자 화면의 진입 HTML, 정적 파일, {@code sitemap.xml}, {@code robots.txt}, 404.
 *
 * <p>
 * 컨트롤러가 맡지 않은 모든 주소가 여기로 온다(가장 낮은 순서의 핸들러). 판정 순서:
 * <ol>
 * <li>{@code /api/**}: 여기 올 일이 없는 주소다. 404(problem+json).
 * <li>GET·HEAD가 아닌 요청: 405.
 * <li>관리자 주소({@code kasl.admin.path}) 아래: 관리자 화면의 진입 HTML(주소는 메타로 넣는다). 흔한 {@code /admin}은 라우트에 없으므로 아래에서 404가 된다.
 * <li>{@code /robots.txt}, {@code /sitemap.xml}.
 * <li>RSS 피드(목록 주소 + {@code /rss.xml}, {@link RssFeeds}): {@code application/rss+xml}, {@code no-cache}와 ETag. 없는 목록의
 * 피드는 404다.
 * <li>끝에 빗금이 붙은 주소: 빗금을 뗀 주소로 301.
 * <li>프론트 번들의 정적 파일(HTML 템플릿 제외).
 * <li>라우트 목록에 있는 주소: 고정 페이지는 프리렌더 HTML에 메타를, 데이터 페이지는 {@link PublicPageProvider}의 데이터로 HTML 템플릿을 채운다.
 * <li>그 밖의 주소와 "없음"을 돌려준 데이터 페이지: 옛 주소 리다이렉트 규칙이 있으면 새 주소로 301(쿼리는 버린다, {@code no-cache}), 없으면 404 상태 코드의 첫 HTML. 규칙은
 * 여기서만 찾으므로 살아 있는 페이지가 언제나 먼저다.
 * </ol>
 *
 * <p>
 * 첫 HTML은 {@code Cache-Control: no-cache}와 ETag로 낸다: 브라우저와 Cloudflare가 매번 서버에 물어 바뀌지 않았으면 304를 받는다. 글을 숨기면 다음 요청부터 404라
 * HTML의 캐시 퍼지가 필요 없다. 이 응답은 세션을 만들지 않고 쿠키를 내리지 않는다(누가 요청하든 같은 내용이다).
 */
public final class PublicPageHandler implements HttpRequestHandler {

    private static final String HTML = "text/html;charset=UTF-8";

    private static final String ASSETS_PREFIX = "/assets/";

    /** 화면 번들의 오픈소스 고지(Vite 플러그인이 고정 이름으로 둔다). */
    private static final String LICENSES_PATH = "/assets/licenses.txt";

    /** 제공하지 않는 언어로 왔다가 옮겨 간 주소에 붙이는 쿼리의 이름. 프론트의 {@code UNAVAILABLE_LOCALE_PARAM}과 같다. */
    static final String UNAVAILABLE_LOCALE_PARAM = "unavailable";

    private final FrontendBundle bundle;

    private final RouteTable routes;

    private final Map<String, PublicPageProvider> providers;

    private final FirstHtml firstHtml;

    private final Sitemap sitemap;

    private final RssFeeds feeds;

    private final KaslLocales locales;

    private final AiCrawlerSync aiCrawlers;

    private final Redirects redirects;

    private final ProblemResponseWriter problems;

    private final String baseUrl;

    private final @Nullable String adminPath;

    private final boolean indexing;

    private final @Nullable AdminThemes adminThemes;

    private final @Nullable PublicPageLimits limits;

    /**
     * @param bundle
     *            프론트 빌드 산출물
     * @param routes
     *            라우트 표
     * @param providers
     *            패턴(언어 접두어 제외) → 제공자
     * @param firstHtml
     *            첫 HTML 템플릿
     * @param sitemap
     *            sitemap
     * @param feeds
     *            RSS 피드
     * @param locales
     *            켠 언어
     * @param aiCrawlers
     *            AI 크롤러 설정(robots.txt)
     * @param redirects
     *            옛 주소 리다이렉트
     * @param problems
     *            오류 응답을 쓰는 곳
     * @param baseUrl
     *            사이트 주소(끝의 빗금 없이)
     * @param adminPath
     *            관리자 화면의 주소
     * @param indexing
     *            검색엔진 색인을 받는지
     * @param adminThemes
     *            관리자 화면의 로고와 대표 색(테마 스타일을 낸다). 없으면 테마 스타일 주소도 진입 HTML이다
     * @param limits
     *            첫 HTML과 RSS의 횟수 제한. 없으면 세지 않는다(횟수 제한을 끈 개발 환경)
     */
    public PublicPageHandler(FrontendBundle bundle, RouteTable routes, Map<String, PublicPageProvider> providers,
            FirstHtml firstHtml, Sitemap sitemap, RssFeeds feeds, KaslLocales locales, AiCrawlerSync aiCrawlers,
            Redirects redirects, ProblemResponseWriter problems, String baseUrl, @Nullable String adminPath,
            boolean indexing, @Nullable AdminThemes adminThemes, @Nullable PublicPageLimits limits) {
        this.bundle = bundle;
        this.routes = routes;
        this.providers = Map.copyOf(providers);
        this.firstHtml = firstHtml;
        this.sitemap = sitemap;
        this.feeds = feeds;
        this.locales = locales;
        this.aiCrawlers = aiCrawlers;
        this.redirects = redirects;
        this.problems = problems;
        this.baseUrl = baseUrl;
        this.adminPath = adminPath;
        this.indexing = indexing;
        this.adminThemes = adminThemes;
        this.limits = limits;
    }

    @Override
    public void handleRequest(HttpServletRequest request, HttpServletResponse response) throws IOException {
        // 영역(API, 관리자 화면)은 MVC·Security와 같은 값으로 가른다. 라우트와 정적 파일은 풀기 전의 경로를 글자 그대로 비교하고 자리 값만 스스로 푼다.
        String area = RequestPaths.of(request);
        String path = RequestPaths.raw(request);
        if (path.isEmpty()) {
            path = "/";
        }
        if (RequestPaths.isUnder(area, RequestPaths.API)) {
            problems.write(request, response, HttpStatus.NOT_FOUND);
            return;
        }
        String method = request.getMethod();
        if (!"GET".equals(method) && !"HEAD".equals(method)) {
            response.setHeader(HttpHeaders.ALLOW, "GET, HEAD");
            problems.write(request, response, HttpStatus.METHOD_NOT_ALLOWED);
            return;
        }
        // IP 접근 제어에 막힌 요청에는 관리자 주소가 없는 것처럼 답한다(아래로 내려가 없는 주소와 같은 404가 된다).
        if (adminPath != null && RequestPaths.isUnder(area, adminPath) && !HiddenAdminArea.isHidden(request)) {
            AdminThemes themes = adminThemes;
            if (themes != null && path.equals(adminPath + "/" + AdminThemes.STYLESHEET)) {
                // 관리자 화면의 대표 색. 관리자 주소 아래라 캐시 헤더(no-store)는 보안 헤더가 붙인다
                writeText(request, response, HttpStatus.OK, "text/css;charset=UTF-8", themes.stylesheet(), null);
                return;
            }
            String html = firstHtml.admin();
            if (html == null) {
                writeNotFound(request, response, path);
            } else {
                // 캐시 헤더(no-store)와 X-Robots-Tag는 보안 헤더가 관리자 주소에 붙인다.
                writeText(request, response, HttpStatus.OK, HTML, html, null);
            }
            return;
        }
        // 여기서부터는 누구에게나 나가는 응답이다(첫 HTML, 레이아웃 데이터, sitemap, RSS): 회원만 보는 콘텐츠 종류를 읽지 못한다
        PublicExposure.enter();
        try {
            publicArea(request, response, path);
        } finally {
            PublicExposure.exit();
        }
    }

    private void publicArea(HttpServletRequest request, HttpServletResponse response, String path)
            throws IOException {
        if (path.equals("/robots.txt")) {
            writeText(request, response, HttpStatus.OK, "text/plain;charset=UTF-8",
                    Robots.text(indexing, aiCrawlers.policy(), baseUrl), "no-cache");
            return;
        }
        if (path.equals("/sitemap.xml")) {
            writeText(request, response, HttpStatus.OK, "application/xml;charset=UTF-8", sitemap.xml(), "no-cache");
            return;
        }
        Optional<RssFeeds.Resolved> feed = feeds.resolve(path);
        if (feed.isPresent()) {
            feed(request, response, path, feed.get());
            return;
        }
        if (path.length() > 1 && path.endsWith("/")) {
            redirectWithoutTrailingSlash(request, response, path);
            return;
        }
        Optional<Resource> file = bundle.staticFile(path);
        if (file.isPresent()) {
            writeFile(request, response, path, file.get());
            return;
        }
        Optional<RouteTable.Match> match = routes.match(path);
        if (match.isEmpty()) {
            Optional<RouteTable.Unavailable> unavailable = routes.unavailable(path);
            if (unavailable.isPresent()) {
                redirectToProvidedLocale(request, response, unavailable.get());
                return;
            }
            notFound(request, response, path);
            return;
        }
        page(request, response, path, match.get());
    }

    private void feed(HttpServletRequest request, HttpServletResponse response, String path,
            RssFeeds.Resolved feed) throws IOException {
        Optional<RateLimitResult> exceeded = limits == null ? Optional.empty() : limits.exceededByFeed(request);
        if (exceeded.isPresent()) {
            // 피드를 읽는 프로그램은 상태 코드와 Retry-After만 본다
            writeTooManyRequests(request, response, exceeded.get(), null);
            return;
        }
        String xml;
        try {
            xml = feeds.xml(feed, firstHtml.siteName(feed.request()
                    .locale()));
        } catch (NotFoundException e) {
            // 없는 묶음(예: 없는 게시판)의 피드다.
            notFound(request, response, path);
            return;
        } catch (RuntimeException e) {
            // 회원만 보는 콘텐츠의 피드는 없는 피드와 같다
            if (MembersOnlyExposureException.find(e)
                    .isEmpty()) {
                throw e;
            }
            notFound(request, response, path);
            return;
        }
        if (!indexing) {
            response.setHeader("X-Robots-Tag", "noindex");
        }
        writeText(request, response, HttpStatus.OK, RssFeeds.CONTENT_TYPE, xml, "no-cache");
    }

    private void page(HttpServletRequest request, HttpServletResponse response, String path, RouteTable.Match match)
            throws IOException {
        PublicPageProvider provider = providers.get(match.basePattern());
        PublicPageRequest pageRequest = new PublicPageRequest(match.basePattern(), match.params(), match.locale(),
                match.locale()
                        .equals(locales.defaultLocale()),
                query(request));
        PublicPage page = null;
        if (provider != null) {
            // 데이터를 읽는 페이지만 센다: 미리 만든 페이지와 없는 주소는 본문을 조회하지 않는다
            Optional<RateLimitResult> exceeded = limits == null ? Optional.empty() : limits.exceededByPage(request);
            if (exceeded.isPresent()) {
                writeTooManyRequests(request, response, exceeded.get(), match.locale());
                return;
            }
            try {
                page = provider.page(pageRequest)
                        .orElse(null);
            } catch (NotFoundException e) {
                // 공개 API와 같은 서비스 메소드가 "없음"을 예외로 알린 경우다.
                page = null;
            } catch (RuntimeException e) {
                // 회원만 보는 콘텐츠를 읽으려다 막힌 것을 JPA가 감싸 던졌으면 없는 주소와 같다
                if (MembersOnlyExposureException.find(e)
                        .isEmpty()) {
                    throw e;
                }
                page = null;
            }
        }
        boolean prerender = match.route()
                .prerender();
        if (page == null && !prerender) {
            notFound(request, response, path);
            return;
        }
        if (!indexing) {
            response.setHeader("X-Robots-Tag", "noindex");
        }
        writeText(request, response, HttpStatus.OK, HTML, firstHtml.page(match, pageRequest, page), "no-cache");
    }

    /**
     * 그 언어로는 제공하지 않는 페이지(라우트의 {@code locales}): 제공하는 언어의 같은 주소로 302. 쿼리 {@value #UNAVAILABLE_LOCALE_PARAM}에 요청한 언어를 실어
     * 화면이 "이 페이지는 한국어로만 제공됩니다"를 그 언어로 보이게 한다. 요청의 쿼리는 버린다(쪽 번호·검색어는 언어마다 뜻이 다르다). 라우트의 언어는 빌드마다 바뀔 수 있어 영구 이동(301)으로 두지
     * 않고, 브라우저가 매번 다시 묻게 한다.
     */
    private static void redirectToProvidedLocale(HttpServletRequest request, HttpServletResponse response,
            RouteTable.Unavailable unavailable) {
        response.setStatus(HttpStatus.FOUND.value());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache");
        response.setHeader("X-Robots-Tag", "noindex");
        response.setHeader(HttpHeaders.LOCATION, request.getContextPath() + unavailable.target() + "?"
                + UNAVAILABLE_LOCALE_PARAM + "=" + unavailable.requested()
                        .toLanguageTag());
    }

    /**
     * 없는 주소: 옛 주소 리다이렉트 규칙이 있으면 새 주소로 301, 없으면 404.
     */
    private void notFound(HttpServletRequest request, HttpServletResponse response, String path) throws IOException {
        Optional<String> target = redirects.locate(path);
        if (target.isEmpty()) {
            writeNotFound(request, response, path);
            return;
        }
        // 쿼리는 버린다(옛 주소의 쿼리가 새 주소에서 같은 뜻이라는 보장이 없다). 규칙을 지우거나 고치면 바로 반영되게 브라우저가 매번 다시 묻게 한다.
        response.setStatus(HttpStatus.MOVED_PERMANENTLY.value());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache");
        response.setHeader(HttpHeaders.LOCATION, request.getContextPath() + target.get());
    }

    private void writeNotFound(HttpServletRequest request, HttpServletResponse response, String path)
            throws IOException {
        Locale locale = locales.fromPath(path);
        response.setHeader("X-Robots-Tag", "noindex");
        // 오류 응답이 캐시에 남아, 글을 공개한 뒤에도 404가 보이지 않게 한다.
        writeText(request, response, HttpStatus.NOT_FOUND, HTML, firstHtml.notFound(locale, path), "no-store");
    }

    /**
     * 횟수 제한을 넘은 요청. 화면 주소에는 스크립트 없는 짧은 HTML로 답한다: 화면을 띄우는 템플릿을 내면 화면이 같은 데이터를 API로 다시 부른다.
     *
     * @param locale
     *            안내의 언어. {@code null}이면 본문 없이 답한다
     */
    private void writeTooManyRequests(HttpServletRequest request, HttpServletResponse response, RateLimitResult result,
            @Nullable Locale locale) throws IOException {
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(result.retryAfterSeconds()));
        response.setHeader("X-Robots-Tag", "noindex");
        // CDN이 이 응답을 다른 방문자에게 돌려주지 않게 한다
        if (locale == null) {
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            return;
        }
        writeText(request, response, HttpStatus.TOO_MANY_REQUESTS, HTML,
                firstHtml.tooManyRequests(locale, result.retryAfterSeconds()), "no-store");
    }

    private static void redirectWithoutTrailingSlash(HttpServletRequest request, HttpServletResponse response,
            String path) {
        String target = path;
        while (target.length() > 1 && target.endsWith("/")) {
            target = target.substring(0, target.length() - 1);
        }
        // "//host" 형식은 다른 사이트로 가는 주소가 된다. 방화벽이 먼저 막지만 여기서도 사이트 안의 주소로만 보낸다.
        if (target.startsWith("//") || target.contains("\\")) {
            target = "/";
        }
        String query = request.getQueryString();
        response.setStatus(HttpStatus.MOVED_PERMANENTLY.value());
        response.setHeader(HttpHeaders.LOCATION,
                request.getContextPath() + target + (query == null || query.isEmpty() ? "" : "?" + query));
    }

    private static void writeFile(HttpServletRequest request, HttpServletResponse response, String path,
            Resource file) throws IOException {
        MediaType type = MediaTypeFactory.getMediaType(path)
                .orElse(MediaType.APPLICATION_OCTET_STREAM);
        if (type.isCompatibleWith(MediaType.TEXT_PLAIN)) {
            // 오픈소스 고지(/assets/licenses.txt) 등 글 파일은 UTF-8이다(한글 머리말, 원문의 저작자 이름)
            type = new MediaType(type, StandardCharsets.UTF_8);
        }
        response.setStatus(HttpStatus.OK.value());
        response.setContentType(type.toString());
        // 번들 파일의 이름에는 내용의 해시가 들어 있어 바뀌지 않는다. 그 밖의 파일(favicon 등)과 이름이 고정인 오픈소스 고지
        // (/assets/licenses.txt)는 매번 확인하게 한다.
        boolean hashed = path.startsWith(ASSETS_PREFIX) && !path.equals(LICENSES_PATH);
        response.setHeader(HttpHeaders.CACHE_CONTROL, hashed ? "public, max-age=31536000, immutable" : "no-cache");
        long length = file.contentLength();
        if (length >= 0) {
            response.setContentLengthLong(length);
        }
        if ("HEAD".equals(request.getMethod())) {
            return;
        }
        try (InputStream input = file.getInputStream()) {
            input.transferTo(response.getOutputStream());
        }
    }

    private static void writeText(HttpServletRequest request, HttpServletResponse response, HttpStatus status,
            String contentType, String text, @Nullable String cacheControl) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (cacheControl != null) {
            response.setHeader(HttpHeaders.CACHE_CONTROL, cacheControl);
        }
        if (status == HttpStatus.OK && "no-cache".equals(cacheControl)) {
            String etag = etag(bytes);
            response.setHeader(HttpHeaders.ETAG, etag);
            String ifNoneMatch = request.getHeader(HttpHeaders.IF_NONE_MATCH);
            if (ifNoneMatch != null && matches(ifNoneMatch, etag)) {
                response.setStatus(HttpStatus.NOT_MODIFIED.value());
                return;
            }
        }
        response.setStatus(status.value());
        response.setContentType(contentType);
        response.setContentLength(bytes.length);
        if (!"HEAD".equals(request.getMethod())) {
            response.getOutputStream()
                    .write(bytes);
        }
    }

    private static boolean matches(String ifNoneMatch, String etag) {
        for (String candidate : ifNoneMatch.split(",", -1)) {
            String value = candidate.strip();
            if (value.startsWith("W/")) {
                value = value.substring(2);
            }
            if (value.equals(etag) || value.equals("*")) {
                return true;
            }
        }
        return false;
    }

    private static String etag(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(bytes);
            return "\"" + Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(digest)
                    .substring(0, 22) + "\"";
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }

    private static Map<String, List<String>> query(HttpServletRequest request) {
        Map<String, List<String>> query = new LinkedHashMap<>();
        for (Map.Entry<String, String[]> parameter : request.getParameterMap()
                .entrySet()) {
            query.put(parameter.getKey(), List.of(parameter.getValue()));
        }
        return query;
    }

}
