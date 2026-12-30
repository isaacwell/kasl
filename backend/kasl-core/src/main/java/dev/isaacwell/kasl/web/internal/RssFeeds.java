package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.internal.PublicExposure;
import dev.isaacwell.kasl.web.RssFeedProvider;
import dev.isaacwell.kasl.web.RssFeedRequest;
import dev.isaacwell.kasl.web.RssItem;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.web.util.UriUtils;

/**
 * RSS 피드. 기능의 {@link RssFeedProvider}가 고른 공개 글로 RSS 2.0 XML을 만든다.
 *
 * <p>
 * 피드 주소는 목록 화면 주소 + {@value RssFeedProvider#FEED_FILE}이다. 목록 주소를 라우트 표로 맞춰 보므로, 그 언어로 제공하지 않는 목록과 없는 목록의 피드는 없다. 만든 결과를
 * 메모리에 두지 않는다: 최근 글 몇 개를 읽는 가벼운 조회이고, 글을 숨기면 다음 요청부터 빠져야 한다(응답은 {@code no-cache}와 ETag).
 */
public class RssFeeds {

    /** 피드의 미디어 타입. */
    public static final String CONTENT_TYPE = "application/rss+xml;charset=UTF-8";

    private static final DateTimeFormatter RFC_822 = DateTimeFormatter.RFC_1123_DATE_TIME.withZone(ZoneOffset.UTC);

    private final Map<String, RssFeedProvider> providers;

    private final RouteTable routes;

    private final KaslLocales locales;

    private final String baseUrl;

    /**
     * @param providers
     *            등록된 피드
     * @param routes
     *            라우트 표
     * @param locales
     *            켠 언어
     * @param baseUrl
     *            사이트 주소(끝의 빗금 없이)
     * @throws IllegalStateException
     *             목록 패턴의 모양이 틀렸거나 두 피드가 같은 패턴을 맡았을 때
     */
    public RssFeeds(List<RssFeedProvider> providers, RouteTable routes, KaslLocales locales, String baseUrl) {
        Map<String, RssFeedProvider> byPattern = new LinkedHashMap<>();
        for (RssFeedProvider provider : providers) {
            String pattern = provider.listPattern();
            if (!pattern.startsWith("/") || pattern.length() < 2 || pattern.endsWith("/")) {
                throw new IllegalStateException("RssFeedProvider의 목록 패턴은 /로 시작하고 /로 끝나지 않아야 합니다: " + pattern);
            }
            if (byPattern.put(pattern, provider) != null) {
                throw new IllegalStateException("같은 목록 패턴을 두 RssFeedProvider가 담당하고 있습니다: " + pattern);
            }
        }
        this.providers = byPattern;
        this.routes = routes;
        this.locales = locales;
        this.baseUrl = baseUrl;
    }

    /** 맞은 피드: 제공자와 요청, 목록의 실제 주소(언어 접두어 포함). */
    record Resolved(RssFeedProvider provider, RssFeedRequest request, String listPath) {
    }

    /** 공개 화면에 넣을 피드 링크 하나. */
    record Link(String title, String href) {
    }

    /**
     * 요청 경로가 피드 주소면 그 피드.
     *
     * @param path
     *            컨텍스트 경로를 뺀 요청 경로(인코딩된 그대로)
     */
    Optional<Resolved> resolve(String path) {
        if (providers.isEmpty() || !path.endsWith(RssFeedProvider.FEED_FILE)) {
            return Optional.empty();
        }
        String listPath = path.substring(0, path.length() - RssFeedProvider.FEED_FILE.length());
        if (listPath.isEmpty()) {
            return Optional.empty();
        }
        return routes.match(listPath)
                .flatMap(match -> Optional.ofNullable(providers.get(match.basePattern()))
                        .map(provider -> new Resolved(provider,
                                new RssFeedRequest(match.basePattern(), match.params(), match.locale()),
                                listPathOf(match.basePattern(), match.params(), match.locale()))));
    }

    /**
     * 공개 화면(그 라우트의 첫 HTML)에 넣을 피드 링크. 피드의 목록 패턴이거나 그 아래 패턴인 페이지에 넣는다.
     */
    List<Link> links(RouteTable.Match match) {
        List<Link> links = new ArrayList<>();
        String base = match.basePattern();
        for (RssFeedProvider provider : providers.values()) {
            String pattern = provider.listPattern();
            if (!base.equals(pattern) && !base.startsWith(pattern + "/")) {
                continue;
            }
            if (routes.find(pattern, match.locale())
                    .isEmpty()) {
                continue;
            }
            RssFeedRequest request = new RssFeedRequest(pattern, match.params(), match.locale());
            links.add(new Link(provider.title(request),
                    baseUrl + listPathOf(pattern, match.params(), match.locale()) + RssFeedProvider.FEED_FILE));
        }
        return links;
    }

    /**
     * 피드의 XML.
     *
     * @param siteName
     *            사이트 이름(그 언어). 비었으면 채널 제목에 붙이지 않는다
     */
    String xml(Resolved feed, String siteName) {
        RssFeedProvider provider = feed.provider();
        RssFeedRequest request = feed.request();
        List<RssItem> items;
        // 피드는 누구에게나 나간다: 회원만 보는 콘텐츠 종류를 읽으면 막힌다
        PublicExposure.enter();
        try {
            items = provider.items(request, Math.max(1, provider.maxItems()));
        } finally {
            PublicExposure.exit();
        }
        String prefix = locales.pathPrefix(request.locale());
        String title = provider.title(request);
        String description = provider.description(request);
        String channelTitle = siteName.isEmpty() ? title : title + " - " + siteName;
        String link = baseUrl + feed.listPath();

        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                .append("<rss version=\"2.0\" xmlns:atom=\"http://www.w3.org/2005/Atom\">\n<channel>\n");
        element(xml, "title", channelTitle);
        element(xml, "link", link);
        element(xml, "description", description == null || description.isBlank() ? channelTitle : description);
        element(xml, "language", request.locale()
                .toLanguageTag()
                .toLowerCase(Locale.ROOT));
        xml.append("<atom:link href=\"")
                .append(text(link + RssFeedProvider.FEED_FILE))
                .append("\" rel=\"self\" type=\"application/rss+xml\"/>\n");
        Instant latest = items.stream()
                .map(RssItem::publishedAt)
                .filter(at -> at != null)
                .max(Instant::compareTo)
                .orElse(null);
        if (latest != null) {
            element(xml, "lastBuildDate", RFC_822.format(latest));
        }
        for (RssItem item : items) {
            String url = baseUrl + RouteTable.localized(item.path(), prefix);
            xml.append("<item>");
            element(xml, "title", item.title());
            element(xml, "link", url);
            xml.append("<guid isPermaLink=\"true\">")
                    .append(text(url))
                    .append("</guid>");
            element(xml, "description", item.summary());
            Instant published = item.publishedAt();
            if (published != null) {
                element(xml, "pubDate", RFC_822.format(published));
            }
            for (String category : item.categories()) {
                element(xml, "category", category);
            }
            xml.append("</item>\n");
        }
        return xml.append("</channel>\n</rss>\n")
                .toString();
    }

    /** 패턴의 자리 값을 채운 목록 주소(언어 접두어 포함). 그 언어의 라우트 모양을 따른다. */
    private String listPathOf(String pattern, Map<String, String> params, Locale locale) {
        String localized = routes.find(pattern, locale)
                .map(entry -> entry.route()
                        .pattern())
                .orElse(RouteTable.localized(pattern, locales.pathPrefix(locale)));
        StringBuilder path = new StringBuilder();
        for (String segment : localized.split("/", -1)) {
            if (segment.isEmpty()) {
                continue;
            }
            path.append('/');
            if (segment.startsWith(":")) {
                path.append(UriUtils.encodePathSegment(params.getOrDefault(segment.substring(1), ""),
                        StandardCharsets.UTF_8));
            } else {
                path.append(segment);
            }
        }
        return path.toString();
    }

    private static void element(StringBuilder xml, String name, @Nullable String value) {
        xml.append('<')
                .append(name)
                .append('>')
                .append(text(value == null ? "" : value))
                .append("</")
                .append(name)
                .append(">\n");
    }

    /** XML 글자 이스케이프. XML 1.0에서 쓸 수 없는 제어 문자는 지운다. */
    static String text(String value) {
        StringBuilder cleaned = new StringBuilder(value.length());
        for (int index = 0; index < value.length();) {
            int codePoint = value.codePointAt(index);
            index += Character.charCount(codePoint);
            boolean allowed = codePoint == 0x9 || codePoint == 0xA || codePoint == 0xD
                    || (codePoint >= 0x20 && codePoint <= 0xD7FF) || (codePoint >= 0xE000 && codePoint <= 0xFFFD)
                    || codePoint >= 0x10000;
            if (allowed) {
                cleaned.appendCodePoint(codePoint);
            }
        }
        return HtmlEscape.html(cleaned.toString());
    }
}
