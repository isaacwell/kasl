package dev.isaacwell.kasl.security.internal;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 본 사이트의 CSP 문자열을 만든다.
 *
 * <p>
 * 정책은 코어가 하나로 만든다. 사이트는 문자열을 직접 쓰지 않고 지시어별로 <b>출처를 더하기만</b> 한다. 더할 수 있는 값은 {@code https://host[:port]} 형식의 출처뿐이다.
 * {@code 'unsafe-inline'}·{@code 'unsafe-eval'} 같은 키워드, 와일드카드({@code *}), 스킴만 적은 값({@code https:}, {@code data:})은 받지
 * 않고 앱이 시작하지 않는다. 설정 한 줄로 정책 전체가 풀리는 일을 막는다.
 *
 * <p>
 * 하위 도메인 와일드카드({@code https://*.example.com})는 {@code style-src}, {@code img-src}, {@code font-src},
 * {@code connect-src}에만, {@code *.} 뒤에 라벨이 둘 이상 있을 때만 받는다({@code https://*.com}은 받지 않는다). {@code script-src}와
 * {@code frame-src}(동영상 삽입 출처 포함)에는 받지 않는다. 공개 접미사 목록을 두지 않으므로 {@code https://*.co.kr} 같은 값은 이 검사로 막지 못한다.
 *
 * <p>
 * 상태가 없는 순수 함수다. 같은 설정과 해시에는 언제나 같은 문자열이 나온다.
 */
public final class ContentSecurityPolicy {

    /** Cloudflare Web Analytics의 스크립트 출처. */
    public static final String CLOUDFLARE_ANALYTICS_SCRIPT = "https://static.cloudflareinsights.com";

    /** Cloudflare Web Analytics의 전송 출처. */
    public static final String CLOUDFLARE_ANALYTICS_BEACON = "https://cloudflareinsights.com";

    private static final String SELF = "'self'";

    private static final String NONE = "'none'";

    /** 호스트 이름의 라벨 하나: 빈 라벨, 앞뒤의 {@code -}를 받지 않는다. */
    private static final String LABEL = "[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?";

    private static final String HOST = LABEL + "(?:\\." + LABEL + ")*";

    /** 하위 도메인 와일드카드: {@code *.} 뒤에 라벨이 둘 이상 있어야 한다({@code *.com}은 받지 않는다). */
    private static final String WILDCARD_HOST = "\\*\\." + LABEL + "(?:\\." + LABEL + ")+";

    private static final String PORT = "(?::\\d{1,5})?";

    private static final Pattern SECURE_ORIGIN = Pattern.compile("(https|wss)://" + HOST + PORT);

    private static final Pattern ANY_ORIGIN = Pattern.compile("(https?|wss?)://" + HOST + PORT);

    private static final Pattern SECURE_WILDCARD_ORIGIN = Pattern
            .compile("(https|wss)://(?:" + HOST + "|" + WILDCARD_HOST + ")" + PORT);

    private static final Pattern ANY_WILDCARD_ORIGIN = Pattern
            .compile("(https?|wss?)://(?:" + HOST + "|" + WILDCARD_HOST + ")" + PORT);

    private static final Pattern HASH = Pattern.compile("sha(256-[A-Za-z0-9+/]{43}=|384-[A-Za-z0-9+/]{64}"
            + "|512-[A-Za-z0-9+/]{86}==)");

    private ContentSecurityPolicy() {
    }

    /**
     * 정책 문자열을 만든다.
     *
     * @param settings
     *            사이트 설정에서 온 값
     * @param inlineScriptHash
     *            허용할 인라인 스크립트 하나의 해시({@code sha256-…}). 프론트 빌드가 계산한 값이다. 공개 화면과 관리자 화면이 다르다. 없으면 {@code null}
     * @return {@code Content-Security-Policy} 헤더 값
     * @throws IllegalArgumentException
     *             받을 수 없는 출처나 해시가 있을 때
     */
    public static String build(Settings settings, @Nullable String inlineScriptHash) {
        validate(settings);
        if (inlineScriptHash != null && !HASH.matcher(inlineScriptHash)
                .matches()) {
            throw new IllegalArgumentException("인라인 스크립트 해시의 형식이 잘못됐습니다(sha256-<base64>이어야 합니다)");
        }
        Sources added = settings.additions();
        List<String> script = new ArrayList<>(List.of(SELF));
        List<String> style = new ArrayList<>(List.of(SELF));
        List<String> connect = new ArrayList<>(List.of(SELF));
        if (settings.development()) {
            // Vite 개발 서버: 인라인 스크립트와 <style> 주입, 웹소켓(HMR)이 필요하다. 해시와 'unsafe-inline'을 함께 쓰면 뒤의 것이 무시되므로 해시는 넣지 않는다.
            script.add("'unsafe-inline'");
            style.add("'unsafe-inline'");
            connect.add("ws://localhost:*");
            connect.add("http://localhost:*");
        } else if (inlineScriptHash != null) {
            script.add("'" + inlineScriptHash + "'");
        }
        if (settings.cloudflareWebAnalytics()) {
            script.add(CLOUDFLARE_ANALYTICS_SCRIPT);
            connect.add(CLOUDFLARE_ANALYTICS_BEACON);
        }
        script.addAll(added.scriptSrc());
        style.addAll(added.styleSrc());
        connect.addAll(added.connectSrc());

        List<String> img = new ArrayList<>(List.of(SELF));
        if (settings.mediaOrigin() != null) {
            img.add(settings.mediaOrigin());
        }
        img.addAll(added.imgSrc());

        List<String> font = new ArrayList<>(List.of(SELF));
        font.addAll(added.fontSrc());

        List<String> frame = new ArrayList<>(settings.embedOrigins());
        frame.addAll(added.frameSrc());
        if (frame.isEmpty()) {
            frame.add(NONE);
        }

        StringBuilder policy = new StringBuilder();
        directive(policy, "default-src", List.of(SELF));
        directive(policy, "script-src", script);
        directive(policy, "style-src", style);
        directive(policy, "style-src-attr", List.of("'unsafe-inline'"));
        directive(policy, "img-src", img);
        directive(policy, "font-src", font);
        directive(policy, "connect-src", connect);
        directive(policy, "frame-src", frame);
        directive(policy, "frame-ancestors", List.of(NONE));
        directive(policy, "base-uri", List.of(NONE));
        directive(policy, "object-src", List.of(NONE));
        directive(policy, "form-action", List.of(SELF));
        return policy.toString();
    }

    /**
     * 설정의 출처가 받을 수 있는 값인지 검사한다. 앱이 시작할 때 부른다.
     *
     * @throws IllegalArgumentException
     *             키워드, 와일드카드, 스킴만 적은 값, 경로가 붙은 값, (운영에서) {@code http://} 출처가 있을 때. 메시지에 설정 이름과 값이 들어간다
     */
    public static void validate(Settings settings) {
        Sources added = settings.additions();
        // 스크립트와 프레임은 그 출처에서 온 것이 이 사이트의 권한으로 실행되거나 화면 안에 들어오므로 와일드카드를 받지 않는다
        requireOrigins("kasl.security.csp.script-src", added.scriptSrc(), settings, false);
        requireOrigins("kasl.security.csp.style-src", added.styleSrc(), settings, true);
        requireOrigins("kasl.security.csp.img-src", added.imgSrc(), settings, true);
        requireOrigins("kasl.security.csp.font-src", added.fontSrc(), settings, true);
        requireOrigins("kasl.security.csp.connect-src", added.connectSrc(), settings, true);
        requireOrigins("kasl.security.csp.frame-src", added.frameSrc(), settings, false);
        requireOrigins("kasl.html.embed-origins", settings.embedOrigins(), settings, false);
        if (settings.mediaOrigin() != null) {
            requireOrigins("kasl.media.base-url", List.of(settings.mediaOrigin()), settings, false);
        }
    }

    /**
     * 주소에서 출처({@code scheme://host[:port]})만 뽑는다. CSP에는 경로를 넣지 않는다.
     *
     * @throws IllegalArgumentException
     *             스킴이나 호스트가 없을 때
     */
    public static String originOf(URI uri) {
        if (uri.getScheme() == null || uri.getHost() == null) {
            throw new IllegalArgumentException("주소에 스킴과 호스트가 있어야 합니다: " + uri);
        }
        String origin = uri.getScheme() + "://" + uri.getHost();
        return uri.getPort() < 0 ? origin : origin + ":" + uri.getPort();
    }

    private static void requireOrigins(String property, List<String> sources, Settings settings,
            boolean wildcard) {
        Pattern allowed;
        if (wildcard) {
            allowed = settings.allowInsecureOrigins() ? ANY_WILDCARD_ORIGIN : SECURE_WILDCARD_ORIGIN;
        } else {
            allowed = settings.allowInsecureOrigins() ? ANY_ORIGIN : SECURE_ORIGIN;
        }
        for (String source : sources) {
            if (!allowed.matcher(source)
                    .matches()) {
                throw new IllegalArgumentException(property + "에 받을 수 없는 값이 있습니다: " + source
                        + " (https://host[:port] 형식의 출처만 추가할 수 있습니다. 'unsafe-inline', 'unsafe-eval', *, https:, data: 같은 값은 "
                        + "정책을 풀어 버리므로 받지 않습니다. 하위 도메인 와일드카드는 style-src, img-src, font-src, connect-src에만 "
                        + "https://*.example.com처럼 라벨이 둘 이상 남을 때 받습니다)");
            }
        }
    }

    private static void directive(StringBuilder policy, String name, List<String> sources) {
        Set<String> unique = new LinkedHashSet<>(sources);
        if (!policy.isEmpty()) {
            policy.append("; ");
        }
        policy.append(name);
        for (String source : unique) {
            policy.append(' ')
                    .append(source);
        }
    }

    /**
     * 정책을 만드는 데 쓰는 사이트 설정.
     *
     * @param development
     *            Vite 개발 서버용 느슨한 정책을 쓸지. 개발 환경에서만 켤 수 있다
     * @param allowInsecureOrigins
     *            {@code http://}, {@code ws://} 출처를 받을지. 개발 환경에서만 받는다
     * @param additions
     *            사이트가 더한 출처({@code kasl.security.csp.*})
     * @param mediaOrigin
     *            media 도메인의 출처. {@code img-src}에 들어간다. 없으면 {@code null}
     * @param embedOrigins
     *            동영상 삽입 출처. {@code frame-src}에 들어간다
     * @param cloudflareWebAnalytics
     *            Cloudflare Web Analytics를 쓰는지
     */
    public record Settings(boolean development, boolean allowInsecureOrigins, Sources additions,
            @Nullable String mediaOrigin, List<String> embedOrigins, boolean cloudflareWebAnalytics) {

        /**
         * 목록을 바뀌지 않게 복사한다.
         */
        public Settings {
            embedOrigins = List.copyOf(embedOrigins);
        }

        /**
         * 아무것도 더하지 않은 운영 정책: 동영상 삽입 출처만 기본값({@code www.youtube-nocookie.com})이다.
         */
        public static Settings defaults() {
            return new Settings(false, false, Sources.none(), null, List.of("https://www.youtube-nocookie.com"),
                    false);
        }
    }

    /**
     * 지시어별로 더할 출처.
     *
     * @param scriptSrc
     *            {@code script-src}
     * @param styleSrc
     *            {@code style-src}
     * @param imgSrc
     *            {@code img-src}
     * @param fontSrc
     *            {@code font-src}
     * @param connectSrc
     *            {@code connect-src}
     * @param frameSrc
     *            {@code frame-src}
     */
    public record Sources(List<String> scriptSrc, List<String> styleSrc, List<String> imgSrc, List<String> fontSrc,
            List<String> connectSrc, List<String> frameSrc) {

        /**
         * 목록을 바뀌지 않게 복사한다.
         */
        public Sources {
            scriptSrc = List.copyOf(scriptSrc);
            styleSrc = List.copyOf(styleSrc);
            imgSrc = List.copyOf(imgSrc);
            fontSrc = List.copyOf(fontSrc);
            connectSrc = List.copyOf(connectSrc);
            frameSrc = List.copyOf(frameSrc);
        }

        /**
         * 더한 출처 없음.
         */
        public static Sources none() {
            return new Sources(List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
        }
    }
}
