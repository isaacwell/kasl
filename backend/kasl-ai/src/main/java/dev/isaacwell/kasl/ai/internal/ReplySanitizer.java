package dev.isaacwell.kasl.ai.internal;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 대화 답변의 정화. 답변은 <b>꾸밈 없는 글</b>이고 HTML로 해석하지 않는다(화면이 글자로만 보인다). 여기서는 제어 문자를 걷어 내고, 방문자 AI의 답에서는 허용하지 않은 주소를 지운다 (응답 속
 * 링크를 그대로 공개하지 않는다).
 *
 * <p>
 * 허용 주소는 글자의 접두어가 아니라 <b>스킴 + 호스트(+ 포트) + 경로 접두어</b>로 비교한다: {@code https://example.org}를 허용했다고
 * {@code https://example.org.evil.example/}이나 {@code https://example.org@evil.example/}이 남지 않는다.
 */
public final class ReplySanitizer {

    /** 허용 주소의 설정 이름(오류 안내에 쓴다). */
    static final String ALLOWED_LINKS_PROPERTY = "kasl.ai.visitor-assistant.allowed-link-prefixes";

    private static final Pattern CONTROL = Pattern.compile("[\\p{Cc}&&[^\\n\\t]]");

    private static final Pattern URL = Pattern.compile("(?i)\\b(?:https?://|www\\.)[^\\s<>\"')\\]]+");

    private static final int HTTP_PORT = 80;

    private static final int HTTPS_PORT = 443;

    private ReplySanitizer() {
    }

    /** 제어 문자를 지운다. 앞뒤 공백을 자른다. */
    public static String plain(String text) {
        return CONTROL.matcher(text)
                .replaceAll("")
                .strip();
    }

    /**
     * 설정의 허용 주소를 읽는다. 모양이 틀린 값이 있으면 예외다(앱이 시작하지 않는다): 잘못 적은 값이 조용히 "아무 주소나 허용"이나 "모두 지움"이 되지 않게 한다.
     *
     * @param configured
     *            {@code http(s)://호스트[:포트][/경로]} 모양의 값들. 사용자 정보({@code user@}), 질의({@code ?}), 조각({@code #})은 쓸 수 없다.
     *            없으면 모든 주소를 지운다
     * @throws IllegalStateException
     *             모양이 틀린 값이 있을 때
     */
    public static LinkPolicy linkPolicy(@Nullable List<String> configured) {
        List<AllowedLink> allowed = new ArrayList<>();
        if (configured != null) {
            for (String value : configured) {
                allowed.add(parseAllowed(value));
            }
        }
        return new LinkPolicy(List.copyOf(allowed));
    }

    /**
     * 방문자용: {@link #plain}에 더해 허용하지 않은 주소를 {@code replacement}로 바꾼다.
     *
     * @param allowedPrefixes
     *            남겨 둘 주소({@link #linkPolicy}의 모양). 없으면 모든 주소를 지운다
     */
    public static String forVisitor(String text, List<String> allowedPrefixes, String replacement) {
        return forVisitor(text, linkPolicy(allowedPrefixes), replacement);
    }

    /**
     * 방문자용: {@link #plain}에 더해 허용하지 않은 주소를 {@code replacement}로 바꾼다.
     */
    public static String forVisitor(String text, LinkPolicy policy, String replacement) {
        String plain = plain(text);
        Matcher matcher = URL.matcher(plain);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String found = matcher.group();
            // 문장 끝의 구두점은 주소에 넣지 않는다.
            int end = found.length();
            while (end > 0 && ".,;:!?".indexOf(found.charAt(end - 1)) >= 0) {
                end--;
            }
            String url = found.substring(0, end);
            matcher.appendReplacement(out, Matcher.quoteReplacement((policy.allows(url) ? url : replacement) + found
                    .substring(end)));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static AllowedLink parseAllowed(@Nullable String value) {
        String text = value == null ? "" : value.strip();
        URI uri;
        try {
            uri = new URI(text);
        } catch (URISyntaxException e) {
            throw invalid(text);
        }
        String scheme = uri.getScheme() == null
                ? ""
                : uri.getScheme()
                        .toLowerCase(Locale.ROOT);
        String path = uri.getPath() == null ? "" : uri.getPath();
        if (!(scheme.equals("https") || scheme.equals("http")) || uri.getHost() == null || uri.getRawUserInfo() != null
                || uri.getRawQuery() != null || uri.getRawFragment() != null || unsafePath(path)) {
            throw invalid(text);
        }
        return new AllowedLink(scheme, uri.getHost()
                .toLowerCase(Locale.ROOT), port(scheme, uri.getPort()), trimPath(path));
    }

    private static IllegalStateException invalid(String value) {
        return new IllegalStateException(ALLOWED_LINKS_PROPERTY + "의 값이 올바른 형식이 아닙니다: \"" + value
                + "\". https://example.org 또는 https://example.org/docs처럼 스킴과 호스트(와 경로 접두어)로 지정하세요");
    }

    private static int port(String scheme, int port) {
        if (port >= 0) {
            return port;
        }
        return scheme.equals("https") ? HTTPS_PORT : HTTP_PORT;
    }

    /** 끝의 빗금을 뗀 경로. 호스트 전체를 허용하면 빈 글이다. */
    private static String trimPath(String path) {
        String trimmed = path;
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static boolean unsafePath(String path) {
        return path.contains("\\") || path.contains("//") || ("/" + path + "/").contains("/../") || ("/" + path + "/")
                .contains("/./");
    }

    /**
     * 허용 주소의 묶음.
     */
    public static final class LinkPolicy {

        private final List<AllowedLink> allowed;

        private LinkPolicy(List<AllowedLink> allowed) {
            this.allowed = allowed;
        }

        /**
         * 이 주소를 답에 남겨도 되는지. 스킴이 없는 주소({@code www.…}), 읽을 수 없는 주소, 사용자 정보가 든 주소는 남기지 않는다.
         */
        public boolean allows(String url) {
            URI uri;
            try {
                uri = new URI(url);
            } catch (URISyntaxException e) {
                return false;
            }
            if (uri.getScheme() == null || uri.getHost() == null || uri.getRawUserInfo() != null) {
                return false;
            }
            String scheme = uri.getScheme()
                    .toLowerCase(Locale.ROOT);
            String host = uri.getHost()
                    .toLowerCase(Locale.ROOT);
            // 해석한 경로로 비교한다: %2e%2e 같은 표기로 접두어 밖으로 나가는 주소는 남기지 않는다.
            String path = uri.getPath() == null ? "" : uri.getPath();
            if (unsafePath(path)) {
                return false;
            }
            int port = port(scheme, uri.getPort());
            for (AllowedLink link : allowed) {
                if (link.scheme()
                        .equals(scheme)
                        && link.host()
                                .equals(host)
                        && link.port() == port && (link.path()
                                .isEmpty() || path.equals(link.path()) || path.startsWith(link.path() + "/"))) {
                    return true;
                }
            }
            return false;
        }
    }

    private record AllowedLink(String scheme, String host, int port, String path) {
    }
}
