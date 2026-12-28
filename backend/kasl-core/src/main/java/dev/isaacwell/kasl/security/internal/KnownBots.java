package dev.isaacwell.kasl.security.internal;

import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * User-Agent로 알려진 봇인지 판별한다. 조회수에서 봇을 빼는 데 쓴다.
 *
 * <p>
 * User-Agent는 누구나 지어낼 수 있으므로 <b>보안 판단에는 쓰지 않는다.</b> 봇에게 다른 내용을 주는 데도 쓰지 않는다(클로킹). 통계를 덜 흐리게 하는 용도뿐이다. 목록은 코어가 관리하고 릴리스
 * 때 갱신한다.
 */
public final class KnownBots {

    /** User-Agent에 들어 있으면 봇으로 보는 글자(소문자). 일반 표지와 자주 오는 봇의 이름이다. */
    private static final List<String> MARKERS = List.of("bot", "crawler", "spider", "slurp", "yeti", "daum",
            "bingpreview",
            "facebookexternalhit", "kakaotalk-scrap", "whatsapp", "telegram", "embedly", "preview", "lighthouse",
            "pagespeed", "headlesschrome", "phantomjs", "python-requests", "python-urllib", "curl/", "wget/",
            "go-http-client",
            "okhttp", "java/", "apache-httpclient", "libwww", "scrapy", "httpx", "axios/", "node-fetch", "monitor",
            "uptime", "pingdom", "gptbot", "claudebot", "ccbot", "google-extended", "bytespider", "perplexity",
            "meta-externalagent", "applebot", "chatgpt-user", "claude-user", "meta-webindexer",
            "meta-externalfetcher", "amzn-", "mistralai");

    private KnownBots() {
    }

    /**
     * 알려진 봇의 User-Agent인지. User-Agent가 없는 요청도 봇으로 본다(브라우저는 언제나 보낸다).
     */
    public static boolean isBot(@Nullable String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return true;
        }
        String lower = userAgent.toLowerCase(Locale.ROOT);
        for (String marker : MARKERS) {
            if (lower.contains(marker)) {
                return true;
            }
        }
        return false;
    }
}
