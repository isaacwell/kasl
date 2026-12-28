package dev.isaacwell.kasl.maintenance.internal;

import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.security.internal.SecurityHeaderWriter;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

/**
 * 점검 중 확인 링크의 화면과 API.
 *
 * <ul>
 * <li>{@code GET /maintenance-preview}: 작은 화면 하나. 사이트 프론트를 거치지 않고 앱이 직접 낸다(점검 중에는 프론트의 다른 파일을 Caddy가 넘기지 않는다). 스크립트가
 * 주소의 {@code #} 뒤 토큰을 읽어 주소에서 지우고(링크 토큰 화면들과 같은 방식) 본문으로 보낸다. CSP는 이 화면의 스크립트·스타일 해시만 허락한다.
 * <li>{@code POST /api/public/maintenance-preview} {@code { token }}: 쓸 수 있는 링크면 204와 확인
 * 쿠키({@code __Host-KASL-PREVIEW}: HttpOnly, Secure, SameSite=Lax, 경로 {@code /}, 기한은 링크의 기한). 쓸 수 없으면(없음, 기한 지남, 점검이 끝남,
 * 다른 회차) 404 {@code not-found}. 점검 중에는 CSRF 토큰을 받을 길이 없어(Caddy가 넘기지 않는다) CSRF 검사의 예외이고, 대신 JSON 본문(다른 사이트의 폼으로 보낼 수
 * 없다)과 다른 출처의 {@code Origin}을 거부한다. 횟수 제한은 IP별로 걸린다.
 * </ul>
 */
@RestController
public class PreviewLinkController {

    private static final String STYLE = "body{font-family:system-ui,sans-serif;line-height:1.6;margin:0;"
            + "word-break:keep-all;overflow-wrap:anywhere;"
            + "display:flex;justify-content:center}main{max-width:32rem;padding:2rem}"
            + "@media (prefers-color-scheme:dark){body{background:#161616;color:#f2f2f2}a{color:#9cf}}";

    /** 토큰을 읽어 주소에서 지우고 보낸다. 글은 화면의 숨긴 문단을 보이게 바꿀 뿐이라 스크립트가 바뀌지 않는다(해시가 고정된다). */
    private static final String SCRIPT = """
            (function () {
              var show = function (id) {
                document.getElementById('checking').hidden = true;
                var el = document.getElementById(id);
                el.hidden = false;
                el.focus();
              };
              var raw = location.hash.length > 1 ? location.hash.slice(1) : '';
              history.replaceState(history.state, '', location.pathname + location.search);
              if (!raw) { show('failed'); return; }
              var token = raw;
              try { token = decodeURIComponent(raw); } catch (e) {}
              fetch('/api/public/maintenance-preview', {
                method: 'POST',
                credentials: 'same-origin',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ token: token })
              }).then(function (r) { show(r.status === 204 ? 'done' : 'failed'); },
                function () { show('failed'); });
            })();
            """;

    private static final String POLICY = "default-src 'none'; script-src '" + hash(SCRIPT) + "'; style-src '"
            + hash(STYLE)
            + "'; connect-src 'self'; img-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'";

    private final PreviewLinks links;

    private final String cookieName;

    private final boolean secureCookie;

    private final String siteOrigin;

    private final MessageSource messageSource;

    private final KaslLocales locales;

    private final Clock clock;

    /**
     * 토큰을 보내는 본문.
     *
     * @param token
     *            링크의 {@code #} 뒤 값
     */
    public record PreviewTokenRequest(@Nullable String token) {
    }

    /**
     * @param links
     *            확인 링크
     * @param cookieName
     *            쿠키 이름
     * @param secureCookie
     *            {@code Secure}를 붙일지(운영)
     * @param siteOrigin
     *            사이트의 출처({@code https://example.org}). 다른 출처의 요청을 거부한다
     * @param messageSource
     *            문구
     * @param locales
     *            사이트 언어
     * @param clock
     *            시각의 출처
     */
    public PreviewLinkController(PreviewLinks links, String cookieName, boolean secureCookie, String siteOrigin,
            MessageSource messageSource, KaslLocales locales, Clock clock) {
        this.links = links;
        this.cookieName = cookieName;
        this.secureCookie = secureCookie;
        this.siteOrigin = siteOrigin;
        this.messageSource = messageSource;
        this.locales = locales;
        this.clock = clock;
    }

    /**
     * 확인 링크의 화면.
     */
    @GetMapping(path = PreviewLinks.PAGE_PATH, produces = MediaType.TEXT_HTML_VALUE)
    ResponseEntity<String> page(HttpServletRequest request) {
        request.setAttribute(SecurityHeaderWriter.CSP_OVERRIDE_ATTRIBUTE, POLICY);
        Locale locale = locales.defaultLocale();
        String html = "<!doctype html><html lang=\"" + locale.toLanguageTag() + "\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<meta name=\"robots\" content=\"noindex\"><meta name=\"referrer\" content=\"no-referrer\"><title>"
                + text("kasl.maintenance.preview.page.title", locale) + "</title><style>" + STYLE
                + "</style></head><body><main><h1>" + text("kasl.maintenance.preview.page.title", locale) + "</h1>"
                + "<p id=\"checking\" role=\"status\">" + text("kasl.maintenance.preview.page.checking", locale)
                + "</p><div id=\"done\" tabindex=\"-1\" hidden><p role=\"status\">"
                + text("kasl.maintenance.preview.page.done", locale) + "</p><p><a href=\"/\">"
                + text("kasl.maintenance.preview.page.home", locale) + "</a></p></div>"
                + "<p id=\"failed\" tabindex=\"-1\" role=\"alert\" hidden>"
                + text("kasl.maintenance.preview.page.failed", locale) + "</p><noscript><p>"
                + text("kasl.maintenance.preview.page.noscript", locale) + "</p></noscript></main><script>" + SCRIPT
                + "</script></body></html>";
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer")
                .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
                .body(html);
    }

    /**
     * 링크의 토큰을 확인 쿠키로 바꾼다.
     */
    @PostMapping(path = PreviewLinks.API_PATH, consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Void> exchange(@RequestBody PreviewTokenRequest body, HttpServletRequest request) {
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin != null && !origin.equals(siteOrigin)) {
            throw new NotFoundException("kasl.maintenance.preview.invalid");
        }
        String token = body.token();
        Optional<PreviewLinks.PreviewCookie> cookie = token == null ? Optional.empty() : links.exchange(token);
        if (cookie.isEmpty()) {
            throw new NotFoundException("kasl.maintenance.preview.invalid");
        }
        Duration maxAge = Duration.between(clock.instant(), cookie.get()
                .expiresAt());
        ResponseCookie value = ResponseCookie.from(cookieName, cookie.get()
                .value())
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/")
                .maxAge(maxAge.isNegative() ? Duration.ZERO : maxAge)
                .build();
        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, value.toString())
                .build();
    }

    private String text(String key, Locale locale) {
        return HtmlUtils.htmlEscape(messageSource.getMessage(key, null, locale));
    }

    private static String hash(String content) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(content.getBytes(StandardCharsets.UTF_8));
            return "sha256-" + Base64.getEncoder()
                    .encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
