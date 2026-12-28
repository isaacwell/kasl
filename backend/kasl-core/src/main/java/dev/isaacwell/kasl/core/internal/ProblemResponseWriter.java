package dev.isaacwell.kasl.core.internal;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.security.RequestPaths;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.util.HtmlUtils;

/**
 * 오류 응답을 쓰는 한 곳. 컨트롤러의 예외 처리기와 보안 필터(401, 403, 404, 405, 429)가 같은 모양으로 답하게 한다.
 *
 * <p>
 * API 주소({@code /api/**})에는 RFC 9457 {@code application/problem+json}으로 답한다. 프론트와 맞춘
 * 약속이다({@code docs/recipes/README.md} "기능 코드의 공통 규칙").
 *
 * <pre>
 * {"type":"about:blank","title":"Bad Request","status":400,"detail":"입력한 내용을 확인해 주세요.",
 *  "instance":"/api/admin/notices","code":"validation","errors":[{"field":"title","message":"…"}]}
 * </pre>
 *
 * <ul>
 * <li>{@code detail}과 {@code errors[].message}는 요청의 언어로 푼 사용자용 글이다.
 * <li>{@code code}는 오류의 종류를 나타내는 고정된 이름이다. 화면은 문구가 아니라 상태 코드와 이 값으로 가른다.
 * <li>내부 오류(5xx)에는 내용 대신 {@code traceId}만 넣는다. 같은 값이 로그에 있다.
 * </ul>
 *
 * <p>
 * 화면 주소에는 짧은 HTML로 답한다(사이트 디자인의 404 화면은 첫 HTML을 만드는 웹 영역이 맡는다).
 */
public class ProblemResponseWriter {

    private static final String API_PREFIX = "/api/";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final MessageSource messageSource;

    private final KaslLocales locales;

    /**
     * @param messageSource
     *            문구 사전
     * @param locales
     *            요청의 언어를 정하는 규칙
     */
    public ProblemResponseWriter(MessageSource messageSource, KaslLocales locales) {
        this.messageSource = messageSource;
        this.locales = locales;
    }

    /**
     * 로그와 응답을 잇는 추적 id를 새로 만든다.
     */
    public static String newTraceId() {
        byte[] bytes = new byte[8];
        RANDOM.nextBytes(bytes);
        return HexFormat.of()
                .formatHex(bytes);
    }

    /**
     * 요청이 API 주소인지. 오류 화면으로 넘겨진 요청은 원래 주소로 본다.
     */
    public static boolean isApiRequest(HttpServletRequest request) {
        return RequestPaths.decode(originalPath(request), null)
                .startsWith(API_PREFIX);
    }

    /**
     * 상태 코드에 맞는 기본 문구로 답한다.
     */
    public void write(HttpServletRequest request, HttpServletResponse response, HttpStatusCode status)
            throws IOException {
        ProblemKind kind = ProblemKind.of(status);
        write(request, response, Problem.of(status, kind.code(), kind.messageKey()));
    }

    /**
     * 오류 응답을 쓴다. 응답이 이미 나갔으면 아무것도 하지 않는다.
     */
    public void write(HttpServletRequest request, HttpServletResponse response, Problem problem) throws IOException {
        if (response.isCommitted()) {
            return;
        }
        Locale locale = locales.resolve(request);
        String detail = message(problem.messageKey(), problem.arguments(), locale);
        response.setStatus(problem.status()
                .value());
        // 오류 응답이 캐시에 남아 정상으로 돌아온 뒤에도 보이지 않게 한다.
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        if (isApiRequest(request)) {
            writeJson(request, response, problem, detail, locale);
        } else {
            writeHtml(response, detail, locale);
        }
    }

    /**
     * 메시지 키를 그 언어의 글로 푼다. 사전에 없는 키는 키 그대로 돌려준다(빠진 문구가 눈에 띄게).
     */
    public String message(String key, List<Object> arguments, Locale locale) {
        String message = messageSource.getMessage(key, arguments.toArray(), key, locale);
        return message == null ? key : message;
    }

    private void writeJson(HttpServletRequest request, HttpServletResponse response, Problem problem, String detail,
            Locale locale) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "about:blank");
        body.put("title", title(problem.status()));
        body.put("status", problem.status()
                .value());
        body.put("detail", detail);
        body.put("instance", originalPath(request));
        body.put("code", problem.code());
        if (problem.traceId() != null) {
            body.put("traceId", problem.traceId());
        }
        if (!problem.errors()
                .isEmpty()) {
            body.put("errors", problem.errors()
                    .stream()
                    .map(error -> Map.of("field", error.field(), "message", error.message()))
                    .toList());
        }
        // 확장 멤버는 기본 항목을 덮어쓰지 못한다.
        problem.properties()
                .forEach(body::putIfAbsent);
        byte[] bytes = Json.write(body)
                .getBytes(StandardCharsets.UTF_8);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentLength(bytes.length);
        response.setHeader(HttpHeaders.CONTENT_LANGUAGE, locale.toLanguageTag());
        if (!"HEAD".equals(request.getMethod())) {
            response.getOutputStream()
                    .write(bytes);
        }
        response.flushBuffer();
    }

    private static void writeHtml(HttpServletResponse response, String detail, Locale locale) throws IOException {
        String text = HtmlUtils.htmlEscape(detail);
        String html = "<!doctype html><html lang=\"" + HtmlUtils.htmlEscape(locale.toLanguageTag())
                + "\"><head><meta charset=\"utf-8\"><meta name=\"robots\" content=\"noindex\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><title>" + text
                + "</title></head><body><main><h1>" + text + "</h1></main></body></html>";
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        response.setContentType(MediaType.TEXT_HTML_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentLength(bytes.length);
        response.getOutputStream()
                .write(bytes);
        response.flushBuffer();
    }

    private static String title(HttpStatusCode status) {
        HttpStatus resolved = HttpStatus.resolve(status.value());
        return resolved == null ? "HTTP " + status.value() : resolved.getReasonPhrase();
    }

    private static String originalPath(HttpServletRequest request) {
        Object forwarded = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        if (!(forwarded instanceof String uri)) {
            return RequestPaths.raw(request);
        }
        String contextPath = request.getContextPath();
        return uri.startsWith(contextPath) ? uri.substring(contextPath.length()) : uri;
    }

    /**
     * 오류 응답 하나의 내용.
     *
     * @param status
     *            상태 코드
     * @param code
     *            오류의 종류를 나타내는 고정된 이름
     * @param messageKey
     *            {@code detail}의 메시지 키
     * @param arguments
     *            메시지에 끼워 넣을 값
     * @param errors
     *            필드별 오류(이미 요청의 언어로 푼 글)
     * @param traceId
     *            추적 id. 내부 오류에만 넣는다
     * @param properties
     *            더 싣는 값(확장 멤버). 예: {@code imageCount}
     */
    public record Problem(HttpStatusCode status, String code, String messageKey, List<Object> arguments,
            List<ResolvedFieldError> errors, @Nullable String traceId, Map<String, Object> properties) {

        /**
         * 필드 오류와 추적 id가 없는 오류.
         */
        public static Problem of(HttpStatusCode status, String code, String messageKey, Object... arguments) {
            return new Problem(status, code, messageKey, List.of(arguments), List.of(), null, Map.of());
        }

        /**
         * 필드 오류를 붙인다.
         */
        public Problem withErrors(List<ResolvedFieldError> fieldErrors) {
            return new Problem(status, code, messageKey, arguments, List.copyOf(fieldErrors), traceId, properties);
        }

        /**
         * 추적 id를 붙인다.
         */
        public Problem withTraceId(String id) {
            return new Problem(status, code, messageKey, arguments, errors, id, properties);
        }

        /**
         * 확장 멤버를 붙인다. 이름순으로 낸다(응답이 실행마다 같게).
         */
        public Problem withProperties(Map<String, Object> extra) {
            return new Problem(status, code, messageKey, arguments, errors, traceId, new TreeMap<>(extra));
        }
    }

    /**
     * 응답의 {@code errors} 항목 하나.
     *
     * @param field
     *            필드 이름
     * @param message
     *            사용자에게 보일 글
     */
    public record ResolvedFieldError(String field, String message) {
    }
}
