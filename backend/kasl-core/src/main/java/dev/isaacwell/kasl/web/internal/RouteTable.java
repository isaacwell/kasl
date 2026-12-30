package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.web.PublicPageProvider;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.web.util.UriUtils;

/**
 * 공개 주소의 라우트 표. 프론트 빌드의 라우트 목록으로 주소를 풀어, 없는 주소의 404 판정과 담당 {@link PublicPageProvider} 찾기에 쓴다.
 *
 * <p>
 * 패턴의 문법은 프론트(React Router)와 같다: {@code /notices/:id}의 {@code :id}는 빗금이 없는 한 구간, 마지막의 {@code *}는 나머지 전부다. 글자 구간이 많은 패턴을
 * 먼저 본다({@code /notices/new}가 {@code /notices/:id}보다 먼저).
 */
public final class RouteTable {

    private static final String SPLAT = "*";

    private final List<Entry> entries;

    private final KaslLocales locales;

    /**
     * @param routes
     *            라우트 목록(언어마다 펼친 것)
     * @param locales
     *            켠 언어
     * @throws IllegalStateException
     *             라우트의 언어가 켠 언어가 아니거나 패턴이 그 언어의 접두어로 시작하지 않을 때
     */
    public RouteTable(List<FrontendRoute> routes, KaslLocales locales) {
        List<Entry> compiled = new ArrayList<>();
        for (FrontendRoute route : routes) {
            Locale locale = locales.find(route.locale())
                    .orElseThrow(() -> new IllegalStateException(
                            "라우트 목록에 사용하지 않는 언어가 있습니다: " + route.locale() + " " + route.pattern()));
            compiled.add(compile(route, locale, basePattern(route.pattern(), locales.pathPrefix(locale))));
        }
        compiled.sort(Comparator.comparingInt(Entry::rank)
                .reversed());
        this.entries = List.copyOf(compiled);
        this.locales = locales;
    }

    /**
     * 프론트 빌드 산출물이 없을 때(개발 환경, 사이트의 테스트)의 라우트 목록: 제공자의 패턴을 켠 언어마다 데이터 페이지로 펼친다.
     */
    public static List<FrontendRoute> routesOf(List<PublicPageProvider> providers, KaslLocales locales) {
        Set<String> patterns = new LinkedHashSet<>();
        for (PublicPageProvider provider : providers) {
            patterns.addAll(provider.patterns());
        }
        List<FrontendRoute> routes = new ArrayList<>();
        for (Locale locale : locales.locales()) {
            String prefix = locales.pathPrefix(locale);
            for (String pattern : patterns) {
                routes.add(new FrontendRoute(localized(pattern, prefix), locale.toLanguageTag(), false, null, null,
                        null, false));
            }
        }
        return routes;
    }

    /**
     * 언어 접두어를 붙인 주소. 프론트의 {@code localizedPath}와 같다: {@code ("/about", "/en")} → {@code /en/about},
     * {@code ("/", "/en")} → {@code /en}.
     */
    public static String localized(String path, String prefix) {
        String joined = prefix + (path.equals("/") ? "" : path);
        return joined.isEmpty() ? "/" : joined;
    }

    /**
     * 주소에 맞는 라우트. 없으면 빈 값(404).
     *
     * @param path
     *            컨텍스트 경로를 뺀 요청 경로(인코딩된 그대로)
     */
    public Optional<Match> match(String path) {
        for (Entry entry : entries) {
            Matcher matcher = entry.regex()
                    .matcher(path);
            if (!matcher.matches()) {
                continue;
            }
            Map<String, String> params = new LinkedHashMap<>();
            try {
                for (int index = 0; index < entry.names()
                        .size(); index++) {
                    params.put(entry.names()
                            .get(index), UriUtils.decode(matcher.group(index + 1), StandardCharsets.UTF_8));
                }
            } catch (IllegalArgumentException e) {
                // 깨진 퍼센트 인코딩: 없는 주소로 본다.
                return Optional.empty();
            }
            return Optional.of(new Match(entry.route(), entry.basePattern(), entry.locale(), params));
        }
        return Optional.empty();
    }

    /**
     * 그 언어로는 제공하지 않는 페이지의 주소인지 본다. 라우트 목록에는 라우트가 제공하는 언어의 줄만 있다(프론트의 {@code locales}). 주소의 언어로는 맞는 라우트가 없지만 다른 언어로는 같은
     * 주소(접두어만 다른)의 라우트가 있으면, 보낼 주소를 돌려준다: 기본 언어로 제공하면 기본 언어, 아니면 켠 언어의 순서로 처음 제공하는 언어의 주소다 (프론트의
     * {@code fallbackLocale}과 같다).
     *
     * @param path
     *            컨텍스트 경로를 뺀 요청 경로(인코딩된 그대로). {@link #match}가 빈 값을 돌려준 주소
     * @return 보낼 주소(인코딩된 그대로, 쿼리 없음)와 요청한 언어. 어느 언어로도 없는 주소면 빈 값
     */
    public Optional<Unavailable> unavailable(String path) {
        Locale requested = locales.fromPath(path);
        String rest = path.substring(locales.pathPrefix(requested)
                .length());
        if (rest.isEmpty()) {
            rest = "/";
        }
        List<Locale> order = new ArrayList<>();
        order.add(locales.defaultLocale());
        for (Locale locale : locales.locales()) {
            if (!order.contains(locale)) {
                order.add(locale);
            }
        }
        for (Locale locale : order) {
            if (locale.equals(requested)) {
                continue;
            }
            String candidate = localized(rest, locales.pathPrefix(locale));
            Optional<Match> found = match(candidate).filter(match -> match.locale()
                    .equals(locale));
            if (found.isPresent()) {
                return Optional.of(new Unavailable(candidate, requested));
            }
        }
        return Optional.empty();
    }

    /**
     * 자리 값이 없는 라우트의 주소인지. 켠 언어 가운데 하나라도 그 주소가 있으면 참이다.
     *
     * @param basePath
     *            언어 접두어를 뺀 경로(인코딩된 그대로)
     */
    public boolean fixed(String basePath) {
        return entries.stream()
                .filter(Entry::fixed)
                .anyMatch(entry -> entry.regex()
                        .matcher(localized(basePath, locales.pathPrefix(entry.locale())))
                        .matches());
    }

    /**
     * 그 경로 아래에 라우트가 있는지.
     *
     * @param path
     *            경로(인코딩된 그대로)
     */
    public boolean hasBelow(String path) {
        return entries.stream()
                .anyMatch(entry -> entry.route()
                        .pattern()
                        .startsWith(path + "/"));
    }

    /**
     * 모든 라우트(먼저 보는 순서).
     */
    public List<Entry> entries() {
        return entries;
    }

    /**
     * 같은 패턴의 그 언어 라우트.
     */
    public Optional<Entry> find(String basePattern, Locale locale) {
        for (Entry entry : entries) {
            if (entry.basePattern()
                    .equals(basePattern)
                    && entry.locale()
                            .equals(locale)) {
                return Optional.of(entry);
            }
        }
        return Optional.empty();
    }

    /**
     * 라우트 목록과 제공자를 비교한다. 데이터 페이지에 제공자가 없으면 첫 HTML을 만들 수 없고, 라우트에 없는 패턴의 제공자는 닿을 수 없는 코드다.
     *
     * @param byPattern
     *            패턴 → 제공자
     * @return 어긋난 점. 없으면 빈 목록
     */
    public List<String> mismatches(Map<String, PublicPageProvider> byPattern) {
        List<String> problems = new ArrayList<>();
        Set<String> routePatterns = new LinkedHashSet<>();
        for (Entry entry : entries) {
            routePatterns.add(entry.basePattern());
            if (!entry.route()
                    .prerender() && !byPattern.containsKey(entry.basePattern())) {
                String problem = "데이터 페이지(render: \"server\") " + entry.basePattern() + "에 PublicPageProvider가 없습니다";
                if (!problems.contains(problem)) {
                    problems.add(problem);
                }
            }
        }
        for (Map.Entry<String, PublicPageProvider> provider : byPattern.entrySet()) {
            if (!routePatterns.contains(provider.getKey())) {
                problems.add("PublicPageProvider(" + provider.getValue()
                        .getClass()
                        .getName() + ")의 주소 " + provider.getKey() + "가 프론트의 라우트 목록에 없습니다");
            }
        }
        return problems;
    }

    /**
     * 쓰이는 제공자만 남긴다: 라우트 목록에 꼭 있지 않아도 되는 제공자({@link PublicPageProvider#routeRequired()}가 거짓) 가운데 패턴이 이 표에 하나도 없는 것을 뺀다.
     * 코어가 내놓는 주소({@code /privacy})의 라우트를 사이트의 프론트가 아직 두지 않은 경우다. 패턴의 일부만 있는 제공자는 남겨 {@link #mismatches}가 잡게 한다.
     */
    public List<PublicPageProvider> routed(List<PublicPageProvider> providers) {
        Set<String> routePatterns = new LinkedHashSet<>();
        for (Entry entry : entries) {
            routePatterns.add(entry.basePattern());
        }
        List<PublicPageProvider> routed = new ArrayList<>();
        for (PublicPageProvider provider : providers) {
            boolean unused = !provider.routeRequired() && provider.patterns()
                    .stream()
                    .noneMatch(routePatterns::contains);
            if (!unused) {
                routed.add(provider);
            }
        }
        return routed;
    }

    private static String basePattern(String pattern, String prefix) {
        if (prefix.isEmpty()) {
            return pattern;
        }
        if (pattern.equals(prefix)) {
            return "/";
        }
        if (!pattern.startsWith(prefix + "/")) {
            throw new IllegalStateException("라우트의 주소 패턴이 그 언어의 접두어(" + prefix + ")로 시작하지 않습니다: " + pattern);
        }
        return pattern.substring(prefix.length());
    }

    private static Entry compile(FrontendRoute route, Locale locale, String basePattern) {
        StringBuilder regex = new StringBuilder();
        List<String> names = new ArrayList<>();
        int literals = 0;
        boolean splat = false;
        String pattern = route.pattern();
        if (pattern.equals("/")) {
            regex.append('/');
        }
        for (String segment : pattern.split("/", -1)) {
            if (segment.isEmpty()) {
                continue;
            }
            regex.append('/');
            if (segment.equals(SPLAT)) {
                regex.append("(.*)");
                names.add(SPLAT);
                splat = true;
            } else if (segment.startsWith(":")) {
                regex.append("([^/]+)");
                names.add(segment.substring(1));
            } else {
                regex.append(Pattern.quote(segment));
                literals++;
            }
        }
        // 글자 구간이 많을수록, 자리 값이 적을수록, 나머지 전부(*)가 없을수록 먼저 본다.
        int rank = literals * 100 - names.size() * 10 - (splat ? 1000 : 0);
        return new Entry(route, basePattern, locale, Pattern.compile(regex.toString()), List.copyOf(names), rank);
    }

    /**
     * 라우트 한 줄을 주소 판정에 쓰게 푼 것.
     *
     * @param route
     *            라우트 목록의 줄
     * @param basePattern
     *            언어 접두어를 뺀 패턴(제공자의 패턴과 비교한다)
     * @param locale
     *            언어
     * @param regex
     *            주소 판정식
     * @param names
     *            자리 값의 이름(순서대로)
     * @param rank
     *            먼저 볼 순서(큰 값이 먼저)
     */
    public record Entry(FrontendRoute route, String basePattern, Locale locale, Pattern regex, List<String> names,
            int rank) {

        /**
         * 자리 값이 없는 주소인지(목록, 고정 페이지).
         */
        public boolean fixed() {
            return names.isEmpty();
        }
    }

    /**
     * 제공하지 않는 언어로 온 주소를 보낼 곳.
     *
     * @param target
     *            보낼 주소(제공하는 언어의 접두어를 붙인 같은 주소, 인코딩된 그대로)
     * @param requested
     *            요청한 언어
     */
    public record Unavailable(String target, Locale requested) {
    }

    /**
     * 주소에 맞은 라우트와 자리 값.
     *
     * @param route
     *            라우트
     * @param basePattern
     *            언어 접두어를 뺀 패턴
     * @param locale
     *            주소의 언어
     * @param params
     *            자리 값
     */
    public record Match(FrontendRoute route, String basePattern, Locale locale, Map<String, String> params) {
    }
}
