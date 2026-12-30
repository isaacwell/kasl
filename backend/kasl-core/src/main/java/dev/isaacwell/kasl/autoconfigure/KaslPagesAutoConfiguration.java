package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.core.internal.ProblemResponseWriter;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyFacts;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates;
import dev.isaacwell.kasl.popupzone.PopupZone;
import dev.isaacwell.kasl.popupzone.internal.DefaultHomePublicPages;
import dev.isaacwell.kasl.privacy.internal.PrivacyRequestPublicController;
import dev.isaacwell.kasl.privacy.internal.PrivacyRequestPublicPages;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.web.LayoutDataProvider;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.Redirects;
import dev.isaacwell.kasl.web.RssFeedProvider;
import dev.isaacwell.kasl.web.internal.AdminPathConflicts;
import dev.isaacwell.kasl.web.internal.AdminThemes;
import dev.isaacwell.kasl.web.internal.AiCrawlerSync;
import dev.isaacwell.kasl.web.internal.FirstHtml;
import dev.isaacwell.kasl.web.internal.FrontendBundle;
import dev.isaacwell.kasl.web.internal.FrontendManifest;
import dev.isaacwell.kasl.web.internal.FrontendRoute;
import dev.isaacwell.kasl.web.internal.LivePaths;
import dev.isaacwell.kasl.web.internal.PublicPageHandler;
import dev.isaacwell.kasl.web.internal.PublicPageLimits;
import dev.isaacwell.kasl.web.internal.RouteTable;
import dev.isaacwell.kasl.web.internal.RssFeeds;
import dev.isaacwell.kasl.web.internal.ShareImages;
import dev.isaacwell.kasl.web.internal.Sitemap;
import java.net.URI;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.core.io.ResourceLoader;
import org.springframework.web.servlet.handler.SimpleUrlHandlerMapping;
import tools.jackson.databind.json.JsonMapper;

/**
 * 공개 화면 서버 쪽의 자동 구성: 첫 HTML, 관리자 화면의 진입 HTML, 정적 파일, sitemap, robots.txt, 404.
 *
 * <p>
 * 기능은 {@link PublicPageProvider} 빈으로 자기 주소의 데이터를 내놓는다. 프론트 빌드의 라우트 목록과 제공자가 어긋나면 여기서 시작을 막는다. 웹 서버가 뜨는 앱 모드에서만 켜진다.
 */
@AutoConfiguration(after = {KaslSettingsAutoConfiguration.class, KaslWebAutoConfiguration.class,
        KaslSecurityAutoConfiguration.class, KaslContentAutoConfiguration.class, KaslSiteAutoConfiguration.class,
        KaslFeaturesAutoConfiguration.class})
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnBean({Settings.class, FrontendManifest.class, ProblemResponseWriter.class, Redirects.class})
class KaslPagesAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(KaslPagesAutoConfiguration.class);

    /** 개발 환경에서 사이트 주소를 적지 않았을 때 쓰는 값(인증 영역의 기본값과 같다). */
    static final String DEVELOPMENT_BASE_URL = "http://localhost:8080";

    /** 컨트롤러와 다른 핸들러가 모두 맡지 않은 주소만 오게, Spring Boot의 정적 자원 핸들러 바로 앞에 둔다. */
    static final int HANDLER_ORDER = Ordered.LOWEST_PRECEDENCE - 100;

    /**
     * 사이트 주소(끝의 빗금 없이). canonical, hreflang, og, sitemap의 절대 주소를 이 값으로 만든다.
     */
    static String baseUrl(KaslProperties properties) {
        URI configured = properties.site()
                .baseUrl();
        String text = configured == null ? DEVELOPMENT_BASE_URL : configured.toString();
        while (text.endsWith("/")) {
            text = text.substring(0, text.length() - 1);
        }
        return text;
    }

    /**
     * 검색엔진 색인을 받는지. 적지 않으면 운영 환경만 받는다(개발 PC와 테스트 서버가 색인되지 않게).
     */
    static boolean indexing(KaslProperties properties) {
        Boolean configured = properties.seo()
                .indexing();
        return configured == null ? properties.environment() == KaslEnvironment.PRODUCTION : configured;
    }

    /**
     * 프론트 빌드 산출물의 파일들. HTML 템플릿이나 프리렌더 파일이 없으면 여기서 시작을 막는다.
     */
    @Bean
    FrontendBundle frontendBundle(FrontendManifest manifest, KaslProperties properties,
            ResourceLoader resourceLoader) {
        return FrontendBundle.load(manifest, properties.frontend()
                .manifest(), resourceLoader);
    }

    /** 지금 사이트에 있는 주소. 옛 주소 리다이렉트가 묻는다. */
    @Bean
    LivePaths livePaths(RouteTable routes, FrontendBundle bundle) {
        return LivePaths.of(routes, bundle);
    }

    /**
     * 라우트 표. 프론트 빌드 산출물이 있으면 그 라우트 목록을 제공자와 비교해, 데이터 페이지에 제공자가 없거나 라우트에 없는 제공자가 있으면 시작을 막는다. 산출물이 없으면(개발 환경) 제공자의 패턴으로
     * 표를 만든다.
     */
    @Bean
    RouteTable publicRouteTable(FrontendManifest manifest, FrontendBundle bundle,
            ObjectProvider<PublicPageProvider> providers, KaslLocales locales) {
        List<PublicPageProvider> registered = providers.orderedStream()
                .toList();
        // 패턴의 모양과 겹침은 쓰이지 않는 제공자까지 모두 본다.
        byPattern(registered);
        if (!bundle.built()) {
            return new RouteTable(RouteTable.routesOf(registered, locales), locales);
        }
        List<FrontendRoute> routes = manifest.routes();
        RouteTable table = new RouteTable(routes, locales);
        // 코어가 내놓는 주소(/privacy)의 라우트가 프론트에 아직 없으면 그 제공자는 비교하지 않는다.
        List<PublicPageProvider> routed = table.routed(registered);
        if (routed.size() < registered.size()) {
            log.info("프론트의 라우트 목록에 없어 쓰지 않는 코어 제공 주소가 있습니다: {}", registered.stream()
                    .filter(provider -> !routed.contains(provider))
                    .flatMap(provider -> provider.patterns()
                            .stream())
                    .toList());
        }
        List<String> mismatches = table.mismatches(byPattern(routed));
        if (!mismatches.isEmpty()) {
            throw new IllegalStateException("프론트의 라우트 목록과 PublicPageProvider가 어긋납니다:\n  "
                    + String.join("\n  ", mismatches));
        }
        return table;
    }

    @Bean
    Sitemap sitemap(ObjectProvider<PublicPageProvider> providers, RouteTable routes, KaslLocales locales,
            KaslProperties properties, Clock clock) {
        return new Sitemap(routes.routed(providers.orderedStream()
                .toList()), routes, locales, baseUrl(properties), clock,
                properties.seo()
                        .sitemapCacheTtl());
    }

    /** RSS 피드. 기능이 {@link RssFeedProvider} 빈을 두면 그 목록 주소 + {@code /rss.xml}로 나간다. */
    @Bean
    RssFeeds rssFeeds(ObjectProvider<RssFeedProvider> providers, RouteTable routes, KaslLocales locales,
            KaslProperties properties) {
        return new RssFeeds(providers.orderedStream()
                .toList(), routes, locales, baseUrl(properties));
    }

    @Bean
    FirstHtml firstHtml(FrontendBundle bundle, RouteTable routes, KaslLocales locales, Settings settings,
            MessageSource messages, JsonMapper jsonMapper, KaslProperties properties,
            ObjectProvider<LayoutDataProvider> layoutData, RssFeeds feeds, ObjectProvider<AdminThemes> adminThemes,
            ObjectProvider<PolicyDocuments> policies,
            ObjectProvider<PolicyFacts> policyFacts) {
        return new FirstHtml(bundle, routes, locales, settings, messages, jsonMapper, baseUrl(properties),
                adminPath(properties), indexing(properties), layoutData.orderedStream()
                        .toList(),
                feeds, adminThemes.getIfAvailable(), ShareImages.of(properties.seo()
                        .shareImage(), locales, bundle),
                () -> policies.stream()
                        .allMatch(PolicyDocuments::hasTermsPage),
                () -> policyFacts.stream()
                        .anyMatch(facts -> PolicyTemplates.signupClosedToVisitors(facts.current())));
    }

    @Bean
    PublicPageHandler publicPageHandler(FrontendBundle bundle, RouteTable routes,
            ObjectProvider<PublicPageProvider> providers, FirstHtml firstHtml, Sitemap sitemap, RssFeeds feeds,
            KaslLocales locales,
            AiCrawlerSync aiCrawlers, Redirects redirects, ProblemResponseWriter problems,
            KaslProperties properties, ObjectProvider<AdminThemes> adminThemes, RateLimiter rateLimiter,
            ClientIpResolver clientIpResolver, ObjectProvider<PopupZone> popupZone,
            ObjectProvider<PrivacyRequestPublicController> privacyRequests) {
        String adminPath = adminPath(properties);
        if (adminPath != null) {
            // 관리자 주소가 공개 라우트·정적 파일·코어의 주소를 가리거나 그것에 가려지면 시작하지 않는다.
            AdminPathConflicts.require(adminPath, routes, locales, bundle);
        }
        Map<String, PublicPageProvider> byPattern = byPattern(routes.routed(providers.orderedStream()
                .toList()));
        // 사이트가 첫 화면의 제공자를 두지 않았으면 기본 첫 화면의 팝업존 공지를 코어가 첫 HTML에 싣는다.
        popupZone.ifAvailable(
                zone -> byPattern.putIfAbsent(DefaultHomePublicPages.PATH, new DefaultHomePublicPages(zone)));
        privacyRequests.ifAvailable(controller -> byPattern.putIfAbsent(PrivacyRequestPublicPages.PATH,
                new PrivacyRequestPublicPages(controller)));
        return new PublicPageHandler(bundle, routes, byPattern, firstHtml, sitemap, feeds, locales, aiCrawlers,
                redirects, problems, baseUrl(properties),
                adminPath(properties), indexing(properties), adminThemes.getIfAvailable(),
                publicPageLimits(properties, rateLimiter, clientIpResolver));
    }

    /**
     * 첫 HTML과 RSS의 횟수 제한. 값은 공개 API와 같고 몫은 따로다. 횟수 제한을 끈 개발 환경에서는 없다(운영 환경에서는 끌 수 없다:
     * {@link KaslSecurityAutoConfiguration}).
     */
    private static @Nullable PublicPageLimits publicPageLimits(KaslProperties properties, RateLimiter rateLimiter,
            ClientIpResolver clientIpResolver) {
        KaslProperties.RateLimit rateLimit = properties.security()
                .rateLimit();
        if (!rateLimit.enabled()) {
            return null;
        }
        return new PublicPageLimits(rateLimiter, clientIpResolver,
                RateLimitPolicy.of("public-page", rateLimit.publicApiLimit(), rateLimit.publicApiWindow()),
                KaslSecurityAutoConfiguration.searchPolicy(rateLimit));
    }

    /**
     * 컨트롤러가 맡지 않은 모든 주소를 {@link PublicPageHandler}로 보낸다.
     */
    @Bean
    SimpleUrlHandlerMapping publicPageHandlerMapping(PublicPageHandler handler) {
        return new SimpleUrlHandlerMapping(Map.of("/**", handler), HANDLER_ORDER);
    }

    /** 관리자 화면 주소. 개발 환경에서 적지 않았으면 {@code /kasl-admin}이다. IP 접근 제어의 필터도 같은 값을 쓴다. */
    static @Nullable String adminPath(KaslProperties properties) {
        String configured = properties.admin()
                .path();
        if (configured != null) {
            return configured;
        }
        return properties.environment() == KaslEnvironment.PRODUCTION ? null : "/kasl-admin";
    }

    private static Map<String, PublicPageProvider> byPattern(List<PublicPageProvider> providers) {
        Map<String, PublicPageProvider> byPattern = new LinkedHashMap<>();
        for (PublicPageProvider provider : providers) {
            for (String pattern : provider.patterns()) {
                if (!pattern.startsWith("/") || (pattern.length() > 1 && pattern.endsWith("/"))) {
                    throw new IllegalStateException("PublicPageProvider의 주소 패턴은 /로 시작하고 /로 끝나지 않아야 합니다: " + pattern);
                }
                PublicPageProvider existing = byPattern.put(pattern, provider);
                if (existing != null) {
                    throw new IllegalStateException("같은 주소 패턴을 두 PublicPageProvider가 담당하고 있습니다: " + pattern);
                }
            }
        }
        return byPattern;
    }
}
