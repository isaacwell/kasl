package dev.isaacwell.kasl.commerce.payment.internal;

import dev.isaacwell.kasl.commerce.internal.CommerceFeature;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.payment.PaymentBridge;
import dev.isaacwell.kasl.commerce.payment.PaymentLaunch;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.security.ResponseContentSecurityPolicy;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.TreeSet;
import org.springframework.context.MessageSource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.util.HtmlUtils;

/**
 * 결제창을 오가는 응답: 업체의 주소나 이 사이트의 정해진 화면으로 이동하거나, 업체의 스크립트를 불러오는 연결 페이지를 표시한다.
 *
 * <p>
 * 연결 페이지에는 업체의 스크립트가 있으므로 그 응답의 CSP에 이 사이트의 출처를 허용하지 않는다: 스크립트가 구매자의 로그인으로 사이트의 API를 호출하지 못한다.
 */
public class PaymentPages {

    /** 결제창이나 결제 수단의 등록 창을 닫고 돌아온 것을 화면에 전달하는 매개변수. 화면의 코드와 같아야 한다. */
    public static final String WINDOW_CLOSED = "?window=closed";

    private static final Duration FIRST_CHECK = Duration.ofMinutes(3);

    private static final String KEY = "kasl.commerce.payment.launch.";

    /** 이 사이트의 아이콘. 선언하지 않으면 브라우저가 {@code /favicon.ico}를 요청하고, 허용하지 않은 주소라 콘솔에 오류가 남는다. */
    private static final String ICON = "/favicon.svg";

    private static final String STYLE = "body{font-family:system-ui,sans-serif;line-height:1.6;margin:0;"
            + "word-break:keep-all;overflow-wrap:anywhere;display:flex;justify-content:center}"
            + "main{max-width:32rem;padding:2rem}button{font:inherit;padding:.5rem 1rem;min-height:2.75rem}"
            + "@media (prefers-color-scheme:dark){body{background:#161616;color:#f2f2f2}a{color:#9cf}}";

    private static final String STYLE_HASH = "'sha256-" + Base64.getEncoder()
            .encodeToString(HexFormat.of()
                    .parseHex(LaunchToken.hashOf(STYLE)))
            + "'";

    private final String baseUrl;

    private final MessageSource messages;

    private final KaslLocales locales;

    /**
     * @param baseUrl
     *            사이트의 주소(끝의 빗금 없음)
     * @param messages
     *            문구 사전
     * @param locales
     *            사이트의 언어
     */
    public PaymentPages(String baseUrl, MessageSource messages, KaslLocales locales) {
        this.baseUrl = baseUrl;
        this.messages = messages;
        this.locales = locales;
    }

    /** 결제창을 연 뒤 처음 조회할 시각. */
    static Instant firstCheck(Instant now, Instant settlesBy) {
        Instant first = now.plus(FIRST_CHECK);
        return first.isBefore(settlesBy) ? first : settlesBy;
    }

    /** 이 사이트의 연결 주소의 경로. */
    static String path(String token, String step) {
        return CommerceFeature.CONNECTION_API + "/payments/" + token + "/" + step;
    }

    /** 업체에 전달하는 전체 주소. */
    URI url(String token, String step) {
        return absolute(path(token, step));
    }

    /**
     * 사이트의 주소를 앞에 추가한 전체 주소.
     *
     * @param path
     *            {@code /}로 시작하는 이 사이트의 경로. 코드가 만든 값만 넘기고, 요청에서 받은 값을 그대로 넘기지 않는다
     * @throws IllegalArgumentException
     *             이 사이트의 경로가 아니다
     */
    public URI absolute(String path) {
        return URI.create(baseUrl + requireSitePath(path));
    }

    /** 브라우저가 다른 사이트의 주소로 해석할 수 있는 값을 거부한다. */
    private static String requireSitePath(String path) {
        boolean unsafe = path.chars()
                .anyMatch(character -> character == '\\' || Character.isISOControl(character));
        if (unsafe || !path.startsWith("/") || path.startsWith("//")) {
            throw new IllegalArgumentException("이 사이트의 경로가 아닙니다. /로 시작하는 경로를 지정하세요");
        }
        return path;
    }

    /** 결제의 결과 화면으로 이동한다. */
    public ResponseEntity<String> toResult(StoredOrder order) {
        return toOrder(order, "/result");
    }

    /** 구매자가 결제창을 닫았고 결제된 금액이 없는 것을 확인한 뒤 주문 확인 화면으로 이동한다. 화면은 결제를 취소했다고 안내한다. */
    public ResponseEntity<String> toConfirmation(StoredOrder order) {
        return toOrder(order, "/confirm" + WINDOW_CLOSED);
    }

    private ResponseEntity<String> toOrder(StoredOrder order, String screen) {
        return redirect(URI.create(orderPath(order, screen)));
    }

    private String orderPath(StoredOrder order, String screen) {
        return locales.pathPrefix(localeOf(order)) + CommerceFeature.PAGES + "/" + order.orderNumber() + screen;
    }

    private Locale localeOf(StoredOrder order) {
        return locales.find(order.locale()
                .toLanguageTag())
                .orElse(locales.defaultLocale());
    }

    /**
     * 다른 주소로 이동한다. 복귀는 POST로도 오므로 이동할 때 GET으로 변경되는 303을 사용한다.
     *
     * @param location
     *            업체의 결제창이나 이 사이트의 정해진 화면. 요청에서 받은 값을 넘기지 않는다
     */
    public ResponseEntity<String> redirect(URI location) {
        return ResponseEntity.status(HttpStatus.SEE_OTHER)
                .location(location)
                .cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer")
                .build();
    }

    /** 업체의 스크립트로 결제창을 여는 연결 페이지. 결제하지 않고 돌아가는 링크는 결제창에서 취소한 때와 같은 주소다. */
    ResponseEntity<String> bridge(HttpServletRequest request, StoredOrder order, String token, String providerKey,
            PaymentBridge bridge, PaymentLaunch launch) {
        return bridge(request, localeOf(order), path(token, "cancel"), providerKey, bridge, launch);
    }

    /**
     * 업체의 스크립트로 결제창이나 결제 수단의 등록 창을 여는 연결 페이지.
     *
     * @param request
     *            요청. 이 응답에만 적용할 CSP를 지정한다
     * @param locale
     *            화면의 언어
     * @param backPath
     *            진행하지 않고 돌아갈 화면의 경로. 코드가 만든 값만 넘기고, 요청에서 받은 값을 그대로 넘기지 않는다
     * @param providerKey
     *            업체 구현의 식별자
     * @param bridge
     *            구현이 선언한 스크립트와 출처
     * @param launch
     *            스크립트에 전달하는 값
     * @throws IllegalArgumentException
     *             {@code backPath}가 이 사이트의 경로가 아니다
     */
    public ResponseEntity<String> bridge(HttpServletRequest request, Locale locale, String backPath,
            String providerKey, PaymentBridge bridge, PaymentLaunch launch) {
        String back = requireSitePath(backPath);
        String script = CommerceFeature.CONNECTION_API + "/payment-scripts/" + providerKey;
        ResponseContentSecurityPolicy.apply(request, policy(bridge, baseUrl + script, baseUrl + ICON));
        StringBuilder data = new StringBuilder();
        new TreeMap<>(launch.data()).forEach((name, value) -> data.append(" data-")
                .append(name)
                .append("=\"")
                .append(HtmlUtils.htmlEscape(value))
                .append('"'));
        StringBuilder scripts = new StringBuilder();
        bridge.scripts()
                .forEach(uri -> scripts.append(script(uri.toASCIIString())));
        scripts.append(script(script));
        String title = text("title", locale);
        String html = "<!doctype html><html lang=\"" + locale.toLanguageTag() + "\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<meta name=\"robots\" content=\"noindex\"><meta name=\"referrer\" content=\"no-referrer\"><link rel=\"icon\" href=\""
                + ICON + "\" type=\"image/svg+xml\"><title>"
                + title + "</title><style>" + STYLE + "</style></head><body><main id=\"payment-launch\"" + data
                + "><h1>" + title + "</h1><p role=\"status\">" + text("opening", locale)
                + "</p><p><button type=\"button\" id=\"payment-open\">" + text("open", locale)
                + "</button></p><p><a href=\"" + HtmlUtils.htmlEscape(back) + "\">" + text(
                        "back", locale)
                + "</a></p><noscript><p>" + text("noscript", locale) + "</p></noscript></main>" + scripts
                + "</body></html>";
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer")
                .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
                .body(html);
    }

    /** 구현이 선언한 출처와 이 사이트의 연결 스크립트, 아이콘의 주소만 허용한다. */
    static String policy(PaymentBridge bridge, String localScript, String localIcon) {
        StringBuilder policy = new StringBuilder("default-src 'none'; base-uri 'none'; frame-ancestors 'none'");
        for (String directive : new TreeSet<>(PaymentBridge.DIRECTIVES)) {
            List<String> sources = new ArrayList<>(bridge.sources()
                    .getOrDefault(directive, List.of()));
            if (directive.equals("script-src")) {
                sources.add(localScript);
            } else if (directive.equals("style-src")) {
                sources.add(STYLE_HASH);
            } else if (directive.equals("img-src")) {
                sources.add(localIcon);
            }
            policy.append("; ")
                    .append(directive)
                    .append(' ')
                    .append(sources.isEmpty() ? "'none'" : String.join(" ", sources));
        }
        return policy.toString();
    }

    private static String script(String source) {
        return "<script src=\"" + HtmlUtils.htmlEscape(source) + "\" defer></script>";
    }

    private String text(String name, Locale locale) {
        return HtmlUtils.htmlEscape(messages.getMessage(KEY + name, null, locale));
    }
}
