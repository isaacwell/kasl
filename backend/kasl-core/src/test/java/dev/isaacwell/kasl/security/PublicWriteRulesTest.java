package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.inbound.internal.InboundEndpoints;
import dev.isaacwell.kasl.security.internal.PublicWriteEndpoints;
import dev.isaacwell.kasl.security.internal.SecurityStartupValidator;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.example.site.SitePublicWriteRuleCases;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.web.DefaultSecurityFilterChain;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.context.support.StaticWebApplicationContext;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * {@link PublicWrite} 처리기의 규칙: 어긋나면 앱이 시작하지 않는다.
 */
class PublicWriteRulesTest {

    private static RequestMappingHandlerMapping createMapping(Class<?> controller) {
        StaticWebApplicationContext context = new StaticWebApplicationContext();
        context.registerSingleton("controller", controller);
        RequestMappingHandlerMapping mapping = new RequestMappingHandlerMapping();
        mapping.setApplicationContext(context);
        mapping.afterPropertiesSet();
        return mapping;
    }

    private static List<String> findViolations(Class<?> controller) {
        return AdminApiDeclarations.findViolations(createMapping(controller), new PublicEndpointRegistry(List.of()),
                Map.of());
    }

    private static PublicEndpoint endpoint(String pattern) {
        return PublicEndpoint.of(HttpMethod.POST, pattern, RateLimitPolicy.of("site.x", 1, Duration.ofMinutes(1)));
    }

    @Test
    @DisplayName("규칙을 지킨 처리기는 받는다")
    void findViolations_good_isEmpty() {
        // Given & When
        List<String> violations = findViolations(SitePublicWriteRuleCases.Good.class);

        // Then
        assertThat(violations).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            wrongPlace     | /api/public/site/로 시작해야 합니다
            outsideApi     | /api/public/site/로 시작해야 합니다
            anyMethod      | @PostMapping에만 붙입니다
            twoPaths       | 주소가 하나인
            wildcard       | 아래의 모든 주소를 여는 패턴
            wrongKind      | kind는 소문자, 숫자, -로
            sameKind       | 처리마다 다르게 지정하세요
            zeroLimit      | limit는 1 이상이고
            highLimit      | 분당 60회를 넘을 수 없습니다: 2분에 121회
            longWindow     | windowMinutes는 1부터 60까지
            highDaily      | dailyLimit는 limit 이상 5000 이하
            lowDaily       | dailyLimit는 limit 이상 5000 이하
            largeBody      | maxBodyKb는 1부터 256까지
            noBody         | @Valid @RequestBody 인자가 하나 있어야
            noValid        | @Valid를 붙이세요
            beanBody       | record여야 합니다
            genericBody    | record여야 합니다
            noSize         | 글자 text에 @Size
            noSizeInList   | 글자 texts[]에 @Size
            noSizeInMapKey | 글자 counts[]에 @Size
            groupedSize    | 글자 text에 @Size
            noValidNested  | 필드 item에 @Valid
            anyObject      | 필드 value의 형식은 받을 수 없습니다
            servletRequest | HttpServletRequest)은(는) 받을 수 없습니다
            clientAddress  | ClientAddress)은(는) 받을 수 없습니다
            principal      | Principal)은(는) 받을 수 없습니다
            header         | 인자 agent(String)
            cookie         | 인자 id(String)
            file           | MultipartFile)은(는) 받을 수 없습니다
            entity         | HttpEntity)은(는) 받을 수 없습니다
            textInUrl      | 글자 memo은(는) @Pattern과
            streaming      | 나중에 실행되는 결과
            callable       | 나중에 실행되는 결과
            privateMethod  | private, final, static
            plainText      | 글자 memo은(는) @Pattern과
            longCode       | 글자 code은(는) @Pattern과
            anyPattern     | 이름이나 이메일도 받습니다
            emailCode      | 이메일은 받을 수 없습니다
            phoneName      | 필드 phoneNumber은(는) 개인정보를 받는 이름입니다
            decimal        | 값 amount의 형식은 받을 수 없습니다
            """)
    @DisplayName("어긋난 처리기를 고칠 것과 함께 알린다")
    void findViolations_bad_isReported(String handler, String problem) {
        // Given & When
        List<String> violations = findViolations(SitePublicWriteRuleCases.Bad.class);

        // Then
        assertThat(violations).filteredOn(violation -> violation.contains("Bad#" + handler + ":"))
                .anySatisfy(violation -> assertThat(violation).contains(problem));
    }

    @Test
    @DisplayName("선언 없이 /api/public에 둔 사이트의 쓰기는 옮길 자리와 붙일 선언을 알린다")
    void findViolations_undeclared_suggestsPublicWrite() {
        // Given & When
        List<String> violations = findViolations(SitePublicWriteRuleCases.Undeclared.class);

        // Then
        assertThat(violations).singleElement()
                .asString()
                .contains("/api/public/site/ 아래로 이동하고 @PublicWrite를 붙이세요");
    }

    @Test
    @DisplayName("규칙을 지켰어도 코어가 감싸지 못한 처리기면 시작하지 않고, 주소는 열리지 않는다")
    void afterSingletonsInstantiated_withoutAdvice_throws() {
        // Given
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        beans.registerSingleton("chain", new DefaultSecurityFilterChain(request -> true));
        beans.registerSingleton("mapping", createMapping(SitePublicWriteRuleCases.Good.class));
        PublicEndpointRegistry registry = new PublicEndpointRegistry(List.of());
        SecurityStartupValidator validator = new SecurityStartupValidator(
                beans.getBeanProvider(SecurityFilterChain.class), beans.getBeanProvider(WebSecurityCustomizer.class),
                beans.getBeanProvider(RequestMappingHandlerMapping.class), registry,
                new PublicWriteEndpoints(registry), new InboundEndpoints(registry, Map.of(), false, beans), Map::of);

        // When & Then
        assertThatThrownBy(validator::afterSingletonsInstantiated).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("감싸지 못했습니다");
        assertThat(registry.endpoints()).isEmpty();
    }

    @Test
    @DisplayName("예외 목록은 사이트의 주소를 한 번만 받는다: 앱이 뜬 뒤에는 아무도 늘리지 못한다")
    void openSiteWrites_twice_throws() {
        // Given
        PublicEndpointRegistry registry = new PublicEndpointRegistry(List.of());
        registry.openSiteWrites(List.of());

        // When & Then
        assertThatThrownBy(() -> registry.openSiteWrites(List.of(endpoint("/api/public/site/a"))))
                .isInstanceOf(IllegalStateException.class);
        assertThat(registry.endpoints()).isEmpty();
    }

    @Test
    @DisplayName("정해진 자리 밖의 주소나 횟수 제한이 없는 주소는 예외 목록에 넣지 않는다")
    void openSiteWrites_otherPlace_throws() {
        // Given
        PublicEndpoint withoutLimit = new PublicEndpoint(HttpMethod.POST, "/api/public/site/a", true, null);

        // When & Then
        for (PublicEndpoint endpoint : List.of(endpoint("/api/admin/a"), endpoint("/api/public/sites/a"),
                withoutLimit)) {
            PublicEndpointRegistry registry = new PublicEndpointRegistry(List.of());
            assertThatThrownBy(() -> registry.openSiteWrites(List.of(endpoint)))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(registry.endpoints()).isEmpty();
        }
    }

    @Test
    @DisplayName("겹치는 주소는 더 자세한 것의 한도를 쓴다")
    void openSiteWrites_overlapping_findsMostSpecific() {
        // Given
        PublicEndpointRegistry registry = new PublicEndpointRegistry(List.of());
        registry.openSiteWrites(List.of(endpoint("/api/public/site/{id}"), endpoint("/api/public/site/fixed")));

        // When
        String found = registry.find(new MockHttpServletRequest("POST", "/api/public/site/fixed"))
                .orElseThrow()
                .pattern();

        // Then
        assertThat(found).isEqualTo("/api/public/site/fixed");
    }
}
