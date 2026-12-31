package dev.isaacwell.kasl.inbound;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.autoconfigure.KaslProperties.InboundCaller;
import dev.isaacwell.kasl.inbound.internal.InboundEndpoints;
import dev.isaacwell.kasl.security.AdminApiDeclarations;
import dev.isaacwell.kasl.security.PublicEndpointRegistry;
import dev.isaacwell.kasl.security.internal.PublicWriteEndpoints;
import dev.isaacwell.kasl.security.internal.SecurityStartupValidator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.example.site.SiteInboundRuleCases;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.web.DefaultSecurityFilterChain;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.StaticWebApplicationContext;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * {@link InboundCall}의 규칙과 비밀 값의 검사: 어긋나면 앱이 시작하지 않는다.
 */
@ExtendWith(OutputCaptureExtension.class)
class InboundCallRulesTest {

    private static final String SECRET = "test-".repeat(8);

    private static final String SHORT_SECRET = "issued-by-vendor";

    /** 규칙을 어긴 모듈의 처리기. */
    @RestController
    static class Broken {

        @Transactional
        @InboundCall(caller = "broken", verifier = ModuleInboundCall.ModuleVerifier.class, limit = 60)
        @PostMapping("/api/inbound/broken")
        void receive(InboundMessage message) {
        }

        @PostMapping("/api/inbound/broken-undeclared")
        void undeclared() {
        }
    }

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

    @Nested
    @DisplayName("선언의 규칙 테스트")
    class RulesTest {

        @Test
        @DisplayName("규칙을 지킨 처리기는 받는다")
        void findViolations_good_isEmpty() {
            // Given & When
            List<String> violations = findViolations(SiteInboundRuleCases.Good.class);

            // Then
            assertThat(violations).isEmpty();
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', textBlock = """
                Bad     | wrongPlace      | /api/inbound/ 아래에 두고
                Bad     | undeclared      | @InboundCall을 붙이거나
                Bad     | undeclaredRead  | @InboundCall을 붙이거나
                Bad     | pathVariable    | 경로 변수와 패턴은 사용할 수 없습니다
                Bad     | wildcard        | 경로 변수와 패턴은 사용할 수 없습니다
                Bad     | anyMethod       | 주소가 하나인 @PostMapping에만
                Bad     | twoPaths        | 주소가 하나인 @PostMapping에만
                Bad     | consumes        | consumes, produces를 지정하지 않습니다
                Bad     | wrongCaller     | caller는 소문자와 숫자로
                Bad     | zeroLimit       | limit은(는) 1부터 6000까지
                Bad     | highLimit       | limit은(는) 1부터 6000까지
                Bad     | longWindow      | windowMinutes은(는) 1부터 60까지
                Bad     | largeBody       | maxBodyKb은(는) 1부터 1024까지
                Bad     | extraArgument   | InboundMessage 하나만 받습니다
                Bad     | noArgument      | InboundMessage 하나만 받습니다
                Bad     | returnsValue    | 값을 돌려주지 않습니다
                Bad     | transactional   | @Transactional을 붙이지 않습니다
                Bad     | finalMethod     | private, final, static을
                NotRest | view            | @RestController 클래스에 두세요
                """)
        @DisplayName("어긋난 처리기를 수정할 것과 함께 알린다")
        void findViolations_bad_isReported(String type, String handler, String problem) {
            // Given
            Class<?> controller = type.equals("Bad")
                    ? SiteInboundRuleCases.Bad.class
                    : SiteInboundRuleCases.NotRest.class;

            // When
            List<String> violations = findViolations(controller);

            // Then
            assertThat(violations).filteredOn(violation -> violation.contains("#" + handler + ":"))
                    .anySatisfy(violation -> assertThat(violation).contains(problem));
        }

        @Test
        @DisplayName("사이트 밖(모듈의 jar)의 처리기도 같은 규칙으로 검사한다")
        void findViolations_outsideSitePackage_isReported() {
            // Given & When
            List<String> violations = findViolations(Broken.class);

            // Then
            assertThat(violations).anySatisfy(violation -> assertThat(violation).contains("Broken#receive",
                    "@Transactional을 붙이지 않습니다"))
                    .anySatisfy(violation -> assertThat(violation).contains("Broken#undeclared",
                            "@InboundCall을 붙이거나"));
        }

        @Test
        @DisplayName("호출자의 이름이 같은 처리기가 둘이면 알린다")
        void findViolations_sameCaller_isReported() {
            // Given & When
            List<String> violations = findViolations(SiteInboundRuleCases.Bad.class);

            // Then
            assertThat(violations).filteredOn(violation -> violation.contains("주소마다 다르게 지정하세요"))
                    .hasSize(1);
        }

        @Test
        @DisplayName("규칙을 지켰어도 코어가 감싸지 못한 처리기면 시작하지 않고, 주소는 열리지 않는다")
        void afterSingletonsInstantiated_withoutAdvice_throws() {
            // Given
            DefaultListableBeanFactory beans = createBeans(InboundScheme.signed());
            beans.registerSingleton("chain", new DefaultSecurityFilterChain(request -> true));
            beans.registerSingleton("mapping", createMapping(SiteInboundRuleCases.Good.class));
            PublicEndpointRegistry registry = new PublicEndpointRegistry(List.of());
            SecurityStartupValidator validator = new SecurityStartupValidator(
                    beans.getBeanProvider(SecurityFilterChain.class),
                    beans.getBeanProvider(WebSecurityCustomizer.class),
                    beans.getBeanProvider(RequestMappingHandlerMapping.class), registry,
                    new PublicWriteEndpoints(registry), new InboundEndpoints(registry, Map.of(), false, beans),
                    Map::of);

            // When & Then
            assertThatThrownBy(validator::afterSingletonsInstantiated).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("감싸지 못했습니다");
            assertThat(registry.endpoints()).isEmpty();
        }
    }

    private static DefaultListableBeanFactory createBeans(InboundScheme... schemes) {
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        for (int i = 0; i < schemes.length; i++) {
            beans.registerSingleton("verifier" + i, new SiteInboundRuleCases.Verifier(schemes[i]));
        }
        return beans;
    }

    private static PublicEndpointRegistry open(Class<?> controller, Map<String, InboundCaller> settings,
            boolean production, InboundScheme... schemes) {
        PublicEndpointRegistry registry = new PublicEndpointRegistry(List.of());
        Map<String, HandlerMethod> handlers = new HashMap<>();
        createMapping(controller).getHandlerMethods()
                .forEach((info, handler) -> info.getPatternValues()
                        .forEach(path -> handlers.put(path, handler)));
        new InboundEndpoints(registry, settings, production, createBeans(schemes)).open(handlers);
        return registry;
    }

    @Nested
    @DisplayName("검증 구현과 비밀 값의 검사 테스트")
    class OpenTest {

        @Test
        @DisplayName("비밀 값이 있으면 운영 환경에서 연다")
        void open_withSecret_opens() {
            // Given & When
            PublicEndpointRegistry registry = open(SiteInboundRuleCases.Good.class, Map.of("good", new InboundCaller(
                    SECRET, null)), true, InboundScheme.signed());

            // Then
            assertThat(registry.endpoints()).singleElement()
                    .satisfies(endpoint -> assertThat(endpoint.pattern()).isEqualTo("/api/inbound/good/visits"));
        }

        @Test
        @DisplayName("비밀 값이 없으면 운영 환경에서는 시작하지 않고, 개발 환경에서는 연다")
        void open_withoutSecret_dependsOnEnvironment() {
            // Given & When & Then
            assertThatThrownBy(() -> open(SiteInboundRuleCases.Good.class, Map.of(), true, InboundScheme.signed()))
                    .hasMessageContaining("kasl.inbound.callers.good.secret");
            assertThat(open(SiteInboundRuleCases.Good.class, Map.of(), false, InboundScheme.signed()).endpoints())
                    .hasSize(1);
        }

        @Test
        @DisplayName("32자보다 짧은 비밀 값은 업체가 발급한 값으로 선언했을 때만 받고, 오류에 값을 넣지 않는다")
        void open_shortSecret_needsDeclaration() {
            // Given
            Map<String, InboundCaller> settings = Map.of("good", new InboundCaller(SHORT_SECRET, null));

            // When & Then
            assertThatThrownBy(() -> open(SiteInboundRuleCases.Good.class, settings, true, InboundScheme.signed()))
                    .hasMessageContaining("32~512자")
                    .satisfies(e -> assertThat(e.getMessage()).doesNotContain(SHORT_SECRET));
            assertThat(open(SiteInboundRuleCases.Good.class, settings, true, InboundScheme.signed()
                    .issuedSecret()).endpoints()).hasSize(1);
        }

        @Test
        @DisplayName("개발용 비밀 값은 개발 환경에서만 대신하고, 운영 환경에서는 없거나 같은 값이면 시작하지 않는다")
        void open_developmentSecret_isRefusedInProduction() {
            // Given
            InboundScheme scheme = InboundScheme.signed()
                    .developmentSecret(SECRET);

            // When & Then
            assertThat(open(SiteInboundRuleCases.Two.class, Map.of(), false, scheme).endpoints()).hasSize(2);
            assertThatThrownBy(() -> open(SiteInboundRuleCases.Good.class, Map.of(), true, scheme))
                    .hasMessageContaining(
                            "비밀 값이 없습니다");
            for (InboundCaller setting : List.of(new InboundCaller(SECRET, null), new InboundCaller(SECRET + "2",
                    SECRET))) {
                assertThatThrownBy(() -> open(SiteInboundRuleCases.Good.class, Map.of("good", setting), true, scheme))
                        .hasMessageContaining("개발 환경에서만 사용하는 비밀 값")
                        .satisfies(e -> assertThat(e.getMessage()).doesNotContain(SECRET));
            }
            assertThat(open(SiteInboundRuleCases.Good.class, Map.of("good", new InboundCaller(SECRET + "2", null)),
                    true, scheme).endpoints()).hasSize(1);
        }

        @Test
        @DisplayName("같은 비밀 값을 두 곳에 지정하면 시작하지 않는다")
        void open_sameSecret_fails() {
            // Given & When & Then
            assertThatThrownBy(() -> open(SiteInboundRuleCases.Good.class, Map.of("good", new InboundCaller(SECRET,
                    SECRET)), true, InboundScheme.signed())).hasMessageContaining("같은 값입니다");
            assertThatThrownBy(() -> open(SiteInboundRuleCases.Two.class, Map.of("first", new InboundCaller(SECRET,
                    null), "second", new InboundCaller(SECRET, null)), true, InboundScheme.signed()))
                    .hasMessageContaining("같은 값입니다")
                    .satisfies(e -> assertThat(e.getMessage()).doesNotContain(SECRET));
        }

        @Test
        @DisplayName("검증 구현의 빈이 없거나 둘이면 시작하지 않는다")
        void open_verifierNotSingle_fails() {
            // Given
            Map<String, InboundCaller> settings = Map.of("good", new InboundCaller(SECRET, null));

            // When & Then
            assertThatThrownBy(() -> open(SiteInboundRuleCases.Good.class, settings, true)).hasMessageContaining(
                    "0개입니다");
            assertThatThrownBy(() -> open(SiteInboundRuleCases.Good.class, settings, true, InboundScheme.signed(),
                    InboundScheme.signed())).hasMessageContaining("2개입니다");
        }

        @Test
        @DisplayName("비밀 값이 없는 방식은 운영 환경에서도 설정 없이 열고, 비밀 값이 있으면 시작하지 않는다")
        void open_lookup_needsNoSecret() {
            // Given
            InboundScheme lookup = InboundScheme.lookup("서명을 제공하지 않는다");

            // When & Then
            assertThat(open(SiteInboundRuleCases.Good.class, Map.of(), true, lookup).endpoints()).hasSize(1);
            assertThatThrownBy(() -> open(SiteInboundRuleCases.Good.class, Map.of("good", new InboundCaller(SECRET,
                    null)), true, lookup)).hasMessageContaining("비밀 값이 없는 방식");
        }

        @Test
        @DisplayName("선언이 없는 이름의 설정은 로그로 알린다")
        void open_unusedSetting_warns(CapturedOutput output) {
            // Given & When
            open(SiteInboundRuleCases.Good.class, Map.of("good", new InboundCaller(SECRET, null), "old",
                    new InboundCaller(SECRET + "2", null)), true, InboundScheme.signed());

            // Then
            assertThat(output.getAll()).contains("kasl.inbound.callers.old")
                    .doesNotContain(SECRET);
        }

        @Test
        @DisplayName("예외 목록은 한 번만, 정해진 접두어의 주소만 받는다")
        void openInboundCalls_twiceOrOutside_throws() {
            // Given
            PublicEndpointRegistry registry = new PublicEndpointRegistry(List.of());

            // When & Then
            assertThatThrownBy(() -> registry.openInboundCalls(List.of("/api/admin/x"))).isInstanceOf(
                    IllegalStateException.class);
            registry.openInboundCalls(List.of("/api/inbound/x"));
            assertThatThrownBy(() -> registry.openInboundCalls(List.of())).isInstanceOf(IllegalStateException.class);
        }
    }
}
