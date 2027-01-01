package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.files.OgImage;
import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.web.InitialData;
import dev.isaacwell.kasl.web.LayoutDataProvider;
import dev.isaacwell.kasl.web.PageBody;
import dev.isaacwell.kasl.web.PageKind;
import dev.isaacwell.kasl.web.PageLink;
import dev.isaacwell.kasl.web.PageMeta;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageRequest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.web.util.UriUtils;
import tools.jackson.databind.json.JsonMapper;

/**
 * 코어의 첫 HTML 템플릿. 프론트 빌드의 진입 HTML에서 자리 표시를 채워 주소마다의 첫 HTML을 만든다.
 *
 * <table>
 * <caption>자리 표시와 들어가는 것</caption>
 * <tr>
 * <th>{@code <html lang>}</th>
 * <td>주소의 언어(BCP 47)</td>
 * </tr>
 * <tr>
 * <th>{@code <!--kasl:head-->}</th>
 * <td>{@code <title>}("제목 - 사이트명"), 설명, robots, canonical, hreflang, og, 소유 확인 메타, JSON-LD</td>
 * </tr>
 * <tr>
 * <th>{@code <!--kasl:body-->}</th>
 * <td>{@code <div data-kasl-ssr>} 안에 {@code
 *
<h1>}, 날짜, 본문 HTML, 링크 목록</td>
 * </tr>
 * <tr>
 * <th>{@code <!--kasl:data-->}</th>
 * <td>{@code <script type="application/json" id="kasl-data">{"queries":[{"url","data"}]}</script>}</td>
 * </tr>
 * </table>
 *
 * <p>
 * <b>DB에서 온 값은 모두 이 클래스 안에서 이스케이프한다</b>({@link HtmlEscape}). 예외는 본문 HTML 하나로, 정화된 저장본을 출력 함수가 바꾼 값이라 그대로 넣는다. 방문자가
 * 누구든(로그인한 관리자 포함) 같은 주소의 첫 HTML은 같다.
 */
public final class FirstHtml {

    /** 서버가 404로 응답한 주소임을 화면에 알리는 메타의 이름. 화면의 {@code useServedNotFound}가 읽는다. */
    private static final String NOT_FOUND_META = "kasl-not-found";

    /**
     * 사이트 이름을 화면에 넘기는 메타의 이름. 서버가 채운 모든 첫 HTML(공개 주소, 404 HTML 템플릿, 관리자 화면)에 있고 이름이 비었으면 값이 빈 글자다. 화면은 이 태그가 있으면 그 값으로
     * 제목을 짓고, 없으면(서버가 채우지 않은 HTML) 빌드에 든 이름을 쓴다. {@code og:site_name}은 공유용이라 이름이 있을 때 공개 주소에만 넣는다.
     */
    public static final String SITE_NAME_META = "kasl-site-name";

    /**
     * 다른 언어의 사이트 이름을 공개 화면에 넘기는 메타의 이름 앞부분. 뒤에 언어 코드를 붙인다({@code kasl-site-name-en}). 언어를 둘 이상 켠 사이트의 공개 주소와 404 HTML
     * 템플릿에 있다. 값은 그 언어의 첫 HTML에 넣을 이름과 같다({@link #siteName}). 방문자가 화면에서 언어를 바꾸면 화면이 이 이름을 쓴다.
     */
    public static final String LOCALE_SITE_NAME_META = SITE_NAME_META + "-";

    /** 관리자 로고의 주소를 화면에 넘기는 메타의 이름. 로고가 없으면 없다. */
    public static final String ADMIN_LOGO_META = "kasl-admin-logo";

    /** 관리자 로고의 대체 텍스트를 넘기는 메타의 이름. */
    public static final String ADMIN_LOGO_ALT_META = "kasl-admin-logo-alt";

    /** 이용약관 페이지가 없는 사이트임을 공개 화면에 알리는 메타의 이름. 화면이 푸터와 사이트맵에서 이용약관 링크를 뺀다. */
    public static final String NO_TERMS_META = "kasl-no-terms";

    /**
     * 방문자의 회원 가입을 받지 않는 사이트(가입을 닫았거나 초대로만 받는다)임을 공개 화면에 알리는 메타의 이름. 미리 만든 HTML의 회원 가입 링크를 공개 화면의 스타일이 이 메타로 숨기고, 화면은 이은
     * 뒤에 링크를 뺀다.
     */
    public static final String NO_SIGNUP_META = "kasl-no-signup";

    /** 이용약관 페이지의 주소(언어 접두어 제외). 프론트의 {@code TERMS_PATH}와 같다. */
    private static final String TERMS_PATH = "/terms";

    private static final Pattern HTML_LANG = Pattern.compile("<html\\s+lang=\"[^\"]*\"");

    private static final String SCHEMA_ORG = "https://schema.org";

    private static final int DESCRIPTION_LENGTH = 160;

    private final FrontendBundle bundle;

    private final RouteTable routes;

    private final KaslLocales locales;

    private final Settings settings;

    private final MessageSource messages;

    private final JsonMapper jsonMapper;

    private final String baseUrl;

    private final @Nullable String adminPath;

    private final boolean indexing;

    private final List<LayoutDataProvider> layoutData;

    private final RssFeeds feeds;

    private final @Nullable AdminThemes adminThemes;

    private final ShareImages shareImages;

    private final BooleanSupplier termsPage;

    /** 이용약관 페이지가 있는 것을 확인했다. 대부분의 사이트가 그러므로 페이지마다 다시 묻지 않는다. */
    private volatile boolean termsPageSeen;

    private final BooleanSupplier signupClosed;

    /** 방문자의 회원 가입을 받지 않는지. 앱의 설정 파일이 정하는 값이라 한 번만 묻는다. 묻기 전에는 {@code null}이다. */
    private volatile @Nullable Boolean signupHidden;

    /**
     * @param bundle
     *            프론트 빌드 산출물
     * @param routes
     *            라우트 표
     * @param locales
     *            켠 언어
     * @param settings
     *            설정 저장소(사이트 이름, 소유 확인 값)
     * @param messages
     *            문구 사전
     * @param jsonMapper
     *            API 응답과 같은 JSON 변환기. 초기 데이터가 공개 API의 응답과 글자까지 같은 모양이 된다
     * @param baseUrl
     *            사이트 주소(끝의 빗금 없이)
     * @param adminPath
     *            관리자 화면의 주소
     * @param indexing
     *            검색엔진 색인을 받는지
     * @param layoutData
     *            모든 공개 페이지에 함께 싣는 초기 데이터의 제공자
     * @param feeds
     *            RSS 피드(그 기능의 공개 화면에 피드 링크를 넣는다)
     * @param adminThemes
     *            관리자 화면의 로고와 대표 색. 없으면 관리자 화면은 기본 모양이다
     * @param shareImages
     *            자기 이미지가 없는 화면에 쓸 사이트의 기본 공유 그림
     * @param termsPage
     *            이용약관 페이지가 있는지(만들 수 있거나 시행 중인 버전이 있다)
     * @param signupClosed
     *            회원 모듈이 있지만 방문자의 회원 가입을 받지 않는지(가입을 닫았거나 초대로만 받는다)
     */
    public FirstHtml(FrontendBundle bundle, RouteTable routes, KaslLocales locales, Settings settings,
            MessageSource messages, JsonMapper jsonMapper, String baseUrl, @Nullable String adminPath,
            boolean indexing, List<LayoutDataProvider> layoutData, RssFeeds feeds,
            @Nullable AdminThemes adminThemes, ShareImages shareImages, BooleanSupplier termsPage,
            BooleanSupplier signupClosed) {
        this.bundle = bundle;
        this.routes = routes;
        this.locales = locales;
        this.settings = settings;
        this.messages = messages;
        this.jsonMapper = jsonMapper;
        this.baseUrl = baseUrl;
        this.adminPath = adminPath;
        this.indexing = indexing;
        this.layoutData = List.copyOf(layoutData);
        this.feeds = feeds;
        this.adminThemes = adminThemes;
        this.shareImages = shareImages;
        this.termsPage = termsPage;
        this.signupClosed = signupClosed;
    }

    /**
     * 공개 주소의 첫 HTML.
     *
     * @param match
     *            주소에 맞은 라우트
     * @param request
     *            제공자에 넘긴 요청
     * @param page
     *            제공자가 돌려준 데이터. 제공자가 없는 고정 페이지는 {@code null}
     */
    public String page(RouteTable.Match match, PublicPageRequest request, @Nullable PublicPage page) {
        FrontendRoute route = match.route();
        Locale locale = match.locale();
        PageMeta meta = page == null ? PageMeta.ofRoute() : page.meta();
        PageBody body = page == null ? null : page.body();
        String siteName = siteName(locale);
        String pageTitle = pageTitle(meta, match, request);
        String description = description(meta, route, body);
        String path = concretePath(match);
        String canonical = baseUrl + path + (request.pageNumber() > 1 ? "?page=" + request.pageNumber() : "");

        Head head = new Head();
        head.title(fullTitle(pageTitle, siteName));
        publicMeta(head, locale, siteName);
        if (description != null) {
            head.meta("description", description);
        }
        if (!indexing) {
            head.meta("robots", "noindex");
        } else if (meta.noindex() || route.noindex()) {
            head.meta("robots", "noindex, follow");
        }
        head.link("canonical", canonical, null);
        alternates(head, match, meta);
        for (RssFeeds.Link feed : feeds.links(match)) {
            head.feed(feed.title(), feed.href());
        }
        head.property("og:type", meta.kind() == PageKind.ARTICLE ? "article" : "website");
        head.property("og:title", pageTitle == null ? siteName : pageTitle);
        if (description != null) {
            head.property("og:description", description);
        }
        head.property("og:url", canonical);
        if (!siteName.isEmpty()) {
            head.property("og:site_name", siteName);
        }
        OgImage image = meta.image() != null ? meta.image() : shareImages.image(locale);
        if (image != null) {
            head.property("og:image", absolute(image.url()));
            head.property("og:image:width", Integer.toString(image.width()));
            head.property("og:image:height", Integer.toString(image.height()));
            if (!image.alt()
                    .isEmpty()) {
                head.property("og:image:alt", image.alt());
            }
        }
        head.meta("twitter:card", image == null ? "summary" : "summary_large_image");
        boolean home = match.basePattern()
                .equals("/");
        if (home) {
            verification(head);
        }
        for (Map<String, Object> object : jsonLd(match, meta, pageTitle, description, siteName, canonical, home)) {
            head.jsonLd(jsonMapper.writeValueAsString(object));
        }

        String template;
        String file = route.file();
        if (route.prerender() && file != null) {
            template = bundle.prerendered(file);
        } else {
            template = replaceOnce(bundle.publicTemplate(), FrontendBundle.BODY_MARK,
                    body == null ? "" : body(body, locale));
        }
        List<InitialData> initialData = new ArrayList<>(page == null ? List.of() : page.initialData());
        initialData.addAll(layoutData(request));
        return fill(template, locale, page == null ? Set.of() : page.flags(), head.toString(), data(initialData));
    }

    /**
     * 없는 주소(없는 글, 공개가 아닌 글 포함)의 첫 HTML. 응답의 상태 코드는 404다. 색인되지 않게 {@code noindex}를 넣는다. 메뉴에 있는데 아직 내용이 없는 페이지이면 화면의 404와
     * 같이 "준비 중"이라고 알린다. 라우트에 있지만 이 사이트가 제공하지 않는 화면이 회원 로그인을 요구하지 않고 없는 페이지로 표시할 수 있게 {@link #NOT_FOUND_META}를 넣는다.
     *
     * @param path
     *            컨텍스트 경로를 뺀 요청 경로(인코딩된 그대로)
     */
    public String notFound(Locale locale, String path) {
        boolean pending = inMenu(locale, path);
        String title = message(pending ? "kasl.web.not-found.pending-title" : "kasl.web.not-found.title", locale);
        Head head = new Head();
        String siteName = siteName(locale);
        head.title(fullTitle(title, siteName));
        publicMeta(head, locale, siteName);
        head.meta("robots", "noindex");
        head.meta(NOT_FOUND_META, "true");
        String body = "<div data-kasl-ssr><h1>" + HtmlEscape.html(title) + "</h1><p>"
                + HtmlEscape.html(message(pending ? "kasl.web.not-found.pending" : "kasl.web.not-found.body", locale))
                + "</p><p><a href=\""
                + HtmlEscape.html(RouteTable.localized("/", locales.pathPrefix(locale))) + "\">"
                + HtmlEscape.html(message("kasl.web.not-found.home", locale)) + "</a></p></div>";
        // 404 HTML 템플릿에도 레이아웃이 그려진다: 레이아웃의 초기 데이터를 같이 싣는다.
        PublicPageRequest request = new PublicPageRequest("", Map.of(), locale, locale.equals(locales.defaultLocale()),
                Map.of());
        return fill(replaceOnce(bundle.publicTemplate(), FrontendBundle.BODY_MARK, body), locale, Set.of(),
                head.toString(),
                data(layoutData(request)));
    }

    /** 푸터에 이용약관 링크가 있는데 그 페이지가 없는 사이트인지. */
    private boolean lacksTerms() {
        if (termsPageSeen || !bundle.menuPaths()
                .contains(TERMS_PATH)) {
            return false;
        }
        termsPageSeen = termsPage.getAsBoolean();
        return !termsPageSeen;
    }

    private boolean hidesSignup() {
        Boolean hidden = signupHidden;
        if (hidden == null) {
            hidden = signupClosed.getAsBoolean();
            signupHidden = hidden;
        }
        return hidden;
    }

    private void publicMeta(Head head, Locale locale, String siteName) {
        head.meta(SITE_NAME_META, siteName);
        for (Locale other : locales.locales()) {
            if (!other.equals(locale)) {
                head.meta(LOCALE_SITE_NAME_META + other.toLanguageTag(), siteName(other));
            }
        }
        if (hidesSignup()) {
            head.meta(NO_SIGNUP_META, "true");
        }
        if (lacksTerms()) {
            head.meta(NO_TERMS_META, "true");
        }
    }

    /** 메뉴(주 메뉴와 푸터 링크)에 있는 페이지의 주소인지. 프론트의 {@code useInSiteMenu}와 같다. */
    private boolean inMenu(Locale locale, String path) {
        String prefix = locales.pathPrefix(locale);
        return bundle.menuPaths()
                .stream()
                .filter(menuPath -> !menuPath.equals(TERMS_PATH) || !lacksTerms())
                .anyMatch(menuPath -> RouteTable.localized(menuPath, prefix)
                        .equals(path));
    }

    /**
     * 횟수 제한을 넘은 페이지 요청에 보이는 HTML. 화면의 템플릿, 스크립트, 스타일을 쓰지 않아 이것만으로 읽힌다. 색도 정하지 않는다(브라우저의 기본 대비와 사용자의 색 설정을 따른다).
     *
     * @param retryAfterSeconds
     *            다시 시도할 수 있을 때까지 남은 시간(초)
     */
    public String tooManyRequests(Locale locale, long retryAfterSeconds) {
        String title = HtmlEscape.html(message("kasl.web.rate-limited.title", locale));
        String key = "kasl.web.rate-limited.body";
        String body = messages.getMessage(key, new Object[]{retryAfterSeconds}, key, locale);
        return "<!doctype html><html lang=\"" + HtmlEscape.html(locale.toLanguageTag())
                + "\"><head><meta charset=\"utf-8\"><meta name=\"robots\" content=\"noindex\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><title>" + title
                + "</title></head><body><main><h1>" + title + "</h1><p>" + HtmlEscape.html(body == null ? key : body)
                + "</p></main></body></html>";
    }

    /**
     * 관리자 화면의 진입 HTML. 관리자 주소는 빌드에 넣지 않고 여기서 메타로 넣는다. 관리자 화면 번들이 없으면 {@code null}.
     */
    public @Nullable String admin() {
        String template = bundle.adminTemplate();
        if (template == null || adminPath == null) {
            return null;
        }
        Locale locale = KaslLocales.ADMIN_LOCALE;
        Head head = new Head();
        String siteName = siteName(locale);
        head.title(fullTitle(message("kasl.web.admin.title", locale), siteName));
        head.meta(SITE_NAME_META, siteName);
        head.meta("robots", "noindex");
        head.meta("kasl-admin-base", adminPath);
        AdminThemes themes = adminThemes;
        if (themes != null) {
            // 고른 대표 색은 관리자 주소의 테마 스타일로 잇는다(인라인 스타일은 CSP가 막는다). 첫 화면부터 그 색이다
            if (themes.customized()) {
                head.link("stylesheet", adminPath + "/" + AdminThemes.STYLESHEET + "?v=" + themes.stylesheetVersion(),
                        null);
            }
            themes.logo()
                    .ifPresent(logo -> {
                        head.meta(ADMIN_LOGO_META, logo.url());
                        head.meta(ADMIN_LOGO_ALT_META, logo.alt());
                    });
        }
        return replaceOnce(template, FrontendBundle.HEAD_MARK, head.toString());
    }

    /**
     * 그 언어의 사이트 이름. 그 언어의 이름을 정하지 않았으면 기본 언어의 이름이고, 그것도 없으면 빈 글자다.
     */
    public String siteName(Locale locale) {
        return settings.get(SiteSettings.SITE_NAME, locale.toLanguageTag())
                .strip();
    }

    /** "페이지 제목 - 사이트명". 프론트의 {@code formatTitle}과 같아야 한다. */
    static String fullTitle(@Nullable String pageTitle, String siteName) {
        if (pageTitle == null || pageTitle.isBlank()) {
            return siteName;
        }
        return siteName.isEmpty() ? pageTitle : pageTitle + " - " + siteName;
    }

    private @Nullable String pageTitle(PageMeta meta, RouteTable.Match match, PublicPageRequest request) {
        String title = meta.title();
        if (title == null) {
            title = match.route()
                    .title();
        }
        String search = SearchPattern.forTitle(meta.searchQuery())
                .orElse(null);
        if (title != null && search != null) {
            // 검색어마다 제목이 달라야 한다(KWCAG 6.4.2). 검색 결과도 2쪽부터 쪽 번호를 붙인다.
            int pageNumber = request.pageNumber();
            return pageNumber > 1
                    ? messages.getMessage("kasl.web.title.search-page", new Object[]{search, title, pageNumber}, title,
                            match.locale())
                    : messages.getMessage("kasl.web.title.search", new Object[]{search, title}, title, match.locale());
        }
        if (title != null && (meta.paged() || match.params()
                .isEmpty()) && request.pageNumber() > 1) {
            // 쪽 번호가 다른 목록은 제목도 달라야 한다 (KWCAG 6.4.2). 자리 값이 있는 주소는 목록이라고 알린 것만.
            return messages.getMessage("kasl.web.title.page", new Object[]{title, request.pageNumber()}, title,
                    match.locale());
        }
        return title;
    }

    private static @Nullable String description(PageMeta meta, FrontendRoute route, @Nullable PageBody body) {
        String description = meta.description();
        if (description == null) {
            description = route.description();
        }
        if (description == null && body != null && body.html() != null) {
            // 본문 안의 목차(<nav>, 처리방침)는 설명이 아니다
            Document fragment = Jsoup.parseBodyFragment(body.html().value());
            fragment.select("nav")
                    .remove();
            description = fragment.text();
        }
        if (description == null || description.isBlank()) {
            return null;
        }
        String collapsed = description.strip()
                .replaceAll("\\s+", " ");
        if (collapsed.length() <= DESCRIPTION_LENGTH) {
            return collapsed;
        }
        int end = Character.isHighSurrogate(collapsed.charAt(DESCRIPTION_LENGTH - 1))
                ? DESCRIPTION_LENGTH - 1
                : DESCRIPTION_LENGTH;
        return collapsed.substring(0, end)
                .stripTrailing() + "…";
    }

    /** 패턴의 자리 값을 채운 실제 주소(언어 접두어 포함, 쿼리 제외). 요청의 글자를 그대로 쓰지 않고 다시 만든다. */
    private String concretePath(RouteTable.Match match) {
        StringBuilder path = new StringBuilder();
        for (String segment : match.route()
                .pattern()
                .split("/", -1)) {
            if (segment.isEmpty()) {
                continue;
            }
            path.append('/');
            if (segment.equals("*")) {
                path.append(encodePath(match.params()
                        .getOrDefault("*", "")));
            } else if (segment.startsWith(":")) {
                path.append(encodeSegment(match.params()
                        .getOrDefault(segment.substring(1), "")));
            } else {
                path.append(segment);
            }
        }
        return path.isEmpty() ? "/" : path.toString();
    }

    private static String encodeSegment(String value) {
        return UriUtils.encodePathSegment(value, StandardCharsets.UTF_8);
    }

    private static String encodePath(String value) {
        return UriUtils.encodePath(value, StandardCharsets.UTF_8);
    }

    private void alternates(Head head, RouteTable.Match match, PageMeta meta) {
        if (locales.locales()
                .size() < 2) {
            return;
        }
        Map<Locale, String> paths = new LinkedHashMap<>();
        if (match.params()
                .isEmpty()) {
            // 자리 값이 없는 주소(목록, 고정 페이지)는 그 라우트가 있는 언어 전부가 서로의 대체 주소다.
            for (Locale locale : locales.locales()) {
                routes.find(match.basePattern(), locale)
                        .ifPresent(entry -> paths.put(locale, entry.route()
                                .pattern()));
            }
        } else {
            paths.put(match.locale(), concretePath(match));
            for (Map.Entry<String, String> alternate : meta.alternates()
                    .entrySet()) {
                // 라우트가 그 언어로 제공하지 않으면(프론트의 locales) 번역이 있어도 대체 주소로 알리지 않는다.
                locales.find(alternate.getKey())
                        .filter(locale -> routes.find(match.basePattern(), locale)
                                .isPresent())
                        .ifPresent(locale -> paths.putIfAbsent(locale,
                                RouteTable.localized(alternate.getValue(), locales.pathPrefix(locale))));
            }
        }
        if (paths.size() < 2) {
            return;
        }
        for (Map.Entry<Locale, String> entry : paths.entrySet()) {
            head.link("alternate", baseUrl + entry.getValue(), entry.getKey()
                    .toLanguageTag());
        }
        String defaultPath = paths.get(locales.defaultLocale());
        if (defaultPath != null) {
            head.link("alternate", baseUrl + defaultPath, "x-default");
        }
    }

    private void verification(Head head) {
        String google = settings.get(SiteSettings.GOOGLE_SITE_VERIFICATION);
        if (!google.isBlank()) {
            head.meta("google-site-verification", google);
        }
        String naver = settings.get(SiteSettings.NAVER_SITE_VERIFICATION);
        if (!naver.isBlank()) {
            head.meta("naver-site-verification", naver);
        }
    }

    private List<Map<String, Object>> jsonLd(RouteTable.Match match, PageMeta meta, @Nullable String pageTitle,
            @Nullable String description, String siteName, String canonical, boolean home) {
        List<Map<String, Object>> objects = new ArrayList<>();
        Locale locale = match.locale();
        String homeUrl = baseUrl + RouteTable.localized("/", locales.pathPrefix(locale));
        if (home) {
            if (!siteName.isEmpty()) {
                Map<String, Object> organization = object("Organization");
                organization.put("name", siteName);
                organization.put("url", homeUrl);
                objects.add(organization);
                Map<String, Object> webSite = object("WebSite");
                webSite.put("name", siteName);
                webSite.put("url", homeUrl);
                webSite.put("inLanguage", locale.toLanguageTag());
                objects.add(webSite);
            }
        } else if (pageTitle != null) {
            List<Map<String, Object>> items = new ArrayList<>();
            String homeName = siteName.isEmpty() ? message("kasl.web.breadcrumb.home", locale) : siteName;
            items.add(crumb(1, homeName, homeUrl));
            for (PageLink crumb : meta.breadcrumbs()) {
                items.add(crumb(items.size() + 1, crumb.text(),
                        baseUrl + RouteTable.localized(crumb.href(), locales.pathPrefix(locale))));
            }
            items.add(crumb(items.size() + 1, pageTitle, canonical));
            Map<String, Object> breadcrumbs = object("BreadcrumbList");
            breadcrumbs.put("itemListElement", items);
            objects.add(breadcrumbs);
        }
        if (meta.kind() == PageKind.ARTICLE && pageTitle != null) {
            Map<String, Object> article = object("Article");
            article.put("headline", pageTitle);
            if (description != null) {
                article.put("description", description);
            }
            Instant published = meta.publishedAt();
            if (published != null) {
                article.put("datePublished", published.toString());
            }
            Instant modified = meta.modifiedAt();
            if (modified != null) {
                article.put("dateModified", modified.toString());
            }
            OgImage image = meta.image();
            if (image != null) {
                article.put("image", List.of(absolute(image.url())));
            }
            article.put("inLanguage", locale.toLanguageTag());
            article.put("mainEntityOfPage", canonical);
            if (!siteName.isEmpty()) {
                Map<String, Object> publisher = new LinkedHashMap<>();
                publisher.put("@type", "Organization");
                publisher.put("name", siteName);
                article.put("publisher", publisher);
            }
            objects.add(article);
        }
        for (Map<String, Object> extra : meta.jsonLd()) {
            Map<String, Object> copy = new LinkedHashMap<>();
            copy.put("@context", SCHEMA_ORG);
            copy.putAll(extra);
            objects.add(copy);
        }
        return objects;
    }

    private static Map<String, Object> object(String type) {
        Map<String, Object> object = new LinkedHashMap<>();
        object.put("@context", SCHEMA_ORG);
        object.put("@type", type);
        return object;
    }

    private static Map<String, Object> crumb(int position, String name, String url) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("@type", "ListItem");
        item.put("position", position);
        item.put("name", name);
        item.put("item", url);
        return item;
    }

    private String body(PageBody body, Locale locale) {
        StringBuilder html = new StringBuilder("<div data-kasl-ssr><h1");
        String titleLang = body.titleLang();
        if (titleLang != null && !titleLang.isBlank() && !titleLang.equalsIgnoreCase(locale.toLanguageTag())) {
            // 기본 언어로 대신한 제목(게시판 이름 등)은 그 언어를 알린다 (WCAG 3.1.2)
            html.append(" lang=\"")
                    .append(HtmlEscape.html(titleLang))
                    .append('"');
        }
        html.append('>')
                .append(HtmlEscape.html(body.title()))
                .append("</h1>");
        Instant date = body.date();
        if (date != null) {
            html.append("<time datetime=\"")
                    .append(HtmlEscape.html(date.toString()))
                    .append("\">")
                    .append(HtmlEscape.html(KstTime.toDate(date)
                            .toString()))
                    .append("</time>");
        }
        RenderedHtml content = body.html();
        if (content != null) {
            // 코어가 정화한 출력본만 이 타입으로 오므로 이스케이프하지 않는다
            html.append(content.value());
        }
        for (String text : body.texts()) {
            html.append("<p>")
                    .append(HtmlEscape.html(text))
                    .append("</p>");
        }
        if (!body.links()
                .isEmpty()) {
            String prefix = locales.pathPrefix(locale);
            html.append("<ul>");
            for (PageLink link : body.links()) {
                html.append("<li><a href=\"")
                        .append(HtmlEscape.html(RouteTable.localized(link.href(), prefix)))
                        .append("\">")
                        .append(HtmlEscape.html(link.text()))
                        .append("</a></li>");
            }
            html.append("</ul>");
        }
        return html.append("</div>")
                .toString();
    }

    /**
     * 모든 공개 페이지에 함께 싣는 초기 데이터. 페이지의 제공자가 이미 실은 주소와 겹치면 화면에서는 뒤의 것이 이긴다(같은 API의 응답이라 내용이 같다).
     */
    private List<InitialData> layoutData(PublicPageRequest request) {
        List<InitialData> data = new ArrayList<>();
        for (LayoutDataProvider provider : layoutData) {
            data.addAll(provider.layoutData(request));
        }
        return data;
    }

    private String data(List<InitialData> initialData) {
        if (initialData.isEmpty()) {
            return "";
        }
        List<Map<String, Object>> queries = new ArrayList<>();
        for (InitialData entry : initialData) {
            Map<String, Object> query = new LinkedHashMap<>();
            query.put("url", entry.url());
            query.put("data", entry.data());
            queries.add(query);
        }
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("queries", queries);
        return "<script type=\"application/json\" id=\"kasl-data\">"
                + HtmlEscape.jsonForScript(jsonMapper.writeValueAsString(root)) + "</script>";
    }

    /**
     * @param flags
     *            {@code <html>}에 넣을 표시. 없으면 속성 자체를 넣지 않는다
     */
    private static String fill(String template, Locale locale, Set<String> flags, String head, String data) {
        Matcher lang = HTML_LANG.matcher(template);
        String withLang = lang.find()
                ? template.substring(0, lang.start()) + "<html lang=\"" + HtmlEscape.html(locale.toLanguageTag())
                        + "\"" + (flags.isEmpty()
                                ? ""
                                : " data-kasl-page-flags=\"" + HtmlEscape.html(String.join(" ", flags)) + "\"")
                        + template.substring(lang.end())
                : template;
        return replaceOnce(replaceOnce(withLang, FrontendBundle.HEAD_MARK, head), FrontendBundle.DATA_MARK, data);
    }

    /** 정규식을 쓰지 않는 한 번 바꾸기. 넣는 값에 {@code $}나 역슬래시가 있어도 그대로 들어간다. */
    private static String replaceOnce(String text, String mark, String value) {
        int index = text.indexOf(mark);
        if (index < 0) {
            return text;
        }
        return text.substring(0, index) + value + text.substring(index + mark.length());
    }

    private String absolute(String url) {
        return url.startsWith("/") && !url.startsWith("//") ? baseUrl + url : url;
    }

    private String message(String key, Locale locale) {
        String text = messages.getMessage(key, null, key, locale);
        return text == null ? key : text;
    }

    /** {@code <head>}에 넣을 태그를 모은다. 값은 모두 여기서 이스케이프한다. */
    private static final class Head {

        private static final String INDENT = "\n    ";

        private final StringBuilder html = new StringBuilder();

        void title(String title) {
            html.append("<title>")
                    .append(HtmlEscape.html(title))
                    .append("</title>");
        }

        void meta(String name, String content) {
            html.append(INDENT)
                    .append("<meta name=\"")
                    .append(HtmlEscape.html(name))
                    .append("\" content=\"")
                    .append(HtmlEscape.html(content))
                    .append("\" />");
        }

        void property(String property, String content) {
            html.append(INDENT)
                    .append("<meta property=\"")
                    .append(HtmlEscape.html(property))
                    .append("\" content=\"")
                    .append(HtmlEscape.html(content))
                    .append("\" />");
        }

        void link(String rel, String href, @Nullable String hreflang) {
            html.append(INDENT)
                    .append("<link rel=\"")
                    .append(HtmlEscape.html(rel))
                    .append('"');
            if (hreflang != null) {
                html.append(" hreflang=\"")
                        .append(HtmlEscape.html(hreflang))
                        .append('"');
            }
            html.append(" href=\"")
                    .append(HtmlEscape.html(href))
                    .append("\" />");
        }

        /** RSS 피드 알림(피드 리더의 자동 찾기). */
        void feed(String title, String href) {
            html.append(INDENT)
                    .append("<link rel=\"alternate\" type=\"application/rss+xml\" title=\"")
                    .append(HtmlEscape.html(title))
                    .append("\" href=\"")
                    .append(HtmlEscape.html(href))
                    .append("\" />");
        }

        void jsonLd(String json) {
            html.append(INDENT)
                    .append("<script type=\"application/ld+json\">")
                    .append(HtmlEscape.jsonForScript(json))
                    .append("</script>");
        }

        @Override
        public String toString() {
            return html.toString();
        }
    }
}
