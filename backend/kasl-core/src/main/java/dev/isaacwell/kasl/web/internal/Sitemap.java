package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.PublishStatusChangedEvent;
import dev.isaacwell.kasl.publishing.internal.MembersOnlyExposureException;
import dev.isaacwell.kasl.publishing.internal.PublicExposure;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.SitemapEntry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * {@code sitemap.xml}을 만든다.
 *
 * <p>
 * 들어가는 주소: 라우트 목록의 고정 페이지와 모든 {@link PublicPageProvider}가 내놓은 주소(공개 글). 제공자는 공개 API와 같은 서비스 메소드로 고르므로 임시·예약·숨김·휴지통 글은
 * 들어가지 않는다. 라우트에 {@code noindex}를 적은 화면(로그인, 메일의 링크로 여는 화면 등)도 뺀다. 언어마다 주소가 따로이고, 같은 번역 묶음과 같은 고정 주소끼리 {@code hreflang}
 * 대체 주소로 묶는다.
 *
 * <p>
 * 만든 결과는 메모리에 두고, 글의 공개 상태가 바뀌면({@link PublishStatusChangedEvent}, 커밋 뒤) 버린다. 다른 인스턴스가 바꾼 것과 공개 상태 없이 생기고 없어지는 글은 유효
 * 시간({@code kasl.seo.sitemap-cache-ttl})이 지나면 반영된다. 주소가 {@value #MAX_URLS}개를 넘으면 앞의 것만 넣고 경고 로그를 남긴다(sitemap index로 나누지
 * 않는다).
 */
public class Sitemap {

    /** sitemap 한 파일에 넣을 수 있는 주소 수(프로토콜의 상한). */
    public static final int MAX_URLS = 50_000;

    private static final Logger log = LoggerFactory.getLogger(Sitemap.class);

    private final List<PublicPageProvider> providers;

    private final RouteTable routes;

    private final KaslLocales locales;

    private final String baseUrl;

    private final Clock clock;

    private final Duration ttl;

    private volatile @Nullable Cached cached;

    /**
     * @param providers
     *            등록된 제공자
     * @param routes
     *            라우트 표
     * @param locales
     *            켠 언어
     * @param baseUrl
     *            사이트 주소(끝의 빗금 없이)
     * @param clock
     *            현재 시각의 출처
     * @param ttl
     *            만든 결과를 두는 시간
     */
    public Sitemap(List<PublicPageProvider> providers, RouteTable routes, KaslLocales locales, String baseUrl,
            Clock clock, Duration ttl) {
        this.providers = List.copyOf(providers);
        this.routes = routes;
        this.locales = locales;
        this.baseUrl = baseUrl;
        this.clock = clock;
        this.ttl = ttl;
    }

    /**
     * sitemap의 XML. 유효한 결과가 있으면 그것을 돌려준다.
     */
    public String xml() {
        Instant now = clock.instant();
        Cached current = cached;
        if (current != null && now.isBefore(current.expiresAt()) && !now.isBefore(current.createdAt())) {
            return current.xml();
        }
        String xml = build();
        cached = new Cached(xml, now, now.plus(ttl));
        return xml;
    }

    /**
     * 글의 공개 상태가 바뀌었다. 커밋된 뒤에 버려야 다음 요청이 바뀐 상태로 다시 만든다(커밋 전에 버리면 그사이의 요청이 옛 상태를 다시 넣어 둔다).
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onPublishStatusChanged(PublishStatusChangedEvent event) {
        invalidate();
    }

    /**
     * 만들어 둔 결과를 버린다.
     */
    public void invalidate() {
        cached = null;
    }

    /**
     * 제공자 하나의 주소. sitemap은 누구에게나 나가므로 공개 노출 범위에서 부른다: 회원만 보는 콘텐츠 종류를 읽으려다 막힌 제공자는 통째로 빼고(그 까닭은 막을 때 ERROR 로그에 남는다) 나머지
     * 주소로 sitemap을 만든다.
     */
    private static List<SitemapEntry> entriesOf(PublicPageProvider provider, Locale locale) {
        PublicExposure.enter();
        try {
            return provider.sitemapEntries(locale);
        } catch (RuntimeException e) {
            if (MembersOnlyExposureException.find(e)
                    .isEmpty()) {
                throw e;
            }
            return List.of();
        } finally {
            PublicExposure.exit();
        }
    }

    private String build() {
        Map<String, Url> urls = new LinkedHashMap<>();
        Map<String, Map<String, String>> groups = new LinkedHashMap<>();
        for (Locale locale : locales.locales()) {
            String prefix = locales.pathPrefix(locale);
            for (RouteTable.Entry entry : routes.entries()) {
                // 데이터 페이지는 제공자가 내놓는다(그 언어 버전이 아직 없는 단일 페이지처럼, 라우트가 있어도 없는 주소가 있다).
                if (entry.fixed() && entry.route()
                        .prerender()
                        && !entry.route()
                                .noindex()
                        && entry.locale()
                                .equals(locale)) {
                    add(urls, groups, locale, entry.route()
                            .pattern(), null, "route:" + entry.basePattern());
                }
            }
            for (PublicPageProvider provider : providers) {
                for (SitemapEntry entry : entriesOf(provider, locale)) {
                    String path = RouteTable.localized(entry.path(), prefix);
                    if (!listed(path, locale)) {
                        // 라우트가 이 언어로는 제공하지 않거나(프론트의 locales) 검색에서 뺀 주소(noindex)는 넣지 않는다.
                        continue;
                    }
                    String key = entry.translationKey();
                    // 번역 묶음이 없으면 같은 주소끼리 묶는다(목록, 단일 페이지: 언어 접두어만 다른 같은 페이지).
                    add(urls, groups, locale, path, entry.lastModified(),
                            key == null ? "path:" + entry.path() : "group:" + key);
                }
            }
        }
        if (urls.size() > MAX_URLS) {
            log.warn("sitemap에 넣을 주소가 {}개인데 한 파일의 상한이 {}개라 앞의 것만 넣고 {}개를 뺐습니다. 뺀 페이지도 열리지만, 검색 엔진은 사이트 안의 링크로만 "
                    + "찾습니다", urls.size(), MAX_URLS, urls.size() - MAX_URLS);
        }
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                .append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\"")
                .append(" xmlns:xhtml=\"http://www.w3.org/1999/xhtml\">\n");
        int count = 0;
        for (Url url : urls.values()) {
            if (count++ >= MAX_URLS) {
                break;
            }
            xml.append("<url><loc>")
                    .append(HtmlEscape.html(url.loc()))
                    .append("</loc>");
            Instant lastModified = url.lastModified();
            if (lastModified != null) {
                xml.append("<lastmod>")
                        .append(lastModified.truncatedTo(ChronoUnit.SECONDS))
                        .append("</lastmod>");
            }
            Map<String, String> alternates = url.group() == null ? null : groups.get(url.group());
            if (alternates != null && alternates.size() > 1) {
                for (Map.Entry<String, String> alternate : alternates.entrySet()) {
                    xml.append("<xhtml:link rel=\"alternate\" hreflang=\"")
                            .append(HtmlEscape.html(alternate.getKey()))
                            .append("\" href=\"")
                            .append(HtmlEscape.html(alternate.getValue()))
                            .append("\"/>");
                }
            }
            xml.append("</url>\n");
        }
        return xml.append("</urlset>\n")
                .toString();
    }

    /** 그 언어의 라우트가 맞고 검색에 내놓는 주소인지. 다른 언어의 라우트로만 맞으면 제공하지 않는 주소다. */
    private boolean listed(String path, Locale locale) {
        return routes.match(path)
                .filter(match -> match.locale()
                        .equals(locale)
                        && !match.route()
                                .noindex())
                .isPresent();
    }

    private void add(Map<String, Url> urls, Map<String, Map<String, String>> groups, Locale locale, String path,
            @Nullable Instant lastModified, @Nullable String group) {
        String loc = baseUrl + path;
        Url existing = urls.get(loc);
        if (existing != null) {
            // 같은 주소가 두 번 오면(라우트 목록과 제공자) 수정 시각과 묶음을 아는 쪽을 남긴다.
            if (existing.lastModified() == null && lastModified != null) {
                urls.put(loc, new Url(loc, lastModified, existing.group() == null ? group : existing.group()));
            }
            return;
        }
        urls.put(loc, new Url(loc, lastModified, group));
        if (group != null) {
            groups.computeIfAbsent(group, key -> new LinkedHashMap<>())
                    .putIfAbsent(locale.toLanguageTag(), loc);
        }
    }

    private record Url(String loc, @Nullable Instant lastModified, @Nullable String group) {
    }

    private record Cached(String xml, Instant createdAt, Instant expiresAt) {
    }
}
