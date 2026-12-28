package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.web.internal.FrontendBundle;
import dev.isaacwell.kasl.web.internal.FrontendRoute;
import dev.isaacwell.kasl.web.internal.HtmlEscape;
import dev.isaacwell.kasl.web.internal.Robots;
import dev.isaacwell.kasl.web.internal.RouteTable;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 첫 HTML의 순수 로직: 라우트 표의 주소 판정과 제공자 대조, 이스케이프, robots.txt, 정적 파일 경로 검사.
 */
class RouteTableTest {

    private static KaslLocales createLocales() {
        return new KaslLocales("ko", List.of("ko", "en", "zh-Hans"));
    }

    private static FrontendRoute createRoute(String pattern, String locale) {
        return new FrontendRoute(pattern, locale, false, null, null, null, false);
    }

    private static RouteTable createTable() {
        return new RouteTable(List.of(createRoute("/notices/:id", "ko"), createRoute("/notices/new", "ko"),
                createRoute("/notices", "ko"), createRoute("/", "ko"), createRoute("/en", "en"),
                createRoute("/en/notices/:id", "en"), createRoute("/zh-hans/notices/:id", "zh-Hans"),
                createRoute("/files/*", "ko")), createLocales());
    }

    private static PublicPageProvider createProvider(String... patterns) {
        return new PublicPageProvider() {

            @Override
            public List<String> patterns() {
                return List.of(patterns);
            }

            @Override
            public Optional<PublicPage> page(PublicPageRequest request) {
                return Optional.empty();
            }
        };
    }

    @Nested
    @DisplayName("unavailable 테스트")
    class UnavailableTest {

        @Test
        @DisplayName("그 언어로 제공하지 않는 페이지는 기본 언어의 같은 주소로 보낸다")
        void unavailable_pageNotInLocale_targetsDefaultLocale() {
            // Given
            RouteTable table = createTable();

            // When
            Optional<RouteTable.Unavailable> unavailable = table.unavailable("/en/notices");

            // Then
            assertThat(unavailable).contains(new RouteTable.Unavailable("/notices", Locale.ENGLISH));
        }

        @Test
        @DisplayName("자리 값과 나머지 전부(*)는 글자 그대로 옮긴다")
        void unavailable_splatPath_keepsRest() {
            // Given
            RouteTable table = createTable();

            // When
            Optional<RouteTable.Unavailable> unavailable = table.unavailable("/zh-hans/files/a/%EA%B0%80.pdf");

            // Then
            assertThat(unavailable.map(RouteTable.Unavailable::target)).contains("/files/a/%EA%B0%80.pdf");
        }

        @Test
        @DisplayName("기본 언어로 제공하지 않으면 켠 언어의 순서로 처음 제공하는 언어로 보낸다")
        void unavailable_notInDefaultLocale_targetsFirstProvidedLocale() {
            // Given
            RouteTable table = new RouteTable(List.of(createRoute("/zh-hans/global", "zh-Hans"),
                    createRoute("/en/global", "en")), createLocales());

            // When
            Optional<RouteTable.Unavailable> unavailable = table.unavailable("/global");

            // Then
            assertThat(unavailable).contains(new RouteTable.Unavailable("/en/global", Locale.KOREAN));
        }

        @Test
        @DisplayName("어느 언어로도 없는 주소는 보낼 곳이 없다(404)")
        void unavailable_unknownPath_isEmpty() {
            // Given
            RouteTable table = createTable();

            // When
            Optional<RouteTable.Unavailable> unavailable = table.unavailable("/en/nowhere");

            // Then
            assertThat(unavailable).isEmpty();
        }
    }

    @Nested
    @DisplayName("match 테스트")
    class MatchTest {

        @Test
        @DisplayName("자리 값이 있는 패턴은 값을 풀어 돌려준다")
        void match_paramPattern_extractsParams() {
            // Given
            RouteTable table = createTable();

            // When
            Optional<RouteTable.Match> match = table.match("/notices/12");

            // Then
            assertThat(match.map(found -> found.basePattern() + " " + found.params())).contains("/notices/:id {id=12}");
        }

        @Test
        @DisplayName("글자 구간만으로 된 패턴이 자리 값 패턴보다 먼저다")
        void match_literalPattern_winsOverParamPattern() {
            // Given
            RouteTable table = createTable();

            // When
            Optional<RouteTable.Match> match = table.match("/notices/new");

            // Then
            assertThat(match.map(RouteTable.Match::basePattern)).contains("/notices/new");
        }

        @Test
        @DisplayName("언어 접두어가 붙은 주소는 그 언어의 라우트에 맞고 패턴에서는 접두어가 빠진다")
        void match_localePrefix_resolvesLocaleAndBasePattern() {
            // Given
            RouteTable table = createTable();

            // When
            Optional<RouteTable.Match> match = table.match("/zh-hans/notices/7");

            // Then
            assertThat(match.map(found -> found.locale()
                    .toLanguageTag() + " " + found.basePattern())).contains("zh-Hans /notices/:id");
        }

        @Test
        @DisplayName("다른 언어의 첫 화면은 접두어만 있는 주소다")
        void match_localeRoot_resolvesToHomePattern() {
            // Given
            RouteTable table = createTable();

            // When
            Optional<RouteTable.Match> match = table.match("/en");

            // Then
            assertThat(match.map(found -> found.locale() + " " + found.basePattern())).contains("en /");
        }

        @Test
        @DisplayName("인코딩된 자리 값은 풀어서 준다")
        void match_encodedParam_isDecoded() {
            // Given
            RouteTable table = createTable();

            // When
            Optional<RouteTable.Match> match = table.match("/notices/%EA%B0%80");

            // Then
            assertThat(match.map(found -> found.params()
                    .get("id"))).contains("가");
        }

        @ParameterizedTest
        @ValueSource(strings = {"/notices/12/extra", "/Notices", "/en/notices", "/nope", "/notices/%zz"})
        @DisplayName("목록에 없는 주소, 대소문자가 다른 주소, 깨진 인코딩은 맞지 않는다")
        void match_unknownPath_isEmpty(String path) {
            // Given
            RouteTable table = createTable();

            // When
            Optional<RouteTable.Match> match = table.match(path);

            // Then
            assertThat(match).isEmpty();
        }

        @Test
        @DisplayName("끝의 *는 나머지 경로 전부에 맞는다")
        void match_splat_capturesRest() {
            // Given
            RouteTable table = createTable();

            // When
            Optional<RouteTable.Match> match = table.match("/files/a/b.pdf");

            // Then
            assertThat(match.map(found -> found.params()
                    .get("*"))).contains("a/b.pdf");
        }
    }

    private static PublicPageProvider createOptionalProvider(String... patterns) {
        return new PublicPageProvider() {

            @Override
            public List<String> patterns() {
                return List.of(patterns);
            }

            @Override
            public boolean routeRequired() {
                return false;
            }

            @Override
            public Optional<PublicPage> page(PublicPageRequest request) {
                return Optional.empty();
            }
        };
    }

    @Nested
    @DisplayName("routed 테스트")
    class RoutedTest {

        @Test
        @DisplayName("라우트가 꼭 있지 않아도 되는 제공자는 패턴이 라우트 목록에 하나도 없으면 뺀다")
        void routed_optionalProviderWithoutRoutes_isDropped() {
            // Given
            RouteTable table = new RouteTable(List.of(createRoute("/notices", "ko")), createLocales());
            PublicPageProvider notices = createProvider("/notices");
            PublicPageProvider privacy = createOptionalProvider("/privacy", "/privacy/:version");

            // When
            List<PublicPageProvider> routed = table.routed(List.of(notices, privacy));

            // Then
            assertThat(routed).containsExactly(notices);
        }

        @Test
        @DisplayName("라우트 목록에 패턴이 있으면 남긴다")
        void routed_optionalProviderWithRoutes_isKept() {
            // Given
            RouteTable table = new RouteTable(
                    List.of(createRoute("/privacy", "ko"), createRoute("/privacy/:version", "ko")), createLocales());
            PublicPageProvider privacy = createOptionalProvider("/privacy", "/privacy/:version");

            // When
            List<PublicPageProvider> routed = table.routed(List.of(privacy));

            // Then
            assertThat(routed).containsExactly(privacy);
        }

        @Test
        @DisplayName("패턴의 일부만 라우트 목록에 있는 제공자는 남겨 대조에서 잡히게 한다")
        void routed_optionalProviderWithSomeRoutes_isKeptForMismatchCheck() {
            // Given
            RouteTable table = new RouteTable(List.of(createRoute("/privacy", "ko")), createLocales());
            PublicPageProvider privacy = createOptionalProvider("/privacy", "/privacy/:version");

            // When
            List<PublicPageProvider> routed = table.routed(List.of(privacy));

            // Then
            assertThat(routed).containsExactly(privacy);
        }

        @Test
        @DisplayName("사이트의 제공자는 라우트 목록에 없어도 빼지 않는다(시작을 막는 대조에 걸린다)")
        void routed_requiredProviderWithoutRoutes_isKept() {
            // Given
            RouteTable table = new RouteTable(List.of(createRoute("/notices", "ko")), createLocales());
            PublicPageProvider events = createProvider("/events");

            // When
            List<PublicPageProvider> routed = table.routed(List.of(events));

            // Then
            assertThat(routed).containsExactly(events);
        }
    }

    @Nested
    @DisplayName("mismatches 테스트")
    class MismatchesTest {

        @Test
        @DisplayName("데이터 페이지에 제공자가 없으면 알린다")
        void mismatches_serverRouteWithoutProvider_isReported() {
            // Given
            RouteTable table = new RouteTable(List.of(createRoute("/notices", "ko"), createRoute("/en/notices", "en")),
                    createLocales());

            // When
            List<String> problems = table.mismatches(Map.of());

            // Then
            assertThat(problems).containsExactly("데이터 페이지(render: \"server\") /notices에 PublicPageProvider가 없습니다");
        }

        @Test
        @DisplayName("라우트 목록에 없는 패턴의 제공자를 알린다")
        void mismatches_providerWithoutRoute_isReported() {
            // Given
            RouteTable table = new RouteTable(List.of(createRoute("/notices", "ko")), createLocales());
            PublicPageProvider provider = createProvider("/notices", "/events");

            // When
            List<String> problems = table.mismatches(Map.of("/notices", provider, "/events", provider));

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("/events", "라우트 목록에 없습니다");
        }

        @Test
        @DisplayName("고정 페이지는 제공자가 없어도 된다")
        void mismatches_prerenderRouteWithoutProvider_isFine() {
            // Given
            RouteTable table = new RouteTable(
                    List.of(new FrontendRoute("/about", "ko", true, "소개", "소개", "ko/about.html", false)),
                    createLocales());

            // When
            List<String> problems = table.mismatches(Map.of());

            // Then
            assertThat(problems).isEmpty();
        }
    }

    @Nested
    @DisplayName("routesOf 테스트")
    class RoutesOfTest {

        @Test
        @DisplayName("산출물이 없으면 제공자의 패턴을 켠 언어마다 데이터 페이지로 펼친다")
        void routesOf_providers_expandsPerLocale() {
            // Given
            PublicPageProvider provider = createProvider("/", "/notices/:id");

            // When
            List<String> patterns = RouteTable.routesOf(List.of(provider), createLocales())
                    .stream()
                    .map(FrontendRoute::pattern)
                    .toList();

            // Then
            assertThat(patterns).containsExactly("/", "/notices/:id", "/en", "/en/notices/:id", "/zh-hans",
                    "/zh-hans/notices/:id");
        }
    }

    @Nested
    @DisplayName("HtmlEscape 테스트")
    class HtmlEscapeTest {

        @Test
        @DisplayName("태그와 따옴표, 앰퍼샌드를 모두 바꾼다")
        void html_specialCharacters_areEscaped() {
            // Given
            String value = "<a href=\"x\" title='y'>&`";

            // When
            String escaped = HtmlEscape.html(value);

            // Then
            assertThat(escaped).isEqualTo("&lt;a href=&quot;x&quot; title=&#39;y&#39;&gt;&amp;&#96;");
        }

        @Test
        @DisplayName("JSON 안의 <, >, &와 줄 구분 문자를 유니코드 이스케이프로 바꾼다")
        void jsonForScript_dangerousCharacters_areUnicodeEscaped() {
            // Given
            String json = "{\"t\":\"</script>&" + (char) 0x2028 + (char) 0x2029 + "\"}";

            // When
            String escaped = HtmlEscape.jsonForScript(json);

            // Then
            assertThat(escaped).isEqualTo("{\"t\":\"\\u003c/script\\u003e\\u0026\\u2028\\u2029\"}");
        }
    }

    @Nested
    @DisplayName("Robots 테스트")
    class RobotsTest {

        @Test
        @DisplayName("색인을 받지 않는 사이트는 모두 막고 sitemap을 적지 않는다")
        void text_indexingOff_disallowsEverything() {
            // Given
            boolean indexing = false;

            // When
            String text = Robots.text(indexing, AiCrawlerPolicy.ALLOW, "https://new.example.org");

            // Then
            assertThat(text).isEqualTo("User-agent: *\nDisallow: /\n");
        }

        @Test
        @DisplayName("AI 크롤러를 허용하면 API만 막는다")
        void text_aiAllowed_onlyDisallowsApi() {
            // Given
            AiCrawlerPolicy policy = AiCrawlerPolicy.ALLOW;

            // When
            String text = Robots.text(true, policy, "https://example.org");

            // Then
            assertThat(text)
                    .isEqualTo("User-agent: *\nDisallow: /api/\n\nSitemap: https://example.org/sitemap.xml\n");
        }
    }

    @Nested
    @DisplayName("staticFile 테스트")
    class StaticFileTest {

        @ParameterizedTest
        @ValueSource(strings = {"/", "/assets/", "/assets", "/../secret.txt", "/assets/../index.html", "/.env",
                "/assets/.hidden.js", "/a//b.js", "/a\\b.js", "/assets/%2e%2e/x.js", "/noextension", "/file.",
                "/c:/x.js"})
        @DisplayName("폴더, 위로 올라가는 경로, 숨김 파일, 확장자 없는 이름은 정적 파일로 보지 않는다")
        void staticFile_unsafePath_isRejected(String path) {
            // Given
            FrontendBundle bundle = FrontendBundle.development();

            // When
            boolean served = bundle.staticFile(path)
                    .isPresent();

            // Then
            assertThat(served).isFalse();
        }

        @Test
        @DisplayName("산출물이 없으면 코어의 최소 HTML 템플릿을 쓴다")
        void development_bundle_hasMinimalTemplate() {
            // Given
            FrontendBundle bundle = FrontendBundle.development();

            // When
            String template = bundle.publicTemplate();

            // Then
            assertThat(List.of(bundle.built(), template.contains("<!--kasl:head-->"),
                    template.contains("<div id=\"root\"><!--kasl:body--></div>"), template.contains("<script")))
                    .containsExactly(false, true, true, false);
        }
    }

    @Nested
    @DisplayName("PublicPageRequest 테스트")
    class PublicPageRequestTest {

        @ParameterizedTest
        @ValueSource(strings = {"abc", "-1", "1.5", "", "99999999999999999999", "１２"})
        @DisplayName("숫자가 아닌 자리 값은 빈 값이다")
        void longParam_nonNumeric_isEmpty(String value) {
            // Given
            PublicPageRequest request = new PublicPageRequest("/n/:id", Map.of("id", value), Locale.KOREAN, true,
                    Map.of());

            // When
            Optional<Long> id = request.longParam("id");

            // Then
            assertThat(id).isEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {"0", "-3", "abc", "1e3", "999999"})
        @DisplayName("틀린 쪽 번호는 오류 없이 범위 안으로 맞춘다")
        void pageNumber_invalid_isClamped(String value) {
            // Given
            PublicPageRequest request = new PublicPageRequest("/n", Map.of(), Locale.KOREAN, true,
                    Map.of("page", List.of(value)));

            // When
            int page = request.pageNumber();

            // Then
            assertThat(page).isBetween(1, 10_000);
        }
    }
}
